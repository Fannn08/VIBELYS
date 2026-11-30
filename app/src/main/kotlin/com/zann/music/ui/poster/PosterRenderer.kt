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

/** Lagu yang tampil di poster beserta sampulnya (boleh null kalau gagal dimuat). */
data class PosterSong(val title: String, val artist: String, val cover: Bitmap?)

/** Semua pengaturan poster. Nilai slider 0..1 kecuali dinyatakan lain. */
data class PosterStyle(
    val portrait: Boolean = true,
    val photoScale: Float = 1f,       // 1 = isi layar
    val photoX: Float = 0f,           // -1..1
    val photoY: Float = 0f,           // -1..1
    val mirror: Boolean = false,
    val rotateQuarter: Int = 0,
    val dark: Float = 0.17f,
    val blur: Float = 0f,
    val cardGlow: Float = 0.35f,
    val glowColor: Int = 0,           // 0 = otomatis dari sampul
    val cardStyle: Int = 0,           // 0 kaca, 1 gelap pekat, 2 terang
    val cardScale: Float = 1f,
    val vignette: Float = 0.25f,
    val text: String = "",
    val textY: Float = 0.9f,
    val textSize: Float = 0.06f,
    val stickers: List<String> = emptyList(),
    val grayscale: Boolean = true,    // foto hitam-putih seperti di Auralys
    val seed: Long = 7L,              // memengaruhi letak/kemiringan kartu ("Acak desain")
)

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

    // ---------------------------------------------------------------- poster lagu

    fun renderPoster(photo: Bitmap?, songs: List<PosterSong>, st: PosterStyle, cut: Bitmap? = null): Bitmap {
        val w = if (st.portrait) 1080 else 1920
        val h = if (st.portrait) 1920 else 1080
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val accent = if (st.glowColor != 0) st.glowColor else averageColor(songs.firstOrNull()?.cover)

        // latar: foto (atau gradien warna sampul bila belum ada foto)
        if (photo != null && cut != null) {
            // Latar: foto asli dikaburkan dan digelapkan, lalu orangnya (hasil potong) ditaruh tajam di atasnya.
            drawPhoto(c, photo, w, h, st.copy(blur = max(st.blur, 0.55f)))
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { color = Color.argb(110, 0, 0, 0) })
            drawPhoto(c, cut, w, h, st.copy(blur = 0f))
        } else if (photo != null) drawPhoto(c, photo, w, h, st) else {
            val p = Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), ColorUtils.blendARGB(accent, Color.BLACK, 0.35f), Color.BLACK, Shader.TileMode.CLAMP) }
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { color = Color.argb((st.dark * 255).toInt().coerceIn(0, 255), 0, 0, 0) })

        // kartu pemutar, letak & kemiringan acak mengikuti seed supaya tiap desain terasa beda
        val rnd = Random(st.seed)
        val list = songs.take(5)
        val unit = (if (st.portrait) w * 0.40f else h * 0.52f) * st.cardScale.coerceIn(0.5f, 1.6f)
        list.forEachIndexed { i, s ->
            val slot = slots(list.size, st.portrait)[i]
            val jitterX = (rnd.nextFloat() - 0.5f) * 0.06f
            val jitterY = (rnd.nextFloat() - 0.5f) * 0.05f
            val rot = slot.rot + (rnd.nextFloat() - 0.5f) * 6f
            val cx = (slot.x + jitterX) * w
            val cy = (slot.y + jitterY) * h
            val scale = slot.scale * (0.92f + rnd.nextFloat() * 0.16f)
            drawCard(c, s, cx, cy, unit * scale, rot, st, accent, (i + 1) % 2 == 0)
        }
        if (st.vignette > 0.01f) c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = RadialGradient(w / 2f, h / 2f, kotlin.math.hypot(w.toFloat(), h.toFloat()) * 0.55f, Color.TRANSPARENT, Color.argb((st.vignette * 255).toInt().coerceIn(0, 255), 0, 0, 0), Shader.TileMode.CLAMP)
        })
        val srnd = Random(st.seed + 99)
        st.stickers.take(12).forEach { e ->
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = h * (0.05f + srnd.nextFloat() * 0.035f); textAlign = Paint.Align.CENTER }
            c.save(); c.rotate((srnd.nextFloat() - 0.5f) * 30f, w / 2f, h / 2f)
            c.drawText(e, w * (0.1f + srnd.nextFloat() * 0.8f), h * (0.08f + srnd.nextFloat() * 0.8f), sp); c.restore()
        }
        if (st.text.isNotBlank()) {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = bold; textSize = h * st.textSize; textAlign = Paint.Align.CENTER; setShadowLayer(14f, 0f, 3f, Color.argb(160, 0, 0, 0)) }
            c.drawText(ellipsize(st.text, tp, w * 0.9f), w / 2f, h * st.textY, tp)
        }
        drawBrand(c, w, h)
        return out
    }

    private data class Slot(val x: Float, val y: Float, val rot: Float, val scale: Float)

    private fun slots(n: Int, portrait: Boolean): List<Slot> {
        val p = listOf(
            Slot(0.27f, 0.25f, -5f, 0.8f), Slot(0.74f, 0.20f, 5f, 0.85f), Slot(0.22f, 0.62f, 6f, 0.7f),
            Slot(0.80f, 0.58f, -6f, 0.7f), Slot(0.50f, 0.84f, 0f, 0.65f),
        )
        val l = listOf(
            Slot(0.16f, 0.32f, -7f, 0.9f), Slot(0.84f, 0.30f, 7f, 0.9f), Slot(0.20f, 0.72f, 5f, 0.85f),
            Slot(0.80f, 0.70f, -5f, 0.85f), Slot(0.50f, 0.86f, 0f, 0.8f),
        )
        return (if (portrait) p else l).let { if (n == 1) listOf(Slot(0.5f, 0.78f, 0f, 1.1f)) else it }
    }

    private fun drawPhoto(c: Canvas, src: Bitmap, w: Int, h: Int, st: PosterStyle) {
        var b = src
        if (st.rotateQuarter % 4 != 0) {
            val m = android.graphics.Matrix().apply { postRotate(90f * (st.rotateQuarter % 4)) }
            b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        }
        val cover = max(w / b.width.toFloat(), h / b.height.toFloat())
        val s = cover * st.photoScale.coerceIn(0.5f, 3f)
        val dw = b.width * s; val dh = b.height * s
        val left = (w - dw) / 2f + st.photoX * (dw - w).coerceAtLeast(w * 0.25f) / 2f
        val top = (h - dh) / 2f + st.photoY * (dh - h).coerceAtLeast(h * 0.25f) / 2f
        val dst = RectF(left, top, left + dw, top + dh)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (st.grayscale) paint.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0.05f) })
        val toDraw = if (st.blur > 0.01f) blurred(b, st.blur) else b
        c.save()
        if (st.mirror) c.scale(-1f, 1f, w / 2f, h / 2f)
        c.drawBitmap(toDraw, null, dst, paint)
        c.restore()
    }

    /** Kabur murah: kecilkan lalu besarkan lagi. */
    private fun blurred(b: Bitmap, amount: Float): Bitmap {
        val f = (1f / (1f + amount * 24f)).coerceAtLeast(0.02f)
        val small = Bitmap.createScaledBitmap(b, max(8, (b.width * f).toInt()), max(8, (b.height * f).toInt()), true)
        return Bitmap.createScaledBitmap(small, b.width, b.height, true)
    }

    private fun drawCard(c: Canvas, s: PosterSong, cx: Float, cy: Float, size: Float, rot: Float, st: PosterStyle, accent: Int, flip: Boolean) {
        val cw = size; val ch = size * 1.5f
        c.save()
        c.translate(cx, cy); c.rotate(rot)
        val r = RectF(-cw / 2, -ch / 2, cw / 2, ch / 2)
        val rad = cw * 0.14f
        // cahaya di belakang kartu
        if (st.cardGlow > 0.01f) {
            val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(0f, 0f, cw * 0.95f, ColorUtils.setAlphaComponent(accent, (st.cardGlow * 170).toInt().coerceIn(0, 255)), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            }
            c.drawCircle(0f, 0f, cw * 0.95f, gp)
        }
        val body = when (st.cardStyle) { 1 -> Color.argb(240, 12, 12, 14); 2 -> Color.argb(225, 245, 245, 247); else -> Color.argb(205, 22, 22, 26) }
        val ink = if (st.cardStyle == 2) Color.BLACK else Color.WHITE
        c.drawRoundRect(r, rad, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = body })
        c.drawRoundRect(r, rad, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = cw * 0.008f; color = Color.argb(70, 255, 255, 255) })
        // sampul
        // "layar" dalam dengan bingkai tebal seperti ponsel mini di Auralys
        val bez = cw * 0.04f
        c.drawRoundRect(RectF(r.left + bez, r.top + bez, r.right - bez, r.bottom - bez), rad * 0.8f, rad * 0.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (st.cardStyle == 2) Color.argb(255, 255, 255, 255) else Color.argb(150, 40, 40, 46) })
        val pad = cw * 0.10f
        val art = RectF(r.left + pad, r.top + pad, r.right - pad, r.top + pad + (cw - 2 * pad))
        val clip = Path().apply { addRoundRect(art, rad * 0.7f, rad * 0.7f, Path.Direction.CW) }
        c.save(); c.clipPath(clip)
        if (s.cover != null) c.drawBitmap(s.cover, null, art, Paint(Paint.FILTER_BITMAP_FLAG)) else c.drawRect(art, Paint().apply { color = accent })
        c.restore()
        // judul + artis
        val ty = art.bottom + cw * 0.11f
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; typeface = bold; textSize = cw * 0.075f }
        c.drawText(ellipsize(s.title, tp, cw - 2 * pad - cw * 0.1f), r.left + pad, ty, tp)
        val ap = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(ink, 160); textSize = cw * 0.055f }
        c.drawText(ellipsize(s.artist, ap, cw - 2 * pad), r.left + pad, ty + cw * 0.075f, ap)
        // bilah progres
        val by = ty + cw * 0.15f
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(ink, 60); strokeWidth = cw * 0.012f; strokeCap = Paint.Cap.ROUND }
        c.drawLine(r.left + pad, by, r.right - pad, by, track)
        track.color = ColorUtils.setAlphaComponent(ink, 230)
        val prog = if (flip) 0.62f else 0.35f
        c.drawLine(r.left + pad, by, r.left + pad + (cw - 2 * pad) * prog, by, track)
        // tombol: mundur, jeda, maju
        val iy = by + cw * 0.11f
        val ip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
        val u = cw * 0.035f
        c.drawPath(tri(-cw * 0.2f, iy, -u * 1.6f, true), ip); c.drawPath(tri(-cw * 0.2f + u * 1.4f, iy, -u * 1.6f, true), ip)
        c.drawRoundRect(RectF(-u * 1.1f, iy - u * 1.6f, -u * 0.3f, iy + u * 1.6f), 3f, 3f, ip)
        c.drawRoundRect(RectF(u * 0.3f, iy - u * 1.6f, u * 1.1f, iy + u * 1.6f), 3f, 3f, ip)
        c.drawPath(tri(cw * 0.2f, iy, u * 1.6f, false), ip); c.drawPath(tri(cw * 0.2f - u * 1.4f, iy, u * 1.6f, false), ip)
        // merek kecil, waktu, hati, dan bilah volume
        val tiny = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(ink, 150); textSize = cw * 0.04f }
        c.drawText("VIBELYS", r.left + pad, ty - cw * 0.085f, tiny)
        c.drawText(if (flip) "1:44" else "0:32", r.left + pad, by + cw * 0.05f, tiny)
        tiny.textAlign = Paint.Align.RIGHT
        c.drawText(if (flip) "-2:08" else "-2:50", r.right - pad, by + cw * 0.05f, tiny)
        c.drawText("♡", r.right - pad, ty - cw * 0.01f, Paint(tiny).apply { textSize = cw * 0.07f })
        val vy = r.bottom - pad * 0.95f
        c.drawLine(r.left + pad + cw * 0.06f, vy, r.right - pad - cw * 0.06f, vy, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(ink, 70); strokeWidth = cw * 0.012f; strokeCap = Paint.Cap.ROUND })
        c.drawLine(r.left + pad + cw * 0.06f, vy, r.left + cw * 0.5f, vy, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(ink, 220); strokeWidth = cw * 0.012f; strokeCap = Paint.Cap.ROUND })
        sparkle(c, r.left + cw * 0.01f, r.bottom - cw * 0.05f, cw * 0.06f)
        // kilau kecil di pojok seperti di Auralys
        sparkle(c, r.right - cw * 0.02f, r.top + cw * 0.02f, cw * 0.09f)
        c.restore()
    }

    private fun tri(x: Float, y: Float, d: Float, left: Boolean): Path = Path().apply {
        val a = kotlin.math.abs(d)
        if (left) { moveTo(x - a, y); lineTo(x + a * 0.2f, y - a); lineTo(x + a * 0.2f, y + a) } else { moveTo(x + a, y); lineTo(x - a * 0.2f, y - a); lineTo(x - a * 0.2f, y + a) }
        close()
    }

    private fun sparkle(c: Canvas, x: Float, y: Float, r: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(235, 255, 255, 255) }
        val path = Path().apply {
            moveTo(x, y - r); quadTo(x, y, x + r, y); quadTo(x, y, x, y + r); quadTo(x, y, x - r, y); quadTo(x, y, x, y - r); close()
        }
        c.drawPath(path, p)
    }

    private fun ellipsize(t: String, p: Paint, maxW: Float): String {
        if (p.measureText(t) <= maxW) return t
        var s = t
        while (s.length > 1 && p.measureText("$s…") > maxW) s = s.dropLast(1)
        return "$s…"
    }

    private fun drawBrand(c: Canvas, w: Int, h: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = bold; textSize = h * 0.016f; textAlign = Paint.Align.LEFT; letterSpacing = 0.15f }
        val logoSize = h * 0.03f
        val gap = h * 0.01f
        val total = logoSize + gap + p.measureText("VIBELYS")
        val x0 = w / 2f - total / 2f
        val cy = h - h * 0.03f
        drawLogo(c, x0, cy - logoSize / 2f, logoSize)
        c.drawText("VIBELYS", x0 + logoSize + gap, cy + h * 0.0055f, p)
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
