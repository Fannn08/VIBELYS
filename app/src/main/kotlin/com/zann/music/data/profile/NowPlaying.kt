package com.zann.music.data.profile

import com.zann.music.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Status "sedang mendengarkan" untuk profil. Dikirim ke server saat lagu berganti atau jeda berubah,
 * dan diulang tiap 5 menit selama diputar. Server menganggap status kedaluwarsa setelah 10 menit.
 */
object NowPlaying {
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build() }
    private const val REFRESH_MS = 5 * 60_000L

    @Volatile private var lastKey: String? = null
    @Volatile private var lastAt: Long = 0L

    /** [title] null berarti berhenti memutar: status profil dihapus. */
    fun push(title: String?, artist: String?, paused: Boolean) {
        val now = System.currentTimeMillis()
        val key = if (title == null) "none" else "$title|$artist|$paused"
        if (key == lastKey && now - lastAt < REFRESH_MS) return
        lastKey = key
        lastAt = now
        val cred = AccountSync.credentials() ?: return
        val body = JSONObject().put("u", cred.username).put("s", cred.secret)
        if (title == null) body.put("clear", true)
        else body.put("title", title.take(120)).put("artist", (artist ?: "").take(120)).put("paused", paused)
        Thread {
            runCatching {
                val req = Request.Builder().url(BuildConfig.ANALYTICS_URL.trimEnd('/') + "/v1/presence/set")
                    .header("x-zann-key", BuildConfig.ANALYTICS_KEY).post(body.toString().toRequestBody(JSON)).build()
                client.newCall(req).execute().close()
            }
        }.start()
    }
}
