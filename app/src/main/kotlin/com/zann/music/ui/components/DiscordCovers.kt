package com.zann.music.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Tahap 2: 10 sampul gaya Discord (dark / glass / glow). Dipanggil dari FrameWash.kt lewat [drawDiscordCover]
 * dengan indeks 0..9 (urutan sama dengan [com.zann.music.data.profile.ProfileCatalog.newCovers]).
 *
 * Aturan:
 *  - [t] 0..1 berulang; semua frekuensi bilangan bulat, jadi loop mulus.
 *  - Lapisan ini juga dipakai tembus ke layar penuh (VsYouProfile, strength 0.8), jadi semua latar hanya
 *    memakai bagian ATAS kanvas (memudar ke transparan sebelum 70% tinggi) dan alpha-nya dijaga rendah;
 *    isi layar di bawahnya tetap terbaca. Sampul foto/video pengguna tetap terlihat di bawah lapisan ini.
 *  - Tanpa gambar jadi, semuanya digambar dengan kode.
 */

private val DCTAU = (2.0 * PI).toFloat()

private fun dcFr(x: Float): Float = x - floor(x)

internal fun DrawScope.drawDiscordCover(idx: Int, t: Float, w: Float, h: Float) {
    when (idx) {
        0 -> dcTwilightPeak(t, w, h)
        1 -> dcGlassWave(t, w, h)
        2 -> dcCyberGrid(t, w, h)
        3 -> dcBlackHole(t, w, h)
        4 -> dcSakuraNight(t, w, h)
        5 -> dcCrimsonMoon(t, w, h)
        6 -> dcIceCave(t, w, h)
        7 -> dcStargazer(t, w, h)
        8 -> dcHoloPrism(t, w, h)
        9 -> dcLavenderMist(t, w, h)
    }
}

// ---------------------------------------------------------------- pembantu

/** Bintang kecil berkelip di bagian atas (0..[yMax] dari tinggi). */
private fun DrawScope.dcStars(t: Float, w: Float, h: Float, n: Int, yMax: Float, color: Color, seed: Int) {
    for (i in 0 until n) {
        val a = abs(sin(DCTAU * (t * 2f + frameHash(i, seed + 2))))
        drawCircle(
            color.copy(alpha = 0.9f * a), radius = w * (0.003f + 0.003f * frameHash(i, seed + 3)),
            center = Offset(w * frameHash(i, seed), h * yMax * frameHash(i, seed + 1)),
        )
    }
}

/** Punggung gunung: titik-titik acak (deterministik) di atas garis [base], diisi sampai garis itu. */
private fun DrawScope.dcRidge(w: Float, base: Float, peak: Float, seed: Int, color: Color) {
    val steps = 14
    val path = Path().apply {
        moveTo(0f, base)
        lineTo(0f, base - peak * frameHash(0, seed))
        for (i in 1..steps) lineTo(w * i / steps, base - peak * frameHash(i, seed))
        lineTo(w, base)
        close()
    }
    drawPath(path, color)
}

/** Gumpalan cahaya lembut bulat. */
private fun DrawScope.dcBlob(c: Offset, rad: Float, color: Color, alpha: Float) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center = c, radius = rad), radius = rad, center = c)
}

/** Partikel naik (mode 1) atau jatuh (mode 2) dengan goyangan samping. */
private fun DrawScope.dcDrift(t: Float, w: Float, h: Float, n: Int, up: Boolean, color: Color, size: Float, yMax: Float, seed: Int) {
    for (i in 0 until n) {
        val f = dcFr(frameHash(i, seed) + t)
        val y = if (up) h * yMax * (1.05f - f * 1.1f) else h * yMax * (f * 1.05f)
        val x = w * frameHash(i, seed + 1) + sin(DCTAU * (f * 2f + i)) * w * 0.02f
        val a = if (up) (1f - f) else sin(PI.toFloat() * f)
        drawCircle(color.copy(alpha = 0.8f * a.coerceIn(0f, 1f)), radius = w * size * (0.6f + 0.8f * frameHash(i, seed + 2)), center = Offset(x, y))
    }
}

// ---------------------------------------------------------------- 0. Puncak Senja Ungu

private fun DrawScope.dcTwilightPeak(t: Float, w: Float, h: Float) {
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF2B1457).copy(alpha = 0.50f), 0.55f to Color(0xFFB4437A).copy(alpha = 0.34f),
            0.8f to Color(0xFFFF9A5A).copy(alpha = 0.22f), 1f to Color.Transparent, startY = 0f, endY = h * 0.7f,
        ),
    )
    dcStars(t, w, h, 18, 0.32f, Color.White, 1)
    val sun = Offset(w * 0.72f, h * 0.5f)
    val breathe = 0.85f + 0.15f * sin(DCTAU * t)
    dcBlob(sun, w * 0.32f, Color(0xFFFFC27A), 0.55f * breathe)
    drawCircle(Color(0xFFFFD9A0).copy(alpha = 0.8f), radius = h * 0.055f, center = sun)
    for (k in 0 until 3) {
        val x = w * (dcFr(k * 0.37f + t) * 1.5f - 0.25f)
        drawOval(Color.White.copy(alpha = 0.10f), Offset(x, h * (0.14f + 0.1f * k)), Size(w * 0.3f, h * 0.03f))
    }
    dcRidge(w, h * 0.62f, h * 0.16f, 21, Color(0xFF3A1A5C).copy(alpha = 0.55f))
    dcRidge(w, h * 0.62f, h * 0.10f, 33, Color(0xFF1A0A33).copy(alpha = 0.70f))
}

// ---------------------------------------------------------------- 1. Gelombang Kaca Cair

private fun DrawScope.dcGlassWave(t: Float, w: Float, h: Float) {
    val cols = listOf(Color(0xFF38E8FF), Color(0xFF8A5CFF), Color(0xFFFF5CC8))
    for (k in 0 until 3) {
        val c = Offset(w * (0.25f + 0.25f * k + 0.12f * sin(DCTAU * (t + k * 0.33f))), h * (0.3f + 0.12f * cos(DCTAU * (t + k * 0.21f))))
        dcBlob(c, w * 0.34f, cols[k], 0.34f)
    }
    for (k in 0 until 3) {
        val y0 = h * (0.22f + 0.14f * k)
        val amp = h * (0.035f + 0.01f * k)
        val path = Path().apply {
            for (i in 0..24) {
                val x = w * i / 24f
                val y = y0 + amp * sin(DCTAU * (i / 24f * (1.5f + k) + t * (1 + k % 2)))
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(path, Color.White.copy(alpha = 0.10f), style = Stroke(w * 0.02f, cap = StrokeCap.Round))
        drawPath(path, Color.White.copy(alpha = 0.38f), style = Stroke(w * 0.004f, cap = StrokeCap.Round))
    }
    for (i in 0 until 6) {
        val c = Offset(w * frameHash(i, 41), h * 0.55f * frameHash(i, 42))
        drawSpark(c, w * (0.012f + 0.01f * frameHash(i, 43)), Color.White, abs(sin(DCTAU * (t + frameHash(i, 44)))))
    }
}

// ---------------------------------------------------------------- 2. Cakrawala Grid Siber

private fun DrawScope.dcCyberGrid(t: Float, w: Float, h: Float) {
    val hz = h * 0.46f
    val bottom = h * 0.82f
    val cyan = Color(0xFF00F0FF)
    val mag = Color(0xFFFF2BD6)
    drawRect(
        Brush.verticalGradient(0f to Color(0xFF1A0B3D).copy(alpha = 0.50f), 1f to mag.copy(alpha = 0.22f), startY = 0f, endY = hz),
        topLeft = Offset.Zero, size = Size(w, hz),
    )
    val sunR = h * 0.2f
    drawArc(
        Brush.verticalGradient(0f to Color(0xFFFFE066).copy(alpha = 0.55f), 1f to mag.copy(alpha = 0.55f), startY = hz - sunR, endY = hz),
        startAngle = 180f, sweepAngle = 180f, useCenter = true,
        topLeft = Offset(w / 2f - sunR, hz - sunR), size = Size(sunR * 2f, sunR * 2f),
    )
    for (i in -8..8) {
        drawLine(mag.copy(alpha = 0.35f), Offset(w / 2f + i * w * 0.035f, hz), Offset(w / 2f + i * w * 0.15f, bottom), strokeWidth = w * 0.002f)
    }
    for (k in 0 until 7) {
        val f = (k + t) / 7f
        val y = hz + (bottom - hz) * f * f
        val a = 0.5f * f * (1f - ((f - 0.85f) / 0.15f).coerceIn(0f, 1f))
        drawLine(cyan.copy(alpha = a), Offset(0f, y), Offset(w, y), strokeWidth = w * 0.002f * (0.5f + f))
    }
    drawRect(cyan.copy(alpha = 0.08f), Offset(0f, h * 0.8f * dcFr(t)), Size(w, h * 0.012f))
}

// ---------------------------------------------------------------- 3. Lubang Hitam Berputar

private fun DrawScope.dcBlackHole(t: Float, w: Float, h: Float) {
    val c = Offset(w * 0.68f, h * 0.38f)
    val rr = h * 0.2f
    val orange = Color(0xFFFF9A3C)
    val violet = Color(0xFF8A5CFF)
    dcStars(t, w, h, 20, 0.6f, Color.White, 51)
    dcBlob(c, rr * 2.6f, violet, 0.30f)
    // cakram: cincin pipih yang berputar (gradien sapuan diputar, bukan bentuknya)
    scale(1f, 0.28f, c) {
        rotate(t * 360f, c) {
            drawCircle(
                Brush.sweepGradient(
                    0f to orange.copy(alpha = 0.9f), 0.3f to Color.White.copy(alpha = 0.95f), 0.55f to violet.copy(alpha = 0.5f),
                    0.8f to Color.Transparent, 1f to orange.copy(alpha = 0.9f), center = c,
                ),
                radius = rr * 1.15f, center = c, style = Stroke(rr * 0.28f),
            )
        }
    }
    // pembelokan cahaya di atas lubang + inti hitam + cincin foton
    drawArc(
        orange.copy(alpha = 0.55f), startAngle = 200f, sweepAngle = 140f, useCenter = false,
        topLeft = Offset(c.x - rr * 0.72f, c.y - rr * 0.72f), size = Size(rr * 1.44f, rr * 1.44f), style = Stroke(rr * 0.05f, cap = StrokeCap.Round),
    )
    drawCircle(Color(0xFF020006).copy(alpha = 0.95f), radius = rr * 0.62f, center = c)
    drawCircle(Color.White.copy(alpha = 0.8f), radius = rr * 0.64f, center = c, style = Stroke(rr * 0.025f))
    // bintang yang tersedot memutar ke dalam
    for (i in 0 until 14) {
        val f = dcFr(frameHash(i, 52) + t)
        val ang = frameHash(i, 53) * DCTAU + f * 1.5f * DCTAU
        val rad = rr * (1.9f - 1.3f * f)
        val p = Offset(c.x + cos(ang) * rad, c.y + sin(ang) * rad * 0.45f)
        drawCircle(Color.White.copy(alpha = sin(PI.toFloat() * f)), radius = w * 0.004f, center = p)
    }
}

// ---------------------------------------------------------------- 4. Sakura Malam Berbulan

private fun DrawScope.dcSakuraNight(t: Float, w: Float, h: Float) {
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF0B1030).copy(alpha = 0.55f), 0.6f to Color(0xFF3A2A6A).copy(alpha = 0.25f), 1f to Color.Transparent,
            startY = 0f, endY = h * 0.7f,
        ),
    )
    dcStars(t, w, h, 14, 0.3f, Color(0xFFFFF4D6), 61)
    val moon = Offset(w * 0.78f, h * 0.28f)
    dcBlob(moon, h * 0.5f, Color(0xFFFFE9B0), 0.28f * (0.85f + 0.15f * sin(DCTAU * t)))
    drawCircle(Color(0xFFFFF4D6).copy(alpha = 0.92f), radius = h * 0.12f, center = moon)
    drawCircle(Color(0xFFE5D3A4).copy(alpha = 0.35f), radius = h * 0.025f, center = Offset(moon.x - h * 0.03f, moon.y + h * 0.02f))
    drawCircle(Color(0xFFE5D3A4).copy(alpha = 0.3f), radius = h * 0.018f, center = Offset(moon.x + h * 0.04f, moon.y - h * 0.04f))
    val branch = Path().apply {
        moveTo(-w * 0.02f, h * 0.2f)
        quadraticBezierTo(w * 0.18f, h * 0.05f, w * 0.46f, h * 0.11f)
    }
    drawPath(branch, Color(0xFF14081F).copy(alpha = 0.85f), style = Stroke(w * 0.012f, cap = StrokeCap.Round))
    val spots = listOf(Offset(w * 0.12f, h * 0.115f), Offset(w * 0.24f, h * 0.085f), Offset(w * 0.33f, h * 0.085f), Offset(w * 0.43f, h * 0.108f), Offset(w * 0.18f, h * 0.155f))
    spots.forEachIndexed { k, p ->
        drawFlower(p, w * 0.022f, k * 18f + 6f * sin(DCTAU * t), Color(0xFFFFB7D5), Color(0xFFFF6FA8))
    }
    for (i in 0 until 16) {
        val f = dcFr(frameHash(i, 62) + t * (1 + i % 2))
        val x = w * frameHash(i, 63) + sin(DCTAU * (f * 2f + i)) * w * 0.03f
        drawPetal(Offset(x, h * (f * 1.1f - 0.05f)), w * (0.012f + 0.012f * frameHash(i, 64)), f * 360f * 2f + i * 20f)
    }
}

// ---------------------------------------------------------------- 5. Bulan Merah Pekat

private fun DrawScope.dcCrimsonMoon(t: Float, w: Float, h: Float) {
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF1A0008).copy(alpha = 0.55f), 0.7f to Color(0xFF5A0A1A).copy(alpha = 0.22f), 1f to Color.Transparent,
            startY = 0f, endY = h * 0.75f,
        ),
    )
    val moon = Offset(w * 0.3f, h * 0.34f)
    val mr = h * 0.19f
    dcBlob(moon, mr * 2.4f, Color(0xFFFF2A3D), 0.35f * (0.8f + 0.2f * sin(DCTAU * t)))
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFFFF6B5A), 0.7f to Color(0xFFC21A2B), 1f to Color(0xFF6E0A18),
            center = Offset(moon.x - mr * 0.25f, moon.y - mr * 0.25f), radius = mr * 1.5f,
        ),
        radius = mr, center = moon,
    )
    drawCircle(Color(0xFF4A0008).copy(alpha = 0.28f), radius = mr * 0.18f, center = Offset(moon.x + mr * 0.3f, moon.y + mr * 0.1f))
    drawCircle(Color(0xFF4A0008).copy(alpha = 0.22f), radius = mr * 0.12f, center = Offset(moon.x - mr * 0.35f, moon.y + mr * 0.35f))
    for (k in 0 until 3) {
        val x = w * (dcFr(k * 0.37f + t) * 1.6f - 0.3f)
        drawOval(Color(0xFF12000A).copy(alpha = 0.6f), Offset(x, h * (0.24f + 0.09f * k)), Size(w * 0.4f, h * 0.06f))
    }
    dcDrift(t, w, h, 16, true, Color(0xFFFF7A3C), 0.005f, 0.7f, 71)
}

// ---------------------------------------------------------------- 6. Gua Kristal Es

private fun DrawScope.dcIceCave(t: Float, w: Float, h: Float) {
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF0E3A5C).copy(alpha = 0.50f), 0.6f to Color(0xFF2AA8D6).copy(alpha = 0.20f), 1f to Color.Transparent,
            startY = 0f, endY = h * 0.8f,
        ),
    )
    val n = 9
    for (i in 0 until n) {
        val x = w * (i + 0.5f) / n + w * 0.02f * (frameHash(i, 81) - 0.5f)
        val len = h * (0.10f + 0.16f * frameHash(i, 82))
        val bw = w * 0.05f
        val path = Path().apply { moveTo(x - bw, 0f); lineTo(x + w * 0.006f, len); lineTo(x + bw, 0f); close() }
        drawPath(path, Color(0xFFBFEFFF).copy(alpha = 0.30f))
        drawPath(path, Color.White.copy(alpha = 0.6f), style = Stroke(w * 0.003f))
        drawSpark(Offset(x + w * 0.006f, len), w * 0.02f, Color.White, abs(sin(DCTAU * (t + frameHash(i, 83)))))
    }
    dcDrift(t, w, h, 18, false, Color(0xFFE8FAFF), 0.004f, 0.75f, 84)
}

// ---------------------------------------------------------------- 7. Langit Bintang Jatuh

private fun DrawScope.dcStargazer(t: Float, w: Float, h: Float) {
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF070A2A).copy(alpha = 0.58f), 0.65f to Color(0xFF241A5C).copy(alpha = 0.24f), 1f to Color.Transparent,
            startY = 0f, endY = h * 0.75f,
        ),
    )
    // pita bima sakti: pendar diagonal
    drawRect(
        Brush.linearGradient(
            0f to Color.Transparent, 0.5f to Color(0xFFB8A8FF).copy(alpha = 0.26f), 1f to Color.Transparent,
            start = Offset(w * 0.3f, h * 0.0f), end = Offset(w * 0.7f, h * 0.55f),
        ),
        topLeft = Offset.Zero, size = Size(w, h * 0.7f),
    )
    dcStars(t, w, h, 30, 0.55f, Color.White, 91)
    for (k in 0 until 3) {
        val s = dcFr(t + k / 3f)
        if (s < 0.25f) {
            val p = s / 0.25f
            val x0 = w * (0.45f + 0.5f * frameHash(k, 95))
            val y0 = h * (0.03f + 0.2f * frameHash(k, 96))
            val head = Offset(x0 - w * 0.35f * p, y0 + h * 0.4f * p)
            val tail = Offset(head.x + w * 0.12f, head.y - h * 0.15f)
            drawLine(Color.White.copy(alpha = 0.7f * (1f - p)), tail, head, strokeWidth = w * 0.004f, cap = StrokeCap.Round)
            drawCircle(Color.White.copy(alpha = 1f - p), radius = w * 0.006f, center = head)
        }
    }
}

// ---------------------------------------------------------------- 8. Prisma Holografik

private fun DrawScope.dcHoloPrism(t: Float, w: Float, h: Float) {
    // berkas cahaya prisma: jajaran miring, tiap berkas satu warna pelangi, memudar ke bawah, bergeser pelan
    val hues = floatArrayOf(320f, 260f, 190f, 140f, 50f, 20f)
    val skew = h * 0.35f
    val bw = w * 0.09f
    for (k in 0 until 6) {
        val x = w * (dcFr(t + k / 6f) * 1.4f - 0.2f)
        val col = Color.hsv(hues[k], 0.55f, 1f)
        val path = Path().apply { moveTo(x, 0f); lineTo(x + bw, 0f); lineTo(x + bw - skew, h * 0.7f); lineTo(x - skew, h * 0.7f); close() }
        drawPath(path, Brush.verticalGradient(listOf(col.copy(alpha = 0.34f), Color.Transparent), startY = 0f, endY = h * 0.7f))
    }
    // sapuan kilap kaca putih
    val sx = w * (dcFr(t) * 1.6f - 0.3f)
    val glint = Path().apply { moveTo(sx, 0f); lineTo(sx + w * 0.05f, 0f); lineTo(sx + w * 0.05f - skew * 0.8f, h * 0.55f); lineTo(sx - skew * 0.8f, h * 0.55f); close() }
    drawPath(glint, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), startY = 0f, endY = h * 0.55f))
    for (i in 0 until 14) {
        val c = Offset(w * frameHash(i, 101), h * 0.6f * frameHash(i, 102))
        drawSpark(c, w * (0.008f + 0.008f * frameHash(i, 103)), Color.hsv(frameHash(i, 104) * 360f, 0.3f, 1f), abs(sin(DCTAU * (t * 2f + frameHash(i, 105)))))
    }
}

// ---------------------------------------------------------------- 9. Kabut Lavender Impian

private fun DrawScope.dcLavenderMist(t: Float, w: Float, h: Float) {
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFFC9B6FF).copy(alpha = 0.34f), 0.55f to Color(0xFFFFB3E1).copy(alpha = 0.16f), 1f to Color.Transparent,
            startY = 0f, endY = h * 0.7f,
        ),
    )
    val cols = listOf(Color(0xFFC9B6FF), Color(0xFFFFB3E1), Color(0xFFA8D8FF), Color(0xFFE2C7FF), Color(0xFFFFD6F0))
    for (k in 0 until 5) {
        val x = w * (dcFr(k * 0.2f + t) * 1.5f - 0.25f)
        dcBlob(Offset(x, h * (0.14f + 0.1f * k)), w * 0.45f, cols[k], 0.22f)
    }
    for (i in 0 until 14) {
        val c = Offset(w * frameHash(i, 111), h * 0.6f * frameHash(i, 112))
        val tint = if (i % 2 == 0) Color.White else Color(0xFFFFC2EA)
        drawSpark(c, w * (0.008f + 0.008f * frameHash(i, 113)), tint, abs(sin(DCTAU * (t * 2f + frameHash(i, 114)))))
    }
}
