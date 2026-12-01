package com.zann.music.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Gambar dekorasi avatar (bunga, gelembung, tangan tinta, hantu). Semua digambar dengan kode, bukan gambar jadi. */

internal val InkBlack = Color(0xFF050505)
internal val InkBone = Color(0xFFF4F4F2)
private val SakuraPink = Color(0xFFFFB7D5)
private val SakuraHot = Color(0xFFFF6FA8)

internal fun polar(c: Offset, rad: Float, deg: Float): Offset {
    val a = Math.toRadians(deg.toDouble())
    return Offset(c.x + (cos(a) * rad).toFloat(), c.y + (sin(a) * rad).toFloat())
}

internal fun smooth01(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    return v * v * (3f - 2f * v)
}

internal fun DrawScope.drawFlower(c: Offset, r: Float, rot: Float, petal: Color, core: Color) {
    val pw = r * 0.62f
    for (k in 0 until 5) {
        rotate(rot + k * 72f, c) {
            drawOval(petal, Offset(c.x - pw / 2f, c.y - r), Size(pw, r * 0.98f))
            drawOval(Color.White.copy(alpha = 0.55f), Offset(c.x - pw * 0.22f, c.y - r * 0.9f), Size(pw * 0.44f, r * 0.5f))
        }
    }
    drawCircle(core, r * 0.2f, c)
}

internal fun DrawScope.drawSpark(c: Offset, r: Float, color: Color, alpha: Float) {
    val p = Path().apply {
        moveTo(c.x, c.y - r); lineTo(c.x + r * 0.18f, c.y - r * 0.18f); lineTo(c.x + r, c.y)
        lineTo(c.x + r * 0.18f, c.y + r * 0.18f); lineTo(c.x, c.y + r); lineTo(c.x - r * 0.18f, c.y + r * 0.18f)
        lineTo(c.x - r, c.y); lineTo(c.x - r * 0.18f, c.y - r * 0.18f); close()
    }
    drawPath(p, color.copy(alpha = alpha.coerceIn(0f, 1f)))
}

internal fun DrawScope.drawHeart(c: Offset, s: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + s * 0.9f)
        cubicTo(c.x - s * 1.4f, c.y + s * 0.1f, c.x - s * 0.8f, c.y - s * 0.95f, c.x, c.y - s * 0.35f)
        cubicTo(c.x + s * 0.8f, c.y - s * 0.95f, c.x + s * 1.4f, c.y + s * 0.1f, c.x, c.y + s * 0.9f)
        close()
    }
    drawPath(p, color)
}

internal fun DrawScope.drawBubble(c: Offset, r: Float, tint: Color) {
    drawCircle(tint.copy(alpha = 0.16f), r, c)
    drawCircle(Color.White.copy(alpha = 0.55f), r, c, style = Stroke(r * 0.14f))
    drawCircle(Color.White.copy(alpha = 0.7f), r * 0.16f, Offset(c.x - r * 0.4f, c.y - r * 0.4f))
}

/** Jari tulang bergaya manga: garis putih berkontur hitam, tiga ruas, melengkung. */
internal fun DrawScope.drawBoneFinger(base: Offset, angle: Float, len: Float, w: Float, curl: Float) {
    var a = angle
    var cur = base
    val pts = ArrayList<Offset>()
    pts.add(cur)
    for (i in 0 until 3) {
        val l = len / 3f * (1f - i * 0.12f)
        cur = polar(cur, l, a)
        pts.add(cur)
        a += curl
    }
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
    }
    drawPath(path, InkBlack, style = Stroke(w * 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, InkBone, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    for (i in 1 until pts.size - 1) drawCircle(InkBlack, w * 0.2f, pts[i])
}

/** Tangan tinta besar: telapak + lima jari. [angle] 0 = jari menunjuk ke atas. */
internal fun DrawScope.drawInkHand(c: Offset, s: Float, angle: Float, twitch: Float) {
    rotate(angle, c) {
        drawOval(InkBlack, Offset(c.x - s * 0.37f, c.y - s * 0.1f), Size(s * 0.74f, s * 0.64f))
        drawOval(InkBone, Offset(c.x - s * 0.33f, c.y - s * 0.06f), Size(s * 0.66f, s * 0.56f))
        for (k in -1..1) {
            drawLine(InkBlack, Offset(c.x + k * s * 0.15f - s * 0.05f, c.y + s * 0.05f), Offset(c.x + k * s * 0.15f + s * 0.05f, c.y + s * 0.3f), s * 0.012f)
        }
        val lens = floatArrayOf(0.72f, 0.95f, 1.0f, 0.9f, 0.68f)
        for (i in 0 until 5) {
            val bx = c.x + (i - 2) * s * 0.14f
            val sign = if (i % 2 == 0) 1f else -1f
            drawBoneFinger(Offset(bx, c.y), -90f + (i - 2) * 17f + twitch * sign, s * lens[i], s * 0.105f, (i - 2) * 5f + twitch * 0.6f)
        }
    }
}

/** Wajah hantu menjerit gaya manga horor. */
internal fun DrawScope.drawInkGhost(c: Offset, s: Float, shake: Float) {
    val cc = Offset(c.x + shake, c.y)
    for (i in -4..4) {
        drawLine(InkBlack, Offset(cc.x + i * s * 0.09f, cc.y - s * 0.45f), Offset(cc.x + i * s * 0.17f, cc.y + s * 0.12f), s * 0.03f)
    }
    drawOval(InkBlack, Offset(cc.x - s * 0.4f, cc.y - s * 0.52f), Size(s * 0.8f, s * 1.04f))
    drawOval(InkBone, Offset(cc.x - s * 0.36f, cc.y - s * 0.48f), Size(s * 0.72f, s * 0.96f))
    drawOval(InkBlack, Offset(cc.x - s * 0.27f, cc.y - s * 0.22f), Size(s * 0.22f, s * 0.3f))
    drawOval(InkBlack, Offset(cc.x + s * 0.05f, cc.y - s * 0.22f), Size(s * 0.22f, s * 0.3f))
    drawCircle(InkBone, s * 0.03f, Offset(cc.x - s * 0.16f, cc.y - s * 0.06f))
    drawCircle(InkBone, s * 0.03f, Offset(cc.x + s * 0.16f, cc.y - s * 0.06f))
    drawLine(InkBlack, Offset(cc.x - s * 0.03f, cc.y + s * 0.02f), Offset(cc.x - s * 0.03f, cc.y + s * 0.12f), s * 0.025f)
    drawOval(InkBlack, Offset(cc.x - s * 0.17f, cc.y + s * 0.18f), Size(s * 0.34f, s * 0.27f))
    for (i in -2..2) {
        drawLine(InkBone, Offset(cc.x + i * s * 0.06f, cc.y + s * 0.2f), Offset(cc.x + i * s * 0.06f, cc.y + s * 0.27f), s * 0.035f)
    }
    drawLine(InkBlack, Offset(cc.x, cc.y + s * 0.45f), Offset(cc.x, cc.y + s * 0.66f), s * 0.025f)
}

/** Dekorasi "Sakura Bloom" di sekeliling avatar: gelembung bening, bunga sakura, hati, kilau, semburat pink. [t] 0..1 berulang. */
internal fun DrawScope.drawSakuraDeco(c: Offset, d: Float, t: Float) {
    val r = d / 2f
    val tt = t * (2f * PI.toFloat())
    drawCircle(InkBlack.copy(alpha = 0.9f), r - d * 0.035f, c, style = Stroke(d * 0.07f))
    drawCircle(
        Brush.radialGradient(listOf(Color.Transparent, SakuraHot.copy(alpha = 0.38f)), center = c, radius = r - d * 0.06f),
        r - d * 0.06f, c,
    )
    val bubbleAng = floatArrayOf(205f, 232f, 258f, 292f, 322f)
    val bubbleR = floatArrayOf(0.07f, 0.1f, 0.075f, 0.11f, 0.065f)
    for (i in 0 until 5) {
        val p = polar(c, r * 1.02f, bubbleAng[i])
        drawBubble(Offset(p.x, p.y + sin(tt + i) * d * 0.018f), d * bubbleR[i], SakuraPink)
    }
    val flowerAng = floatArrayOf(300f, 338f, 190f)
    val flowerR = floatArrayOf(0.11f, 0.075f, 0.06f)
    for (i in 0 until 3) {
        val p = polar(c, r * 1.0f, flowerAng[i])
        drawFlower(Offset(p.x, p.y + sin(tt * 0.8f + i) * d * 0.012f), d * flowerR[i], sin(tt + i) * 25f + i * 20f, Color(0xFFFFF4F8), Color(0xFFFFD54F))
    }
    val heartAng = floatArrayOf(248f, 282f, 212f)
    for (i in 0 until 3) {
        val p = polar(c, r * 0.9f, heartAng[i])
        drawHeart(p, d * 0.03f * (1f + 0.18f * sin(tt * 2f + i)), SakuraHot)
    }
    val sparkAng = floatArrayOf(178f, 330f, 100f, 18f)
    for (i in 0 until 4) {
        val p = polar(c, r * 1.1f, sparkAng[i])
        drawSpark(p, d * 0.06f, Color.White, 0.5f + 0.5f * sin(tt * 2f + i * 1.7f))
    }
}

/** Dekorasi "Horor Tinta": jari tulang merayap di sisi kiri-atas dan hantu menjerit di kanan-atas. Gerak patah-patah ala gambar tangan. */
internal fun DrawScope.drawInkDeco(c: Offset, d: Float, t: Float) {
    val r = d / 2f
    val tick = floor(t * 48f)
    fun tw(i: Int): Float = sin(tick * 1.3f + i * 2.1f) * 7f
    drawCircle(InkBlack, r - d * 0.045f, c, style = Stroke(d * 0.09f))
    for (i in 0 until 8) {
        val ang = 195f + i * 13f
        val base = polar(c, r * 0.97f, ang)
        drawBoneFinger(base, ang, d * (0.26f + 0.05f * (i % 3)), d * 0.04f, 12f + tw(i) * 0.8f)
    }
    for (i in 0 until 3) {
        val ang = 335f + i * 14f
        drawBoneFinger(polar(c, r * 0.97f, ang), ang, d * 0.2f, d * 0.038f, -12f + tw(i + 9) * 0.8f)
    }
    drawInkGhost(polar(c, r * 1.02f, 312f), d * 0.46f, tw(20) * d * 0.004f)
}

/** Selembar petal/bunga yang melayang di layar penuh saat profil dibuka. */
internal fun DrawScope.drawPetal(c: Offset, r: Float, rot: Float) {
    drawFlower(c, r, rot, SakuraPink, Color(0xFFFFD54F))
}
