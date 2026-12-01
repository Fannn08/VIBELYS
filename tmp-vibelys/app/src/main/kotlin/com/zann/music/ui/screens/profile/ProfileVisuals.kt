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

/** Beberapa centang biru berjajar. */
@Composable
fun VerifiedBadges(count: Int, size: Dp = 22.dp) {
    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy((-size.value * 0.12f).dp)) {
        repeat(count) { VerifiedBadge(size) }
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
fun VerifiedBadge(size: Dp = 22.dp, modifier: Modifier = Modifier) {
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
            Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = VerifiedBlue, modifier = Modifier.size(size))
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
            else -> Unit
        }
    }
    Text(text, modifier = modifier.then(motion), maxLines = 1, overflow = TextOverflow.Ellipsis, style = style)
}

/** Warna cincin avatar untuk efek profil. */
internal fun fxColors(fx: com.zann.music.data.profile.ProfileFx): List<Color> = when (fx) {
    com.zann.music.data.profile.ProfileFx.NONE -> emptyList()
    com.zann.music.data.profile.ProfileFx.SAKURA -> listOf(Color(0xFFFFB7D5), Color(0xFFFF7EB6), Color(0xFFFFE0EC))
    com.zann.music.data.profile.ProfileFx.AURORA -> listOf(Color(0xFF3DFFC0), Color(0xFF4F8BFF), Color(0xFFB36BFF))
    com.zann.music.data.profile.ProfileFx.GALAXY -> listOf(Color(0xFF7B5CFF), Color(0xFFFF6AD5), Color(0xFF3FA9FF))
    com.zann.music.data.profile.ProfileFx.SPARKLE -> listOf(Color(0xFFFFF1A8), Color(0xFFFFC107), Color(0xFFB8860B))
    com.zann.music.data.profile.ProfileFx.EMBER -> listOf(Color(0xFFFFE08A), Color(0xFFFF7A18), Color(0xFFFF3D2E))
    com.zann.music.data.profile.ProfileFx.CONFETTI -> listOf(Color(0xFFFF5C8A), Color(0xFFFFD24D), Color(0xFF4DD0FF), Color(0xFF8CFF7A))
    com.zann.music.data.profile.ProfileFx.NEONRAIN -> listOf(Color(0xFF00F0FF), Color(0xFFFF2BD6))
    com.zann.music.data.profile.ProfileFx.SNOW -> listOf(Color(0xFFFFFFFF), Color(0xFF9FD8FF))
}

/**
 * Efek profil ala Discord: partikel yang digambar di atas sampul (kelopak sakura, aurora, bintang, bara, konfeti,
 * hujan neon, salju). Tidak menangkap sentuhan.
 */
@Composable
fun ProfileFxOverlay(fx: com.zann.music.data.profile.ProfileFx, modifier: Modifier = Modifier) {
    if (fx == com.zann.music.data.profile.ProfileFx.NONE) return
    // Ledakan pembuka ala Discord: saat profil dibuka partikel membanjiri seluruh layar, lalu mereda jadi hujan tipis.
    val intro = androidx.compose.runtime.remember(fx) { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(fx) { intro.snapTo(1f); intro.animateTo(0f, tween(3200, delayMillis = 400, easing = LinearEasing)) }
    val boost = 1f + 2.4f * intro.value
    val t by rememberInfiniteTransition(label = "pfx").animateFloat(
        0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    val colors = fxColors(fx)
    Canvas(modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        fun fr(i: Int, k: Int) = ((i * 0.6180339f * (k + 1)) % 1f)
        when (fx) {
            com.zann.music.data.profile.ProfileFx.AURORA -> {
                for (b in 0 until 3) {
                    val ph = (t + b / 3f) % 1f
                    val y = h * (0.15f + 0.25f * b) + sin(ph * tau) * h * 0.06f
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, colors[b % colors.size].copy(alpha = 0.38f), Color.Transparent), startX = -w * 0.3f + ph * w * 0.6f, endX = w * 0.7f + ph * w * 0.6f),
                        topLeft = Offset(0f, y), size = Size(w, h * 0.22f),
                    )
                }
            }
            com.zann.music.data.profile.ProfileFx.GALAXY, com.zann.music.data.profile.ProfileFx.SPARKLE -> {
                if (fx == com.zann.music.data.profile.ProfileFx.GALAXY) drawRect(Brush.radialGradient(listOf(colors[0].copy(alpha = 0.28f), Color.Transparent), Offset(w * 0.7f, h * 0.3f), w * 0.8f))
                for (i in 0 until (26 * boost).toInt()) {
                    val tw = sin((t * 2f + fr(i, 3)) * tau).coerceAtLeast(0f)
                    val r = (3f + 9f * fr(i, 5)) * (0.4f + tw) * (1f + 0.6f * intro.value)
                    sparkle(Offset(w * fr(i, 1), h * fr(i, 2)), r, colors[i % colors.size], 0.3f + 0.7f * tw)
                }
            }
            com.zann.music.data.profile.ProfileFx.NEONRAIN -> {
                for (i in 0 until (22 * boost).toInt()) {
                    val ph = (t * (1 + i % 3) + fr(i, 4)) % 1f
                    val x = w * fr(i, 1); val y = h * ph
                    drawLine(colors[i % colors.size].copy(alpha = 0.75f * (1f - ph * 0.5f)), Offset(x, y - 26f), Offset(x - 5f, y), strokeWidth = 3f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            else -> {
                val rising = fx == com.zann.music.data.profile.ProfileFx.EMBER
                val n = if (fx == com.zann.music.data.profile.ProfileFx.SNOW) 34 else 24
                for (i in 0 until (n * boost).toInt()) {
                    val loops = 1 + i % 2
                    val ph = (t * loops + fr(i, 4)) % 1f
                    val y = if (rising) h * (1f - ph) else h * ph
                    val x = w * fr(i, 1) + sin((ph * 2f + i) * tau) * 18f
                    val col = colors[i % colors.size]
                    val a = sin(ph * PI.toFloat()).coerceIn(0f, 1f)
                    when (fx) {
                        com.zann.music.data.profile.ProfileFx.SAKURA -> rotate(ph * 360f * (1 + i % 3), Offset(x, y)) {
                            drawOval(col.copy(alpha = 0.85f * a), Offset(x - 7f, y - 4f), Size(14f + 6f * fr(i, 6), 8f))
                        }
                        com.zann.music.data.profile.ProfileFx.CONFETTI -> rotate(ph * 540f, Offset(x, y)) {
                            drawRect(col.copy(alpha = 0.9f * a), Offset(x - 5f, y - 3f), Size(10f, 6f))
                        }
                        com.zann.music.data.profile.ProfileFx.EMBER -> {
                            drawCircle(col.copy(alpha = 0.25f * a), 10f, Offset(x, y))
                            drawCircle(col.copy(alpha = 0.95f * a), 3.5f, Offset(x, y))
                        }
                        else -> drawCircle(Color.White.copy(alpha = 0.85f * a), 2.5f + 3f * fr(i, 6), Offset(x, y))
                    }
                }
            }
        }
    }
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
}

/** Naik = api/hantu/gelembung; turun = salju/darah/hujan. */
private fun fallsDown(effect: NameEffect) = effect == NameEffect.ICE || effect == NameEffect.BLOOD || effect == NameEffect.TOXIC || effect == NameEffect.CANDY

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
internal fun effectLabel(effect: NameEffect): String = stringResource(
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
 * Badge medali elegan: cakram kaca gelap, cincin logam tipis, cahaya halus sewarna badge, dan satu kilau kecil.
 * [earned] = false tampil redup terkunci. [selected] memberi cincin putih.
 */
@Composable
fun BadgeCircle(kind: BadgeKind, earned: Boolean, size: Dp = 52.dp, selected: Boolean = false, modifier: Modifier = Modifier) {
    val color = if (earned) badgeColor(kind) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
    val twinkle by rememberInfiniteTransition(label = "badge").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "tw",
    )
    val light = lighten(color, 0.6f)
    val dark = darken(color, 0.5f)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val d = this.size.minDimension
            val r = d / 2f
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val body = r * 0.9f
            if (earned) drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.30f), Color.Transparent), c, r), r)
            // cincin logam tipis
            drawCircle(Brush.sweepGradient(listOf(light, color, dark, color, light), c), body, c)
            val inner = body * 0.90f
            // cakram kaca gelap
            drawCircle(Brush.verticalGradient(listOf(Color(0xFF1B1D25), Color(0xFF0A0B0F)), c.y - inner, c.y + inner), inner, c)
            // cahaya warna dari bawah
            if (earned) drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.32f), Color.Transparent), Offset(c.x, c.y + inner * 0.55f), inner * 1.05f), inner, c)
            // kilau tipis di atas
            drawArc(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = if (earned) 0.30f else 0.10f), Color.Transparent), c.y - inner, c.y),
                startAngle = 205f, sweepAngle = 130f, useCenter = false,
                topLeft = Offset(c.x - inner * 0.86f, c.y - inner * 0.9f), size = Size(inner * 1.72f, inner * 1.72f),
                style = Stroke(width = inner * 0.07f),
            )
            if (selected) drawCircle(Color.White, r * 0.98f, c, style = Stroke(width = d * 0.045f))
            if (earned) {
                val k = sin(twinkle * tau).coerceAtLeast(0f)
                sparkle(Offset(c.x + r * 0.74f, c.y - r * 0.74f), r * (0.08f + 0.16f * k), Color.White, 0.3f + 0.7f * k)
            }
        }
        val icon = badgeIcon(kind)
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (earned) lighten(color, 0.35f) else color, modifier = Modifier.size(size * 0.44f))
        } else {
            Text(badgeEmoji(kind), fontSize = (size.value * 0.40f).sp, modifier = Modifier.graphicsLayer { alpha = if (earned) 1f else 0.35f })
        }
    }
}
