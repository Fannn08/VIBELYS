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
import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.ProfileCatalog
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * Tahap 2: 10 bingkai avatar gaya dekorasi Discord dengan nuansa dark / glass / glow. Semuanya digambar dengan kode
 * (tanpa gambar jadi) di kanvas 1.6x foto ([decoOverflow]), jadi partikel boleh keluar dari tepi foto.
 *
 * Aturan gambar (sama seperti bingkai lama di ExclusiveFrames.kt):
 *  - [t] 0..1 berulang tiap 6 detik. Semua frekuensi berupa BILANGAN BULAT, jadi loop mulus tanpa lompatan.
 *  - Jari-jari foto r = min(size) / 3.2. Foto digeser masuk 6% dari tepinya, jadi tepi foto ada di sekitar 0.88r.
 *    Setiap bingkai menggambar cincin dasar gelap/kaca di 0.88r..1.0r supaya tidak ada celah antara foto dan cincin.
 *  - Jangkauan terjauh sekitar 1.4r (kanvas 1.6x = 1.6r dari tengah), jadi tidak terpotong, termasuk di pratinjau pemilih.
 *  - Tidak ada cahaya penuh dari tengah (radial penuh) karena lapisan ini digambar DI ATAS foto dan akan menodainya.
 */

private val DFTAU = (2.0 * PI).toFloat()

internal fun isDiscordFrame(frame: AvatarFrame): Boolean = frame in ProfileCatalog.newFrames

/** Sebarkan ke penggambar bingkai yang tepat. Dipanggil dari AvatarDeco (AvatarFrame.kt). */
internal fun DrawScope.drawDiscordFrame(frame: AvatarFrame, t: Float) {
    when (frame) {
        AvatarFrame.NEON_HALO -> drawNeonHaloDeco(t)
        AvatarFrame.GLASS_RING -> drawGlassRingDeco(t)
        AvatarFrame.CIRCUIT_RING -> drawCircuitRingDeco(t)
        AvatarFrame.VOID_ECLIPSE -> drawVoidEclipseDeco(t)
        AvatarFrame.CRIMSON_THORN -> drawCrimsonThornDeco(t)
        AvatarFrame.FROST_CRYSTAL -> drawFrostCrystalDeco(t)
        AvatarFrame.AURORA_ORBIT -> drawAuroraOrbitDeco(t)
        AvatarFrame.STAR_HALO -> drawStarHaloDeco(t)
        AvatarFrame.PRISM_RING -> drawPrismRingDeco(t)
        AvatarFrame.EMBER_RING -> drawEmberRingDeco(t)
        else -> {}
    }
}

// ---------------------------------------------------------------- pembantu

private fun DrawScope.dfR(): Float = size.minDimension / 3.2f

/** Cincin dasar gelap tembus pandang di 0.88r..1.0r: menutup celah foto-cincin dan memberi kesan kaca gelap. */
private fun DrawScope.dfBacking(c: Offset, r: Float, color: Color, alpha: Float) {
    drawCircle(color.copy(alpha = alpha), radius = r * 0.94f, center = c, style = Stroke(r * 0.13f))
}

/** Busur melingkar bertepi bulat. [start] dalam derajat (0 = jam 3, searah jarum jam). */
private fun DrawScope.dfArc(color: Color, c: Offset, rad: Float, start: Float, sweep: Float, w: Float, alpha: Float = 1f) {
    drawArc(
        color = color, startAngle = start, sweepAngle = sweep, useCenter = false,
        topLeft = Offset(c.x - rad, c.y - rad), size = Size(rad * 2f, rad * 2f),
        alpha = alpha, style = Stroke(w, cap = StrokeCap.Round),
    )
}

/** Pendar berbentuk pita di sekitar cincin berjari-jari [mid] dengan setengah-lebar [half]; transparan di tengah foto. */
private fun DrawScope.dfRingGlow(c: Offset, mid: Float, half: Float, color: Color, alpha: Float) {
    val rad = mid + half
    drawCircle(
        Brush.radialGradient(
            0f to Color.Transparent, ((mid - half) / rad) to Color.Transparent,
            (mid / rad) to color.copy(alpha = alpha.coerceIn(0f, 1f)), 1f to Color.Transparent,
            center = c, radius = rad,
        ),
        radius = rad, center = c,
    )
}

/** Titik cahaya kecil (bukan di tengah foto) yang memudar ke tepi. */
private fun DrawScope.dfDot(p: Offset, rad: Float, color: Color, alpha: Float) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.01f) return
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = a), Color.Transparent), center = p, radius = rad), radius = rad, center = p)
}

/** Denyut halus 0..1 dengan frekuensi bulat [freq] kali per putaran, geser [phase]. */
private fun dfPulse(t: Float, freq: Int, phase: Float = 0f): Float = 0.5f + 0.5f * sin(DFTAU * (t * freq + phase))

/** Bentuk lidah/duri: alas di cincin (jari-jari [r0], lebar sudut [half] derajat), puncak di [r0]+[hgt]. */
private fun DrawScope.dfSpike(c: Offset, r0: Float, deg: Float, half: Float, hgt: Float, lean: Float): Path {
    val b1 = polar(c, r0, deg - half)
    val b2 = polar(c, r0, deg + half)
    val tip = polar(c, r0 + hgt, deg + lean)
    val k1 = polar(c, r0 + hgt * 0.55f, deg - half * 0.8f + lean * 0.5f)
    val k2 = polar(c, r0 + hgt * 0.55f, deg + half * 0.8f + lean * 0.5f)
    return Path().apply {
        moveTo(b1.x, b1.y)
        quadraticBezierTo(k1.x, k1.y, tip.x, tip.y)
        quadraticBezierTo(k2.x, k2.y, b2.x, b2.y)
        close()
    }
}

// ---------------------------------------------------------------- 1. Neon Halo

/** Cincin neon biru-es dengan lingkar luar magenta; dua busur terang berputar berlawanan arah. */
internal fun DrawScope.drawNeonHaloDeco(t: Float) {
    val c = center
    val r = dfR()
    val cyan = Color(0xFF39F3FF)
    val mag = Color(0xFFFF3DDB)
    val pulse = dfPulse(t, 1)
    dfBacking(c, r, Color(0xFF04101A), 0.6f)
    dfRingGlow(c, r * 0.96f, r * 0.28f, cyan, 0.26f + 0.14f * pulse)
    dfRingGlow(c, r * 1.12f, r * 0.16f, mag, 0.20f + 0.10f * pulse)
    drawCircle(cyan.copy(alpha = 0.88f), radius = r * 0.955f, center = c, style = Stroke(r * 0.075f))
    drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 0.955f, center = c, style = Stroke(r * 0.02f))
    drawCircle(mag.copy(alpha = 0.5f + 0.25f * pulse), radius = r * 1.12f, center = c, style = Stroke(r * 0.028f))
    dfArc(mag, c, r * 1.12f, t * 360f, 80f, r * 0.08f, 0.95f)
    dfArc(Color.White, c, r * 1.12f, t * 360f + 28f, 22f, r * 0.04f, 0.9f)
    dfArc(cyan, c, r * 1.12f, 200f - t * 720f, 52f, r * 0.06f, 0.9f)
    for (i in 0 until 4) {
        val p = polar(c, r * 1.12f, t * 360f * 2f + i * 90f + 45f)
        drawCircle(Color.White.copy(alpha = 0.55f + 0.4f * dfPulse(t, 2, i * 0.25f)), radius = r * 0.022f, center = p)
    }
}

// ---------------------------------------------------------------- 2. Liquid Glass Ring

/** Cincin kaca cair tembus pandang: sapuan biru-ungu muda, kilap tajam di tepi, kilau berjalan, dua tetes gelembung. */
internal fun DrawScope.drawGlassRingDeco(t: Float) {
    val c = center
    val r = dfR()
    val ice = Color(0xFF9FD8FF)
    val vio = Color(0xFFD2B4FF)
    dfBacking(c, r, Color(0xFF0A1424), 0.45f)
    dfRingGlow(c, r * 0.96f, r * 0.3f, ice, 0.20f)
    rotate(t * 360f, c) {
        drawCircle(
            Brush.sweepGradient(
                0f to Color.White.copy(alpha = 0.12f), 0.25f to ice.copy(alpha = 0.6f), 0.5f to Color.White.copy(alpha = 0.14f),
                0.75f to vio.copy(alpha = 0.6f), 1f to Color.White.copy(alpha = 0.12f), center = c,
            ),
            radius = r * 0.95f, center = c, style = Stroke(r * 0.12f),
        )
    }
    drawCircle(Color.White.copy(alpha = 0.6f), radius = r * 0.885f, center = c, style = Stroke(r * 0.014f))
    drawCircle(Color.White.copy(alpha = 0.45f), radius = r * 1.012f, center = c, style = Stroke(r * 0.012f))
    // pantulan cahaya diam di kiri-atas + kilau kecil yang berjalan
    dfArc(Color.White, c, r * 0.95f, 200f, 40f, r * 0.035f, 0.85f)
    dfArc(Color.White, c, r * 0.95f, t * 360f, 14f, r * 0.05f, 0.9f)
    for (i in 0 until 2) {
        val p = polar(c, r * (1.14f + 0.03f * sin(DFTAU * (t + i * 0.5f))), 40f + i * 170f + t * 360f)
        drawGlossyBubble(p, r * (0.06f + 0.02f * i), if (i == 0) ice else vio)
    }
}

// ---------------------------------------------------------------- 3. Cyber Circuit Ring

/** Cincin teknologi gelap: ruas biru neon berputar, tanda-tanda ukur yang berdenyut mengelilingi, empat simpul sirkuit. */
internal fun DrawScope.drawCircuitRingDeco(t: Float) {
    val c = center
    val r = dfR()
    val cy = Color(0xFF18E0FF)
    dfBacking(c, r, Color(0xFF06131C), 0.92f)
    dfRingGlow(c, r * 1.0f, r * 0.22f, cy, 0.16f)
    drawCircle(cy.copy(alpha = 0.8f), radius = r * 0.885f, center = c, style = Stroke(r * 0.016f))
    drawCircle(cy.copy(alpha = 0.55f), radius = r * 1.0f, center = c, style = Stroke(r * 0.016f))
    for (k in 0 until 3) dfArc(cy, c, r * 0.94f, t * 360f + k * 120f, 36f, r * 0.05f, 0.95f)
    // tanda ukur: gelombang terang berjalan mengelilingi cincin
    val n = 40
    for (i in 0 until n) {
        val wave = max(0f, sin(DFTAU * (i / n.toFloat() - t)))
        val a = 0.16f + 0.84f * wave * wave
        val deg = i * 360f / n
        drawLine(
            cy.copy(alpha = a), polar(c, r * 1.05f, deg), polar(c, r * (1.10f + 0.08f * wave), deg),
            strokeWidth = r * 0.028f, cap = StrokeCap.Round,
        )
    }
    // empat simpul sirkuit yang berkedip bergantian
    for (k in 0 until 4) {
        val p = polar(c, r * 1.0f, k * 90f + 45f)
        dfDot(p, r * 0.16f, cy, 0.5f * dfPulse(t, 2, k * 0.25f))
        drawCircle(Color.White.copy(alpha = 0.55f + 0.4f * dfPulse(t, 2, k * 0.25f)), radius = r * 0.032f, center = p)
    }
}

// ---------------------------------------------------------------- 4. Void Eclipse

/** Gerhana: cincin hitam pekat berbingkai ungu, sinar korona berdenyut, satu kilau "cincin berlian" yang mengorbit. */
internal fun DrawScope.drawVoidEclipseDeco(t: Float) {
    val c = center
    val r = dfR()
    val vio = Color(0xFFA855FF)
    val lilac = Color(0xFFE2C7FF)
    val pulse = dfPulse(t, 1)
    dfRingGlow(c, r * 1.05f, r * 0.34f, vio, 0.22f + 0.12f * pulse)
    // sinar korona: segitiga tipis yang memanjang-memendek bergantian
    for (i in 0 until 16) {
        val deg = i * 22.5f + t * 360f
        val len = r * (0.14f + 0.14f * dfPulse(t, 2, frameHash(i, 1)))
        val b1 = polar(c, r * 1.0f, deg - 2.6f)
        val b2 = polar(c, r * 1.0f, deg + 2.6f)
        val tip = polar(c, r * 1.0f + len, deg)
        val path = Path().apply { moveTo(b1.x, b1.y); lineTo(tip.x, tip.y); lineTo(b2.x, b2.y); close() }
        drawPath(path, (if (i % 2 == 0) vio else lilac).copy(alpha = 0.55f))
    }
    drawCircle(Color(0xFF04000A).copy(alpha = 0.96f), radius = r * 0.94f, center = c, style = Stroke(r * 0.13f))
    drawCircle(lilac.copy(alpha = 0.7f), radius = r * 0.885f, center = c, style = Stroke(r * 0.014f))
    drawCircle(vio.copy(alpha = 0.9f), radius = r * 1.005f, center = c, style = Stroke(r * 0.022f))
    // kilau cincin berlian
    val g = polar(c, r * 0.95f, t * 360f - 90f)
    dfDot(g, r * 0.3f, Color.White, 0.85f)
    drawSpark(g, r * 0.17f, Color.White, 1f)
}

// ---------------------------------------------------------------- 5. Crimson Thorn

/** Cincin merah tua berduri melengkung, bara berpijar naik dari cincin. */
internal fun DrawScope.drawCrimsonThornDeco(t: Float) {
    val c = center
    val r = dfR()
    val pulse = dfPulse(t, 1)
    dfRingGlow(c, r * 1.05f, r * 0.3f, Color(0xFFFF2A4D), 0.16f + 0.12f * pulse)
    for (i in 0 until 14) {
        val big = i % 2 == 0
        val deg = i * (360f / 14f) + 4f * sin(DFTAU * t + i)
        val lean = if (big) 7f else -7f
        val path = dfSpike(c, r * 0.98f, deg, 7f, r * (if (big) 0.36f else 0.22f), lean)
        drawPath(path, Color(0xFF8A0F26).copy(alpha = 0.96f))
        drawPath(path, Color(0xFFFF4D6D).copy(alpha = 0.7f), style = Stroke(r * 0.012f))
    }
    drawCircle(Color(0xFF2B0009).copy(alpha = 0.96f), radius = r * 0.94f, center = c, style = Stroke(r * 0.13f))
    drawCircle(Color(0xFFFF4D6D).copy(alpha = 0.75f), radius = r * 0.885f, center = c, style = Stroke(r * 0.014f))
    drawCircle(Color(0xFFFF2A4D).copy(alpha = 0.55f + 0.25f * pulse), radius = r * 1.0f, center = c, style = Stroke(r * 0.02f))
    for (i in 0 until 9) {
        val phase = (frameHash(i, 2) + t) % 1f
        val p = polar(c, r * (1.05f + 0.30f * phase), frameHash(i, 3) * 360f + 20f * phase)
        drawCircle(Color(0xFFFF6A3D).copy(alpha = (1f - phase) * 0.9f), radius = r * 0.03f * (1f - 0.5f * phase), center = p)
    }
}

// ---------------------------------------------------------------- 6. Frost Crystal

/** Cincin kaca es dengan sepuluh serpih kristal yang tumbuh keluar dan kilau bintang yang berkelip. */
internal fun DrawScope.drawFrostCrystalDeco(t: Float) {
    val c = center
    val r = dfR()
    val ice = Color(0xFFCFF3FF)
    dfBacking(c, r, Color(0xFF07202E), 0.55f)
    dfRingGlow(c, r * 1.05f, r * 0.3f, Color(0xFF7FDBFF), 0.18f + 0.08f * dfPulse(t, 1))
    for (i in 0 until 10) {
        val deg = i * 36f + (if (i % 2 == 0) 0f else 6f)
        val len = r * (0.16f + 0.14f * frameHash(i, 6))
        val b1 = polar(c, r * 0.99f, deg - 5.5f)
        val b2 = polar(c, r * 0.99f, deg + 5.5f)
        val tip = polar(c, r * 0.99f + len, deg)
        val mid = polar(c, r * 0.99f + len * 0.45f, deg)
        val shard = Path().apply { moveTo(b1.x, b1.y); lineTo(tip.x, tip.y); lineTo(b2.x, b2.y); close() }
        val facet = Path().apply { moveTo(b1.x, b1.y); lineTo(tip.x, tip.y); lineTo(mid.x, mid.y); close() }
        drawPath(shard, ice.copy(alpha = 0.6f))
        drawPath(facet, Color.White.copy(alpha = 0.4f))
        drawPath(shard, Color.White.copy(alpha = 0.85f), style = Stroke(r * 0.01f))
    }
    drawCircle(ice.copy(alpha = 0.65f), radius = r * 0.945f, center = c, style = Stroke(r * 0.07f))
    drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 0.91f, center = c, style = Stroke(r * 0.014f))
    drawCircle(Color.White.copy(alpha = 0.7f), radius = r * 0.985f, center = c, style = Stroke(r * 0.012f))
    for (i in 0 until 6) {
        val p = polar(c, r * (1.22f + 0.08f * frameHash(i, 7)), i * 60f + 30f)
        drawSpark(p, r * (0.07f + 0.05f * frameHash(i, 8)), Color.White, abs(sin(DFTAU * (t + frameHash(i, 4)))))
    }
}

// ---------------------------------------------------------------- 7. Aurora Orbit

/** Cincin pelangi aurora (hijau-ungu-pink) yang berputar pelan, tiga titik cahaya mengorbit dengan ekor. */
internal fun DrawScope.drawAuroraOrbitDeco(t: Float) {
    val c = center
    val r = dfR()
    val teal = Color(0xFF2CFFC6)
    val vio = Color(0xFF7A5CFF)
    val pink = Color(0xFFFF5CC8)
    dfBacking(c, r, Color(0xFF070B1E), 0.55f)
    val sweep = Brush.sweepGradient(0f to teal, 0.33f to vio, 0.66f to pink, 1f to teal, center = c)
    rotate(t * 360f, c) {
        drawCircle(sweep, radius = r * 0.95f, center = c, alpha = 0.28f, style = Stroke(r * 0.24f))
        drawCircle(sweep, radius = r * 0.95f, center = c, style = Stroke(r * 0.085f))
    }
    drawCircle(Color.White.copy(alpha = 0.5f), radius = r * 0.95f, center = c, style = Stroke(r * 0.012f))
    val dots = listOf(teal, vio, pink)
    for (k in 0 until 3) {
        val a = -t * 360f + k * 120f
        dfArc(dots[k], c, r * 1.22f, a, 40f, r * 0.02f, 0.55f)
        val p = polar(c, r * 1.22f, a)
        dfDot(p, r * 0.17f, dots[k], 0.85f)
        drawCircle(Color.White, radius = r * 0.035f, center = p)
    }
}

// ---------------------------------------------------------------- 8. Celestial Starhalo

/** Halo emas tipis bertabur bintang berkelip yang berputar pelan, satu bintang besar bersinar di atas kepala. */
internal fun DrawScope.drawStarHaloDeco(t: Float) {
    val c = center
    val r = dfR()
    val gold = Color(0xFFFFD36B)
    val pale = Color(0xFFFFF1B8)
    dfBacking(c, r, Color(0xFF0B0A18), 0.6f)
    dfRingGlow(c, r * 0.96f, r * 0.26f, gold, 0.22f + 0.10f * dfPulse(t, 1))
    drawCircle(gold.copy(alpha = 0.92f), radius = r * 0.945f, center = c, style = Stroke(r * 0.04f))
    drawCircle(Color.White.copy(alpha = 0.7f), radius = r * 0.945f, center = c, style = Stroke(r * 0.012f))
    drawCircle(gold.copy(alpha = 0.4f), radius = r * 1.07f, center = c, style = Stroke(r * 0.01f))
    for (i in 0 until 9) {
        val deg = i * 40f + t * 360f
        val rad = r * (if (i % 2 == 0) 1.15f else 1.27f)
        drawSpark(polar(c, rad, deg), r * (0.06f + 0.06f * frameHash(i, 9)), pale, 0.3f + 0.7f * abs(sin(DFTAU * (t + frameHash(i, 10)))))
    }
    for (i in 0 until 12) {
        val deg = i * 30f + 15f - t * 360f
        dfDot(polar(c, r * 1.07f, deg), r * 0.05f, Color.White, 0.3f + 0.7f * dfPulse(t, 3, frameHash(i, 11)))
    }
    val top = polar(c, r * 1.25f, -90f)
    dfDot(top, r * 0.24f, gold, 0.55f + 0.25f * dfPulse(t, 1))
    drawSpark(top, r * (0.13f + 0.03f * dfPulse(t, 1)), pale, 1f)
}

// ---------------------------------------------------------------- 9. Holo Prism Ring

/** Cincin holografik pelangi pastel yang berputar, dengan pantulan kaca putih dan kilau-kilau kecil. */
internal fun DrawScope.drawPrismRingDeco(t: Float) {
    val c = center
    val r = dfR()
    dfBacking(c, r, Color(0xFF0A0A16), 0.5f)
    val rainbow = Brush.sweepGradient(
        0f to Color.hsv(320f, 0.55f, 1f), 0.2f to Color.hsv(260f, 0.55f, 1f), 0.4f to Color.hsv(190f, 0.55f, 1f),
        0.6f to Color.hsv(140f, 0.55f, 1f), 0.8f to Color.hsv(50f, 0.55f, 1f), 1f to Color.hsv(320f, 0.55f, 1f), center = c,
    )
    rotate(t * 360f, c) {
        drawCircle(rainbow, radius = r * 0.95f, center = c, alpha = 0.3f, style = Stroke(r * 0.24f))
        drawCircle(rainbow, radius = r * 0.95f, center = c, style = Stroke(r * 0.10f))
    }
    drawCircle(Color.White.copy(alpha = 0.55f), radius = r * 0.895f, center = c, style = Stroke(r * 0.012f))
    drawCircle(Color.White.copy(alpha = 0.45f), radius = r * 1.0f, center = c, style = Stroke(r * 0.012f))
    dfArc(Color.White, c, r * 0.96f, 205f, 55f, r * 0.03f, 0.8f)
    for (i in 0 until 5) {
        val p = polar(c, r * 1.07f, i * 72f + 20f - t * 360f)
        drawSpark(p, r * (0.06f + 0.04f * frameHash(i, 12)), Color.White, abs(sin(DFTAU * (t * 2f + frameHash(i, 13)))))
    }
}

// ---------------------------------------------------------------- 10. Ember Phoenix Ring

/** Cincin api emas-jingga-merah: dua belas lidah api berkedip, bara-bara kecil naik dan padam. */
internal fun DrawScope.drawEmberRingDeco(t: Float) {
    val c = center
    val r = dfR()
    val gold = Color(0xFFFFC857)
    val orange = Color(0xFFFF6A1A)
    val red = Color(0xFFD62800)
    dfRingGlow(c, r * 1.08f, r * 0.34f, orange, 0.22f + 0.12f * dfPulse(t, 2))
    for (i in 0 until 12) {
        val flick = dfPulse(t, 2, frameHash(i, 5))
        val hgt = r * (0.14f + 0.17f * flick)
        val deg = i * 30f
        val sway = 5f * sin(DFTAU * t + i)
        drawPath(dfSpike(c, r * 0.99f, deg, 9f, hgt, sway), orange.copy(alpha = 0.88f))
        drawPath(dfSpike(c, r * 0.99f, deg, 5.5f, hgt * 0.6f, sway), gold.copy(alpha = 0.92f))
    }
    dfBacking(c, r, Color(0xFF1C0500), 0.9f)
    val fire = Brush.sweepGradient(0f to gold, 0.25f to orange, 0.5f to red, 0.75f to orange, 1f to gold, center = c)
    rotate(t * 360f, c) {
        drawCircle(fire, radius = r * 0.95f, center = c, style = Stroke(r * 0.10f))
    }
    drawCircle(Color.White.copy(alpha = 0.35f), radius = r * 0.95f, center = c, style = Stroke(r * 0.012f))
    for (i in 0 until 10) {
        val phase = (frameHash(i, 14) + t) % 1f
        val p = polar(c, r * (1.05f + 0.32f * phase), frameHash(i, 15) * 360f + 14f * sin(DFTAU * phase + i))
        drawCircle(gold.copy(alpha = (1f - phase) * 0.95f), radius = r * 0.028f * (1f - 0.6f * phase), center = p)
    }
}
