package com.zann.music.data.youtube

import java.text.Normalizer
import java.util.Locale

/**
 * Rujukan ke satu channel YouTube yang mau dibuka Host.
 *
 * [id] = id channel (`UC` + 22 karakter) kalau sudah diketahui (kartu Beranda YouTube biasanya punya). Null = belum
 * diketahui (mis. dari Detail Nonton, karena server hanya menyimpan nama + foto channel); halaman channel lalu mencarinya
 * dari [videoId] lewat ekstraksi NewPipe yang sama dengan pemutar. [name] dan [avatar] dipakai untuk header sementara
 * sebelum data channel asli selesai dimuat.
 */
data class YtChannelRef(
    val id: String? = null,
    val name: String = "",
    val avatar: String? = null,
    val videoId: String? = null,
) {
    /** Id yang lolos [YtChannelRefs.isValidId], atau null. */
    val validId: String? get() = id?.takeIf { YtChannelRefs.isValidId(it) }

    /** Kunci identitas untuk membedakan satu channel dari channel lain. */
    val key: String get() = validId?.let { "id:$it" } ?: ("video:" + videoId.orEmpty())

    companion object {
        /** Rujukan dari kartu video Beranda YouTube. */
        fun of(video: YtVideo) = YtChannelRef(
            id = video.channelId,
            name = video.channel,
            avatar = video.channelAvatar,
            videoId = video.id,
        )
    }
}

/** Header halaman channel. [subscribers] = -1 kalau YouTube tidak memberi angkanya (channel menyembunyikannya). */
data class YtChannelHeader(
    val id: String,
    val name: String,
    val avatar: String?,
    val subscribers: Long = -1L,
)

object YtChannelRefs {
    private val CHANNEL_ID = Regex("^UC[A-Za-z0-9_-]{22}$")

    /** Id channel YouTube yang sah. Dicek sebelum dipakai membentuk alamat, supaya tidak ada masukan aneh yang lolos. */
    fun isValidId(id: String?): Boolean = id != null && CHANNEL_ID.matches(id)

    /** Alamat halaman channel untuk ekstraktor, atau null kalau [id] tidak sah. */
    fun url(id: String?): String? = id?.takeIf { isValidId(it) }?.let { "https://www.youtube.com/channel/$it" }
}

/** Pemformat teks untuk header channel. Murni (tanpa Android). */
object YtChannelFormat {
    /** 1_250_000 -> "1,3 jt subscriber". Negatif = tidak diketahui (null). */
    fun subscribers(n: Long): String? {
        if (n < 0L) return null
        val text = when {
            n >= 1_000_000_000L -> short(n / 1_000_000_000.0) + " M"
            n >= 1_000_000L -> short(n / 1_000_000.0) + " jt"
            n >= 1_000L -> short(n / 1_000.0) + " rb"
            else -> n.toString()
        }
        return "$text subscriber"
    }

    private fun short(v: Double): String {
        val rounded = Math.round(v * 10.0) / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString().replace('.', ',')
    }
}

/**
 * Pencarian judul di dalam channel. NewPipe tidak punya "cari di channel" untuk YouTube, jadi pencarian menyaring video
 * channel yang sudah dimuat (dan ViewModel memuat halaman berikutnya selagi hasilnya masih sedikit).
 *
 * Aturan: huruf besar-kecil dan tanda aksen diabaikan; kata kunci dipecah per spasi dan SEMUA kata harus ada di judul
 * (urutan bebas). Kata kunci kosong = tidak menyaring.
 */
object YtChannelSearch {
    /** Huruf kecil, tanpa aksen, spasi berlebih dirapikan. */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            .lowercase(Locale.ROOT)
            .trim()
            .replace(Regex("\\s+"), " ")

    fun isActive(query: String): Boolean = normalize(query).isNotEmpty()

    fun matches(title: String, query: String): Boolean {
        val words = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return true
        val haystack = normalize(title)
        return words.all { haystack.contains(it) }
    }

    fun filter(videos: List<YtVideo>, query: String): List<YtVideo> =
        if (!isActive(query)) videos else videos.filter { matches(it.title, query) }
}
