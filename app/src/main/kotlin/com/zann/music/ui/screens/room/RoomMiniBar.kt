package com.zann.music.ui.screens.room

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zann.music.data.room.voice.VoiceConnection
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraSurface
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted

/**
 * Bar kecil di atas bottom navigation selama pengguna masih berada di room tetapi layar penuhnya ditutup.
 * Ketuk bar = buka layar penuh. Tombol mic dan tombol putus panggilan bekerja langsung dari sini.
 */
@Composable
fun RoomMiniBar(
    vm: LiveRoomViewModel,
    onOpen: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by vm.state.collectAsState()
    val ctx = LocalContext.current
    val room = state.room
    val connected = state.voiceConnected
    val status = when {
        state.offline -> "Menyambungkan ulang…"
        state.voice.connection == VoiceConnection.CONNECTED -> "Suara tersambung"
        state.voice.connection == VoiceConnection.CONNECTING || state.voice.connection == VoiceConnection.RECONNECTING -> "Menyambungkan suara…"
        else -> "Suara belum tersambung"
    }
    val mineMuteLocked = state.myMember?.mutedByHost == true

    // Pesan sekali tampil (mis. "Suara belum tersambung") juga harus terlihat saat layar penuh tertutup.
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(ctx, messageText(it), Toast.LENGTH_SHORT).show()
            vm.messageShown()
        }
    }

    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(VyoraSurface)
            .clickable(role = Role.Button, onClickLabel = "Buka Live Room", onClick = onOpen)
            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Titik status: hijau = suara tersambung.
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (connected) Color(0xFF3DDC84) else VyoraTextMuted),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                room?.name ?: "Live Room",
                color = VyoraText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                (if (room != null) "${room.members.size} peserta · " else "") + status,
                color = VyoraTextMuted, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = {
                // Mematikan mic selalu langsung. Menyalakan tanpa izin: buka layar penuh yang punya dialog izin.
                if (state.micOn || hasMicPermission(ctx)) vm.toggleMyMic() else onOpen()
            },
            enabled = !mineMuteLocked,
        ) {
            Icon(
                if (state.micOn) Icons.Filled.Mic else Icons.Filled.MicOff,
                contentDescription = if (state.micOn) "Matikan mic" else "Nyalakan mic",
                tint = if (state.micOn) VyoraAccent else VyoraTextMuted,
            )
        }
        IconButton(onClick = onLeave) {
            Icon(Icons.Filled.CallEnd, contentDescription = "Keluar room", tint = VyoraDestructive)
        }
    }
}

private fun hasMicPermission(ctx: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
