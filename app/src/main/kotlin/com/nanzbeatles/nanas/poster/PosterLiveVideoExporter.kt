/**
 * NanzBeatles Project (C) 2026
 *
 * Encoder video H.264 native berkecepatan tinggi (Producer-Consumer Double-Buffered + Parallel YUV)
 * untuk fitur Poster Mode 2:
 * - **Foto Live (.JPG Motion Photo)**: Gambar utama JPEG penuh (min sisi pendek 1080px) + klip 3,2 detik @ 30fps (96 frame)
 * - **Poster Video (.MP4)**: 1080p Full HD (14 Mbps) atau 720p HD (9 Mbps) @ 30fps, durasi bebas 3..300 detik + track audio AAC.
 */

package com.nanzbeatles.nanas.poster

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import com.nanzbeatles.nanas.lyricvideo.Mp4ContainerWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

object PosterLiveVideoExporter {

    private const val TAG = "PosterLiveExporter"
    private const val MIME_TYPE_VIDEO = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val VIDEO_MAX_SIDE_SD = 768

    const val VIDEO_FPS = PosterLivePhotoSpec.FPS // 30 fps
    const val TOTAL_FRAMES = PosterLivePhotoSpec.TOTAL_FRAMES // 96 frame (3,2 detik @ 30fps)
    private const val VIDEO_BITRATE = 8_500_000 // 8.5 Mbps untuk microvideo Foto Live 720p 30fps
    private const val I_FRAME_INTERVAL = 1
    private const val TIMEOUT_US = 8_000L

    /** Sesi render off-screen per-frame langsung ke Canvas encoder video (.MP4). */
    interface NativeVideoRenderSession {
        suspend fun renderFrame(canvas: Canvas, frameIndex: Int, totalFrames: Int, timeSec: Float)
        fun release()
    }

    /** Sesi render off-screen per-frame langsung ke Canvas encoder microvideo Foto Live (.JPG). */
    interface NativeLivePhotoRenderSession {
        suspend fun renderFrame(canvas: Canvas, frameIndex: Int, totalFrames: Int, timeSec: Float?)
        fun release()
    }

    private class YuvFrameSlot(width: Int, height: Int) {
        val halfW: Int = width ushr 1
        val halfH: Int = height ushr 1
        val y: ByteArray = ByteArray(width * height)
        val u: ByteArray = ByteArray(halfW * halfH)
        val v: ByteArray = ByteArray(halfW * halfH)
        val nv12: ByteArray = ByteArray((halfW * 2) * halfH)
        var frameIndex: Int = 0
        var presentationTimeUs: Long = 0L

        fun copyFrom(src: YuvFrameSlot) {
            System.arraycopy(src.y, 0, y, 0, y.size)
            System.arraycopy(src.u, 0, u, 0, u.size)
            System.arraycopy(src.v, 0, v, 0, v.size)
            System.arraycopy(src.nv12, 0, nv12, 0, nv12.size)
        }
    }

    /**
     * Menghitung dimensi video HD/Full HD berdasarkan target sisi pendek (`720p` atau `1080p`)
     * dengan tetap menghormati rasio aspek asli [origWidth] x [origHeight].
     */
    fun computeVideoDimensionsByQuality(
        origWidth: Int,
        origHeight: Int,
        quality: PosterVideoQuality,
    ): Pair<Int, Int> {
        val safeW = origWidth.coerceAtLeast(320).toFloat()
        val safeH = origHeight.coerceAtLeast(320).toFloat()
        val shortSide = minOf(safeW, safeH)
        var scale = quality.shortSideTarget.toFloat() / shortSide
        var rawW = safeW * scale
        var rawH = safeH * scale
        val longSide = maxOf(rawW, rawH)
        if (longSide > quality.maxLongSide) {
            scale *= quality.maxLongSide.toFloat() / longSide
            rawW = safeW * scale
            rawH = safeH * scale
        }
        val align = if (quality == PosterVideoQuality.FHD_1080) 8 else 16
        val alignedW = (((rawW.roundToInt() + align / 2) / align) * align).coerceIn(256, quality.maxLongSide)
        val alignedH = (((rawH.roundToInt() + align / 2) / align) * align).coerceIn(256, quality.maxLongSide)
        return alignedW to alignedH
    }

    private fun computeAlignedVideoDimensions(
        origWidth: Int,
        origHeight: Int,
        maxSide: Int,
    ): Pair<Int, Int> {
        val safeW = origWidth.coerceAtLeast(320)
        val safeH = origHeight.coerceAtLeast(320)
        val longest = maxOf(safeW, safeH)
        val scale = if (longest > maxSide) maxSide.toFloat() / longest.toFloat() else 1f
        val rawW = (safeW * scale).toInt()
        val rawH = (safeH * scale).toInt()
        val alignedW = (((rawW + 8) / 16) * 16).coerceIn(256, maxSide)
        val alignedH = (((rawH + 8) / 16) * 16).coerceIn(256, maxSide)
        return alignedW to alignedH
    }

    private fun ensureSoftwareBitmap(bmp: Bitmap): Bitmap {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bmp.config == Bitmap.Config.HARDWARE
        ) {
            bmp.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bmp
        }
    }

    /**
     * Mengekspor **Foto Live / Motion Photo (.jpg)** off-screen beresolusi penuh (tajam tanpa blur pratinjau).
     */
    suspend fun exportMotionPhotoNative(
        outputJpegFile: File,
        origWidth: Int,
        origHeight: Int,
        renderStillBitmap: suspend (targetW: Int, targetH: Int) -> Bitmap,
        createMicroVideoSession: suspend (videoWidth: Int, videoHeight: Int) -> NativeLivePhotoRenderSession,
        onProgress: (progress: Float) -> Unit = {},
    ): Result<File> {
        val tempMp4File = File(
            outputJpegFile.parentFile ?: outputJpegFile.absoluteFile.parentFile,
            "temp_microvideo_native_${System.nanoTime()}.mp4"
        )
        val (hdW, hdH) = computeVideoDimensionsByQuality(origWidth, origHeight, PosterVideoQuality.HD_720)
        val (sdW, sdH) = computeAlignedVideoDimensions(origWidth, origHeight, VIDEO_MAX_SIDE_SD)

        var stillBitmap: Bitmap? = null
        val codecDispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "PosterLiveNativeCodecThread").apply { isDaemon = true }
        }.asCoroutineDispatcher()

        return try {
            onProgress(0.04f)
            stillBitmap = withContext(Dispatchers.Default) {
                renderStillBitmap(origWidth.coerceAtLeast(320), origHeight.coerceAtLeast(320))
            }

            val mp4Result = withContext(codecDispatcher) {
                val primary = try {
                    encodeLivePhotoNativePipeline(
                        outputFile = tempMp4File,
                        videoWidth = hdW,
                        videoHeight = hdH,
                        preferSoftwareCodec = false,
                        createSession = createMicroVideoSession,
                        onProgress = { p -> onProgress(0.06f + p * 0.84f) },
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Result.failure(t)
                }

                if (primary.isSuccess || !coroutineContext.isActive) {
                    primary
                } else {
                    Timber.tag(TAG).w(
                        primary.exceptionOrNull(),
                        "Primary native Foto Live AVC encoder failed, retrying software AVC (${sdW}x${sdH})"
                    )
                    try {
                        encodeLivePhotoNativePipeline(
                            outputFile = tempMp4File,
                            videoWidth = sdW,
                            videoHeight = sdH,
                            preferSoftwareCodec = true,
                            createSession = createMicroVideoSession,
                            onProgress = { p -> onProgress(0.06f + p * 0.84f) },
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                }
            }

            val encodedMp4 = mp4Result.getOrElse { err ->
                return Result.failure(err)
            }
            val stillBmp = stillBitmap
                ?: return Result.failure(IllegalStateException("Gagal merender gambar utama Foto Live"))

            onProgress(0.95f)
            val motionJpegResult = withContext(Dispatchers.IO) {
                buildMotionPhotoJpeg(
                    stillFrameBitmap = stillBmp,
                    targetWidth = stillBmp.width,
                    targetHeight = stillBmp.height,
                    mp4File = encodedMp4,
                    outputJpegFile = outputJpegFile,
                )
            }
            onProgress(1f)
            motionJpegResult
        } finally {
            codecDispatcher.close()
            try { tempMp4File.delete() } catch (_: Exception) {}
            try { stillBitmap?.recycle() } catch (_: Exception) {}
        }
    }

    private suspend fun encodeLivePhotoNativePipeline(
        outputFile: File,
        videoWidth: Int,
        videoHeight: Int,
        preferSoftwareCodec: Boolean,
        createSession: suspend (videoWidth: Int, videoHeight: Int) -> NativeLivePhotoRenderSession,
        onProgress: (progress: Float) -> Unit,
    ): Result<File> {
        val totalFrames = TOTAL_FRAMES
        var renderSession: NativeLivePhotoRenderSession? = null
        var staticCacheSlot: YuvFrameSlot? = null
        return encodeNativeFramesPipelined(
            outputFile = outputFile,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            bitrate = VIDEO_BITRATE,
            fps = VIDEO_FPS,
            totalFrames = totalFrames,
            durationMs = PosterLivePhotoSpec.DURATION_MS,
            audioFile = null,
            preferSoftwareCodec = preferSoftwareCodec,
            initSession = {
                createSession(videoWidth, videoHeight).also { renderSession = it }
            },
            renderFrameToSlot = { frameIdx, canvas, argbScratch, yuvWorkers, outSlot ->
                val session = renderSession ?: error("Sesi render Foto Live belum siap")
                val queryTimeSec: Float? = when {
                    frameIdx == 0 -> null
                    frameIdx == totalFrames - 1 -> null
                    else -> {
                        val animSec = ((frameIdx - 1).toFloat() / (totalFrames - 2).coerceAtLeast(1).toFloat()) *
                            PosterLivePhotoSpec.DURATION_SEC
                        if (animSec >= PosterLivePhotoSpec.SETTLED_STATIC_SEC) null else animSec
                    }
                }
                val cached = staticCacheSlot
                if (queryTimeSec == null && cached != null) {
                    outSlot.copyFrom(cached)
                } else {
                    session.renderFrame(canvas, frameIdx, totalFrames, queryTimeSec)
                    canvasBitmapGetPixels(canvasBitmap, argbScratch, videoWidth, videoHeight)
                    fillYuvPlanesParallel(argbScratch, outSlot, videoWidth, videoHeight, yuvWorkers)
                    if (queryTimeSec == null && staticCacheSlot == null) {
                        staticCacheSlot = YuvFrameSlot(videoWidth, videoHeight).apply { copyFrom(outSlot) }
                    }
                }
            },
            releaseSession = {
                staticCacheSlot = null
                try { renderSession?.release() } catch (_: Exception) {}
                renderSession = null
            },
            onProgress = { _, frac -> onProgress(frac) },
        )
    }

    /**
     * Mengekspor **Video Poster (.mp4)** beresolusi penuh (1080p Full HD @ 14 Mbps atau 720p HD @ 9 Mbps)
     * menggunakan native off-screen Canvas + double-buffered Producer-Consumer + Parallel YUV conversion.
     */
    suspend fun exportPosterVideoNative(
        outputFile: File,
        origWidth: Int,
        origHeight: Int,
        durationSec: Float,
        quality: PosterVideoQuality = PosterVideoQuality.FHD_1080,
        audioFile: File? = null,
        fps: Int = VIDEO_FPS,
        createFrameSession: suspend (videoWidth: Int, videoHeight: Int) -> NativeVideoRenderSession,
        onProgress: (stage: String, progress: Float) -> Unit = { _, _ -> },
    ): Result<File> {
        val safeFps = fps.coerceIn(15, 60)
        val safeDurationSec = durationSec.coerceIn(2f, 300f)
        val totalFrames = (safeDurationSec * safeFps).roundToInt().coerceAtLeast(30)
        val durationMs = (safeDurationSec * 1000f).toLong().coerceAtLeast(2000L)

        val (primaryW, primaryH) = computeVideoDimensionsByQuality(origWidth, origHeight, quality)
        val (fallbackW, fallbackH) = computeVideoDimensionsByQuality(origWidth, origHeight, PosterVideoQuality.HD_720)

        val codecDispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "PosterVideoNativeCodecThread").apply { isDaemon = true }
        }.asCoroutineDispatcher()

        return try {
            withContext(codecDispatcher) {
                val primaryResult = try {
                    encodePosterVideoNativePipeline(
                        outputFile = outputFile,
                        videoWidth = primaryW,
                        videoHeight = primaryH,
                        bitrate = quality.bitrate,
                        fps = safeFps,
                        totalFrames = totalFrames,
                        durationMs = durationMs,
                        audioFile = audioFile,
                        preferSoftwareCodec = false,
                        createFrameSession = createFrameSession,
                        onProgress = onProgress,
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Result.failure(t)
                }

                if (primaryResult.isSuccess || !coroutineContext.isActive) {
                    return@withContext primaryResult
                }

                Timber.tag(TAG).w(
                    primaryResult.exceptionOrNull(),
                    "Primary native Poster Video AVC encoder (${primaryW}x${primaryH}) failed, retrying software AVC (${fallbackW}x${fallbackH})"
                )
                try {
                    encodePosterVideoNativePipeline(
                        outputFile = outputFile,
                        videoWidth = fallbackW,
                        videoHeight = fallbackH,
                        bitrate = PosterVideoQuality.HD_720.bitrate,
                        fps = safeFps,
                        totalFrames = totalFrames,
                        durationMs = durationMs,
                        audioFile = audioFile,
                        preferSoftwareCodec = true,
                        createFrameSession = createFrameSession,
                        onProgress = onProgress,
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
        } finally {
            codecDispatcher.close()
        }
    }

    private suspend fun encodePosterVideoNativePipeline(
        outputFile: File,
        videoWidth: Int,
        videoHeight: Int,
        bitrate: Int,
        fps: Int,
        totalFrames: Int,
        durationMs: Long,
        audioFile: File?,
        preferSoftwareCodec: Boolean,
        createFrameSession: suspend (videoWidth: Int, videoHeight: Int) -> NativeVideoRenderSession,
        onProgress: (stage: String, progress: Float) -> Unit,
    ): Result<File> {
        var renderSession: NativeVideoRenderSession? = null
        return encodeNativeFramesPipelined(
            outputFile = outputFile,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            bitrate = bitrate,
            fps = fps,
            totalFrames = totalFrames,
            durationMs = durationMs,
            audioFile = audioFile,
            preferSoftwareCodec = preferSoftwareCodec,
            initSession = {
                createFrameSession(videoWidth, videoHeight).also { renderSession = it }
            },
            renderFrameToSlot = { frameIdx, canvas, argbScratch, yuvWorkers, outSlot ->
                val session = renderSession ?: error("Sesi render video belum siap")
                val timeSec = frameIdx.toFloat() / fps.toFloat()
                session.renderFrame(canvas, frameIdx, totalFrames, timeSec)
                canvasBitmapGetPixels(canvasBitmap, argbScratch, videoWidth, videoHeight)
                fillYuvPlanesParallel(argbScratch, outSlot, videoWidth, videoHeight, yuvWorkers)
            },
            releaseSession = {
                try { renderSession?.release() } catch (_: Exception) {}
                renderSession = null
            },
            onProgress = onProgress,
        )
    }

    private class FrameRenderScope(
        val canvasBitmap: Bitmap,
        val canvas: Canvas,
    )

    private inline fun canvasBitmapGetPixels(bmp: Bitmap, out: IntArray, w: Int, h: Int) {
        bmp.getPixels(out, 0, w, 0, 0, w, h)
    }

    /**
     * Pipeline inti **Producer-Consumer Double-Buffered**:
     * - Thread A (Producer + multi-thread YUV worker pool) merender frame N+1 di Canvas & menghitung YUV paralel.
     * - Thread B (MediaCodec thread) menyalin slot frame N via bulk `ByteBuffer.put` ke MediaCodec & memux paket H.264.
     * Kedua tahap berjalan tumpang tindih penuh untuk kecepatan maksimal di semua perangkat Android.
     */
    private suspend fun encodeNativeFramesPipelined(
        outputFile: File,
        videoWidth: Int,
        videoHeight: Int,
        bitrate: Int,
        fps: Int,
        totalFrames: Int,
        durationMs: Long,
        audioFile: File?,
        preferSoftwareCodec: Boolean,
        initSession: suspend () -> Any,
        renderFrameToSlot: suspend FrameRenderScope.(
            frameIdx: Int,
            canvas: Canvas,
            argbScratch: IntArray,
            yuvWorkers: ExecutorService?,
            outSlot: YuvFrameSlot,
        ) -> Unit,
        releaseSession: () -> Unit,
        onProgress: (stage: String, progress: Float) -> Unit,
    ): Result<File> {
        outputFile.parentFile?.mkdirs()
        val muxSession = Mp4ContainerWriter.Mp4MuxSession(
            outputFile = outputFile,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
        )

        var encoder: MediaCodec? = null
        var frameBitmap: Bitmap? = null
        val yuvWorkerCount = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(2, 4)
        var yuvWorkers: ExecutorService? = null
        val producerDispatcher = Executors.newSingleThreadExecutor { r ->
            Thread(r, "PosterFrameProducerThread").apply { isDaemon = true }
        }.asCoroutineDispatcher()

        return try {
            val enc = createAndConfigureEncoder(
                width = videoWidth,
                height = videoHeight,
                preferSoftwareCodec = preferSoftwareCodec,
                bitrate = bitrate,
                fps = fps,
            )
            encoder = enc
            initSession()

            val localBitmap = Bitmap.createBitmap(videoWidth, videoHeight, Bitmap.Config.ARGB_8888)
            frameBitmap = localBitmap
            val renderScope = FrameRenderScope(localBitmap, Canvas(localBitmap))
            val argbScratch = IntArray(videoWidth * videoHeight)

            if (videoWidth * videoHeight >= 350_000) {
                yuvWorkers = Executors.newFixedThreadPool(yuvWorkerCount) { r ->
                    Thread(r, "PosterYuvWorker").apply { isDaemon = true }
                }
            }

            val freeQueue = ArrayBlockingQueue<YuvFrameSlot>(2).apply {
                put(YuvFrameSlot(videoWidth, videoHeight))
                put(YuvFrameSlot(videoWidth, videoHeight))
            }
            val readyQueue = ArrayBlockingQueue<YuvFrameSlot>(2)
            val stopRequested = AtomicBoolean(false)
            val producerFinished = AtomicBoolean(false)
            val producerError = AtomicReference<Throwable?>(null)

            val halfW = videoWidth ushr 1
            val rowScratch = ByteArray(maxOf(videoWidth, halfW * 2))
            val nvFallbackScratch = ByteArray((videoWidth * videoHeight * 3) / 2)

            var encoderOutputFormat: MediaFormat? = null
            var videoSamplesWritten = 0
            val bufferInfo = MediaCodec.BufferInfo()
            var currentFrame = 0
            var isInputEOS = false
            var isOutputEOS = false
            var pendingSlot: YuvFrameSlot? = null
            var lastActivityNs = System.nanoTime()

            coroutineScope {
                val producerJob = launch(producerDispatcher) {
                    try {
                        for (idx in 0 until totalFrames) {
                            if (stopRequested.get() || !isActive) break
                            var slot: YuvFrameSlot? = null
                            while (!stopRequested.get() && isActive) {
                                val polled = freeQueue.poll(60, TimeUnit.MILLISECONDS)
                                if (polled != null) {
                                    slot = polled
                                    break
                                }
                            }
                            if (slot == null || stopRequested.get() || !isActive) break

                            slot.frameIndex = idx
                            slot.presentationTimeUs = (idx * 1_000_000L) / fps
                            renderScope.renderFrameToSlot(idx, renderScope.canvas, argbScratch, yuvWorkers, slot)

                            while (!stopRequested.get() && isActive) {
                                if (readyQueue.offer(slot, 60, TimeUnit.MILLISECONDS)) {
                                    break
                                }
                            }
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        producerError.compareAndSet(null, t)
                    } finally {
                        producerFinished.set(true)
                    }
                }

                try {
                    while (!isOutputEOS && coroutineContext.isActive) {
                        producerError.get()?.let { throw it }
                        if (System.nanoTime() - lastActivityNs > 60_000_000_000L) {
                            error("Encoder video poster tidak merespons.")
                        }

                        if (!isInputEOS) {
                            if (pendingSlot == null && currentFrame < totalFrames) {
                                pendingSlot = readyQueue.poll()
                                if (pendingSlot == null && producerFinished.get()) {
                                    producerError.get()?.let { throw it }
                                }
                            }

                            val readyToFeedEos = currentFrame >= totalFrames
                            if (pendingSlot != null || readyToFeedEos) {
                                val inputBufferIndex = enc.dequeueInputBuffer(TIMEOUT_US)
                                if (inputBufferIndex >= 0) {
                                    lastActivityNs = System.nanoTime()
                                    if (readyToFeedEos) {
                                        val eosPtsUs = (totalFrames * 1_000_000L) / fps
                                        enc.queueInputBuffer(
                                            inputBufferIndex, 0, 0, eosPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                        )
                                        isInputEOS = true
                                    } else {
                                        val slot = pendingSlot!!
                                        pendingSlot = null
                                        val ptsUs = slot.presentationTimeUs
                                        val inputImage = try { enc.getInputImage(inputBufferIndex) } catch (_: Exception) { null }
                                        var queuedSize = nvFallbackScratch.size
                                        if (inputImage != null) {
                                            try {
                                                writeYuvSlotToImage(slot, inputImage, videoWidth, videoHeight, rowScratch)
                                            } finally {
                                                try { inputImage.close() } catch (_: Exception) {}
                                            }
                                        } else {
                                            val inputBuffer = enc.getInputBuffer(inputBufferIndex)
                                            if (inputBuffer != null) {
                                                fillNv12FromSlot(slot, nvFallbackScratch, videoWidth, videoHeight)
                                                inputBuffer.clear()
                                                val writable = minOf(nvFallbackScratch.size, inputBuffer.remaining())
                                                inputBuffer.put(nvFallbackScratch, 0, writable)
                                                queuedSize = writable
                                            }
                                        }
                                        freeQueue.offer(slot)
                                        enc.queueInputBuffer(inputBufferIndex, 0, queuedSize, ptsUs, 0)
                                        currentFrame++
                                        if (currentFrame == 1 || currentFrame == totalFrames || (currentFrame % 4) == 0) {
                                            val frac = (currentFrame.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)
                                            onProgress(
                                                "Merender ${videoWidth}×${videoHeight} ($currentFrame/$totalFrames frame)...",
                                                frac * 0.90f,
                                            )
                                        }
                                    }
                                }
                            } else {
                                // Tunggu sebentar jika producer sedang menyiapkan frame agar CPU tidak spin-wait
                                pendingSlot = readyQueue.poll(4, TimeUnit.MILLISECONDS)
                            }
                        }

                        val outTimeout = if (isInputEOS) TIMEOUT_US else 0L
                        while (true) {
                            val outputBufferIndex = enc.dequeueOutputBuffer(bufferInfo, outTimeout)
                            if (outputBufferIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                                break
                            } else if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                                lastActivityNs = System.nanoTime()
                                encoderOutputFormat = enc.outputFormat
                                muxSession.setVideoFormat(enc.outputFormat)
                            } else if (outputBufferIndex >= 0) {
                                lastActivityNs = System.nanoTime()
                                val encodedData = enc.getOutputBuffer(outputBufferIndex)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                    if (encodedData != null && bufferInfo.size > 0) {
                                        encodedData.position(bufferInfo.offset)
                                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                        val csdBytes = ByteArray(bufferInfo.size)
                                        encodedData.get(csdBytes)
                                        muxSession.feedVideoCodecConfig(csdBytes)
                                    }
                                    bufferInfo.size = 0
                                }
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    isOutputEOS = true
                                }
                                if (encodedData != null && bufferInfo.size > 0) {
                                    if (encoderOutputFormat == null) {
                                        encoderOutputFormat = enc.outputFormat
                                        muxSession.setVideoFormat(enc.outputFormat)
                                    }
                                    encodedData.position(bufferInfo.offset)
                                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                    val packetBytes = ByteArray(bufferInfo.size)
                                    encodedData.get(packetBytes)
                                    val isKeyFrame = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                                    muxSession.writeVideoSample(packetBytes, bufferInfo.presentationTimeUs, isKeyFrame)
                                    videoSamplesWritten++
                                }
                                enc.releaseOutputBuffer(outputBufferIndex, false)
                                if (isOutputEOS) break
                            } else {
                                break
                            }
                        }
                    }
                } finally {
                    stopRequested.set(true)
                    producerJob.cancel()
                    freeQueue.clear()
                    readyQueue.clear()
                }
            }

            if (videoSamplesWritten == 0) {
                error("Gagal menghasilkan frame video.")
            }

            if (audioFile != null && audioFile.exists() && audioFile.length() > 512L) {
                onProgress("Menggabungkan audio & video...", 0.93f)
                appendAudioTrackToSession(
                    muxSession = muxSession,
                    audioFile = audioFile,
                    durationMs = durationMs,
                )
            }

            onProgress("Menyelesaikan file MP4...", 0.97f)
            val finishedOk = muxSession.finish()
            if (!finishedOk || !outputFile.exists() || outputFile.length() < 1024L) {
                error("Gagal menulis kontainer MP4.")
            }

            onProgress("Selesai!", 1f)
            Result.success(outputFile)
        } catch (ce: CancellationException) {
            try { muxSession.release() } catch (_: Exception) {}
            throw ce
        } catch (e: Throwable) {
            Timber.tag(TAG).e(e, "Pipelined native video encoding failed (sw=$preferSoftwareCodec)")
            try { muxSession.release() } catch (_: Exception) {}
            Result.failure(e)
        } finally {
            releaseSession()
            try { yuvWorkers?.shutdownNow() } catch (_: Exception) {}
            producerDispatcher.close()
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { frameBitmap?.recycle() } catch (_: Exception) {}
        }
    }

    /**
     * Mengisi seluruh bidang Y, U, V, dan NV12 dalam satu lintasan memori [argb] yang dibagikan paralel
     * ke beberapa pita horizontal pada [workers].
     */
    private fun fillYuvPlanesParallel(
        argb: IntArray,
        slot: YuvFrameSlot,
        width: Int,
        height: Int,
        workers: ExecutorService?,
    ) {
        val halfH = height ushr 1
        if (workers == null || halfH < 16) {
            convertArgbBandToYuv(argb, slot, width, 0, height)
            return
        }
        val bands = 4
        val latch = CountDownLatch(bands)
        for (b in 0 until bands) {
            val yStart = ((b * halfH) / bands) shl 1
            val yEnd = if (b == bands - 1) height else (((b + 1) * halfH) / bands) shl 1
            workers.execute {
                try {
                    convertArgbBandToYuv(argb, slot, width, yStart, yEnd)
                } finally {
                    latch.countDown()
                }
            }
        }
        try {
            latch.await()
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun convertArgbBandToYuv(
        argb: IntArray,
        slot: YuvFrameSlot,
        width: Int,
        yStart: Int,
        yEnd: Int,
    ) {
        val yArr = slot.y
        val uArr = slot.u
        val vArr = slot.v
        val nv12Arr = slot.nv12
        val halfW = slot.halfW
        val evenW = halfW shl 1

        for (y in yStart until yEnd) {
            val rowOff = y * width
            if ((y and 1) == 0) {
                var uvIdx = (y ushr 1) * halfW
                var nvIdx = uvIdx shl 1
                var x = 0
                while (x < evenW) {
                    val pIdx = rowOff + x
                    val c0 = argb[pIdx]
                    val r0 = (c0 shr 16) and 0xFF
                    val g0 = (c0 shr 8) and 0xFF
                    val b0 = c0 and 0xFF
                    var y0 = ((66 * r0 + 129 * g0 + 25 * b0 + 128) shr 8) + 16
                    if (y0 < 0) y0 = 0 else if (y0 > 255) y0 = 255
                    yArr[pIdx] = y0.toByte()

                    var uVal = ((-38 * r0 - 74 * g0 + 112 * b0 + 128) shr 8) + 128
                    var vVal = ((112 * r0 - 94 * g0 - 18 * b0 + 128) shr 8) + 128
                    if (uVal < 0) uVal = 0 else if (uVal > 255) uVal = 255
                    if (vVal < 0) vVal = 0 else if (vVal > 255) vVal = 255
                    val uB = uVal.toByte()
                    val vB = vVal.toByte()
                    uArr[uvIdx] = uB
                    vArr[uvIdx] = vB
                    nv12Arr[nvIdx] = uB
                    nv12Arr[nvIdx + 1] = vB
                    uvIdx++
                    nvIdx += 2

                    val c1 = argb[pIdx + 1]
                    val r1 = (c1 shr 16) and 0xFF
                    val g1 = (c1 shr 8) and 0xFF
                    val b1 = c1 and 0xFF
                    var y1 = ((66 * r1 + 129 * g1 + 25 * b1 + 128) shr 8) + 16
                    if (y1 < 0) y1 = 0 else if (y1 > 255) y1 = 255
                    yArr[pIdx + 1] = y1.toByte()

                    x += 2
                }
                while (x < width) {
                    val c = argb[rowOff + x]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    var yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                    if (yVal < 0) yVal = 0 else if (yVal > 255) yVal = 255
                    yArr[rowOff + x] = yVal.toByte()
                    x++
                }
            } else {
                for (x in 0 until width) {
                    val pIdx = rowOff + x
                    val c = argb[pIdx]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    var yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                    if (yVal < 0) yVal = 0 else if (yVal > 255) yVal = 255
                    yArr[pIdx] = yVal.toByte()
                }
            }
        }
    }

    private fun writeYuvSlotToImage(
        slot: YuvFrameSlot,
        image: Image,
        width: Int,
        height: Int,
        rowScratch: ByteArray,
    ) {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val uRowStride = uPlane.rowStride
        val vRowStride = vPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vPixelStride = vPlane.pixelStride

        val yCap = yBuffer.capacity()
        val uCap = uBuffer.capacity()
        val vCap = vBuffer.capacity()

        if (yRowStride == width && yCap >= slot.y.size) {
            yBuffer.position(0)
            yBuffer.put(slot.y, 0, slot.y.size)
        } else {
            for (y in 0 until height) {
                val yPos = y * yRowStride
                val yWritable = minOf(width, yCap - yPos)
                if (yWritable > 0) {
                    yBuffer.position(yPos)
                    yBuffer.put(slot.y, y * width, yWritable)
                }
            }
        }

        val halfW = slot.halfW
        val halfH = slot.halfH

        if (uPixelStride == 1 && vPixelStride == 1) {
            if (uRowStride == halfW && uCap >= slot.u.size) {
                uBuffer.position(0)
                uBuffer.put(slot.u, 0, slot.u.size)
            } else {
                for (y in 0 until halfH) {
                    val uPos = y * uRowStride
                    val uWritable = minOf(halfW, uCap - uPos)
                    if (uWritable > 0) {
                        uBuffer.position(uPos)
                        uBuffer.put(slot.u, y * halfW, uWritable)
                    }
                }
            }
            if (vRowStride == halfW && vCap >= slot.v.size) {
                vBuffer.position(0)
                vBuffer.put(slot.v, 0, slot.v.size)
            } else {
                for (y in 0 until halfH) {
                    val vPos = y * vRowStride
                    val vWritable = minOf(halfW, vCap - vPos)
                    if (vWritable > 0) {
                        vBuffer.position(vPos)
                        vBuffer.put(slot.v, y * halfW, vWritable)
                    }
                }
            }
        } else if (uPixelStride == 2 && vPixelStride == 2 && uRowStride == vRowStride && uCap != vCap) {
            val isNv12 = uCap > vCap
            val leadBuf = if (isNv12) uBuffer else vBuffer
            val trailBuf = if (isNv12) vBuffer else uBuffer
            val leadCap = if (isNv12) uCap else vCap
            val trailCap = if (isNv12) vCap else uCap
            val uvRowBytes = halfW shl 1

            if (isNv12) {
                if (uRowStride == uvRowBytes) {
                    val writable = minOf(slot.nv12.size, leadCap)
                    if (writable > 0) {
                        leadBuf.position(0)
                        leadBuf.put(slot.nv12, 0, writable)
                    }
                } else {
                    for (y in 0 until halfH) {
                        val rowPos = y * uRowStride
                        val maxWritable = minOf(uvRowBytes, leadCap - rowPos)
                        if (maxWritable > 0) {
                            leadBuf.position(rowPos)
                            leadBuf.put(slot.nv12, y * uvRowBytes, maxWritable)
                        }
                    }
                }
            } else {
                val uArr = slot.u
                val vArr = slot.v
                for (y in 0 until halfH) {
                    val base = y * halfW
                    var dst = 0
                    for (x in 0 until halfW) {
                        rowScratch[dst++] = vArr[base + x]
                        rowScratch[dst++] = uArr[base + x]
                    }
                    val rowPos = y * uRowStride
                    val maxWritable = minOf(uvRowBytes, leadCap - rowPos)
                    if (maxWritable > 0) {
                        leadBuf.position(rowPos)
                        leadBuf.put(rowScratch, 0, maxWritable)
                    }
                }
            }

            val lastIdx = halfH * halfW - 1
            if (lastIdx >= 0) {
                val trailByte = if (isNv12) slot.v[lastIdx] else slot.u[lastIdx]
                val lastTrailPos = (halfH - 1) * uRowStride + (halfW - 1) * 2
                if (lastTrailPos in 0 until trailCap) {
                    trailBuf.put(lastTrailPos, trailByte)
                }
            }
        } else {
            val uArr = slot.u
            val vArr = slot.v
            for (y in 0 until halfH) {
                val uRowOffset = y * uRowStride
                val vRowOffset = y * vRowStride
                val base = y * halfW
                for (x in 0 until halfW) {
                    val uIdx = uRowOffset + (x * uPixelStride)
                    val vIdx = vRowOffset + (x * vPixelStride)
                    if (uIdx in 0 until uCap) uBuffer.put(uIdx, uArr[base + x])
                    if (vIdx in 0 until vCap) vBuffer.put(vIdx, vArr[base + x])
                }
            }
        }
    }

    private fun fillNv12FromSlot(slot: YuvFrameSlot, out: ByteArray, width: Int, height: Int) {
        val ySize = width * height
        System.arraycopy(slot.y, 0, out, 0, minOf(ySize, slot.y.size))
        System.arraycopy(slot.nv12, 0, out, ySize, minOf(out.size - ySize, slot.nv12.size))
    }

    /**
     * Mengemas [stillFrameBitmap] (frame poster tetap dalam resolusi penuh [targetWidth] x [targetHeight])
     * dan [mp4File] (klip 3,2 detik 30fps) menjadi satu file JPEG Motion Photo / Foto Live (`.jpg`).
     */
    private fun buildMotionPhotoJpeg(
        stillFrameBitmap: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        mp4File: File,
        outputJpegFile: File,
    ): Result<File> {
        return try {
            val mp4Length = mp4File.length()
            if (!mp4File.exists() || mp4Length <= 512L) {
                error("Payload klip Foto Live tidak valid.")
            }

            val swStill = ensureSoftwareBitmap(stillFrameBitmap)
            val scaledStill = if (swStill.width == targetWidth && swStill.height == targetHeight) {
                swStill
            } else {
                Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888).also { dst ->
                    val canvas = Canvas(dst)
                    canvas.drawColor(Color.rgb(16, 18, 23))
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    canvas.drawBitmap(swStill, null, Rect(0, 0, targetWidth, targetHeight), paint)
                }
            }
            if (swStill !== stillFrameBitmap && swStill !== scaledStill) {
                try { swStill.recycle() } catch (_: Exception) {}
            }

            val rawJpegBytes = java.io.ByteArrayOutputStream(512 * 1024).use { baos ->
                val ok = scaledStill.compress(Bitmap.CompressFormat.JPEG, 96, baos)
                if (scaledStill !== stillFrameBitmap) {
                    try { scaledStill.recycle() } catch (_: Exception) {}
                }
                if (!ok) {
                    error("Gagal mengompres gambar utama Foto Live.")
                }
                baos.toByteArray()
            }

            if (rawJpegBytes.size < 4 ||
                rawJpegBytes[0] != 0xFF.toByte() ||
                rawJpegBytes[1] != 0xD8.toByte()
            ) {
                error("Header JPEG tidak valid.")
            }

            val presentationTimestampUs = 0L
            val xmpXml = buildMotionPhotoXmpXml(
                mp4Length = mp4Length,
                presentationTimestampUs = presentationTimestampUs,
            )
            val app1Segment = buildJpegApp1XmpSegment(xmpXml)

            var insertOffset = 2
            if (rawJpegBytes.size > 4 &&
                rawJpegBytes[2] == 0xFF.toByte() &&
                rawJpegBytes[3] == 0xE0.toByte()
            ) {
                val app0Len = ((rawJpegBytes[4].toInt() and 0xFF) shl 8) or
                    (rawJpegBytes[5].toInt() and 0xFF)
                if (2 + 2 + app0Len <= rawJpegBytes.size) {
                    insertOffset = 2 + 2 + app0Len
                }
            }

            outputJpegFile.parentFile?.mkdirs()
            java.io.FileOutputStream(outputJpegFile).use { fos ->
                java.io.BufferedOutputStream(fos, 128 * 1024).use { bos ->
                    bos.write(rawJpegBytes, 0, insertOffset)
                    bos.write(app1Segment)
                    bos.write(rawJpegBytes, insertOffset, rawJpegBytes.size - insertOffset)
                    mp4File.inputStream().use { mp4In ->
                        mp4In.copyTo(bos)
                    }
                    bos.flush()
                }
            }

            if (!outputJpegFile.exists() || outputJpegFile.length() <= mp4Length) {
                error("Gagal menulis file Foto Live (.jpg).")
            }
            Result.success(outputJpegFile)
        } catch (e: Throwable) {
            Timber.tag(TAG).e(e, "Failed to build Motion Photo JPEG")
            Result.failure(e)
        }
    }

    private fun buildJpegApp1XmpSegment(xmpXml: String): ByteArray {
        val xmpNamespace = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII)
        val xmlBytes = xmpXml.toByteArray(Charsets.UTF_8)
        val payloadLen = 2 + xmpNamespace.size + xmlBytes.size
        val out = ByteArray(2 + payloadLen)
        out[0] = 0xFF.toByte()
        out[1] = 0xE1.toByte()
        out[2] = ((payloadLen ushr 8) and 0xFF).toByte()
        out[3] = (payloadLen and 0xFF).toByte()
        System.arraycopy(xmpNamespace, 0, out, 4, xmpNamespace.size)
        System.arraycopy(xmlBytes, 0, out, 4 + xmpNamespace.size, xmlBytes.size)
        return out
    }

    private fun buildMotionPhotoXmpXml(
        mp4Length: Long,
        presentationTimestampUs: Long,
    ): String {
        return """
            <x:xmpmeta xmlns:x="adobe:ns:meta/" x:xmptk="Adobe XMP Core 5.1.0-jc003">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description rdf:about=""
                    xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
                    xmlns:Container="http://ns.google.com/photos/1.0/container/"
                    xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
                    xmlns:MiCamera="http://ns.xiaomi.com/photos/1.0/camera/"
                    GCamera:MotionPhoto="1"
                    GCamera:MotionPhotoVersion="1"
                    GCamera:MotionPhotoPresentationTimestampUs="$presentationTimestampUs"
                    GCamera:MicroVideo="1"
                    GCamera:MicroVideoVersion="1"
                    GCamera:MicroVideoOffset="$mp4Length"
                    GCamera:MicroVideoPresentationTimestampUs="$presentationTimestampUs"
                    MiCamera:MicroVideo="1"
                    MiCamera:MicroVideoVersion="1"
                    MiCamera:MicroVideoOffset="$mp4Length"
                    MiCamera:MicroVideoPresentationTimestampUs="$presentationTimestampUs">
                  <Container:Directory>
                    <rdf:Seq>
                      <rdf:li rdf:parseType="Resource">
                        <Container:Item
                            Item:Mime="image/jpeg"
                            Item:Semantic="Primary"
                            Item:Length="0"
                            Item:Padding="0"/>
                      </rdf:li>
                      <rdf:li rdf:parseType="Resource">
                        <Container:Item
                            Item:Mime="video/mp4"
                            Item:Semantic="MotionPhoto"
                            Item:Length="$mp4Length"
                            Item:Padding="0"/>
                      </rdf:li>
                    </rdf:Seq>
                  </Container:Directory>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()
    }

    private fun appendAudioTrackToSession(
        muxSession: Mp4ContainerWriter.Mp4MuxSession,
        audioFile: File,
        durationMs: Long,
    ) {
        val audioExtractor = MediaExtractor()
        try {
            audioExtractor.setDataSource(audioFile.absolutePath)
            var audioTrack = -1
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    break
                }
            }
            if (audioTrack < 0) return
            audioExtractor.selectTrack(audioTrack)
            val audioFormat = audioExtractor.getTrackFormat(audioTrack)
            muxSession.setAudioFormat(audioFormat)

            val clipDurationUs = durationMs * 1000L
            val buffer = ByteBuffer.allocateDirect(256 * 1024)
            var firstSampleUs = -1L
            var lastPtsUs = -1L

            while (true) {
                val sampleTime = audioExtractor.sampleTime
                if (sampleTime < 0L) break
                if ((audioExtractor.sampleFlags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                    audioExtractor.advance()
                    continue
                }
                if (firstSampleUs < 0L) firstSampleUs = sampleTime
                var relPts = (sampleTime - firstSampleUs).coerceAtLeast(0L)
                if (relPts > clipDurationUs) break
                buffer.clear()
                val size = audioExtractor.readSampleData(buffer, 0)
                if (size <= 0) break
                val bytes = ByteArray(size)
                buffer.position(0)
                buffer.get(bytes, 0, size)
                if (relPts <= lastPtsUs) relPts = lastPtsUs + 21_333L
                lastPtsUs = relPts
                muxSession.writeAudioSample(bytes, relPts)
                audioExtractor.advance()
            }
        } catch (e: Throwable) {
            Timber.tag(TAG).w(e, "Failed to mux audio track into poster video, continuing video-only")
        } finally {
            try { audioExtractor.release() } catch (_: Exception) {}
        }
    }

    private fun findSoftwareAvcEncoderName(): String? {
        return try {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            codecList.codecInfos.firstOrNull { info ->
                info.isEncoder &&
                    info.supportedTypes.any { it.equals(MIME_TYPE_VIDEO, ignoreCase = true) } &&
                    (info.name.startsWith("c2.android.", ignoreCase = true) ||
                        info.name.startsWith("OMX.google.", ignoreCase = true))
            }?.name
        } catch (_: Exception) {
            null
        }
    }

    private fun createAndConfigureEncoder(
        width: Int,
        height: Int,
        preferSoftwareCodec: Boolean,
        bitrate: Int = VIDEO_BITRATE,
        fps: Int = VIDEO_FPS,
    ): MediaCodec {
        val format = MediaFormat.createVideoFormat(MIME_TYPE_VIDEO, width, height).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
            )
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL)
        }

        val enc = if (preferSoftwareCodec) {
            val swName = findSoftwareAvcEncoderName()
            if (swName != null) {
                MediaCodec.createByCodecName(swName)
            } else {
                MediaCodec.createEncoderByType(MIME_TYPE_VIDEO)
            }
        } else {
            MediaCodec.createEncoderByType(MIME_TYPE_VIDEO)
        }

        return try {
            enc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()
            enc
        } catch (e: Exception) {
            try { enc.release() } catch (_: Exception) {}
            throw e
        }
    }
}
