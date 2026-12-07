package com.zann.music.ui.screens.room

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.SurfaceView
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.zann.music.data.room.ChatMessage
import com.zann.music.data.room.watch.WatchKind
import com.zann.music.data.room.watch.WatchPlayerError
import com.zann.music.data.room.watch.WatchPlayerStatus
import com.zann.music.data.room.watch.WatchQuality
import com.zann.music.data.room.watch.WatchQualityPicker
import com.zann.music.data.room.watch.WatchSources
import com.zann.music.data.room.watch.WatchTime
import com.zann.music.data.youtube.StreamResolver
import com.zann.music.data.youtube.UploaderInfo
import com.zann.music.data.youtube.YtChannelRef
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.data.youtube.YtFormat
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraSurface
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Kontrol pemutar tersembunyi otomatis setelah sekian milidetik tanpa sentuhan (saat video diputar), seperti YouTube. */
private const val CONTROLS_HIDE_MS = 3_000L

/** Lama pesan chat baru tampil di atas video layar penuh. */
private const val CHAT_FLASH_MS = 7_000L

/**
 * Area nobar di atas daftar peserta. Pemutarnya milik [RoomSession], jadi menutup layar ini hanya melepas
 * tampilan video; suara dan posisi terus berjalan.
 *
 * Pemutar bergaya YouTube: kontrol transparan (Play/Pause untuk Host, `0:06 / 5:25`, seekbar tipis di tepi bawah,
 * ikon Full Screen) muncul saat layar video disentuh dan hilang sendiri setelah 3 detik. Full Screen membuka
 * [Dialog] layar penuh: System Bars disembunyikan dan orientasi dipaksa landscape; keluar (tombol atau Back HP)
 * mengembalikan orientasi. Pemutar, suara voice chat, dan posisi video tidak terputus karena semuanya milik [RoomSession].
 */
@Composable
fun WatchSection(vm: LiveRoomViewModel, state: LiveRoomUiState, modifier: Modifier = Modifier) {
    val watch = state.watch
    var showLoad by remember { mutableStateOf(false) }
    // Channel yang sedang dibuka Host (halaman video khusus channel); null = tidak ada.
    var channelRef by remember { mutableStateOf<YtChannelRef?>(null) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    // Nobar dihentikan saat layar penuh: tutup dialog supaya orientasi kembali normal.
    LaunchedEffect(watch == null) { if (watch == null) fullscreen = false }

    if (watch == null) {
        if (state.isHost) {
            Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Nonton bareng dari YouTube", color = VyoraTextMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { showLoad = true }, enabled = !state.watchBusy) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = VyoraAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Nobar", color = VyoraAccent, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    } else {
        val player = vm.player
        var pos by remember { mutableStateOf(0L) }
        var buffered by remember { mutableStateOf(0L) }
        // Posisi dan garis penyangga dibaca 4x per detik supaya seekbar dan waktu berjalan terasa real-time.
        LaunchedEffect(watch.sourceKey) {
            while (true) {
                pos = player.positionMs()
                buffered = player.bufferedMs()
                delay(250)
            }
        }
        val title = watch.title.ifBlank { "Nobar" }
        // Channel + foto profil dari server (dipilih Host dari Beranda YouTube). Kalau kosong (server lama belum
        // di-deploy ulang, atau Host menempel tautan), tanyakan ke NewPipe: ekstraksi yang sama dengan pemutar,
        // jadi biasanya sudah ada di cache. Gagal = tetap huruf inisial, tidak ada galat yang tampil.
        val serverChannel = watch.channel
        val serverAvatar = watch.channelAvatar
        val uploader by produceState<UploaderInfo?>(null, watch.sourceKey, serverChannel, serverAvatar) {
            value = null
            if (watch.kind != WatchKind.YOUTUBE || (serverChannel.isNotBlank() && serverAvatar.isNotBlank())) return@produceState
            val id = WatchSources.youtubeId(watch.url) ?: return@produceState
            value = withContext(Dispatchers.IO) { runCatching { StreamResolver.uploaderOf(id) }.getOrNull() }
        }
        val channel = serverChannel.ifBlank { uploader?.name.orEmpty() }
        val channelAvatar = serverAvatar.ifBlank { uploader?.avatarUrl.orEmpty() }
        // Host bisa mengetuk foto / nama channel untuk membuka daftar video channel itu. Server hanya menyimpan nama + foto,
        // jadi id channel dicari dari id video (sudah ada di cache pemutar); [uploader] mengisinya kalau sudah terbaca.
        val watchVideoId = if (watch.kind == WatchKind.YOUTUBE) WatchSources.youtubeId(watch.url) else null
        val openChannel: (() -> Unit)? = if (state.isHost && watchVideoId != null) {
            {
                channelRef = YtChannelRef(
                    id = uploader?.channelId,
                    name = channel,
                    avatar = channelAvatar.ifBlank { null },
                    videoId = watchVideoId,
                )
            }
        } else null

        Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            val frame = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp))
            if (fullscreen) {
                // Videonya sedang di layar penuh; sisakan bingkai supaya tata letak room tidak melompat.
                Box(frame.background(Color.Black), contentAlignment = Alignment.Center) {
                    Text("Diputar di layar penuh", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                }
            } else {
                WatchVideoPlayer(
                    vm = vm, state = state, title = title, channel = channel, positionMs = pos, bufferedMs = buffered,
                    fullscreen = false, onToggleFullscreen = { fullscreen = true }, modifier = frame,
                )
            }

            WatchDetailPanel(
                title = title, channel = channel, channelAvatar = channelAvatar, kind = watch.kind, isHost = state.isHost, busy = state.watchBusy,
                st = state.watchPlayer,
                onQuality = { q -> vm.player.setQuality(q) },
                onChange = { showLoad = true },
                onStop = vm::hostStopWatch,
                onChannelClick = openChannel,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        if (fullscreen) {
            WatchFullscreenDialog(onExit = { fullscreen = false }) {
                WatchVideoPlayer(
                    vm = vm, state = state, title = title, channel = channel, positionMs = pos, bufferedMs = buffered,
                    fullscreen = true, onToggleFullscreen = { fullscreen = false }, modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    // Tombol Nobar / Ganti membuka Beranda YouTube (cari + kategori); tidak ada lagi kolom tempel tautan.
    // Mengetuk foto / nama channel di kartu membuka halaman channel DI ATAS Beranda (Back kembali ke Beranda).
    if (showLoad) {
        YouTubeHomeDialog(
            onDismiss = { showLoad = false },
            onPick = { video ->
                showLoad = false
                vm.hostLoadYouTube(video.id, video.title, video.channel, video.channelAvatar.orEmpty())
            },
            onOpenChannel = { channelRef = it },
        )
    }

    // Halaman video khusus channel (dari Beranda YouTube atau Detail Nonton). Memilih video menutup semuanya dan
    // memutarnya untuk seluruh room; video dari halaman ini sudah membawa judul + nama + foto channel dari header.
    channelRef?.let { ref ->
        YouTubeChannelDialog(
            ref = ref,
            onDismiss = { channelRef = null },
            onPick = { video ->
                channelRef = null
                showLoad = false
                vm.hostLoadYouTube(video.id, video.title, video.channel, video.channelAvatar.orEmpty())
            },
        )
    }
}

/**
 * Permukaan video + overlay kontrol ala YouTube. Dipakai sebagai pemutar kecil (di room) dan layar penuh (di dialog);
 * hanya satu yang tampil dalam satu waktu, dan [com.zann.music.data.room.watch.WatchPlayer.attachVideo] memindahkan
 * gambarnya ke SurfaceView yang aktif.
 *
 * - Ketuk layar: tampil / sembunyikan kontrol. Kontrol tampil otomatis hilang setelah [CONTROLS_HIDE_MS] selama video diputar
 *   (tetap tampil saat jeda, galat, atau seekbar sedang digeser).
 * - Ketuk dua kali sisi kiri / kanan (Host): mundur / maju 10 detik.
 * - Kontrol tersembunyi: hanya garis progres tipis di tepi bawah.
 */
@Composable
private fun WatchVideoPlayer(
    vm: LiveRoomViewModel,
    state: LiveRoomUiState,
    title: String,
    channel: String,
    positionMs: Long,
    bufferedMs: Long,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val st = state.watchPlayer
    val player = vm.player
    val isHost = state.isHost
    val duration = st.durationMs
    val playing = st.playWhenReady && !st.ended

    var controlsVisible by remember { mutableStateOf(true) }
    var touchNonce by remember { mutableIntStateOf(0) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var qualityOpen by remember { mutableStateOf(false) }
    var chatPinned by remember { mutableStateOf(false) }

    // Auto-hide: hitung mundur 3 detik; sentuhan (touchNonce), jeda, menu kualitas, atau menggeser seekbar mengulang / membatalkannya.
    LaunchedEffect(controlsVisible, touchNonce, playing, dragFraction != null, st.error, qualityOpen) {
        if (controlsVisible && playing && dragFraction == null && st.error == null && !qualityOpen) {
            delay(CONTROLS_HIDE_MS)
            controlsVisible = false
        }
    }
    fun touched() { touchNonce++ }

    val shownPos = if (duration > 0L) positionMs.coerceAtMost(duration) else positionMs
    val shownMs = dragFraction?.let { WatchTime.positionAt(it, duration) } ?: shownPos
    val total = if (duration > 0L) WatchTime.formatCompact(duration) else "--:--"
    val pad = if (fullscreen) 20.dp else 10.dp

    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        val surface = remember { mutableStateOf<SurfaceView?>(null) }
        AndroidView(factory = { ctx -> SurfaceView(ctx).also { surface.value = it } }, modifier = Modifier.fillMaxSize())
        DisposableEffect(surface.value) {
            val v = surface.value
            if (v != null) player.attachVideo(v)
            onDispose { if (v != null) player.detachVideo(v) }
        }

        // Lapisan sentuh: ketuk = tampil/sembunyi kontrol, ketuk dua kali = loncat 10 detik (Host).
        Box(
            Modifier.fillMaxSize().pointerInput(isHost, st.isLive) {
                detectTapGestures(
                    onTap = {
                        // Menu kualitas terbuka: ketuk di luar menutupnya saja, kontrol tidak ikut berganti.
                        if (qualityOpen) qualityOpen = false else controlsVisible = !controlsVisible
                        touchNonce++
                    },
                    onDoubleTap = { offset ->
                        if (isHost && !st.isLive) {
                            vm.hostSeekBy(if (offset.x < size.width / 2f) -10_000L else 10_000L)
                            controlsVisible = true
                            touchNonce++
                        }
                    },
                )
            },
        )

        if (st.busy && st.error == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(Modifier.size(32.dp), color = Color.White)
                if (st.loading) Text("Memuat video…", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        if (st.error != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                Text(
                    if (st.error == WatchPlayerError.RESOLVE_FAILED) "Video tidak bisa dimuat" else "Video gagal diputar",
                    color = Color.White, fontSize = 14.sp,
                )
                TextButton(onClick = vm::retryWatch) { Text("Coba lagi", color = VyoraAccent) }
                if (st.error == WatchPlayerError.RESOLVE_FAILED) {
                    val rep = com.zann.music.data.room.watch.WebStreamSniffer.lastReport
                    if (rep.isNotBlank()) Text(rep, color = Color.White.copy(alpha = 0.55f), fontSize = 8.sp, lineHeight = 10.sp, maxLines = 16)
                }
            }
        }

        // Garis progres tipis saat kontrol tersembunyi.
        if (!controlsVisible && !st.isLive && st.error == null) {
            WatchEdgeSeekBar(
                positionMs = shownPos, durationMs = duration, bufferedMs = bufferedMs,
                interactive = false, showThumb = false, onSeek = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                // Scrim transparan atas & bawah supaya ikon putih tetap terbaca di atas video terang.
                Box(
                    Modifier.fillMaxWidth().aspectRatio(if (fullscreen) 12f else 6f).align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))),
                )
                Box(
                    Modifier.fillMaxWidth().aspectRatio(if (fullscreen) 8f else 4f).align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))),
                )

                if (fullscreen) {
                    Row(
                        Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { touched(); onToggleFullscreen() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Keluar layar penuh", tint = Color.White)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            if (channel.isNotBlank()) {
                                Text(
                                    channel, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        TextButton(onClick = { touched(); chatPinned = !chatPinned }) {
                            Text("Chat", color = if (chatPinned) VyoraAccent else Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Tengah: Play/Pause (Host) diapit mundur / maju 10 detik. Penonton tidak punya kontrol putar.
                if (isHost && st.error == null) {
                    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                        if (!st.isLive) {
                            IconButton(onClick = { touched(); vm.hostSeekBy(-10_000L) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.Replay10, "Mundur 10 detik", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                        Spacer(Modifier.width(if (fullscreen) 28.dp else 14.dp))
                        IconButton(
                            onClick = { touched(); vm.hostTogglePlay() },
                            modifier = Modifier.size(if (fullscreen) 68.dp else 56.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)),
                        ) {
                            Icon(
                                if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Putar / jeda",
                                tint = Color.White, modifier = Modifier.size(if (fullscreen) 44.dp else 36.dp),
                            )
                        }
                        Spacer(Modifier.width(if (fullscreen) 28.dp else 14.dp))
                        if (!st.isLive) {
                            IconButton(onClick = { touched(); vm.hostSeekBy(10_000L) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Filled.Forward10, "Maju 10 detik", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                    }
                }

                // Bawah: waktu "0:06 / 5:25" + ikon Full Screen, lalu seekbar tipis di garis tepi bawah.
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(if (fullscreen) Modifier.navigationBarsPadding() else Modifier)) {
                    Row(Modifier.fillMaxWidth().padding(start = pad + 2.dp, end = pad - 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (st.isLive) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(VyoraDestructive))
                            Text("LANGSUNG", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
                        } else {
                            Text(
                                WatchTime.formatCompact(shownMs), color = if (dragFraction != null) VyoraAccent else Color.White,
                                fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            )
                            Text(" / $total", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        QualityChip(
                            text = WatchQualityPicker.badge(st.quality, st.videoHeight),
                            active = qualityOpen,
                            onClick = { touched(); qualityOpen = !qualityOpen },
                        )
                        IconButton(onClick = { touched(); onToggleFullscreen() }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                if (fullscreen) "Keluar layar penuh" else "Layar penuh", tint = Color.White,
                            )
                        }
                    }
                    if (!st.isLive) {
                        WatchEdgeSeekBar(
                            positionMs = shownPos, durationMs = duration, bufferedMs = bufferedMs,
                            interactive = isHost, showThumb = true,
                            onSeek = { touched(); vm.hostSeekTo(it) },
                            onDrag = { dragFraction = it },
                            modifier = Modifier.padding(horizontal = pad - 4.dp),
                        )
                    } else {
                        Spacer(Modifier.size(8.dp))
                    }
                }
            }
        }

        // Chat langsung di layar penuh: pesan baru muncul beberapa detik (atau terus kalau "Chat" disematkan).
        if (fullscreen) {
            FullscreenChatOverlay(
                chat = state.chat, pinned = chatPinned,
                modifier = Modifier.align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = pad + 4.dp, bottom = if (controlsVisible) 84.dp else 20.dp),
            )
        }

        // Menu kualitas (hanya mempengaruhi perangkat ini). Digambar paling atas supaya ketukannya tidak tertelan lapisan sentuh.
        if (qualityOpen) {
            QualityMenu(
                st = st,
                onSelect = { q -> vm.player.setQuality(q); qualityOpen = false; touched() },
                modifier = Modifier.align(Alignment.BottomEnd)
                    .then(if (fullscreen) Modifier.navigationBarsPadding() else Modifier)
                    .padding(end = pad, bottom = if (fullscreen) 56.dp else 44.dp),
            )
        }
    }
}

/** Tombol kecil di bar kontrol: ikon roda gigi + kualitas saat ini ("Auto · 720p", "360p"). */
@Composable
private fun QualityChip(text: String, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp))
            .background(if (active) VyoraAccent.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Settings, contentDescription = "Kualitas video", tint = Color.White, modifier = Modifier.size(14.dp))
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
    }
}

/**
 * Pemilih kualitas: Auto, 360p, 720p, 1080p dalam satu baris pil (muat di pemutar kecil). Pilihan yang tidak ada pada
 * sumber ini (mis. 1080p tidak tersedia, atau sumber hanya punya satu kualitas) redup dan tidak bisa diketuk.
 */
@Composable
private fun QualityMenu(st: WatchPlayerStatus, onSelect: (WatchQuality) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.82f)).padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (q in WatchQuality.values()) {
                val available = WatchQualityPicker.isAvailable(st.rungs, q)
                val selected = st.quality == q
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .background(if (selected) VyoraAccent.copy(alpha = 0.25f) else Color.Transparent)
                        .clickable(enabled = available) { onSelect(q) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selected) Icon(Icons.Filled.Check, null, tint = VyoraAccent, modifier = Modifier.size(13.dp).padding(end = 2.dp))
                    Text(
                        q.label,
                        color = if (selected) VyoraAccent else Color.White.copy(alpha = if (available) 1f else 0.35f),
                        fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
        if (st.rungs.size < 2) {
            Text("Sumber ini hanya punya satu kualitas", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp, bottom = 2.dp))
        }
    }
}

/**
 * Chat langsung di atas video layar penuh (hanya baca; mengetik tetap di tab Chat room). Pesan baru muncul 7 detik lalu
 * memudar, atau tetap tampil selama [pinned]. Data berasal dari polling room di [LiveRoomViewModel] yang berjalan di level
 * aplikasi, jadi tetap real-time walau layar penuh menutupi tab Chat.
 */
@Composable
private fun FullscreenChatOverlay(chat: List<ChatMessage>, pinned: Boolean, modifier: Modifier = Modifier) {
    val newest = chat.lastOrNull()?.key
    var seen by remember { mutableStateOf(newest) } // pesan yang sudah ada saat layar penuh dibuka tidak ikut muncul
    var flash by remember { mutableStateOf(false) }
    LaunchedEffect(newest) {
        if (newest != seen) {
            seen = newest
            flash = true
            delay(CHAT_FLASH_MS)
            flash = false
        }
    }
    if ((!pinned && !flash) || chat.isEmpty()) return
    Column(modifier.widthIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (m in chat.takeLast(4)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = VyoraAccent, fontWeight = FontWeight.Bold)) { append(m.user) }
                    append("  ")
                    // Foto tidak bisa ditampilkan di atas video: cukup penanda + keterangan.
                    append(if (m.isImage) "\uD83D\uDCF7 " + m.text.ifBlank { "Foto" } else m.text)
                },
                color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * Detail Nonton di bawah pemutar: judul LENGKAP video (ketuk untuk melipat / membuka kalau lebih dari 2 baris), nama
 * channel pemilik video (foto profil asli; huruf inisial hanya kalau fotonya tidak ada / gagal dimuat; Host bisa
 * mengetuknya untuk membuka daftar video channel, lihat [onChannelClick]), kualitas yang dipakai di perangkat ini, dan
 * tombol Host (Ganti / Hentikan).
 * Judul, channel, dan alamat foto profil disimpan di server saat Host memilih video, jadi semua anggota melihat yang sama.
 */
@Composable
private fun WatchDetailPanel(
    title: String,
    channel: String,
    channelAvatar: String,
    kind: WatchKind,
    isHost: Boolean,
    busy: Boolean,
    st: WatchPlayerStatus,
    onQuality: (WatchQuality) -> Unit,
    onChange: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    onChannelClick: (() -> Unit)? = null,
) {
    var expanded by remember(title) { mutableStateOf(false) }
    var overflow by remember(title) { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(VyoraSurface).padding(horizontal = 14.dp, vertical = 12.dp)
            .animateContentSize(),
    ) {
        Text(
            title,
            color = VyoraText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflow = it.hasVisualOverflow },
            modifier = Modifier.fillMaxWidth().clickable(enabled = overflow || expanded) { expanded = !expanded },
        )
        if (overflow || expanded) {
            Text(
                if (expanded) "Sembunyikan" else "Selengkapnya",
                color = VyoraAccent, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 2.dp).clickable { expanded = !expanded },
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            // Foto + nama channel: kalau [onChannelClick] ada (Host, video YouTube) seluruh blok ini jadi satu tombol
            // yang membuka daftar video channel, ditandai panah kecil di samping nama.
            val channelBlock = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
            Row(
                if (onChannelClick != null) channelBlock.clickable(onClick = onChannelClick) else channelBlock,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChannelAvatar(
                    avatarUrl = channelAvatar,
                    initial = if (channel.isNotBlank()) YtFormat.initial(channel) else if (kind == WatchKind.YOUTUBE) "Y" else "N",
                    size = 34.dp,
                    background = VyoraAccent.copy(alpha = 0.18f),
                )
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            channel.ifBlank { if (kind == WatchKind.YOUTUBE) "YouTube" else "Tautan langsung" },
                            color = VyoraText, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (onChannelClick != null) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Buka video channel",
                                tint = VyoraTextMuted, modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Text(
                        if (isHost) "Kamu mengontrol putaran" else "Dikontrol oleh Host",
                        color = VyoraTextMuted, fontSize = 11.sp, maxLines = 1,
                    )
                }
            }
            if (isHost) {
                TextButton(onClick = onChange, enabled = !busy) { Text("Ganti", color = VyoraAccent, fontSize = 13.sp) }
                IconButton(onClick = onStop) { Icon(Icons.Filled.Close, "Hentikan nobar", tint = VyoraDestructive) }
            }
        }
        // Pemilih kualitas juga ada di sini supaya anggota bisa mengubahnya tanpa membuka kontrol pemutar.
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Kualitas", color = VyoraTextMuted, fontSize = 12.sp, modifier = Modifier.padding(end = 10.dp))
            for (q in WatchQuality.values()) {
                val available = WatchQualityPicker.isAvailable(st.rungs, q)
                val selected = st.quality == q
                Text(
                    if (q == WatchQuality.AUTO) WatchQualityPicker.badge(q, st.videoHeight) else q.label,
                    color = if (selected) VyoraAccent else VyoraText.copy(alpha = if (available) 0.9f else 0.35f),
                    fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(end = 6.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (selected) VyoraAccent.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable(enabled = available) { onQuality(q) }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }
        }
    }
}

/**
 * Layar penuh: [Dialog] tanpa lebar bawaan yang menutupi seluruh UI room, System Bars (status + navigasi)
 * disembunyikan (muncul sebentar kalau digeser dari tepi), layar tetap menyala, dan orientasi dipaksa landscape
 * ([ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE]). Saat dialog ditutup (tombol keluar, tombol Back HP, atau
 * room ditinggalkan) orientasi kembali ke [ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED] (portrait normal).
 *
 * MainActivity menangani `configChanges` orientasi, jadi Activity tidak dibuat ulang dan [RoomSession] (pemutar video
 * + voice chat LiveKit) tidak terputus.
 */
@Composable
private fun WatchFullscreenDialog(onExit: () -> Unit, content: @Composable () -> Unit) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    Dialog(
        onDismissRequest = onExit, // tombol Back HP
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            var controller: WindowInsetsControllerCompat? = null
            if (window != null) {
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (Build.VERSION.SDK_INT >= 28) {
                    val lp = window.attributes
                    lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    window.attributes = lp
                }
                WindowCompat.setDecorFitsSystemWindows(window, false)
                controller = WindowInsetsControllerCompat(window, view).also {
                    it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    it.hide(WindowInsetsCompat.Type.systemBars())
                }
            }
            onDispose {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) { content() }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
