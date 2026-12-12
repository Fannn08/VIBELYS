package com.zann.music.feature.vsocial

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

/** Badge profil seperti VIBELYS 2.1.19. */
internal enum class BadgeKind(val key: String) {
    EARLY("early"), STREAK7("streak7"), STREAK30("streak30"), STREAK100("streak100"), LISTEN10H("listen10h"), SONGS100("songs100"),
    CROWN("crown"), DIAMOND("diamond"), SKULL("skull"), GHOST("ghost"), DEVIL("devil"), BOLT("bolt"),
    HEART("heart"), CAT("cat"), ALIEN("alien"), DEV("dev"), DRAGON("dragon"), CLOWN("clown");

    companion object {
        fun fromKey(k: String?): BadgeKind? = entries.firstOrNull { it.key == k }
    }
}

private val tau = (2 * PI).toFloat()

private fun badgeIcon(kind: BadgeKind): ImageVector? = when (kind) {
    BadgeKind.EARLY -> Icons.Filled.WorkspacePremium
    BadgeKind.STREAK7, BadgeKind.STREAK30, BadgeKind.STREAK100 -> Icons.Filled.LocalFireDepartment
    BadgeKind.LISTEN10H -> Icons.Filled.Schedule
    BadgeKind.SONGS100 -> Icons.Filled.MusicNote
    BadgeKind.CROWN -> Icons.Filled.EmojiEvents
    BadgeKind.DIAMOND -> Icons.Filled.Diamond
    BadgeKind.BOLT -> Icons.Filled.Bolt
    BadgeKind.HEART -> Icons.Filled.Favorite
    BadgeKind.CAT -> Icons.Filled.Pets
    BadgeKind.DEV -> Icons.Filled.Code
    else -> null
}

private fun badgeEmoji(kind: BadgeKind): String = when (kind) {
    BadgeKind.CROWN -> "👑"
    BadgeKind.DIAMOND -> "💎"
    BadgeKind.SKULL -> "💀"
    BadgeKind.GHOST -> "👻"
    BadgeKind.DEVIL -> "😈"
    BadgeKind.BOLT -> "⚡"
    BadgeKind.HEART -> "💖"
    BadgeKind.CAT -> "😺"
    BadgeKind.ALIEN -> "👽"
    BadgeKind.DEV -> "💻"
    BadgeKind.DRAGON -> "🐉"
    BadgeKind.CLOWN -> "🤡"
    else -> ""
}

private fun badgeColor(kind: BadgeKind): Color = when (kind) {
    BadgeKind.EARLY -> Color(0xFFFFC94D)
    BadgeKind.STREAK7 -> Color(0xFFFF8A3D)
    BadgeKind.STREAK30 -> Color(0xFFB45CFF)
    BadgeKind.STREAK100 -> Color(0xFF3FE0FF)
    BadgeKind.LISTEN10H -> Color(0xFFFFC94D)
    BadgeKind.SONGS100 -> Color(0xFFB07CFF)
    BadgeKind.CROWN -> Color(0xFFFFC107)
    BadgeKind.DIAMOND -> Color(0xFF40C4FF)
    BadgeKind.SKULL -> Color(0xFFB0BEC5)
    BadgeKind.GHOST -> Color(0xFF9FB4FF)
    BadgeKind.DEVIL -> Color(0xFFFF1744)
    BadgeKind.BOLT -> Color(0xFFFFEA00)
    BadgeKind.HEART -> Color(0xFFFF4FA3)
    BadgeKind.CAT -> Color(0xFFFF9E40)
    BadgeKind.ALIEN -> Color(0xFF39FF14)
    BadgeKind.DEV -> Color(0xFF00E5A8)
    BadgeKind.DRAGON -> Color(0xFFFF5252)
    BadgeKind.CLOWN -> Color(0xFFE040FB)
}

private fun lighten(c: Color, f: Float) = Color(c.red + (1f - c.red) * f, c.green + (1f - c.green) * f, c.blue + (1f - c.blue) * f, c.alpha)
private fun darken(c: Color, f: Float) = Color(c.red * (1f - f), c.green * (1f - f), c.blue * (1f - f), c.alpha)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.sparkle(center: Offset, r: Float, color: Color, alpha: Float) {
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticBezierTo(center.x, center.y, center.x + r, center.y)
        quadraticBezierTo(center.x, center.y, center.x, center.y + r)
        quadraticBezierTo(center.x, center.y, center.x - r, center.y)
        quadraticBezierTo(center.x, center.y, center.x, center.y - r)
        close()
    }
    drawPath(path, color.copy(alpha = alpha))
}

/**
 * Badge medali 3D: cincin logam bersudut (terang di kiri-atas, gelap di kanan-bawah), muka cembung yang disinari dari kiri-atas,
 * ikon timbul dengan bayangan, kilau cermin, kilau menyapu, bayangan jatuh di bawah, dan miring pelan (rotasi 3D) seperti medali sungguhan.
 * [earned] = false tampil abu-abu redup terkunci dan tidak miring. [selected] memberi cincin putih.
 */
@Composable
internal fun BadgeCircle(kind: BadgeKind, earned: Boolean, size: Dp = 52.dp, selected: Boolean = false, modifier: Modifier = Modifier) {
    val color = if (earned) badgeColor(kind) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
    val transition = rememberInfiniteTransition(label = "badge3d")
    val twinkle by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "tw",
    )
    val tilt by transition.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3400, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse), label = "tilt",
    )
    val sheen by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "sheen",
    )
    val dens = androidx.compose.ui.platform.LocalDensity.current.density
    val light = lighten(color, 0.55f)
    val mid = lighten(color, 0.10f)
    val dark = darken(color, 0.45f)
    val deep = darken(color, 0.75f)
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                if (earned) {
                    rotationY = tilt * 16f
                    rotationX = -tilt * 6f
                    cameraDistance = 14f * dens
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val d = this.size.minDimension
            val r = d / 2f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val body = r * 0.88f
            val inner = body * 0.84f
            // bayangan jatuh di bawah medali
            drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), Offset(c.x, c.y + r * 0.16f), r * 0.98f), r * 0.98f, Offset(c.x, c.y + r * 0.16f))
            if (earned) drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.30f), Color.Transparent), c, r), r)
            // cincin logam: sapuan warna terang-gelap
            drawCircle(Brush.sweepGradient(listOf(light, mid, dark, deep, dark, mid, light), c), body, c)
            // sudut cincin: terang kiri-atas, gelap kanan-bawah
            drawArc(
                Color.White.copy(alpha = if (earned) 0.65f else 0.18f), startAngle = 180f, sweepAngle = 100f, useCenter = false,
                topLeft = Offset(c.x - body * 0.97f, c.y - body * 0.97f), size = Size(body * 1.94f, body * 1.94f), style = Stroke(width = body * 0.05f),
            )
            drawArc(
                Color.Black.copy(alpha = 0.40f), startAngle = 0f, sweepAngle = 100f, useCenter = false,
                topLeft = Offset(c.x - body * 0.97f, c.y - body * 0.97f), size = Size(body * 1.94f, body * 1.94f), style = Stroke(width = body * 0.05f),
            )
            // lekuk pemisah cincin dan muka
            drawCircle(Color.Black.copy(alpha = 0.45f), inner * 1.04f, c, style = Stroke(width = body * 0.035f))
            // muka cembung, disinari dari kiri-atas
            drawCircle(
                Brush.radialGradient(listOf(lighten(color, 0.30f), color, dark, deep), Offset(c.x - inner * 0.32f, c.y - inner * 0.38f), inner * 1.7f),
                inner, c,
            )
            // bagian dalam muka agak cekung supaya ikon terlihat timbul
            drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.28f)), c, inner), inner * 0.96f, c)
            // kilau cermin di atas
            drawArc(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = if (earned) 0.55f else 0.16f), Color.Transparent), c.y - inner, c.y),
                startAngle = 200f, sweepAngle = 140f, useCenter = false,
                topLeft = Offset(c.x - inner * 0.86f, c.y - inner * 0.9f), size = Size(inner * 1.72f, inner * 1.72f), style = Stroke(width = inner * 0.10f),
            )
            // pantulan cahaya dari bawah
            drawArc(
                color.copy(alpha = if (earned) 0.5f else 0.1f), startAngle = 30f, sweepAngle = 120f, useCenter = false,
                topLeft = Offset(c.x - inner * 0.8f, c.y - inner * 0.8f), size = Size(inner * 1.6f, inner * 1.6f), style = Stroke(width = inner * 0.05f),
            )
            // kilau menyapu diagonal (hanya di dalam muka)
            if (earned) {
                val clip = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c.x - inner, c.y - inner, c.x + inner, c.y + inner)) }
                clipPath(clip) {
                    val x = c.x - inner * 1.6f + sheen * inner * 3.2f
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.40f), Color.Transparent),
                            start = Offset(x - inner * 0.35f, c.y - inner), end = Offset(x + inner * 0.35f, c.y + inner),
                        ),
                    )
                }
            }
            if (selected) drawCircle(Color.White, r * 0.99f, c, style = Stroke(width = d * 0.045f))
            if (earned) {
                val k = sin(twinkle * tau).coerceAtLeast(0f)
                sparkle(Offset(c.x + r * 0.74f, c.y - r * 0.74f), r * (0.08f + 0.16f * k), Color.White, 0.3f + 0.7f * k)
            }
        }
        val icon = badgeIcon(kind)
        val iconSize = size * 0.44f
        if (icon != null) {
            // bayangan ikon (timbul), lalu ikon terang di atasnya
            Icon(icon, contentDescription = null, tint = Color.Black.copy(alpha = if (earned) 0.50f else 0.2f), modifier = Modifier.size(iconSize).offset(x = size * 0.02f, y = size * 0.035f))
            Icon(icon, contentDescription = null, tint = if (earned) lighten(color, 0.85f) else color, modifier = Modifier.size(iconSize))
        } else {
            Text(
                badgeEmoji(kind), fontSize = (size.value * 0.40f).sp,
                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = if (earned) 0.55f else 0.2f), Offset(size.value * 0.03f, size.value * 0.06f), size.value * 0.10f)),
                modifier = Modifier.graphicsLayer { alpha = if (earned) 1f else 0.35f },
            )
        }
    }
}
