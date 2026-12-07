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
import com.zann.music.data.stats.activeDates
import com.zann.music.data.stats.songsPlayed
import com.zann.music.data.stats.totalMs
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

    private val _friendRequests = MutableStateFlow<List<String>>(emptyList())
    /** Username yang sedang mengirim permintaan pertemanan ke akun aktif (untuk lencana di menu Teman). */
    val friendRequests: StateFlow<List<String>> = _friendRequests.asStateFlow()

    private val _openFriends = MutableStateFlow(false)
    /** true = notifikasi permintaan teman diketuk; layar utama membuka halaman Teman lalu memanggil [consumeOpenFriends]. */
    val openFriends: StateFlow<Boolean> = _openFriends.asStateFlow()
    fun requestOpenFriends() { _openFriends.value = true }
    fun consumeOpenFriends() { _openFriends.value = false }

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
            // Akun baru di HP ini (instal ulang / HP baru / masuk lewat server): profil lokal masih kosong. Pulihkan dari server
            // dulu, dan JANGAN kirim profil kosong itu ke server (dulu inilah yang menimpa bio, favorit, dll. jadi kosong).
            val restorePending = p.getBoolean("restore_$id", false)
            val body = JSONObject()
                .put("u", profile.username)
                .put("s", secretFor(p, id))
                .put("since", since)
                .put("id", installId(p))
                .put("v", BuildConfig.VERSION_NAME)
                .put("device", "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(60))
            if (!restorePending) body.put("p", publicProfile())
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
                    val oldGrants = ProfileExtras.data.value
                    applyGrants(json.optJSONObject("grants"))
                    if (json.has("owner")) ProfileExtras.setOwner(json.optBoolean("owner"))
                    // Notifikasi 3: hadiah baru dari owner (HP baru yang baru dipulihkan tidak dianggap hadiah).
                    runCatching { notifyGifts(ctx, p, id, oldGrants, skip = restorePending) }
                    if (restorePending) {
                        val done = runCatching { ProfileRestore.run(ctx, p, id, profile.username, secretFor(p, id), client) }.getOrDefault(false)
                        if (done) p.edit().remove("restore_$id").apply()
                    }
                    showNotifications(ctx, p, id, since, json)
                    handleFriendRequests(ctx, p, id, json)
                    runCatching { handleSocialAlerts(ctx, p, id, json.optJSONObject("alerts")) }
                    runCatching { com.zann.music.push.PushRegistrar.ensureRegistered() }
                    runCatching { syncAvatar(ctx, p, id, profile.username) }
                    runCatching { syncBanner(ctx, p, id, profile.username) }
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
            .put("bio", d.bio).put("banner", d.bannerPreset).put("effect", d.effect.key).put("fx", d.fx.key).put("cfx", d.cfx.key).put("frm", d.frame.key).put("cvr", d.cover.key).put("public", d.publicProfile).put("showl", d.showListening)
            .put("stats", publicStats())
            .put("pinned", org.json.JSONArray(d.pinned))
            .put("favorites", org.json.JSONArray().also { a -> d.favorites.forEach { f -> a.put(JSONObject().put("id", f.id).put("title", f.title).put("artist", f.artist).put("thumbnail", f.thumbnail ?: "")) } })
    }

    /** Ringkasan statistik dengar yang tampil di profil publik (tanpa judul lagu). */
    private fun publicStats(): JSONObject = runCatching {
        val snap = com.zann.music.data.stats.ListeningStats.snapshot.value
        val today = java.time.LocalDate.now()
        val info = com.zann.music.data.stats.StreakCalculator.compute(snap.activeDates(), today)
        val month = snap.days.filter { it.key.month == today.month && it.key.year == today.year }.values.sumOf { it.ms }
        JSONObject().put("time_ms", snap.totalMs(null)).put("songs", snap.songsPlayed(null))
            .put("streak", info.current).put("best", info.longest).put("month_ms", month)
    }.getOrDefault(JSONObject())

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
            checkColor = g.optString("check_color", ""),
        )
        // API Streak dari owner. Kunci "flame" ada = server yang menentukan (null = dicabut); tidak ada = server lama, biarkan.
        if (g.has("flame")) ProfileExtras.applyFlame(FlameGrant.fromJson(g.optJSONObject("flame")))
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
                // Foto profil pengirim (mis. ZANN) sebagai ikon besar; kalau gagal dimuat, notifikasi tetap tampil.
                val fromName = n.optString("from").takeIf { it.isNotBlank() && it != "null" }
                val avatar = fromName?.let { loadAvatarBitmap(com.zann.music.data.friends.FriendsApi.avatarUrl(it, n.optLong("from_av"))) }
                val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_update)
                    .setContentTitle(n.optString("title"))
                    .setContentText(n.optString("body"))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(n.optString("body")))
                    .setContentIntent(pending)
                    .setSound(soundUri(ctx))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .apply { if (avatar != null) setLargeIcon(avatar) }
                    .build()
                runCatching { NotificationManagerCompat.from(ctx).notify(10_000 + (n.optLong("id") % 50_000).toInt(), notif) }
            }
        }
        p.edit().putLong("since_$id", last).apply()
    }

    /**
     * Unduh foto profil lalu dipotong bulat (untuk ikon notifikasi). Dipanggil dari sinkron di IO.
     * Mengembalikan null kalau tidak ada URL atau gagal dimuat.
     */
    private fun loadAvatarBitmap(url: String?): android.graphics.Bitmap? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val raw = java.net.URL(url).openStream().use { android.graphics.BitmapFactory.decodeStream(it) }
                ?: return@runCatching null
            val side = minOf(raw.width, raw.height)
            val out = android.graphics.Bitmap.createBitmap(256, 256, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            canvas.drawCircle(128f, 128f, 128f, paint)
            paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
            val src = android.graphics.Rect(
                (raw.width - side) / 2, (raw.height - side) / 2, (raw.width + side) / 2, (raw.height + side) / 2,
            )
            canvas.drawBitmap(raw, src, android.graphics.Rect(0, 0, 256, 256), paint)
            out
        }.getOrNull()
    }

    /** Notifikasi saat ada pengguna yang mengirim permintaan pertemanan. Tiap permintaan hanya diberitahukan sekali. */
    @SuppressLint("MissingPermission")
    private fun handleFriendRequests(ctx: Context, p: SharedPreferences, id: String, json: JSONObject) {
        val arr = json.optJSONArray("friend_requests") ?: return
        val names = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("username")?.takeIf { n -> n.isNotBlank() } }
        _friendRequests.value = names
        val seenKey = "friend_seen_$id"
        val firstRun = !p.contains(seenKey)
        val seen = p.getStringSet(seenKey, emptySet()).orEmpty()
        val fresh = names.filter { it !in seen }
        // Simpan juga yang sudah tidak menunggu lagi dibuang dari daftar, supaya permintaan ulang nanti tetap diberitahukan.
        p.edit().putStringSet(seenKey, names.toSet()).apply()
        if (fresh.isEmpty()) return
        val single = !(firstRun || fresh.size > 1)
        val (title, body) = when {
            !single -> "Permintaan pertemanan" to "${names.size} orang ingin berteman denganmu. Ketuk untuk melihat."
            else -> "Permintaan pertemanan" to "${com.zann.music.data.contacts.ContactNames.display(fresh.first())} (@${fresh.first()}) ingin berteman denganmu."
        }
        // Ketuk -> halaman Teman, bagian "Permintaan masuk" (di sana ada tombol Terima / Tolak).
        com.zann.music.data.notify.SocialNotifier.notify(
            ctx, com.zann.music.data.notify.SocialNotifier.Kind.FRIEND_REQUEST, 9_900, title, body,
            com.zann.music.data.notify.DeepLink.Target(com.zann.music.data.notify.DeepLink.Type.FRIEND_REQUESTS),
            avatarUser = if (single) fresh.first() else "",
            largeIcon = if (single) avatarFor(fresh.first()) else null,
        )
    }

    // ------------------------------------------------------------------------------------------------
    // Notifikasi sosial (fase 3). Server mengirim keadaan terkini lewat sync; aplikasi yang memutuskan apa yang baru
    // (disimpan di SharedPreferences per akun), jadi tidak ada notifikasi ganda. Permintaan pertemanan sudah ada sejak dulu.
    //   1. Pesan baru (teks / foto / pesan suara)   2. Permintaan pertemananmu diterima   3. Hadiah baru dari owner
    //   4. Streak chat hampir putus                 5. Streak chat naik tonggak (3, 7, 14, 30, 50, 100, 200, 365 hari)
    // Saat aplikasi terbuka, notifikasi tampil sebagai banner in-app + suara (lihat SocialNotifier), bukan notifikasi sistem. Sinkron berjalan tiap beberapa detik saat aplikasi
    // terbuka dan tiap 15 menit di latar belakang (WorkManager), jadi di latar belakang notifikasi bisa tertunda sampai 15 menit.
    // ------------------------------------------------------------------------------------------------

    private val STREAK_MILESTONES = setOf(3, 7, 14, 30, 50, 100, 200, 365)

    /** Foto profil bulat untuk ikon notifikasi; hanya diunduh saat app tidak terbuka (banner in-app memuatnya sendiri). */
    private fun avatarFor(username: String): android.graphics.Bitmap? =
        if (com.zann.music.ui.island.IslandOverlayService.activityVisible.value) null
        else loadAvatarBitmap(com.zann.music.data.friends.FriendsApi.avatarUrl(username, 1L))

    /** Notifikasi sosial dengan tujuan deep link (ketuk -> langsung ke room chat / halaman terkait). */
    private fun postSocial(
        ctx: Context, kind: com.zann.music.data.notify.SocialNotifier.Kind, notifId: Int, title: String, body: String,
        target: com.zann.music.data.notify.DeepLink.Target,
    ) {
        com.zann.music.data.notify.SocialNotifier.notify(
            ctx, kind, notifId, title, body, target,
            avatarUser = target.user, largeIcon = if (target.user.isNotBlank()) avatarFor(target.user) else null,
        )
    }

    /** Notifikasi umum tanpa tujuan khusus (hadiah owner): ketuk membuka halaman Teman seperti sebelumnya. */
    @SuppressLint("MissingPermission")
    private fun postAlert(ctx: Context, notifId: Int, title: String, body: String, requestCode: Int) {
        val canPost = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!canPost) return
        ensureChannel(ctx)
        val open = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("open_friends", true)
        val pending = PendingIntent.getActivity(ctx, requestCode, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending).setSound(soundUri(ctx))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(notifId, notif) }
    }

    private fun idFor(base: Int, name: String): Int = base + (name.lowercase().hashCode() and 0x3FF)

    private fun handleSocialAlerts(ctx: Context, p: SharedPreferences, id: String, a: JSONObject?) {
        if (a == null) return
        val foreground = com.zann.music.ui.island.IslandOverlayService.activityVisible.value
        // Sinkron pertama setelah fitur ini ada hanya mencatat keadaan, supaya tidak ada banjir notifikasi lama.
        val first = !p.getBoolean("alerts_init_$id", false)
        val ed = p.edit()

        // 1. Pesan baru: satu notifikasi per pengirim, dengan pratinjau pesan terakhir.
        a.optJSONArray("chat_unread")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val from = o.optString("from").takeIf { it.isNotBlank() } ?: continue
                val lastId = o.optLong("last_id")
                val key = "chat_last_${id}_${from.lowercase()}"
                if (lastId <= p.getLong(key, 0L)) continue
                ed.putLong(key, lastId)
                if (first) continue
                val n = o.optInt("count", 1)
                // Nama kontak lokal dipakai kalau ada. Saat app terbuka, banner + suara in-app (kecuali room-nya sedang dibuka).
                val shown = com.zann.music.data.contacts.ContactNames.display(from)
                postSocial(
                    ctx, com.zann.music.data.notify.SocialNotifier.Kind.MESSAGE, idFor(70_000, from),
                    if (n > 1) "$shown ($n pesan baru)" else shown, o.optString("preview").ifBlank { "Pesan baru" },
                    com.zann.music.data.notify.DeepLink.Target(com.zann.music.data.notify.DeepLink.Type.CHAT, from),
                )
            }
        }

        // 2. Permintaan pertemananmu diterima.
        a.optJSONArray("friend_accepted")?.let { arr ->
            val seenKey = "friend_acc_seen_$id"
            val seen = p.getStringSet(seenKey, emptySet()).orEmpty()
            val now = HashSet<String>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("username").takeIf { it.isNotBlank() } ?: continue
                val mark = name.lowercase() + "|" + o.optString("ts")
                now.add(mark)
                if (mark in seen || first) continue
                postSocial(
                    ctx, com.zann.music.data.notify.SocialNotifier.Kind.FRIEND_ACCEPTED, idFor(71_000, name),
                    "Permintaan diterima \uD83C\uDF89", "${com.zann.music.data.contacts.ContactNames.display(name)} (@$name) menerima permintaan pertemananmu. Sekarang kalian bisa chat!",
                    com.zann.music.data.notify.DeepLink.Target(com.zann.music.data.notify.DeepLink.Type.CHAT, name),
                )
            }
            ed.putStringSet(seenKey, now)
        }

        // 4 + 5. Streak chat.
        a.optJSONArray("streaks")?.let { arr ->
            val hour = java.time.LocalTime.now().hour
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val buddy = o.optString("with").takeIf { it.isNotBlank() } ?: continue
                val count = o.optInt("count")
                val day = o.optString("day")
                // 4. Hampir putus: streak masih hidup, hari ini belum kamu isi, sudah sore. Sekali sehari per teman.
                val warnKey = "streak_warn_${id}_${buddy.lowercase()}"
                if (!o.optBoolean("done_today") && !o.optBoolean("me_today") && hour >= 18 && p.getString(warnKey, "") != day) {
                    ed.putString(warnKey, day)
                    if (!first && !foreground) postSocial(ctx, com.zann.music.data.notify.SocialNotifier.Kind.OTHER, idFor(73_000, buddy), "Streak hampir putus \u23F3", "Streak \uD83D\uDD25$count hari dengan ${com.zann.music.data.contacts.ContactNames.display(buddy)} putus kalau hari ini kamu belum kirim pesan.", com.zann.music.data.notify.DeepLink.Target(com.zann.music.data.notify.DeepLink.Type.CHAT, buddy))
                }
                // 5. Tonggak streak: sekali untuk tiap angka.
                val msKey = "streak_ms_${id}_${buddy.lowercase()}"
                if (o.optBoolean("done_today") && count in STREAK_MILESTONES && count > p.getInt(msKey, 0)) {
                    ed.putInt(msKey, count)
                    if (!first && !foreground) postSocial(ctx, com.zann.music.data.notify.SocialNotifier.Kind.OTHER, idFor(74_000, buddy), "Streak \uD83D\uDD25$count hari!", "Kamu dan ${com.zann.music.data.contacts.ContactNames.display(buddy)} sudah chat $count hari berturut-turut. Pertahankan!", com.zann.music.data.notify.DeepLink.Target(com.zann.music.data.notify.DeepLink.Type.CHAT, buddy))
                }
            }
        }
        ed.putBoolean("alerts_init_$id", true).apply()
    }

    /** Nama ramah untuk kunci hadiah dari owner; null kalau bukan sesuatu yang dipamerkan (mis. kunci tidak dikenal). */
    private fun giftName(key: String): String? {
        ProfileFx.entries.firstOrNull { it != ProfileFx.NONE && it.grantKey == key }?.let { return "Animasi ${it.label}" }
        AvatarFrame.entries.firstOrNull { it != AvatarFrame.NONE && it.grantKey == key }?.let { return "Bingkai ${it.label}" }
        ProfileCover.entries.firstOrNull { it != ProfileCover.NONE && it.grantKey == key }?.let { return "Sampul ${it.label}" }
        NameEffect.entries.firstOrNull { it != NameEffect.NONE && it.key == key }?.let { return "Efek nama ${it.label ?: it.key}" }
        return null
    }

    private fun badgeName(ctx: Context, key: String): String {
        val rid = ctx.resources.getIdentifier("badge_$key", "string", ctx.packageName)
        return "Badge " + if (rid != 0) ctx.getString(rid) else key
    }

    /** 3. Hadiah dari owner: dibandingkan dengan hak sebelum sinkron ini. */
    private fun notifyGifts(ctx: Context, p: SharedPreferences, id: String, old: ProfileData, skip: Boolean) {
        val now = ProfileExtras.data.value
        val initKey = "gift_init_$id"
        if (!p.getBoolean(initKey, false)) { p.edit().putBoolean(initKey, true).apply(); return }
        if (skip) return
        val names = ArrayList<String>()
        (now.grantedEffects - old.grantedEffects).sorted().mapNotNullTo(names) { giftName(it) }
        (now.grantedBadges - old.grantedBadges).sorted().mapTo(names) { badgeName(ctx, it) }
        if (now.checkColor.isNotBlank() && now.checkColor != old.checkColor && now.verified) names.add("Warna centang baru")
        now.flame?.let { f -> if (f != old.flame) names.add("API Streak ${f.value}") }
        if (now.tags.map { it.name to it.color }.toSet() != old.tags.map { it.name to it.color }.toSet() && now.tags.isNotEmpty() && old.tags.isNotEmpty()) names.add("Tag nama diperbarui")
        if (names.isEmpty()) return
        val shown = names.take(3).joinToString(", ") + if (names.size > 3) " dan ${names.size - 3} lainnya" else ""
        postAlert(ctx, 72_000, "Hadiah baru dari owner \uD83C\uDF81", "Kamu mendapat: $shown. Buka Edit Profil untuk memakainya.", 7007)
    }

    /** Unggah foto profil (kecil) ke server supaya pengguna lain bisa melihatnya. Hanya saat fotonya berubah. */
    private fun syncAvatar(ctx: Context, p: SharedPreferences, id: String, username: String) {
        val d = ProfileExtras.data.value
        val shown = d.hasAvatar && d.publicProfile
        val marker = if (shown) "v${d.imageVersion}" else "none"
        val sentKey = "avatar_sent_$id"
        val prev = p.getString(sentKey, null)
        if (prev == marker) return
        val cred = credentials() ?: return
        val body = JSONObject().put("u", cred.username).put("s", cred.secret)
        if (shown) {
            val file = ProfileExtras.avatarFile(ctx)
            if (!file.isFile) return
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.path, opts)
            var sample = 1
            while (opts.outWidth / sample > 512) sample *= 2
            val bmp = android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
            val side = minOf(bmp.width, bmp.height)
            val square = android.graphics.Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
            val small = android.graphics.Bitmap.createScaledBitmap(square, 192, 192, true)
            var q = 78
            var b64: String
            do {
                val out = java.io.ByteArrayOutputStream()
                small.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, out)
                b64 = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
                q -= 12
            } while (b64.length > 88_000 && q > 20)
            if (b64.length > 88_000) return
            body.put("img", b64)
        } else {
            // Tidak pernah mengunggah apa pun: tidak perlu menghubungi server.
            if (prev == null) { p.edit().putString(sentKey, marker).apply(); return }
            body.put("clear", true)
        }
        val ok = runCatching {
            val req = Request.Builder().url(BuildConfig.ANALYTICS_URL.trimEnd('/') + "/v1/avatar/set")
                .header("x-zann-key", BuildConfig.ANALYTICS_KEY).post(body.toString().toRequestBody(JSON)).build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
        if (ok) p.edit().putString(sentKey, marker).apply()
    }

    /**
     * Sampul foto kustom ikut diunggah (seperti foto profil) agar pengguna lain bisa melihatnya.
     * Dilewati kalau tidak berubah. Sampul preset tidak perlu diunggah karena gambarnya ada di app.
     */
    private fun syncBanner(ctx: Context, p: SharedPreferences, id: String, username: String) {
        val d = ProfileExtras.data.value
        // Sampul foto maupun video ikut diunggah supaya terlihat oleh semua orang (bukan hanya akun sendiri).
        // Video: server hanya menerima gambar, jadi yang diunggah adalah bingkai pertama video sebagai poster.
        val shown = d.hasBanner
        val marker = if (shown) "v${d.imageVersion}${if (d.bannerVideo) "v" else ""}" else "none"
        val sentKey = "banner_sent_$id"
        val prev = p.getString(sentKey, null)
        if (prev == marker) return
        val cred = credentials() ?: return
        val body = JSONObject().put("u", cred.username).put("s", cred.secret)
        if (shown) {
            // Sampul foto/preset menghapus video lama di server; sampul video mengunggah videonya setelah poster.
            body.put("novideo", !d.bannerVideo)
            val bytes: ByteArray = if (d.bannerVideo) {
                val vf = ProfileExtras.bannerVideoFile(ctx)
                if (!vf.isFile) return
                com.zann.music.ui.components.SafeBannerVideo.posterJpeg(vf, 720) ?: return
            } else {
                val file = ProfileExtras.bannerFile(ctx)
                if (!file.isFile) return
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(file.path, opts)
                var sample = 1
                while (opts.outWidth / sample > 1440) sample *= 2
                val bmp = android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
                val w = 720
                val h = (bmp.height.toLong() * w / bmp.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
                val small = android.graphics.Bitmap.createScaledBitmap(bmp, w, h, true)
                val out = java.io.ByteArrayOutputStream()
                small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out)
                out.toByteArray()
            }
            var q = 80
            var b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            if (b64.length > 150_000) {
                // Terlalu besar: kompres ulang dengan kualitas menurun.
                val src = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
                do {
                    q -= 12
                    val out = java.io.ByteArrayOutputStream()
                    src.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, out)
                    b64 = android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
                } while (b64.length > 150_000 && q > 20)
            }
            if (b64.length > 150_000) return
            body.put("img", b64)
        } else {
            if (prev == null) { p.edit().putString(sentKey, marker).apply(); return }
            body.put("clear", true)
        }
        var ok = runCatching {
            val req = Request.Builder().url(BuildConfig.ANALYTICS_URL.trimEnd('/') + "/v1/banner/set")
                .header("x-zann-key", BuildConfig.ANALYTICS_KEY).post(body.toString().toRequestBody(JSON)).build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
        if (ok && shown && d.bannerVideo) ok = uploadBannerVideo(ctx, cred.username, cred.secret)
        if (ok) p.edit().putString(sentKey, marker).apply()
    }

    private const val VIDEO_MAX_BYTES = 6_000_000L
    private const val VIDEO_CHUNK_BYTES = 450_000

    /**
     * Mengunggah video sampul berpotong-potong (<= ~6 MB) supaya pengunjung profil melihat video yang bergerak,
     * bukan hanya poster. Video terlalu besar tetap tampil sebagai poster (dianggap selesai agar tidak diulang terus).
     * Pengunjung baru melihat video baru setelah potongan terakhir diterima server.
     */
    private fun uploadBannerVideo(ctx: Context, username: String, secret: String): Boolean {
        val file = ProfileExtras.bannerVideoFile(ctx)
        if (!file.isFile) return false
        if (file.length() > VIDEO_MAX_BYTES) return true
        val total = ((file.length() + VIDEO_CHUNK_BYTES - 1) / VIDEO_CHUNK_BYTES).toInt().coerceAtLeast(1)
        val ver = System.currentTimeMillis()
        return runCatching {
            file.inputStream().use { input ->
                val buf = ByteArray(VIDEO_CHUNK_BYTES)
                for (idx in 0 until total) {
                    var read = 0
                    while (read < VIDEO_CHUNK_BYTES) {
                        val n = input.read(buf, read, VIDEO_CHUNK_BYTES - read)
                        if (n < 0) break
                        read += n
                    }
                    if (read <= 0) return@runCatching false
                    val chunk = JSONObject().put("u", username).put("s", secret)
                        .put("ver", ver).put("idx", idx).put("total", total)
                        .put("data", android.util.Base64.encodeToString(buf, 0, read, android.util.Base64.NO_WRAP))
                    val req = Request.Builder().url(BuildConfig.ANALYTICS_URL.trimEnd('/') + "/v1/banner/video")
                        .header("x-zann-key", BuildConfig.ANALYTICS_KEY).post(chunk.toString().toRequestBody(JSON)).build()
                    val sent = client.newCall(req).execute().use { it.isSuccessful }
                    if (!sent) return@runCatching false
                }
                true
            }
        }.getOrDefault(false)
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
