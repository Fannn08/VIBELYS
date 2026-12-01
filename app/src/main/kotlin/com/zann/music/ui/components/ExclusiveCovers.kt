package com.zann.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/** Sampul eksklusif "Badai Menggelegar 3D": awan tebal bergulung, kilat menyambar, dan hujan deras. */
@Composable
fun ThunderCover(modifier: Modifier = Modifier, overPhoto: Boolean = false) {
    val t by rememberInfiniteTransition(label = "thunderCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart), label = "thunderCoverT",
    )
    Canvas(modifier.overPhotoAlpha(overPhoto)) { drawThunderCover(t, overPhoto) }
}

/** Sampul eksklusif "Awan Gula-gula Imut 3D": latar pastel, gelembung dan hati mengkilap melayang naik. */
@Composable
fun CuteCover(modifier: Modifier = Modifier, overPhoto: Boolean = false) {
    val t by rememberInfiniteTransition(label = "cuteCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart), label = "cuteCoverT",
    )
    Canvas(modifier.overPhotoAlpha(overPhoto)) { drawCuteCover(t, overPhoto) }
}

/** Sampul eksklusif "Bulan Gotik Aesthetic 3D": bulan purnama bercahaya, kelelawar terbang, kabut ungu. */
@Composable
fun GothicCover(modifier: Modifier = Modifier, overPhoto: Boolean = false) {
    val t by rememberInfiniteTransition(label = "gothicCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart), label = "gothicCoverT",
    )
    Canvas(modifier.overPhotoAlpha(overPhoto)) { drawGothicCover(t, overPhoto) }
}

/** Sampul eksklusif "Kabut Hantu Seram": kabut hijau yang bergerak, mata hantu yang berkedip, abu yang turun. */
@Composable
fun GhostFogCover(modifier: Modifier = Modifier, overPhoto: Boolean = false) {
    val t by rememberInfiniteTransition(label = "ghostCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart), label = "ghostCoverT",
    )
    Canvas(modifier.overPhotoAlpha(overPhoto)) { drawGhostFogCover(t, overPhoto) }
}

/** Di atas foto sampul: sampul dibuat sedikit transparan supaya foto tetap terlihat di baliknya. */
private fun Modifier.overPhotoAlpha(on: Boolean): Modifier = if (on) this.then(Modifier.graphicsLayer { alpha = 0.8f }) else this

/** Nilai pecahan (0..1) dari x: dipakai untuk gerak yang berputar mulus. */
private fun fract(x: Float): Float = x - floor(x)

/** Awan 3D: gumpalan dengan sisi terang di atas dan bayangan di bawah, bergeser pelan. */
private fun DrawScope.drawCloudBlob(c: Offset, r: Float, lit: Color, shade: Color) {
    drawCircle(
        Brush.verticalGradient(listOf(lit, shade), startY = c.y - r, endY = c.y + r),
        radius = r, center = c,
    )
}

private fun DrawScope.drawThunderCover(t: Float, overPhoto: Boolean) {
    val w = size.width
    val h = size.height
    if (!overPhoto) drawRect(Brush.verticalGradient(listOf(Color(0xFF07071A), Color(0xFF1C1034), Color(0xFF3A1F5E))))
    // Tiga sambaran per putaran; tiap sambaran di posisi acak yang berbeda.
    val slot = floor(t * 3f).toInt()
    val local = t * 3f - slot
    val flash = (1f - local * 10f).coerceIn(0f, 1f)
    val drift = sin(t * 2f * PI.toFloat()) * w * 0.03f
    // Awan berlapis dari belakang ke depan.
    for (layer in 0 until 3) {
        val y = h * (0.10f + layer * 0.07f)
        val rr = h * (0.22f - layer * 0.02f)
        for (k in 0 until 7) {
            val x = w * (k / 6f) + drift * (layer + 1) * (if (k % 2 == 0) 1f else -0.6f)
            val lit = Color(0xFF8E7AC4).copy(alpha = 0.35f + 0.1f * layer + 0.25f * flash)
            val shade = Color(0xFF120A26).copy(alpha = 0.9f)
            drawCloudBlob(Offset(x, y), rr * (0.7f + 0.3f * fract(k * 0.37f + layer)), lit, shade)
        }
    }
    // Kilat utama yang menyambar dari awan.
    if (flash > 0.05f) {
        val x0 = w * (0.25f + 0.5f * fract(slot * 0.618f))
        val path = Path().apply {
            moveTo(x0, h * 0.28f)
            var x = x0
            for (s in 1..7) {
                val y = h * (0.28f + s * 0.09f)
                x += (fract(slot * 3.1f + s * 1.7f) - 0.5f) * w * 0.10f
                lineTo(x, y)
            }
        }
        drawPath(path, Color(0xFFBFA6FF).copy(alpha = 0.6f * flash), style = Stroke(h * 0.035f, cap = StrokeCap.Round))
        drawPath(path, Color.White.copy(alpha = flash), style = Stroke(h * 0.01f, cap = StrokeCap.Round))
    }
    // Hujan deras: enam belas garis, tiga jatuhan per putaran.
    for (i in 0 until 16) {
        val f = fract(fract(i * 0.381f) + t * 3f)
        val x = w * fract(i * 0.713f)
        val y = f * h
        drawLine(Color(0xFFB9C8FF).copy(alpha = 0.35f), Offset(x, y), Offset(x - w * 0.018f, y + h * 0.07f), strokeWidth = h * 0.006f)
    }
    drawRect(Color.White.copy(alpha = 0.32f * flash))
}

private fun DrawScope.drawCuteCover(t: Float, overPhoto: Boolean) {
    val w = size.width
    val h = size.height
    if (!overPhoto) drawRect(Brush.verticalGradient(listOf(Color(0xFFFFD9EC), Color(0xFFE6D8FF), Color(0xFFD3F4FF))))
    // Awan lembut di atas.
    for (k in 0 until 5) {
        val x = w * (k / 4f) + sin(t * 2f * PI.toFloat() + k) * w * 0.03f
        drawCloudBlob(Offset(x, h * 0.08f), h * 0.12f, Color.White.copy(alpha = 0.9f), Color(0xFFFFE3F2).copy(alpha = 0.9f))
    }
    // Gelembung dan hati yang naik pelan, sedikit bergoyang.
    for (i in 0 until 16) {
        val f = fract(fract(i * 0.531f) + t)
        val y = h * (1.05f - f * 1.1f)
        val x = w * fract(i * 0.237f) + sin(t * 2f * PI.toFloat() + i) * w * 0.035f
        val tint = when (i % 4) {
            0 -> Color(0xFFFF9CCB)
            1 -> Color(0xFFB9A6FF)
            2 -> Color(0xFF9EF0DD)
            else -> Color(0xFFFFE28A)
        }
        if (i % 3 == 0) {
            drawHeart(Offset(x, y), h * 0.035f, Color(0xFFFF6FAE).copy(alpha = 0.9f))
        } else {
            drawGlossyBubble(Offset(x, y), h * (0.025f + 0.02f * fract(i * 0.9f)), tint)
        }
    }
}

private fun DrawScope.drawGothicCover(t: Float, overPhoto: Boolean) {
    val w = size.width
    val h = size.height
    if (!overPhoto) drawRect(Brush.verticalGradient(listOf(Color(0xFF03000A), Color(0xFF1A0B2E), Color(0xFF3B1F5C))))
    // Bulan purnama 3D dengan cahaya di sekelilingnya.
    val moon = Offset(w * 0.74f, h * 0.36f)
    val moonR = h * 0.20f
    drawCircle(Brush.radialGradient(listOf(Color(0xFFE7D9FF).copy(alpha = 0.45f), Color.Transparent), center = moon, radius = moonR * 2.4f), radius = moonR * 2.4f, center = moon)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFFF7E0), Color(0xFFD9C9A8), Color(0xFF7D6E62)), center = moon + Offset(-moonR * 0.35f, -moonR * 0.35f), radius = moonR * 1.8f),
        radius = moonR, center = moon,
    )
    drawCircle(Color(0xFF6B5C56).copy(alpha = 0.25f), radius = moonR * 0.18f, center = moon + Offset(-moonR * 0.3f, moonR * 0.1f))
    drawCircle(Color(0xFF6B5C56).copy(alpha = 0.22f), radius = moonR * 0.13f, center = moon + Offset(moonR * 0.35f, -moonR * 0.2f))
    // Kabut ungu yang bergeser di dasar.
    for (k in 0 until 3) {
        val x = w * fract(k * 0.33f + t) * 1.4f - w * 0.2f
        val y = h * (0.85f + k * 0.05f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF9B6BD6).copy(alpha = 0.28f), Color.Transparent), center = Offset(x, y), radius = h * 0.35f), radius = h * 0.35f, center = Offset(x, y))
    }
    // Kelelawar terbang melintasi sampul, mengepak tiga kali per putaran.
    for (i in 0 until 5) {
        val x = w * (fract(i * 0.21f + t) * 1.2f - 0.1f)
        val y = h * (0.18f + 0.55f * fract(i * 0.43f)) + sin(t * 2f * PI.toFloat() + i) * h * 0.03f
        val flap = (sin(t * 2f * PI.toFloat() * 3f + i) + 1f) / 2f
        val s = h * (0.07f + 0.04f * fract(i * 0.77f))
        drawPath(batPath(Offset(x, y), s, flap), Color(0xFF07000F).copy(alpha = 0.95f))
    }
}

private fun DrawScope.drawGhostFogCover(t: Float, overPhoto: Boolean) {
    val w = size.width
    val h = size.height
    if (!overPhoto) drawRect(Brush.verticalGradient(listOf(Color(0xFF010A08), Color(0xFF0A2A24), Color(0xFF021212))))
    // Pita kabut yang melayang horizontal, arah bergantian dan mulus.
    for (k in 0 until 5) {
        val dir = if (k % 2 == 0) 1f else -1f
        val x = w * fract(k * 0.2f + t * dir) * 1.4f - w * 0.2f
        val y = h * (0.2f + k * 0.16f)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFBDFFE3).copy(alpha = 0.22f), Color.Transparent), center = Offset(x, y), radius = w * 0.45f),
            radius = w * 0.45f, center = Offset(x, y),
        )
    }
    // Mata hantu: sepasang mata hijau pucat yang berkedip pelan di tiga titik.
    for (i in 0 until 3) {
        val blink = fract(t * 2f + i * 0.33f)
        val alpha = if (blink > 0.85f) (1f - blink) * 6f else 0.12f
        val cx = w * (0.22f + 0.28f * i)
        val cy = h * (0.25f + 0.2f * ((i * 7) % 3) / 2f)
        for (dx in listOf(-w * 0.03f, w * 0.03f)) {
            drawCircle(Color(0xFFB8FFE0).copy(alpha = alpha.coerceIn(0f, 1f) * 0.35f), radius = h * 0.05f, center = Offset(cx + dx, cy))
            drawCircle(Color(0xFFE8FFF4).copy(alpha = alpha.coerceIn(0f, 1f)), radius = h * 0.012f, center = Offset(cx + dx, cy))
        }
    }
    // Abu yang turun pelan.
    for (i in 0 until 14) {
        val f = fract(fract(i * 0.413f) + t * 2f)
        val x = w * fract(i * 0.677f) + sin(t * 2f * PI.toFloat() + i) * w * 0.02f
        drawCircle(Color(0xFFD9FFF0).copy(alpha = 0.45f), radius = h * 0.008f, center = Offset(x, f * h))
    }
}

/**
 * Video sebagai sampul profil (dari berkas lokal). Diputar berulang tanpa suara, dipotong agar memenuhi kotak.
 * [version] dipakai untuk memuat ulang saat video diganti.
 */
@Composable
fun LocalVideoBanner(file: File, version: Long, modifier: Modifier = Modifier) {
    key(version) {
        var view by remember { mutableStateOf<android.widget.VideoView?>(null) }
        DisposableEffect(Unit) {
            onDispose { view?.stopPlayback() }
        }
        AndroidView(
            modifier = modifier.fillMaxSize(),
            factory = { ctx ->
                android.widget.VideoView(ctx).also { v ->
                    v.setVideoURI(android.net.Uri.fromFile(file))
                    v.setOnPreparedListener { mp ->
                        mp.isLooping = true
                        mp.setVolume(0f, 0f)
                        mp.setVideoScalingMode(android.media.MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                        v.start()
                    }
                    view = v
                }
            },
        )
    }
}
