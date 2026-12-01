package com.zann.music.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zann.music.data.profile.ProfileFx
import com.zann.music.ui.screens.profile.fxColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pusat-pusat partikel yang memancar keluar dari [center] (gaya cahaya Discord).
 * [t] 0..1 berulang; tiap partikel terbang dari radius [base] sejauh [reach], lalu memudar.
 */
private fun DrawScope.spill(colors: List<Color>, center: Offset, base: Float, reach: Float, t: Float, count: Int, k: Float) {
    for (i in 0 until count) {
        val p = (t + i / count.toFloat()) % 1f
        val ang = i * 137.5f * (PI.toFloat() / 180f)
        val d = base + reach * p
        val x = center.x + cos(ang) * d
        val y = center.y + sin(ang) * d
        val fadeIn = if (p < 0.12f) p / 0.12f else 1f
        val a = ((1f - p) * fadeIn * k).coerceIn(0f, 1f)
        drawCircle(
            colors[i % colors.size].copy(alpha = a),
            radius = (1.2f + 2.4f * (1f - p)) * density,
            center = Offset(x, y),
        )
    }
}

/**
 * Cincin animasi di sekeliling foto profil: cincin warna yang berputar, kilau berlawanan arah,
 * dan partikel yang memancar keluar lalu memudar. Hanya digambar kalau efek profil aktif.
 * [avatar] ukuran foto profil; cincin digambar sedikit di luarnya dan boleh melewati batas kotak.
 */
@Composable
fun AvatarRing(fx: ProfileFx, avatar: Dp, modifier: Modifier = Modifier) {
    val colors = fxColors(fx)
    if (colors.isEmpty()) return
    val t = rememberInfiniteTransition(label = "ringFx")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "ringP")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "ringSpin")
    val breathe by t.animateFloat(
        0.8f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "ringBreathe",
    )
    Canvas(modifier) {
        val c = center
        val r = avatar.toPx() / 2f + 5.dp.toPx()
        spill(colors, c, r, avatar.toPx() * 0.6f, p, 24, 0.95f * breathe)
        rotate(spin, c) {
            drawCircle(
                Brush.sweepGradient(colors + colors.first(), c),
                radius = r, center = c, style = Stroke(3.dp.toPx()),
            )
        }
        // Dua kilau berlawanan arah yang berputar lebih cepat di atas cincin.
        val r2 = r + 1.5.dp.toPx()
        rotate(-spin * 1.6f, c) {
            for (k in 0 until 2) {
                drawArc(
                    color = Color.White.copy(alpha = 0.9f),
                    startAngle = k * 180f, sweepAngle = 60f, useCenter = false,
                    topLeft = Offset(c.x - r2, c.y - r2), size = Size(r2 * 2, r2 * 2),
                    style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}

/**
 * Wadah foto profil: cincin efek digambar di luar foto, [content] (foto) di tengah.
 */
@Composable
fun AvatarFx(fx: ProfileFx, avatar: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.size(avatar), contentAlignment = Alignment.Center) {
        AvatarRing(fx, avatar, Modifier.requiredSize(avatar * 2.4f))
        content()
    }
}

/**
 * Aura efek profil di sekeliling avatar: cahaya berwarna yang berdenyut dan berputar pelan.
 * Tanpa efek, tidak ada yang digambar. [strength] 1 = normal; nilai lebih kecil membuatnya lebih redup.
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
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors[0].copy(alpha = 0.50f * k), colors[1 % colors.size].copy(alpha = 0.22f * k), Color.Transparent),
                center = c, radius = r,
            ),
            radius = r, center = c,
        )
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
 * Aura efek profil yang memancar ke beranda: kabut warna dari pojok kanan atas (tempat tombol profil),
 * ditambah partikel yang terbang keluar. Digambar melewati batas item supaya tampak menyebar ke latar.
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
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "washP")
    Box(modifier.drawBehind {
        val h = 340.dp.toPx()
        val k = pulse * strength
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    colors[0].copy(alpha = 0.16f * k),
                    colors[1 % colors.size].copy(alpha = 0.07f * k),
                    Color.Transparent,
                ),
                startY = 0f, endY = h,
            ),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, h),
        )
        // Pusat cahaya: tombol profil di pojok kanan atas beranda.
        val origin = Offset(size.width - 40.dp.toPx(), 60.dp.toPx())
        val reachR = 300.dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors[0].copy(alpha = 0.45f * k), colors[1 % colors.size].copy(alpha = 0.16f * k), Color.Transparent),
                center = origin, radius = reachR,
            ),
            radius = reachR, center = origin,
        )
        spill(colors, origin, 26.dp.toPx(), 240.dp.toPx(), p, 30, 0.8f * k)
    })
}
