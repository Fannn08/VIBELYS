package com.zann.music.feature.vsocial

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.zann.music.data.profile.ProfileFx
import com.zann.music.ui.components.fxColors
import kotlin.math.floor

/**
 * Efek sampul di tepi: cahaya berwarna di sisi ATAS, BAWAH, dan KANAN sampul, dengan partikel yang
 * berkilau dan bergerak di sepanjang tepi itu. Tidak menutupi tengah sampul, dan tidak menangkap sentuhan.
 */
@Composable
internal fun VsCoverEdgeFx(fx: ProfileFx, modifier: Modifier = Modifier) {
    val colors = fxColors(fx)
    if (colors.isEmpty()) return
    val t by rememberInfiniteTransition(label = "coverEdge").animateFloat(
        0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "coverEdgeT",
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val c0 = colors[0]
        val c1 = colors[1 % colors.size]
        val c2 = colors[2 % colors.size]
        val bandH = h * 0.16f
        val bandW = w * 0.14f
        // Cahaya tepi atas, bawah, kiri, dan kanan.
        drawRect(Brush.verticalGradient(listOf(c0.copy(alpha = 0.6f), Color.Transparent), startY = 0f, endY = bandH), Offset.Zero, Size(w, bandH))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, c1.copy(alpha = 0.6f)), startY = h - bandH, endY = h), Offset(0f, h - bandH), Size(w, bandH))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c2.copy(alpha = 0.6f)), startX = w - bandW, endX = w), Offset(w - bandW, 0f), Size(bandW, h))
        drawRect(Brush.horizontalGradient(listOf(c1.copy(alpha = 0.6f), Color.Transparent), startX = 0f, endX = bandW), Offset.Zero, Size(bandW, h))
        // Garis terang di tiap tepi, seperti pinggiran bercahaya.
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c0, Color.Transparent)), Offset(0f, 0f), Size(w, h * 0.012f))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c1, Color.Transparent)), Offset(0f, h - h * 0.012f), Size(w, h * 0.012f))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, c2, Color.Transparent)), Offset(w - w * 0.012f, 0f), Size(w * 0.012f, h))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, c1, Color.Transparent)), Offset.Zero, Size(w * 0.012f, h))
        // Partikel berkilau yang berjalan di sepanjang tiap tepi. Gerak 1 putaran, mulus.
        for (i in 0 until 28) {
            val side = i % 4
            val p = fract(fract(i * 0.618f) + t)
            val pos = when (side) {
                0 -> Offset(w * p, bandH * fract(i * 0.37f))
                1 -> Offset(w * (1f - p), h - bandH * fract(i * 0.37f))
                2 -> Offset(w - bandW * fract(i * 0.37f), h * p)
                else -> Offset(bandW * fract(i * 0.37f), h * (1f - p))
            }
            val col = colors[i % colors.size]
            val twinkle = 0.5f + 0.5f * fract(i * 0.29f + t)
            drawCircle(Color.White.copy(alpha = 0.85f * twinkle), radius = w * 0.008f, center = pos)
            drawCircle(col.copy(alpha = 0.5f * twinkle), radius = w * 0.025f, center = pos)
        }
    }
}

private fun fract(x: Float): Float = x - floor(x)
