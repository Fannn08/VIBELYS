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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.zann.music.data.profile.ProfileCover
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/*
 * Fase 3: 10 sampul eksklusif beranimasi baru (aurora, laut senja, galaksi, salju malam, kota neon,
 * hutan kunang-kunang, gunung api, kode hijau, laut dalam, emas mewah).
 * Semuanya digambar dengan Canvas, tanpa gambar bawaan, dan berulang mulus (semua gerak memakai kelipatan bulat dari t).
 * Hanya bisa dipakai kalau owner memberikan kunci "cvr_<key>" (lihat ProfileCover).
 */

private const val TWO_PI = 6.2831855f

private fun cf(i: Int, k: Int): Float = (i * 0.6180339f * (k + 1)) % 1f
private fun frac(x: Float): Float = x - floor(x)

/** Detik per putaran animasi tiap sampul. */
private fun coverSeconds(c: ProfileCover): Int = when (c) {
    ProfileCover.AURORA -> 14
    ProfileCover.OCEAN -> 12
    ProfileCover.GALAXY -> 30
    ProfileCover.SNOWMOON -> 16
    ProfileCover.NEONCITY -> 10
    ProfileCover.FIREFLYFOREST -> 16
    ProfileCover.VOLCANO -> 10
    ProfileCover.MATRIX -> 8
    ProfileCover.DEEPSEA -> 16
    ProfileCover.ROYALGOLD -> 12
    else -> 12
}

/** Satu pintu untuk 10 sampul baru. [overPhoto] = di atas foto sampul: tanpa latar penuh, sedikit transparan. */
@Composable
fun ThemedCover(cover: ProfileCover, modifier: Modifier = Modifier, overPhoto: Boolean = false) {
    val t by rememberInfiniteTransition(label = "themeCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(coverSeconds(cover) * 1000, easing = LinearEasing), RepeatMode.Restart), label = "themeCoverT",
    )
    val m = if (overPhoto) modifier.graphicsLayer { alpha = 0.8f } else modifier
    Canvas(m) {
        when (cover) {
            ProfileCover.AURORA -> drawAuroraCover(t, overPhoto)
            ProfileCover.OCEAN -> drawOceanCover(t, overPhoto)
            ProfileCover.GALAXY -> drawGalaxyCover(t, overPhoto)
            ProfileCover.SNOWMOON -> drawSnowMoonCover(t, overPhoto)
            ProfileCover.NEONCITY -> drawNeonCityCover(t, overPhoto)
            ProfileCover.FIREFLYFOREST -> drawFireflyForestCover(t, overPhoto)
            ProfileCover.VOLCANO -> drawVolcanoCover(t, overPhoto)
            ProfileCover.MATRIX -> drawMatrixCover(t, overPhoto)
            ProfileCover.DEEPSEA -> drawDeepSeaCover(t, overPhoto)
            ProfileCover.ROYALGOLD -> drawRoyalGoldCover(t, overPhoto)
            else -> Unit
        }
    }
}

private fun DrawScope.starField(t: Float, count: Int, maxY: Float, tint: Color = Color.White, speed: Int = 3) {
    val w = size.width
    for (i in 0 until count) {
        val tw = 0.35f + 0.65f * abs(sin((t * speed + cf(i, 3)) * TWO_PI))
        val r = size.height * 0.0045f * (0.6f + cf(i, 5))
        drawCircle(tint.copy(alpha = 0.75f * tw), r, Offset(w * cf(i, 1), maxY * cf(i, 2)))
    }
}

private fun DrawScope.drawAuroraCover(t: Float, over: Boolean) {
    val w = size.width
    val h = size.height
    if (!over) drawRect(Brush.verticalGradient(listOf(Color(0xFF020817), Color(0xFF0B1F3A), Color(0xFF14284B))))
    starField(t, 40, h * 0.65f)
    val cols = listOf(Color(0xFF3DFFB5), Color(0xFF7C5CFF), Color(0xFF3FA9FF))
    for (r in 0 until 3) {
        val base = h * (0.22f + r * 0.13f)
        val band = h * 0.34f
        val steps = 28
        val path = Path()
        for (s in 0..steps) {
            val x = w * s / steps
            val y = base + h * 0.07f * sin(TWO_PI * (s / steps.toFloat() * (1.2f + 0.4f * r) + t * (r + 1)))
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.lineTo(w, base + band)
        path.lineTo(0f, base + band)
        path.close()
        val pulse = 0.75f + 0.25f * sin(TWO_PI * (t * 2f + r * 0.3f))
        drawPath(path, Brush.verticalGradient(listOf(cols[r].copy(alpha = 0.60f * pulse), Color.Transparent), startY = base - h * 0.1f, endY = base + band))
    }
    // Garis cahaya tipis yang menjuntai.
    for (i in 0 until 14) {
        val x = w * (0.05f + 0.9f * cf(i, 1))
        val a = 0.10f + 0.12f * abs(sin((t * 2f + cf(i, 4)) * TWO_PI))
        drawLine(Color(0xFFB9FFE6).copy(alpha = a), Offset(x, h * 0.18f), Offset(x + w * 0.02f * sin(t * TWO_PI + i), h * 0.62f), strokeWidth = w * 0.003f)
    }
}

private fun DrawScope.drawOceanCover(t: Float, over: Boolean) {
    val w = size.width
    val h = size.height
    if (!over) drawRect(Brush.verticalGradient(listOf(Color(0xFF2B1B54), Color(0xFFFF6F91), Color(0xFFFFC371)), endY = h * 0.65f))
    val sun = Offset(w * 0.5f, h * 0.46f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE9B0).copy(alpha = 0.85f), Color.Transparent), sun, h * 0.55f), h * 0.55f, sun)
    drawCircle(Color(0xFFFFF2C9), h * 0.16f, sun)
    // Pantulan matahari di air.
    for (i in 0 until 7) {
        val y = h * (0.62f + 0.05f * i)
        val ww = w * (0.20f - 0.02f * i) * (0.8f + 0.2f * sin(TWO_PI * (t * 2f + i * 0.2f)))
        drawLine(Color(0xFFFFE9B0).copy(alpha = 0.55f - 0.06f * i), Offset(sun.x - ww, y), Offset(sun.x + ww, y), strokeWidth = h * 0.012f, cap = StrokeCap.Round)
    }
    val waves = listOf(Color(0xFF3B2A78), Color(0xFF2A2468), Color(0xFF1B1B52), Color(0xFF10133A))
    for (r in 0 until 4) {
        val base = h * (0.58f + r * 0.12f)
        val path = Path()
        val steps = 24
        for (s in 0..steps) {
            val x = w * s / steps
            val y = base + h * 0.025f * sin(TWO_PI * (s / steps.toFloat() * (2f + r) + t * (if (r % 2 == 0) 1 else -1) * (r + 1)))
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.lineTo(w, h)
        path.lineTo(0f, h)
        path.close()
        drawPath(path, waves[r].copy(alpha = 0.88f))
    }
}

private fun DrawScope.drawGalaxyCover(t: Float, over: Boolean) {
    val w = size.width
    val h = size.height
    if (!over) drawRect(Brush.radialGradient(listOf(Color(0xFF2A0F55), Color(0xFF0A0420), Color(0xFF02010A)), Offset(w * 0.5f, h * 0.5f), w * 0.8f))
    starField(t, 60, h, speed = 2)
    val c = Offset(w * 0.5f, h * 0.5f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE2A8).copy(alpha = 0.75f), Color(0xFFB46CFF).copy(alpha = 0.25f), Color.Transparent), c, h * 0.35f), h * 0.35f, c)
    val colors = listOf(Color(0xFFFFB3F0), Color(0xFFB388FF), Color(0xFF7CC8FF))
    for (arm in 0 until 3) {
        for (i in 0 until 70) {
            val k = i / 70f
            val a = arm * TWO_PI / 3f + k * 5.2f + t * TWO_PI
            val rx = w * 0.52f * k
            val ry = h * 0.46f * k
            val jitter = (cf(i + arm * 70, 6) - 0.5f) * 0.12f
            val x = c.x + cos(a + jitter) * rx
            val y = c.y + sin(a + jitter) * ry
            val alpha = (1f - k * 0.7f) * 0.85f
            drawCircle(colors[arm].copy(alpha = alpha), h * 0.006f * (1.3f - k), Offset(x, y))
        }
    }
}

private fun DrawScope.drawSnowMoonCover(t: Float, over: Boolean) {
    val w = size.width
    val h = size.height
    if (!over) drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1330), Color(0xFF1E3A5F), Color(0xFF3B5F8A))))
    starField(t, 24, h * 0.5f, tint = Color(0xFFDFF3FF), speed = 2)
    val moon = Offset(w * 0.78f, h * 0.28f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFEAF4FF).copy(alpha = 0.55f), Color.Transparent), moon, h * 0.5f), h * 0.5f, moon)
    drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD6E6FF)), moon.y - h * 0.16f, moon.y + h * 0.16f), h * 0.16f, moon)
    drawCircle(Color(0xFFC3D6F0).copy(alpha = 0.6f), h * 0.03f, Offset(moon.x - h * 0.05f, moon.y - h * 0.03f))
    drawCircle(Color(0xFFC3D6F0).copy(alpha = 0.5f), h * 0.02f, Offset(moon.x + h * 0.05f, moon.y + h * 0.05f))
    // Bukit salju.
    val hill = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.82f)
        for (s in 0..20) lineTo(w * s / 20f, h * (0.82f - 0.04f * sin(s / 20f * TWO_PI * 1.3f)))
        lineTo(w, h)
        close()
    }
    drawPath(hill, Brush.verticalGradient(listOf(Color(0xFFEAF4FF), Color(0xFFB9D0EE)), startY = h * 0.75f, endY = h))
    for (i in 0 until 55) {
        val sp = 1 + i % 3
        val f = frac(cf(i, 4) + t * sp)
        val x = w * cf(i, 1) + sin((f * 2f + cf(i, 7)) * TWO_PI) * w * 0.02f
        drawCircle(Color.White.copy(alpha = 0.55f + 0.4f * cf(i, 8)), h * 0.006f * (0.6f + cf(i, 6)) * (1f + 0.3f * sp), Offset(x, f * h * 1.05f))
    }
}

private fun DrawScope.drawNeonCityCover(t: Float, over: Boolean) {
    val w = size.width
    val h = size.height
    if (!over) drawRect(Brush.verticalGradient(listOf(Color(0xFF0A0420), Color(0xFF2A0A4A), Color(0xFF7A1B6B))))
    val glow = 0.7f + 0.3f * sin(TWO_PI * t * 2f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF2BD6).copy(alpha = 0.30f * glow), Color.Transparent), Offset(w * 0.5f, h * 0.78f), w * 0.6f), w * 0.6f, Offset(w * 0.5f, h * 0.78f))
    val n = 10
    for (b in 0 until n) {
        val bw = w / n
        val bh = h * (0.28f + 0.42f * cf(b, 2))
        val x = b * bw
        val top = h - bh
        drawRect(Color(0xFF0A0614), Offset(x, top), Size(bw * 0.92f, bh))
        // Jendela menyala berkedip.
        val cols = 3
        val rows = (bh / (h * 0.07f)).toInt()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val id = b * 100 + r * 5 + c
                if (cf(id, 3) < 0.45f) continue
                val blink = if (cf(id, 5) > 0.8f) 0.5f + 0.5f * sin((t * 4f + cf(id, 7)) * TWO_PI) else 1f
                val tint = if (cf(id, 9) > 0.5f) Color(0xFF00F0FF) else Color(0xFFFFD36E)
                drawRect(tint.copy(alpha = 0.75f * blink.coerceIn(0f, 1f)), Offset(x + bw * (0.14f + 0.26f * c), top + h * 0.035f + r * h * 0.07f), Size(bw * 0.14f, h * 0.035f))
            }
        }
        // Papan neon di atas gedung.
        if (b % 3 == 0) {
            val neon = if (b % 2 == 0) Color(0xFFFF2BD6) else Color(0xFF00F0FF)
            drawLine(neon.copy(alpha = 0.35f * glow), Offset(x + bw * 0.1f, top), Offset(x + bw * 0.8f, top), strokeWidth = h * 0.02f, cap = StrokeCap.Round)
            drawLine(neon, Offset(x + bw * 0.1f, top), Offset(x + bw * 0.8f, top), strokeWidth = h * 0.007f, cap = StrokeCap.Round)
        }
    }
    for (i in 0 until 30) {
        val f = frac(cf(i, 4) + t * 3f)
        val x = w * cf(i, 1)
        val y = f * h
        drawLine(Color(0xFFB9C8FF).copy(alpha = 0.30f), Offset(x, y), Offset(x - w * 0.012f, y + h * 0.06f), strokeWidth = h * 0.004f)
    }
}

private fun DrawScope.drawFireflyForestCover(t: Float, over: Boolean) {
    val w = size.width
    val h = size.height
    if (!over) drawRect(Brush.verticalGradient(listOf(Color(0xFF02120C), Color(0xFF0B2A1C), Color(0xFF123B28))))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFB6F36B).copy(alpha = 0.18f), Color.Transparent), Offset(w * 0.5f, h * 0.9f), w * 0.7f), w * 0.7f, Offset(w * 0.5f, h * 0.9f))
    // Pohon cemara siluet.
    for (k in 0 until 9) {
        val bx = w * (k / 8f)
        val th = h * (0.45f + 0.35f * cf(k, 2))
        val tw = w * 0.13f
        for (layer in 0 until 3) {
            val ly = h - th * (layer / 3f)
            val path = Path().apply {
                moveTo(bx, ly - th * 0.34f)
                lineTo(bx - tw * (1f - layer * 0.22f), ly)
                lineTo(bx + tw * (1f - layer * 0.22f), ly)
                close()
            }
            drawPath(path, Color(0xFF031008).copy(alpha = 0.92f))
        }
    }
    // Kunang-kunang.
    for (i in 0 until 26) {
        val x = w * (0.05f + 0.9f * cf(i, 1)) + sin((t * (1 + i % 2) + cf(i, 3)) * TWO_PI) * w * 0.05f
        val y = h * (0.25f + 0.65f * cf(i, 2)) + cos((t * (1 + i % 3) + cf(i, 4)) * TWO_PI) * h * 0.04f
        val tw = (0.25f + 0.75f * abs(sin((t * 3f + cf(i, 5)) * TWO_PI)))
        val r = h * 0.03f * (0.6f + 0.6f * cf(i, 6))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFE8FF8A).copy(alpha = 0.75f * tw), Color.Transparent), Offset(x, y), r), r, Offset(x, y))
        drawCircle(Color(0xFFFFFFE0).copy(alpha = tw), r * 0.16f, Offset(x, y))
    }
}

private fun DrawScope.drawVolcanoCover(t: Float, over: Boolean) {
    val w = size.width
    val h = size.height
    if (!over) drawRect(Brush.verticalGradient(listOf(Color(0xFF1A0505), Color(0xFF5A0F0A), Color(0xFFFF4D1A))))
    val pulse = 0.75f + 0.25f * sin(TWO_PI * t * 3f)
    val crater = Offset(w * 0.5f, h * 0.42f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB347).copy(alpha = 0.75f * pulse), Color(0xFFFF4D1A).copy(alpha = 0.3f), Color.Transparent), crater, h * 0.6f), h * 0.6f, crater)
    val mountain = Path().apply {
        moveTo(0f, h)
        lineTo(w * 0.22f, h * 0.62f)
        lineTo(w * 0.42f, h * 0.42f)
        lineTo(w * 0.58f, h * 0.42f)
        lineTo(w * 0.78f, h * 0.62f)
        lineTo(w, h)
        close()
    }
    drawPath(mountain, Brush.verticalGradient(listOf(Color(0xFF1B0805), Color(0xFF080202)), startY = h * 0.42f, endY = h))
    // Aliran lava.
    for (i in 0 until 4) {
        val x0 = w * (0.44f + 0.04f * i)
        val x1 = w * (0.30f + 0.13f * i)
        val flick = 0.6f + 0.4f * sin((t * 3f + i * 0.25f) * TWO_PI)
        drawLine(Color(0xFFFF6A1A).copy(alpha = 0.35f * flick), Offset(x0, h * 0.43f), Offset(x1, h), strokeWidth = h * 0.03f, cap = StrokeCap.Round)
        drawLine(Color(0xFFFFD36E).copy(alpha = 0.9f * flick), Offset(x0, h * 0.43f), Offset(x1, h), strokeWidth = h * 0.008f, cap = StrokeCap.Round)
    }
    // Bara naik.
    for (i in 0 until 44) {
        val sp = 1 + i % 3
        val f = frac(cf(i, 4) + t * sp)
        val x = crater.x + (cf(i, 1) - 0.5f) * w * 0.5f * (0.3f + f) + sin((f * 3f + cf(i, 7)) * TWO_PI) * w * 0.02f
        val y = crater.y - f * h * 0.55f
        val a = (1f - f) * 0.95f
        drawCircle(Color(0xFFFFB347).copy(alpha = a), h * 0.008f * (0.6f + cf(i, 6)), Offset(x, y))
    }
}

private fun DrawScope.drawMatrixCover(t: Float, over: Boolean) {
    val w = size.width
    val h = size.height
    if (!over) drawRect(Brush.verticalGradient(listOf(Color(0xFF000A04), Color(0xFF00170A))))
    val cols = 20
    val cell = h * 0.05f
    for (c in 0 until cols) {
        val x = w * (c + 0.5f) / cols
        val sp = 1 + c % 3
        val head = frac(cf(c, 1) + t * sp) * (h + cell * 10f) - cell * 3f
        for (k in 0 until 9) {
            val y = head - k * cell
            if (y < -cell || y > h) continue
            val a = (1f - k / 9f)
            val flick = if (cf(c * 20 + k, 5) > 0.7f) 0.5f + 0.5f * sin((t * 8f + cf(c, 7)) * TWO_PI) else 1f
            val col = if (k == 0) Color(0xFFE8FFF0) else Color(0xFF00FF7F)
            drawRect(col.copy(alpha = (a * 0.85f * flick).coerceIn(0f, 1f)), Offset(x - cell * 0.22f, y), Size(cell * 0.44f, cell * 0.7f))
        }
    }
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF00FF7F).copy(alpha = 0.10f))))
}

private fun DrawScope.drawDeepSeaCover(t: Float, over: Boolean) {
    val w = size.width
    val h = size.height
    if (!over) drawRect(Brush.verticalGradient(listOf(Color(0xFF0A6FA8), Color(0xFF00457A), Color(0xFF001226))))
    // Sinar cahaya dari permukaan.
    for (i in 0 until 5) {
        val x = w * (0.1f + 0.2f * i) + sin((t * 2f + i * 0.2f) * TWO_PI) * w * 0.03f
        val ray = Path().apply {
            moveTo(x - w * 0.02f, 0f)
            lineTo(x + w * 0.02f, 0f)
            lineTo(x + w * 0.10f, h)
            lineTo(x - w * 0.06f, h)
            close()
        }
        drawPath(ray, Brush.verticalGradient(listOf(Color(0xFFBDEBFF).copy(alpha = 0.20f), Color.Transparent), endY = h * 0.9f))
    }
    // Ubur-ubur.
    for (j in 0 until 3) {
        val cx = w * (0.2f + 0.3f * j) + sin((t + j * 0.3f) * TWO_PI) * w * 0.03f
        val cy = h * (0.30f + 0.20f * j) + cos((t * 2f + j * 0.4f) * TWO_PI) * h * 0.03f
        val r = h * (0.09f + 0.02f * j)
        val tint = if (j % 2 == 0) Color(0xFFFF8AD8) else Color(0xFF9FE8FF)
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.35f), Color.Transparent), Offset(cx, cy), r * 2.2f), r * 2.2f, Offset(cx, cy))
        val bell = Path().apply {
            moveTo(cx - r, cy)
            quadraticBezierTo(cx, cy - r * 1.6f, cx + r, cy)
            quadraticBezierTo(cx, cy + r * 0.3f, cx - r, cy)
            close()
        }
        drawPath(bell, tint.copy(alpha = 0.55f))
        for (k in 0 until 5) {
            val tx = cx - r * 0.8f + k * r * 0.4f
            val sway = sin((t * 3f + k * 0.2f + j) * TWO_PI) * r * 0.25f
            drawLine(tint.copy(alpha = 0.6f), Offset(tx, cy + r * 0.1f), Offset(tx + sway, cy + r * 1.8f), strokeWidth = h * 0.004f, cap = StrokeCap.Round)
        }
    }
    // Gelembung naik.
    for (i in 0 until 26) {
        val sp = 1 + i % 2
        val f = frac(cf(i, 4) + t * sp)
        val x = w * cf(i, 1) + sin((f * 2f + cf(i, 7)) * TWO_PI) * w * 0.015f
        val y = h * (1.05f - f * 1.1f)
        val r = h * 0.014f * (0.5f + cf(i, 6))
        drawCircle(Color.White.copy(alpha = 0.10f), r, Offset(x, y))
        drawCircle(Color.White.copy(alpha = 0.65f), r, Offset(x, y), style = Stroke(h * 0.002f))
        drawCircle(Color.White.copy(alpha = 0.8f), r * 0.22f, Offset(x - r * 0.4f, y - r * 0.4f))
    }
}

private fun DrawScope.drawRoyalGoldCover(t: Float, over: Boolean) {
    val w = size.width
    val h = size.height
    if (!over) drawRect(Brush.linearGradient(listOf(Color(0xFF0E0618), Color(0xFF2A0F3D), Color(0xFF0E0618)), Offset(0f, 0f), Offset(w, h)))
    // Sapuan kilau emas diagonal.
    val sweep = (t * 2f) % 1f
    val sx = -w * 0.3f + sweep * w * 1.6f
    val band = Path().apply {
        moveTo(sx, 0f)
        lineTo(sx + w * 0.12f, 0f)
        lineTo(sx + w * 0.12f - h * 0.5f, h)
        lineTo(sx - h * 0.5f, h)
        close()
    }
    drawPath(band, Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFFFD36E).copy(alpha = 0.30f), Color.Transparent), startX = sx - h * 0.5f, endX = sx + w * 0.12f))
    // Mahkota emas di tengah.
    val cx = w * 0.5f
    val cy = h * 0.52f
    val cw = h * 0.42f
    val ch = h * 0.26f
    val crown = Path().apply {
        moveTo(cx - cw, cy + ch)
        lineTo(cx - cw, cy - ch * 0.2f)
        lineTo(cx - cw * 0.5f, cy + ch * 0.25f)
        lineTo(cx, cy - ch * 0.8f)
        lineTo(cx + cw * 0.5f, cy + ch * 0.25f)
        lineTo(cx + cw, cy - ch * 0.2f)
        lineTo(cx + cw, cy + ch)
        close()
    }
    val shine = 0.8f + 0.2f * sin(TWO_PI * t * 2f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC857).copy(alpha = 0.30f * shine), Color.Transparent), Offset(cx, cy), cw * 1.6f), cw * 1.6f, Offset(cx, cy))
    drawPath(crown, Brush.verticalGradient(listOf(Color(0xFFFFF1A8), Color(0xFFFFC107), Color(0xFFB8860B)), startY = cy - ch, endY = cy + ch))
    drawPath(crown, Color(0xFFFFF1A8).copy(alpha = 0.7f), style = Stroke(h * 0.004f))
    for (p in listOf(Offset(cx - cw, cy - ch * 0.2f), Offset(cx, cy - ch * 0.8f), Offset(cx + cw, cy - ch * 0.2f))) {
        drawCircle(Color(0xFFFF5C8A), h * 0.018f, p)
        drawCircle(Color.White.copy(alpha = 0.8f), h * 0.006f, Offset(p.x - h * 0.005f, p.y - h * 0.005f))
    }
    // Debu emas berkelip.
    for (i in 0 until 50) {
        val f = frac(cf(i, 4) + t * (1 + i % 2))
        val x = w * cf(i, 1) + sin((f * 2f + cf(i, 7)) * TWO_PI) * w * 0.02f
        val y = h * (1.05f - f * 1.1f)
        val tw = abs(sin((t * 4f + cf(i, 3)) * TWO_PI))
        val r = h * 0.008f * (0.5f + cf(i, 6))
        drawCircle(Color(0xFFFFD36E).copy(alpha = 0.18f * tw), r * 3f, Offset(x, y))
        drawCircle(Color(0xFFFFF1A8).copy(alpha = 0.9f * tw), r, Offset(x, y))
    }
}
