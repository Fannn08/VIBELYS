package com.zann.music.feature.vsocial

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import com.zann.music.BuildConfig
import com.zann.music.feature.social.SocialIdentity
import com.zann.music.ui.components.SafeBannerVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Sampul video profil (dari VIBELYS 2.1.19). Video dipilih dari galeri, diperiksa, lalu diunggah: satu bingkai
 * pertama sebagai poster (rute sampul foto, supaya orang yang belum selesai mengunduh video tetap melihat gambar),
 * disusul videonya berpotong-potong ke `/v1/banner/video`. Pengunjung profil memutar video itu berulang tanpa suara.
 */
internal object VsBannerVideo {
    /** Batas dari server: 14 potongan x 450 KB. */
    const val MAX_BYTES = 6_000_000L
    private const val CHUNK_BYTES = 450_000
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build() }

    sealed interface Result {
        object Done : Result
        object TooBig : Result
        object Unusable : Result
        object Offline : Result
    }

    /** Salin video terpilih ke cache (berhenti kalau melebihi [MAX_BYTES]); null = tidak terbaca atau terlalu besar. */
    private fun copyToCache(context: Context, uri: Uri): Pair<File?, Boolean> {
        val target = File(context.cacheDir, "vs_banner_upload.mp4")
        target.delete()
        var tooBig = false
        val ok = runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return@runCatching false
            input.use { src ->
                target.outputStream().use { dst ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = src.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) { tooBig = true; return@runCatching false }
                        dst.write(buf, 0, n)
                    }
                }
            }
            target.length() > 0L
        }.getOrDefault(false)
        if (!ok) { target.delete(); return null to tooBig }
        return target to false
    }

    /** Bingkai video -> JPEG 720x405 (dipotong tengah), kualitas diturunkan sampai <= [maxBytes]; base64 atau null. */
    private fun posterBase64(file: File, maxBytes: Int): String? {
        val frame: Bitmap = SafeBannerVideo.probe(file).second ?: return null
        return runCatching {
            val w = 720
            val h = 405
            val target = w.toFloat() / h
            val cw: Int
            val ch: Int
            if (frame.width.toFloat() / frame.height > target) { ch = frame.height; cw = (ch * target).toInt() } else { cw = frame.width; ch = (cw / target).toInt() }
            val crop = Bitmap.createBitmap(frame, (frame.width - cw) / 2, (frame.height - ch) / 2, cw.coerceAtLeast(1), ch.coerceAtLeast(1))
            val scaled = Bitmap.createScaledBitmap(crop, w, h, true)
            var q = 85
            var bytes: ByteArray
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
                bytes = out.toByteArray()
                q -= 8
            } while (bytes.size > maxBytes && q > 20)
            if (bytes.size > maxBytes) null else Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrNull()
    }

    /** Pilih video -> unggah poster lalu video. Berkas sementara selalu dihapus. */
    suspend fun upload(context: Context, uri: Uri): Result = withContext(Dispatchers.IO) {
        val (file, tooBig) = copyToCache(context, uri)
        if (file == null) return@withContext if (tooBig) Result.TooBig else Result.Unusable
        try {
            val (playable, _) = SafeBannerVideo.probe(file)
            if (!playable) return@withContext Result.Unusable
            val poster = posterBase64(file, 115_000) ?: return@withContext Result.Unusable
            if (VsApi.setBanner(context, poster, keepVideo = true) == null) return@withContext Result.Offline
            if (sendChunks(context, file)) Result.Done else Result.Offline
        } finally {
            file.delete()
        }
    }

    private suspend fun sendChunks(context: Context, file: File): Boolean {
        val base = BuildConfig.ANALYTICS_URL
        if (base.isBlank()) return false
        val user = SocialIdentity.current(context.applicationContext) ?: return false
        val name = user.username ?: return false
        val total = ((file.length() + CHUNK_BYTES - 1) / CHUNK_BYTES).toInt().coerceAtLeast(1)
        val ver = System.currentTimeMillis()
        return runCatching {
            file.inputStream().use { input ->
                val buf = ByteArray(CHUNK_BYTES)
                for (idx in 0 until total) {
                    var read = 0
                    while (read < CHUNK_BYTES) {
                        val n = input.read(buf, read, CHUNK_BYTES - read)
                        if (n < 0) break
                        read += n
                    }
                    if (read <= 0) return@runCatching false
                    val chunk = JSONObject().put("u", name).put("s", user.token)
                        .put("ver", ver).put("idx", idx).put("total", total)
                        .put("data", Base64.encodeToString(buf, 0, read, Base64.NO_WRAP))
                    val req = Request.Builder().url(base.trimEnd('/') + "/v1/banner/video")
                        .header("x-zann-key", BuildConfig.ANALYTICS_KEY).post(chunk.toString().toRequestBody(JSON)).build()
                    if (!client.newCall(req).execute().use { it.isSuccessful }) return@runCatching false
                }
                true
            }
        }.getOrDefault(false)
    }
}
