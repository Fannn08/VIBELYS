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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.ProfileCover
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * Bingkai/sampul eksklusif "tembus" ke Beranda: lapisan tipis di atas isi layar, tidak menangkap sentuhan.
 * - Sakura Bloom (bingkai) dan Sakura Mekar (sampul): hujan sakura, hati melayang naik, semburat pink.
 * - Rose Gold: kilau emas berkedip pelan.
 */
@Composable
fun FrameWash(frame: AvatarFrame, cover: ProfileCover, modifier: Modifier = Modifier, strength: Float = 1f) {
    val kind = frame
    val sakuraCover = frame == AvatarFrame.NONE && cover == ProfileCover.SAKURA
    // Hanya sakura dan rose gold yang tembus ke beranda; efek lain tampil di profil saja.
    if (kind != AvatarFrame.NONE && kind != AvatarFrame.SAKURA_BLOOM && kind != AvatarFrame.ROSEGOLD) return
    if (kind == AvatarFrame.NONE && !sakuraCover) return
    val secs = if (kind == AvatarFrame.SAKURA_BLOOM || sakuraCover) 12f else 10f
    val t by rememberInfiniteTransition(label = "frameWash").animateFloat(
        0f, 1f, infiniteRepeatable(tween((secs * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart), label = "frameWashT",
    )
    Canvas(modifier.alpha(strength.coerceIn(0f, 1f))) {
        when {
            kind == AvatarFrame.SAKURA_BLOOM || sakuraCover -> drawSakuraWash(t, size.width, size.height)
            else -> drawGoldWash(t, size.width, size.height)
        }
    }
}

private class WashFeather(val x: Float, val y: Float, val r: Float, val sp: Int, val ph: Float)

private val washFeathers: List<WashFeather> = Random(31).let { rnd ->
    List(12) { WashFeather(rnd.nextFloat(), rnd.nextFloat(), 0.012f + rnd.nextFloat() * 0.016f, 1 + rnd.nextInt(2), rnd.nextFloat() * 6.28f) }
}

private fun DrawScope.drawSakuraWash(t: Float, w: Float, h: Float) {
    val twoPi = 2f * PI.toFloat()
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFF8FBF).copy(alpha = 0.14f), Color.Transparent), endY = h * 0.5f))
    for (p in washFeathers) {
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
