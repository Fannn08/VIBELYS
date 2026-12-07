package com.zann.music.data.youtube

import com.zann.music.data.settings.AudioQuality

data class AudioCandidate(
    val itag: Int,
    val url: String,
    val bitrate: Int,
    val codec: String,
    val mimeType: String,
    val isDrc: Boolean,
    val trackKind: TrackKind,
    val progressive: Boolean,
    val contentLength: Long,
    /** Rentang byte berkas (init + indeks segmen), dipakai nobar untuk menyusun manifes DASH. -1 = tidak diketahui. */
    val initStart: Long = -1L,
    val initEnd: Long = -1L,
    val indexStart: Long = -1L,
    val indexEnd: Long = -1L,
    val sampleRate: Int = 0,
    val channels: Int = 0,
) {
    /** Berkas ini punya rentang init + indeks yang sah, jadi bisa dimasukkan ke manifes DASH (`SegmentBase`). */
    val hasRanges: Boolean get() = initStart >= 0 && initEnd > initStart && indexStart > initEnd && indexEnd > indexStart

    val kbps: Int get() = (bitrate + 500) / 1000
}

data class VideoCandidate(
    val itag: Int,
    val url: String,
    val height: Int,
    val bitrate: Int,
    val codec: String,
    val mimeType: String,
    val progressive: Boolean,
    val width: Int = 0,
    val fps: Int = 0,
    val initStart: Long = -1L,
    val initEnd: Long = -1L,
    val indexStart: Long = -1L,
    val indexEnd: Long = -1L,
) {
    /** Lihat [AudioCandidate.hasRanges]. */
    val hasRanges: Boolean get() = initStart >= 0 && initEnd > initStart && indexStart > initEnd && indexEnd > indexStart
}

/** Hasil [StreamSelector.pickAdaptive]: satu keluarga kodek video (tiap tinggi satu trek, naik) + satu audio. */
data class AdaptivePick(val video: List<VideoCandidate>, val audio: AudioCandidate)

enum class TrackKind {
    ORIGINAL,
    SECONDARY,
}

object StreamSelector {
    const val NORMAL_MAX_BITRATE = 140_000

    const val LOW_MIN_BITRATE = 60_000

    const val VIDEO_MAX_HEIGHT = 480

    fun pickAudio(all: List<AudioCandidate>, quality: AudioQuality, preferredItag: Int? = null): AudioCandidate? {
        val playable = all.filter { it.progressive && it.url.isNotBlank() && it.bitrate > 0 }
        if (playable.isEmpty()) return null
        val clean = playable.filterNot { it.isDrc }.ifEmpty { playable }
        val pool = clean.filter { it.trackKind == TrackKind.ORIGINAL }.ifEmpty { clean }

        preferredItag?.let { itag -> pool.firstOrNull { it.itag == itag }?.let { return it } }

        // Bitrates are in bits per second (see StreamResolver: NewPipe's itag average is in kbps and is
        // scaled up there). Opus wins a tie, being the better codec at the same rate.
        val ranked = pool.sortedWith(compareBy<AudioCandidate> { it.bitrate }.thenBy { if (it.isOpus) 1 else 0 })
        return when (quality) {
            AudioQuality.HIGH, AudioQuality.LOSSLESS -> ranked.last()
            AudioQuality.NORMAL -> ranked.lastOrNull { it.bitrate <= NORMAL_MAX_BITRATE } ?: ranked.first()
            AudioQuality.LOW -> ranked.firstOrNull { it.bitrate >= LOW_MIN_BITRATE } ?: ranked.first()
        }
    }

    fun pickVideo(all: List<VideoCandidate>, maxHeight: Int = VIDEO_MAX_HEIGHT): VideoCandidate? {
        val usable = all.filter { it.progressive && it.url.isNotBlank() && it.height > 0 }
        // Nothing at or under the cap: take the smallest rendition there is rather than no video at all.
        val playable = usable.filter { it.height <= maxHeight }.ifEmpty { listOfNotNull(usable.minByOrNull { it.height }) }
        if (playable.isEmpty()) return null
        return playable.sortedWith(
            compareBy<VideoCandidate> { it.codecRank }.thenBy { it.height }.thenBy { -it.bitrate }
        ).last()
    }

    /** Tinggi tertinggi yang dimasukkan ke manifes nobar. 1080p cukup untuk layar HP dan menjaga kuota / dekoder. */
    const val ADAPTIVE_MAX_HEIGHT = 1080

    /** Batas fps pilihan utama: 60 fps hanya dipakai kalau sebuah tinggi tidak punya trek <= 30 fps. */
    private const val PREFERRED_MAX_FPS = 30

    /**
     * Pilih trek untuk nobar adaptif (video-only + audio-only, digabung lewat manifes DASH sehingga TrackSelector bisa
     * memilih resolusi).
     * - Video: hanya yang punya rentang init/indeks sah, <= [maxHeight]. Satu keluarga kodek saja: H.264 (AVC) lebih
     *   dulu karena didekode perangkat keras di hampir semua HP, lalu VP9. AV1 dan lainnya dilewati.
     * - Satu trek per tinggi: fps <= 30 diutamakan, lalu bitrate tertinggi. Hasil urut naik menurut tinggi.
     * - Audio: M4A (AAC) diutamakan, bukan DRC, trek asli; bitrate tertinggi.
     * Null kalau tidak ada gabungan yang lengkap (pemutar lalu memakai stream gabungan seperti sebelumnya).
     */
    fun pickAdaptive(
        video: List<VideoCandidate>,
        audio: List<AudioCandidate>,
        maxHeight: Int = ADAPTIVE_MAX_HEIGHT,
    ): AdaptivePick? {
        val aOk = audio.filter { it.progressive && it.url.isNotBlank() && it.hasRanges && it.bitrate > 0 }
            .filterNot { it.isDrc }
            .let { all -> all.filter { it.trackKind == TrackKind.ORIGINAL }.ifEmpty { all } }
        val bestAudio = (aOk.filter { it.mimeType.contains("mp4", ignoreCase = true) }.ifEmpty { aOk }).maxByOrNull { it.bitrate }
            ?: return null
        val vOk = video.filter { it.progressive && it.url.isNotBlank() && it.hasRanges && it.height in 1..maxHeight }
        for (family in listOf(CodecFamily.AVC, CodecFamily.VP9)) {
            val inFamily = vOk.filter { it.family == family }
            if (inFamily.isEmpty()) continue
            val perHeight = inFamily.groupBy { it.height }.map { (_, group) ->
                val calm = group.filter { it.fps in 0..PREFERRED_MAX_FPS }.ifEmpty { group }
                calm.maxByOrNull { it.bitrate }!!
            }.sortedBy { it.height }
            return AdaptivePick(perHeight, bestAudio)
        }
        return null
    }

    private enum class CodecFamily { AVC, VP9, OTHER }

    private val VideoCandidate.family: CodecFamily
        get() = when {
            codec.startsWith("avc", ignoreCase = true) -> CodecFamily.AVC
            codec.startsWith("vp9", ignoreCase = true) || codec.startsWith("vp09", ignoreCase = true) -> CodecFamily.VP9
            else -> CodecFamily.OTHER
        }

    private val AudioCandidate.isOpus get() = codec.contains("opus", ignoreCase = true)
    private val VideoCandidate.codecRank: Int
        get() = when {
            codec.startsWith("avc", ignoreCase = true) -> 2
            codec.startsWith("vp9", ignoreCase = true) || codec.startsWith("vp09", ignoreCase = true) -> 1
            codec.isBlank() && mimeType.contains("mp4") -> 2
            else -> 0
        }
}
