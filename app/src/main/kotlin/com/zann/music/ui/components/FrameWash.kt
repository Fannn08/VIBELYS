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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.ProfileCover
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * Bingkai/sampul eksklusif "tembus" ke Beranda: lapisan tipis di atas isi layar, tidak menangkap sentuhan.
 * - Horor Tinta: pinggir layar menggelap, tangan tulang merayap dari kiri/kanan, hantu mengintip dari bawah.
 * - Sakura Bloom: hujan sakura, hati melayang naik, semburat pink.
 * - Rose Gold: kilau emas berkedip pelan.
 */
@Composable
fun FrameWash(frame: AvatarFrame, cover: ProfileCover, modifier: Modifier = Modifier, strength: Float = 1f) {
    val kind = when {
        frame != AvatarFrame.NONE -> frame
        cover == ProfileCover.INK_GRIN -> AvatarFrame.INK_HORROR
        else -> AvatarFrame.NONE
    }
    if (kind == AvatarFrame.NONE) return
    val secs = if (kind == AvatarFrame.SAKURA_BLOOM) 12f else 10f
    val t by rememberInfiniteTransition(label = "frameWash").animateFloat(
        0f, 1f, infiniteRepeatable(tween((secs * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart), label = "frameWashT",
    )
    Canvas(modifier.alpha(strength.coerceIn(0f, 1f))) {
        when (kind) {
            AvatarFrame.INK_HORROR -> drawInkWash(t * secs, size.width, size.height)
            AvatarFrame.SAKURA_BLOOM -> drawSakuraWash(t, size.width, size.height)
            else -> drawGoldWash(t, size.width, size.height)
        }
    }
}

private fun DrawScope.drawInkWash(sec: Float, w: Float, h: Float) {
    val tick = floor(sec * 10f)
    drawRect(
        Brush.radialGradient(
            0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.5f),
            center = Offset(w / 2f, h / 2f), radius = max(w, h) * 0.75f,
        ),
    )
    val l = smooth01((sec - 1.5f) / 0.8f) * (1f - smooth01((sec - 3.4f) / 0.6f))
    if (l > 0.01f) drawInkHand(Offset(-w * 0.05f - (1f - l) * w * 0.35f, h * 0.62f), w * 0.55f, 90f, sin(tick * 1.9f) * 8f)
    val r = smooth01((sec - 5.0f) / 0.8f) * (1f - smooth01((sec - 7.0f) / 0.6f))
    if (r > 0.01f) drawInkHand(Offset(w * 1.05f + (1f - r) * w * 0.35f, h * 0.34f), w * 0.55f, -90f, sin(tick * 2.2f + 1f) * 8f)
    val g = smooth01((sec - 8.0f) / 0.3f) * (1f - smooth01((sec - 9.2f) / 0.3f))
    if (g > 0.5f) drawInkGhost(Offset(w * 0.8f, h * 0.93f + (1f - g) * h * 0.1f), w * 0.34f, sin(tick * 3f) * w * 0.004f)
}

private class WashPetal(val x: Float, val y: Float, val r: Float, val sp: Int, val ph: Float)

private val washPetals: List<WashPetal> = Random(23).let { rnd ->
    List(22) { WashPetal(rnd.nextFloat(), rnd.nextFloat(), 0.014f + rnd.nextFloat() * 0.02f, 1 + rnd.nextInt(3), rnd.nextFloat() * 6.28f) }
}

private fun DrawScope.drawSakuraWash(t: Float, w: Float, h: Float) {
    val twoPi = 2f * PI.toFloat()
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFF8FBF).copy(alpha = 0.14f), Color.Transparent), endY = h * 0.5f))
    for (p in washPetals) {
        val y = ((p.y + t * p.sp) % 1f) * h * 1.1f - h * 0.05f
        val x = p.x * w + sin(t * twoPi * p.sp + p.ph) * w * 0.05f
        drawPetal(Offset(x, y), w * p.r, t * 360f * p.sp + p.ph * 20f)
    }
    for (i in 0 until 7) {
        val y = h * (1.05f - ((t + i / 7f) % 1f) * 1.1f)
        val x = w * (0.08f + 0.14f * i) + sin(t * twoPi * 2f + i) * w * 0.02f
        drawHeart(Offset(x, y), w * 0.025f, Color(0xFFFF6FA8).copy(alpha = 0.8f))
    }
}

private val goldSparks: List<FloatArray> = Random(5).let { rnd ->
    List(10) { floatArrayOf(rnd.nextFloat(), rnd.nextFloat(), rnd.nextFloat() * 6.28f, 1f + rnd.nextInt(3)) }
}

private fun DrawScope.drawGoldWash(t: Float, w: Float, h: Float) {
    val twoPi = 2f * PI.toFloat()
    for (s in goldSparks) {
        val a = 0.5f + 0.5f * sin(t * twoPi * s[3] + s[2])
        drawSpark(Offset(s[0] * w, s[1] * h), w * 0.022f, Color(0xFFF8EBDA), a * a)
    }
}
