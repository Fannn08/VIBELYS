package com.zann.music.ui.poster

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Potong orang dari latar foto untuk poster lagu. Memakai ML Kit Selfie Segmentation (model bawaan, jalan di perangkat,
 * foto tidak dikirim ke mana pun). Hasilnya bitmap ARGB seukuran foto dengan latar transparan.
 */
object PosterCutout {
    suspend fun cut(src: Bitmap): Bitmap? {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        val segmenter = Segmentation.getClient(options)
        val raw: SegmentationMask? = suspendCancellableCoroutine<SegmentationMask?> { cont ->
            segmenter.process(InputImage.fromBitmap(src, 0))
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resume(null) }
        } ?: run { segmenter.close(); return null }
        segmenter.close()
        val mask = raw ?: return null

        val mw = mask.width
        val mh = mask.height
        val buf = mask.buffer.asFloatBuffer()
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        for (y in 0 until h) {
            val my = (y * mh / h).coerceIn(0, mh - 1)
            for (x in 0 until w) {
                val mx = (x * mw / w).coerceIn(0, mw - 1)
                val conf = buf.get(my * mw + mx)
                // tepi dihaluskan supaya tidak bergerigi
                val t = ((conf - 0.35f) / 0.4f).coerceIn(0f, 1f)
                val a = t * t * (3f - 2f * t)
                val i = y * w + x
                val c = px[i]
                px[i] = ((((c ushr 24) * a).toInt()) shl 24) or (c and 0x00FFFFFF)
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}
