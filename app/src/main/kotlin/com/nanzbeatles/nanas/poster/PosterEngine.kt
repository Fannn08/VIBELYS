/**
 * NanzBeatles Project (C) 2026
 *
 * Mesin penghapus background presisi tinggi untuk fitur Poster Musik Favorit.
 *
 * Alur Utama:
 * 1. Decode foto (EXIF + sampling)
 * 2. Cloud AI Background Remover:
 *    - Opsional: Remove.bg API v1.0 (hanya bila user mengisi API key di Pengaturan/Poster)
 *    - Tanpa API Key (Otomatis): BRIA RMBG-1.4 AI -> iLoveIMG (fixed parallel probe + lightweight matte) -> BiRefNet AI
 * 3. Fallback Offline On-Device (jika perangkat sedang tidak ada sinyal internet / cloud gagal):
 *    - Segmentasi 2-Tahap Coarse-to-Fine ROI (ML Kit Selfie Segmentation)
 *    - Border Multi-Cluster Color + Center-Prior Segmentation (untuk objek non-manusia)
 *    - Local Foreground vs Background Color Model + Multi-channel RGB Guided Filter + Defringe.
 */

package com.nanzbeatles.nanas.poster

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ---------------------------------------------------------------------------------------------
// Decode foto
// ---------------------------------------------------------------------------------------------

object PosterImageLoader {
    /** Decode foto dari Uri, hormati orientasi EXIF, dan batasi sisi terpanjang ke [maxSide]. */
    suspend fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "poster_src_${System.nanoTime()}.bin")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Foto tidak bisa dibuka")
            input.use { ins -> tmp.outputStream().use { out -> ins.copyTo(out) } }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tmp.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw IllegalStateException("Format foto tidak didukung")
            }

            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var bmp = BitmapFactory.decodeFile(tmp.absolutePath, opts)
                ?: throw IllegalStateException("Foto gagal dibaca (memori kurang?)")

            val longSide = max(bmp.width, bmp.height)
            if (longSide > maxSide) {
                val s = maxSide.toFloat() / longSide
                val scaled = Bitmap.createScaledBitmap(
                    bmp,
                    max(1, (bmp.width * s).toInt()),
                    max(1, (bmp.height * s).toInt()),
                    true
                )
                if (scaled !== bmp) bmp.recycle()
                bmp = scaled
            }

            val orientation = try {
                ExifInterface(tmp.absolutePath)
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(-90f); matrix.postScale(-1f, 1f) }
                else -> Unit
            }
            if (!matrix.isIdentity) {
                val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                if (rotated !== bmp) bmp.recycle()
                bmp = rotated
            }
            if (bmp.config != Bitmap.Config.ARGB_8888) {
                val copy = bmp.copy(Bitmap.Config.ARGB_8888, false)
                if (copy != null) {
                    bmp.recycle()
                    bmp = copy
                }
            }
            bmp
        } finally {
            tmp.delete()
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Cloud AI Background Removers (Remove.bg Opsional + Keyless Cloud AI + On-Device Fallback)
// ---------------------------------------------------------------------------------------------

data class CloudCutoutResult(
    val bitmap: Bitmap,
    val engineLabel: String,
    val preserveCloudRgb: Boolean,
)

data class CutoutCreationResult(
    val editor: CutoutEditor,
    val engineLabel: String,
    val isCloud: Boolean,
    val notice: String? = null,
)

private object PosterBgCodec {
    fun encodeJpeg(source: Bitmap, maxSide: Int, quality: Int = 92): ByteArray {
        val longSide = max(source.width, source.height)
        val scaled = if (longSide > maxSide && maxSide > 0) {
            val s = maxSide.toFloat() / longSide
            Bitmap.createScaledBitmap(
                source,
                max(1, (source.width * s).toInt()),
                max(1, (source.height * s).toInt()),
                true
            )
        } else {
            source
        }
        return try {
            ByteArrayOutputStream().use { bos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, bos)
                bos.toByteArray()
            }
        } finally {
            if (scaled !== source) scaled.recycle()
        }
    }

    fun hasMeaningfulTransparency(bmp: Bitmap): Boolean {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return false
        val cols = min(64, w)
        val rows = min(64, h)
        var transparentCount = 0
        var foregroundCount = 0
        for (ry in 0 until rows) {
            val y = (ry * (h - 1)) / max(1, rows - 1)
            for (rx in 0 until cols) {
                val x = (rx * (w - 1)) / max(1, cols - 1)
                val a = (bmp.getPixel(x, y) ushr 24) and 255
                if (a < 235) transparentCount++
                if (a > 20) foregroundCount++
            }
        }
        return transparentCount >= 4 && foregroundCount >= 4
    }

    fun decodeAndAlign(bytes: ByteArray, targetW: Int, targetH: Int): Pair<Bitmap, Boolean>? {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        if (decoded.config != Bitmap.Config.ARGB_8888) {
            val copy = decoded.copy(Bitmap.Config.ARGB_8888, false)
            if (copy != null) {
                decoded.recycle()
                decoded = copy
            }
        }
        if (!hasMeaningfulTransparency(decoded)) {
            decoded.recycle()
            return null
        }
        val exactMatch = decoded.width == targetW && decoded.height == targetH
        if (!exactMatch) {
            val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            if (scaled !== decoded) decoded.recycle()
            decoded = scaled
        }
        return decoded to exactMatch
    }

    fun decodeArgbCapped(bytes: ByteArray, maxSide: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        if (decoded.config != Bitmap.Config.ARGB_8888) {
            val copy = decoded.copy(Bitmap.Config.ARGB_8888, false)
            if (copy != null) {
                decoded.recycle()
                decoded = copy
            }
        }
        val longSide = max(decoded.width, decoded.height)
        if (maxSide > 0 && longSide > maxSide) {
            val s = maxSide.toFloat() / longSide
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                max(1, (decoded.width * s).toInt()),
                max(1, (decoded.height * s).toInt()),
                true,
            )
            if (scaled !== decoded) decoded.recycle()
            decoded = scaled
        }
        return decoded
    }
}

interface BackgroundRemover {
    /**
     * Jika remover menghasilkan bitmap RGBA langsung dari cloud (mis. BRIA RMBG / iLoveIMG / Remove.bg),
     * kembalikan [CloudCutoutResult] berukuran sama dengan [bitmap]. Jika null, pakai [confidence].
     */
    suspend fun removeBackgroundDirect(
        bitmap: Bitmap,
        onProgress: (String) -> Unit = {},
    ): CloudCutoutResult? = null

    fun consumeLastNotice(): String? = null

    /** Mengembalikan confidence "subjek" per piksel (0..1), ukuran sama dengan [bitmap] (w*h). */
    suspend fun confidence(bitmap: Bitmap): FloatArray
    fun close() {}
}

/**
 * Klien resmi Remove.bg API v1.0 (`https://api.remove.bg/v1.0/removebg`).
 * Hanya aktif apabila pengguna mengisi API key (opsional).
 */
object RemoveBgClient {
    private const val ENDPOINT = "https://api.remove.bg/v1.0/removebg"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(28, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    suspend fun removeBackground(
        source: Bitmap,
        apiKey: String,
    ): Result<CloudCutoutResult> = withContext(Dispatchers.IO) {
        try {
            val jpegBytes = PosterBgCodec.encodeJpeg(source, maxSide = 1280, quality = 93)
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "image_file",
                    "photo.jpg",
                    jpegBytes.toRequestBody("image/jpeg".toMediaType())
                )
                .addFormDataPart("size", "auto")
                .addFormDataPart("format", "png")
                .build()

            val req = Request.Builder()
                .url(ENDPOINT)
                .header("X-Api-Key", apiKey.trim())
                .post(body)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    val apiMsg = runCatching {
                        JSONObject(errBody).optJSONArray("errors")
                            ?.optJSONObject(0)
                            ?.let { it.optString("title").ifBlank { it.optString("detail") } }
                    }.getOrNull()
                    val readable = when (resp.code) {
                        402 -> "Kredit API Key remove.bg habis"
                        403 -> "API Key remove.bg tidak valid"
                        429 -> "Batas request remove.bg tercapai"
                        else -> apiMsg?.takeIf { it.isNotBlank() } ?: "Remove.bg HTTP ${resp.code}"
                    }
                    return@withContext Result.failure(IllegalStateException(readable))
                }
                val bytes = resp.body?.bytes()
                    ?: return@withContext Result.failure(IllegalStateException("Respons remove.bg kosong"))
                val (decoded, exactMatch) = PosterBgCodec.decodeAndAlign(bytes, source.width, source.height)
                    ?: return@withContext Result.failure(IllegalStateException("Hasil remove.bg tidak transparan"))
                Result.success(
                    CloudCutoutResult(
                        bitmap = decoded,
                        engineLabel = "Remove.bg API",
                        preserveCloudRgb = exactMatch,
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Timber.w(t, "Remove.bg API gagal")
            Result.failure(t)
        }
    }
}

/**
 * Klien tanpa API key untuk HuggingFace Gradio Space publik (BRIA RMBG-1.4 / BiRefNet).
 */
class GradioBgClient(
    private val spaceBaseUrl: String,
    private val endpointName: String,
    private val label: String,
    private val uploadMaxSide: Int,
    private val sseTimeoutSec: Long = 28L,
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(sseTimeoutSec, TimeUnit.SECONDS)
            .writeTimeout(18, TimeUnit.SECONDS)
            .callTimeout(sseTimeoutSec + 10L, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private fun extractCandidateUrls(dataJson: String): List<String> {
        val urls = ArrayList<String>()
        val root = JSONArray(dataJson)
        val first = root.opt(0)
        fun addFromObj(obj: JSONObject?) {
            if (obj == null) return
            val direct = obj.optString("url", "")
            val path = obj.optString("path", "")
            val resolved = when {
                direct.startsWith("http") -> direct
                path.isNotBlank() -> "$spaceBaseUrl/gradio_api/file=$path"
                else -> ""
            }
            if (resolved.isNotBlank() && resolved !in urls) {
                urls.add(resolved)
            }
        }
        when (first) {
            is JSONArray -> {
                for (i in 0 until first.length()) {
                    addFromObj(first.optJSONObject(i))
                }
            }
            is JSONObject -> {
                for (i in 0 until root.length()) {
                    addFromObj(root.optJSONObject(i))
                }
            }
        }
        return urls
    }

    suspend fun removeBackground(source: Bitmap): CloudCutoutResult? = withContext(Dispatchers.IO) {
        try {
            val jpegBytes = PosterBgCodec.encodeJpeg(source, maxSide = uploadMaxSide, quality = 92)

            // 1. Upload image to Gradio temp storage
            val uploadBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "files",
                    "photo.jpg",
                    jpegBytes.toRequestBody("image/jpeg".toMediaType())
                )
                .build()
            val uploadReq = Request.Builder()
                .url("$spaceBaseUrl/gradio_api/upload")
                .post(uploadBody)
                .build()
            val uploadedPath = httpClient.newCall(uploadReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("$label upload HTTP ${resp.code}")
                val arr = JSONArray(resp.body?.string().orEmpty())
                arr.optString(0, "")
            }
            if (uploadedPath.isBlank()) throw IllegalStateException("$label path upload kosong")

            // 2. Enqueue inference task
            val callJson = JSONObject().apply {
                put(
                    "data",
                    JSONArray().put(
                        JSONObject().apply {
                            put("path", uploadedPath)
                            put("meta", JSONObject().put("_type", "gradio.FileData"))
                        }
                    )
                )
            }.toString()
            val callReq = Request.Builder()
                .url("$spaceBaseUrl/gradio_api/call/$endpointName")
                .header("Content-Type", "application/json")
                .post(callJson.toRequestBody("application/json".toMediaType()))
                .build()
            val eventId = httpClient.newCall(callReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("$label queue HTTP ${resp.code}")
                JSONObject(resp.body?.string().orEmpty()).optString("event_id", "")
            }
            if (eventId.isBlank()) throw IllegalStateException("$label event_id kosong")

            // 3. Stream SSE until complete event returns result URLs
            val sseReq = Request.Builder()
                .url("$spaceBaseUrl/gradio_api/call/$endpointName/$eventId")
                .header("Accept", "text/event-stream")
                .get()
                .build()
            val candidateUrls = httpClient.newCall(sseReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("$label SSE HTTP ${resp.code}")
                val src = resp.body?.source() ?: throw IllegalStateException("$label SSE body null")
                var lastEvent = ""
                var found: List<String>? = null
                while (true) {
                    val line = src.readUtf8Line() ?: break
                    when {
                        line.startsWith("event:") -> lastEvent = line.substringAfter("event:").trim()
                        line.startsWith("data:") -> {
                            val dataPayload = line.substringAfter("data:").trim()
                            if (lastEvent == "complete" && dataPayload.isNotBlank() && dataPayload != "null") {
                                found = extractCandidateUrls(dataPayload)
                                break
                            } else if (lastEvent == "error") {
                                throw IllegalStateException("$label SSE error: $dataPayload")
                            }
                        }
                    }
                }
                found.orEmpty()
            }

            if (candidateUrls.isEmpty()) throw IllegalStateException("$label output URL kosong")

            // 4. Download candidate outputs (usually index 0 for ImageSlider cutout) and verify alpha channel
            for (url in candidateUrls) {
                val dlReq = Request.Builder().url(url).get().build()
                val bytes = runCatching {
                    httpClient.newCall(dlReq).execute().use { resp ->
                        if (!resp.isSuccessful) null else resp.body?.bytes()
                    }
                }.getOrNull() ?: continue

                val aligned = PosterBgCodec.decodeAndAlign(bytes, source.width, source.height)
                if (aligned != null) {
                    val (bmp, exactMatch) = aligned
                    Timber.d("$label berhasil (${bmp.width}x${bmp.height})")
                    return@withContext CloudCutoutResult(
                        bitmap = bmp,
                        engineLabel = label,
                        preserveCloudRgb = exactMatch && !url.endsWith(".webp", ignoreCase = true),
                    )
                }
            }
            null
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Timber.w(t, "$label gagal")
            null
        }
    }
}

/**
 * Klien tanpa API key ke https://www.iloveimg.com/remove-background.
 * Dilengkapi CookieJar Cloudflare/CSRF, probe paralel cepat untuk melewati worker yang mati (mis. api4g),
 * serta upload resolusi ringan (~560px) agar pengunduhan PNG jauh lebih cepat dan tahan timeout.
 */
object ILoveImgClient {
    private val PAGE_URL: String
        get() = com.nanzbeatles.nanas.utils.SecurityGuard.bgRemoverPageUrl
    private val ORIGIN_URL: String
        get() = com.nanzbeatles.nanas.utils.SecurityGuard.bgRemoverOrigin
    private val UPSCALE_PAGE_URL: String
        get() = "$ORIGIN_URL/upscale-image"
    private val HOST_SUFFIX: String
        get() = com.nanzbeatles.nanas.utils.SecurityGuard.bgRemoverHostSuffix
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()

    private val memoryCookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isEmpty()) return
            val existing = cookieStore[url.host].orEmpty().associateBy { it.name }.toMutableMap()
            for (c in cookies) existing[c.name] = c
            cookieStore[url.host] = existing.values.toList()
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            val out = ArrayList<Cookie>()
            cookieStore.values.forEach { list ->
                list.forEach { c ->
                    if (c.expiresAt >= now && c.matches(url)) out.add(c)
                }
            }
            return out
        }
    }

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(memoryCookieJar)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(memoryCookieJar)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(24, TimeUnit.SECONDS)
            .writeTimeout(18, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val tokenRegex = Regex(""""token"\s*:\s*"([^"]+)"""")
    private val taskIdRegex = Regex("""ilovepdfConfig\.taskId\s*=\s*['"]([^'"]+)['"]""")
    private val serversRegex = Regex(""""servers"\s*:\s*\[([^\]]+)]""")

    private data class SessionConfig(
        val token: String,
        val taskId: String,
        val servers: List<String>,
    )

    private fun fetchSession(pageUrl: String = PAGE_URL): SessionConfig {
        val req = Request.Builder()
            .url(pageUrl)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("iLoveIMG page HTTP ${resp.code}")
            }
            val html = resp.body?.string().orEmpty()
            val token = tokenRegex.find(html)?.groupValues?.getOrNull(1)
                ?: throw IllegalStateException("Token iLoveIMG tidak ditemukan")
            val taskId = taskIdRegex.find(html)?.groupValues?.getOrNull(1)
                ?: throw IllegalStateException("TaskId iLoveIMG tidak ditemukan")
            val serversRaw = serversRegex.find(html)?.groupValues?.getOrNull(1).orEmpty()
            val servers = Regex(""""([^"]+)"""").findAll(serversRaw)
                .map { it.groupValues[1] }
                .filter { it.isNotBlank() }
                .toList()
                .ifEmpty { listOf("api6g", "api5g", "api4g", "api1g") }

            return SessionConfig(token = token, taskId = taskId, servers = servers)
        }
    }

    private fun uploadImage(
        baseUrl: String,
        pageUrl: String,
        session: SessionConfig,
        jpegBytes: ByteArray,
    ): String {
        val uploadBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("task", session.taskId)
            .addFormDataPart("v", "web.0")
            .addFormDataPart(
                "file",
                "photo.jpg",
                jpegBytes.toRequestBody("image/jpeg".toMediaType())
            )
            .build()

        val uploadReq = Request.Builder()
            .url("$baseUrl/v1/upload")
            .header("User-Agent", USER_AGENT)
            .header("Authorization", "Bearer ${session.token}")
            .header("Origin", ORIGIN_URL)
            .header("Referer", pageUrl)
            .post(uploadBody)
            .build()

        val serverFilename = httpClient.newCall(uploadReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Upload gagal HTTP ${resp.code}")
            }
            val bodyStr = resp.body?.string().orEmpty()
            JSONObject(bodyStr).optString("server_filename", "")
        }
        if (serverFilename.isBlank()) {
            throw IllegalStateException("server_filename kosong dari iLoveIMG")
        }
        return serverFilename
    }

    private suspend fun rankHealthyServers(servers: List<String>): List<String> = coroutineScope {
        val results = servers.map { srv ->
            async(Dispatchers.IO) {
                val t0 = System.nanoTime()
                val ok = runCatching {
                    val req = Request.Builder()
                        .url("https://$srv$HOST_SUFFIX/status.json")
                        .header("User-Agent", USER_AGENT)
                        .get()
                        .build()
                    probeClient.newCall(req).execute().use { it.code in 200..499 }
                }.getOrDefault(false)
                Triple(srv, ok, System.nanoTime() - t0)
            }
        }.awaitAll()

        val healthy = results.filter { it.second }.sortedBy { it.third }.map { it.first }
        healthy.ifEmpty { servers }
    }

    /**
     * Menghapus background menggunakan iLoveIMG dengan resolusi upload ringan (~560px)
     * agar lebih cepat selesai lalu mengembalikan Bitmap ARGB_8888 berukuran [source].
     */
    suspend fun removeBackground(source: Bitmap): CloudCutoutResult? = withContext(Dispatchers.IO) {
        try {
            val session = fetchSession()
            val orderedServers = rankHealthyServers(session.servers)
            val jpegBytes = PosterBgCodec.encodeJpeg(source, maxSide = 560, quality = 90)

            var lastError: Throwable? = null
            for (server in orderedServers.take(3)) {
                try {
                    val baseUrl = "https://$server$HOST_SUFFIX"

                    // 1. Upload file ke /v1/upload
                    val serverFilename = uploadImage(baseUrl, PAGE_URL, session, jpegBytes)

                    // 2. Proses hapus background di /v1/removebackground
                    val processBody = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("task", session.taskId)
                        .addFormDataPart("server_filename", serverFilename)
                        .build()

                    val processReq = Request.Builder()
                        .url("$baseUrl/v1/removebackground")
                        .header("User-Agent", USER_AGENT)
                        .header("Authorization", "Bearer ${session.token}")
                        .header("Origin", ORIGIN_URL)
                        .header("Referer", PAGE_URL)
                        .post(processBody)
                        .build()

                    val pngBytes = httpClient.newCall(processReq).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("RemoveBackground gagal HTTP ${resp.code}")
                        }
                        resp.body?.bytes() ?: throw IllegalStateException("Body hasil kosong")
                    }

                    val (decoded, exactMatch) = PosterBgCodec.decodeAndAlign(pngBytes, source.width, source.height)
                        ?: throw IllegalStateException("Gagal decode PNG hasil iLoveIMG")

                    Timber.d("iLoveIMG background removal berhasil di $server (${decoded.width}x${decoded.height})")
                    return@withContext CloudCutoutResult(
                        bitmap = decoded,
                        engineLabel = "iLoveIMG AI",
                        preserveCloudRgb = exactMatch,
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Throwable) {
                    lastError = e
                    Timber.w(e, "iLoveIMG gagal di server $server, mencoba server berikutnya...")
                }
            }
            if (lastError != null) {
                Timber.w(lastError, "Semua server iLoveIMG gagal, beralih ke fallback berikutnya")
            }
            null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Timber.w(e, "iLoveIMG tidak dapat diakses, beralih ke fallback berikutnya")
            null
        }
    }

    /**
     * Memperbesar dan menajamkan foto menjadi HD sebelum pemisahan background
     * menggunakan endpoint tanpa API key iLoveIMG Upscale (`upscaleimage`).
     */
    suspend fun upscaleImage(source: Bitmap, maxResultSide: Int = 2160): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val session = fetchSession(UPSCALE_PAGE_URL)
            val orderedServers = rankHealthyServers(session.servers)
            val srcMax = max(source.width, source.height)
            val multiplier = if (srcMax < 540) "4" else "2"
            val uploadCap = if (multiplier == "4") 540 else 1080
            val jpegBytes = PosterBgCodec.encodeJpeg(source, maxSide = uploadCap, quality = 94)

            for (server in orderedServers.take(3)) {
                try {
                    val baseUrl = "https://$server$HOST_SUFFIX"
                    val serverFilename = uploadImage(baseUrl, UPSCALE_PAGE_URL, session, jpegBytes)

                    val processBody = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("task", session.taskId)
                        .addFormDataPart("tool", "upscaleimage")
                        .addFormDataPart("files[0][server_filename]", serverFilename)
                        .addFormDataPart("files[0][filename]", "photo.jpg")
                        .addFormDataPart("multiplier", multiplier)
                        .addFormDataPart("v", "web.0")
                        .build()

                    val processReq = Request.Builder()
                        .url("$baseUrl/v1/process")
                        .header("User-Agent", USER_AGENT)
                        .header("Authorization", "Bearer ${session.token}")
                        .header("Origin", ORIGIN_URL)
                        .header("Referer", UPSCALE_PAGE_URL)
                        .post(processBody)
                        .build()

                    val statusOk = httpClient.newCall(processReq).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("Upscale gagal HTTP ${resp.code}")
                        }
                        val status = JSONObject(resp.body?.string().orEmpty()).optString("status", "")
                        status == "TaskSuccess" || status.isEmpty()
                    }
                    if (!statusOk) throw IllegalStateException("Status upscale iLoveIMG bukan TaskSuccess")

                    val dlReq = Request.Builder()
                        .url("$baseUrl/v1/download/${session.taskId}")
                        .header("User-Agent", USER_AGENT)
                        .header("Authorization", "Bearer ${session.token}")
                        .header("Origin", ORIGIN_URL)
                        .header("Referer", UPSCALE_PAGE_URL)
                        .get()
                        .build()

                    val resultBytes = httpClient.newCall(dlReq).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("Download upscale HTTP ${resp.code}")
                        }
                        resp.body?.bytes() ?: throw IllegalStateException("Body upscale kosong")
                    }

                    val upscaled = PosterBgCodec.decodeArgbCapped(resultBytes, maxResultSide)
                    if (upscaled != null && upscaled.width >= source.width && upscaled.height >= source.height) {
                        Timber.d("iLoveIMG HD Upscale berhasil di $server (${source.width}x${source.height} -> ${upscaled.width}x${upscaled.height})")
                        return@withContext upscaled
                    }
                    upscaled?.recycle()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Throwable) {
                    Timber.w(e, "iLoveIMG upscale gagal di $server, mencoba server berikutnya...")
                }
            }
            null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Timber.w(e, "iLoveIMG upscale tidak dapat diakses, memakai peningkat HD lokal")
            null
        }
    }
}

/**
 * Mengubah foto menjadi HD sebelum proses penghapusan latar belakang:
 * 1. Cloud AI HD Upscaler tanpa API key (iLoveIMG Upscale AI).
 * 2. Fallback lokal on-device: upscale terfilter ke minimal 1600px + penajaman tepi luminance Unsharp Mask.
 */
object PosterHdUpscaler {
    data class HdResult(
        val bitmap: Bitmap,
        val engineLabel: String,
    )

    suspend fun upscaleBeforeCutout(
        source: Bitmap,
        targetMaxSide: Int = 2160,
        onProgress: (String) -> Unit = {},
    ): HdResult {
        onProgress("Membuat foto HD (AI Upscaler)...")
        ILoveImgClient.upscaleImage(source, maxResultSide = targetMaxSide)?.let { aiHd ->
            return HdResult(bitmap = aiHd, engineLabel = "AI HD Upscaler")
        }

        onProgress("Meningkatkan ketajaman foto ke HD...")
        val localHd = withContext(Dispatchers.Default) {
            localEnhanceToHd(source, targetMaxSide)
        }
        return HdResult(bitmap = localHd, engineLabel = "HD Lokal")
    }

    private fun localEnhanceToHd(source: Bitmap, targetMaxSide: Int): Bitmap {
        val w = source.width
        val h = source.height
        val longSide = max(w, h).coerceAtLeast(1)
        val desiredLong = if (longSide < 1600) min(targetMaxSide, max(1600, longSide * 2)) else min(targetMaxSide, longSide)
        val scaled = if (desiredLong != longSide) {
            val scale = desiredLong.toFloat() / longSide
            Bitmap.createScaledBitmap(
                source,
                max(1, (w * scale).toInt()),
                max(1, (h * scale).toInt()),
                true,
            )
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true) ?: source
        }

        val sw = scaled.width
        val sh = scaled.height
        if (sw < 3 || sh < 3) return scaled
        val n = sw * sh
        val px = IntArray(n)
        scaled.getPixels(px, 0, sw, 0, 0, sw, sh)
        val out = px.copyOf()

        // Hitung luminans cepat & terapkan Unsharp Mask bertreshold agar tepi subjek tajam tanpa noise berlebih
        val luma = FloatArray(n)
        for (i in 0 until n) {
            val c = px[i]
            val r = (c ushr 16) and 255
            val g = (c ushr 8) and 255
            val b = c and 255
            luma[i] = 0.299f * r + 0.587f * g + 0.114f * b
        }

        val strength = 0.34f
        val threshold = 4.5f
        for (y in 1 until sh - 1) {
            val row = y * sw
            for (x in 1 until sw - 1) {
                val i = row + x
                val blur = (
                    luma[i - sw - 1] + luma[i - sw] * 2f + luma[i - sw + 1] +
                        luma[i - 1] * 2f + luma[i] * 4f + luma[i + 1] * 2f +
                        luma[i + sw - 1] + luma[i + sw] * 2f + luma[i + sw + 1]
                    ) / 16f
                val detail = luma[i] - blur
                if (abs(detail) <= threshold) continue
                val delta = (detail * strength).coerceIn(-28f, 28f).toInt()
                val c = px[i]
                val a = c ushr 24
                val r = (((c ushr 16) and 255) + delta).coerceIn(0, 255)
                val g = (((c ushr 8) and 255) + delta).coerceIn(0, 255)
                val b = ((c and 255) + delta).coerceIn(0, 255)
                out[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val sharpened = Bitmap.createBitmap(out, sw, sh, Bitmap.Config.ARGB_8888)
        if (scaled !== source && scaled !== sharpened) scaled.recycle()
        return sharpened
    }
}

/**
 * Remover Hybrid Multi-Provider:
 * 1. (Opsional) Remove.bg API v1.0 apabila API key diisi pengguna/build.
 * 2. BRIA RMBG-1.4 Cloud AI (tanpa API key — output WebP alpha ringan & cepat).
 * 3. iLoveIMG Cloud AI (tanpa API key — probe paralel & upload hemat bandwidth).
 * 4. BiRefNet Cloud AI (tanpa API key — cadangan tambahan).
 * 5. Fallback Offline On-Device (ML Kit Selfie Segmentation / Border Color Cluster + Guided Filter + Defringe).
 */
class HybridBackgroundRemover(
    private val removeBgApiKeyProvider: () -> String = { "" },
) : BackgroundRemover {
    private val segmenter by lazy {
        Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .build()
        )
    }

    private val briaClient = GradioBgClient(
        spaceBaseUrl = "https://briaai-bria-rmbg-1-4.hf.space",
        endpointName = "run",
        label = "BRIA RMBG-1.4 AI",
        uploadMaxSide = 800,
        sseTimeoutSec = 26L,
    )

    private val biRefNetClient = GradioBgClient(
        spaceBaseUrl = "https://not-lain-background-removal.hf.space",
        endpointName = "image",
        label = "BiRefNet AI",
        uploadMaxSide = 576,
        sseTimeoutSec = 28L,
    )

    @Volatile
    private var lastNotice: String? = null

    override fun consumeLastNotice(): String? {
        val msg = lastNotice
        lastNotice = null
        return msg
    }

    override suspend fun removeBackgroundDirect(
        bitmap: Bitmap,
        onProgress: (String) -> Unit,
    ): CloudCutoutResult? {
        lastNotice = null
        val customKey = removeBgApiKeyProvider().trim()
        if (customKey.isNotEmpty()) {
            onProgress("Memproses dengan API remove.bg...")
            val res = RemoveBgClient.removeBackground(bitmap, customKey)
            res.getOrNull()?.let { return it }
            lastNotice = res.exceptionOrNull()?.message?.let { "$it — beralih ke AI gratis tanpa API key." }
        }

        onProgress("Memproses dengan BRIA RMBG-1.4 AI (tanpa API key)...")
        briaClient.removeBackground(bitmap)?.let { return it }

        onProgress("Mencoba server iLoveIMG AI...")
        ILoveImgClient.removeBackground(bitmap)?.let { return it }

        onProgress("Mencoba server cadangan BiRefNet AI...")
        biRefNetClient.removeBackground(bitmap)?.let { return it }

        lastNotice = (lastNotice?.let { "$it " } ?: "") +
            "Server AI cloud sedang lambat/offline, memakai pemisahan lokal perangkat."
        onProgress("Memakai pemisahan lokal (offline)...")
        return null
    }

    private suspend fun runRawMask(bmp: Bitmap): FloatArray {
        val mask = suspendCancellableCoroutine<SegmentationMask> { cont ->
            segmenter.process(InputImage.fromBitmap(bmp, 0))
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
        return withContext(Dispatchers.Default) {
            val mw = mask.width
            val mh = mask.height
            val buf = mask.buffer.order(ByteOrder.nativeOrder())
            buf.rewind()
            val floatBuf = buf.asFloatBuffer()
            val conf = FloatArray(mw * mh)
            floatBuf.get(conf)
            if (mw == bmp.width && mh == bmp.height) conf
            else MaskRefiner.resample(conf, mw, mh, bmp.width, bmp.height)
        }
    }

    override suspend fun confidence(bitmap: Bitmap): FloatArray {
        val w = bitmap.width
        val h = bitmap.height
        val pass1 = try {
            runRawMask(bitmap)
        } catch (_: Exception) {
            FloatArray(w * h)
        }

        var maxConf = 0f
        for (c in pass1) {
            if (c > maxConf) maxConf = c
        }

        if (maxConf >= 0.22f) {
            // Tahap 2: Coarse-to-Fine ROI crop agar resolusi ML Kit fokus di sekitar subjek utama
            val roi = withContext(Dispatchers.Default) {
                MaskRefiner.findMainSubjectBox(pass1, w, h)
            }
            if (roi != null) {
                val rx0 = roi[0]
                val ry0 = roi[1]
                val rx1 = roi[2]
                val ry1 = roi[3]
                val rw = rx1 - rx0 + 1
                val rh = ry1 - ry0 + 1
                if (rw in 64 until (w * 0.92f).toInt() || rh in 64 until (h * 0.92f).toInt()) {
                    try {
                        val cropBmp = Bitmap.createBitmap(bitmap, rx0, ry0, rw, rh)
                        val cropConf = runRawMask(cropBmp)
                        if (cropBmp !== bitmap) cropBmp.recycle()
                        val merged = FloatArray(w * h)
                        for (y in 0 until rh) {
                            val dy = ry0 + y
                            val srcRow = y * rw
                            val dstRow = dy * w
                            for (x in 0 until rw) {
                                val dx = rx0 + x
                                val c1 = pass1[dstRow + dx]
                                val c2 = cropConf[srcRow + x]
                                merged[dstRow + dx] = 0.72f * c2 + 0.28f * c1
                            }
                        }
                        return merged
                    } catch (_: Throwable) {
                        return pass1
                    }
                }
            }
            return pass1
        }

        return withContext(Dispatchers.Default) {
            MaskRefiner.fallbackColorSegmentation(bitmap)
        }
    }

    override fun close() {
        runCatching { segmenter.close() }
    }
}

// ---------------------------------------------------------------------------------------------
// Penghalusan mask & Pemisahan Warna Subjek vs Objek Sekitar
// ---------------------------------------------------------------------------------------------

object MaskRefiner {

    fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        if (e1 <= e0) return if (x >= e0) 1f else 0f
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Resample bilinear untuk array float 2D. */
    fun resample(src: FloatArray, sw: Int, sh: Int, dw: Int, dh: Int): FloatArray {
        val out = FloatArray(dw * dh)
        val xr = if (dw > 1) (sw - 1).toFloat() / (dw - 1) else 0f
        val yr = if (dh > 1) (sh - 1).toFloat() / (dh - 1) else 0f
        for (y in 0 until dh) {
            val fy = y * yr
            val y0 = fy.toInt()
            val y1 = min(y0 + 1, sh - 1)
            val wy = fy - y0
            for (x in 0 until dw) {
                val fx = x * xr
                val x0 = fx.toInt()
                val x1 = min(x0 + 1, sw - 1)
                val wx = fx - x0
                val a = src[y0 * sw + x0] * (1 - wx) + src[y0 * sw + x1] * wx
                val b = src[y1 * sw + x0] * (1 - wx) + src[y1 * sw + x1] * wx
                out[y * dw + x] = a * (1 - wy) + b * wy
            }
        }
        return out
    }

    /**
     * Fallback cerdas pemisahan background berbasis klaster warna seluruh tepi gambar + center-prior,
     * jauh lebih akurat dibanding hanya 5 piksel sudut ketika foto bukan selfie manusia atau offline.
     */
    fun fallbackColorSegmentation(bitmap: Bitmap): FloatArray {
        val w = bitmap.width
        val h = bitmap.height
        val n = w * h
        val pixels = IntArray(n)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        // Kumpulkan piksel dari keempat tepi luar (atas, bawah, kiri, kanan) ke bin warna 4-bit (4096 bin)
        val binCount = 4096
        val counts = IntArray(binCount)
        val sumR = FloatArray(binCount)
        val sumG = FloatArray(binCount)
        val sumB = FloatArray(binCount)

        fun addBorderSample(x: Int, y: Int) {
            val c = pixels[y * w + x]
            val r = (c shr 16) and 255
            val g = (c shr 8) and 255
            val b = c and 255
            val key = ((r ushr 4) shl 8) or ((g ushr 4) shl 4) or (b ushr 4)
            counts[key]++
            sumR[key] += r.toFloat()
            sumG[key] += g.toFloat()
            sumB[key] += b.toFloat()
        }

        val stepX = max(1, w / 48)
        val stepY = max(1, h / 48)
        val marginX = max(1, (w * 0.03f).toInt())
        val marginY = max(1, (h * 0.03f).toInt())
        for (x in 0 until w step stepX) {
            addBorderSample(x, 0)
            addBorderSample(x, min(h - 1, marginY))
            addBorderSample(x, h - 1)
            addBorderSample(x, max(0, h - 1 - marginY))
        }
        for (y in 0 until h step stepY) {
            addBorderSample(0, y)
            addBorderSample(min(w - 1, marginX), y)
            addBorderSample(w - 1, y)
            addBorderSample(max(0, w - 1 - marginX), y)
        }

        // Pilih hingga 4 klaster warna background yang paling dominan & cukup berbeda
        val sortedBins = (0 until binCount).filter { counts[it] > 0 }.sortedByDescending { counts[it] }
        val bgClusters = ArrayList<FloatArray>(4)
        for (bin in sortedBins) {
            val cnt = counts[bin].toFloat()
            val cr = sumR[bin] / cnt
            val cg = sumG[bin] / cnt
            val cb = sumB[bin] / cnt
            val tooClose = bgClusters.any { cl ->
                abs(cl[0] - cr) + abs(cl[1] - cg) + abs(cl[2] - cb) < 36f
            }
            if (!tooClose) {
                bgClusters.add(floatArrayOf(cr, cg, cb))
                if (bgClusters.size >= 4) break
            }
        }
        if (bgClusters.isEmpty()) bgClusters.add(floatArrayOf(0f, 0f, 0f))

        val conf = FloatArray(n)
        for (y in 0 until h) {
            val ny = (y.toFloat() / max(1, h - 1) - 0.52f) * 2f
            val row = y * w
            for (x in 0 until w) {
                val nx = (x.toFloat() / max(1, w - 1) - 0.5f) * 2f
                val c = pixels[row + x]
                val pr = ((c shr 16) and 255).toFloat()
                val pg = ((c shr 8) and 255).toFloat()
                val pb = (c and 255).toFloat()

                var minDist = Float.MAX_VALUE
                for (cl in bgClusters) {
                    val dr = pr - cl[0]
                    val dg = pg - cl[1]
                    val db = pb - cl[2]
                    val d = sqrt(2.1f * dr * dr + 4.0f * dg * dg + 1.9f * db * db)
                    if (d < minDist) minDist = d
                }

                // Elips tengah memberi bias lembut agar subjek di tengah tidak bolong bila warnanya mirip latar
                val rDist = hypot(nx * 0.95f, ny * 0.85f)
                val centerBias = (1f - rDist).coerceIn(0f, 1f) * 0.18f
                val colorScore = smoothstep(26f, 78f, minDist)
                conf[row + x] = (colorScore * (0.85f + 0.30f * centerBias) + centerBias * 0.35f).coerceIn(0f, 1f)
            }
        }
        return conf
    }

    /** Box filter (rata-rata jendela (2r+1)^2, tepi dinormalisasi), O(n). */
    fun boxFilter(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        if (r <= 0) return src.copyOf()
        val tmp = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (x in 0..min(r, w - 1)) sum += src[row + x]
            for (x in 0 until w) {
                if (x > 0) {
                    val add = x + r
                    val sub = x - r - 1
                    if (add < w) sum += src[row + add]
                    if (sub >= 0) sum -= src[row + sub]
                }
                val cnt = min(w - 1, x + r) - max(0, x - r) + 1
                tmp[row + x] = sum / cnt
            }
        }
        val out = FloatArray(w * h)
        val col = FloatArray(w)
        for (y in 0..min(r, h - 1)) {
            val row = y * w
            for (x in 0 until w) col[x] += tmp[row + x]
        }
        for (y in 0 until h) {
            if (y > 0) {
                val add = y + r
                val sub = y - r - 1
                if (add < h) {
                    val row = add * w
                    for (x in 0 until w) col[x] += tmp[row + x]
                }
                if (sub >= 0) {
                    val row = sub * w
                    for (x in 0 until w) col[x] -= tmp[row + x]
                }
            }
            val cnt = min(h - 1, y + r) - max(0, y - r) + 1
            val inv = 1f / cnt
            val row = y * w
            for (x in 0 until w) out[row + x] = col[x] * inv
        }
        return out
    }

    /**
     * Cari bounding box karakter manusia utama dari confidence pass-1, mengabaikan objek terpisah di pinggir.
     */
    fun findMainSubjectBox(conf: FloatArray, w: Int, h: Int): IntArray? {
        val n = w * h
        val binary = BooleanArray(n) { conf[it] > 0.32f }
        val comp = label(binary, w, h)
        if (comp.sizes.size <= 1) return null

        var bestLabel = 0
        var bestScore = -1f
        val sumX = FloatArray(comp.sizes.size)
        val sumY = FloatArray(comp.sizes.size)
        val sumConf = FloatArray(comp.sizes.size)
        for (i in 0 until n) {
            val l = comp.labels[i]
            if (l != 0) {
                sumX[l] += (i % w).toFloat()
                sumY[l] += (i / w).toFloat()
                sumConf[l] += conf[i]
            }
        }
        for (l in 1 until comp.sizes.size) {
            val sz = comp.sizes[l]
            if (sz < n * 0.005f) continue
            val cx = (sumX[l] / sz) / w
            val cy = (sumY[l] / sz) / h
            val distCenter = hypot((cx - 0.5f) * 1.1f, (cy - 0.52f) * 0.8f)
            val centerWeight = (1.15f - distCenter).coerceIn(0.35f, 1.15f)
            val meanC = sumConf[l] / sz
            val score = sz * centerWeight * (0.5f + 0.5f * meanC)
            if (score > bestScore) {
                bestScore = score
                bestLabel = l
            }
        }
        if (bestLabel == 0) return null

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        val mainSize = comp.sizes[bestLabel]
        for (i in 0 until n) {
            val l = comp.labels[i]
            if (l == bestLabel || (l != 0 && comp.sizes[l] >= mainSize * 0.02f && sumConf[l] / comp.sizes[l] > 0.45f)) {
                val x = i % w
                val y = i / w
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        if (maxX < minX || maxY < minY) return null

        val bw = maxX - minX + 1
        val bh = maxY - minY + 1
        val padX = max((bw * 0.20f).toInt(), (w * 0.08f).toInt())
        val padY = max((bh * 0.18f).toInt(), (h * 0.08f).toInt())
        return intArrayOf(
            max(0, minX - padX),
            max(0, minY - padY),
            min(w - 1, maxX + padX),
            min(h - 1, maxY + padY),
        )
    }

    /** Guided filter (He et al.) untuk 1 channel panduan. */
    private fun guidedFilter(guide: FloatArray, p: FloatArray, w: Int, h: Int, r: Int, eps: Float): FloatArray {
        val n = w * h
        val meanI = boxFilter(guide, w, h, r)
        val meanP = boxFilter(p, w, h, r)
        val ii = FloatArray(n) { guide[it] * guide[it] }
        val ip = FloatArray(n) { guide[it] * p[it] }
        val corrI = boxFilter(ii, w, h, r)
        val corrIp = boxFilter(ip, w, h, r)
        val a = FloatArray(n)
        val b = FloatArray(n)
        for (i in 0 until n) {
            val varI = corrI[i] - meanI[i] * meanI[i]
            val covIp = corrIp[i] - meanI[i] * meanP[i]
            val ai = covIp / (varI + eps)
            a[i] = ai
            b[i] = meanP[i] - ai * meanI[i]
        }
        val meanA = boxFilter(a, w, h, r)
        val meanB = boxFilter(b, w, h, r)
        return FloatArray(n) { (meanA[it] * guide[it] + meanB[it]).coerceIn(0f, 1f) }
    }

    private fun guidedFilterColor(
        rCh: FloatArray,
        gCh: FloatArray,
        bCh: FloatArray,
        p: FloatArray,
        w: Int,
        h: Int,
        r: Int,
        eps: Float,
    ): FloatArray {
        val n = w * h
        val lum = FloatArray(n) { 0.299f * rCh[it] + 0.587f * gCh[it] + 0.114f * bCh[it] }
        val rg = FloatArray(n) { (rCh[it] - gCh[it]) * 0.5f + 0.5f }
        val by = FloatArray(n) { (bCh[it] - 0.5f * (rCh[it] + gCh[it])) * 0.5f + 0.5f }

        val qLum = guidedFilter(lum, p, w, h, r, eps)
        val qRg = guidedFilter(rg, p, w, h, r, eps * 1.2f)
        val qBy = guidedFilter(by, p, w, h, r, eps * 1.2f)

        return FloatArray(n) { i ->
            (0.50f * qLum[i] + 0.25f * qRg[i] + 0.25f * qBy[i]).coerceIn(0f, 1f)
        }
    }

    private fun applyLocalColorAffinity(
        rCh: FloatArray,
        gCh: FloatArray,
        bCh: FloatArray,
        conf: FloatArray,
        w: Int,
        h: Int,
    ): FloatArray {
        val n = w * h
        val rad = (max(w, h) / 26).coerceIn(14, 42)

        val fgW = FloatArray(n) { if (conf[it] >= 0.78f) 1f else if (conf[it] >= 0.65f) 0.35f else 0f }
        val bgW = FloatArray(n) { if (conf[it] <= 0.15f) 1f else if (conf[it] <= 0.28f) 0.35f else 0f }

        val sumFgW = boxFilter(fgW, w, h, rad)
        val sumBgW = boxFilter(bgW, w, h, rad)

        val fgR = boxFilter(FloatArray(n) { fgW[it] * rCh[it] }, w, h, rad)
        val fgG = boxFilter(FloatArray(n) { fgW[it] * gCh[it] }, w, h, rad)
        val fgB = boxFilter(FloatArray(n) { fgW[it] * bCh[it] }, w, h, rad)

        val bgR = boxFilter(FloatArray(n) { bgW[it] * rCh[it] }, w, h, rad)
        val bgG = boxFilter(FloatArray(n) { bgW[it] * gCh[it] }, w, h, rad)
        val bgB = boxFilter(FloatArray(n) { bgW[it] * bCh[it] }, w, h, rad)

        val out = FloatArray(n)
        for (i in 0 until n) {
            val c = conf[i]
            val fw = sumFgW[i]
            val bw = sumBgW[i]

            if (c in 0.08f..0.93f && fw > 0.015f && bw > 0.015f) {
                val mFgR = fgR[i] / fw
                val mFgG = fgG[i] / fw
                val mFgB = fgB[i] / fw

                val mBgR = bgR[i] / bw
                val mBgG = bgG[i] / bw
                val mBgB = bgB[i] / bw

                val pr = rCh[i]
                val pg = gCh[i]
                val pb = bCh[i]

                val dFg = sqrt(
                    2.1f * (pr - mFgR) * (pr - mFgR) +
                        4.0f * (pg - mFgG) * (pg - mFgG) +
                        1.9f * (pb - mFgB) * (pb - mFgB)
                )
                val dBg = sqrt(
                    2.1f * (pr - mBgR) * (pr - mBgR) +
                        4.0f * (pg - mBgG) * (pg - mBgG) +
                        1.9f * (pb - mBgB) * (pb - mBgB)
                )
                val fgBgSep = sqrt(
                    2.1f * (mFgR - mBgR) * (mFgR - mBgR) +
                        4.0f * (mFgG - mBgG) * (mFgG - mBgG) +
                        1.9f * (mFgB - mBgB) * (mFgB - mBgB)
                )

                if (fgBgSep > 0.08f) {
                    val colorAffinity = (dBg / (dFg + dBg + 1e-4f)).coerceIn(0f, 1f)
                    val sepStrength = ((fgBgSep - 0.08f) / 0.35f).coerceIn(0f, 1f) * 0.35f
                    var adjusted = c * (1f - sepStrength) + colorAffinity * sepStrength

                    if (c >= 0.30f && dFg < 0.18f && dBg > dFg * 1.4f) {
                        adjusted = max(adjusted, (c + 0.25f).coerceAtMost(0.98f))
                    }
                    if (c <= 0.40f && dBg < 0.12f && dFg > dBg * 1.80f) {
                        adjusted = min(adjusted, (c - 0.20f).coerceAtLeast(0.0f))
                    }
                    out[i] = adjusted.coerceIn(0f, 1f)
                } else {
                    out[i] = c
                }
            } else if (c in 0.30f..0.75f && fw > 0.25f && bw <= 0.015f) {
                val mFgR = fgR[i] / fw
                val mFgG = fgG[i] / fw
                val mFgB = fgB[i] / fw
                val dFg = abs(rCh[i] - mFgR) + abs(gCh[i] - mFgG) + abs(bCh[i] - mFgB)
                out[i] = if (dFg < 0.45f) max(c, 0.85f) else max(c, 0.68f)
            } else {
                out[i] = c
            }
        }
        return out
    }

    private class Components(val labels: IntArray, val sizes: IntArray, val touchesBorder: BooleanArray)

    private fun label(binary: BooleanArray, w: Int, h: Int): Components {
        val n = w * h
        val labels = IntArray(n)
        val queue = IntArray(n)
        val sizes = ArrayList<Int>().apply { add(0) }
        val border = ArrayList<Boolean>().apply { add(false) }
        var next = 0
        for (start in 0 until n) {
            if (!binary[start] || labels[start] != 0) continue
            next++
            var head = 0
            var tail = 0
            queue[tail++] = start
            labels[start] = next
            var size = 0
            var touches = false
            while (head < tail) {
                val idx = queue[head++]
                size++
                val x = idx % w
                val y = idx / w
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) touches = true
                if (x > 0) {
                    val j = idx - 1
                    if (binary[j] && labels[j] == 0) { labels[j] = next; queue[tail++] = j }
                }
                if (x < w - 1) {
                    val j = idx + 1
                    if (binary[j] && labels[j] == 0) { labels[j] = next; queue[tail++] = j }
                }
                if (y > 0) {
                    val j = idx - w
                    if (binary[j] && labels[j] == 0) { labels[j] = next; queue[tail++] = j }
                }
                if (y < h - 1) {
                    val j = idx + w
                    if (binary[j] && labels[j] == 0) { labels[j] = next; queue[tail++] = j }
                }
            }
            sizes.add(size)
            border.add(touches)
        }
        return Components(labels, sizes.toIntArray(), border.toBooleanArray())
    }

    private fun cleanup(alpha: FloatArray, w: Int, h: Int) {
        val n = w * h
        val bridgeFg = BooleanArray(n) { alpha[it] > 0.24f }
        val bridgeComp = label(bridgeFg, w, h)
        if (bridgeComp.sizes.size <= 1) return

        val sumX = FloatArray(bridgeComp.sizes.size)
        val sumY = FloatArray(bridgeComp.sizes.size)
        val strongCount = IntArray(bridgeComp.sizes.size)
        for (i in 0 until n) {
            val l = bridgeComp.labels[i]
            if (l != 0) {
                sumX[l] += (i % w).toFloat()
                sumY[l] += (i / w).toFloat()
                if (alpha[i] > 0.60f) strongCount[l]++
            }
        }

        var mainLabel = 0
        var bestScore = -1f
        for (l in 1 until bridgeComp.sizes.size) {
            val sz = bridgeComp.sizes[l]
            if (strongCount[l] < 20) continue
            val cx = (sumX[l] / sz) / w
            val cy = (sumY[l] / sz) / h
            val distCenter = hypot((cx - 0.5f) * 1.1f, (cy - 0.52f) * 0.8f)
            val centerWeight = (1.15f - distCenter).coerceIn(0.35f, 1.15f)
            val score = strongCount[l] * centerWeight
            if (score > bestScore) {
                bestScore = score
                mainLabel = l
            }
        }
        if (mainLabel == 0) return

        val mainStrong = strongCount[mainLabel]
        val keepBridge = BooleanArray(bridgeComp.sizes.size)
        for (l in 1 until bridgeComp.sizes.size) {
            keepBridge[l] = (l == mainLabel) ||
                (strongCount[l] >= mainStrong * 0.03f && strongCount[l].toFloat() / bridgeComp.sizes[l] > 0.40f) ||
                (bridgeComp.touchesBorder[l] && strongCount[l] >= 40)
        }

        val keptMask = FloatArray(n) {
            val l = bridgeComp.labels[it]
            if (l != 0 && keepBridge[l]) 1f else 0f
        }
        var hasKept = false
        for (v in keptMask) {
            if (v > 0f) { hasKept = true; break }
        }
        if (hasKept) {
            val nearKept = boxFilter(keptMask, w, h, 3)
            for (i in 0 until n) {
                if (nearKept[i] <= 0.001f) alpha[i] = 0f
            }
        }

        val strictFg = BooleanArray(n) { alpha[it] > 0.48f }
        val strictComp = label(strictFg, w, h)
        var largestStrict = 0
        for (l in 1 until strictComp.sizes.size) largestStrict = max(largestStrict, strictComp.sizes[l])
        if (largestStrict > 0) {
            val minIsland = max(24, (largestStrict * 0.004f).toInt())
            for (i in 0 until n) {
                val l = strictComp.labels[i]
                if (l != 0 && strictComp.sizes[l] < minIsland) {
                    alpha[i] = 0f
                }
            }
        }

        val bg = BooleanArray(n) { alpha[it] <= 0.48f }
        val bgComp = label(bg, w, h)
        val maxHole = (n * 0.10f).toInt()
        for (i in 0 until n) {
            val l = bgComp.labels[i]
            if (l != 0 && !bgComp.touchesBorder[l] && bgComp.sizes[l] <= maxHole) {
                alpha[i] = max(alpha[i], 0.98f)
            }
        }
    }

    /** Hasil: alpha dasar 0..1 (belum dikurva), ukuran w*h. */
    fun refine(pixels: IntArray, confidence: FloatArray, w: Int, h: Int): FloatArray {
        val n = w * h
        val rCh = FloatArray(n) { ((pixels[it] shr 16) and 255) / 255f }
        val gCh = FloatArray(n) { ((pixels[it] shr 8) and 255) / 255f }
        val bCh = FloatArray(n) { (pixels[it] and 255) / 255f }

        val colorAdjusted = applyLocalColorAffinity(rCh, gCh, bCh, confidence, w, h)
        val p = FloatArray(n) { smoothstep(0.12f, 0.70f, colorAdjusted[it]) }

        val r = (max(w, h) / 210).coerceIn(3, 7)
        val q = guidedFilterColor(rCh, gCh, bCh, p, w, h, r, 6e-4f)

        cleanup(q, w, h)
        return q
    }

    /** Netralkan warna background yang "bocor" di piksel tepi semi-transparan. */
    fun defringe(pixels: IntArray, alpha: FloatArray, w: Int, h: Int): IntArray {
        val n = w * h
        val solid = FloatArray(n) { if (alpha[it] >= 0.96f) 1f else 0f }
        val rad = 4
        val sumW = boxFilter(solid, w, h, rad)
        fun channel(shift: Int): FloatArray {
            val c = FloatArray(n) { solid[it] * ((pixels[it] shr shift) and 255) }
            return boxFilter(c, w, h, rad)
        }
        val sr = channel(16)
        val sg = channel(8)
        val sb = channel(0)
        val out = pixels.copyOf()
        for (i in 0 until n) {
            val a = alpha[i]
            if (a > 0.02f && a < 0.96f && sumW[i] > 0.02f) {
                val t = (1f - a) * 0.88f
                val c = pixels[i]
                val r0 = (c shr 16) and 255
                val g0 = (c shr 8) and 255
                val b0 = c and 255
                val nr = (r0 + (sr[i] / sumW[i] - r0) * t).toInt().coerceIn(0, 255)
                val ng = (g0 + (sg[i] / sumW[i] - g0) * t).toInt().coerceIn(0, 255)
                val nb = (b0 + (sb[i] / sumW[i] - b0) * t).toInt().coerceIn(0, 255)
                out[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return out
    }

    /**
     * Menghapus karakter dari foto background (inpainting) dengan melanjutkan tekstur/struktur
     * latar kiri-kanan & atas-bawah secara mulus, sehingga saat karakter atau background digeser
     * terpisah di Mode 2 tidak ada bayangan/duplikat karakter di background.
     */
    fun inpaintBackground(srcPixels: IntArray, alpha: FloatArray, w: Int, h: Int): Bitmap {
        val n = w * h
        val rawMask = FloatArray(n) { if (alpha[it] > 0.03f) 1f else 0f }
        val dilateRad = (max(w, h) / 90).coerceIn(6, 14)
        val dilated = boxFilter(rawMask, w, h, dilateRad)
        val isHole = BooleanArray(n) { dilated[it] > 0.015f }
        val blendW = boxFilter(FloatArray(n) { if (isHole[it]) 1f else 0f }, w, h, 4)

        val filled = srcPixels.copyOf()

        // 1. Inpaint horizontal per baris dengan mirror-continuation dari strip background kiri & kanan
        val leftStrip = IntArray(w)
        val rightStrip = IntArray(w)
        for (y in 0 until h) {
            val row = y * w
            var x = 0
            while (x < w) {
                if (!isHole[row + x]) {
                    x++
                    continue
                }
                val x0 = x
                while (x < w && isHole[row + x]) x++
                val x1 = x - 1
                val span = x1 - x0 + 1

                var leftCount = 0
                var lx = x0 - 1
                while (lx >= 0 && leftCount < 140) {
                    if (!isHole[row + lx]) {
                        leftStrip[leftCount++] = srcPixels[row + lx]
                    }
                    lx--
                }

                var rightCount = 0
                var rx = x1 + 1
                while (rx < w && rightCount < 140) {
                    if (!isHole[row + rx]) {
                        rightStrip[rightCount++] = srcPixels[row + rx]
                    }
                    rx++
                }

                if (leftCount > 0 || rightCount > 0) {
                    for (ix in x0..x1) {
                        val dLeft = ix - x0
                        val dRight = x1 - ix
                        val cLeft = if (leftCount > 0) {
                            val idx = if (leftCount == 1) 0 else {
                                val period = (leftCount - 1) * 2
                                val m = dLeft % period
                                if (m < leftCount) m else period - m
                            }
                            leftStrip[idx]
                        } else rightStrip[0]

                        val cRight = if (rightCount > 0) {
                            val idx = if (rightCount == 1) 0 else {
                                val period = (rightCount - 1) * 2
                                val m = dRight % period
                                if (m < rightCount) m else period - m
                            }
                            rightStrip[idx]
                        } else leftStrip[0]

                        val t = when {
                            leftCount == 0 -> 1f
                            rightCount == 0 -> 0f
                            else -> smoothstep(0f, 1f, (ix - x0 + 0.5f) / span.toFloat())
                        }
                        val lr = ((cLeft shr 16) and 255) * (1f - t) + ((cRight shr 16) and 255) * t
                        val lg = ((cLeft shr 8) and 255) * (1f - t) + ((cRight shr 8) and 255) * t
                        val lb = (cLeft and 255) * (1f - t) + (cRight and 255) * t
                        filled[row + ix] = (0xFF shl 24) or
                            (lr.toInt().coerceIn(0, 255) shl 16) or
                            (lg.toInt().coerceIn(0, 255) shl 8) or
                            lb.toInt().coerceIn(0, 255)
                    }
                }
            }
        }

        // 2. Untuk baris yang seluruhnya tertutup karakter (mis. bagian bawah badan), lanjutkan secara vertikal dari atas/bawah
        for (x in 0 until w) {
            var lastValidColor = 0xFF181A20.toInt()
            for (y in 0 until h) {
                val idx = y * w + x
                if (!isHole[idx]) {
                    lastValidColor = srcPixels[idx]
                } else if (filled[idx] == srcPixels[idx]) {
                    filled[idx] = lastValidColor
                }
            }
        }

        // 3. Perhalus sambungan di dalam area inpaint sambil menjaga struktur vertikal/horizontal
        val rArr = FloatArray(n) { ((filled[it] shr 16) and 255).toFloat() }
        val gArr = FloatArray(n) { ((filled[it] shr 8) and 255).toFloat() }
        val bArr = FloatArray(n) { (filled[it] and 255).toFloat() }

        val smoothR = boxFilter(rArr, w, h, 3)
        val smoothG = boxFilter(gArr, w, h, 3)
        val smoothB = boxFilter(bArr, w, h, 3)

        val out = IntArray(n)
        for (i in 0 until n) {
            val bw = blendW[i].coerceIn(0f, 1f)
            if (bw <= 0.001f) {
                out[i] = (0xFF shl 24) or (srcPixels[i] and 0xFFFFFF)
            } else {
                val orig = srcPixels[i]
                val or0 = (orig shr 16) and 255
                val og0 = (orig shr 8) and 255
                val ob0 = orig and 255

                val ir = 0.65f * rArr[i] + 0.35f * smoothR[i]
                val ig = 0.65f * gArr[i] + 0.35f * smoothG[i]
                val ib = 0.65f * bArr[i] + 0.35f * smoothB[i]

                val fr = (or0 * (1f - bw) + ir * bw).toInt().coerceIn(0, 255)
                val fg = (og0 * (1f - bw) + ig * bw).toInt().coerceIn(0, 255)
                val fb = (ob0 * (1f - bw) + ib * bw).toInt().coerceIn(0, 255)
                out[i] = (0xFF shl 24) or (fr shl 16) or (fg shl 8) or fb
            }
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        return result
    }
}

// ---------------------------------------------------------------------------------------------
// Editor cutout (kuas hapus/pulihkan, undo/redo, slider tepi)
// ---------------------------------------------------------------------------------------------

class CutoutEditor private constructor(
    val width: Int,
    val height: Int,
    private val src: IntArray,
    private val base: FloatArray,
    private val fromCloudMatte: Boolean = false,
) {
    /** Bitmap hasil (ARGB, transparan di background). Diubah in-place saat mengedit. */
    val bitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    var edgeShift = 0f
        private set
    var softness = 0.20f
        private set

    private val n = width * height
    private val manualVal = ByteArray(n)
    private val manualW = ByteArray(n)

    private class Snapshot(val v: ByteArray, val w: ByteArray)

    private val undoStack = ArrayList<Snapshot>()
    private val redoStack = ArrayList<Snapshot>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    init {
        rebuildAll()
    }

    private fun curve(b: Float): Float {
        // Jika hasil langsung dari iLoveIMG cloud alpha matte dan slider belum digeser,
        // gunakan alpha asli 1:1 supaya detail helai rambut tidak berubah.
        if (fromCloudMatte && abs(edgeShift) < 0.005f && abs(softness - 0.20f) < 0.005f) {
            return b.coerceIn(0f, 1f)
        }
        val c = 0.47f - edgeShift
        val hw = 0.05f + 0.28f * softness
        return MaskRefiner.smoothstep(c - hw, c + hw, b)
    }

    private fun alphaAt(i: Int): Float {
        val a = curve(base[i])
        val w = (manualW[i].toInt() and 255) / 255f
        if (w == 0f) return a
        val v = (manualVal[i].toInt() and 255) / 255f
        return a * (1 - w) + v * w
    }

    private fun argbAt(i: Int): Int {
        val a8 = (alphaAt(i) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (a8 shl 24) or (src[i] and 0xFFFFFF)
    }

    fun rebuildAll() {
        val out = IntArray(n)
        for (i in 0 until n) out[i] = argbAt(i)
        bitmap.setPixels(out, 0, width, 0, 0, width, height)
    }

    fun setEdge(shift: Float, soft: Float) {
        edgeShift = shift.coerceIn(-0.3f, 0.3f)
        softness = soft.coerceIn(0f, 1f)
        rebuildAll()
    }

    private fun snapshot() = Snapshot(manualVal.copyOf(), manualW.copyOf())

    /** Panggil di awal tiap goresan supaya bisa di-undo. */
    fun beginStroke() {
        undoStack.add(snapshot())
        if (undoStack.size > 8) undoStack.removeAt(0)
        redoStack.clear()
    }

    /** Goresan kuas. [erase]=true menghapus, false memulihkan. Koordinat dalam piksel gambar. */
    fun brush(cx: Float, cy: Float, radius: Float, hardness: Float, erase: Boolean) {
        val x0 = max(0, floor(cx - radius).toInt())
        val x1 = min(width - 1, ceil(cx + radius).toInt())
        val y0 = max(0, floor(cy - radius).toInt())
        val y1 = min(height - 1, ceil(cy + radius).toInt())
        if (x1 < x0 || y1 < y0) return
        val inner = radius * hardness.coerceIn(0f, 0.95f)
        val target = if (erase) 0f else 1f
        val rw = x1 - x0 + 1
        val rh = y1 - y0 + 1
        val buf = IntArray(rw * rh)
        for (y in y0..y1) {
            for (x in x0..x1) {
                val i = y * width + x
                val d = hypot(x - cx, y - cy)
                if (d <= radius) {
                    val s = if (d <= inner) 1f else 1f - (d - inner) / (radius - inner + 1e-3f)
                    if (s > 0f) {
                        val cur = alphaAt(i)
                        val nv = cur * (1 - s) + target * s
                        manualVal[i] = (nv * 255f + 0.5f).toInt().coerceIn(0, 255).toByte()
                        manualW[i] = 255.toByte()
                    }
                }
                buf[(y - y0) * rw + (x - x0)] = argbAt(i)
            }
        }
        bitmap.setPixels(buf, 0, rw, x0, y0, rw, rh)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(snapshot())
        val s = undoStack.removeAt(undoStack.size - 1)
        s.v.copyInto(manualVal)
        s.w.copyInto(manualW)
        rebuildAll()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(snapshot())
        val s = redoStack.removeAt(redoStack.size - 1)
        s.v.copyInto(manualVal)
        s.w.copyInto(manualW)
        rebuildAll()
    }

    /** Buang semua koreksi manual dan kembalikan slider ke default. */
    fun resetToAuto() {
        beginStroke()
        manualVal.fill(0)
        manualW.fill(0)
        edgeShift = 0f
        softness = 0.20f
        rebuildAll()
    }

    /** Hasil akhir yang dipangkas ke area subjek (alpha > ~2%). */
    fun finalCropped(): Bitmap = finalCroppedWithBounds().first

    /**
     * Hasil akhir yang dipangkas rapat ke area karakter beserta koordinat relatifnya
     * `[cxFrac, cyFrac, wFrac, hFrac]` di dalam foto asli.
     */
    fun finalCroppedWithBounds(): Pair<Bitmap, FloatArray> {
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (alphaAt(y * width + x) > 0.02f) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) {
            return bitmap.copy(Bitmap.Config.ARGB_8888, false) to floatArrayOf(0.5f, 0.5f, 1f, 1f)
        }
        val pad = 2
        val l = max(0, minX - pad)
        val t = max(0, minY - pad)
        val r = min(width - 1, maxX + pad)
        val b = min(height - 1, maxY + pad)
        val cw = r - l + 1
        val ch = b - t + 1
        val cropped = Bitmap.createBitmap(bitmap, l, t, cw, ch)
        val bounds = floatArrayOf(
            (l + r + 1) / (2f * width),
            (t + b + 1) / (2f * height),
            cw.toFloat() / width,
            ch.toFloat() / height,
        )
        return cropped to bounds
    }

    /**
     * Menghasilkan Bitmap background bersih (karakter dihapus/di-inpaint dari latar)
     * agar background dan karakter benar-benar terpisah.
     */
    fun buildCleanBackground(): Bitmap {
        val currentAlpha = FloatArray(n) { alphaAt(it) }
        return MaskRefiner.inpaintBackground(src, currentAlpha, width, height)
    }

    companion object {
        /**
         * Proses lengkap di background thread:
         * 1. Coba cloud AI (Remove.bg jika ber-API-key, lalu BRIA RMBG-1.4 / iLoveIMG / BiRefNet tanpa API key).
         * 2. Jika tidak ada internet / cloud gagal, gunakan segmentasi on-device ML Kit / Border Color + Guided Filter + Defringe.
         */
        suspend fun create(
            original: Bitmap,
            remover: BackgroundRemover,
            onProgress: (String) -> Unit = {},
        ): CutoutCreationResult {
            val w = original.width
            val h = original.height
            val n = w * h

            // 1. Coba Cloud AI terlebih dahulu
            val cloudResult = remover.removeBackgroundDirect(original, onProgress)
            val notice = remover.consumeLastNotice()
            if (cloudResult != null) {
                val cloudCutout = cloudResult.bitmap
                val editor = withContext(Dispatchers.Default) {
                    val srcPixels = IntArray(n)
                    original.getPixels(srcPixels, 0, w, 0, 0, w, h)

                    val cloudPixels = IntArray(n)
                    cloudCutout.getPixels(cloudPixels, 0, w, 0, 0, w, h)
                    if (cloudCutout !== original) cloudCutout.recycle()

                    val baseAlpha = FloatArray(n) { i -> ((cloudPixels[i] ushr 24) and 255) / 255f }
                    val mergedRgb = if (cloudResult.preserveCloudRgb) {
                        // Gunakan RGB studio dari cloud PNG asli di area subjek, dan RGB asli di luar agar kuas "Pulihkan" tetap utuh
                        IntArray(n) { i ->
                            if (baseAlpha[i] > 0.05f) {
                                (0xFF shl 24) or (cloudPixels[i] and 0xFFFFFF)
                            } else {
                                (0xFF shl 24) or (srcPixels[i] and 0xFFFFFF)
                            }
                        }
                    } else {
                        // Untuk WebP/matte yang di-upscale ke resolusi asli, gunakan piksel RGB asli yang tajam + defringe tepi
                        MaskRefiner.defringe(srcPixels, baseAlpha, w, h)
                    }
                    CutoutEditor(w, h, mergedRgb, baseAlpha, fromCloudMatte = true)
                }
                return CutoutCreationResult(
                    editor = editor,
                    engineLabel = cloudResult.engineLabel,
                    isCloud = true,
                    notice = notice,
                )
            }

            // 2. Fallback On-Device jika offline / cloud tidak merespons
            onProgress("Memproses pemisahan AI lokal di perangkat...")
            val maxSide = max(w, h)
            val scaleDown = if (maxSide > 800) 800f / maxSide else 1f
            val scaledBmp = if (scaleDown < 0.99f) {
                Bitmap.createScaledBitmap(
                    original,
                    max(1, (w * scaleDown).toInt()),
                    max(1, (h * scaleDown).toInt()),
                    true
                )
            } else original

            val confScaled = remover.confidence(scaledBmp)
            val fullConf = if (scaledBmp !== original) {
                val up = MaskRefiner.resample(confScaled, scaledBmp.width, scaledBmp.height, w, h)
                scaledBmp.recycle()
                up
            } else {
                confScaled
            }

            val editor = withContext(Dispatchers.Default) {
                val pixels = IntArray(n)
                original.getPixels(pixels, 0, w, 0, 0, w, h)
                val base = MaskRefiner.refine(pixels, fullConf, w, h)
                val clean = MaskRefiner.defringe(pixels, base, w, h)
                CutoutEditor(w, h, clean, base, fromCloudMatte = false)
            }
            return CutoutCreationResult(
                editor = editor,
                engineLabel = "Offline AI Perangkat",
                isCloud = false,
                notice = notice,
            )
        }
    }
}
