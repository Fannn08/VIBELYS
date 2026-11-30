package com.zann.music.data.profile

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.zann.music.BuildConfig
import com.zann.music.MainActivity
import com.zann.music.R
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Akun ini diblokir admin. */
data class BanInfo(val reason: String)

/** Hasil sinkron terakhir, untuk layar Akun. [code]: off, none, wait, restart, ok, taken, banned, offline, bad. */
data class SyncState(val code: String, val detail: String = "", val at: Long = 0L)

/**
 * Sinkron akun VIBELYS dengan panel admin (folder admin-server).
 *
 * Yang dikirim: username akun aktif (yang memang tampil di profil publik), rahasia acak per akun supaya orang lain
 * tidak bisa memakai username yang sama, versi app, dan model HP. Password TIDAK pernah dikirim.
 * Yang diterima: centang biru, label Akun resmi, badge, efek nama, nomor pendengar, peringkat ([ProfileExtras.applyAdminGrants]),
 * status blokir, dan siaran notifikasi dari admin. Mati total kalau ANALYTICS_URL kosong saat build.
 */
object AccountSync {
    private const val PREFS = "zann_account_sync"
    private const val CHANNEL_ID = "zann_admin_messages_v2"
    private const val OLD_CHANNEL_ID = "zann_admin_messages"
    private const val LIVE_GAP_MS = 8_000L
    private const val MIN_GAP_MS = 60_000L
    private const val MAX_FIRST_NOTIFS = 3
    private val JSON = "application/json; charset=utf-8".toMediaType()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val client by lazy { OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build() }

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null
    @Volatile private var lastRun = 0L

    private val _ban = MutableStateFlow<BanInfo?>(null)
    /** Tidak null = akun aktif sedang diblokir; layar blokir tampil. */
    val ban: StateFlow<BanInfo?> = _ban.asStateFlow()

    private val configured get() = BuildConfig.ANALYTICS_URL.isNotBlank()

    private val _state = MutableStateFlow(SyncState(if (BuildConfig.ANALYTICS_URL.isBlank()) "off" else "wait"))
    /** Status sinkron terakhir. */
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private fun setState(code: String, detail: String = "") {
        _state.value = SyncState(code, detail, System.currentTimeMillis())
    }

    /** Dipanggil dari Application.onCreate setelah ProfileStore dan ProfileExtras siap. */
    @Synchronized
    fun init(context: Context) {
        if (!configured || appContext != null) return
        val app = context.applicationContext
        appContext = app
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        refreshBanFromPrefs()
        scope.launch {
            // Jalan lagi tiap kali akun aktif berganti (termasuk baru daftar).
            ProfileStore.activeId.collect { id ->
                refreshBanFromPrefs()
                if (id != null) runCatching { sync(force = true) }
            }
        }
        AccountSyncWorker.schedule(app)
    }

    /** Dipanggil saat app dibuka kembali; dibatasi paling cepat sekali per menit. */
    fun syncSoon() {
        if (appContext == null) return
        scope.launch { runCatching { sync(force = false) } }
    }

    private var liveJob: kotlinx.coroutines.Job? = null

    /**
     * Mode real-time: selama app terlihat, sinkron tiap ~8 detik. Akun baru langsung masuk panel admin, dan
     * badge/efek/notifikasi dari admin langsung muncul tanpa menunggu.
     */
    @Synchronized
    fun startLive() {
        if (appContext == null || liveJob?.isActive == true) return
        liveJob = scope.launch {
            while (true) {
                runCatching { sync(force = true) }
                kotlinx.coroutines.delay(LIVE_GAP_MS)
            }
        }
    }

    @Synchronized
    fun stopLive() {
        liveJob?.cancel()
        liveJob = null
    }

    private fun refreshBanFromPrefs() {
        val p = prefs ?: return
        val id = ProfileStore.active?.id ?: run { _ban.value = null; return }
        _ban.value = if (p.getBoolean("banned_$id", false)) BanInfo(p.getString("ban_reason_$id", "").orEmpty()) else null
    }

    private fun secretFor(p: SharedPreferences, id: String): String =
        p.getString("secret_$id", null) ?: ByteArray(24).also(SecureRandom()::nextBytes)
            .joinToString("") { "%02x".format(it) }
            .also { p.edit().putString("secret_$id", it).apply() }

    /** Kredensial akun aktif untuk fitur teman. null kalau server belum diatur atau belum masuk akun. */
    data class Credentials(val baseUrl: String, val key: String, val username: String, val secret: String)

    fun credentials(): Credentials? {
        if (!configured) return null
        val p = prefs ?: return null
        val profile = ProfileStore.active ?: return null
        return Credentials(BuildConfig.ANALYTICS_URL, BuildConfig.ANALYTICS_KEY, profile.username, secretFor(p, profile.id))
    }

    private fun installId(p: SharedPreferences): String =
        p.getString("install", null) ?: UUID.randomUUID().toString().also { p.edit().putString("install", it).apply() }

    /** Satu putaran sinkron untuk akun aktif. Mengembalikan false kalau gagal tersambung. */
    suspend fun sync(force: Boolean): Boolean = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext true
        val p = prefs ?: return@withContext true
        lock.withLock {
            val now = System.currentTimeMillis()
            if (!force && now - lastRun < MIN_GAP_MS) return@withLock true
            val profile = ProfileStore.active ?: run { setState("none"); return@withLock true }
            // Data profil yang terbuka di proses ini harus milik akun yang sama (pindah akun butuh mulai ulang).
            if (!ProfileStore.isLoaded(profile)) { setState("restart"); return@withLock true }
            val id = profile.id
            val since = p.getLong("since_$id", 0L)
            val body = JSONObject()
                .put("u", profile.username)
                .put("s", secretFor(p, id))
                .put("since", since)
                .put("id", installId(p))
                .put("v", BuildConfig.VERSION_NAME)
                .put("device", "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(60))
                .put("p", publicProfile())
            val text = runCatching {
                val req = Request.Builder()
                    .url(BuildConfig.ANALYTICS_URL.trimEnd('/') + "/v1/sync")
                    .header("x-zann-key", BuildConfig.ANALYTICS_KEY)
                    .post(body.toString().toRequestBody(JSON))
                    .build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw IllegalStateException("HTTP ${r.code}")
                    r.body?.string() ?: throw IllegalStateException("respons kosong")
                }
            }.getOrElse { e ->
                setState("offline", (e.message ?: e.javaClass.simpleName).take(80))
                return@withLock false
            }
            val json = runCatching { JSONObject(text) }.getOrElse {
                setState("bad", text.take(60))
                return@withLock false
            }
            lastRun = now

            when (json.optString("status")) {
                "banned" -> {
                    p.edit().putBoolean("banned_$id", true).putString("ban_reason_$id", json.optString("ban_reason")).apply()
                    _ban.value = BanInfo(json.optString("ban_reason"))
                    setState("banned")
                }
                "ok" -> {
                    p.edit().putBoolean("banned_$id", false).remove("ban_reason_$id").apply()
                    _ban.value = null
                    applyGrants(json.optJSONObject("grants"))
                    showNotifications(ctx, p, id, since, json)
                    setState("ok")
                }
                // "taken": username ini sudah dimiliki akun lain di HP lain; tidak ada hak khusus.
                "taken" -> setState("taken")
                else -> setState("bad", text.take(60))
            }
            true
        }
    }

    /** Bagian profil yang boleh dilihat teman. Tidak berisi data pribadi lain. */
    private fun publicProfile(): JSONObject {
        val d = ProfileExtras.data.value
        return JSONObject()
            .put("bio", d.bio).put("banner", d.bannerPreset).put("effect", d.effect.key).put("fx", d.fx.key)
            .put("pinned", org.json.JSONArray(d.pinned))
            .put("favorites", org.json.JSONArray().also { a -> d.favorites.forEach { f -> a.put(JSONObject().put("id", f.id).put("title", f.title).put("artist", f.artist).put("thumbnail", f.thumbnail ?: "")) } })
    }

    private fun parseTags(a: org.json.JSONArray?): List<ProfileTag> =
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { t -> ProfileTag(t.optString("n"), t.optString("c", "#8E8E93")).takeIf { it.name.isNotBlank() } } }

    private fun applyGrants(g: JSONObject?) {
        if (g == null) return
        fun set(name: String): Set<String> {
            val a = g.optJSONArray(name) ?: return emptySet()
            return (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }.toSet()
        }
        fun num(name: String): Int? = if (g.isNull(name)) null else g.optInt(name, -1).takeIf { it > 0 }
        ProfileExtras.applyAdminGrants(
            verified = g.optBoolean("verified"),
            official = g.optBoolean("official"),
            badges = set("badges"),
            effects = set("effects"),
            listenerNo = num("listener_no"),
            rank = num("rank"),
            tags = parseTags(g.optJSONArray("tags")),
            checks = g.optInt("checks", 0),
        )
    }

    @SuppressLint("MissingPermission")
    private fun showNotifications(ctx: Context, p: SharedPreferences, id: String, since: Long, json: JSONObject) {
        val arr = json.optJSONArray("notifications") ?: return
        if (arr.length() == 0) return
        var last = since
        val items = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        for (n in items) last = maxOf(last, n.optLong("id"))
        // Akun yang baru tersambung tidak dibanjiri siaran lama.
        val toShow = if (since == 0L) items.takeLast(MAX_FIRST_NOTIFS) else items
        val canPost = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (canPost) {
            ensureChannel(ctx)
            val open = Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pending = PendingIntent.getActivity(ctx, 7001, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            for (n in toShow) {
                val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_update)
                    .setContentTitle(n.optString("title"))
                    .setContentText(n.optString("body"))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(n.optString("body")))
                    .setContentIntent(pending)
                    .setSound(soundUri(ctx))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .build()
                runCatching { NotificationManagerCompat.from(ctx).notify(10_000 + (n.optLong("id") % 50_000).toInt(), notif) }
            }
        }
        p.edit().putLong("since_$id", last).apply()
    }

    private fun soundUri(ctx: Context): android.net.Uri =
        android.net.Uri.parse("android.resource://${ctx.packageName}/${R.raw.zann_notif}")

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        // Suara channel tidak bisa diubah setelah dibuat, jadi channel lama diganti channel baru bersuara VIBELYS.
        nm.deleteNotificationChannel(OLD_CHANNEL_ID)
        val ch = NotificationChannel(CHANNEL_ID, ctx.getString(R.string.sync_channel), NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(
            soundUri(ctx),
            android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        nm.createNotificationChannel(ch)
    }
}

/** Cek siaran admin di latar belakang tiap 15 menit saat ada internet. */
class AccountSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        AccountSync.sync(force = false)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "zann-account-sync"

        fun schedule(context: Context) {
            val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
            val request = PeriodicWorkRequestBuilder<AccountSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
