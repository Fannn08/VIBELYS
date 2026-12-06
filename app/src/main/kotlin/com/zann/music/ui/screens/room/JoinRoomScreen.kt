package com.zann.music.ui.screens.room

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zann.music.data.room.LiveRoom
import com.zann.music.data.room.RoomSummary
import com.zann.music.ui.components.VyoraTextField
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraBackground
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraSurface
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted

/**
 * Layar "Gabung Room": daftar room aktif (Public dan Private), pencarian, dan dialog password untuk Private.
 * [onJoined] dipanggil sekali dengan room yang berhasil dimasuki. [onCreate] (opsional) menampilkan tombol "Buat".
 */
@Composable
fun JoinRoomScreen(
    onJoined: (LiveRoom) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onCreate: (() -> Unit)? = null,
    vm: JoinRoomViewModel = viewModel(key = "join-room"),
) {
    val s by vm.state.collectAsState()
    val ctx = LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle

    // Muat ulang berkala hanya saat layar terlihat.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.refreshLoop() }
    }
    LaunchedEffect(s.joined) {
        s.joined?.let {
            vm.joinedHandled()
            onJoined(it)
        }
    }
    LaunchedEffect(s.message) {
        s.message?.let {
            Toast.makeText(ctx, messageText(it), Toast.LENGTH_SHORT).show()
            vm.messageShown()
        }
    }
    DisposableEffect(Unit) { onDispose { vm.reset() } }

    Column(modifier.fillMaxSize().background(VyoraBackground).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = VyoraText)
            }
            Text("Gabung Room", color = VyoraText, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = vm::refreshNow) {
                Icon(Icons.Filled.Refresh, contentDescription = "Muat ulang", tint = VyoraTextMuted)
            }
            if (onCreate != null) TextButton(onClick = onCreate) { Text("Buat", color = VyoraAccent, fontWeight = FontWeight.SemiBold) }
        }

        VyoraTextField(
            value = s.query,
            onValueChange = vm::onQuery,
            label = "Cari room atau host",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        )

        if (s.refreshFailed) {
            Text(
                "Tidak bisa memuat daftar terbaru. Mencoba lagi…",
                color = VyoraTextMuted, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().background(VyoraSurface).padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val rooms = s.visibleRooms
            when {
                s.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                rooms.isEmpty() -> EmptyState(
                    searching = s.query.isNotBlank(),
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
                else -> LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(rooms, key = { it.id }) { room ->
                        RoomRow(room = room, joining = s.joiningId == room.id, onClick = { vm.onRoomTap(room) })
                    }
                }
            }
        }
    }

    s.passwordTarget?.let { target ->
        val joining = s.joiningId != null
        AlertDialog(
            onDismissRequest = vm::dismissPassword,
            title = { Text("Room Private", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Masukkan password untuk masuk ke \"${target.name}\".",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    )
                    VyoraTextField(
                        value = s.password,
                        onValueChange = vm::onPassword,
                        label = "Password room",
                        password = true,
                        error = when (s.passwordError) {
                            JoinPasswordError.WRONG -> "Password salah"
                            JoinPasswordError.TOO_MANY -> "Terlalu banyak percobaan, coba lagi nanti"
                            null -> null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = vm::submitPassword, enabled = s.password.isNotEmpty() && !joining) {
                    if (joining) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("Gabung", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = vm::dismissPassword, enabled = !joining) { Text("Batal") } },
        )
    }
}

@Composable
private fun RoomRow(room: RoomSummary, joining: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = !joining, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (room.isPrivate) Icons.Filled.Lock else Icons.Filled.Public,
            contentDescription = if (room.isPrivate) "Private" else "Public",
            tint = if (room.isPrivate) VyoraTextMuted else VyoraAccent,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(room.name, color = VyoraText, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "Host @${room.host} · ${room.count}/${room.max} peserta",
                color = VyoraTextMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        when {
            joining -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            room.joined -> Text("Masuk lagi", color = VyoraAccent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            room.isFull -> Text("Penuh", color = VyoraDestructive, fontSize = 14.sp)
            else -> Text(if (room.isPrivate) "Password" else "Gabung", color = VyoraAccent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun EmptyState(searching: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (searching) "Tidak ada room yang cocok" else "Belum ada room aktif", color = VyoraText, fontWeight = FontWeight.SemiBold)
        Text(
            if (searching) "Coba kata kunci lain." else "Buat room sendiri dan ajak temanmu masuk.",
            color = VyoraTextMuted, fontSize = 13.sp,
        )
    }
}

private fun messageText(m: JoinMessage): String = when (m) {
    JoinMessage.NETWORK -> "Tidak bisa tersambung ke server"
    JoinMessage.KICKED -> "Kamu dikeluarkan dari room ini oleh Host"
    JoinMessage.ROOM_FULL_OR_BUSY -> "Room penuh, atau kamu masih berada di room lain"
    JoinMessage.ROOM_GONE -> "Room sudah ditutup"
    JoinMessage.RATE_LIMITED -> "Terlalu cepat, coba lagi sebentar"
    JoinMessage.UNKNOWN -> "Terjadi kesalahan, coba lagi"
}
