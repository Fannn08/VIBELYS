package com.zann.music.ui.poster

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import com.zann.music.R
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.zann.music.data.stats.ArtistStat
import com.zann.music.data.stats.SongStat
import kotlin.math.max
import kotlin.random.Random

object PosterRenderer {
    private val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

    /** Logo VIBELYS (headphone emas) untuk cap di poster dan Recap. Dimuat sekali. */
    @Volatile private var logo: Bitmap? = null
    private fun ensureLogo(context: Context): Bitmap? {
        logo?.let { return it }
        val b = runCatching { BitmapFactory.decodeResource(context.resources, R.drawable.vibelys_logo) }.getOrNull()
        logo = b
        return b
    }

    /** Gambar logo bulat dengan sisi [size] px, pojok kiri-atas di ([x], [y]). */
    private fun drawLogo(c: Canvas, x: Float, y: Float, size: Float) {
        val b = logo ?: return
        val r = size / 2f
        val save = c.save()
        c.clipPath(Path().apply { addCircle(x + r, y + r, r, Path.Direction.CW) })
        c.drawBitmap(b, null, RectF(x, y, x + size, y + size), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        c.restoreToCount(save)
    }

    suspend fun loadBitmap(context: Context, data: Any?, maxSize: Int = 1080): Bitmap? {
        ensureLogo(context)
        if (data == null) return null
        val req = ImageRequest.Builder(context).data(data).allowHardware(false).size(maxSize).build()
        return (ImageLoader(context).execute(req) as? SuccessResult)?.drawable
            ?.let { d -> (d as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: runCatching { d.toBitmap() }.getOrNull() }
    }

    fun averageColor(b: Bitmap?): Int {
        if (b == null) return Color.parseColor("#4A5A2A")
        val px = Bitmap.createScaledBitmap(b, 1, 1, true).getPixel(0, 0)
        val hsl = FloatArray(3); ColorUtils.colorToHSL(px, hsl)
        hsl[1] = (hsl[1] * 1.2f).coerceAtMost(0.8f); hsl[2] = hsl[2].coerceIn(0.25f, 0.5f)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun ellipsize(t: String, p: Paint, maxW: Float): String {
        if (p.measureText(t) <= maxW) return t
        var s = t
        while (s.length > 1 && p.measureText("$s…") > maxW) s = s.dropLast(1)
        return "$s…"
    }

    // ---------------------------------------------------------------- recap

    fun renderRecap(year: Int, totalMin: Long, songCount: Int, songs: List<Pair<SongStat, Bitmap?>>, artists: List<ArtistStat>, title: String = "Recap kamu $year", artistCovers: Map<String, Bitmap?> = emptyMap()): Bitmap {
        val w = 1080; val h = 1920
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val accent = averageColor(songs.firstOrNull()?.second)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, w * 0.4f, h.toFloat(), intArrayOf(ColorUtils.blendARGB(accent, Color.BLACK, 0.15f), ColorUtils.blendARGB(accent, Color.BLACK, 0.7f), Color.parseColor("#0B0B0A")), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        })
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(170, 255, 255, 255) }
        c.drawText("VIBELYS RECAP", 100f, 190f, Paint(muted).apply { textSize = 34f; letterSpacing = 0.25f; typeface = bold })
        c.drawText(title, 100f, 330f, Paint(white).apply { textSize = 112f; typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD) })
        c.drawText(totalMin.toString(), 100f, 570f, Paint(white).apply { textSize = 230f; typeface = bold })
        c.drawText("menit didengarkan  ·  $songCount lagu", 100f, 640f, Paint(muted).apply { textSize = 42f })

        val card = RectF(64f, 700f, w - 64f, 1760f)
        c.drawRoundRect(card, 64f, 64f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0) })
        c.drawRoundRect(card, 64f, 64f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.argb(40, 255, 255, 255) })
        var y = 790f
        c.drawText("Lagu teratas", 112f, y, Paint(white).apply { textSize = 46f; typeface = bold })
        y += 30f
        songs.take(5).forEachIndexed { i, (s, bmp) ->
            val top = y + i * 100f
            c.drawText("${i + 1}", 112f, top + 62f, Paint(if (i == 0) Paint(white).apply { color = Color.parseColor("#D6F24A") } else muted).apply { textSize = 40f; typeface = bold })
            val art = RectF(165f, top + 6f, 165f + 84f, top + 90f)
            val clip = Path().apply { addRoundRect(art, 14f, 14f, Path.Direction.CW) }
            c.save(); c.clipPath(clip)
            if (bmp != null) c.drawBitmap(bmp, null, art, Paint(Paint.FILTER_BITMAP_FLAG)) else c.drawRect(art, Paint().apply { color = accent })
            c.restore()
            val tp = Paint(white).apply { textSize = 40f; typeface = bold }
            c.drawText(ellipsize(s.title, tp, 660f), 275f, top + 46f, tp)
            val ap = Paint(muted).apply { textSize = 32f }
            c.drawText(ellipsize(s.artist, ap, 660f), 275f, top + 84f, ap)
        }
        y += 5 * 100f + 70f
        c.drawText("Artis teratas", 112f, y, Paint(white).apply { textSize = 46f; typeface = bold })
        y += 30f
        artists.take(5).forEachIndexed { i, a ->
            val top = y + i * 92f
            c.drawText("${i + 1}", 112f, top + 58f, Paint(if (i == 0) Paint(white).apply { color = Color.parseColor("#D6F24A") } else muted).apply { textSize = 40f; typeface = bold })
            val avatar = artistCovers[a.name] ?: songs.firstOrNull { it.first.artist == a.name }?.second
            if (avatar != null) {
                c.save(); c.clipPath(Path().apply { addCircle(205f, top + 42f, 38f, Path.Direction.CW) })
                c.drawBitmap(avatar, null, RectF(167f, top + 4f, 243f, top + 80f), Paint(Paint.FILTER_BITMAP_FLAG)); c.restore()
            } else {
                c.drawCircle(205f, top + 42f, 38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.blendARGB(accent, Color.WHITE, 0.15f * (i + 1)) })
                c.drawText(a.name.take(1).uppercase(), 205f, top + 56f, Paint(white).apply { textSize = 36f; typeface = bold; textAlign = Paint.Align.CENTER })
            }
            val np = Paint(white).apply { textSize = 40f; typeface = bold }
            c.drawText(ellipsize(a.name, np, 540f), 275f, top + 56f, np)
            c.drawText("${max(1L, a.ms / 60_000L)} mnt", w - 112f, top + 56f, Paint(muted).apply { textSize = 34f; textAlign = Paint.Align.RIGHT })
        }
        // Penutup Recap: logo VIBELYS lalu namanya.
        drawLogo(c, 100f, 1790f, 84f)
        c.drawText("VIBELYS", 206f, 1850f, Paint(white).apply { textSize = 58f; typeface = bold; letterSpacing = 0.08f })
        return out
    }
}
