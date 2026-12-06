package com.zann.music.ui.screens.room

import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.zann.music.data.room.watch.WatchPlayerError
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraSurface
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.delay

/**
 * Area nobar di atas daftar peserta. Pemutarnya milik [RoomSession], jadi menutup layar ini hanya melepas
 * tampilan video; suara dan posisi terus berjalan.
 */
@Composable
fun WatchSection(vm: LiveRoomViewModel, state: LiveRoomUiState, modifier: Modifier = Modifier) {
    val watch = state.watch
    var showLoad by remember { mutableStateOf(false) }

    if (watch == null) {
        if (state.isHost) {
            Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Nobar", color = VyoraTextMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { showLoad = true }, enabled = !state.watchBusy) { Text("Mulai nobar", color = VyoraAccent) }
            }
        }
    } else {
        val st = state.watchPlayer
        val player = vm.player
        var pos by remember { mutableStateOf(0L) }
        LaunchedEffect(watch.sourceKey) {
            while (true) {
                pos = player.positionMs()
                delay(500)
            }
        }

        Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                val surface = remember { mutableStateOf<SurfaceView?>(null) }
                AndroidView(factory = { ctx -> SurfaceView(ctx).also { surface.value = it } }, modifier = Modifier.fillMaxSize())
                DisposableEffect(surface.value) {
                    val v = surface.value
                    if (v != null) player.attachVideo(v)
                    onDispose { if (v != null) player.detachVideo(v) }
                }
                if (st.busy && st.error == null) CircularProgressIndicator(Modifier.size(32.dp), color = Color.White)
                if (st.error != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                        Text(
                            if (st.error == WatchPlayerError.RESOLVE_FAILED) "Video tidak bisa dimuat" else "Video gagal diputar",
                            color = Color.White, fontSize = 14.sp,
                        )
                        TextButton(onClick = vm::retryWatch) { Text("Coba lagi", color = VyoraAccent) }
                    }
                }
            }

            Text(
                watch.title.ifBlank { "Nobar" },
                color = VyoraText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp),
            )

            val duration = st.durationMs
            if (state.isHost) {
                var drag by remember { mutableStateOf<Float?>(null) }
                if (duration > 0) {
                    Slider(
                        value = drag ?: (pos.toFloat() / duration).coerceIn(0f, 1f),
                        onValueChange = { drag = it },
                        onValueChangeFinished = {
                            drag?.let { vm.hostSeekTo((it * duration).toLong()) }
                            drag = null
                        },
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.hostSeekBy(-10_000L) }) { Icon(Icons.Filled.Replay10, "Mundur 10 detik", tint = VyoraText) }
                    IconButton(onClick = vm::hostTogglePlay) {
                        Icon(if (st.playWhenReady && !st.ended) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Putar / jeda", tint = VyoraText)
                    }
                    IconButton(onClick = { vm.hostSeekBy(10_000L) }) { Icon(Icons.Filled.Forward10, "Maju 10 detik", tint = VyoraText) }
                    IconButton(onClick = { showLoad = true }, enabled = !state.watchBusy) { Text("Ganti", color = VyoraAccent, fontSize = 13.sp) }
                    IconButton(onClick = vm::hostStopWatch) { Icon(Icons.Filled.Close, "Hentikan nobar", tint = VyoraDestructive) }
                }
            } else {
                if (duration > 0) {
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(3.dp).background(VyoraSurface)) {
                        Box(Modifier.fillMaxWidth((pos.toFloat() / duration).coerceIn(0f, 1f)).height(3.dp).background(VyoraAccent))
                    }
                }
                Text("Dikontrol oleh Host", color = VyoraTextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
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
                    OutlinedTextField(value = link, onValueChange = { link = it }, singleLine = true, placeholder = { Text("youtube.com/… atau https://…mp4") })
                    Text("YouTube, atau tautan langsung https (.mp4, .webm, .m3u8)", color = VyoraTextMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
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
