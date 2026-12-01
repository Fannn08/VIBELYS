package com.zann.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.zann.music.data.profile.AvatarFrame
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Animasi layar penuh yang diputar SEKALI saat halaman profil dibuka (seperti efek profil Discord):
 * halaman diredupkan, lalu gambar menyapu layar dan memudar. Tidak menangkap sentuhan.
 */
@Composable
fun ProfileOpenFx(frame: AvatarFrame, modifier: Modifier = Modifier) {
    if (frame == AvatarFrame.NONE) return
    val ms = when (frame) { AvatarFrame.INK_HORROR -> 5200; AvatarFrame.SAKURA_BLOOM -> 4400; else -> 2600 }
    val p = remember(frame) { Animatable(0f) }
    var done by remember(frame) { mutableStateOf(false) }
    LaunchedEffect(frame) {
        p.snapTo(0f)
        p.animateTo(1f, tween(ms, easing = LinearEasing))
        done = true
    }
    if (done) return
    Canvas(modifier) {
        when (frame) {
            AvatarFrame.INK_HORROR -> drawInkOpen(p.value, size, ms / 1000f)
            AvatarFrame.SAKURA_BLOOM -> drawSakuraOpen(p.value, size)
            AvatarFrame.ROSEGOLD -> drawGoldOpen(p.value, size)
            else -> {}
        }
    }
}

private fun envelope(p: Float, fadeIn: Float, fadeOutStart: Float): Float =
    smooth01(p / fadeIn) * (1f - smooth01((p - fadeOutStart) / (1f - fadeOutStart)))

// x, y (pecahan layar), ukuran (pecahan lebar), sudut, arah masuk (1 kanan, -1 kiri, 2 atas, 3 bawah), jeda
private val inkHands = arrayOf(
    floatArrayOf(0.80f, 0.18f, 0.60f, -100f, 1f, 0.00f),
    floatArrayOf(0.86f, 0.46f, 0.66f, -80f, 1f, 0.08f),
    floatArrayOf(0.78f, 0.74f, 0.60f, -110f, 1f, 0.16f),
    floatArrayOf(0.20f, 0.30f, 0.60f, 100f, -1f, 0.12f),
    floatArrayOf(0.14f, 0.58f, 0.66f, 80f, -1f, 0.20f),
    floatArrayOf(0.28f, 0.86f, 0.56f, 95f, -1f, 0.28f),
    floatArrayOf(0.52f, 0.10f, 0.50f, 175f, 2f, 0.05f),
    floatArrayOf(0.50f, 0.96f, 0.56f, 5f, 3f, 0.22f),
)

private fun DrawScope.drawInkOpen(p: Float, size: Size, seconds: Float) {
    val w = size.width
    val h = size.height
    val env = envelope(p, 0.10f, 0.86f)
    drawRect(InkBlack.copy(alpha = 0.64f * env))
    val tick = floor(p * seconds * 10f)
    for (i in inkHands.indices) {
        val hd = inkHands[i]
        var q = smooth01((p - hd[5]) / 0.25f)
        q *= 1f - smooth01((p - 0.78f) / 0.16f)
        if (q <= 0.01f) continue
        var x = hd[0] * w
        var y = hd[1] * h
        when (hd[4].toInt()) {
            1 -> x += (1f - q) * w * 0.7f
            -1 -> x -= (1f - q) * w * 0.7f
            2 -> y -= (1f - q) * h * 0.5f
            else -> y += (1f - q) * h * 0.5f
        }
        drawInkHand(Offset(x, y), w * hd[2], hd[3], sin(tick * 1.9f + i) * 8f)
    }
    val fa = smooth01((p - 0.30f) / 0.08f) * (1f - smooth01((p - 0.62f) / 0.10f))
    if (fa > 0.5f) {
        val pulse = 0.92f + 0.08f * sin(tick * 2.3f)
        drawInkGhost(Offset(w * 0.5f, h * 0.46f), w * 0.95f * pulse, sin(tick * 3.1f) * w * 0.01f)
    }
}

private class Petal(val x: Float, val y: Float, val r: Float, val speed: Float, val phase: Float)

private val petals: List<Petal> = Random(11).let { rnd ->
    List(34) { Petal(rnd.nextFloat(), rnd.nextFloat(), 0.018f + rnd.nextFloat() * 0.03f, 0.6f + rnd.nextFloat() * 0.8f, rnd.nextFloat() * 6.28f) }
}

private fun DrawScope.drawSakuraOpen(p: Float, size: Size) {
    val w = size.width
    val h = size.height
    val env = envelope(p, 0.12f, 0.80f)
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFF8FBF).copy(alpha = 0.22f * env), Color.Transparent)))
    val twoPi = 2f * PI.toFloat()
    for (pt in petals) {
        val x = w * (pt.x + 0.45f - p * 1.2f * pt.speed)
        val y = h * (pt.y - 0.25f + p * 0.95f * pt.speed) + sin(p * 9f + pt.phase) * w * 0.03f
        if (x < -w * 0.1f || y > h * 1.1f) continue
        drawPetal(Offset(x, y), w * pt.r, p * 360f * pt.speed + pt.phase * 20f)
    }
    for (i in 0 until 7) {
        val bx = w * (0.1f + 0.13f * i)
        val by = h * (1.05f - ((p * 0.9f + i * 0.17f) % 1f) * 1.2f)
        drawBubble(Offset(bx + sin(p * twoPi * 2f + i) * w * 0.02f, by), w * (0.025f + 0.01f * (i % 3)), Color(0xFFFFB7D5))
    }
    for (i in 0 until 6) {
        drawSpark(Offset(w * (0.15f + 0.15f * i), h * (0.2f + 0.11f * ((i * 3) % 6))), w * 0.03f, Color.White, env * (0.5f + 0.5f * sin(p * 30f + i)))
    }
}

private fun DrawScope.drawGoldOpen(p: Float, size: Size) {
    val w = size.width
    val h = size.height
    val env = envelope(p, 0.15f, 0.7f)
    val x = -w * 0.3f + p * w * 1.8f
    drawRect(
        Brush.linearGradient(
            listOf(Color.Transparent, Color(0xFFF2CBB0).copy(alpha = 0.34f * env), Color.Transparent),
            start = Offset(x - w * 0.25f, 0f), end = Offset(x + w * 0.25f, h * 0.45f),
        ),
    )
    for (i in 0 until 12) {
        val sx = w * (0.1f + 0.075f * i)
        val sy = h * (0.12f + 0.07f * ((i * 5) % 11))
        drawSpark(Offset(sx, sy), w * 0.025f, Color(0xFFF8EBDA), env * (0.5f + 0.5f * sin(p * 26f + i * 1.3f)))
    }
}
