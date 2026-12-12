package com.zann.music.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gambar dekorasi avatar (bunga, gelembung, hati, kilau) bergaya 3D mengkilap seperti dekorasi avatar Discord:
 * gradien volume, pantulan cahaya, dan pendar lembut. Semua digambar dengan kode, bukan gambar jadi.
 */

internal val InkBlack = Color(0xFF050505)
private val SakuraPink = Color(0xFFFFB7D5)
private val SakuraHot = Color(0xFFFF6FA8)
private val SakuraDeep = Color(0xFF3A0820)

private fun toLight(c: Color, f: Float): Color = lerp(c, Color.White, f)
private fun toDark(c: Color, f: Float): Color = lerp(c, SakuraDeep, f)

internal fun polar(c: Offset, rad: Float, deg: Float): Offset {
    val a = Math.toRadians(deg.toDouble())
    return Offset(c.x + (cos(a) * rad).toFloat(), c.y + (sin(a) * rad).toFloat())
}

internal fun smooth01(x: Float): Float {
    val v = x.coerceIn(0f, 1f)
    return v * v * (3f - 2f * v)
}

/** Satu kelopak sakura (ujung bertakik) dengan pangkal di [c], menghadap ke atas. */
private fun petalPath(c: Offset, len: Float, w: Float): Path = Path().apply {
    moveTo(c.x, c.y)
    cubicTo(c.x - w * 0.55f, c.y - len * 0.25f, c.x - w * 0.62f, c.y - len * 0.92f, c.x - w * 0.18f, c.y - len)
    cubicTo(c.x - w * 0.08f, c.y - len * 0.86f, c.x + w * 0.08f, c.y - len * 0.86f, c.x + w * 0.18f, c.y - len)
    cubicTo(c.x + w * 0.62f, c.y - len * 0.92f, c.x + w * 0.55f, c.y - len * 0.25f, c.x, c.y)
    close()
}

internal fun DrawScope.drawFlower(c: Offset, r: Float, rot: Float, petal: Color, core: Color) {
    val pw = r * 0.8f
    val light = toLight(petal, 0.6f)
    val deep = toDark(petal, 0.2f)
    // pendar lembut di belakang bunga
    drawCircle(Brush.radialGradient(listOf(SakuraHot.copy(alpha = 0.38f), Color.Transparent), center = c, radius = r * 1.6f), r * 1.6f, c)
    for (k in 0 until 5) {
        rotate(rot + k * 72f, c) {
            val path = petalPath(c, r, pw)
            drawPath(path, Brush.radialGradient(0f to deep, 0.5f to petal, 1f to light, center = c, radius = r))
            drawPath(path, Color.White.copy(alpha = 0.4f), style = Stroke(r * 0.028f))
            drawLine(deep.copy(alpha = 0.6f), Offset(c.x, c.y - r * 0.14f), Offset(c.x, c.y - r * 0.6f), r * 0.03f)
            drawOval(Color.White.copy(alpha = 0.5f), Offset(c.x - pw * 0.2f, c.y - r * 0.9f), Size(pw * 0.2f, r * 0.3f))
        }
    }
    val cc = Offset(c.x - r * 0.04f, c.y - r * 0.04f)
    drawCircle(Brush.radialGradient(listOf(toLight(core, 0.55f), core, toDark(core, 0.35f)), center = cc, radius = r * 0.24f), r * 0.2f, c)
    for (k in 0 until 5) drawCircle(core.copy(alpha = 0.95f), r * 0.035f, polar(c, r * 0.31f, k * 72f + 18f))
}

internal fun DrawScope.drawSpark(c: Offset, r: Float, color: Color, alpha: Float) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.01f) return
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.5f * a), Color.Transparent), center = c, radius = r * 1.1f), r * 1.1f, c)
    val p = Path().apply {
        moveTo(c.x, c.y - r); lineTo(c.x + r * 0.16f, c.y - r * 0.16f); lineTo(c.x + r, c.y)
        lineTo(c.x + r * 0.16f, c.y + r * 0.16f); lineTo(c.x, c.y + r); lineTo(c.x - r * 0.16f, c.y + r * 0.16f)
        lineTo(c.x - r, c.y); lineTo(c.x - r * 0.16f, c.y - r * 0.16f); close()
    }
    drawPath(p, color.copy(alpha = a))
    rotate(45f, c) { scale(0.55f, 0.55f, c) { drawPath(p, color.copy(alpha = a * 0.7f)) } }
}

private fun heartPath(c: Offset, s: Float): Path = Path().apply {
    moveTo(c.x, c.y + s * 0.9f)
    cubicTo(c.x - s * 1.4f, c.y + s * 0.1f, c.x - s * 0.8f, c.y - s * 0.95f, c.x, c.y - s * 0.35f)
    cubicTo(c.x + s * 0.8f, c.y - s * 0.95f, c.x + s * 1.4f, c.y + s * 0.1f, c.x, c.y + s * 0.9f)
    close()
}

/** Hati 3D mengkilap: pendar, gradien volume, tepi terang, dan pantulan cahaya di kiri atas. */
internal fun DrawScope.drawHeart(c: Offset, s: Float, color: Color) {
    val body = color.copy(alpha = 1f)
    val path = heartPath(c, s)
    drawCircle(Brush.radialGradient(listOf(body.copy(alpha = 0.4f), Color.Transparent), center = c, radius = s * 2.2f), s * 2.2f, c)
    drawPath(
        path,
        Brush.linearGradient(
            listOf(toLight(body, 0.5f), body, toDark(body, 0.35f)),
            start = Offset(c.x - s, c.y - s), end = Offset(c.x + s, c.y + s),
        ),
        alpha = color.alpha,
    )
    drawPath(path, Color.White.copy(alpha = 0.55f), style = Stroke(s * 0.07f))
    rotate(-28f, Offset(c.x - s * 0.55f, c.y - s * 0.5f)) {
        drawOval(Color.White.copy(alpha = 0.8f), Offset(c.x - s * 0.8f, c.y - s * 0.62f), Size(s * 0.5f, s * 0.26f))
    }
    drawCircle(Color.White.copy(alpha = 0.7f), s * 0.07f, Offset(c.x + s * 0.5f, c.y + s * 0.18f))
}

/** Gelembung kaca bening: tepi terang, isi pink tipis, dua pantulan cahaya. */
internal fun DrawScope.drawBubble(c: Offset, r: Float, tint: Color) {
    drawCircle(
        Brush.radialGradient(0f to Color.Transparent, 0.7f to tint.copy(alpha = 0.14f), 1f to tint.copy(alpha = 0.5f), center = c, radius = r),
        r, c,
    )
    drawCircle(Color.White.copy(alpha = 0.7f), r, c, style = Stroke(r * 0.1f))
    drawOval(Color.White.copy(alpha = 0.9f), Offset(c.x - r * 0.62f, c.y - r * 0.62f), Size(r * 0.42f, r * 0.24f))
    drawCircle(Color.White.copy(alpha = 0.6f), r * 0.09f, Offset(c.x + r * 0.45f, c.y + r * 0.5f))
}

/** Dekorasi "Sakura Bloom" ala Discord: pendar pink, cincin mengkilap, bunga 3D, hati 3D, gelembung kaca, kilau. [t] 0..1 berulang mulus. */
internal fun DrawScope.drawSakuraDeco(c: Offset, d: Float, t: Float) {
    val r = d / 2f
    val tt = t * (2f * PI.toFloat())
    val pulse = 0.75f + 0.25f * sin(tt)

    // Pendar pink berdenyut di luar cincin.
    drawCircle(
        Brush.radialGradient(0.62f to Color.Transparent, 0.74f to SakuraHot.copy(alpha = 0.5f * pulse), 1f to Color.Transparent, center = c, radius = r * 1.4f),
        r * 1.4f, c,
    )
    // Semburat pink di dalam tepi foto.
    drawCircle(
        Brush.radialGradient(listOf(Color.Transparent, SakuraHot.copy(alpha = 0.42f)), center = c, radius = r - d * 0.06f),
        r - d * 0.06f, c,
    )
    // Cincin pink mengkilap: gradien berputar pelan + tepi terang + bayangan dalam + pantulan cahaya diam di kiri atas.
    val ringR = r - d * 0.035f
    rotate(t * 360f, c) {
        drawCircle(
            Brush.sweepGradient(
                0.00f to Color(0xFFFFE3F0), 0.25f to SakuraHot, 0.50f to Color(0xFFFFC2DC), 0.75f to Color(0xFFE8458F), 1.00f to Color(0xFFFFE3F0),
                center = c,
            ),
            ringR, c, style = Stroke(d * 0.07f),
        )
    }
    drawCircle(Color.White.copy(alpha = 0.55f), r - d * 0.008f, c, style = Stroke(d * 0.012f))
    drawCircle(SakuraDeep.copy(alpha = 0.4f), r - d * 0.068f, c, style = Stroke(d * 0.014f))
    drawArc(
        Color.White.copy(alpha = 0.8f), startAngle = 200f, sweepAngle = 55f, useCenter = false,
        topLeft = Offset(c.x - ringR, c.y - ringR), size = Size(ringR * 2f, ringR * 2f),
        style = Stroke(d * 0.016f, cap = StrokeCap.Round),
    )

    // Gelembung kaca di kiri atas.
    val bubbleAng = floatArrayOf(205f, 232f, 258f, 292f, 322f)
    val bubbleR = floatArrayOf(0.07f, 0.1f, 0.075f, 0.11f, 0.065f)
    for (i in 0 until 5) {
        val p = polar(c, r * 1.02f, bubbleAng[i])
        drawBubble(Offset(p.x, p.y + sin(tt + i) * d * 0.018f), d * bubbleR[i], SakuraPink)
    }
    // Hati 3D mengkilap menumpuk di kiri bawah.
    val heartAng = floatArrayOf(140f, 116f, 164f)
    val heartSize = floatArrayOf(0.085f, 0.06f, 0.045f)
    for (i in 0 until 3) {
        val p = polar(c, r * (1.0f + 0.03f * i), heartAng[i])
        drawHeart(
            Offset(p.x, p.y + sin(tt + i * 2.1f) * d * 0.014f),
            d * heartSize[i] * (1f + 0.1f * sin(tt * 2f + i)),
            if (i == 1) SakuraPink else SakuraHot,
        )
    }
    // Bunga sakura 3D di kanan atas dan kiri atas.
    val flowerAng = floatArrayOf(300f, 332f, 268f, 196f, 224f)
    val flowerR = floatArrayOf(0.14f, 0.1f, 0.09f, 0.1f, 0.07f)
    for (i in 0 until 5) {
        val p = polar(c, r * 1.02f, flowerAng[i])
        drawFlower(
            Offset(p.x, p.y + sin(tt + i) * d * 0.015f), d * flowerR[i],
            sin(tt + i) * 20f + i * 24f, Color(0xFFFFC9DF), Color(0xFFFFD54F),
        )
    }
    // Tiga kelopak kecil mengorbit foto.
    for (k in 0 until 3) {
        val ang = t * 360f + k * 120f
        drawPetal(polar(c, r * 1.14f, ang), d * 0.045f, ang * 2f + k * 40f)
    }
    // Kilau berkedip.
    val sparkAng = floatArrayOf(178f, 330f, 100f, 18f, 250f, 60f)
    for (i in 0 until 6) {
        val a = sin(tt * 2f + i * 1.7f).coerceAtLeast(0f)
        drawSpark(polar(c, r * 1.14f, sparkAng[i]), d * 0.07f, Color.White, a * a * 1.4f)
    }
}

/** Selembar kelopak sakura 3D yang berputar melayang (dipakai hujan sakura layar penuh). */
internal fun DrawScope.drawPetal(c: Offset, r: Float, rot: Float) {
    val flip = abs(cos(Math.toRadians((rot * 1.3f).toDouble())).toFloat())
    rotate(rot, c) {
        scale(0.35f + 0.65f * flip, 1f, c) {
            val path = petalPath(Offset(c.x, c.y + r * 0.5f), r, r * 0.8f)
            drawPath(path, Brush.linearGradient(listOf(Color.White, SakuraPink, SakuraHot), start = Offset(c.x, c.y - r * 0.5f), end = Offset(c.x, c.y + r * 0.5f)))
            drawPath(path, Color.White.copy(alpha = 0.45f), style = Stroke(r * 0.05f))
        }
    }
}
