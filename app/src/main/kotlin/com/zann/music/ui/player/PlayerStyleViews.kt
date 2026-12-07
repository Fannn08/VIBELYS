package com.zann.music.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.data.settings.PlayerStyle
import com.zann.music.playback.PlayerManager
import com.zann.music.ui.design.Artwork
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/*
 * Gaya pemutar tambahan. Hanya area sampul yang berganti; judul, seekbar, tombol, volume, dan menu pemutar tetap sama.
 * Flagship (bawaan) tidak digambar di sini: memakai tampilan lama tanpa perubahan.
 * Terinspirasi nama gaya di VIBELYS src-final, ditulis ulang versi sederhana (bukan salinan kode aslinya).
 */

/** Gaya yang sudah punya tampilan, dalam urutan di layar Kustomisasi. */
val AvailablePlayerStyles: List<PlayerStyle> = listOf(
    PlayerStyle.FLAGSHIP,
    PlayerStyle.TURNTABLE,
    PlayerStyle.IPOD,
    PlayerStyle.POSTER,
    PlayerStyle.TIMELINE,
    PlayerStyle.LYRICS,
    PlayerStyle.BEDSIDE,
    PlayerStyle.BEDSIDE_TILES,
)

@Composable
fun PlayerStyleArtwork(
    style: PlayerStyle,
    thumbnail: String?,
    title: String,
    artist: String,
    isPlaying: Boolean,
    lyrics: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Lirik punya gulir sendiri, jadi tidak diberi geser ganti lagu.
    if (style == PlayerStyle.LYRICS) {
        Box(modifier.fillMaxSize().padding(horizontal = 26.dp)) { lyrics() }
        return
    }
    BoxWithConstraints(modifier.fillMaxSize().swipeToSkip(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth - 52.dp, maxHeight)
        when (style) {
            PlayerStyle.TURNTABLE -> Turntable(thumbnail, isPlaying, side)
            PlayerStyle.IPOD -> IPod(thumbnail, title, artist, side, maxHeight)
            PlayerStyle.POSTER -> Poster(thumbnail, title, artist, side, maxHeight)
            PlayerStyle.TIMELINE -> Timeline(thumbnail, side)
            PlayerStyle.BEDSIDE -> BigClock(title, artist)
            PlayerStyle.BEDSIDE_TILES -> ClockTiles(thumbnail, side)
            else -> Cover(thumbnail, side)
        }
    }
}

private fun Modifier.swipeToSkip(): Modifier = pointerInput(Unit) {
    var total = 0f
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onHorizontalDrag = { change, dx -> change.consume(); total += dx },
        onDragEnd = {
            val threshold = size.width * 0.22f
            if (total < -threshold) PlayerManager.next() else if (total > threshold) PlayerManager.previous()
        },
    )
}

@Composable
private fun Cover(thumbnail: String?, side: Dp, corner: Dp = 16.dp) {
    Artwork(
        url = thumbnail,
        placeholderKey = thumbnail,
        contentDescription = null,
        shape = RoundedCornerShape(corner),
        placeholderSize = 48.dp,
        modifier = Modifier.size(side),
    )
}

@Composable
private fun Turntable(thumbnail: String?, isPlaying: Boolean, side: Dp) {
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        val spin = Animatable(angle)
        while (true) {
            spin.animateTo(spin.value + 360f, tween(8_000, easing = LinearEasing)) { angle = value }
        }
    }
    Box(Modifier.size(side), contentAlignment = Alignment.Center) {
        Box(Modifier.size(side).graphicsLayer { rotationZ = angle }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(Color(0xFF101012), r)
                for (i in 1..6) drawCircle(Color.White.copy(alpha = 0.07f), r * (0.96f - i * 0.06f), style = Stroke(1.dp.toPx()))
            }
            Cover(thumbnail, side * 0.52f, corner = side)
            Box(Modifier.size(12.dp).clip(CircleShape).background(Color.Black))
        }
        // Lengan jarum: menempel saat diputar, terangkat saat dijeda.
        Canvas(Modifier.fillMaxSize()) {
            val pivot = Offset(size.width * 0.94f, size.height * 0.08f)
            val tip = if (isPlaying) Offset(size.width * 0.76f, size.height * 0.42f) else Offset(size.width * 0.93f, size.height * 0.46f)
            drawLine(Color(0xFFD8D8DC), pivot, tip, strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Color(0xFFD8D8DC), 10.dp.toPx(), pivot)
            drawCircle(Color.White, 6.dp.toPx(), tip)
        }
    }
}

@Composable
private fun IPod(thumbnail: String?, title: String, artist: String, width: Dp, height: Dp) {
    val screen = minOf(width * 0.72f, height * 0.38f)
    val wheel = minOf(width * 0.62f, height * 0.5f)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.width(width).height(screen).clip(RoundedCornerShape(14.dp)).background(Color(0xFFE9EEF2)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(thumbnail, screen - 20.dp, corner = 6.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(artist, color = Color.Black.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.size(wheel).clip(CircleShape).background(Color.White.copy(alpha = 0.9f))) {
            WheelKey(Modifier.align(Alignment.CenterStart), wheel, { PlayerManager.previous() }) {
                Icon(Icons.Filled.FastRewind, "Sebelumnya", tint = Color.DarkGray)
            }
            WheelKey(Modifier.align(Alignment.CenterEnd), wheel, { PlayerManager.next() }) {
                Icon(Icons.Filled.FastForward, "Berikutnya", tint = Color.DarkGray)
            }
            WheelKey(Modifier.align(Alignment.BottomCenter), wheel, { PlayerManager.togglePlayPause() }) {
                Icon(Icons.Filled.PlayArrow, "Putar / jeda", tint = Color.DarkGray)
            }
            Box(
                Modifier.align(Alignment.Center).size(wheel * 0.36f).clip(CircleShape).background(Color(0xFFBFC3C8))
                    .clickable { PlayerManager.togglePlayPause() },
            )
        }
    }
}

@Composable
private fun WheelKey(modifier: Modifier, wheel: Dp, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(modifier.size(wheel * 0.3f).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Poster(thumbnail: String?, title: String, artist: String, width: Dp, height: Dp) {
    Column(Modifier.width(width).clip(RoundedCornerShape(8.dp)).background(Color(0xFFF2EEE6)).padding(14.dp)) {
        Cover(thumbnail, minOf(width - 28.dp, height - 100.dp), corner = 2.dp)
        Text(
            title.uppercase(), color = Color(0xFF16130F), fontWeight = FontWeight.Black, fontSize = 22.sp, lineHeight = 24.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp),
        )
        Text(artist, color = Color(0xFF16130F).copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Timeline(thumbnail: String?, side: Dp) {
    val progress by PlayerManager.progress.collectAsState()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Cover(thumbnail, side * 0.7f)
        Spacer(Modifier.height(20.dp))
        // Deretan batang sebagai penanda perjalanan lagu (hiasan, bukan gelombang suara asli).
        Canvas(Modifier.width(side).height(side * 0.18f)) {
            val bars = 48
            val step = size.width / bars
            for (i in 0 until bars) {
                val h = size.height * (0.25f + 0.75f * ((i * 37 % 19) / 18f))
                val x = step * i + step / 2f
                val played = i / bars.toFloat() <= progress
                drawLine(
                    Color.White.copy(alpha = if (played) 1f else 0.28f),
                    Offset(x, (size.height - h) / 2f), Offset(x, (size.height + h) / 2f),
                    strokeWidth = step * 0.5f, cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun clockText(): String {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    return remember(now / 60_000L) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)) }
}

@Composable
private fun BigClock(title: String, artist: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 26.dp)) {
        Text(clockText(), color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Thin, maxLines = 1)
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(artist, color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ClockTiles(thumbnail: String?, side: Dp) {
    val tile = (side - 12.dp) / 2f
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Cover(thumbnail, tile)
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(tile).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.5f))
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(clockText(), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light, maxLines = 1)
        }
    }
}
