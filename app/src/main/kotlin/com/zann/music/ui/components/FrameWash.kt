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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.ProfileCover
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** Jenis lapisan "tembus" yang bisa digambar di Beranda. */
/** [theme] >= 0 = salah satu dari 10 sampul fase 3 (indeks ke [themeWashes]); gambarnya satu fungsi umum [drawThemeWash]. */
private enum class Wash(val secs: Float, val theme: Int = -1, val disc: Int = -1) {
    SAKURA(12f), GOLD(10f), STORM(9f), CUTE(12f), GOTHIC(14f), GHOST(12f),
    AURORA(14f, 0), OCEAN(12f, 1), GALAXY(16f, 2), SNOWMOON(14f, 3), NEONCITY(9f, 4),
    FIREFLYFOREST(14f, 5), VOLCANO(10f, 6), MATRIX(8f, 7), DEEPSEA(14f, 8), ROYALGOLD(12f, 9),
    // Tahap 2, bingkai: lapisan tipis satu warna (indeks 10..19 ke [themeWashes]), mengikuti warna bingkainya.
    F_NEONHALO(12f, 10), F_GLASSRING(12f, 11), F_CIRCUITRING(10f, 12), F_VOIDECLIPSE(14f, 13), F_CRIMSONTHORN(12f, 14),
    F_FROSTCRYSTAL(14f, 15), F_AURORAORBIT(14f, 16), F_STARHALO(12f, 17), F_PRISMRING(12f, 18), F_EMBERRING(12f, 19),
    // Tahap 2, sampul: adegan penuh (indeks 0..9 ke [drawDiscordCover] di DiscordCovers.kt).
    TWILIGHTPEAK(14f, disc = 0), GLASSWAVE(12f, disc = 1), CYBERGRID(10f, disc = 2), BLACKHOLE(16f, disc = 3),
    SAKURANIGHT(14f, disc = 4), CRIMSONMOON(14f, disc = 5), ICECAVE(12f, disc = 6), STARGAZER(10f, disc = 7),
    HOLOPRISM(12f, disc = 8), LAVENDERMIST(14f, disc = 9),
}

private fun washOf(frame: AvatarFrame): Wash? = when (frame) {
    AvatarFrame.NONE -> null
    AvatarFrame.SAKURA_BLOOM -> Wash.SAKURA
    AvatarFrame.ROSEGOLD -> Wash.GOLD
    AvatarFrame.STORM -> Wash.STORM
    AvatarFrame.CUTE -> Wash.CUTE
    AvatarFrame.GOTHIC -> Wash.GOTHIC
    AvatarFrame.GHOST -> Wash.GHOST
    AvatarFrame.NEON_HALO -> Wash.F_NEONHALO
    AvatarFrame.GLASS_RING -> Wash.F_GLASSRING
    AvatarFrame.CIRCUIT_RING -> Wash.F_CIRCUITRING
    AvatarFrame.VOID_ECLIPSE -> Wash.F_VOIDECLIPSE
    AvatarFrame.CRIMSON_THORN -> Wash.F_CRIMSONTHORN
    AvatarFrame.FROST_CRYSTAL -> Wash.F_FROSTCRYSTAL
    AvatarFrame.AURORA_ORBIT -> Wash.F_AURORAORBIT
    AvatarFrame.STAR_HALO -> Wash.F_STARHALO
    AvatarFrame.PRISM_RING -> Wash.F_PRISMRING
    AvatarFrame.EMBER_RING -> Wash.F_EMBERRING
}

private fun washOf(cover: ProfileCover): Wash? = when (cover) {
    ProfileCover.NONE -> null
    ProfileCover.SAKURA -> Wash.SAKURA
    ProfileCover.THUNDER -> Wash.STORM
    ProfileCover.CUTE -> Wash.CUTE
    ProfileCover.GOTHIC -> Wash.GOTHIC
    ProfileCover.GHOST -> Wash.GHOST
    ProfileCover.AURORA -> Wash.AURORA
    ProfileCover.OCEAN -> Wash.OCEAN
    ProfileCover.GALAXY -> Wash.GALAXY
    ProfileCover.SNOWMOON -> Wash.SNOWMOON
    ProfileCover.NEONCITY -> Wash.NEONCITY
    ProfileCover.FIREFLYFOREST -> Wash.FIREFLYFOREST
    ProfileCover.VOLCANO -> Wash.VOLCANO
    ProfileCover.MATRIX -> Wash.MATRIX
    ProfileCover.DEEPSEA -> Wash.DEEPSEA
    ProfileCover.ROYALGOLD -> Wash.ROYALGOLD
    ProfileCover.TWILIGHTPEAK -> Wash.TWILIGHTPEAK
    ProfileCover.GLASSWAVE -> Wash.GLASSWAVE
    ProfileCover.CYBERGRID -> Wash.CYBERGRID
    ProfileCover.BLACKHOLE -> Wash.BLACKHOLE
    ProfileCover.SAKURANIGHT -> Wash.SAKURANIGHT
    ProfileCover.CRIMSONMOON -> Wash.CRIMSONMOON
    ProfileCover.ICECAVE -> Wash.ICECAVE
    ProfileCover.STARGAZER -> Wash.STARGAZER
    ProfileCover.HOLOPRISM -> Wash.HOLOPRISM
    ProfileCover.LAVENDERMIST -> Wash.LAVENDERMIST
}

/**
 * Bingkai/sampul eksklusif "tembus" ke Beranda: lapisan di atas isi layar yang ramai dan hidup, tidak menangkap sentuhan.
 * SEMUA bingkai dan sampul eksklusif ikut tembus (bukan hanya sakura):
 * - Sakura: hujan kelopak + hati melayang.      - Rose Gold: kilau emas berkedip.
 * - Badai: hujan deras + kilat menyambar.       - Imut: gelembung mengkilap + hati.
 * - Gotik: kabut ungu + kelelawar terbang.      - Hantu: kabut hijau + abu + mata berkedip.
 * Kalau bingkai dan sampul berbeda tema, keduanya tampil bersamaan.
 */
@Composable
fun FrameWash(frame: AvatarFrame, cover: ProfileCover, modifier: Modifier = Modifier, strength: Float = 1f) {
    val kinds = listOfNotNull(washOf(frame), washOf(cover)).distinct()
    if (kinds.isEmpty()) return
    val t by rememberInfiniteTransition(label = "frameWash").animateFloat(
        0f, 1f, infiniteRepeatable(tween((kinds.maxOf { it.secs } * 1000).toInt(), easing = LinearEasing), RepeatMode.Restart), label = "frameWashT",
    )
    Canvas(modifier.alpha(strength.coerceIn(0f, 1f))) {
        for (k in kinds) {
            // Tiap jenis berputar pada kecepatannya sendiri walau berbagi satu jam.
            val tt = (t * (kinds.maxOf { it.secs } / k.secs)) % 1f
            when (k) {
                Wash.SAKURA -> drawSakuraWash(tt, size.width, size.height)
                Wash.GOLD -> drawGoldWash(tt, size.width, size.height)
                Wash.STORM -> drawStormWash(tt, size.width, size.height)
                Wash.CUTE -> drawCuteWash(tt, size.width, size.height)
                Wash.GOTHIC -> drawGothicWash(tt, size.width, size.height)
                Wash.GHOST -> drawGhostWash(tt, size.width, size.height)
                else -> if (k.disc >= 0) drawDiscordCover(k.disc, tt, size.width, size.height) else drawThemeWash(k.theme, tt, size.width, size.height)
            }
        }
    }
}

private fun fr1(x: Float): Float = x - floor(x)

/** Badai: gelap-ungu di atas, hujan deras, kilat menyambar tiga kali per putaran. */
private fun DrawScope.drawStormWash(t: Float, w: Float, h: Float) {
    val slot = floor(t * 3f).toInt()
    val local = t * 3f - slot
    val flash = (1f - local * 9f).coerceIn(0f, 1f)
    drawRect(Brush.verticalGradient(listOf(Color(0xFF1C1034).copy(alpha = 0.30f + 0.15f * flash), Color.Transparent), endY = h * 0.55f))
    for (i in 0 until 34) {
        val f = fr1(fr1(i * 0.381f) + t * 4f)
        val x = w * fr1(i * 0.713f) - f * w * 0.06f
        val y = f * h * 1.1f - h * 0.05f
        drawLine(Color(0xFFB9C8FF).copy(alpha = 0.32f), Offset(x, y), Offset(x - w * 0.018f, y + h * 0.045f), strokeWidth = w * 0.0035f)
    }
    if (flash > 0.05f) {
        val x0 = w * (0.2f + 0.6f * fr1(slot * 0.618f))
        val path = Path().apply {
            moveTo(x0, 0f)
            var x = x0
            for (s in 1..9) {
                x += (fr1(slot * 3.1f + s * 1.7f) - 0.5f) * w * 0.12f
                lineTo(x, h * 0.07f * s)
            }
        }
        drawPath(path, Color(0xFFBFA6FF).copy(alpha = 0.55f * flash), style = Stroke(w * 0.012f, cap = StrokeCap.Round))
        drawPath(path, Color.White.copy(alpha = flash), style = Stroke(w * 0.004f, cap = StrokeCap.Round))
        drawRect(Color.White.copy(alpha = 0.10f * flash))
    }
}

/** Imut: gelembung mengkilap dan hati naik pelan, semburat pastel di atas. */
private fun DrawScope.drawCuteWash(t: Float, w: Float, h: Float) {
    val twoPi = 2f * PI.toFloat()
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFB3DE).copy(alpha = 0.16f), Color.Transparent), endY = h * 0.45f))
    for (i in 0 until 18) {
        val f = fr1(fr1(i * 0.531f) + t)
        val y = h * (1.05f - f * 1.15f)
        val x = w * fr1(i * 0.237f) + sin(t * twoPi + i) * w * 0.03f
        if (i % 3 == 0) {
            drawHeart(Offset(x, y), w * 0.03f, Color(0xFFFF6FAE).copy(alpha = 0.85f))
        } else {
            val tint = when (i % 4) { 0 -> Color(0xFFFF9CCB); 1 -> Color(0xFFB9A6FF); 2 -> Color(0xFF9EF0DD); else -> Color(0xFFFFE28A) }
            drawGlossyBubble(Offset(x, y), w * (0.018f + 0.016f * fr1(i * 0.9f)), tint)
        }
    }
}

/** Gotik: kabut ungu bergeser di bawah, cahaya bulan di atas, kelelawar terbang melintas. */
private fun DrawScope.drawGothicWash(t: Float, w: Float, h: Float) {
    val twoPi = 2f * PI.toFloat()
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFE7D9FF).copy(alpha = 0.22f), Color.Transparent), center = Offset(w * 0.82f, h * 0.06f), radius = w * 0.7f),
        radius = w * 0.7f, center = Offset(w * 0.82f, h * 0.06f),
    )
    for (k in 0 until 3) {
        val x = w * (fr1(k * 0.33f + t) * 1.4f - 0.2f)
        val y = h * (0.82f + k * 0.07f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF9B6BD6).copy(alpha = 0.26f), Color.Transparent), center = Offset(x, y), radius = h * 0.3f), radius = h * 0.3f, center = Offset(x, y))
    }
    for (i in 0 until 6) {
        val x = w * (fr1(i * 0.19f + t * (1 + i % 2)) * 1.2f - 0.1f)
        val y = h * (0.06f + 0.45f * fr1(i * 0.43f)) + sin(t * twoPi + i) * h * 0.015f
        val flap = (sin(t * twoPi * 6f + i) + 1f) / 2f
        drawPath(batPath(Offset(x, y), w * (0.035f + 0.02f * fr1(i * 0.77f)), flap), Color(0xFF07000F).copy(alpha = 0.85f))
    }
}

/** Hantu: pita kabut hijau, mata berkedip pelan, abu turun. */
private fun DrawScope.drawGhostWash(t: Float, w: Float, h: Float) {
    val twoPi = 2f * PI.toFloat()
    for (k in 0 until 5) {
        val dir = if (k % 2 == 0) 1f else -1f
        val x = w * (fr1(k * 0.2f + t * dir) * 1.4f - 0.2f)
        val y = h * (0.12f + k * 0.2f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFBDFFE3).copy(alpha = 0.16f), Color.Transparent), center = Offset(x, y), radius = w * 0.5f), radius = w * 0.5f, center = Offset(x, y))
    }
    for (i in 0 until 3) {
        val blink = fr1(t * 2f + i * 0.33f)
        val a = if (blink > 0.85f) (1f - blink) * 6f else 0.10f
        val cx = w * (0.2f + 0.3f * i)
        val cy = h * (0.18f + 0.25f * i)
        for (dx in listOf(-w * 0.025f, w * 0.025f)) {
            drawCircle(Color(0xFFB8FFE0).copy(alpha = a.coerceIn(0f, 1f) * 0.3f), radius = w * 0.03f, center = Offset(cx + dx, cy))
            drawCircle(Color(0xFFE8FFF4).copy(alpha = a.coerceIn(0f, 1f)), radius = w * 0.008f, center = Offset(cx + dx, cy))
        }
    }
    for (i in 0 until 18) {
        val f = fr1(fr1(i * 0.413f) + t * 2f)
        val x = w * fr1(i * 0.677f) + sin(t * twoPi + i) * w * 0.02f
        drawCircle(Color(0xFFD9FFF0).copy(alpha = 0.4f), radius = w * 0.004f, center = Offset(x, f * h))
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


/** Resep lapisan tembus untuk 10 sampul baru: warna cahaya atas + jenis partikel (0 hanyut-bersinar, 1 naik, 2 jatuh, 3 hujan garis, 4 berkelip). */
private class ThemeWash(val tint: Color, val dust: Color, val mode: Int, val count: Int)

private val themeWashes: List<ThemeWash> = listOf(
    ThemeWash(Color(0xFF3DFFB5), Color(0xFFB9FFE6), 0, 8),   // aurora
    ThemeWash(Color(0xFFFF8A5A), Color(0xFFFFE9B0), 1, 14),  // laut senja
    ThemeWash(Color(0xFF7C5CFF), Color(0xFFFFFFFF), 4, 22),  // galaksi
    ThemeWash(Color(0xFFBFD7FF), Color(0xFFFFFFFF), 2, 30),  // salju
    ThemeWash(Color(0xFFFF2BD6), Color(0xFF00F0FF), 3, 26),  // kota neon
    ThemeWash(Color(0xFFB6F36B), Color(0xFFE8FF8A), 0, 14),  // kunang-kunang
    ThemeWash(Color(0xFFFF4D1A), Color(0xFFFFB347), 1, 24),  // gunung api
    ThemeWash(Color(0xFF00FF7F), Color(0xFF00FF7F), 3, 28),  // kode hijau
    ThemeWash(Color(0xFF3FA9FF), Color(0xFFFFFFFF), 1, 20),  // laut dalam
    ThemeWash(Color(0xFFFFC857), Color(0xFFFFF1A8), 4, 26),  // emas
    // Tahap 2: lapisan tipis untuk 10 bingkai baru (indeks 10..19, urutan sama dengan ProfileCatalog.newFrames)
    ThemeWash(Color(0xFF39F3FF), Color(0xFFFF3DDB), 4, 18),  // neon halo
    ThemeWash(Color(0xFF9FD8FF), Color(0xFFFFFFFF), 0, 10),  // liquid glass
    ThemeWash(Color(0xFF18E0FF), Color(0xFF18E0FF), 3, 18),  // cyber circuit
    ThemeWash(Color(0xFFA855FF), Color(0xFFE2C7FF), 0, 10),  // void eclipse
    ThemeWash(Color(0xFFFF2A4D), Color(0xFFFF6A3D), 1, 18),  // crimson thorn
    ThemeWash(Color(0xFF7FDBFF), Color(0xFFFFFFFF), 2, 22),  // frost crystal
    ThemeWash(Color(0xFF2CFFC6), Color(0xFFFF5CC8), 0, 12),  // aurora orbit
    ThemeWash(Color(0xFFFFD36B), Color(0xFFFFF1B8), 4, 22),  // starhalo
    ThemeWash(Color(0xFFFF5CC8), Color(0xFF9FF3FF), 4, 18),  // prism
    ThemeWash(Color(0xFFFF6A1A), Color(0xFFFFC857), 1, 22),  // ember
)

private fun DrawScope.drawThemeWash(theme: Int, t: Float, w: Float, h: Float) {
    val th = themeWashes.getOrNull(theme) ?: return
    val twoPi = 2f * PI.toFloat()
    drawRect(Brush.verticalGradient(listOf(th.tint.copy(alpha = 0.14f), Color.Transparent), endY = h * 0.45f))
    for (i in 0 until th.count) {
        val sp = 1 + i % 2
        val f = fr1(fr1(i * 0.618f) + t * sp)
        val bx = w * fr1(i * 0.381f + 0.13f)
        when (th.mode) {
            0 -> { // hanyut bersinar
                val x = bx + sin((t * sp + i * 0.17f) * twoPi) * w * 0.05f
                val y = h * (0.15f + 0.7f * fr1(i * 0.277f)) + cos((t * sp + i * 0.11f) * twoPi) * h * 0.03f
                val a = 0.25f + 0.75f * kotlin.math.abs(sin((t * 2f + i * 0.13f) * twoPi))
                val r = w * (0.02f + 0.02f * fr1(i * 0.9f))
                drawCircle(Brush.radialGradient(listOf(th.dust.copy(alpha = 0.55f * a), Color.Transparent), Offset(x, y), r), r, Offset(x, y))
            }
            1 -> { // naik
                val y = h * (1.05f - f * 1.1f)
                drawCircle(th.dust.copy(alpha = 0.55f * (1f - f)), w * 0.006f * (1f + fr1(i * 0.7f)), Offset(bx + sin((f * 2f + i) * twoPi) * w * 0.02f, y))
            }
            2 -> { // jatuh
                drawCircle(th.dust.copy(alpha = 0.75f), w * 0.005f * (0.7f + fr1(i * 0.9f)), Offset(bx + sin((f * 2f + i) * twoPi) * w * 0.02f, f * h * 1.05f))
            }
            3 -> { // hujan garis
                val y = f * h * 1.1f
                val c = if (i % 2 == 0) th.tint else th.dust
                drawLine(c.copy(alpha = 0.35f), Offset(bx, y), Offset(bx - w * 0.01f, y + h * 0.05f), strokeWidth = w * 0.003f)
            }
            else -> { // berkelip
                val a = kotlin.math.abs(sin((t * 3f + i * 0.21f) * twoPi))
                drawCircle(th.dust.copy(alpha = 0.85f * a), w * 0.005f * (0.7f + fr1(i * 0.9f)), Offset(bx, h * fr1(i * 0.457f + 0.07f)))
            }
        }
    }
}
