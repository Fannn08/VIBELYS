package com.zann.music.ui.screens.profile

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.zann.music.R
import com.zann.music.data.profile.BadgeKind
import com.zann.music.data.profile.NameEffect

/** Delapan latar bawaan untuk sampul profil. Urutan tidak boleh berubah (indeksnya disimpan). */
internal val BannerPresets: List<List<Color>> = listOf(
    listOf(Color(0xFF0F4C5C), Color(0xFF3A2E83)),
    listOf(Color(0xFF6A1B9A), Color(0xFFFF7043)),
    listOf(Color(0xFF05020F), Color(0xFF2A0F3D)),
    listOf(Color(0xFF14204A), Color(0xFF5B2A86)),
    listOf(Color(0xFF020617), Color(0xFF0B1B4B)),
    listOf(Color(0xFF134E4A), Color(0xFF65A30D)),
    listOf(Color(0xFF831843), Color(0xFFF472B6)),
    listOf(Color(0xFF111111), Color(0xFF4B4B52)),
)

internal fun bannerBrush(index: Int): Brush {
    val c = BannerPresets[index.coerceIn(0, BannerPresets.lastIndex)]
    return Brush.linearGradient(c, start = Offset(0f, 0f), end = Offset(900f, 700f))
}

private val VerifiedBlue = Color(0xFF1D9BF0)

/** Centang biru ala akun terverifikasi. Hanya admin yang bisa memberinya. */
@Composable
fun VerifiedBadge(size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size * 0.52f).clip(CircleShape).background(Color.White))
        Icon(Icons.Filled.Verified, contentDescription = null, tint = VerifiedBlue, modifier = Modifier.size(size))
    }
}

/** Username dengan efek. [NameEffect.NONE] memakai teks biasa tanpa animasi. */
@Composable
fun EffectName(
    text: String,
    effect: NameEffect,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.ExtraBold,
) {
    val base = TextStyle(fontSize = fontSize, fontWeight = fontWeight)
    if (effect == NameEffect.NONE) {
        Text(text, modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis, style = base.copy(color = MaterialTheme.colorScheme.onSurface))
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
    val style = when (effect) {
        NameEffect.GRADIENT -> base.copy(brush = sweep(listOf(Color(0xFFFF6EC7), Color(0xFF8E7BFF), Color(0xFF3FA9FF))))
        NameEffect.RAINBOW -> base.copy(
            brush = sweep(List(7) { Color.hsv(it * 60f, 0.8f, 1f) }),
        )
        NameEffect.SHIMMER -> base.copy(brush = sweep(listOf(Color(0xFF9AA0A6), Color.White, Color(0xFF9AA0A6))))
        NameEffect.FIRE -> base.copy(brush = sweep(listOf(Color(0xFFFFE08A), Color(0xFFFF7A18), Color(0xFFFF3D2E))))
        NameEffect.GLOW -> base.copy(
            color = Color.White,
            shadow = Shadow(Color(0xFF8AB4FF), Offset.Zero, 10f + 22f * pulse),
        )
        NameEffect.NEON -> base.copy(
            color = Color(0xFF7CFFE6),
            shadow = Shadow(Color(0xFF00E5C0), Offset.Zero, 8f + 20f * pulse),
        )
        NameEffect.NONE -> base
    }
    Text(text, modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
}

@Composable
internal fun effectLabel(effect: NameEffect): String = stringResource(
    when (effect) {
        NameEffect.NONE -> R.string.effect_none
        NameEffect.GRADIENT -> R.string.effect_gradient
        NameEffect.GLOW -> R.string.effect_glow
        NameEffect.SHIMMER -> R.string.effect_shimmer
        NameEffect.RAINBOW -> R.string.effect_rainbow
        NameEffect.FIRE -> R.string.effect_fire
        NameEffect.NEON -> R.string.effect_neon
    },
)

@Composable
internal fun badgeLabel(kind: BadgeKind): String = stringResource(
    when (kind) {
        BadgeKind.EARLY -> R.string.badge_early
        BadgeKind.STREAK7 -> R.string.badge_streak7
        BadgeKind.STREAK30 -> R.string.badge_streak30
        BadgeKind.STREAK100 -> R.string.badge_streak100
        BadgeKind.LISTEN10H -> R.string.badge_listen10h
        BadgeKind.SONGS100 -> R.string.badge_songs100
    },
)

private fun badgeIcon(kind: BadgeKind): ImageVector = when (kind) {
    BadgeKind.EARLY -> Icons.Filled.WorkspacePremium
    BadgeKind.STREAK7, BadgeKind.STREAK30, BadgeKind.STREAK100 -> Icons.Filled.LocalFireDepartment
    BadgeKind.LISTEN10H -> Icons.Filled.Schedule
    BadgeKind.SONGS100 -> Icons.Filled.MusicNote
}

private fun badgeColor(kind: BadgeKind): Color = when (kind) {
    BadgeKind.EARLY -> Color(0xFFFFC94D)
    BadgeKind.STREAK7 -> Color(0xFFFF8A3D)
    BadgeKind.STREAK30 -> Color(0xFFB45CFF)
    BadgeKind.STREAK100 -> Color(0xFF3FE0FF)
    BadgeKind.LISTEN10H -> Color(0xFFFFC94D)
    BadgeKind.SONGS100 -> Color(0xFFB07CFF)
}

/** Badge bulat. [earned] = false tampil abu-abu (terkunci). [selected] memberi cincin tebal. */
@Composable
fun BadgeCircle(kind: BadgeKind, earned: Boolean, size: Dp = 52.dp, selected: Boolean = false, modifier: Modifier = Modifier) {
    val color = if (earned) badgeColor(kind) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (earned) color.copy(alpha = 0.14f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .border(if (selected) 3.dp else 2.dp, color.copy(alpha = if (earned) 0.95f else 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(badgeIcon(kind), contentDescription = null, tint = color, modifier = Modifier.size(size * 0.5f))
    }
}
