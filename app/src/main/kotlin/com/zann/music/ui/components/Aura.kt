package com.zann.music.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import com.zann.music.data.profile.ProfileFx
import com.zann.music.ui.screens.profile.fxColors

/**
 * Aura efek profil, gaya Discord: cahaya berwarna yang berdenyut dan berputar pelan di sekeliling avatar.
 * Warnanya diambil dari efek profil yang aktif. Tanpa efek, tidak ada yang digambar.
 * [strength] 1 = normal; nilai lebih kecil membuatnya lebih redup.
 */
@Composable
fun AuraGlow(fx: ProfileFx, modifier: Modifier = Modifier, strength: Float = 1f) {
    val colors = fxColors(fx)
    if (colors.isEmpty()) return
    val t = rememberInfiniteTransition(label = "aura")
    val pulse by t.animateFloat(
        0.72f, 1f,
        infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "auraPulse",
    )
    val spin by t.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(12000, easing = LinearEasing)),
        label = "auraSpin",
    )
    Box(modifier.drawBehind {
        val c = center
        val r = size.minDimension / 2f
        val k = pulse * strength
        // Lapisan utama: pusat berwarna pertama, lalu memudar ke warna kedua, dan hilang di tepi.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors[0].copy(alpha = 0.50f * k), colors[1 % colors.size].copy(alpha = 0.22f * k), Color.Transparent),
                center = c, radius = r,
            ),
            radius = r, center = c,
        )
        // Lapisan kedua yang berputar: menambah kilau warna ketiga/terakhir.
        rotate(spin, pivot = c) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.last().copy(alpha = 0.34f * k), Color.Transparent),
                    center = c + Offset(r * 0.45f, 0f), radius = r * 0.75f,
                ),
                radius = r, center = c,
            )
        }
    })
}

/**
 * Kabut aura di bagian atas beranda: membuat warna profil "tembus" ke beranda.
 * Digambar melewati batas item supaya tampak seperti cahaya yang menyebar dari tombol profil.
 */
@Composable
fun AuraWash(fx: ProfileFx, modifier: Modifier = Modifier, strength: Float = 1f) {
    val colors = fxColors(fx)
    if (colors.isEmpty()) return
    val t = rememberInfiniteTransition(label = "auraWash")
    val pulse by t.animateFloat(
        0.8f, 1f,
        infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "washPulse",
    )
    Box(modifier.drawBehind {
        val h = 340.dp.toPx()
        val k = pulse * strength
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    colors[0].copy(alpha = 0.20f * k),
                    colors[1 % colors.size].copy(alpha = 0.08f * k),
                    Color.Transparent,
                ),
                startY = 0f, endY = h,
            ),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, h),
        )
    })
}
