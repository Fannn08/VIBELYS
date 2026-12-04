// OnlineUi.kt
//
// Potongan tampilan untuk chat dan profil orang lain: avatar dengan aura, perekam + pemutar voice note,
// dan halaman profil publik (sampul, foto, centang, tag, aura).

package com.zann.zlys.ui.component

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.zann.zlys.online.OnlineProfile
import com.zann.zlys.ui.fx.AvatarFx
import com.zann.zlys.ui.fx.FxField
import com.zann.zlys.ui.fx.ProfileFx
import com.zann.zlys.ui.screens.profile.RemoteCover
import kotlinx.coroutines.delay
import java.io.File

/** Foto profil bulat dengan aura profilnya (kalau ada); huruf pertama username kalau belum ada foto. */
@Composable
fun OnlineAvatar(
    profile: OnlineProfile?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    withAura: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val fx = if (withAura) ProfileFx.fromKey(profile?.fxActive) else ProfileFx.NONE
    val inner: @Composable () -> Unit = {
        Box(
            Modifier.size(size).clip(CircleShape).background(Color(0xFF3A3A3C))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (profile?.photoUrl != null) {
                AsyncImage(profile.photoUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(name.take(1).uppercase(), color = Color.White, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (fx == ProfileFx.NONE) Box(modifier.size(size)) { inner() } else AvatarFx(fx, size, modifier) { inner() }
}

/** Perekam voice note: AAC 44,1 kHz 128 kbps mono (jernih, seperti VN WhatsApp). */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startAt = 0L

    fun start(): Boolean {
        cancel()
        return runCatching {
            val f = File(context.cacheDir, "vn_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(128_000)
            r.setOutputFile(f.path)
            r.prepare()
            r.start()
            recorder = r; file = f; startAt = System.currentTimeMillis()
            true
        }.getOrElse { cancel(); false }
    }

    /** Berhenti dan kembalikan (berkas, durasi ms); null kalau gagal atau terlalu pendek (< 0,8 detik). */
    fun stop(): Pair<File, Long>? {
        val r = recorder ?: return null
        val f = file
        val ms = System.currentTimeMillis() - startAt
        recorder = null; file = null
        val ok = runCatching { r.stop() }.isSuccess
        runCatching { r.release() }
        if (!ok || f == null || ms < 800L) { f?.delete(); return null }
        return f to ms
    }

    fun cancel() {
        val r = recorder
        val f = file
        recorder = null; file = null
        runCatching { r?.stop() }
        runCatching { r?.release() }
        f?.delete()
    }
}

/** Gelembung voice note: putar/jeda, bilah kemajuan, durasi. */
@Composable
fun VoiceBubble(url: String, durationMs: Long, mine: Boolean) {
    var player by remember(url) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(url) { mutableStateOf(false) }
    var position by remember(url) { mutableLongStateOf(0L) }
    DisposableEffect(url) { onDispose { runCatching { player?.release() }; player = null } }
    LaunchedEffect(playing) {
        while (playing) {
            position = runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: 0L
            delay(120)
        }
    }
    fun toggle() {
        val p = player
        if (p != null) {
            if (playing) { runCatching { p.pause() }; playing = false } else { runCatching { p.start() }; playing = true }
            return
        }
        runCatching {
            val mp = MediaPlayer()
            mp.setDataSource(url)
            mp.setOnPreparedListener { it.start(); playing = true }
            mp.setOnCompletionListener { playing = false; position = 0L; runCatching { it.seekTo(0) } }
            mp.setOnErrorListener { _, _, _ -> playing = false; true }
            mp.prepareAsync()
            player = mp
        }
    }
    val total = durationMs.coerceAtLeast(1L)
    val frac = (position.toFloat() / total).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.width(200.dp)) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = if (mine) 0.25f else 0.18f)).clickable { toggle() },
            contentAlignment = Alignment.Center,
        ) { Text(if (playing) "II" else "▶", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(frac).height(4.dp).background(Color.White))
            }
            val shown = if (playing || position > 0) position else durationMs
            Text(
                "%d:%02d".format(shown / 60000, (shown / 1000) % 60),
                color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * Profil publik (orang lain, atau dirimu dilihat dari chat): sampul, foto + aura, nama + centang, tag, bio, badge,
 * statistik dengar, streak, lagu favorit, tombol chat/tambah teman. Semua dibaca real-time dari dokumen akun
 * (profil dikirim lewat observeProfile), dan halaman bisa digulir supaya tidak ada yang terpotong.
 */
@Composable
fun OnlineProfileView(
    profile: OnlineProfile,
    isFriend: Boolean,
    isMe: Boolean,
    onBack: () -> Unit,
    onChat: () -> Unit,
    onAdd: () -> Unit,
) {
    val fx = ProfileFx.fromKey(profile.fxActive)
    val playerConnection = com.zann.zlys.LocalPlayerConnection.current
    val inset = 20.dp
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(190.dp)) {
                if (profile.coverUrl != null) {
                    RemoteCover(profile.coverUrl, profile.coverKind, profile.coverVer, Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3A0A12), Color(0xFF0A0A0A)))))
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black)))
                TextButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart)) { Text("‹ Kembali", color = Color.White, fontWeight = FontWeight.SemiBold) }
            }
            Column(Modifier.padding(horizontal = inset)) {
                OnlineAvatar(profile, profile.username, 96.dp)
                Spacer(Modifier.height(12.dp))
                OnlineNameRow(name = "@" + profile.username, profile = profile, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            val joined = profile.createdAt?.let {
                "Bergabung " + java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            }.orEmpty()
            com.zann.zlys.ui.screens.profile.ProfileInfoBlock(
                online = profile,
                friendCount = profile.friendCount,
                allTime = com.zann.zlys.viewmodels.ListenTotal("ALL TIME", profile.listenSongs, profile.listenMs),
                streakCurrent = profile.aliveListenStreak,
                streakBest = profile.listenBest,
                joinedText = joined,
                inset = inset,
                showNowListening = false,
                chatStreak = profile.chatStreak,
            )
            if (!isMe) {
                Row(Modifier.padding(horizontal = inset, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isFriend) {
                        Button(onClick = onChat) { Text("Chat") }
                        OutlinedButton(onClick = {}, enabled = false) { Text("Berteman") }
                    } else {
                        Button(onClick = onAdd) { Text("Tambah teman") }
                    }
                }
            }
            com.zann.zlys.ui.screens.profile.FavoriteSongsSection(profile.favSongs, inset) { fav ->
                playerConnection?.playQueue(com.zann.zlys.playback.queues.YouTubeQueue.radio(fav.id))
            }
            Spacer(Modifier.height(120.dp))
        }
        if (fx != ProfileFx.NONE) FxField(fx, Modifier.fillMaxSize(), strength = 0.8f, intro = false)
    }
}
