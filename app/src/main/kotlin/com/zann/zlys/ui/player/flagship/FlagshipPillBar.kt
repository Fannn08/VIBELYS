package com.zann.zlys.ui.player.flagship

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.zlys.playback.audio.AudioOutputs
import com.zann.zlys.ui.theme.InterFontFamily

// ukuran pil seperti di desain Flagship src-final
internal val PillHeight = 23.dp
internal val PillWidth = 99.dp
private val PillTouchHeight = 41.dp
private val PillIconSize = 12.5.dp

// hampir tembus, supaya gambar di belakangnya tetap kelihatan
internal val PillFill = Color.White.copy(alpha = 0.1f)
private val PillLit = Color.White.copy(alpha = 0.2f)

private val PillText = TextStyle(
    fontFamily = InterFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 9.5.sp,
    letterSpacing = (-0.03).em,
    color = Color.White,
)

/**
 * Baris bawah gaya Flagship: pil "diputar di mana" di kiri, lalu [trailing] (tombol kecil bulat),
 * lalu pil lirik | antrean di kanan. Versi ringan dari FlagshipBottomBar src-final, tanpa
 * animasi halaman yang tumbuh dari pil (2.1.17 tidak punya mesin halaman itu).
 */
@Composable
internal fun FlagshipPillBar(
    lyricsActive: Boolean,
    queueActive: Boolean,
    onOutput: () -> Unit,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(PillTouchHeight),
    ) {
        OutputPill(onClick = onOutput, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.weight(1f))
        trailing()
        PagesPill(lyricsActive, queueActive, onLyrics, onQueue)
    }
}

/** Tombol bulat kecil dengan latar kaca tipis, untuk aksi tambahan di samping pil (bagikan, timer tidur). */
@Composable
internal fun PillIconButton(
    icon: ImageVector,
    description: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(PillTouchHeight)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(PillHeight)
                .pressShrink(source)
                .clip(CircleShape)
                .background(if (active) PillLit else PillFill),
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
        }
    }
}

// pil lirik | antrean: satu pil, dua setengah, setengah yang aktif sedikit lebih terang
@Composable
private fun PagesPill(
    lyricsActive: Boolean,
    queueActive: Boolean,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
) {
    val lyricsLabel = stringResource(R.string.flagship_lyrics)
    val queueLabel = stringResource(R.string.flagship_queue)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.height(PillTouchHeight)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .width(PillWidth)
                .height(PillHeight)
                .clip(RoundedCornerShape(50))
                .background(PillFill),
        ) {
            PillHalf(painterResource(R.drawable.flagship_lyrics), lyricsLabel, lyricsActive, onLyrics)
            PillHalf(painterResource(R.drawable.flagship_queue), queueLabel, queueActive, onQueue)
        }
        // garis tipis di antara dua setengah
        Box(
            Modifier
                .width(1.dp)
                .height(15.5.dp)
                .background(Color.White.copy(alpha = 0.38f)),
        )
    }
}

@Composable
private fun RowScope.PillHalf(
    painter: androidx.compose.ui.graphics.painter.Painter,
    description: String,
    lit: Boolean,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .background(if (lit) PillLit else Color.Transparent)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Image(
            painter = painter,
            contentDescription = null,
            modifier = Modifier.size(PillIconSize).pressShrink(source),
        )
    }
}

// di mana musik keluar sekarang: HP, headphone, nama bluetooth, dst.
@Composable
private fun OutputPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val outputs = remember(context) { AudioOutputs(context) }
    DisposableEffect(outputs) {
        outputs.start()
        onDispose { outputs.release() }
    }
    val devices by outputs.devices.collectAsState()
    val active = devices.firstOrNull { it.isActive }

    val label = when {
        active == null -> stringResource(R.string.flagship_output_speaker)
        active.name.isNotBlank() -> active.name
        else -> stringResource(active.kind.labelRes())
    }
    val painter = when {
        active == null || active.kind == AudioOutputs.Kind.PHONE -> painterResource(R.drawable.flagship_output_phone)
        else -> rememberVectorPainter(active.kind.icon())
    }
    val description = stringResource(R.string.flagship_output_change)
    val source = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxHeight()
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .widthIn(min = PillWidth, max = 200.dp)
                .height(PillHeight)
                .pressShrink(source)
                .clip(RoundedCornerShape(50))
                .background(PillFill)
                .padding(horizontal = 11.dp),
        ) {
            Icon(painter = painter, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.5.dp))
            Spacer(Modifier.width(5.dp))
            Text(text = label, style = PillText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// sedikit mengecil di bawah jari, dibaca saat menggambar saja
@Composable
internal fun Modifier.pressShrink(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 700f),
        label = "flagshipPillPress",
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

private fun AudioOutputs.Kind.labelRes(): Int = when (this) {
    AudioOutputs.Kind.PHONE -> R.string.flagship_output_speaker
    AudioOutputs.Kind.WIRED -> R.string.flagship_output_wired
    AudioOutputs.Kind.USB -> R.string.flagship_output_usb
    AudioOutputs.Kind.BLUETOOTH -> R.string.flagship_output_bluetooth
    AudioOutputs.Kind.HDMI -> R.string.flagship_output_hdmi
}

private fun AudioOutputs.Kind.icon() = when (this) {
    AudioOutputs.Kind.PHONE, AudioOutputs.Kind.WIRED -> Icons.Rounded.Headphones
    AudioOutputs.Kind.USB -> Icons.Rounded.Usb
    AudioOutputs.Kind.BLUETOOTH -> Icons.Rounded.Bluetooth
    AudioOutputs.Kind.HDMI -> Icons.Rounded.Tv
}
