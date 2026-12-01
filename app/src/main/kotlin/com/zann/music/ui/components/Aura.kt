package com.zann.music.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zann.music.data.profile.ProfileFx
import com.zann.music.ui.screens.profile.fxColors

/**
 * Dekorasi foto profil gaya Discord: cahaya berdenyut, busur warna yang berputar, partikel yang MENGORBIT foto
 * dengan jarak bergelombang, dan partikel yang memancar keluar lalu hanyut sesuai karakter efek
 * (kelopak jatuh, bara naik, bintang berkelip, dll). Hanya digambar kalau efek aktif.
 * [avatar] ukuran foto profil; digambar sedikit di luarnya dan boleh melewati batas kotak.
 */
@Composable
fun AvatarRing(fx: ProfileFx, avatar: Dp, modifier: Modifier = Modifier) {
    val colors = fxColors(fx)
    if (colors.isEmpty()) return
    val time = rememberFxTime("ringFx")
    val breathe by rememberInfiniteTransition(label = "ringBreath").animateFloat(
        0.7f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "ringBreathV",
    )
    Canvas(modifier) {
        val t = time.value
        val c = center
        val r = avatar.toPx() / 2f + 4.dp.toPx()
        // Cahaya lembut di belakang foto.
        drawCircle(
            Brush.radialGradient(
                listOf(Color.Transparent, colors[0].copy(alpha = 0.42f * breathe), colors[1 % colors.size].copy(alpha = 0.18f * breathe), Color.Transparent),
                c, r * 1.55f,
            ),
            radius = r * 1.55f, center = c,
        )
        // Partikel yang memancar keluar dan hanyut.
        drawFxBurst(fx, colors, t, c, r, avatar.toPx() * 0.62f, 22, alphaK = 0.95f * breathe)
        // Busur warna berputar (tipis, terputus-putus) menggantikan cincin penuh yang membosankan.
        rotate(t * 360f * 5f, c) {
            for (k in 0 until 3) {
                drawArc(
                    Brush.sweepGradient(listOf(colors[k % colors.size].copy(alpha = 0f), colors[k % colors.size], colors[(k + 1) % colors.size].copy(alpha = 0f)), c),
                    startAngle = k * 120f, sweepAngle = 85f, useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2),
                    style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        // Cincin tipis penuh yang berdenyut.
        drawCircle(colors[0].copy(alpha = 0.35f * breathe), radius = r, center = c, style = Stroke(1.2.dp.toPx()))
        // Partikel mengorbit.
        drawFxOrbit(fx, colors, t, c, r + 3.dp.toPx(), 9, alphaK = breathe)
    }
}

/** Wadah foto profil: dekorasi efek digambar di luar foto, [content] (foto) di tengah. */
@Composable
fun AvatarFx(fx: ProfileFx, avatar: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.size(avatar), contentAlignment = Alignment.Center) {
        AvatarRing(fx, avatar, Modifier.requiredSize(avatar * 2.4f))
        content()
    }
}

/** Aura efek profil di sekeliling avatar: cahaya berwarna yang berdenyut dan berputar pelan. */
@Composable
fun AuraGlow(fx: ProfileFx, modifier: Modifier = Modifier, strength: Float = 1f) {
    val colors = fxColors(fx)
    if (colors.isEmpty()) return
    val t = rememberInfiniteTransition(label = "aura")
    val pulse by t.animateFloat(
        0.72f, 1f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "auraPulse",
    )
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "auraSpin")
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
 * Hamparan efek profil memenuhi seluruh area (profil, beranda): ledakan pembuka dari [originRightDp]/[originTopDp]
 * (posisi foto profil dihitung dari pojok kanan atas; kosongkan untuk tanpa titik pancar), lalu partikel terus
 * berjalan melintasi layar. Tidak menangkap sentuhan.
 */
@Composable
fun FxField(
    fx: ProfileFx,
    modifier: Modifier = Modifier,
    strength: Float = 1f,
    intro: Boolean = true,
    originLeftDp: Float? = null,
    originRightDp: Float? = null,
    originTopDp: Float = 0f,
) {
    val colors = fxColors(fx)
    if (colors.isEmpty()) return
    val time = rememberFxTime("fxField")
    val boostAnim = remember(fx) { Animatable(if (intro) 1f else 0f) }
    LaunchedEffect(fx, intro) {
        if (intro) {
            boostAnim.snapTo(1f)
            boostAnim.animateTo(0f, tween(3200, delayMillis = 400, easing = LinearEasing))
        }
    }
    Canvas(modifier.fillMaxSize()) {
        val t = time.value
        val boost = 1f + 2.2f * boostAnim.value
        drawFxField(fx, colors, t, size.width, size.height, boost, alphaK = strength)
        val ox = when {
            originRightDp != null -> size.width - originRightDp.dp.toPx()
            originLeftDp != null -> originLeftDp.dp.toPx()
            else -> null
        }
        if (ox != null) {
            val o = Offset(ox, originTopDp.dp.toPx())
            drawCircle(
                Brush.radialGradient(listOf(colors[0].copy(alpha = 0.32f * strength), colors[1 % colors.size].copy(alpha = 0.10f * strength), Color.Transparent), o, 210.dp.toPx()),
                radius = 210.dp.toPx(), center = o,
            )
            drawFxBurst(fx, colors, t, o, 24.dp.toPx(), size.width * 0.85f, 34, alphaK = 0.9f * strength)
        }
    }
}

/**
 * Kabut + partikel efek profil di Beranda: memancar dari tombol profil (kanan atas) lalu berjalan melintasi
 * seluruh layar beranda mengikuti gaya efeknya. Letakkan di atas isi beranda (tidak menangkap sentuhan).
 */
@Composable
fun AuraWash(fx: ProfileFx, modifier: Modifier = Modifier, strength: Float = 1f, topDp: Float = 60f) {
    FxField(fx, modifier, strength = strength, intro = true, originRightDp = 38f, originTopDp = topDp)
}

/**
 * Aura animasi GLOBAL: animasi yang dipakai di profil ikut menyelimuti halaman mana pun (Pencarian, Perpustakaan,
 * Kamu, dll.), seperti efek profil Discord Nitro. Digambar di atas isi, di bawah bilah navigasi/pemutar, tidak menangkap sentuhan.
 * Beranda dan profil punya lapisan sendiri yang lebih kuat, jadi root tidak menggambarnya di sana.
 */
@Composable
fun GlobalAnimationAura(modifier: Modifier = Modifier) {
    val fx = com.zann.music.data.profile.ProfileExtras.data.collectAsState().value.activeFx
    if (fx == ProfileFx.NONE) return
    FxField(fx, modifier.fillMaxSize(), strength = 0.6f, intro = false)
}
