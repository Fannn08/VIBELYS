package com.zann.music.data.youtube

import java.util.Locale

/**
 * Menyusun manifes DASH (MPD) statis untuk satu video YouTube dari trek video-only dan audio-only hasil NewPipe.
 *
 * Kenapa manifes buatan sendiri: YouTube hanya memberi satu stream gabungan (maks. 360p / kadang 720p). Resolusi lebih
 * tinggi hanya ada sebagai trek video terpisah. Dengan semua trek video dalam SATU AdaptationSet, ExoPlayer melihatnya
 * sebagai satu grup trek video, dan TrackSelector (`TrackSelectionOverride`) bisa mengunci 360p / 720p / 1080p atau
 * membiarkan Auto (ABR) memilih. Manifes diurai di perangkat (`DashManifestParser`), tidak ada permintaan jaringan
 * untuk manifes. Tiap trek memakai `BaseURL` + `SegmentBase` (rentang byte init + indeks `sidx` dari NewPipe).
 *
 * Fungsi ini murni (tanpa Android) supaya bisa dites.
 */
object YoutubeDashManifest {
    fun build(durationMs: Long, video: List<VideoCandidate>, audio: AudioCandidate): String {
        require(video.isNotEmpty()) { "tidak ada trek video" }
        require(durationMs > 0) { "durasi tidak diketahui" }
        require(video.all { it.hasRanges } && audio.hasRanges) { "rentang init/indeks tidak lengkap" }
        val dur = seconds(durationMs)
        val sb = StringBuilder(2048)
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        sb.append("<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\"")
        sb.append(" type=\"static\" minBufferTime=\"PT1.5S\" mediaPresentationDuration=\"").append(dur).append("\">\n")
        sb.append("<Period id=\"0\" duration=\"").append(dur).append("\">\n")

        // Video: satu AdaptationSet, satu Representation per tinggi.
        val vMime = video.first().containerMime("video/mp4")
        sb.append("<AdaptationSet id=\"0\" contentType=\"video\" mimeType=\"").append(esc(vMime))
        sb.append("\" subsegmentAlignment=\"true\" subsegmentStartsWithSAP=\"1\" segmentAlignment=\"true\">\n")
        for (v in video) {
            sb.append("<Representation id=\"v").append(v.itag).append('"')
            if (v.codec.isNotBlank()) sb.append(" codecs=\"").append(esc(v.codec)).append('"')
            sb.append(" bandwidth=\"").append(v.bitrate.coerceAtLeast(1)).append('"')
            if (v.width > 0) sb.append(" width=\"").append(v.width).append('"')
            sb.append(" height=\"").append(v.height).append('"')
            if (v.fps > 0) sb.append(" frameRate=\"").append(v.fps).append('"')
            sb.append(">\n")
            segment(sb, v.url, v.initStart, v.initEnd, v.indexStart, v.indexEnd)
            sb.append("</Representation>\n")
        }
        sb.append("</AdaptationSet>\n")

        // Audio: satu trek.
        val aMime = audio.mimeType.ifBlank { "audio/mp4" }
        sb.append("<AdaptationSet id=\"1\" contentType=\"audio\" mimeType=\"").append(esc(aMime))
        sb.append("\" subsegmentAlignment=\"true\" subsegmentStartsWithSAP=\"1\" segmentAlignment=\"true\">\n")
        sb.append("<Representation id=\"a").append(audio.itag).append('"')
        if (audio.codec.isNotBlank()) sb.append(" codecs=\"").append(esc(audio.codec)).append('"')
        sb.append(" bandwidth=\"").append(audio.bitrate.coerceAtLeast(1)).append('"')
        if (audio.sampleRate > 0) sb.append(" audioSamplingRate=\"").append(audio.sampleRate).append('"')
        sb.append(">\n")
        if (audio.channels > 0) {
            sb.append("<AudioChannelConfiguration schemeIdUri=\"urn:mpeg:dash:23003:3:audio_channel_configuration:2011\" value=\"")
                .append(audio.channels).append("\"/>\n")
        }
        segment(sb, audio.url, audio.initStart, audio.initEnd, audio.indexStart, audio.indexEnd)
        sb.append("</Representation>\n</AdaptationSet>\n")

        sb.append("</Period>\n</MPD>\n")
        return sb.toString()
    }

    private fun segment(sb: StringBuilder, url: String, initStart: Long, initEnd: Long, indexStart: Long, indexEnd: Long) {
        sb.append("<BaseURL>").append(esc(url)).append("</BaseURL>\n")
        sb.append("<SegmentBase indexRange=\"").append(indexStart).append('-').append(indexEnd).append("\">\n")
        sb.append("<Initialization range=\"").append(initStart).append('-').append(initEnd).append("\"/>\n")
        sb.append("</SegmentBase>\n")
    }

    private fun VideoCandidate.containerMime(default: String): String = mimeType.ifBlank { default }

    /** Durasi ISO-8601 `PT123.456S`, selalu dengan titik desimal (tidak terpengaruh bahasa HP). */
    internal fun seconds(ms: Long): String = String.format(Locale.US, "PT%.3fS", ms / 1000.0)

    /** Escape XML untuk isi teks dan atribut (URL YouTube penuh `&`). */
    internal fun esc(s: String): String = buildString(s.length + 16) {
        for (c in s) when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(c)
        }
    }
}
