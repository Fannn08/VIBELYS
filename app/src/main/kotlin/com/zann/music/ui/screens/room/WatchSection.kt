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
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.text.font.FontWeight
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
import com.zann.music.data.room.watch.WatchPlayerError
import com.zann.music.data.room.watch.WatchTime
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.delay

/** Kontrol pemutar tersembunyi otomatis setelah sekian milidetik tanpa sentuhan (saat video diputar), seperti YouTube. */
private const val CONTROLS_HIDE_MS = 3_000L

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
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    // Nobar dihentikan saat layar penuh: tutup dialog supaya orientasi kembali normal.
    LaunchedEffect(watch == null) { if (watch == null) fullscreen = false }

    if (watch == null) {
        if (state.isHost) {
            Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Nobar", color = VyoraTextMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { showLoad = true }, enabled = !state.watchBusy) { Text("Mulai nobar", color = VyoraAccent) }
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

        Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            val frame = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp))
            if (fullscreen) {
                // Videonya sedang di layar penuh; sisakan bingkai supaya tata letak room tidak melompat.
                Box(frame.background(Color.Black), contentAlignment = Alignment.Center) {
                    Text("Diputar di layar penuh", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                }
            } else {
                WatchVideoPlayer(
                    vm = vm, state = state, title = title, positionMs = pos, bufferedMs = buffered,
                    fullscreen = false, onToggleFullscreen = { fullscreen = true }, modifier = frame,
                )
            }

            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = VyoraText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (state.isHost) {
                    TextButton(onClick = { showLoad = true }, enabled = !state.watchBusy) { Text("Ganti", color = VyoraAccent, fontSize = 13.sp) }
                    IconButton(onClick = vm::hostStopWatch) { Icon(Icons.Filled.Close, "Hentikan nobar", tint = VyoraDestructive) }
                }
            }
            if (!state.isHost) {
                Text("Dikontrol oleh Host", color = VyoraTextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }

        if (fullscreen) {
            WatchFullscreenDialog(onExit = { fullscreen = false }) {
                WatchVideoPlayer(
                    vm = vm, state = state, title = title, positionMs = pos, bufferedMs = buffered,
                    fullscreen = true, onToggleFullscreen = { fullscreen = false }, modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    if (showLoad) {
        var link by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showLoad = false },
            title = { Text("Tempel tautan video", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(value = link, onValueChange = { link = it }, singleLine = true, placeholder = { Text("youtube.com/… atau https://…") })
                    Text(
                        "YouTube, tautan video langsung https (.mp4, .webm, .mkv, .m3u8, siaran langsung, dll.), atau halaman web https apa saja " +
                            "(situs streaming, pemutar pihak ketiga): video aslinya dicari otomatis di latar belakang",
                        color = VyoraTextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.hostLoadSource(link); showLoad = false }, enabled = link.isNotBlank()) {
                    Text("Putar untuk semua", color = VyoraAccent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { showLoad = false }) { Text("Batal") } },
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

    // Auto-hide: hitung mundur 3 detik; sentuhan (touchNonce), jeda, atau menggeser seekbar mengulang / membatalkannya.
    LaunchedEffect(controlsVisible, touchNonce, playing, dragFraction != null, st.error) {
        if (controlsVisible && playing && dragFraction == null && st.error == null) {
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
                    onTap = { controlsVisible = !controlsVisible; touchNonce++ },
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
                        Text(
                            title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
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
