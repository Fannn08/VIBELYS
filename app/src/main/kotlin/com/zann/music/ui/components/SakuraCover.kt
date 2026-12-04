package com.zann.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.zann.music.R
import com.zann.music.data.profile.ProfileCover
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Memilih sampul eksklusif beranimasi yang sesuai. [ProfileCover.NONE] tidak menggambar apa pun. */
@Composable
fun ExclusiveCover(cover: ProfileCover, modifier: Modifier = Modifier, overPhoto: Boolean = false) {
    when (cover) {
        ProfileCover.SAKURA -> SakuraCover(modifier)
        ProfileCover.THUNDER -> ThunderCover(modifier, overPhoto)
        ProfileCover.CUTE -> CuteCover(modifier, overPhoto)
        ProfileCover.GOTHIC -> GothicCover(modifier, overPhoto)
        ProfileCover.GHOST -> GhostFogCover(modifier, overPhoto)
        ProfileCover.AURORA -> ThemedCover(ProfileCover.AURORA, modifier, overPhoto)
        ProfileCover.OCEAN -> ThemedCover(ProfileCover.OCEAN, modifier, overPhoto)
        ProfileCover.GALAXY -> ThemedCover(ProfileCover.GALAXY, modifier, overPhoto)
        ProfileCover.SNOWMOON -> ThemedCover(ProfileCover.SNOWMOON, modifier, overPhoto)
        ProfileCover.NEONCITY -> ThemedCover(ProfileCover.NEONCITY, modifier, overPhoto)
        ProfileCover.FIREFLYFOREST -> ThemedCover(ProfileCover.FIREFLYFOREST, modifier, overPhoto)
        ProfileCover.VOLCANO -> ThemedCover(ProfileCover.VOLCANO, modifier, overPhoto)
        ProfileCover.MATRIX -> ThemedCover(ProfileCover.MATRIX, modifier, overPhoto)
        ProfileCover.DEEPSEA -> ThemedCover(ProfileCover.DEEPSEA, modifier, overPhoto)
        ProfileCover.ROYALGOLD -> ThemedCover(ProfileCover.ROYALGOLD, modifier, overPhoto)
        ProfileCover.NONE -> {}
    }
}

/**
 * Sampul eksklusif "Sakura Mekar": bingkai bunga sakura (res/drawable-nodpi/cover_sakura.webp, latar sudah transparan)
 * yang hidup: tiap sudut bergoyang dan "bernapas" sendiri-sendiri, pendar pink di belakang bunga, kilau cahaya menyapu
 * bunga, kelopak 3D berjatuhan, dan bintang kecil berkedip di atas bunga. Semua mulus berulang.
 */
@Composable
fun SakuraCover(modifier: Modifier = Modifier) {
    val img = ImageBitmap.imageResource(R.drawable.cover_sakura)
    val t by rememberInfiniteTransition(label = "sakuraCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart), label = "sakuraCoverT",
    )
    Box(
        modifier.background(
            Brush.verticalGradient(listOf(Color(0xFF1B0712), Color(0xFF2C0C20), Color(0xFF12060E))),
        ),
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawSakuraCover(img, t)
        }
    }
}

// Letak bunga di gambar (pecahan lebar, tinggi) untuk kilau berkedip.
private val glintSpots = arrayOf(
    floatArrayOf(0.054f, 0.068f), floatArrayOf(0.122f, 0.070f), floatArrayOf(0.224f, 0.067f), floatArrayOf(0.034f, 0.313f),
    floatArrayOf(0.061f, 0.380f), floatArrayOf(0.720f, 0.059f), floatArrayOf(0.815f, 0.094f), floatArrayOf(0.893f, 0.098f),
    floatArrayOf(0.951f, 0.108f), floatArrayOf(0.811f, 0.219f), floatArrayOf(0.928f, 0.622f), floatArrayOf(0.955f, 0.693f),
    floatArrayOf(0.938f, 0.845f), floatArrayOf(0.931f, 0.930f), floatArrayOf(0.306f, 0.920f), floatArrayOf(0.136f, 0.947f),
    floatArrayOf(0.204f, 0.810f), floatArrayOf(0.768f, 0.935f),
)

private class CoverPetal(val x: Float, val y: Float, val r: Float, val sp: Int, val ph: Float)

private val coverPetals: List<CoverPetal> = Random(77).let { rnd ->
    List(14) { CoverPetal(rnd.nextFloat(), rnd.nextFloat(), 0.016f + rnd.nextFloat() * 0.016f, 1 + rnd.nextInt(2), rnd.nextFloat() * 6.28f) }
}

private fun DrawScope.drawSakuraCover(img: ImageBitmap, t: Float) {
    val w = size.width
    val h = size.height
    val tt = t * (2f * PI.toFloat())

    // Gambar menutup seluruh sampul (dipotong di tepi, tengahnya tetap).
    val s = max(w / img.width, h / img.height)
    val dw = img.width * s
    val dh = img.height * s
    val ox = (w - dw) / 2f
    val oy = (h - dh) / 2f
    val dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt())
    val dstSize = IntSize(dw.roundToInt(), dh.roundToInt())
    val mid = Offset(w / 2f, h / 2f)

    // Kabut pink lembut di tengah yang naik turun pelan.
    drawRect(
        Brush.radialGradient(
            listOf(Color(0xFFFF7EB6).copy(alpha = 0.10f + 0.05f * sin(tt)), Color.Transparent),
            center = mid, radius = max(w, h) * 0.7f,
        ),
    )

    // Empat sudut bergoyang sendiri-sendiri, berporos di sudut layarnya.
    val glowTint = ColorFilter.tint(Color(0xFFFF6FA8), BlendMode.SrcIn)
    fun corner(l: Float, tp: Float, r: Float, b: Float, pivot: Offset, phase: Float) {
        val sway = sin(tt + phase) * 1.7f
        val breathe = 1f + 0.02f * (0.5f + 0.5f * sin(tt * 2f + phase))
        clipRect(l, tp, r, b) {
            rotate(sway, pivot) {
                scale(breathe, breathe, pivot) {
                    // Halo pink di belakang bunga (siluet bunga diwarnai pink, sedikit lebih besar).
                    scale(1.035f, 1.035f, mid) {
                        drawImage(
                            img, dstOffset = dstOffset, dstSize = dstSize,
                            alpha = 0.30f + 0.12f * sin(tt * 2f + phase), colorFilter = glowTint, filterQuality = FilterQuality.Low,
                        )
                    }
                    drawImage(img, dstOffset = dstOffset, dstSize = dstSize, filterQuality = FilterQuality.High)
                }
            }
        }
    }
    corner(0f, 0f, w / 2f, h / 2f, Offset(0f, 0f), 0f)
    corner(w / 2f, 0f, w, h / 2f, Offset(w, 0f), 1.6f)
    corner(0f, h / 2f, w / 2f, h, Offset(0f, h), 3.1f)
    corner(w / 2f, h / 2f, w, h, Offset(w, h), 4.7f)

    // Kilau cahaya menyapu bunga saja (SrcAtop: hanya menimpa piksel gambar yang ada).
    val p = (t / 0.45f).coerceIn(0f, 1f)
    if (p > 0f && p < 1f) {
        val x = w * (-0.35f + 1.7f * p)
        drawRect(
            Brush.linearGradient(
                0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.55f), 1f to Color.Transparent,
                start = Offset(x - w * 0.18f, 0f), end = Offset(x + w * 0.18f, h * 0.5f),
            ),
            blendMode = BlendMode.SrcAtop,
        )
    }

    // Kelopak 3D berjatuhan pelan.
    for (pt in coverPetals) {
        val y = ((pt.y + t * pt.sp) % 1f) * h * 1.1f - h * 0.05f
        val x = pt.x * w + sin(tt * pt.sp + pt.ph) * w * 0.05f
        drawPetal(Offset(x, y), w * pt.r, t * 360f * pt.sp + pt.ph * 20f)
    }

    // Bintang kecil berkedip di atas bunga.
    for (i in glintSpots.indices) {
        val a = sin(tt * 2f + i * 1.9f).coerceAtLeast(0f)
        val spot = glintSpots[i]
        drawSpark(Offset(ox + spot[0] * dw, oy + spot[1] * dh), w * 0.035f, Color.White, a * a * a * 1.5f)
    }
}
