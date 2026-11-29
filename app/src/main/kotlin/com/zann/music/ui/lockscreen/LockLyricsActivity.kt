package com.zann.music.ui.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.zann.music.data.lyrics.Lyrics
import com.zann.music.data.lyrics.LyricsRepository
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.playback.PlayerManager
import com.zann.music.ui.player.rememberBitChordLyricClock

/** Layar lirik yang tampil di atas layar kunci saat layar menyala dan musik sedang diputar. */
class LockLyricsActivity : ComponentActivity() {
    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        SettingsRepository.init(this)
        PlayerManager.initialize(this)
        ContextCompat.registerReceiver(this, unlocked, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            LockLyricsScreen(
                onClose = { finish() },
                onUnlock = {
                    val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                    km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                        override fun onDismissSucceeded() {
                            startActivity(Intent(this@LockLyricsActivity, com.zann.music.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            finish()
                        }
                    })
                },
            )
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(unlocked) }
        super.onDestroy()
    }
}

@Composable
private fun LockLyricsScreen(onClose: () -> Unit, onUnlock: () -> Unit) {
    val title by PlayerManager.currentTitle.collectAsState()
    val artist by PlayerManager.currentArtist.collectAsState()
    val thumbnail by PlayerManager.currentThumbnail.collectAsState()
    val item by PlayerManager.currentItem.collectAsState()
    val durationMs by PlayerManager.durationMs.collectAsState()
    val isPlaying by PlayerManager.isPlaying.collectAsState()
    val playhead = PlayerManager.lyricPlaybackPosition.collectAsState()

    var lyrics by remember(item?.id) { mutableStateOf<Lyrics?>(null) }
    LaunchedEffect(item?.id, title, artist, durationMs) {
        val id = item?.id ?: return@LaunchedEffect
        lyrics = LyricsRepository.lyricsFor(id, title.orEmpty(), artist.orEmpty(), (durationMs / 1000).coerceAtLeast(0))
    }
    val lines = lyrics?.synced.orEmpty()
    val clock = rememberBitChordLyricClock(item?.id ?: "none", playhead, isPlaying, enabled = lines.any { it.timeMs > 0L })
    val active by remember(lines) {
        derivedStateOf { if (lines.isEmpty()) -1 else lines.indexOfLast { it.timeMs <= clock.longValue } }
    }

    // Tema iPhone 16: latar warna sampul yang kabur, jam besar, lirik rata kiri besar yang memudar berdasarkan jarak,
    // kontrol bulat putih, dan garis "home indicator". Keluar dengan menarik layar ke ATAS (tidak ada tombol X).
    val scope = rememberCoroutineScope()
    val dragY = remember { Animatable(0f) }
    var heightPx by remember { mutableStateOf(1f) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalDateTime.now(); delay(15_000) } }
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val dateText = remember(now, locale) { now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)) }
    val timeText = remember(now) { now.format(DateTimeFormatter.ofPattern("HH:mm")) }
    fun dismiss() = scope.launch { dragY.animateTo(-heightPx, tween(220)); onClose() }

    Box(
        Modifier.fillMaxSize().background(Color.Black).onSizeChanged { heightPx = it.height.toFloat() }
            .graphicsLayer { translationY = dragY.value; alpha = (1f - (-dragY.value / heightPx) * 0.6f).coerceIn(0.3f, 1f) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { scope.launch { if (dragY.value < -heightPx * 0.18f) dismiss() else dragY.animateTo(0f, tween(180)) } },
                    onDragCancel = { scope.launch { dragY.animateTo(0f, tween(180)) } },
                ) { change, amount ->
                    change.consume()
                    scope.launch { dragY.snapTo((dragY.value + amount).coerceIn(-heightPx, 0f)) }
                }
            },
    ) {
        AsyncImage(
            model = thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(90.dp).alpha(0.85f),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.9f)))))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp)) {
            Spacer(Modifier.height(24.dp))
            Text(dateText.replaceFirstChar { it.titlecase(locale) }, color = Color.White.copy(alpha = 0.85f), fontSize = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(timeText, color = Color.White.copy(alpha = 0.92f), fontSize = 84.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onUnlock), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(model = thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(title.orEmpty(), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist.orEmpty(), color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
                if (active >= 0) {
                    for (offset in -1..3) {
                        val line = lines.getOrNull(active + offset)?.text?.ifBlank { "♪" } ?: continue
                        val target = when (offset) { 0 -> 1f; -1 -> 0.32f; else -> (0.5f - 0.1f * offset).coerceAtLeast(0.18f) }
                        val alpha by animateFloatAsState(target, tween(350), label = "lockLine")
                        val blurDp by animateFloatAsState(if (offset == 0) 0f else (offset.coerceAtLeast(1) * 1.2f).coerceAtMost(3.5f), tween(350), label = "lockBlur")
                        Text(
                            line, color = Color.White, fontSize = if (offset == 0) 32.sp else 28.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp).blur(blurDp.dp).alpha(alpha),
                        )
                    }
                } else {
                    Text(
                        if (lines.isEmpty() && lyrics != null) "Lirik tidak tersedia" else if (lines.isEmpty()) "Memuat lirik…" else "♪",
                        color = Color.White.copy(alpha = 0.7f), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SkipPrevious, "Sebelumnya", tint = Color.White, modifier = Modifier.size(64.dp).clip(CircleShape).clickable { PlayerManager.previous() }.padding(14.dp))
                Icon(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Putar/jeda", tint = Color.Black,
                    modifier = Modifier.size(76.dp).clip(CircleShape).background(Color.White).clickable { PlayerManager.togglePlayPause() }.padding(16.dp),
                )
                Icon(Icons.Default.SkipNext, "Berikutnya", tint = Color.White, modifier = Modifier.size(64.dp).clip(CircleShape).clickable { PlayerManager.next() }.padding(14.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text("Geser ke atas untuk menutup", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 140.dp, height = 5.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.85f)))
            Spacer(Modifier.height(10.dp))
        }
    }
}
