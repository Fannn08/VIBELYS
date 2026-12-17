package com.zann.music.feature.beatvideo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import com.zann.music.feature.lyrics.share.VideoLine
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/** Menggambar gaya video lirik 16:9 ke kanvas video VIBELYS (rasio lain diberi bingkai hitam). */
class BeatVideo(
    context: Context,
    card: VideoLyricsCardStyle,
    cover: Bitmap?,
    lines: List<VideoLine>,
    private val title: String,
    private val artist: String,
    private val width: Int,
    private val height: Int,
) {
    private val lyrics = lines.filter { it.startMs >= 0 }.map { LyricsEntry(time = it.startMs, text = it.text, endTime = it.endMs) }
    private val renderer = LyricVideoRenderer(
        width = 1280,
        height = 720,
        caseBitmap = cover,
        appLogoBitmap = runCatching { context.packageManager.getApplicationIcon(context.packageName).toBitmap(192, 192) }.getOrNull(),
        brandText = "VIBELYS",
        artistHandle = artist,
        cardStyle = card,
    ).also { it.setCoverBitmap(cover) }

    fun draw(c: Canvas, tMs: Float) {
        c.drawColor(Color.BLACK)
        val scale = min(width / 1280f, height / 720f)
        val save = c.save()
        c.translate((width - 1280 * scale) / 2f, (height - 720 * scale) / 2f)
        c.scale(scale, scale)
        renderer.renderFrame(c, tMs.toLong(), 0.25f + 0.15f * abs(sin(tMs / 320f)), lyrics, title, artist)
        c.restoreToCount(save)
    }

    fun release() = renderer.release()
}
