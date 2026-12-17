package com.zann.music.feature.beatvideo

import android.graphics.Typeface
import android.os.Build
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
    AUTO_CINEMATIC(
        "Sinematik Mix",
        "Otomatis berganti mulus antar 7 gaya animasi 3D di setiap bait lirik"
    ),
    ORBIT_3D(
        "Orbit 3D",
        "Kamera mengorbit 3D angka-8 dengan perspektif pitch, yaw & kilau kaca"
    ),
    DEPTH_ZOOM(
        "Dolly Zoom",
        "Efek kedalaman Z-axis maju-mundur dengan separasi paralaks 3D"
    ),
    PENDULUM_TILT(
        "Ayunan 3D",
        "Ayunan pendulum 3D berirama dengan efek kata melayang bergelombang"
    ),
    WAVE_CASCADE(
        "Gelombang Kata",
        "Tiap kata menari mengikuti gelombang 3D + sapuan cahaya aktif"
    ),
    PERSPECTIVE_FLIP(
        "Flip 3D",
        "Transisi balik perspektif 3D pada setiap pergantian baris lirik"
    ),
    HORIZON_DRIFT(
        "Melayang Bebas",
        "Gerakan melayang bebas ala gravitasi nol + aura cahaya lembut"
    ),
    BEAT_PULSE_3D(
        "3D Pulse Neon",
        "Hentakan sudut 3D mengikuti ritme musik dengan glow neon sinematik"
    )
}

/** Huruf tebal sistem untuk video (bobot 100-900). */
internal fun exporterTypeface(weight: Int): Typeface =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Typeface.create(Typeface.DEFAULT, weight, false)
    } else {
        Typeface.create(Typeface.DEFAULT, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
    }
