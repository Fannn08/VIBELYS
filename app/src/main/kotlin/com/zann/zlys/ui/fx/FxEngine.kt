package com.zann.zlys.ui.fx

import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = 6.2831855f

/** Bentuk partikel. Tiap efek profil memakai bentuk dan gerak sendiri. */
internal enum class PShape {
    DOT, GLOW, STAR, PETAL, RECT, HEART, FLAKE, STREAK, BUBBLE, NOTE,
    // Bentuk untuk animasi aura: asap lembut, kaca cair, debu, percikan listrik, sirkuit, api, serpihan es, petir tipis,
    // riak berdenyut, dan garis kecepatan.
    SMOKE, GLASS, DUST, SPARK, CIRCUIT, FLAME, SHARD, BOLT, RIPPLE, WARP,
    // Seram dan lucu: kelelawar, mata iblis, jejak kucing.
    BAT, EYE, PAW,
}

/**
 * Gaya gerak satu efek. [dx]/[dy] = jarak tempuh partikel per siklus (pecahan lebar/tinggi layar, + ke kanan/bawah),
 * [sway] = goyang samping (dp), [size] = ukuran dasar (dp), [cycles] = berapa siklus per putaran waktu,
 * [wash] = kabut warna latar (0 = tanpa kabut).
 */
internal class FxStyle(
    val shape: PShape,
    val count: Int,
    val dx: Float,
    val dy: Float,
    val sway: Float,
    val size: Float,
    val cycles: Int,
    val twinkle: Boolean = false,
    val spin: Boolean = false,
    val wash: Float = 0f,
    /** Bentuk kedua yang dicampur (tiap partikel ke-3) supaya aura tidak monoton. */
    val alt: PShape? = null,
    val altScale: Float = 1f,
)

private val NoFx = FxStyle(PShape.DOT, 0, 0f, 0f, 0f, 0f, 1)

internal fun fxStyle(fx: ProfileFx): FxStyle = when (fx) {
    ProfileFx.NONE -> NoFx
    ProfileFx.LIQUIDGLASS -> FxStyle(PShape.GLASS, 16, 0.06f, -0.35f, 22f, 46f, 1, wash = 0.22f, alt = PShape.GLOW, altScale = 1.7f)
    ProfileFx.GLITCHSPARK -> FxStyle(PShape.SPARK, 34, 0.10f, 0.05f, 4f, 16f, 5, twinkle = true, wash = 0.10f, alt = PShape.RECT, altScale = 0.5f)
    ProfileFx.VELVETSMOKE -> FxStyle(PShape.SMOKE, 10, 0.12f, -0.12f, 40f, 110f, 1, wash = 0.28f)
    ProfileFx.GOLDDUST -> FxStyle(PShape.DUST, 56, 0.03f, -0.07f, 12f, 3f, 1, twinkle = true, wash = 0.10f)
    ProfileFx.CIRCUIT -> FxStyle(PShape.CIRCUIT, 26, 0.25f, 0f, 0f, 22f, 2, twinkle = true, wash = 0.12f)
    ProfileFx.CRIMSONFLAME -> FxStyle(PShape.FLAME, 26, 0.05f, -0.55f, 16f, 20f, 2, wash = 0.26f)
    ProfileFx.FROSTSHARDS -> FxStyle(PShape.SHARD, 30, -0.06f, 1f, 18f, 9f, 2, twinkle = true, spin = true, wash = 0.10f)
    ProfileFx.VOIDSHADOW -> FxStyle(PShape.SMOKE, 12, 0.05f, 0.08f, 34f, 130f, 1, wash = 0.40f)
    ProfileFx.NEONPULSE -> FxStyle(PShape.RIPPLE, 9, 0f, 0f, 0f, 90f, 1, wash = 0.14f)
    ProfileFx.STARFIELD -> FxStyle(PShape.STAR, 60, 0.015f, -0.01f, 3f, 3.6f, 1, twinkle = true, wash = 0.08f)
    ProfileFx.INDIGOSTORM -> FxStyle(PShape.BOLT, 7, 0.02f, 0f, 0f, 70f, 3, twinkle = true, wash = 0.34f)
    ProfileFx.RAINDROP -> FxStyle(PShape.RIPPLE, 26, 0f, 0f, 0f, 26f, 2, wash = 0.06f)
    ProfileFx.WARP -> FxStyle(PShape.WARP, 44, 0f, -1.2f, 0f, 38f, 5, wash = 0.06f)
    ProfileFx.SOLARFLARE -> FxStyle(PShape.GLOW, 14, 0.05f, -0.05f, 30f, 95f, 1, wash = 0.36f, alt = PShape.DUST, altScale = 0.05f)
    ProfileFx.BLOODRAIN -> FxStyle(PShape.STREAK, 40, -0.05f, 1.1f, 0f, 26f, 5, wash = 0.30f)
    ProfileFx.BATSWARM -> FxStyle(PShape.BAT, 16, 0.55f, -0.12f, 30f, 17f, 2, wash = 0.22f)
    ProfileFx.GHOSTFOG -> FxStyle(PShape.SMOKE, 12, 0.10f, -0.06f, 40f, 120f, 1, twinkle = true, wash = 0.30f, alt = PShape.EYE, altScale = 0.13f)
    ProfileFx.HELLFIRE -> FxStyle(PShape.FLAME, 38, 0.04f, -0.7f, 18f, 28f, 3, wash = 0.40f, alt = PShape.DOT, altScale = 0.12f)
    ProfileFx.DEMONEYES -> FxStyle(PShape.EYE, 12, 0.01f, 0f, 3f, 20f, 1, twinkle = true, wash = 0.35f, alt = PShape.SMOKE, altScale = 4f)
    ProfileFx.SOULS -> FxStyle(PShape.GLOW, 20, 0.12f, -0.30f, 46f, 20f, 1, twinkle = true, wash = 0.22f, alt = PShape.FLAME, altScale = 0.7f)
    ProfileFx.PINKHEARTS -> FxStyle(PShape.HEART, 34, 0.08f, -0.9f, 22f, 9f, 2, wash = 0.20f, alt = PShape.STAR, altScale = 0.7f)
    ProfileFx.SAKURAPINK -> FxStyle(PShape.PETAL, 44, 0.35f, 1f, 28f, 8f, 3, spin = true, wash = 0.16f)
    ProfileFx.CANDYBUBBLE -> FxStyle(PShape.BUBBLE, 26, 0.05f, -0.7f, 18f, 12f, 2, wash = 0.24f, alt = PShape.HEART, altScale = 0.7f)
    ProfileFx.PINKSPARKLE -> FxStyle(PShape.STAR, 50, 0.05f, -0.1f, 8f, 7f, 2, twinkle = true, spin = true, wash = 0.28f, alt = PShape.GLOW, altScale = 3f)
    ProfileFx.CATPAWS -> FxStyle(PShape.PAW, 18, 0.10f, -0.35f, 10f, 13f, 2, wash = 0.16f, alt = PShape.HEART, altScale = 0.6f)
    ProfileFx.SIGNATURE -> FxStyle(PShape.STAR, 40, 0.06f, -0.22f, 14f, 8f, 3, twinkle = true, spin = true, wash = 0.30f, alt = PShape.GLOW, altScale = 3.2f)
    ProfileFx.AURORA -> FxStyle(PShape.SMOKE, 9, 0.08f, -0.05f, 50f, 120f, 1, wash = 0.34f, alt = PShape.GLOW, altScale = 1.5f)
    ProfileFx.SUNSETHAZE -> FxStyle(PShape.GLOW, 12, 0.04f, -0.03f, 40f, 100f, 1, wash = 0.36f)
    ProfileFx.LAVENDERDREAM -> FxStyle(PShape.GLOW, 18, 0.05f, -0.2f, 26f, 22f, 1, twinkle = true, wash = 0.24f, alt = PShape.STAR, altScale = 0.6f)
    ProfileFx.MIDNIGHTRAIN -> FxStyle(PShape.STREAK, 36, -0.04f, 1f, 0f, 22f, 4, wash = 0.18f)
    ProfileFx.COSMICDUST -> FxStyle(PShape.DUST, 70, 0.02f, -0.04f, 10f, 3f, 1, twinkle = true, wash = 0.16f, alt = PShape.STAR, altScale = 1.2f)
    ProfileFx.GOLDRAIN -> FxStyle(PShape.STREAK, 34, 0f, 0.9f, 2f, 20f, 4, wash = 0.14f)
    ProfileFx.EMERALDMIST -> FxStyle(PShape.SMOKE, 11, 0.1f, -0.08f, 36f, 110f, 1, wash = 0.30f, alt = PShape.DUST, altScale = 0.04f)
    ProfileFx.ROSEPETALS -> FxStyle(PShape.PETAL, 52, 0.45f, 1f, 32f, 9f, 3, spin = true, wash = 0.20f)
    ProfileFx.MOONLIGHT -> FxStyle(PShape.GLOW, 12, 0.02f, -0.04f, 28f, 70f, 1, wash = 0.30f, alt = PShape.STAR, altScale = 0.05f)
    ProfileFx.FIREFLY -> FxStyle(PShape.GLOW, 24, 0.05f, -0.12f, 40f, 14f, 1, twinkle = true, wash = 0.12f)
    ProfileFx.SOFTSNOW -> FxStyle(PShape.FLAKE, 56, 0.06f, 1f, 22f, 7f, 2, wash = 0.10f)
    ProfileFx.CHERRYGLITCH -> FxStyle(PShape.SPARK, 36, 0.12f, 0.04f, 4f, 14f, 5, twinkle = true, wash = 0.16f, alt = PShape.RECT, altScale = 0.5f)
    ProfileFx.OCEANBUBBLE -> FxStyle(PShape.BUBBLE, 30, 0.04f, -0.8f, 22f, 14f, 2, wash = 0.24f)
    ProfileFx.PURPLEHAZE -> FxStyle(PShape.SMOKE, 12, 0.1f, -0.1f, 42f, 125f, 1, wash = 0.38f)
    ProfileFx.ELECTRICARC -> FxStyle(PShape.BOLT, 8, 0.02f, 0f, 0f, 64f, 3, twinkle = true, wash = 0.30f)
    ProfileFx.MATCHADRIFT -> FxStyle(PShape.PETAL, 40, 0.35f, 0.9f, 26f, 8f, 3, spin = true, wash = 0.14f)
    ProfileFx.COTTONCANDY -> FxStyle(PShape.SMOKE, 10, 0.08f, -0.06f, 36f, 100f, 1, wash = 0.30f, alt = PShape.BUBBLE, altScale = 0.13f)
    ProfileFx.NEONGRID -> FxStyle(PShape.CIRCUIT, 28, 0.22f, 0f, 0f, 20f, 2, twinkle = true, wash = 0.12f)
    ProfileFx.GALAXYSWIRL -> FxStyle(PShape.STAR, 64, 0.02f, -0.02f, 3f, 3.6f, 1, twinkle = true, spin = true, wash = 0.26f, alt = PShape.GLOW, altScale = 3f)
    ProfileFx.DREAMYPEARL -> FxStyle(PShape.GLASS, 14, 0.05f, -0.3f, 22f, 44f, 1, wash = 0.20f, alt = PShape.GLOW, altScale = 1.6f)
}

/** Waktu animasi 0..1 yang berulang tiap 24 detik. Dibaca di fase gambar supaya tidak memicu recomposition. */
@Composable
internal fun rememberFxTime(label: String = "fxTime"): State<Float> =
    rememberInfiniteTransition(label = label).animateFloat(
        0f, 1f, infiniteRepeatable(tween(24000, easing = LinearEasing)), label = "${label}T",
    )

private fun fr(i: Int, k: Int): Float = (i * 0.6180339f * (k + 1)) % 1f

private fun wrap(v: Float, m: Float): Float {
    if (m <= 0f) return v
    val r = v % m
    return if (r < 0f) r + m else r
}

private val shapePath = Path()
private val notePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
    textAlign = android.graphics.Paint.Align.CENTER
}

private fun DrawScope.drawShape(
    shape: PShape, c: Offset, r: Float, col: Color, a: Float, rot: Float, vx: Float, vy: Float, i: Int, ph: Float = 0.5f,
) {
    if (a <= 0.01f) return
    val d = density
    when (shape) {
        PShape.DOT -> {
            drawCircle(col.copy(alpha = 0.22f * a), r * 3f, c)
            drawCircle(col.copy(alpha = a), r, c)
        }
        PShape.GLOW -> drawCircle(
            Brush.radialGradient(listOf(col.copy(alpha = 0.55f * a), col.copy(alpha = 0.18f * a), Color.Transparent), c, r),
            radius = r, center = c,
        )
        PShape.STAR -> {
            drawCircle(col.copy(alpha = 0.16f * a), r * 1.9f, c)
            shapePath.reset()
            for (k in 0 until 8) {
                val ang = k * (PI.toFloat() / 4f) - PI.toFloat() / 2f
                val rr = if (k % 2 == 0) r else r * 0.26f
                val x = c.x + cos(ang) * rr
                val y = c.y + sin(ang) * rr
                if (k == 0) shapePath.moveTo(x, y) else shapePath.lineTo(x, y)
            }
            shapePath.close()
            rotate(rot, c) { drawPath(shapePath, col.copy(alpha = a)) }
            drawCircle(Color.White.copy(alpha = 0.9f * a), r * 0.18f, c)
        }
        PShape.PETAL -> rotate(rot, c) {
            drawOval(col.copy(alpha = 0.9f * a), Offset(c.x - r * 1.5f, c.y - r * 0.55f), Size(r * 3f, r * 1.1f))
        }
        PShape.RECT -> rotate(rot, c) {
            drawRect(col.copy(alpha = 0.92f * a), Offset(c.x - r, c.y - r * 0.6f), Size(r * 2f, r * 1.2f))
        }
        PShape.HEART -> {
            shapePath.reset()
            shapePath.moveTo(c.x, c.y + r * 0.9f)
            shapePath.cubicTo(c.x - r * 1.6f, c.y - r * 0.1f, c.x - r * 0.8f, c.y - r * 1.3f, c.x, c.y - r * 0.4f)
            shapePath.cubicTo(c.x + r * 0.8f, c.y - r * 1.3f, c.x + r * 1.6f, c.y - r * 0.1f, c.x, c.y + r * 0.9f)
            shapePath.close()
            rotate(rot * 0.08f - 4f, c) { drawPath(shapePath, col.copy(alpha = 0.92f * a)) }
        }
        PShape.FLAKE -> rotate(rot, c) {
            for (k in 0 until 3) {
                val ang = k * (PI.toFloat() / 3f)
                val dx = cos(ang) * r; val dy = sin(ang) * r
                drawLine(col.copy(alpha = 0.9f * a), Offset(c.x - dx, c.y - dy), Offset(c.x + dx, c.y + dy), 1.3f * d, StrokeCap.Round)
            }
        }
        PShape.STREAK -> {
            val len = sqrt(vx * vx + vy * vy).coerceAtLeast(0.001f)
            val ux = vx / len; val uy = vy / len
            val tail = Offset(c.x - ux * r * 1.8f, c.y - uy * r * 1.8f)
            drawLine(
                Brush.linearGradient(listOf(Color.Transparent, col.copy(alpha = 0.9f * a)), tail, c),
                tail, c, 2.4f * d, StrokeCap.Round,
            )
            drawCircle(Color.White.copy(alpha = 0.85f * a), 1.6f * d, c)
        }
        PShape.BUBBLE -> {
            drawCircle(col.copy(alpha = 0.10f * a), r, c)
            drawCircle(col.copy(alpha = 0.75f * a), r, c, style = Stroke(1.3f * d))
            drawCircle(Color.White.copy(alpha = 0.8f * a), r * 0.2f, Offset(c.x - r * 0.4f, c.y - r * 0.4f))
        }
        PShape.SMOKE -> {
            val g = r * (0.85f + 0.5f * ph)
            val ang = rot * (PI.toFloat() / 180f)
            val c2 = Offset(c.x + cos(ang) * g * 0.35f, c.y + sin(ang) * g * 0.35f)
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.34f * a), col.copy(alpha = 0.12f * a), Color.Transparent), c, g), g, c)
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.22f * a), Color.Transparent), c2, g * 0.8f), g * 0.8f, c2)
        }
        PShape.GLASS -> {
            drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.04f * a), col.copy(alpha = 0.16f * a)), c, r), r, c)
            drawCircle(
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.75f * a), col.copy(alpha = 0.35f * a), Color.White.copy(alpha = 0.10f * a)),
                    Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r),
                ),
                r, c, style = Stroke(1.6f * d),
            )
            drawCircle(Color.White.copy(alpha = 0.55f * a), r * 0.12f, Offset(c.x - r * 0.42f, c.y - r * 0.46f))
        }
        PShape.DUST -> {
            drawCircle(col.copy(alpha = 0.20f * a), r * 2.6f, c)
            drawCircle(col.copy(alpha = a), r * 0.8f, c)
            drawCircle(Color.White.copy(alpha = 0.7f * a), r * 0.3f, c)
        }
        PShape.SPARK -> {
            val ang = rot * (PI.toFloat() / 180f)
            val ux = cos(ang); val uy = sin(ang)
            val p0 = Offset(c.x - ux * r * 0.5f, c.y - uy * r * 0.5f)
            val p1 = Offset(c.x - uy * r * 0.22f, c.y + ux * r * 0.22f)
            val p2 = Offset(c.x + ux * r * 0.5f, c.y + uy * r * 0.5f)
            drawLine(col.copy(alpha = 0.30f * a), p0, p1, 4f * d, StrokeCap.Round)
            drawLine(col.copy(alpha = 0.30f * a), p1, p2, 4f * d, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.9f * a), p0, p1, 1.2f * d, StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.9f * a), p1, p2, 1.2f * d, StrokeCap.Round)
        }
        PShape.CIRCUIT -> rotate((i % 4) * 90f, c) {
            val p1 = Offset(c.x + r, c.y)
            val p2 = Offset(p1.x + r * 0.5f, p1.y + r * 0.5f * (if (i % 2 == 0) 1f else -1f))
            val p3 = Offset(p2.x + r * 0.8f, p2.y)
            val line = col.copy(alpha = 0.85f * a)
            drawLine(line, c, p1, 1.3f * d, StrokeCap.Round)
            drawLine(line, p1, p2, 1.3f * d, StrokeCap.Round)
            drawLine(line, p2, p3, 1.3f * d, StrokeCap.Round)
            drawCircle(col.copy(alpha = a), 2.2f * d, c)
            drawCircle(col.copy(alpha = 0.25f * a), 5f * d, p3)
            drawCircle(Color.White.copy(alpha = a), 1.6f * d, p3)
        }
        PShape.FLAME -> rotate(sin(rot * 0.05f + i) * 9f, c) {
            shapePath.reset()
            shapePath.moveTo(c.x, c.y - r * 1.3f)
            shapePath.cubicTo(c.x + r * 0.75f, c.y - r * 0.25f, c.x + r * 0.55f, c.y + r * 0.8f, c.x, c.y + r * 0.9f)
            shapePath.cubicTo(c.x - r * 0.55f, c.y + r * 0.8f, c.x - r * 0.75f, c.y - r * 0.25f, c.x, c.y - r * 1.3f)
            shapePath.close()
            drawPath(shapePath, Brush.verticalGradient(listOf(col.copy(alpha = 0.12f * a), col.copy(alpha = 0.78f * a)), c.y - r * 1.3f, c.y + r * 0.9f))
            drawCircle(Color.White.copy(alpha = 0.25f * a), r * 0.18f, Offset(c.x, c.y + r * 0.35f))
        }
        PShape.SHARD -> rotate(rot, c) {
            shapePath.reset()
            shapePath.moveTo(c.x, c.y - r * 1.3f)
            shapePath.lineTo(c.x + r * 0.5f, c.y)
            shapePath.lineTo(c.x, c.y + r * 1.3f)
            shapePath.lineTo(c.x - r * 0.5f, c.y)
            shapePath.close()
            drawPath(shapePath, col.copy(alpha = 0.28f * a))
            drawPath(shapePath, Color.White.copy(alpha = 0.75f * a), style = Stroke(1.1f * d))
            drawLine(Color.White.copy(alpha = 0.5f * a), Offset(c.x, c.y - r * 1.3f), Offset(c.x, c.y + r * 1.3f), 0.8f * d)
        }
        PShape.BOLT -> rotate(((i % 5) - 2) * 7f, c) {
            var px = c.x
            var py = c.y - r * 1.4f
            val seg = 5
            for (k in 1..seg) {
                val nx = c.x + (if (k % 2 == 0) -1f else 1f) * r * 0.22f * (0.6f + fr(i, k))
                val ny = c.y - r * 1.4f + k * (r * 2.8f / seg)
                drawLine(col.copy(alpha = 0.22f * a), Offset(px, py), Offset(nx, ny), 5f * d, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.85f * a), Offset(px, py), Offset(nx, ny), 1.2f * d, StrokeCap.Round)
                px = nx; py = ny
            }
        }
        PShape.RIPPLE -> {
            val rad = r * (0.2f + 1.1f * ph)
            val fade = (1f - ph).coerceIn(0f, 1f)
            drawCircle(col.copy(alpha = 0.85f * a * fade), rad, c, style = Stroke(1.4f * d))
            drawCircle(col.copy(alpha = 0.35f * a * fade), rad * 0.62f, c, style = Stroke(1.0f * d))
        }
        PShape.WARP -> {
            val len = sqrt(vx * vx + vy * vy).coerceAtLeast(0.001f)
            val ux = vx / len; val uy = vy / len
            val tail = Offset(c.x - ux * r * 3.6f, c.y - uy * r * 3.6f)
            drawLine(Brush.linearGradient(listOf(Color.Transparent, col.copy(alpha = 0.8f * a)), tail, c), tail, c, 1.1f * d, StrokeCap.Round)
        }
        PShape.BAT -> {
            val flap = 0.35f + 0.65f * abs(sin(ph * TAU * 5f + i))
            drawCircle(col.copy(alpha = 0.14f * a), r * 1.7f, c)
            shapePath.reset()
            shapePath.moveTo(c.x, c.y)
            shapePath.quadraticBezierTo(c.x - r * 0.6f, c.y - r * flap, c.x - r * 1.3f, c.y - r * 0.2f * flap)
            shapePath.quadraticBezierTo(c.x - r * 0.8f, c.y + r * 0.1f, c.x - r * 0.5f, c.y + r * 0.35f)
            shapePath.quadraticBezierTo(c.x - r * 0.2f, c.y + r * 0.1f, c.x, c.y + r * 0.3f)
            shapePath.quadraticBezierTo(c.x + r * 0.2f, c.y + r * 0.1f, c.x + r * 0.5f, c.y + r * 0.35f)
            shapePath.quadraticBezierTo(c.x + r * 0.8f, c.y + r * 0.1f, c.x + r * 1.3f, c.y - r * 0.2f * flap)
            shapePath.quadraticBezierTo(c.x + r * 0.6f, c.y - r * flap, c.x, c.y)
            shapePath.close()
            drawPath(shapePath, col.copy(alpha = 0.92f * a))
        }
        PShape.EYE -> {
            drawCircle(col.copy(alpha = 0.18f * a), r * 2.2f, c)
            shapePath.reset()
            shapePath.moveTo(c.x - r, c.y)
            shapePath.quadraticBezierTo(c.x, c.y - r * 0.7f, c.x + r, c.y)
            shapePath.quadraticBezierTo(c.x, c.y + r * 0.7f, c.x - r, c.y)
            shapePath.close()
            drawPath(shapePath, col.copy(alpha = 0.92f * a))
            drawOval(Color.Black.copy(alpha = 0.9f * a), Offset(c.x - r * 0.1f, c.y - r * 0.31f), Size(r * 0.2f, r * 0.62f))
        }
        PShape.PAW -> rotate(((i % 5) - 2) * 12f, c) {
            drawOval(col.copy(alpha = 0.92f * a), Offset(c.x - r * 0.55f, c.y - r * 0.1f), Size(r * 1.1f, r * 0.9f))
            val toes = listOf(Offset(-0.8f, -0.55f), Offset(-0.28f, -0.95f), Offset(0.28f, -0.95f), Offset(0.8f, -0.55f))
            for (t in toes) drawCircle(col.copy(alpha = 0.92f * a), r * 0.24f, Offset(c.x + t.x * r, c.y + t.y * r))
        }
        PShape.NOTE -> {
            notePaint.textSize = r * 2f
            notePaint.color = col.copy(alpha = a).toArgb32()
            drawContext.canvas.nativeCanvas.drawText(if (i % 2 == 0) "♪" else "♫", c.x, c.y, notePaint)
        }
    }
}

private fun Color.toArgb32(): Int {
    val aa = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
    val rr = (red * 255f + 0.5f).toInt().coerceIn(0, 255)
    val gg = (green * 255f + 0.5f).toInt().coerceIn(0, 255)
    val bb = (blue * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (aa shl 24) or (rr shl 16) or (gg shl 8) or bb
}

/**
 * Hamparan partikel memenuhi seluruh area ([w] x [h]), bergerak sesuai gaya efek lalu memudar dan muncul lagi.
 * [boost] melipatgandakan jumlah partikel (ledakan pembuka), [alphaK] meredupkan semuanya.
 */
internal fun DrawScope.drawFxField(
    fx: ProfileFx, colors: List<Color>, t: Float, w: Float, h: Float, boost: Float = 1f, alphaK: Float = 1f,
) {
    val st = fxStyle(fx)
    if (colors.isEmpty() || st.count == 0) return
    val d = density
    if (st.wash > 0f) {
        val pulse = 0.7f + 0.3f * sin(t * TAU * 3f)
        val c0 = colors[0]; val c1 = colors[1 % colors.size]
        drawRect(
            Brush.radialGradient(
                listOf(c0.copy(alpha = st.wash * pulse * alphaK), Color.Transparent),
                Offset(w * (0.5f + 0.35f * sin(t * TAU)), h * 0.22f), w * 0.95f,
            ),
            size = Size(w, h),
        )
        drawRect(
            Brush.radialGradient(
                listOf(c1.copy(alpha = st.wash * 0.8f * pulse * alphaK), Color.Transparent),
                Offset(w * (0.5f - 0.35f * cos(t * TAU)), h * 0.6f), w * 0.8f,
            ),
            size = Size(w, h),
        )
    }
    // 1.3x lebih padat supaya aura terasa penuh dan garang.
    val n = (st.count * boost * 1.3f).toInt()
    val vx = st.dx * w; val vy = st.dy * h
    for (i in 0 until n) {
        val ph = (t * st.cycles + fr(i, 4)) % 1f
        var x = fr(i, 1) * w + vx * ph + sin((ph * 2f + fr(i, 7)) * TAU) * st.sway * d
        var y = fr(i, 2) * h + vy * ph
        x = wrap(x, w); y = wrap(y, h)
        val env = sin(ph * PI.toFloat()).coerceIn(0f, 1f)
        val flick = (sin((t * st.cycles * 4f + fr(i, 3)) * TAU) + 1f) / 2f
        val a = (if (st.twinkle) env * (0.15f + 0.85f * flick) else env) * alphaK
        val alt = st.alt
        val useAlt = alt != null && i % 3 == 0
        val shp = if (useAlt && alt != null) alt else st.shape
        val sizeK = if (useAlt) st.altScale else 1f
        val r = st.size * d * sizeK * (0.6f + 0.8f * fr(i, 6)) * (if (st.twinkle && shp == PShape.STAR) 0.55f + 0.7f * flick else 1f)
        val rot = if (st.spin) ph * 360f * (1 + i % 3) else fr(i, 8) * 90f
        // Bentuk campuran selalu memakai warna terakhir (aksen); bentuk utama memakai warna lainnya.
        val pool = if (alt != null && colors.size > 1) colors.size - 1 else colors.size
        val pcol = if (useAlt) colors.last() else colors[i % pool]
        drawShape(shp, Offset(x, y), r, pcol, a.coerceIn(0f, 1f), rot, vx, vy.coerceAtLeast(if (vx == 0f && vy == 0f) 1f else vy), i, ph)
    }
}

/**
 * Partikel yang memancar keluar dari [origin] (foto profil) lalu hanyut mengikuti gaya efek, seperti Discord.
 * Partikel melengkung (berputar pelan) dan ikut tertarik arah efek (naik/turun/miring).
 */
internal fun DrawScope.drawFxBurst(
    fx: ProfileFx, colors: List<Color>, t: Float, origin: Offset, base: Float, reach: Float, count: Int, alphaK: Float = 1f,
) {
    val st = fxStyle(fx)
    if (colors.isEmpty() || st.count == 0) return
    val d = density
    for (i in 0 until count) {
        val ph = (t * (2 + st.cycles) + i / count.toFloat()) % 1f
        val swirl = ph * 0.9f * (if (i % 2 == 0) 1f else -1f)
        val ang = i * 137.5f * (PI.toFloat() / 180f) + swirl
        val dist = base + reach * ph
        val x = origin.x + cos(ang) * dist + st.dx * reach * 0.6f * ph
        val y = origin.y + sin(ang) * dist + st.dy * reach * 0.9f * ph * ph
        val fadeIn = if (ph < 0.12f) ph / 0.12f else 1f
        val a = ((1f - ph) * fadeIn * alphaK).coerceIn(0f, 1f)
        val flick = if (st.twinkle) (0.4f + 0.6f * abs(sin((t * 8f + fr(i, 3)) * TAU))) else 1f
        val r = st.size * d * (0.45f + 0.6f * fr(i, 6)) * (1f - 0.4f * ph)
        val rot = if (st.spin) ph * 360f * (1 + i % 3) else fr(i, 8) * 90f
        drawShape(st.shape, Offset(x, y), r.coerceAtMost(26f * d), colors[i % colors.size], a * flick, rot, st.dx * reach + (x - origin.x), st.dy * reach + (y - origin.y), i, ph)
    }
}

/** Partikel yang mengorbit foto profil (bukan sekadar cincin berputar): jarak bergelombang, ukuran berdenyut. */
internal fun DrawScope.drawFxOrbit(
    fx: ProfileFx, colors: List<Color>, t: Float, c: Offset, radius: Float, count: Int, alphaK: Float = 1f,
) {
    val st = fxStyle(fx)
    if (colors.isEmpty() || st.count == 0) return
    val d = density
    // Bentuk garis/kilau panjang tidak enak diputar mengelilingi foto; pakai titik bercahaya untuk itu.
    val shape = when (st.shape) {
        PShape.STREAK, PShape.GLOW, PShape.SMOKE, PShape.WARP, PShape.BOLT, PShape.CIRCUIT, PShape.SPARK, PShape.FLAME,
        PShape.DUST, PShape.RIPPLE, PShape.EYE -> PShape.DOT
        PShape.GLASS -> PShape.BUBBLE
        else -> st.shape
    }
    for (i in 0 until count) {
        val dir = if (i % 3 == 0) -1f else 1f
        val ang = (t * 3f * dir + i / count.toFloat()) * TAU
        val wob = sin((t * 6f + fr(i, 5)) * TAU)
        val rr = radius + wob * 6f * d + (i % 2) * 5f * d
        val p = Offset(c.x + cos(ang) * rr, c.y + sin(ang) * rr)
        val pulse = 0.6f + 0.4f * abs(sin((t * 10f + fr(i, 3)) * TAU))
        val r = (st.size.coerceAtMost(8f) * 0.75f * d).coerceAtLeast(2.2f * d) * (0.7f + 0.5f * fr(i, 6))
        val rot = if (st.spin) t * 360f * 6f else fr(i, 8) * 90f
        drawShape(shape, p, r * pulse, colors[i % colors.size], alphaK * pulse, rot, cos(ang), sin(ang), i)
    }
}
