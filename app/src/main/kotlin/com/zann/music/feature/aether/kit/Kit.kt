// Part of the AETHER player style. Ported from AETHER 3.1.1 (GPL-3.0): the colours, type, haptics and light-cross
// of its design system, cut down to what the dial and the lyrics sky need. Ported files keep their notices.
package com.zann.music.feature.aether.kit

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zann.music.R

/** Black is the room; white is precious. Only the dial's hand is coloured (as in AETHER). */
object Ink {
    val Black = Color(0xFF000000)
    val White = Color(0xFFFFFFFF)
    val Grey = Color(0xFF9A9A9A)
    val Dim = Color(0xFF5E5E5E)
    val Signal = Color(0xFFFF3B30)
}

@OptIn(ExperimentalTextApi::class)
private fun face(resId: Int, weight: Int, italic: Boolean = false) =
    Font(
        resId = resId,
        weight = FontWeight(weight),
        style = if (italic) FontStyle.Italic else FontStyle.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
    )

/** EB Garamond: for what is read (the lyrics, the time). */
val Serif =
    FontFamily(
        face(R.font.eb_garamond, 400), face(R.font.eb_garamond, 500), face(R.font.eb_garamond, 600),
        face(R.font.eb_garamond, 700), face(R.font.eb_garamond, 800),
        face(R.font.eb_garamond_italic, 400, italic = true), face(R.font.eb_garamond_italic, 500, italic = true),
    )

/** Montserrat: for the names of things (the title) and the spaced capitals. */
val Sans = FontFamily(face(R.font.montserrat, 400), face(R.font.montserrat, 500), face(R.font.montserrat, 600))

object Type {
    val Display = TextStyle(fontFamily = Serif, fontWeight = FontWeight.W400, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.005).em)
    val Title = TextStyle(fontFamily = Serif, fontWeight = FontWeight.W500, fontSize = 17.5.sp, lineHeight = 22.sp)
    val TitleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W600, fontSize = 12.5.sp, lineHeight = 17.sp, letterSpacing = 0.05.em)
    val Body = TextStyle(fontFamily = Serif, fontWeight = FontWeight.W400, fontSize = 15.5.sp, lineHeight = 20.sp)
    val Meta = TextStyle(fontFamily = Serif, fontWeight = FontWeight.W400, fontSize = 13.5.sp, lineHeight = 18.sp)
    val Label = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W500, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.14.em)
}

/** Text in AETHER's voice: no Material, colour always chosen. [upper] sets it in capitals. */
@Composable
fun Txt(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Ink.White,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    upper: Boolean = false,
) {
    BasicText(
        text = if (upper) text.uppercase() else text,
        modifier = modifier,
        style = style.copy(color = color, textAlign = align ?: style.textAlign),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Touch you can feel, used where something happened, never on every frame of a gesture. */
class Haptics(private val view: View?) {
    fun light() = perform(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)

    fun strong() = perform(HapticFeedbackConstants.LONG_PRESS)

    fun tick() = perform(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK)

    private fun perform(kind: Int) {
        view?.performHapticFeedback(kind)
    }
}

val LocalHaptics = staticCompositionLocalOf { Haptics(null) }

/** True when the phone asks for less motion: the sky then cuts instead of drifting. */
val LocalReduceMotion = staticCompositionLocalOf { false }

fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Keeps this as a picture of itself (drawn once into a texture, reused until something in it changes). */
fun Modifier.retained(): Modifier = this then RetainedLayer

private val RetainedLayer = Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }

/**
 * The cross of light from AETHER's mark: a long vertical beam, a shorter horizontal one, a bright core in a soft
 * halo, and faint diagonal glints. Additive, so it only ever adds light.
 */
fun DrawScope.drawLightCross(intensity: Float = 1f, centre: Offset = center, extent: Float = size.minDimension) {
    val i = intensity.coerceIn(0f, 1.5f)
    val s = extent
    val white = Color.White
    drawCircle(
        Brush.radialGradient(listOf(white.copy(alpha = 0.42f * i), white.copy(alpha = 0.08f * i), Color.Transparent), centre, s * 0.3f),
        radius = s * 0.3f, center = centre, blendMode = BlendMode.Plus,
    )

    fun beam(halfLength: Float, thickness: Float, alpha: Float, vertical: Boolean) {
        val brush =
            if (vertical) {
                Brush.verticalGradient(listOf(Color.Transparent, white.copy(alpha = alpha), Color.Transparent), centre.y - halfLength, centre.y + halfLength)
            } else {
                Brush.horizontalGradient(listOf(Color.Transparent, white.copy(alpha = alpha), Color.Transparent), centre.x - halfLength, centre.x + halfLength)
            }
        val topLeft = if (vertical) Offset(centre.x - thickness / 2, centre.y - halfLength) else Offset(centre.x - halfLength, centre.y - thickness / 2)
        val sz = if (vertical) Size(thickness, halfLength * 2) else Size(halfLength * 2, thickness)
        drawRect(brush, topLeft, sz, blendMode = BlendMode.Plus)
    }
    beam(s * 0.5f, s * 0.012f, 0.95f * i, vertical = true)
    beam(s * 0.5f, s * 0.05f, 0.18f * i, vertical = true)
    beam(s * 0.3f, s * 0.011f, 0.9f * i, vertical = false)
    beam(s * 0.3f, s * 0.045f, 0.15f * i, vertical = false)
    rotate(45f, centre) {
        beam(s * 0.11f, s * 0.008f, 0.5f * i, vertical = true)
        beam(s * 0.11f, s * 0.008f, 0.5f * i, vertical = false)
    }
    drawCircle(Brush.radialGradient(listOf(white.copy(alpha = i), white.copy(alpha = 0f)), centre, s * 0.04f), radius = s * 0.04f, center = centre, blendMode = BlendMode.Plus)
}

/** The two marks at the top of AETHER's player: where the music plays (cast), and the song on YouTube. */
object AetherIcons {
    val Cast: androidx.compose.ui.graphics.vector.ImageVector by lazy {
        androidx.compose.ui.graphics.vector.ImageVector.Builder("cast", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                    "M1,18v3h3c0,-1.66 -1.34,-3 -3,-3zM1,14v2c2.76,0 5,2.24 5,5h2c0,-3.87 -3.13,-7 -7,-7zM1,10v2c4.97,0 9,4.03 9,9h2c0,-6.08 -4.93,-11 -11,-11zM21,3H3c-1.1,0 -2,0.9 -2,2v3h2V5h18v14h-7v2h7c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2z",
                ).toNodes(),
                fill = androidx.compose.ui.graphics.SolidColor(Color.Black),
            )
        }.build()
    }
    val YouTube: androidx.compose.ui.graphics.vector.ImageVector by lazy {
        androidx.compose.ui.graphics.vector.ImageVector.Builder("youtube", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                    "M21.6,7.2c-0.2,-0.9 -0.9,-1.5 -1.8,-1.7C18.2,5.2 12,5.2 12,5.2s-6.2,0 -7.8,0.3c-0.9,0.2 -1.6,0.8 -1.8,1.7C2,8.8 2,12 2,12s0,3.2 0.4,4.8c0.2,0.9 0.9,1.5 1.8,1.7c1.6,0.3 7.8,0.3 7.8,0.3s6.2,0 7.8,-0.3c0.9,-0.2 1.6,-0.8 1.8,-1.7C22,15.2 22,12 22,12s0,-3.2 -0.4,-4.8zM10,15V9l5.2,3z",
                ).toNodes(),
                fill = androidx.compose.ui.graphics.SolidColor(Color.Black),
                pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
            )
        }.build()
    }
}
