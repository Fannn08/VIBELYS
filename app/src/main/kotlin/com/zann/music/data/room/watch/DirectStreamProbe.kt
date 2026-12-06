package com.zann.music.data.room.watch

import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Menentukan cara memutar tautan video langsung (bukan YouTube).
 *
 * Urutan: (1) tebak dari ekstensi tanpa jaringan; (2) kalau ekstensi tidak ada / tidak dikenal, minta 1 KB pertama
 * berkas (Range) lalu lihat Content-Type dan isinya. Tautan streaming tanpa ekstensi (mis. `/stream?id=7`)
 * jadi bisa diputar, dan halaman web biasa (HTML) dikenali sebagai [Kind.NOT_MEDIA] lalu diserahkan ke
 * [WebStreamSniffer] untuk dicari alamat video aslinya.
 *
 * Pemeriksaan ini best-effort: kalau jaringan gagal saat memeriksa, hasilnya [Kind.PROGRESSIVE] dan
 * ExoPlayer sendiri yang melaporkan galat pemutaran.
 */
object DirectStreamProbe {
    enum class Kind {
        /** Daftar putar HLS (.m3u8). */
        HLS,

        /** Berkas video/audio biasa (mp4, webm, mov, mkv, ts, ...): ExoPlayer mengenali formatnya dari isi berkas. */
        PROGRESSIVE,

        /** Bukan media (halaman HTML dsb.). */
        NOT_MEDIA,

        /** Media yang pemutar ini belum mendukung (DASH .mpd, Smooth Streaming .ism). */
        UNSUPPORTED,
    }

    private val PROGRESSIVE_EXT = setOf(
        "mp4", "m4v", "mov", "webm", "mkv", "3gp", "3g2", "ts", "m2ts", "flv", "ogv", "mpg", "mpeg",
        "mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "wav", "mka",
    )
    private val UNSUPPORTED_EXT = setOf("mpd", "ism", "ismv", "isma")
    private val HLS_TYPES = setOf(
        "application/vnd.apple.mpegurl", "application/x-mpegurl", "application/mpegurl",
        "audio/mpegurl", "audio/x-mpegurl",
    )
    private val UNSUPPORTED_TYPES = setOf("application/dash+xml", "application/vnd.ms-sstr+xml")
    private const val PROBE_BYTES = 1024L

    private val client by lazy {
        OkHttpClient.Builder()
            .callTimeout(8, TimeUnit.SECONDS)
            .connectTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    /** Ekstensi berkas pada path tautan (huruf kecil), atau "" kalau segmen terakhir tidak punya titik. */
    fun extensionOf(url: String): String {
        val path = try { URI(url).path.orEmpty() } catch (_: Exception) { return "" }
        val last = path.substringAfterLast('/')
        return if ('.' in last) last.substringAfterLast('.').lowercase(Locale.ROOT) else ""
    }

    /** Tebakan dari ekstensi saja. null = tidak bisa dipastikan, perlu diperiksa lewat jaringan. */
    fun fromExtension(url: String): Kind? {
        val ext = extensionOf(url)
        return when {
            ext == "m3u8" || ext == "m3u" -> Kind.HLS
            ext in UNSUPPORTED_EXT -> Kind.UNSUPPORTED
            ext in PROGRESSIVE_EXT -> Kind.PROGRESSIVE
            else -> null
        }
    }

    /** Klasifikasi dari Content-Type dan awal isi berkas. Murni, mudah dites. */
    fun classify(contentType: String?, head: ByteArray): Kind {
        val type = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val text = String(head, 0, minOf(head.size, 256), Charsets.ISO_8859_1).trimStart('\uFEFF', 'ï', '»', '¿', ' ', '\t', '\r', '\n')
        val lower = text.lowercase(Locale.ROOT)
        return when {
            text.startsWith("#EXTM3U") -> Kind.HLS
            type in HLS_TYPES -> Kind.HLS
            type in UNSUPPORTED_TYPES || lower.startsWith("<mpd") -> Kind.UNSUPPORTED
            type.startsWith("text/html") || type == "application/xhtml+xml" ||
                lower.startsWith("<!doctype html") || lower.startsWith("<html") -> Kind.NOT_MEDIA
            else -> Kind.PROGRESSIVE
        }
    }

    /**
     * Tentukan jenis tautan. Tidak pernah melempar kecuali pembatalan coroutine; galat jaringan = [Kind.PROGRESSIVE].
     * [fetch] bisa diganti di tes.
     */
    suspend fun probe(
        url: String,
        fetch: suspend (String) -> Pair<String?, ByteArray>? = ::fetchHead,
    ): Kind {
        fromExtension(url)?.let { return it }
        return try {
            val got = fetch(url) ?: return Kind.PROGRESSIVE
            classify(got.first, got.second)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Kind.PROGRESSIVE
        }
    }

    /** 1 KB pertama lewat GET + Range (lebih luas diterima server daripada HEAD). null = server menolak / galat. */
    private suspend fun fetchHead(url: String): Pair<String?, ByteArray>? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .header("Range", "bytes=0-${PROBE_BYTES - 1}")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
            .build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return@use null
            r.header("Content-Type") to (r.peekBody(PROBE_BYTES).bytes())
        }
    }
}
