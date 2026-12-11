package com.zann.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.zann.music.data.profile.NameEffect
import com.zann.music.ui.theme.LocalPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun EffectName(
    text: String,
    effect: NameEffect,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.ExtraBold,
) {
    val base = TextStyle(fontSize = fontSize, fontWeight = fontWeight)
    val onSurface = LocalPalette.current.text
    val accent = LocalPalette.current.accent
    if (effect == NameEffect.NONE) {
        Text(
            text, modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = base.copy(color = onSurface, shadow = Shadow(accent.copy(alpha = 0.55f), Offset(3f, 4f), 0f)),
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "nameEffect")
    val p by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart),
        label = "p",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.5f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    val span = 420f
    fun sweep(colors: List<Color>) = Brush.linearGradient(
        colors, start = Offset(p * span, 0f), end = Offset(p * span + span, 0f), tileMode = TileMode.Mirror,
    )
    val tau = (2 * PI).toFloat()
    if (effect == NameEffect.GLITCH) {
        // Tiga lapis: merah, cyan, putih. Sesekali bergetar kencang seperti layar rusak.
        val burst = (p * 4f) % 1f < 0.18f
        val j = if (burst) sin(p * tau * 40f) * 7f else 0f
        Box(modifier) {
            Text(text, maxLines = 1, style = base.copy(color = Color(0xFFFF2D55)), modifier = Modifier.graphicsLayer { translationX = j - 3f; alpha = 0.85f })
            Text(text, maxLines = 1, style = base.copy(color = Color(0xFF00E5FF)), modifier = Modifier.graphicsLayer { translationX = -j + 3f; alpha = 0.85f })
            Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = base.copy(color = Color.White))
        }
        return
    }
    val style = when (effect) {
        NameEffect.GRADIENT -> base.copy(brush = sweep(listOf(Color(0xFFFF6EC7), Color(0xFF8E7BFF), Color(0xFF3FA9FF))))
        NameEffect.RAINBOW -> base.copy(brush = sweep(List(7) { Color.hsv(it * 60f, 0.8f, 1f) }))
        NameEffect.SHIMMER -> base.copy(brush = sweep(listOf(Color(0xFF9AA0A6), Color.White, Color(0xFF9AA0A6))))
        NameEffect.FIRE -> base.copy(
            brush = sweep(listOf(Color(0xFFFFE08A), Color(0xFFFF7A18), Color(0xFFFF3D2E))),
            shadow = Shadow(Color(0xFFFF4500), Offset(0f, -2f), 6f + 10f * pulse),
        )
        NameEffect.GLOW -> base.copy(color = Color.White, shadow = Shadow(Color(0xFF8AB4FF), Offset.Zero, 10f + 22f * pulse))
        NameEffect.NEON -> base.copy(color = Color(0xFF7CFFE6), shadow = Shadow(Color(0xFF00E5C0), Offset.Zero, 8f + 20f * pulse))
        NameEffect.BLOOD -> base.copy(
            brush = sweep(listOf(Color(0xFFFF1744), Color(0xFF8B0000), Color(0xFFFF1744))),
            shadow = Shadow(Color(0xFFB00020), Offset(0f, 5f + 3f * pulse), 6f),
        )
        NameEffect.GHOST -> base.copy(color = Color(0xFFEAF2FF), shadow = Shadow(Color(0xFFB9D4FF), Offset.Zero, 14f + 18f * pulse))
        NameEffect.TOXIC -> base.copy(
            brush = sweep(listOf(Color(0xFFB2FF59), Color(0xFF00E676), Color(0xFFCDDC39))),
            shadow = Shadow(Color(0xFF76FF03), Offset.Zero, 8f + 18f * pulse),
        )
        NameEffect.ICE -> base.copy(
            brush = sweep(listOf(Color(0xFFFFFFFF), Color(0xFF8EE8FF), Color(0xFF4FC3F7))),
            shadow = Shadow(Color(0xFF00B8FF), Offset.Zero, 8f + 14f * pulse),
        )
        NameEffect.GOLD -> base.copy(
            brush = sweep(listOf(Color(0xFFB8860B), Color(0xFFFFF1A8), Color(0xFFFFC107), Color(0xFFB8860B))),
            shadow = Shadow(Color(0xFF7A5A00), Offset(2f, 3f), 2f),
        )
        NameEffect.JELLY -> base.copy(brush = sweep(listOf(Color(0xFFFF7EB6), Color(0xFFFFD36E), Color(0xFF7EE8FF))))
        NameEffect.CANDY -> base.copy(
            brush = sweep(listOf(Color(0xFFFF8FD8), Color(0xFFFFF176), Color(0xFF80F0FF), Color(0xFFFF8FD8))),
            shadow = Shadow(Color(0x66FF4FA3), Offset(2f, 3f), 0f),
        )
        NameEffect.ALIEN -> base.copy(
            brush = sweep(listOf(Color(0xFF39FF14), Color(0xFFB400FF), Color(0xFF39FF14))),
            shadow = Shadow(Color(0xFF39FF14), Offset.Zero, 10f + 14f * pulse),
        )
        NameEffect.PUMPKIN -> base.copy(
            brush = sweep(listOf(Color(0xFFFFA000), Color(0xFFFF5E00), Color(0xFFFFA000))),
            shadow = Shadow(Color(0xFF9C27B0), Offset(0f, 0f), 10f + 16f * pulse),
        )
        NameEffect.AURORA -> base.copy(
            brush = sweep(listOf(Color(0xFF5CFFB8), Color(0xFF4FC3F7), Color(0xFFB388FF), Color(0xFF5CFFB8))),
            shadow = Shadow(Color(0xFF3DDCFF), Offset.Zero, 8f + 14f * pulse),
        )
        NameEffect.SAKURANAME -> base.copy(
            brush = sweep(listOf(Color(0xFFFFD6E8), Color(0xFFFF9CC8), Color(0xFFFFFFFF), Color(0xFFFFD6E8))),
            shadow = Shadow(Color(0xFFFF6FAF), Offset.Zero, 6f + 12f * pulse),
        )
        NameEffect.GALAXY -> base.copy(
            brush = sweep(listOf(Color(0xFF5B3DF5), Color(0xFFB45CFF), Color(0xFFFF7AD9), Color(0xFF3FA9FF), Color(0xFF5B3DF5))),
            shadow = Shadow(Color(0xFF7C4DFF), Offset.Zero, 10f + 16f * pulse),
        )
        NameEffect.SUNSET -> base.copy(
            brush = sweep(listOf(Color(0xFFFFB36B), Color(0xFFFF7A9E), Color(0xFFB57CFF), Color(0xFFFFB36B))),
            shadow = Shadow(Color(0x66FF7A9E), Offset(0f, 3f), 8f),
        )
        NameEffect.HOLOGRAM -> base.copy(
            brush = sweep(listOf(Color(0xFF7CF7FF), Color(0xFFFF9AE8), Color(0xFFFFFFFF), Color(0xFFB9A6FF), Color(0xFF7CF7FF))),
            shadow = Shadow(Color(0xFFB9F6FF), Offset.Zero, 6f + 10f * pulse),
        )
        NameEffect.BUBBLETEA -> base.copy(
            brush = sweep(listOf(Color(0xFFB07A55), Color(0xFFFFE9CF), Color(0xFFD9A57B), Color(0xFFB07A55))),
            shadow = Shadow(Color(0x668A5A3C), Offset(2f, 3f), 0f),
        )
        NameEffect.KITTY -> base.copy(
            brush = sweep(listOf(Color(0xFFFF8FC0), Color(0xFFFFFFFF), Color(0xFFFFC2DD), Color(0xFFFF8FC0))),
            shadow = Shadow(Color(0x88FF4FA3), Offset(2f, 3f), 0f),
        )
        NameEffect.WOBBLE -> base.copy(
            brush = sweep(listOf(Color(0xFFFFB3C7), Color(0xFFFFE29A), Color(0xFFB5F0C0), Color(0xFFA8D8FF), Color(0xFFFFB3C7))),
        )
        NameEffect.POPCORN -> base.copy(
            brush = sweep(listOf(Color(0xFFFFE066), Color(0xFFFFFFFF), Color(0xFFFFC83D), Color(0xFFFFE066))),
            shadow = Shadow(Color(0x99E58A00), Offset(2f, 3f), 0f),
        )
        NameEffect.PIXEL -> base.copy(
            color = if ((p * 8f) % 1f < 0.5f) Color(0xFF7CFF8B) else Color(0xFFFF7CE0),
            shadow = Shadow(Color(0xFF1B1B3A), Offset(3f, 3f), 0f),
        )
        else -> base
    }
    val motion = Modifier.graphicsLayer {
        when (effect) {
            // Lucu: memantul seperti agar-agar (gepeng-lonjong).
            NameEffect.JELLY -> {
                val b = abs(sin(p * tau * 1.5f))
                scaleX = 1f + 0.10f * (1f - b); scaleY = 1f - 0.12f * (1f - b); translationY = -10f * b
            }
            NameEffect.CANDY -> rotationZ = sin(p * tau) * 3f
            NameEffect.GHOST -> { translationY = sin(p * tau) * 6f; alpha = 0.55f + 0.45f * pulse }
            NameEffect.ALIEN -> { translationY = sin(p * tau * 2f) * 3f; rotationZ = sin(p * tau) * 1.5f }
            NameEffect.PUMPKIN -> alpha = if ((p * 6f) % 1f < 0.08f) 0.45f else 1f
            NameEffect.BLOOD -> translationX = if ((p * 5f) % 1f < 0.05f) 3f else 0f
            // Efek baru
            NameEffect.AURORA -> translationY = sin(p * tau) * 2f
            NameEffect.SAKURANAME -> { translationY = sin(p * tau) * 3f; rotationZ = sin(p * tau * 0.5f) * 1f }
            NameEffect.GALAXY -> alpha = 0.85f + 0.15f * pulse
            NameEffect.HOLOGRAM -> translationX = if ((p * 6f) % 1f < 0.04f) 4f else 0f
            NameEffect.BUBBLETEA -> translationY = -abs(sin(p * tau * 1.5f)) * 7f
            NameEffect.KITTY -> rotationZ = sin(p * tau * 3f) * 4f
            NameEffect.WOBBLE -> { rotationZ = sin(p * tau * 2f) * 6f; translationX = sin(p * tau * 4f) * 3f }
            NameEffect.POPCORN -> {
                val k = (p * 3f) % 1f
                translationY = if (k < 0.25f) -sin(k / 0.25f * PI.toFloat()) * 12f else 0f
                scaleY = if (k < 0.25f) 1.08f else 1f
            }
            NameEffect.PIXEL -> translationX = if ((p * 8f) % 1f < 0.5f) 0f else 2f
            else -> Unit
        }
    }
    Text(text, modifier = modifier.then(motion), maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
}
