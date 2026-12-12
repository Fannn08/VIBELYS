package com.zann.music.feature.spotify

import com.zann.engine.spotify.SpotifyClient
import com.zann.engine.spotify.SpotifyParsers
import com.zann.engine.spotify.SpotifyToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Web-player token langsung lewat HTTP (TOTP), cara yang dipakai VIBELYS 2.1.19. Jauh lebih cepat daripada
 * peramban tersembunyi, sehingga Canvas sempat dicari. Gagal apa pun = null (pemanggil memakai [HiddenTokenPage]).
 */
internal class SpotifyTotp(private val http: OkHttpClient) {
    private val client by lazy {
        http.newBuilder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).callTimeout(10, TimeUnit.SECONDS).build()
    }

    @Volatile private var nuance: Pair<String, Int>? = null
    @Volatile private var nuanceAt = 0L

    suspend fun fetch(spDc: String): SpotifyToken? =
        withContext(Dispatchers.IO) {
            try {
                val (secret, version) = nuance() ?: return@withContext null
                val serverTime = JSONObject(get(SERVER_TIME_URL, null)).getLong("serverTime")
                val code = totp(secret, serverTime)
                val body = get("$TOKEN_URL?reason=transport&productType=web-player&totp=$code&totpServer=$code&totpVer=$version", "sp_dc=$spDc")
                SpotifyParsers.tokenAnswer(body)?.takeIf { !it.anonymous }?.token
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }

    private fun nuance(): Pair<String, Int>? {
        nuance?.takeIf { System.currentTimeMillis() - nuanceAt < 5 * 60_000L }?.let { return it }
        val fresh =
            runCatching {
                val list = JSONArray(get(NUANCE_URL, null))
                (0 until list.length())
                    .mapNotNull { list.optJSONObject(it) }
                    .filter { it.optInt("v", 0) > 0 && it.optString("s").matches(Regex("^[A-Z2-7]+=*$")) }
                    .maxByOrNull { it.optInt("v") }
                    ?.let { it.getString("s") to it.getInt("v") }
            }.getOrNull()
        if (fresh != null) {
            nuance = fresh
            nuanceAt = System.currentTimeMillis()
        }
        return fresh ?: nuance
    }

    private fun get(url: String, cookie: String?): String {
        val b =
            Request.Builder().url(url)
                .header("User-Agent", SpotifyClient.DESKTOP_UA)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en")
        if (cookie != null) b.header("Cookie", cookie)
        client.newCall(b.build()).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
            return r.body?.string().orEmpty()
        }
    }

    private fun totp(secret: String, serverTimeSec: Long): String {
        val step = serverTimeSec / 30L
        val msg = ByteArray(8) { i -> (step shr (8 * (7 - i)) and 0xFF).toByte() }
        val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(base32(secret), "HmacSHA1")) }
        val hash = mac.doFinal(msg)
        val offset = hash.last().toInt() and 0x0F
        val code =
            ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
        return (code % 1_000_000).toString().padStart(6, '0')
    }

    private fun base32(input: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (c in input.uppercase().replace("=", "")) {
            val v = alphabet.indexOf(c)
            if (v < 0) continue
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    private companion object {
        const val TOKEN_URL = "https://open.spotify.com/api/token"
        const val SERVER_TIME_URL = "https://open.spotify.com/api/server-time"
        const val NUANCE_URL = "https://gist.githubusercontent.com/sonic-liberation/22ed9c6ba463899e933427f7de1f0eef/raw/nuances.json"
    }
}
