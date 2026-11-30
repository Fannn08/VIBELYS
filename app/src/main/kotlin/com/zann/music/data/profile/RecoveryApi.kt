package com.zann.music.data.profile

import com.zann.music.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Hasil panggilan pemulihan. [error] kosong kalau sukses; kode: offline, bad_code, bad_email, too_soon, mail_not_configured, mail_failed. */
data class RecoveryResult(val ok: Boolean, val error: String = "", val json: JSONObject? = null)

/** Lupa password dan email pemulihan lewat server panel admin (admin-server). */
object RecoveryApi {
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }

    private suspend fun post(path: String, body: JSONObject): RecoveryResult = withContext(Dispatchers.IO) {
        if (BuildConfig.ANALYTICS_URL.isBlank()) return@withContext RecoveryResult(false, "offline")
        runCatching {
            val req = Request.Builder()
                .url(BuildConfig.ANALYTICS_URL.trimEnd('/') + path)
                .header("x-zann-key", BuildConfig.ANALYTICS_KEY)
                .post(body.toString().toRequestBody(JSON))
                .build()
            client.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                val j = runCatching { JSONObject(text) }.getOrNull()
                if (r.isSuccessful) RecoveryResult(true, "", j) else RecoveryResult(false, j?.optString("error").orEmpty().ifBlank { "offline" }, j)
            }
        }.getOrElse { RecoveryResult(false, "offline") }
    }

    private fun authed(extra: JSONObject.() -> Unit): JSONObject? {
        val c = AccountSync.credentials() ?: return null
        return JSONObject().put("u", c.username).put("s", c.secret).apply(extra)
    }

    /** Minta kode 6 digit dikirim ke email pemulihan akun (kalau ada). Jawabannya selalu ok. */
    suspend fun request(username: String) = post("/v1/recover/request", JSONObject().put("u", username.trim()))

    /** Kode benar (dari email atau admin): server menerima rahasia baru dari password baru. */
    suspend fun confirm(username: String, code: String, newSecret: String) =
        post("/v1/recover/confirm", JSONObject().put("u", username.trim()).put("code", code.trim()).put("s", newSecret))

    suspend fun emailStatus(): RecoveryResult = authed { }?.let { post("/v1/auth/email-status", it) } ?: RecoveryResult(false, "offline")
    suspend fun emailSet(email: String): RecoveryResult = authed { put("email", email.trim()) }?.let { post("/v1/auth/email-set", it) } ?: RecoveryResult(false, "offline")
    suspend fun emailVerify(code: String): RecoveryResult = authed { put("code", code.trim()) }?.let { post("/v1/auth/email-verify", it) } ?: RecoveryResult(false, "offline")
}
