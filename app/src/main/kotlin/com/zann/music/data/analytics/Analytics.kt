package com.zann.music.data.analytics

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.zann.music.BuildConfig
import com.zann.music.data.settings.SettingsRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Statistik pemakaian anonim untuk panel admin (lihat folder admin-server).
 *
 * Yang dikirim: ID acak per instalasi (bukan akun / IMEI / iklan), versi app, versi Android, model HP,
 * bahasa, jumlah lagu diputar & fitur yang aktif sejak ping terakhir, dan stack trace crash.
 * Yang TIDAK dikirim: judul lagu, playlist, akun YouTube/Spotify/Discord, lokasi, nama.
 * Mati total jika ANALYTICS_URL kosong saat build, atau pengguna mematikannya di Pengaturan.
 */
object Analytics {
    private const val PREFS = "analytics"
    private const val MIN_PING_GAP_MS = 6 * 60 * 60 * 1000L
    private const val MAX_TRACE = 5500

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "analytics").apply { isDaemon = true } }
    private val client by lazy {
        OkHttpClient.Builder()
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null

    private val configured get() = BuildConfig.ANALYTICS_URL.isNotBlank()

    private fun enabled(): Boolean = configured && runCatching { SettingsRepository.current.analytics }.getOrDefault(false)

    /** Dipanggil sekali dari Application.onCreate setelah SettingsRepository.init. */
    fun init(context: Context) {
        if (!configured) return
        appContext = context.applicationContext
        prefs = appContext!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        io.execute { runCatching { flush() } }
    }

    /** Tambah hitungan sebuah aktivitas (mis. "plays", "zanntube_open"). Murah: hanya menulis ke SharedPreferences. */
    fun count(name: String, by: Int = 1) {
        val p = prefs ?: return
        if (!enabled()) return
        synchronized(this) {
            val o = JSONObject(p.getString("pending", "{}") ?: "{}")
            o.put(name, o.optInt(name, 0) + by)
            p.edit().putString("pending", o.toString()).apply()
        }
    }

    /** Dipanggil dari CrashLog: simpan ringkasan crash, dikirim saat app dibuka lagi. */
    fun recordCrash(context: Context, error: Throwable, trace: String) {
        if (!configured) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!runCatching { SettingsRepository.current.analytics }.getOrDefault(false)) return
        val o = JSONObject()
            .put("message", (error.javaClass.simpleName + ": " + (error.message ?: "")).take(300))
            .put("trace", trace.take(MAX_TRACE))
        p.edit().putString("crash", o.toString()).commit()
    }

    private fun installId(p: SharedPreferences): String =
        p.getString("id", null) ?: UUID.randomUUID().toString().also { p.edit().putString("id", it).apply() }

    private fun flush() {
        val p = prefs ?: return
        if (!enabled()) return
        val id = installId(p)
        // 1) crash yang tersimpan dari sesi sebelumnya
        p.getString("crash", null)?.let { raw ->
            val c = runCatching { JSONObject(raw) }.getOrNull()
            if (c != null) {
                c.put("id", id).put("v", BuildConfig.VERSION_NAME).put("sdk", Build.VERSION.SDK_INT)
                    .put("device", device())
                if (post("/v1/crash", c)) p.edit().remove("crash").apply() else return
            } else p.edit().remove("crash").apply()
        }
        // 2) ping, paling sering sekali per 6 jam
        val now = System.currentTimeMillis()
        if (now - p.getLong("last_ping", 0L) < MIN_PING_GAP_MS) return
        val pending = synchronized(this) { p.getString("pending", "{}") ?: "{}" }
        val s = SettingsRepository.current
        val flags = JSONObject()
            .put("discord", s.discordPresence)
            .put("autoupdate", s.autoUpdateCheck)
            .put("lyrics_translate", s.lyricsTranslate)
            .put("crossfade", s.crossfade)
        val body = JSONObject()
            .put("id", id)
            .put("v", BuildConfig.VERSION_NAME)
            .put("vc", BuildConfig.VERSION_CODE)
            .put("sdk", Build.VERSION.SDK_INT)
            .put("device", device())
            .put("lang", Locale.getDefault().toLanguageTag())
            .put("events", JSONObject(pending))
            .put("flags", flags)
        if (post("/v1/ping", body)) {
            synchronized(this) {
                // kurangi yang sudah terkirim, simpan yang bertambah selama request berjalan
                val sent = JSONObject(pending)
                val cur = JSONObject(p.getString("pending", "{}") ?: "{}")
                val rest = JSONObject()
                cur.keys().forEach { k ->
                    val left = cur.optInt(k, 0) - sent.optInt(k, 0)
                    if (left > 0) rest.put(k, left)
                }
                p.edit().putString("pending", rest.toString()).putLong("last_ping", now).apply()
            }
        }
    }

    private fun device(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(60)

    private fun post(path: String, body: JSONObject): Boolean = runCatching {
        val req = Request.Builder()
            .url(BuildConfig.ANALYTICS_URL.trimEnd('/') + path)
            .header("x-zann-key", BuildConfig.ANALYTICS_KEY)
            .post(body.toString().toRequestBody(JSON))
            .build()
        client.newCall(req).execute().use { it.isSuccessful }
    }.getOrDefault(false)
}
