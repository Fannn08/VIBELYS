package com.zann.music.feature.canvas

import android.content.Context
import android.util.Log
import com.zann.engine.spotify.SpotifyException
import com.zann.engine.spotify.SpotifyWebPlayer
import com.zann.engine.spotify.isRetiredQuery
import com.zann.music.feature.spotify.SpotifySession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.resume

/**
 * Cara VIBELYS 2.1.19 mengambil Canvas Spotify, dipindahkan apa adanya ke 3.0.0 (SpotifyAccount.canvasFor di 2.1.19):
 *
 *  1. token web-player lewat HTTP biasa: `server-time` + kode TOTP + cookie `sp_dc` ke `open.spotify.com/api/token`
 *     (rahasia TOTP dibaca dari daftar "nuances", disimpan ke disk supaya tetap ada saat daftar tidak terjangkau);
 *  2. kueri GraphQL `searchTracks` (cadangan: `searchDesktop`) untuk mencari lagunya, dinilai judul + artis + durasi;
 *  3. kueri GraphQL `canvas` untuk lagu terbaik; hanya klip mp4 yang dipakai.
 *
 * Tidak memakai peramban tersembunyi, client token, ataupun batas waktu pendek jalur Canvas lama; semua kunci kueri
 * yang dicabut dibaca ulang dari bundel web-player (paling sering sekali per 10 menit).
 *
 * Cookie hanya dikirim lewat https ke spotify.com dan tidak pernah mengikuti pengalihan; tidak ada yang dicatat ke log.
 */
internal class ClassicSpotify(
    context: Context,
    http: OkHttpClient,
    private val session: SpotifySession,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // permintaan dengan cookie/token: tanpa pengalihan
    private val strict: OkHttpClient =
        http.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(40, TimeUnit.SECONDS)
            .build()

    // bacaan tanpa kredensial (daftar nuances, halaman dan bundel web-player)
    private val open: OkHttpClient =
        http.newBuilder()
            .followRedirects(true)
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()

    private val tokenLock = Mutex()

    @Volatile private var token: String? = null

    @Volatile private var tokenExpires = 0L

    @Volatile private var tokenAccount: String? = null

    @Volatile private var nuance: Pair<String, Int>? = null

    @Volatile private var nuanceAt = 0L

    private val liveHashes = ConcurrentHashMap(HASHES)

    @Volatile private var hashesRefreshedAt = 0L

    /** User agent GraphQL, dipilih sekali per proses seperti 2.1.19. */
    private val gqlUserAgent: String by lazy {
        val os = listOf("Windows NT 10.0; Win64; x64", "Macintosh; Intel Mac OS X 10_15_7", "X11; Linux x86_64").random()
        "Mozilla/5.0 ($os) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${140 - (0..4).random()}.0.${(0..499).random()}.0 Safari/537.36"
    }

    /** Lupa token (akun diganti atau keluar). */
    fun forget() {
        token = null
        tokenExpires = 0L
        tokenAccount = null
    }

    /**
     * Alamat klip Canvas untuk sebuah lagu, atau null bila lagunya tidak punya Canvas (atau tidak ada yang cocok).
     * Gagal (jaringan, token, kunci kueri) dilempar sebagai [SpotifyException], supaya "tidak ada" tidak tercatat salah.
     */
    suspend fun canvasFor(title: String, artist: String, durationMs: Long): String? {
        if (session.cookie() == null) throw SpotifyException.SignInExpired()
        val uris = searchUris(title, artist, durationMs)
        for (uri in uris.take(MAX_CANDIDATES)) {
            val url = parseCanvas(query("canvas", JSONObject().put("trackUri", uri))) ?: continue
            return url
        }
        return null
    }

    // ---------------------------------------------------------------- pencarian

    private suspend fun searchUris(title: String, artist: String, durationMs: Long): List<String> {
        val term = "$title $artist".trim()
        var changed: SpotifyException? = null
        for ((op, vars) in searchOps(term)) {
            try {
                return rankTracks(query(op, vars), title, artist, durationMs)
            } catch (e: SpotifyException.Changed) {
                changed = e
            }
        }
        throw changed ?: SpotifyException.Failed("search")
    }

    private fun searchOps(term: String): List<Pair<String, JSONObject>> =
        listOf(
            "searchTracks" to
                JSONObject()
                    .put("searchTerm", term)
                    .put("offset", 0).put("limit", 8).put("numberOfTopResults", 5)
                    .put("includeAudiobooks", false).put("includePreReleases", false)
                    .put("includeLocalConcertsField", false).put("includeAuthors", false),
            "searchDesktop" to
                JSONObject()
                    .put("searchTerm", term)
                    .put("offset", 0).put("limit", 10).put("numberOfTopResults", 5)
                    .put("includeAudiobooks", false).put("includeArtistHasConcertsField", false)
                    .put("includePreReleases", false).put("includeLocalConcertsField", false)
                    .put("includeAuthors", false),
        )

    /** Lagu yang cukup cocok, terbaik dulu. */
    internal fun rankTracks(json: JSONObject, title: String, artist: String, durationMs: Long): List<String> {
        val items =
            json.optJSONObject("data")?.optJSONObject("searchV2")?.optJSONObject("tracksV2")?.optJSONArray("items")
                ?: return emptyList()
        val scored = ArrayList<Pair<String, Int>>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i)?.optJSONObject("item") ?: continue
            val t = item.optJSONObject("data") ?: item
            val uri = t.optString("uri").takeIf { it.startsWith("spotify:track:") } ?: continue
            val artists = t.optJSONObject("artists")?.optJSONArray("items")
            val names = (0 until (artists?.length() ?: 0)).mapNotNull { artists?.optJSONObject(it)?.optJSONObject("profile")?.optString("name") }
            val ms =
                t.optJSONObject("duration")?.optLong("totalMilliseconds")
                    ?: t.optJSONObject("trackDuration")?.optLong("totalMilliseconds")
                    ?: 0L
            val score = ClassicMatch.score(title, artist, t.optString("name"), names.joinToString(", "), durationMs, ms)
            if (score >= MIN_SCORE) scored += uri to score
        }
        return scored.sortedByDescending { it.second }.map { it.first }.distinct()
    }

    /** Klip Canvas dari jawaban `canvas`; gambar diam dan berkas selain mp4 dilewati. */
    internal fun parseCanvas(json: JSONObject): String? {
        val canvas = json.optJSONObject("data")?.optJSONObject("trackUnion")?.optJSONObject("canvas") ?: return null
        val type = canvas.optString("type")
        val url = canvas.optString("url").takeIf { it.startsWith("https://") } ?: return null
        if ("IMAGE" in type.uppercase() || !url.substringBefore('?').endsWith(".mp4")) return null
        return url
    }

    // ---------------------------------------------------------------- kueri GraphQL

    private suspend fun query(operation: String, variables: JSONObject): JSONObject =
        try {
            queryOnce(operation, variables)
        } catch (e: SpotifyException.Changed) {
            if (!refreshHashes()) throw e
            queryOnce(operation, variables)
        }

    private suspend fun queryOnce(operation: String, variables: JSONObject): JSONObject {
        var last: SpotifyException? = null
        for (attempt in 0 until 3) {
            val access = accessToken()
            val body = gqlBody(operation, variables).toString().toRequestBody("application/json; charset=UTF-8".toMediaType())
            val request =
                Request.Builder().url(GQL_URL).post(body)
                    .header("Authorization", "Bearer $access")
                    .header("User-Agent", gqlUserAgent)
                    .header("app-platform", "WebPlayer")
                    .header("Origin", "https://open.spotify.com")
                    .header("Referer", "https://open.spotify.com/")
                    .header("Accept", "application/json")
                    .header("Accept-Language", Locale.getDefault().toLanguageTag())
                    .build()
            val r = exchange(strict, request)
            when {
                r.code == 401 -> {
                    forget()
                    last = SpotifyException.Unauthorized()
                }
                r.code == 429 -> {
                    last = SpotifyException.Busy()
                    if (attempt < 2) delay((r.retryAfter ?: (2L * (attempt + 1))).coerceIn(1L, 6L) * 1000)
                }
                r.code == 412 -> throw SpotifyException.Changed("Spotify mengubah $operation")
                r.code !in 200..299 -> {
                    if (isRetiredQuery(r.body)) throw SpotifyException.Changed("Spotify mengubah $operation")
                    throw SpotifyException.Failed("HTTP ${r.code}")
                }
                else -> {
                    val json = runCatching { JSONObject(r.body) }.getOrElse { throw SpotifyException.Changed("jawaban tidak terbaca") }
                    val error = json.optJSONArray("errors")?.optJSONObject(0)?.optString("message")
                    if (error != null && "PersistedQueryNotFound" in error) throw SpotifyException.Changed("Spotify mengubah $operation")
                    if (error != null && json.optJSONObject("data") == null) throw SpotifyException.Failed("galat GraphQL")
                    return json
                }
            }
        }
        throw last ?: SpotifyException.Failed("permintaan gagal")
    }

    private fun gqlBody(operation: String, variables: JSONObject): JSONObject =
        JSONObject()
            .put("variables", variables)
            .put("operationName", operation)
            .put(
                "extensions",
                JSONObject().put("persistedQuery", JSONObject().put("version", 1).put("sha256Hash", liveHashes[operation] ?: HASHES.getValue(operation))),
            )

    /**
     * Membaca ulang kunci kueri dari bundel web-player (tiga kata `"nama","query","<sha256>"`): bundel utama dulu, lalu
     * potongan pencarian dan pustaka. Paling sering sekali per 10 menit. True bila ada kunci yang berubah.
     */
    private suspend fun refreshHashes(): Boolean {
        if (System.currentTimeMillis() - hashesRefreshedAt < 10 * 60_000L) return false
        hashesRefreshedAt = System.currentTimeMillis()
        return runCatching {
            val front = SpotifyWebPlayer.parseFront(get("https://open.spotify.com/", mapOf("Accept" to "text/html")))
            val main = front.scripts.firstOrNull { it.contains("/web-player.") } ?: return@runCatching false
            val mainJs = get(main)
            val found = HashMap<String, String>()
            found += SpotifyWebPlayer.queryIds(mainJs)
            var budget = 12L * 1024 * 1024 - mainJs.length
            for (url in SpotifyWebPlayer.bundlesToRead(front, mainJs).filter { it != main }) {
                if (budget <= 0) break
                val js = runCatching { get(url) }.getOrNull() ?: continue
                budget -= js.length
                for ((op, hash) in SpotifyWebPlayer.queryIds(js)) found.putIfAbsent(op, hash)
            }
            var changed = false
            for ((op, hash) in found) {
                if (op in HASHES && liveHashes[op] != hash) {
                    liveHashes[op] = hash
                    changed = true
                }
            }
            Log.i(TAG, "kunci kueri dibaca ulang: ${found.size}")
            changed
        }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException) throw it
            Log.w(TAG, "kunci kueri gagal dibaca ulang: ${it.javaClass.simpleName}")
            false
        }
    }

    // ---------------------------------------------------------------- token (TOTP + sp_dc)

    private suspend fun accessToken(): String =
        tokenLock.withLock {
            val dc = session.cookie() ?: throw SpotifyException.SignInExpired()
            val account = SpotifySession.keyOf(dc)
            token?.takeIf { tokenAccount == account && System.currentTimeMillis() < tokenExpires - 60_000L }?.let { return@withLock it }
            mintToken(dc, account)
        }

    private suspend fun mintToken(spDc: String, account: String): String {
        val (secret, version) = nuance()
        val serverTime = JSONObject(get(SERVER_TIME_URL)).getLong("serverTime")
        val code = totp(secret, serverTime)
        val url = "$TOKEN_URL?reason=transport&productType=web-player&totp=$code&totpServer=$code&totpVer=$version"
        val json =
            try {
                JSONObject(get(url, mapOf("Cookie" to "sp_dc=$spDc")))
            } catch (e: SpotifyException.Unauthorized) {
                throw SpotifyException.SignInExpired()
            }
        val access = json.optString("accessToken")
        if (json.optBoolean("isAnonymous", false) || access.isBlank()) throw SpotifyException.SignInExpired()
        token = access
        tokenAccount = account
        tokenExpires = json.optLong("accessTokenExpirationTimestampMs", System.currentTimeMillis() + 30 * 60_000L)
        return access
    }

    /** Rahasia TOTP terbaru: dari daftar "nuances", kalau tak terjangkau yang terakhir berhasil (memori, lalu disk). */
    private suspend fun nuance(): Pair<String, Int> {
        nuance?.takeIf { System.currentTimeMillis() - nuanceAt < 5 * 60_000L }?.let { return it }
        val fresh = runCatching { pickNuance(JSONArray(get(NUANCE_URL))) }.getOrNull()
        val stored = prefs.getString(KEY_NUANCE_S, null)?.let { s -> prefs.getInt(KEY_NUANCE_V, 0).takeIf { it > 0 }?.let { s to it } }
        val chosen = fresh ?: nuance ?: stored ?: throw SpotifyException.Failed("rahasia TOTP tidak terjangkau")
        if (fresh != null && fresh != stored) prefs.edit().putString(KEY_NUANCE_S, fresh.first).putInt(KEY_NUANCE_V, fresh.second).apply()
        nuance = chosen
        nuanceAt = System.currentTimeMillis()
        return chosen
    }

    internal fun pickNuance(list: JSONArray): Pair<String, Int>? {
        var best: Pair<String, Int>? = null
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val s = o.optString("s")
            val v = o.optInt("v", 0)
            if (v > 0 && s.matches(Regex("^[A-Z2-7]+=*$")) && (best == null || v > best.second)) best = s to v
        }
        return best
    }

    // ---------------------------------------------------------------- HTTP

    private class Reply(val code: Int, val body: String, val retryAfter: Long?)

    private suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String {
        val u: HttpUrl = url.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: throw SpotifyException.Failed("alamat ditolak")
        val credentialed = headers.containsKey("Cookie")
        if (credentialed && !isSpotifyHost(u)) throw SpotifyException.Failed("alamat ditolak")
        val b =
            Request.Builder().url(u)
                .header("User-Agent", TOKEN_USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en")
        headers.forEach { (k, v) -> b.header(k, v) }
        val r = exchange(if (credentialed) strict else open, b.build())
        when {
            r.code == 401 || r.code == 403 -> throw SpotifyException.Unauthorized()
            r.code == 429 -> throw SpotifyException.Busy()
            r.code in 300..399 -> throw SpotifyException.Failed("dialihkan")
            r.code !in 200..299 -> throw SpotifyException.Failed("HTTP ${r.code}")
        }
        return r.body
    }

    private fun isSpotifyHost(u: HttpUrl): Boolean {
        val h = u.host.lowercase(Locale.ROOT)
        return u.isHttps && (h == "spotify.com" || h.endsWith(".spotify.com"))
    }

    private suspend fun exchange(client: OkHttpClient, request: Request): Reply {
        if (request.header("Authorization") != null && !isSpotifyHost(request.url)) throw SpotifyException.Failed("alamat ditolak")
        return withContext(Dispatchers.IO) {
            val response =
                try {
                    await(client.newCall(request))
                } catch (e: UnknownHostException) {
                    throw SpotifyException.Offline(e)
                } catch (e: ConnectException) {
                    throw SpotifyException.Offline(e)
                } catch (e: NoRouteToHostException) {
                    throw SpotifyException.Offline(e)
                } catch (e: IOException) {
                    throw SpotifyException.Failed("jaringan: ${e.javaClass.simpleName}", e)
                }
            response.use { r -> Reply(r.code, r.body?.string().orEmpty(), r.header("Retry-After")?.toLongOrNull()) }
        }
    }

    private suspend fun await(call: Call): Response =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resumeWith(Result.failure(e))
                    }

                    override fun onResponse(call: Call, response: Response) {
                        if (cont.isActive) cont.resume(response) else response.close()
                    }
                },
            )
        }

    companion object {
        private const val TAG = "VibelysCanvas"
        private const val PREFS = "canvas_classic"
        private const val KEY_NUANCE_S = "nuance_s"
        private const val KEY_NUANCE_V = "nuance_v"
        private const val TOKEN_URL = "https://open.spotify.com/api/token"
        private const val SERVER_TIME_URL = "https://open.spotify.com/api/server-time"
        private const val GQL_URL = "https://api-partner.spotify.com/pathfinder/v2/query"
        private const val NUANCE_URL = "https://gist.githubusercontent.com/sonic-liberation/22ed9c6ba463899e933427f7de1f0eef/raw/nuances.json"
        private const val TOKEN_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        /** Skor terendah (ClassicMatch) agar sebuah lagu dianggap lagu yang sama; di bawah ini lebih baik tanpa Canvas. */
        private const val MIN_SCORE = 50
        private const val MAX_CANDIDATES = 3

        internal fun totp(secret: String, serverTimeSec: Long): String {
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

        internal fun base32(input: String): ByteArray {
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

        /** Kunci kueri bawaan; `canvas` dan `searchTracks` sama dengan 2.1.19, `searchDesktop` dari 3.0.0. */
        private val HASHES =
            mapOf(
                "searchTracks" to "b02683192a98dde7966b5e6655a79eeb62713eab703eda9902c932818dd52751",
                "searchDesktop" to "eef7cc54888d91bdd6802623477873caa3948ae173a0c34fd86827b267e94c03",
                "canvas" to "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f",
            )
    }
}
