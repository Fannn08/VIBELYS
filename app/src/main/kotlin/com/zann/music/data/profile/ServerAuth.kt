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

/**
 * Membuktikan username + password ke server VIBELYS (admin-server, /v1/auth/login).
 * Password tidak dikirim: yang dikirim hanya rahasia sinkron turunan PBKDF2 ([ProfileStore.syncSecret]).
 */
object ServerAuth {
    sealed class Result {
        data class Ok(val username: String) : Result()
        object Wrong : Result()
        object NotFound : Result()
        object Locked : Result()
        object Unreachable : Result()
    }

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build() }

    suspend fun verify(username: String, password: String): Result {
        val base = BuildConfig.ANALYTICS_URL
        if (base.isBlank()) return Result.Unreachable
        val secret = ProfileStore.syncSecret(username, password)
        return withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().put("u", username.trim()).put("s", secret)
                val req = Request.Builder()
                    .url(base.trimEnd('/') + "/v1/auth/login")
                    .header("x-zann-key", BuildConfig.ANALYTICS_KEY)
                    .post(body.toString().toRequestBody(JSON))
                    .build()
                client.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) return@use Result.Unreachable
                    val o = JSONObject(r.body?.string().orEmpty())
                    when (o.optString("status")) {
                        "ok" -> Result.Ok(o.optString("username").ifBlank { username.trim() })
                        "wrong" -> Result.Wrong
                        "not_found" -> Result.NotFound
                        "locked" -> Result.Locked
                        else -> Result.Unreachable
                    }
                }
            }.getOrDefault(Result.Unreachable)
        }
    }
}
