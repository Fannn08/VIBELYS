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

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AsyncImage(
            model = thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(48.dp).alpha(0.55f),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.85f))),
            ),
        )
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
                )
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(title.orEmpty(), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist.orEmpty(), color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(
                    Icons.Default.Close, "Tutup", tint = Color.White,
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClose).padding(8.dp),
                )
            }
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center) {
                if (active >= 0) {
                    for (offset in -1..3) {
                        val index = active + offset
                        val line = lines.getOrNull(index)?.text?.ifBlank { "♪" } ?: continue
                        val target = when (offset) { 0 -> 1f; -1 -> 0.3f; else -> 0.4f / offset }
                        val alpha by animateFloatAsState(target, label = "lockLine")
                        Text(
                            line,
                            color = Color.White,
                            fontSize = if (offset == 0) 30.sp else 22.sp,
                            lineHeight = if (offset == 0) 38.sp else 28.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).alpha(alpha),
                        )
                    }
                } else {
                    Text(
                        if (lines.isEmpty() && lyrics != null) "Lirik tidak tersedia" else if (lines.isEmpty()) "Memuat lirik…" else "♪",
                        color = Color.White.copy(alpha = 0.7f), fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SkipPrevious, "Sebelumnya", tint = Color.White, modifier = Modifier.size(56.dp).clip(CircleShape).clickable { PlayerManager.previous() }.padding(12.dp))
                Icon(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Putar/jeda", tint = Color.Black,
                    modifier = Modifier.size(68.dp).clip(CircleShape).background(Color.White).clickable { PlayerManager.togglePlayPause() }.padding(14.dp),
                )
                Icon(Icons.Default.SkipNext, "Berikutnya", tint = Color.White, modifier = Modifier.size(56.dp).clip(CircleShape).clickable { PlayerManager.next() }.padding(12.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "Buka kunci untuk membuka aplikasi",
                color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onUnlock).padding(8.dp),
            )
        }
    }
}
