package com.zann.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.floor
import kotlin.math.sin

private const val COVER_SECONDS = 7f

/**
 * Sampul eksklusif "Horor Tinta": sampul hitam, mulut manga raksasa menyeringai turun dari atas lalu naik lagi,
 * kemudian tangan tulang merayap dari kiri-kanan dan hantu mengintip. Berulang tiap 7 detik, gerak patah-patah (10 fps).
 */
@Composable
fun InkCover(modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "inkCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween((COVER_SECONDS * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart), label = "inkCoverT",
    )
    Canvas(modifier) { drawInkCover(t, size.width, size.height) }
}

private fun DrawScope.drawInkCover(t: Float, w: Float, h: Float) {
    val sec = t * COVER_SECONDS
    val tick = floor(sec * 10f)
    drawRect(Color.Black, Offset.Zero, Size(w, h))

    // Seringai raksasa: turun cepat, bertahan sambil bergetar, lalu naik.
    val g = smooth01(sec / 0.5f) * (1f - smooth01((sec - 1.9f) / 0.5f))
    if (g > 0.01f) {
        val dy = -(1f - g) * h * 1.1f + sin(tick * 2.7f) * h * 0.008f
        translate(0f, dy) { drawGrin(w, h) }
    }

    // Tangan tulang merayap dari kiri dan kanan.
    val hands = smooth01((sec - 2.6f) / 0.7f) * (1f - smooth01((sec - 6.2f) / 0.6f))
    if (hands > 0.01f) {
        drawInkHand(Offset(-w * 0.02f - (1f - hands) * w * 0.3f, h * 0.72f), h * 0.95f, 90f, sin(tick * 1.9f) * 8f)
        drawInkHand(Offset(w * 1.02f + (1f - hands) * w * 0.3f, h * 0.42f), h * 1.0f, -90f, sin(tick * 2.2f + 1f) * 8f)
    }

    // Hantu mengintip dari bawah-kanan.
    val gh = smooth01((sec - 4.0f) / 0.4f) * (1f - smooth01((sec - 5.6f) / 0.4f))
    if (gh > 0.5f) drawInkGhost(Offset(w * 0.68f, h * 0.62f + (1f - gh) * h * 0.3f), h * 0.72f, sin(tick * 3f) * h * 0.01f)
}

private fun DrawScope.drawGrin(w: Float, h: Float) {
    // Kulit wajah (putih) memenuhi atas sampul.
    drawOval(InkBone, Offset(w * 0.02f, -h * 0.65f), Size(w * 0.96f, h * 1.15f))
    // Rongga mulut (hitam): bibir atas melengkung turun, bibir bawah lebih dalam.
    val mouth = Path().apply {
        moveTo(w * 0.15f, h * 0.30f)
        quadraticBezierTo(w * 0.5f, h * 0.55f, w * 0.85f, h * 0.30f)
        quadraticBezierTo(w * 0.5f, h * 0.95f, w * 0.15f, h * 0.30f)
        close()
    }
    drawPath(mouth, InkBlack)
    // Gigi atas dan bawah mengikuti lengkung bibir.
    val n = 11
    for (i in 0 until n) {
        val u = (i + 0.5f) / n
        val x = w * (0.2f + 0.6f * u)
        val tw = w * 0.6f / n * 0.9f
        val yTop = h * 0.30f + h * 0.5f * u * (1f - u) + h * 0.012f
        val tooth = h * (0.11f + 0.025f * ((i * 7) % 3))
        drawRect(InkBone, Offset(x - tw / 2f, yTop), Size(tw, tooth))
        drawRect(InkBlack, Offset(x - tw / 2f, yTop), Size(tw, tooth), style = Stroke(h * 0.006f))
        val yBot = h * 0.30f + h * 1.3f * u * (1f - u) - h * 0.012f
        val lower = h * (0.07f + 0.02f * ((i * 5) % 3))
        drawRect(InkBone, Offset(x - tw / 2f, yBot - lower), Size(tw, lower))
        drawRect(InkBlack, Offset(x - tw / 2f, yBot - lower), Size(tw, lower), style = Stroke(h * 0.006f))
    }
    // Bibir bawah dan air liur menetes.
    drawOval(InkBone, Offset(w * 0.2f, h * 0.60f), Size(w * 0.6f, h * 0.05f))
    for (k in 0 until 3) {
        val x = w * (0.46f + 0.06f * k)
        val len = h * (0.08f + 0.04f * k)
        drawLine(InkBone, Offset(x, h * 0.63f), Offset(x, h * 0.63f + len), h * 0.018f)
        drawCircle(InkBone, h * 0.022f, Offset(x, h * 0.63f + len))
    }
    // Garis kerut dan titik-titik bayangan di pipi.
    for (k in -2..2) {
        if (k == 0) continue
        drawLine(InkBlack, Offset(w * (0.5f + k * 0.16f), h * 0.02f), Offset(w * (0.5f + k * 0.17f), h * 0.2f), h * 0.008f)
    }
}
