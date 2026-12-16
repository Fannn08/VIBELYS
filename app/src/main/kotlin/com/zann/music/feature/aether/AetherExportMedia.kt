// The media half of exporting BERKELAS to a video: frames go into an H.264 encoder as they are drawn (see AetherExport.kt), and when the
// recording ends the song's sound (cut to the same length, turned into AAC when it is not AAC already) is joined to it in one MP4.
package com.zann.music.feature.aether

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.view.Surface
import java.io.File
import java.io.FileDescriptor
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

/** Records frames into a video-only MP4 file. Each frame is stamped with the time it is posted, so a slow frame simply lasts longer. */
internal class FrameRecorder(private val file: File, width: Int, height: Int) {
    private val encoder: MediaCodec
    private val surface: Surface
    private val muxer: MediaMuxer
    private val info = MediaCodec.BufferInfo()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val target = Rect(0, 0, width, height)
    private var track = -1
    private var started = false
    private var firstUs = -1L
    private var lastUs = -1L
    private var released = false

    /** How long the recorded video runs, in microseconds. */
    val lengthUs: Long get() = max(0L, lastUs)

    init {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        surface = encoder.createInputSurface()
        encoder.start()
        muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    /** Draws one frame (scaled to the video's size) and takes whatever the encoder has finished. */
    fun post(bitmap: Bitmap) {
        val canvas = surface.lockHardwareCanvas()
        try {
            canvas.drawBitmap(bitmap, null, target, paint)
        } finally {
            surface.unlockCanvasAndPost(canvas)
        }
        drain(false)
    }

    /** Ends the video. False when no frame ever came out of the encoder. */
    fun finish(): Boolean {
        runCatching {
            encoder.signalEndOfInputStream()
            drain(true)
        }
        val ok = started
        release()
        return ok
    }

    fun release() {
        if (released) return
        released = true
        runCatching { encoder.stop() }
        runCatching { encoder.release() }
        runCatching { surface.release() }
        if (started) runCatching { muxer.stop() }
        runCatching { muxer.release() }
    }

    private fun drain(end: Boolean) {
        var idle = 0
        while (true) {
            val i = encoder.dequeueOutputBuffer(info, if (end) 10_000L else 0L)
            if (i == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!end || ++idle > 300) return
                continue
            }
            if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(encoder.outputFormat)
                muxer.start()
                started = true
                continue
            }
            if (i < 0) continue
            val buffer = encoder.getOutputBuffer(i)
            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
            if (info.size > 0 && started && buffer != null) {
                if (firstUs < 0) firstUs = info.presentationTimeUs
                val t = max(info.presentationTimeUs - firstUs, lastUs + 1)
                info.presentationTimeUs = t
                lastUs = t
                buffer.position(info.offset)
                buffer.limit(info.offset + info.size)
                muxer.writeSampleData(track, buffer, info)
            }
            encoder.releaseOutputBuffer(i, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
        }
    }
}

private fun firstTrack(ex: MediaExtractor, prefix: String): Int? =
    (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true }

/** The song's sound as an extractor with its audio track selected, ready to be copied; null when it cannot be read. */
private fun openAudio(context: Context, uri: Uri, work: File, limitUs: Long): Pair<MediaExtractor, Int>? {
    val probe = MediaExtractor()
    try {
        probe.setDataSource(context, uri, null)
        val idx = firstTrack(probe, "audio/") ?: run { probe.release(); return null }
        if (probe.getTrackFormat(idx).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC) {
            probe.selectTrack(idx)
            return probe to idx
        }
        probe.release()
        // any other sound is turned into AAC first (an MP4 holds AAC)
        val aac = File(work, "berkelas-audio.m4a")
        if (!transcodeToAac(context, uri, aac, limitUs)) return null
        val ex = MediaExtractor()
        ex.setDataSource(aac.absolutePath)
        val at = firstTrack(ex, "audio/") ?: run { ex.release(); return null }
        ex.selectTrack(at)
        return ex to at
    } catch (e: Exception) {
        runCatching { probe.release() }
        return null
    }
}

private fun copyTrack(ex: MediaExtractor, muxer: MediaMuxer, track: Int, limitUs: Long) {
    val buffer = ByteBuffer.allocate(1 shl 20)
    val info = MediaCodec.BufferInfo()
    while (true) {
        buffer.clear()
        val n = ex.readSampleData(buffer, 0)
        val t = ex.sampleTime
        if (n < 0 || t < 0 || t > limitUs) break
        val flags = if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
        info.set(0, n, t, flags)
        muxer.writeSampleData(track, buffer, info)
        ex.advance()
    }
}

/**
 * Joins the recorded [video] and the song's sound (cut at [limitUs]) into the finished MP4 on [out].
 * Returns whether the sound made it in; the video is in either way.
 */
internal fun muxVideoAndAudio(context: Context, video: File, audioUri: Uri?, limitUs: Long, work: File, out: FileDescriptor): Boolean {
    val audio = if (audioUri != null) openAudio(context, audioUri, work, limitUs) else null
    val muxer = MediaMuxer(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    val vEx = MediaExtractor()
    try {
        vEx.setDataSource(video.absolutePath)
        val vIdx = firstTrack(vEx, "video/") ?: throw IllegalStateException("no video")
        vEx.selectTrack(vIdx)
        val vTrack = muxer.addTrack(vEx.getTrackFormat(vIdx))
        val aTrack = if (audio != null) muxer.addTrack(audio.first.getTrackFormat(audio.second)) else -1
        muxer.start()
        copyTrack(vEx, muxer, vTrack, Long.MAX_VALUE)
        if (audio != null) copyTrack(audio.first, muxer, aTrack, limitUs)
        muxer.stop()
        return audio != null
    } finally {
        runCatching { vEx.release() }
        runCatching { audio?.first?.release() }
        runCatching { muxer.release() }
    }
}

/** The sound at [uri] (up to [limitUs]) decoded and encoded again as AAC in an M4A file. */
private fun transcodeToAac(context: Context, uri: Uri, out: File, limitUs: Long): Boolean {
    val ex = MediaExtractor()
    var dec: MediaCodec? = null
    var enc: MediaCodec? = null
    var mux: MediaMuxer? = null
    var track = -1
    var muxStarted = false
    var sampleRate = 44_100
    var channels = 2
    var encEos = false
    val einfo = MediaCodec.BufferInfo()

    fun drain(timeoutUs: Long) {
        val e = enc ?: return
        while (true) {
            val i = e.dequeueOutputBuffer(einfo, timeoutUs)
            if (i == MediaCodec.INFO_TRY_AGAIN_LATER) return
            if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = mux!!.addTrack(e.outputFormat)
                mux!!.start()
                muxStarted = true
                continue
            }
            if (i < 0) continue
            val b = e.getOutputBuffer(i)
            if (einfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) einfo.size = 0
            if (einfo.size > 0 && muxStarted && b != null) {
                b.position(einfo.offset)
                b.limit(einfo.offset + einfo.size)
                mux!!.writeSampleData(track, b, einfo)
            }
            e.releaseOutputBuffer(i, false)
            if (einfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                encEos = true
                return
            }
        }
    }

    fun startEncoder() {
        val e = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65_536)
        }
        e.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        e.start()
        enc = e
        mux = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    fun feed(pcm: ByteArray, ptsUs: Long) {
        val e = enc ?: return
        val frameBytes = 2 * channels
        var off = 0
        while (off < pcm.size) {
            val ii = e.dequeueInputBuffer(10_000)
            if (ii < 0) {
                drain(0)
                continue
            }
            val ib = e.getInputBuffer(ii) ?: return
            ib.clear()
            val n = min(ib.remaining(), pcm.size - off)
            ib.put(pcm, off, n)
            e.queueInputBuffer(ii, 0, n, ptsUs + (off / frameBytes) * 1_000_000L / sampleRate, 0)
            off += n
            drain(0)
        }
    }

    fun endInput() {
        val e = enc ?: return
        while (true) {
            val ii = e.dequeueInputBuffer(10_000)
            if (ii >= 0) {
                e.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                return
            }
            drain(0)
        }
    }

    try {
        ex.setDataSource(context, uri, null)
        val idx = firstTrack(ex, "audio/") ?: return false
        ex.selectTrack(idx)
        val inFmt = ex.getTrackFormat(idx)
        if (inFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        if (inFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val d = MediaCodec.createDecoderByType(inFmt.getString(MediaFormat.KEY_MIME) ?: return false)
        dec = d
        d.configure(inFmt, null, null, 0)
        d.start()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var decoded = false
        var guard = 0
        while (!encEos && guard++ < 2_000_000) {
            if (!inputDone) {
                val ii = d.dequeueInputBuffer(10_000)
                if (ii >= 0) {
                    val ib = d.getInputBuffer(ii) ?: return false
                    val n = ex.readSampleData(ib, 0)
                    val t = ex.sampleTime
                    if (n < 0 || t < 0 || t > limitUs) {
                        d.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        d.queueInputBuffer(ii, 0, n, t, 0)
                        ex.advance()
                    }
                }
            }
            if (!decoded) {
                val oi = d.dequeueOutputBuffer(info, 10_000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = d.outputFormat
                    if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (enc == null) startEncoder()
                } else if (oi >= 0) {
                    if (enc == null) startEncoder()
                    val ob = d.getOutputBuffer(oi)
                    if (info.size > 0 && ob != null) {
                        val pcm = ByteArray(info.size)
                        ob.position(info.offset)
                        ob.limit(info.offset + info.size)
                        ob.get(pcm)
                        feed(pcm, info.presentationTimeUs)
                    }
                    val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    d.releaseOutputBuffer(oi, false)
                    if (eos) {
                        decoded = true
                        endInput()
                    }
                }
            }
            drain(if (decoded) 10_000L else 0L)
        }
        return encEos && muxStarted
    } catch (e: Exception) {
        return false
    } finally {
        runCatching { ex.release() }
        runCatching { dec?.stop() }
        runCatching { dec?.release() }
        runCatching { enc?.stop() }
        runCatching { enc?.release() }
        if (muxStarted) runCatching { mux?.stop() }
        runCatching { mux?.release() }
    }
}
