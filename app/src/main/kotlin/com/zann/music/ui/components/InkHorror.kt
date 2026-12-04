package com.zann.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/**
 * Horor Tinta gaya manga hitam putih (rujukan: dekorasi avatar dan efek profil horor di Discord), semua digambar dengan kode:
 * - bingkai foto: hantu tengkorak mengintip, jari tulang merayap di tepi, kelabang menyusuri tepi; garis tinta "bergetar"
 *   seperti gambar tangan frame demi frame
 * - sampul/animasi buka profil: tangan pucat merayap dari tepi lalu seringai bergigi turun dari atas dengan air liur menetes
 */

private val InkWhite = Color(0xFFF4F4EF)
private val InkSkin = Color(0xFFD9D9D4)

/** Angka acak 0..1 yang tetap untuk [n] yang sama (untuk getar garis tinta). */
private fun hash(n: Int): Float {
    var x = n * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
}

private fun DrawScope.drawInkFinger(base: Offset, ang: Float, len: Float, th: Float, curl: Float, fill: Color, segs: Int) {
    var p = base
    var a = ang
    for (i in 0 until segs) {
        val q = polar(p, len / segs, a)
        drawLine(InkBlack, p, q, th * 1.45f, StrokeCap.Round)
        drawLine(fill, p, q, th, StrokeCap.Round)
        drawCircle(InkBlack, th * 0.78f, q)
        drawCircle(fill, th * 0.52f, q)
        p = q
        a += curl
    }
}

private fun DrawScope.drawInkSkull(c: Offset, s: Float, tilt: Float, step: Int) {
    rotate(tilt, c) {
        // rambut menjuntai
        for (k in 0 until 6) {
            val x0 = c.x - s * 0.9f + k * s * 0.36f
            val sw = (hash(step * 7 + k) - 0.5f) * s * 0.18f
            val hair = Path().apply {
                moveTo(x0, c.y - s * 0.3f)
                cubicTo(x0 - s * 0.3f + sw, c.y + s * 0.6f, x0 + s * 0.3f - sw, c.y + s * 1.2f, x0 + sw, c.y + s * 1.9f)
            }
            drawPath(hair, InkBlack, style = Stroke(s * 0.09f, cap = StrokeCap.Round))
        }
        drawCircle(InkBlack, s * 1.08f, c)
        drawCircle(InkWhite, s, c)
        // rahang
        val jaw = Offset(c.x - s * 0.62f, c.y + s * 0.5f)
        drawRoundRect(InkBlack, Offset(jaw.x - s * 0.07f, jaw.y - s * 0.07f), Size(s * 1.38f, s * 0.86f), CornerRadius(s * 0.3f))
        drawRoundRect(InkWhite, jaw, Size(s * 1.24f, s * 0.72f), CornerRadius(s * 0.26f))
        // mata cekung
        for (k in 0 until 2) {
            val sg = if (k == 0) -1f else 1f
            val e = Offset(c.x + sg * s * 0.38f, c.y + s * 0.02f)
            drawOval(InkBlack, Offset(e.x - s * 0.25f, e.y - s * 0.32f), Size(s * 0.5f, s * 0.64f))
            drawCircle(InkWhite, s * 0.06f, Offset(e.x - sg * s * 0.06f, e.y - s * 0.08f))
        }
        // hidung
        val nose = Path().apply {
            moveTo(c.x, c.y + s * 0.3f); lineTo(c.x - s * 0.1f, c.y + s * 0.5f); lineTo(c.x + s * 0.1f, c.y + s * 0.5f); close()
        }
        drawPath(nose, InkBlack)
        // gigi
        val mx = c.x - s * 0.5f
        val my = c.y + s * 0.66f
        drawRect(InkBlack, Offset(mx - s * 0.04f, my - s * 0.04f), Size(s * 1.08f, s * 0.4f))
        drawRect(InkWhite, Offset(mx, my), Size(s * 1.0f, s * 0.32f))
        for (i in 1 until 6) drawLine(InkBlack, Offset(mx + i * s / 6f, my), Offset(mx + i * s / 6f, my + s * 0.32f), s * 0.035f)
        // tetesan
        drawCircle(InkBlack, s * 0.05f, Offset(c.x + s * 0.2f, c.y + s * 1.12f))
    }
}

private fun DrawScope.drawInkCentipede(c: Offset, rad: Float, startAng: Float, d: Float, tt: Float) {
    val n = 11
    for (i in n - 1 downTo 0) {
        val ang = startAng + i * 8.5f + sin(tt + i * 0.3f) * 3f
        val p = polar(c, rad, ang)
        val leg = sin(tt * 3f + i * 1.1f) * 14f
        drawLine(InkBlack, p, polar(p, d * 0.055f, ang + 22f + leg), d * 0.009f, StrokeCap.Round)
        drawLine(InkBlack, p, polar(p, d * 0.055f, ang + 158f - leg), d * 0.009f, StrokeCap.Round)
        val sz = d * (if (i == 0) 0.04f else 0.03f - i * 0.0005f)
        drawCircle(InkWhite, sz * 1.3f, p)
        drawCircle(InkBlack, sz, p)
        drawCircle(InkWhite, sz * 0.25f, Offset(p.x - sz * 0.3f, p.y - sz * 0.3f))
        if (i == 0) {
            drawLine(InkWhite, p, polar(p, d * 0.07f, ang - 35f + leg), d * 0.007f, StrokeCap.Round)
            drawLine(InkWhite, p, polar(p, d * 0.07f, ang + 25f - leg), d * 0.007f, StrokeCap.Round)
        }
    }
}

/** Bingkai "Horor Tinta (Hantu)": cincin tinta, jari tulang, tengkorak mengintip, kelabang. [t] 0..1 berulang. */
internal fun DrawScope.drawInkDeco(c: Offset, d: Float, t: Float) {
    val r = d / 2f
    val tt = t * (2f * PI.toFloat())
    val step = floor(t * 12f).toInt()

    drawCircle(
        Brush.radialGradient(0.7f to Color.Transparent, 0.85f to InkBlack.copy(alpha = 0.55f), 1f to Color.Transparent, center = c, radius = r * 1.35f),
        r * 1.35f, c,
    )
    // cincin tinta yang bergetar tipis
    val wob = (hash(step) - 0.5f) * d * 0.006f
    drawCircle(InkBlack, r - d * 0.03f + wob, c, style = Stroke(d * 0.065f))
    drawCircle(InkWhite.copy(alpha = 0.85f), r - d * 0.075f, c, style = Stroke(d * 0.01f))

    // kelabang menyusuri tepi kiri bawah
    drawInkCentipede(c, r * 0.99f, 100f + sin(tt) * 8f, d, tt)

    // jari tulang merayap di kiri atas
    for (i in 0 until 7) {
        val a = 192f + i * 11f
        val base = polar(c, r * 0.97f, a)
        val sway = sin(tt + i * 0.8f) * 12f + (hash(step * 13 + i) - 0.5f) * 5f
        drawInkFinger(base, a + 30f + sway, d * (0.2f + 0.03f * sin(tt + i)), d * 0.022f, 14f + sway * 0.4f, InkWhite, 3)
    }

    // tengkorak mengintip di kanan atas
    val sc = polar(c, r * 1.0f, 318f)
    drawInkSkull(Offset(sc.x, sc.y + sin(tt) * d * 0.02f), d * 0.12f, sin(tt) * 10f - 8f, step)
}

/** Satu tangan pucat berjari panjang. [dir]: arah jari (derajat, 0 = ke kanan). */
private fun DrawScope.drawInkHand(base: Offset, len: Float, dir: Float, tt: Float, phase: Float) {
    rotate(dir, base) {
        drawRoundRect(InkBlack, Offset(base.x - len * 0.16f, base.y - len * 0.3f), Size(len * 0.62f, len * 0.6f), CornerRadius(len * 0.22f))
        drawRoundRect(InkSkin, Offset(base.x - len * 0.12f, base.y - len * 0.26f), Size(len * 0.54f, len * 0.52f), CornerRadius(len * 0.2f))
        val yOff = floatArrayOf(-0.22f, -0.11f, 0f, 0.1f, 0.2f)
        val fl = floatArrayOf(0.5f, 0.62f, 0.66f, 0.58f, 0.44f)
        for (i in 0 until 5) {
            val tw = sin(tt * 2f + phase + i) * 5f
            val fb = Offset(base.x + len * 0.36f, base.y + yOff[i] * len)
            drawInkFinger(fb, yOff[i] * 55f + tw, len * fl[i], len * 0.095f, 10f + tw, InkSkin, 2)
        }
        drawInkFinger(Offset(base.x + len * 0.1f, base.y - len * 0.26f), -62f + sin(tt * 2f + phase) * 6f, len * 0.34f, len * 0.1f, -8f, InkSkin, 2)
    }
}

/** Seringai bergigi turun dari tepi atas, air liur menetes. [amt] 0..1 seberapa jauh turun. */
private fun DrawScope.drawInkGrin(w: Float, h: Float, amt: Float, tt: Float) {
    if (amt <= 0.01f) return
    val y0 = h * (-0.32f + 0.64f * amt)
    val sag = h * 0.17f
    val half = w / 2f
    fun cy(x: Float): Float {
        val u = (x - half) / half
        return y0 + sag * (1f - u * u)
    }
    val n = 24
    val skin = Path().apply {
        moveTo(-4f, -4f); lineTo(w + 4f, -4f)
        for (i in n downTo 0) lineTo(w * i / n, cy(w * i / n))
        close()
    }
    drawPath(skin, InkWhite)
    val lip = Path().apply {
        moveTo(0f, cy(0f))
        for (i in 1..n) lineTo(w * i / n, cy(w * i / n))
    }
    drawPath(lip, InkBlack, style = Stroke(h * 0.014f, cap = StrokeCap.Round))
    val teeth = 13
    for (i in 0 until teeth) {
        val x = w * (i + 0.5f) / teeth
        val tw = w / teeth * 0.8f
        val th = h * (0.07f + 0.07f * hash(i * 3 + 1))
        val top = cy(x) - 3f
        val tl = Offset(x - tw / 2f, top)
        drawRoundRect(InkWhite, tl, Size(tw, th), CornerRadius(tw * 0.3f))
        drawRoundRect(InkBlack, tl, Size(tw, th), CornerRadius(tw * 0.3f), style = Stroke(h * 0.008f))
        drawLine(InkBlack.copy(alpha = 0.6f), Offset(x, top + th * 0.25f), Offset(x + tw * 0.1f, top + th * 0.7f), h * 0.005f)
        if (i % 3 == 1) {
            val len = h * 0.09f * amt * (0.6f + 0.4f * sin(tt * 2f + i))
            drawLine(InkWhite, Offset(x, top + th), Offset(x, top + th + len), w * 0.01f, StrokeCap.Round)
            drawCircle(InkWhite, w * 0.014f, Offset(x, top + th + len))
        }
    }
}

private fun bump(x: Float): Float = if (x <= 0f || x >= 1f) 0f else smooth01(minOf(x, 1f - x) * 4f)

/** Adegan seluruh layar: tangan merayap dari sisi, lalu seringai turun. [hand]/[grin] 0..1. */
private fun DrawScope.drawInkScene(w: Float, h: Float, hand: Float, grin: Float, tt: Float) {
    if (hand > 0.01f) {
        val len = w * 0.62f
        drawInkHand(Offset(-len * 0.35f + hand * len * 0.95f, h * 0.62f), len, 0f, tt, 0f)
        drawInkHand(Offset(w + len * 0.35f - hand * len * 0.95f, h * 0.34f), len, 180f, tt, 2f)
    }
    drawInkGrin(w, h, grin, tt)
}

private var dotSize = Size.Zero
private var dotPts: List<Offset> = emptyList()
private fun dots(w: Float, h: Float, sp: Float): List<Offset> {
    if (dotSize.width != w || dotSize.height != h) {
        val l = ArrayList<Offset>()
        var y = -sp
        var row = 0
        while (y < h + sp) {
            var x = -sp + if (row % 2 == 0) 0f else sp / 2f
            while (x < w + sp) { l.add(Offset(x, y)); x += sp }
            y += sp * 0.87f; row++
        }
        dotPts = l; dotSize = Size(w, h)
    }
    return dotPts
}

private fun DrawScope.drawInkCover(t: Float) {
    val w = size.width
    val h = size.height
    val tt = t * (2f * PI.toFloat())
    // tekstur halftone manga yang hanyut pelan
    val sp = w / 34f
    translate(0f, (t * sp * 0.87f * 2f) % (sp * 0.87f * 2f) - sp * 0.87f * 2f) {
        drawPoints(dots(w, h + sp * 4f, sp), PointMode.Points, Color.White.copy(alpha = 0.10f), sp * 0.34f, StrokeCap.Round)
    }
    drawInkScene(w, h, bump((t - 0.04f) / 0.40f), bump((t - 0.50f) / 0.42f), tt)
    drawRect(Brush.radialGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f), center = Offset(w / 2f, h / 2f), radius = max(w, h) * 0.75f))
}

/** Sampul eksklusif "Horor Tinta: Seringai": tekstur halftone, tangan pucat merayap, seringai turun. */
@Composable
fun InkCover(modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "inkCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(10000, easing = LinearEasing), RepeatMode.Restart), label = "inkCoverT",
    )
    Box(modifier.background(Color.Black)) {
        Canvas(Modifier.fillMaxSize()) { drawInkCover(t) }
    }
}

/** Animasi buka profil (sekali): layar meredup, tangan merayap, seringai turun lalu semuanya memudar. */
internal fun DrawScope.drawInkOpen(p: Float, size: Size) {
    val env = smooth01(p / 0.1f) * (1f - smooth01((p - 0.86f) / 0.14f))
    drawRect(Color.Black.copy(alpha = 0.62f * env))
    val tt = p * 2f * PI.toFloat() * 3f
    drawInkScene(size.width, size.height, bump((p - 0.05f) / 0.45f) * env, bump((p - 0.40f) / 0.5f) * env, tt)
}

/** Lapisan tipis di Beranda: pinggir menggelap, abu putih jatuh pelan. */
internal fun DrawScope.drawInkWash(t: Float, w: Float, h: Float) {
    val twoPi = 2f * PI.toFloat()
    drawRect(Brush.radialGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f), center = Offset(w / 2f, h / 2f), radius = max(w, h) * 0.75f))
    for (i in 0 until 16) {
        val sp = 1 + i % 2
        val y = ((hash(i * 5) + t * sp) % 1f) * h * 1.1f - h * 0.05f
        val x = hash(i * 5 + 2) * w + sin(t * twoPi * sp + i) * w * 0.03f
        drawCircle(InkWhite.copy(alpha = 0.35f), w * (0.003f + 0.004f * hash(i * 5 + 3)), Offset(x, y))
    }
}
