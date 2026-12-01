package com.zann.music.ui.components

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
import com.zann.music.data.profile.ProfileFx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = 6.2831855f

/** Bentuk partikel. Tiap efek profil memakai bentuk dan gerak sendiri. */
internal enum class PShape { DOT, GLOW, STAR, PETAL, RECT, HEART, FLAKE, STREAK, BUBBLE, NOTE }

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
)

private val NoFx = FxStyle(PShape.DOT, 0, 0f, 0f, 0f, 0f, 1)

internal fun fxStyle(fx: ProfileFx): FxStyle = when (fx) {
    ProfileFx.NONE -> NoFx
    ProfileFx.SAKURA -> FxStyle(PShape.PETAL, 26, 0.35f, 1f, 26f, 7f, 3, spin = true)
    ProfileFx.AURORA -> FxStyle(PShape.GLOW, 9, 0.5f, 0.05f, 40f, 90f, 1, twinkle = true, wash = 0.30f)
    ProfileFx.GALAXY -> FxStyle(PShape.STAR, 30, 0.10f, -0.05f, 6f, 6f, 2, twinkle = true, wash = 0.25f)
    ProfileFx.SPARKLE -> FxStyle(PShape.STAR, 28, 0.06f, -0.04f, 5f, 5f, 2, twinkle = true)
    ProfileFx.EMBER -> FxStyle(PShape.DOT, 32, 0.15f, -1f, 20f, 3.5f, 3, wash = 0.10f)
    ProfileFx.CONFETTI -> FxStyle(PShape.RECT, 30, -0.2f, 1f, 14f, 5f, 3, spin = true)
    ProfileFx.NEONRAIN -> FxStyle(PShape.STREAK, 24, -0.08f, 1f, 0f, 14f, 4)
    ProfileFx.SNOW -> FxStyle(PShape.FLAKE, 36, 0.10f, 1f, 18f, 4.5f, 2, spin = true)
    ProfileFx.STARDUST -> FxStyle(PShape.STAR, 34, 0.05f, -0.08f, 8f, 6f, 1, twinkle = true)
    ProfileFx.FIREFLY -> FxStyle(PShape.GLOW, 18, 0.20f, -0.20f, 50f, 15f, 1, twinkle = true)
    ProfileFx.HEARTS -> FxStyle(PShape.HEART, 20, 0.10f, -1f, 20f, 7f, 2)
    ProfileFx.BUBBLES -> FxStyle(PShape.BUBBLE, 22, 0.05f, -1f, 16f, 8f, 2)
    ProfileFx.LIGHTNING -> FxStyle(PShape.STREAK, 14, 0.6f, 1f, 0f, 22f, 5, twinkle = true, wash = 0.12f)
    ProfileFx.MATRIX -> FxStyle(PShape.STREAK, 30, 0f, 1f, 0f, 18f, 4)
    ProfileFx.LAVA -> FxStyle(PShape.GLOW, 16, 0.05f, -0.6f, 30f, 28f, 1, wash = 0.25f)
    ProfileFx.COMET -> FxStyle(PShape.STREAK, 10, -1f, 0.7f, 0f, 40f, 3)
    ProfileFx.LEAVES -> FxStyle(PShape.PETAL, 24, 0.5f, 1f, 34f, 8f, 2, spin = true)
    ProfileFx.DREAM -> FxStyle(PShape.GLOW, 14, 0.2f, -0.2f, 30f, 32f, 1, twinkle = true, wash = 0.20f)
    ProfileFx.NOTES -> FxStyle(PShape.NOTE, 18, 0.15f, -1f, 24f, 14f, 2)
    // Efek baru: lebih padat (partikel lebih banyak), lebih cepat, dan berkabut warna.
    ProfileFx.FIREWORK -> FxStyle(PShape.STAR, 46, 0.04f, -0.05f, 10f, 8f, 3, twinkle = true, spin = true, wash = 0.14f)
    ProfileFx.PRISM -> FxStyle(PShape.GLOW, 24, 0.30f, -0.15f, 44f, 60f, 1, twinkle = true, wash = 0.32f)
    ProfileFx.VAPOR -> FxStyle(PShape.STAR, 28, -0.20f, 0.20f, 14f, 7f, 2, twinkle = true, wash = 0.34f)
    ProfileFx.CRYSTAL -> FxStyle(PShape.FLAKE, 44, -0.12f, 1f, 22f, 6f, 3, twinkle = true, spin = true, wash = 0.12f)
    ProfileFx.BLUEFLAME -> FxStyle(PShape.DOT, 42, 0.10f, -1f, 26f, 4f, 3, wash = 0.20f)
    ProfileFx.DISCO -> FxStyle(PShape.STAR, 42, 0.20f, 0.08f, 14f, 7f, 4, twinkle = true, spin = true, wash = 0.26f)
    ProfileFx.MAGIC -> FxStyle(PShape.STAR, 38, 0.08f, -0.5f, 20f, 6f, 2, twinkle = true, wash = 0.22f)
    ProfileFx.GLITTER -> FxStyle(PShape.RECT, 52, 0.10f, 1f, 16f, 3.5f, 4, twinkle = true, spin = true)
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
    shape: PShape, c: Offset, r: Float, col: Color, a: Float, rot: Float, vx: Float, vy: Float, i: Int,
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
    val n = (st.count * boost).toInt()
    val vx = st.dx * w; val vy = st.dy * h
    for (i in 0 until n) {
        val ph = (t * st.cycles + fr(i, 4)) % 1f
        var x = fr(i, 1) * w + vx * ph + sin((ph * 2f + fr(i, 7)) * TAU) * st.sway * d
        var y = fr(i, 2) * h + vy * ph
        x = wrap(x, w); y = wrap(y, h)
        val env = sin(ph * PI.toFloat()).coerceIn(0f, 1f)
        val flick = (sin((t * st.cycles * 4f + fr(i, 3)) * TAU) + 1f) / 2f
        val a = (if (st.twinkle) env * (0.15f + 0.85f * flick) else env) * alphaK
        val r = st.size * d * (0.6f + 0.8f * fr(i, 6)) * (if (st.twinkle && st.shape == PShape.STAR) 0.55f + 0.7f * flick else 1f)
        val rot = if (st.spin) ph * 360f * (1 + i % 3) else fr(i, 8) * 90f
        drawShape(st.shape, Offset(x, y), r, colors[i % colors.size], a.coerceIn(0f, 1f), rot, vx, vy.coerceAtLeast(if (vx == 0f && vy == 0f) 1f else vy), i)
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
        drawShape(st.shape, Offset(x, y), r.coerceAtMost(26f * d), colors[i % colors.size], a * flick, rot, st.dx * reach + (x - origin.x), st.dy * reach + (y - origin.y), i)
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
        PShape.STREAK, PShape.GLOW -> PShape.DOT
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
