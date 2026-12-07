package com.zann.music.data.room.watch

import kotlin.math.min

/**
 * Pilihan kualitas video nobar. Pilihan ini HANYA berlaku di perangkat sendiri (tidak dikirim ke server dan
 * tidak mengubah apa pun untuk anggota lain): kecepatan internet tiap anggota berbeda, dan posisi / jeda tetap
 * disinkronkan oleh Host seperti biasa.
 *
 * [AUTO] = ExoPlayer memilih sendiri (adaptif menurut kecepatan jaringan). Yang lain mengunci satu trek video lewat
 * `TrackSelectionOverride` pada TrackSelector: trek tertinggi yang tingginya <= [maxHeight].
 *
 * @property minHeightExclusive batas bawah (tidak termasuk) untuk memutuskan apakah pilihan ini "ada" pada sumber:
 *   720p tersedia kalau ada trek 361..720, bukan sekadar trek 144.
 */
enum class WatchQuality(val key: String, val label: String, val maxHeight: Int, val minHeightExclusive: Int) {
    AUTO("auto", "Auto", Int.MAX_VALUE, 0),
    P360("360", "360p", 360, 0),
    P720("720", "720p", 720, 360),
    P1080("1080", "1080p", 1080, 720);

    companion object {
        fun of(key: String?): WatchQuality = values().firstOrNull { it.key == key } ?: AUTO
    }
}

/** Satu trek video yang tersedia di sumber: [index] = nomor trek di grup video pemutar. */
data class VideoRung(val index: Int, val height: Int, val bitrate: Int = 0)

/** Logika pilihan kualitas murni (tanpa Android), supaya bisa dites. */
object WatchQualityPicker {
    /** Tinggi untuk label kualitas: sisi pendek, jadi video vertikal 1080x1920 tetap "1080p". */
    fun heightOf(width: Int, height: Int): Int = if (width > 0 && height > 0) min(width, height) else height

    /**
     * Trek yang harus dikunci untuk [q], atau null untuk [WatchQuality.AUTO] / tidak ada trek.
     * Aturan: trek tertinggi yang tingginya <= batas; pada tinggi yang sama, bitrate tertinggi. Kalau semua trek
     * lebih tinggi dari batas, ambil yang terendah (lebih baik tetap tampil daripada tidak ada gambar).
     */
    fun pick(rungs: List<VideoRung>, q: WatchQuality): VideoRung? {
        if (q == WatchQuality.AUTO || rungs.isEmpty()) return null
        val under = rungs.filter { it.height <= q.maxHeight }
        val height = if (under.isNotEmpty()) under.maxOf { it.height } else rungs.minOf { it.height }
        return rungs.filter { it.height == height }.maxByOrNull { it.bitrate }
    }

    /**
     * Apakah [q] bisa dipilih. [WatchQuality.AUTO] selalu bisa. Pilihan lain hanya kalau sumber punya LEBIH dari
     * satu trek dan ada trek di rentang pilihan itu (sumber YouTube lama / tautan langsung punya satu kualitas saja).
     */
    fun isAvailable(rungs: List<VideoRung>, q: WatchQuality): Boolean {
        if (q == WatchQuality.AUTO) return true
        if (rungs.size < 2) return false
        return rungs.any { it.height > q.minHeightExclusive && it.height <= q.maxHeight }
    }

    /** Teks tombol kualitas: "Auto" / "Auto · 720p" (tinggi yang sedang tampil) / "360p". */
    fun badge(q: WatchQuality, playingHeight: Int): String = when {
        q != WatchQuality.AUTO -> q.label
        playingHeight > 0 -> "Auto · ${playingHeight}p"
        else -> "Auto"
    }
}
