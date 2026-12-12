package com.zann.music.feature.vsocial

// Centang, tag, dan medali dibawa dari VIBELYS 2.1.17.

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Code
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class VsTag(val name: String, val color: String)

enum class BadgeKind(val key: String) {
    EARLY("early"), STREAK7("streak7"), STREAK30("streak30"), STREAK100("streak100"), LISTEN10H("listen10h"), SONGS100("songs100"),
    // Badge baru: hanya dari admin.
    CROWN("crown"), DIAMOND("diamond"), SKULL("skull"), GHOST("ghost"), DEVIL("devil"), BOLT("bolt"),
    HEART("heart"), CAT("cat"), ALIEN("alien"), DEV("dev"), DRAGON("dragon"), CLOWN("clown");

    companion object {
        fun fromKey(k: String?): BadgeKind? = entries.firstOrNull { it.key == k }
    }
}

private val VerifiedBlue = Color(0xFF1D9BF0)

/** Warna centang dari kode #RRGGBB pilihan owner. Kosong/salah = biru bawaan. */
fun checkColorOf(hex: String?): Color = hex?.trim()?.takeIf { Regex("^#[0-9a-fA-F]{6}$").matches(it) }?.let { Color(it.substring(1).toInt(16) or (0xFF shl 24)) } ?: VerifiedBlue

/** Gaya tag: warna dasar + efek gerak. Tag bernama khusus (DEVELOPER, OWNER, PRINCESS, ...) punya tema sendiri; tag bebas otomatis berkilau mengikuti warnanya. */
private enum class TagStyle { DEV, OWNER, PRINCESS, ROYAL, CUSTOM }

private fun tagStyle(name: String): TagStyle = when (name.trim().uppercase()) {
    "DEVELOPER", "DEV" -> TagStyle.DEV
    "OWNER" -> TagStyle.OWNER
    "PRINCESS", "PRINCE", "LOVE", "CUTE" -> TagStyle.PRINCESS
    "QUEEN", "KING", "VIP", "ROYAL" -> TagStyle.ROYAL
    else -> TagStyle.CUSTOM
}

/** Tag kustom di bawah nama (DEVELOPER, OWNER, PRINCESS, atau nama bebas) dengan efek berkilau yang bergerak. */
@Composable
fun TagChips(tags: List<VsTag>, modifier: Modifier = Modifier) {
    if (tags.isEmpty()) return
    androidx.compose.foundation.layout.Row(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        tags.forEach { t -> AnimatedTagChip(t) }
    }
}

@Composable
private fun AnimatedTagChip(t: VsTag) {
    val base = runCatching { Color(android.graphics.Color.parseColor(t.color)) }.getOrDefault(Color(0xFF8E8E93))
    val style = tagStyle(t.name)
    val transition = rememberInfiniteTransition(label = "tag")
    val p by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "p")
    val pulse by transition.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
    val a = lighten(base, 0.35f)
    val b = base
    val c = darken(base, 0.15f)
    // Warna kilau tiap gaya.
    val colors: List<Color> = when (style) {
        TagStyle.DEV -> listOf(Color(0xFF7C5CFF), Color(0xFF3FA9FF), Color(0xFFB39DFF), Color(0xFF7C5CFF))
        TagStyle.OWNER -> listOf(Color(0xFFB8860B), Color(0xFFFFF1A8), Color(0xFFFFB020), Color(0xFFB8860B))
        TagStyle.PRINCESS -> listOf(Color(0xFFFF7EB6), Color(0xFFFFD1E8), Color(0xFFC59BFF), Color(0xFFFF7EB6))
        TagStyle.ROYAL -> listOf(Color(0xFFE040FB), Color(0xFFFFE082), Color(0xFFFFC107), Color(0xFFE040FB))
        TagStyle.CUSTOM -> listOf(c, a, b, c)
    }
    val label = when (style) {
        TagStyle.PRINCESS -> "\u2726 " + t.name + " \u2726"
        TagStyle.ROYAL -> "\u2655 " + t.name
        else -> t.name
    }
    val span = 160f
    val sweep = Brush.linearGradient(colors, start = Offset(p * span * 2 - span, 0f), end = Offset(p * span * 2, 0f), tileMode = TileMode.Mirror)
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(50)
    Text(
        label, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, letterSpacing = 0.6.sp,
        style = TextStyle(brush = sweep, shadow = Shadow(colors[1].copy(alpha = 0.55f * pulse), Offset.Zero, 6f + 8f * pulse)),
        modifier = Modifier
            .clip(shape)
            .background(colors[0].copy(alpha = 0.14f))
            .border(1.dp, Brush.linearGradient(colors, start = Offset(p * span * 2 - span, 0f), end = Offset(p * span * 2, span), tileMode = TileMode.Mirror), shape)
            .drawBehind {
                // Kilau kecil berkedip di tepi tag.
                val r = size.height * 0.09f
                drawCircle(Color.White.copy(alpha = 0.9f * pulse), r, Offset(size.width * (0.12f + 0.76f * p), size.height * 0.2f))
                drawCircle(Color.White.copy(alpha = 0.7f * (1.35f - pulse)), r * 0.75f, Offset(size.width * (0.88f - 0.76f * p), size.height * 0.82f))
            }
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Centang biru ala akun terverifikasi. Hanya admin yang bisa memberinya. Ketuk untuk melihat pop-up "Verified". */
@Composable
fun VerifiedBadge(size: Dp = 22.dp, modifier: Modifier = Modifier, color: Color = VerifiedBlue) {
    var showInfo by remember { mutableStateOf(false) }
    Box(modifier) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .clickable { showInfo = true },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(size * 0.52f).clip(CircleShape).background(Color.White))
            Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = color, modifier = Modifier.size(size))
        }
    }
    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("OK") } },
            title = { Text("Verified", fontWeight = FontWeight.Bold) },
            text = { Text("Akun ini sudah diverifikasi secara resmi oleh VIBELYS.") },
        )
    }
}

private val tau = (2 * PI).toFloat()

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
fun BadgeCircle(kind: BadgeKind, earned: Boolean, size: Dp = 52.dp, selected: Boolean = false, modifier: Modifier = Modifier) {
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
