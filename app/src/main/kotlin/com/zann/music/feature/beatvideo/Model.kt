package com.zann.music.feature.beatvideo

import kotlinx.coroutines.flow.MutableStateFlow

data class WordTimestamp(
    val text: String,
    val startTime: Double,
    val endTime: Double,
    val hasTrailingSpace: Boolean = true
)

data class LyricsEntry(
    val time: Long,
    val text: String,
    val words: List<WordTimestamp>? = null,
    val romanizedTextFlow: MutableStateFlow<String?> = MutableStateFlow(null),
    val translatedTextFlow: MutableStateFlow<String?> = MutableStateFlow(null),
    val agent: String? = null,
    val isBackground: Boolean = false,
    val isInstrumental: Boolean = false,
    val endTime: Long = -1L,
    val isIntervalIndicator: Boolean = false,
    val intervalGapStart: Long = -1L,
    val intervalGapEnd: Long = -1L
) : Comparable<LyricsEntry> {
    override fun compareTo(other: LyricsEntry): Int = (time - other.time).toInt()

    /**
     * Returns the effective end time for this entry. If [endTime] is set use it; otherwise
     * fall back to the last word timestamp (in ms) or estimate based on a default duration.
     * For word-synced lyrics, this accurately reflects when the line finishes playing.
     * For standard LRC lines, returns time + estimatedDurationMs (defaults to 3 seconds).
     */
    fun effectiveEndTime(estimatedDurationMs: Long = 3000L): Long {
        if (endTime > 0L) return endTime
        val lastWordEndMs = words?.maxOfOrNull { (it.endTime * 1000).toLong() } ?: -1L
        if (lastWordEndMs > 0L) return lastWordEndMs
        // For standard LRC without word timings, estimate based on next line distance or default
        return time + estimatedDurationMs
    }

    companion object {
        val HEAD_LYRICS_ENTRY = LyricsEntry(0L, "")
    }
}

enum class VideoLyricsCardStyle {
    NORMAL,      // Tanpa CD, hanya gambar album dan nama musik serta artis di bawahnya
    KASET,       // CD / Kaset jewel case dengan disc berputar
    LYRICS_CODE, // LyricsCode Style: Editor kode JS gelap, syntax highlight, kursor merah & visual vektor neon
    CYBER_ORBIT; // Cyber Orbit HUD Style: 3D Tron grid, radar HUD rings, circular orbiting text + floating glass player card, RGB chromatic glitch & neon kinetic words
}

enum class VideoLyricsEffectStyle {
    KINETIC_SHAKE, // Efek Alight Motion: Camera Shake, 3D Sway, Zoom Beat, Word-by-Word Pop + Vertical Motion Blur & Glow (seperti di video)
    SMOOTH_FLOAT,  // Efek 3D Perspektif Mengambang Halus dengan beragam animasi sinematik
    STATIC_CLASSIC // Klasik Statis (hanya teks naik)
}

enum class VideoLyricsFloatAnimation(
    val displayName: String,
    val description: String
) {
    ORBIT_3D("Orbit 3D", "Kamera berputar pelan mengelilingi lirik"),
    WAVE_CASCADE("Gelombang", "Kata-kata bergelombang bergantian"),
    DEPTH_ZOOM("Zoom Kedalaman", "Maju-mundur menembus kedalaman"),
    PERSPECTIVE_FLIP("Flip Perspektif", "Balik 3D antar baris"),
    PENDULUM_TILT("Ayunan", "Miring mengayun seperti bandul"),
    HORIZON_DRIFT("Hanyut Horizon", "Menyamping pelan ke cakrawala"),
    BEAT_PULSE_3D("Denyut Beat 3D", "Berdenyut mengikuti beat"),
    AUTO_CINEMATIC("Sinematik Otomatis", "Berganti gaya otomatis sepanjang lagu")
}
