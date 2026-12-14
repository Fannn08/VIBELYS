package com.zann.music.feature.vsocial

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tag di samping nama seperti 2.1.17: DEVELOPER, OWNER, PRINCESS, ROYAL punya tema sendiri; tag bebas berkilau mengikuti warnanya. */
@Composable
internal fun VsTagChips(tags: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (tags.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) { tags.forEach { (name, color) -> VsTagChip(name, color) } }
}

@Composable
private fun VsTagChip(name: String, color: String) {
    val base = runCatching { Color(android.graphics.Color.parseColor(color)) }.getOrDefault(Color(0xFF8E8E93))
    val t = rememberInfiniteTransition(label = "tag")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val pulse by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
    val colors: List<Color> = when (name.trim().uppercase()) {
        "DEVELOPER", "DEV" -> listOf(Color(0xFF7C5CFF), Color(0xFF3FA9FF), Color(0xFFB39DFF), Color(0xFF7C5CFF))
        "OWNER" -> listOf(Color(0xFFB8860B), Color(0xFFFFF1A8), Color(0xFFFFB020), Color(0xFFB8860B))
        "PRINCESS", "PRINCE", "LOVE", "CUTE" -> listOf(Color(0xFFFF7EB6), Color(0xFFFFD1E8), Color(0xFFC59BFF), Color(0xFFFF7EB6))
        "QUEEN", "KING", "VIP", "ROYAL" -> listOf(Color(0xFFE040FB), Color(0xFFFFE082), Color(0xFFFFC107), Color(0xFFE040FB))
        else -> listOf(base, androidx.compose.ui.graphics.lerp(base, Color.White, 0.55f), base, base)
    }
    val span = 160f
    val sweep = Brush.linearGradient(colors, start = Offset(p * span * 2 - span, 0f), end = Offset(p * span * 2, 0f), tileMode = TileMode.Mirror)
    val shape = RoundedCornerShape(50)
    Text(
        name.trim(), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp,
        style = TextStyle(brush = sweep, shadow = Shadow(colors[1].copy(alpha = 0.55f * pulse), Offset.Zero, 6f + 8f * pulse)),
        modifier = Modifier
            .clip(shape)
            .background(colors[0].copy(alpha = 0.14f))
            .border(1.dp, Brush.linearGradient(colors, start = Offset(p * span * 2 - span, 0f), end = Offset(p * span * 2, span), tileMode = TileMode.Mirror), shape)
            .drawBehind {
                val r = size.height * 0.09f
                drawCircle(Color.White.copy(alpha = 0.9f * pulse), r, Offset(size.width * (0.12f + 0.76f * p), size.height * 0.2f))
                drawCircle(Color.White.copy(alpha = 0.7f * (1.35f - pulse).coerceAtLeast(0f)), r * 0.75f, Offset(size.width * (0.88f - 0.76f * p), size.height * 0.82f))
            }
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
