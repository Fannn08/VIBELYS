package com.zann.music.ui.screens.profile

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
import com.zann.music.R
import com.zann.music.data.profile.BadgeKind
import com.zann.music.data.profile.NameEffect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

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

/** Jumlah centang yang tampil: hanya satu centang verifikasi standar untuk akun verified (pilihan 2-5 dihapus). */
@Suppress("UNUSED_PARAMETER")
fun checkCount(verified: Boolean, checks: Int): Int = if (verified) 1 else 0

/** Warna centang dari kode #RRGGBB pilihan owner. Kosong/salah = biru bawaan. */
fun checkColorOf(hex: String?): Color = hex?.trim()?.takeIf { Regex("^#[0-9a-fA-F]{6}$").matches(it) }?.let { Color(it.substring(1).toInt(16) or (0xFF shl 24)) } ?: VerifiedBlue

/** Beberapa centang berjajar (warna dipilih owner, bawaan biru). */
@Composable
fun VerifiedBadges(count: Int, size: Dp = 22.dp, color: Color = VerifiedBlue) {
    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy((-size.value * 0.12f).dp)) {
        repeat(count) { VerifiedBadge(size, color = color) }
    }
}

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
fun TagChips(tags: List<com.zann.music.data.profile.ProfileTag>, modifier: Modifier = Modifier) {
    if (tags.isEmpty()) return
    androidx.compose.foundation.layout.Row(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        tags.forEach { t -> AnimatedTagChip(t) }
    }
}

@Composable
private fun AnimatedTagChip(t: com.zann.music.data.profile.ProfileTag) {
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

/**
 * Memblokir tangkapan layar dan rekaman layar selama layar ini tampil (FLAG_SECURE), layaknya privasi tingkat tinggi.
 * Hasil tangkapan akan hitam. Flag dilepas otomatis saat layar ditutup.
 */
@Composable
fun SecureScreen() {
    val activity = androidx.compose.ui.platform.LocalContext.current.findActivity()
    androidx.compose.runtime.DisposableEffect(activity) {
        // Proteksi screenshot dimatikan: halaman profil boleh difoto dan direkam.
        if (true) return@DisposableEffect onDispose { }
        val window = activity?.window
        window?.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE,
        )
        onDispose { window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

private fun android.content.Context.findActivity(): android.app.Activity? {
    var ctx: android.content.Context? = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Username dengan efek. Tanpa efek, nama tetap dibuat tebal 3D (bayangan bertingkat) dan memakai warna tema
 * secara eksplisit, jadi selalu terbaca di mode malam maupun terang.
 */
@Composable
fun EffectName(
    text: String,
    effect: NameEffect,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.ExtraBold,
) {
    val base = TextStyle(fontSize = fontSize, fontWeight = fontWeight)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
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

/** Warna cincin avatar untuk efek profil. */
internal fun fxColors(fx: com.zann.music.data.profile.ProfileFx): List<Color> = when (fx) {
    com.zann.music.data.profile.ProfileFx.NONE -> emptyList()
    com.zann.music.data.profile.ProfileFx.LIQUIDGLASS -> listOf(Color(0xFF7CF7FF), Color(0xFFB388FF), Color(0xFFFFFFFF), Color(0xFFFF8AD8))
    com.zann.music.data.profile.ProfileFx.GLITCHSPARK -> listOf(Color(0xFFFF2BD6), Color(0xFF00F0FF), Color(0xFFFFFFFF), Color(0xFF7A00FF))
    com.zann.music.data.profile.ProfileFx.VELVETSMOKE -> listOf(Color(0xFF6C5B9E), Color(0xFF3B2A63), Color(0xFF8E7CC3))
    com.zann.music.data.profile.ProfileFx.GOLDDUST -> listOf(Color(0xFFFFE9A0), Color(0xFFFFC857), Color(0xFFFFFFFF), Color(0xFFD4A017))
    com.zann.music.data.profile.ProfileFx.CIRCUIT -> listOf(Color(0xFF00F0FF), Color(0xFF00FFA3), Color(0xFF3D7BFF))
    com.zann.music.data.profile.ProfileFx.CRIMSONFLAME -> listOf(Color(0xFF8E0E1B), Color(0xFFC81D25), Color(0xFFFF4D2E), Color(0xFF5A0A12))
    com.zann.music.data.profile.ProfileFx.FROSTSHARDS -> listOf(Color(0xFFDFF6FF), Color(0xFF9EDCFF), Color(0xFFFFFFFF), Color(0xFFB9C6FF))
    com.zann.music.data.profile.ProfileFx.VOIDSHADOW -> listOf(Color(0xFF3B1E6E), Color(0xFF1A0B3B), Color(0xFF000000), Color(0xFF5B3A9E))
    com.zann.music.data.profile.ProfileFx.NEONPULSE -> listOf(Color(0xFF00F0FF), Color(0xFFFF2BD6), Color(0xFF7CFFB0))
    com.zann.music.data.profile.ProfileFx.STARFIELD -> listOf(Color(0xFFFFFFFF), Color(0xFFBFD7FF), Color(0xFFFFF3C4))
    com.zann.music.data.profile.ProfileFx.INDIGOSTORM -> listOf(Color(0xFF7C6BFF), Color(0xFF4B3AFF), Color(0xFFB9B2FF))
    com.zann.music.data.profile.ProfileFx.RAINDROP -> listOf(Color(0xFFFFFFFF), Color(0xFFB8BEC8), Color(0xFF8A93A0))
    com.zann.music.data.profile.ProfileFx.WARP -> listOf(Color(0xFFFFFFFF), Color(0xFFC9CED6), Color(0xFF9AA1AC))
    com.zann.music.data.profile.ProfileFx.SOLARFLARE -> listOf(Color(0xFFFF9A3C), Color(0xFFFF5E3A), Color(0xFFFFD27A), Color(0xFFFFF0C2))
    com.zann.music.data.profile.ProfileFx.SIGNATURE -> listOf(Color(0xFFFF8A1F), Color(0xFFB46CFF), Color(0xFFFFFFFF), Color(0xFFFFD36E))
    com.zann.music.data.profile.ProfileFx.BLOODRAIN -> listOf(Color(0xFFB00020), Color(0xFF7A0010), Color(0xFFFF3B3B))
    com.zann.music.data.profile.ProfileFx.BATSWARM -> listOf(Color(0xFF7A4DB8), Color(0xFF3A2160), Color(0xFFB388FF))
    com.zann.music.data.profile.ProfileFx.GHOSTFOG -> listOf(Color(0xFFCFE8D8), Color(0xFF6FA58A), Color(0xFFA8D5BC), Color(0xFFFF2D2D))
    com.zann.music.data.profile.ProfileFx.HELLFIRE -> listOf(Color(0xFFB3150F), Color(0xFFFF3D00), Color(0xFFFF8A00), Color(0xFFFFE08A))
    com.zann.music.data.profile.ProfileFx.DEMONEYES -> listOf(Color(0xFFFF1A1A), Color(0xFFB00000), Color(0xFFFF4D4D), Color(0xFF4A0F5C))
    com.zann.music.data.profile.ProfileFx.SOULS -> listOf(Color(0xFF9FE8FF), Color(0xFFD6F5FF), Color(0xFF7FB6FF), Color(0xFF2979FF))
    com.zann.music.data.profile.ProfileFx.PINKHEARTS -> listOf(Color(0xFFFF6FB5), Color(0xFFFF9ACB), Color(0xFFFFC2DD), Color(0xFFFFFFFF))
    com.zann.music.data.profile.ProfileFx.SAKURAPINK -> listOf(Color(0xFFFFB7D5), Color(0xFFFF8FC0), Color(0xFFFFE0EC))
    com.zann.music.data.profile.ProfileFx.CANDYBUBBLE -> listOf(Color(0xFFFF9ACB), Color(0xFFFFD1E8), Color(0xFFB8F0FF), Color(0xFFFF5FA8))
    com.zann.music.data.profile.ProfileFx.PINKSPARKLE -> listOf(Color(0xFFFF8FD0), Color(0xFFFFC2E8), Color(0xFFFFFFFF), Color(0xFFFF5FB8))
    com.zann.music.data.profile.ProfileFx.CATPAWS -> listOf(Color(0xFFFF8FC0), Color(0xFFFFB3D4), Color(0xFFFFD6E8), Color(0xFFFF5FA8))
    com.zann.music.data.profile.ProfileFx.AURORAWAVE -> listOf(Color(0xFF3DFFB5), Color(0xFF7C5CFF), Color(0xFF3FA9FF), Color(0xFFFFFFFF))
    com.zann.music.data.profile.ProfileFx.FIREFLY -> listOf(Color(0xFFD8FF6B), Color(0xFFFFF59D), Color(0xFFB6F36B), Color(0xFFFFFFFF))
    com.zann.music.data.profile.ProfileFx.SNOWFALL -> listOf(Color(0xFFFFFFFF), Color(0xFFDFF3FF), Color(0xFFB8E1FF))
    com.zann.music.data.profile.ProfileFx.MATRIXRAIN -> listOf(Color(0xFF00FF7F), Color(0xFF00C853), Color(0xFFB9F6CA), Color(0xFFFFFFFF))
    com.zann.music.data.profile.ProfileFx.CONFETTI -> listOf(Color(0xFFFF5C8A), Color(0xFFFFD23F), Color(0xFF3FD0FF), Color(0xFF7CFF6B), Color(0xFFB46CFF))
    com.zann.music.data.profile.ProfileFx.BOBAPOP -> listOf(Color(0xFFE0B48A), Color(0xFFFFE4C4), Color(0xFFC68E5B), Color(0xFF4A2C1A))
    com.zann.music.data.profile.ProfileFx.LAVALAMP -> listOf(Color(0xFFFF7A3D), Color(0xFFFF4DA6), Color(0xFFFFB347), Color(0xFFFFE0F0))
    com.zann.music.data.profile.ProfileFx.MUSICNOTES -> listOf(Color(0xFFFF8AD8), Color(0xFF7CF7FF), Color(0xFFB388FF), Color(0xFFFFFFFF))
    com.zann.music.data.profile.ProfileFx.METEOR -> listOf(Color(0xFFFFFFFF), Color(0xFFBFD7FF), Color(0xFF8AB4FF), Color(0xFFFFF3C4))
    com.zann.music.data.profile.ProfileFx.TOXICGAS -> listOf(Color(0xFFA6FF3D), Color(0xFF39FF14), Color(0xFFE6FF70), Color(0xFF1B5E20))
    com.zann.music.data.profile.ProfileFx.ROSEPETALS -> listOf(Color(0xFFE53950), Color(0xFFB3122C), Color(0xFFFF6B81), Color(0xFFFFD6DC))
    com.zann.music.data.profile.ProfileFx.STARDROP -> listOf(Color(0xFFFFE066), Color(0xFFFFF3B0), Color(0xFFFFC857), Color(0xFFFFFFFF))
    com.zann.music.data.profile.ProfileFx.SYNTHWAVE -> listOf(Color(0xFFFF2BD6), Color(0xFF00F0FF), Color(0xFFFF9A3D), Color(0xFF7A00FF))
    com.zann.music.data.profile.ProfileFx.JELLYFISH -> listOf(Color(0xFF7CF7FF), Color(0xFFB388FF), Color(0xFFFF8AD8), Color(0xFFFFFFFF))
    com.zann.music.data.profile.ProfileFx.EMERALDFIRE -> listOf(Color(0xFF00E676), Color(0xFF1DE9B6), Color(0xFFB9F6CA), Color(0xFFFFD54F))
}

/**
 * Efek sampul ala Discord: partikel bergerak di atas sampul (tiap efek punya gerak sendiri: kelopak jatuh, bara naik,
 * bintang berkelip, petir, dll). Saat dibuka partikel membanjir dulu lalu mereda. Tidak menangkap sentuhan.
 */
@Composable
fun ProfileFxOverlay(fx: com.zann.music.data.profile.ProfileFx, modifier: Modifier = Modifier, strength: Float = 1f) {
    if (fx == com.zann.music.data.profile.ProfileFx.NONE) return
    com.zann.music.ui.components.FxField(fx, modifier, strength = strength)
}

/** Warna tema untuk cincin avatar dan cahaya profil. */
internal fun effectColors(effect: NameEffect): List<Color> = when (effect) {
    NameEffect.NONE -> emptyList()
    NameEffect.GRADIENT -> listOf(Color(0xFFFF6EC7), Color(0xFF8E7BFF), Color(0xFF3FA9FF))
    NameEffect.GLOW, NameEffect.SHIMMER -> listOf(Color(0xFFFFFFFF), Color(0xFF8AB4FF))
    NameEffect.RAINBOW -> List(7) { Color.hsv(it * 60f, 0.8f, 1f) }
    NameEffect.FIRE -> listOf(Color(0xFFFFE08A), Color(0xFFFF7A18), Color(0xFFFF3D2E))
    NameEffect.NEON -> listOf(Color(0xFF7CFFE6), Color(0xFF00E5C0))
    NameEffect.GLITCH -> listOf(Color(0xFFFF2D55), Color(0xFF00E5FF))
    NameEffect.BLOOD -> listOf(Color(0xFFFF1744), Color(0xFF5A0000))
    NameEffect.GHOST -> listOf(Color(0xFFEAF2FF), Color(0xFF8FA8D8))
    NameEffect.TOXIC -> listOf(Color(0xFFB2FF59), Color(0xFF00E676))
    NameEffect.ICE -> listOf(Color(0xFFFFFFFF), Color(0xFF4FC3F7))
    NameEffect.GOLD -> listOf(Color(0xFFFFF1A8), Color(0xFFFFC107), Color(0xFFB8860B))
    NameEffect.JELLY -> listOf(Color(0xFFFF7EB6), Color(0xFFFFD36E), Color(0xFF7EE8FF))
    NameEffect.CANDY -> listOf(Color(0xFFFF8FD8), Color(0xFFFFF176), Color(0xFF80F0FF))
    NameEffect.ALIEN -> listOf(Color(0xFF39FF14), Color(0xFFB400FF))
    NameEffect.PUMPKIN -> listOf(Color(0xFFFF8A00), Color(0xFF9C27B0))
    NameEffect.AURORA -> listOf(Color(0xFF5CFFB8), Color(0xFF4FC3F7), Color(0xFFB388FF))
    NameEffect.SAKURANAME -> listOf(Color(0xFFFFD6E8), Color(0xFFFF9CC8), Color(0xFFFFFFFF))
    NameEffect.GALAXY -> listOf(Color(0xFF5B3DF5), Color(0xFFB45CFF), Color(0xFFFF7AD9))
    NameEffect.SUNSET -> listOf(Color(0xFFFFB36B), Color(0xFFFF7A9E), Color(0xFFB57CFF))
    NameEffect.HOLOGRAM -> listOf(Color(0xFF7CF7FF), Color(0xFFFF9AE8), Color(0xFFFFFFFF))
    NameEffect.BUBBLETEA -> listOf(Color(0xFFB07A55), Color(0xFFFFE9CF))
    NameEffect.KITTY -> listOf(Color(0xFFFF8FC0), Color(0xFFFFFFFF))
    NameEffect.WOBBLE -> listOf(Color(0xFFFFB3C7), Color(0xFFFFE29A), Color(0xFFA8D8FF))
    NameEffect.POPCORN -> listOf(Color(0xFFFFE066), Color(0xFFFFC83D))
    NameEffect.PIXEL -> listOf(Color(0xFF7CFF8B), Color(0xFFFF7CE0))
}

private fun effectParticles(effect: NameEffect): List<String> = when (effect) {
    NameEffect.NONE -> emptyList()
    NameEffect.GRADIENT -> listOf("💫", "✨")
    NameEffect.GLOW, NameEffect.SHIMMER -> listOf("✨", "⭐")
    NameEffect.RAINBOW -> listOf("🌈", "⭐", "✨")
    NameEffect.FIRE -> listOf("🔥", "✨", "🔥")
    NameEffect.NEON -> listOf("⚡", "✨")
    NameEffect.GLITCH -> listOf("👾", "⚡", "💥")
    NameEffect.BLOOD -> listOf("🩸", "🦇", "🩸", "💀")
    NameEffect.GHOST -> listOf("👻", "💀", "👻")
    NameEffect.TOXIC -> listOf("☣️", "🧪", "☠️")
    NameEffect.ICE -> listOf("❄️", "✨", "❄️")
    NameEffect.GOLD -> listOf("✨", "💰", "👑")
    NameEffect.JELLY -> listOf("🍮", "💖", "🫧")
    NameEffect.CANDY -> listOf("🍭", "🍬", "💖", "🧁")
    NameEffect.ALIEN -> listOf("👽", "🛸", "✨")
    NameEffect.PUMPKIN -> listOf("🎃", "🦇", "🕸️")
    NameEffect.AURORA -> listOf("✨", "🌌", "💫")
    NameEffect.SAKURANAME -> listOf("🌸", "💮", "🌸")
    NameEffect.GALAXY -> listOf("🌌", "⭐", "🪐", "✨")
    NameEffect.SUNSET -> listOf("🌇", "☁️", "✨")
    NameEffect.HOLOGRAM -> listOf("💿", "✨", "🔮")
    NameEffect.BUBBLETEA -> listOf("🧋", "🫧", "🤎")
    NameEffect.KITTY -> listOf("🐱", "🐾", "💖")
    NameEffect.WOBBLE -> listOf("🥴", "🌀", "💫")
    NameEffect.POPCORN -> listOf("🍿", "🧈", "✨")
    NameEffect.PIXEL -> listOf("👾", "🕹️", "⭐")
}

/** Naik = api/hantu/gelembung; turun = salju/darah/hujan. */
private fun fallsDown(effect: NameEffect) = effect == NameEffect.ICE || effect == NameEffect.BLOOD || effect == NameEffect.TOXIC || effect == NameEffect.CANDY || effect == NameEffect.SAKURANAME || effect == NameEffect.POPCORN

/**
 * Lapisan partikel di atas sampul profil: emoji melayang sesuai efek nama (api, hantu, kelelawar, permen, dst).
 * Tidak menangkap sentuhan.
 */
@Composable
fun ProfileEffectOverlay(effect: NameEffect, modifier: Modifier = Modifier) {
    val glyphs = effectParticles(effect)
    if (glyphs.isEmpty()) return
    val t by rememberInfiniteTransition(label = "fxOverlay").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    val down = fallsDown(effect)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val n = 14
        for (i in 0 until n) {
            val glyph = glyphs[i % glyphs.size]
            val xf = ((i * 0.6180339f) % 1f) * 0.92f + 0.02f
            val loops = if (i % 3 == 0) 2 else 1
            val sizeSp = (13 + (i * 7) % 13).sp
            Text(
                glyph, fontSize = sizeSp,
                modifier = Modifier.graphicsLayer {
                    val ph = (t * loops + i / n.toFloat()) % 1f
                    val y = if (down) ph else 1f - ph
                    translationX = w * xf + sin((ph * 2f + i) * tau) * 14f
                    translationY = h * y - 20f
                    alpha = sin(ph * PI.toFloat()).coerceIn(0f, 1f) * 0.9f
                    rotationZ = sin((ph + i) * tau) * 25f
                },
            )
        }
    }
}

private val tau = (2 * PI).toFloat()

@Composable
internal fun effectLabel(effect: NameEffect): String = effect.label ?: stringResource(
    when (effect) {
        NameEffect.NONE -> R.string.effect_none
        NameEffect.GRADIENT -> R.string.effect_gradient
        NameEffect.GLOW -> R.string.effect_glow
        NameEffect.SHIMMER -> R.string.effect_shimmer
        NameEffect.RAINBOW -> R.string.effect_rainbow
        NameEffect.FIRE -> R.string.effect_fire
        NameEffect.NEON -> R.string.effect_neon
        NameEffect.GLITCH -> R.string.effect_glitch
        NameEffect.BLOOD -> R.string.effect_blood
        NameEffect.GHOST -> R.string.effect_ghost
        NameEffect.TOXIC -> R.string.effect_toxic
        NameEffect.ICE -> R.string.effect_ice
        NameEffect.GOLD -> R.string.effect_gold
        NameEffect.JELLY -> R.string.effect_jelly
        NameEffect.CANDY -> R.string.effect_candy
        NameEffect.ALIEN -> R.string.effect_alien
        NameEffect.PUMPKIN -> R.string.effect_pumpkin
        // Efek baru memakai label bawaan di enum (tidak pernah sampai ke sini).
        else -> R.string.effect_none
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
        BadgeKind.CROWN -> R.string.badge_crown
        BadgeKind.DIAMOND -> R.string.badge_diamond
        BadgeKind.SKULL -> R.string.badge_skull
        BadgeKind.GHOST -> R.string.badge_ghost
        BadgeKind.DEVIL -> R.string.badge_devil
        BadgeKind.BOLT -> R.string.badge_bolt
        BadgeKind.HEART -> R.string.badge_heart
        BadgeKind.CAT -> R.string.badge_cat
        BadgeKind.ALIEN -> R.string.badge_alien
        BadgeKind.DEV -> R.string.badge_dev
        BadgeKind.DRAGON -> R.string.badge_dragon
        BadgeKind.CLOWN -> R.string.badge_clown
    },
)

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
