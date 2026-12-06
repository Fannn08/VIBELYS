package com.zann.music.ui.screens.room

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zann.music.data.room.RoomMember
import com.zann.music.data.room.voice.LiveKitVoiceEngine
import com.zann.music.data.room.voice.PeerAudio
import com.zann.music.data.room.voice.PrefsPeerAudioStore
import com.zann.music.data.room.voice.VoiceConnection
import com.zann.music.ui.components.LocalBottomBarInset
import com.zann.music.ui.screens.friends.UserAvatar
import com.zann.music.ui.theme.SystemColors
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraBackground
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraSurface
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted

/**
 * Ruang Live Room dengan voice chat. Setiap peserta lain punya menu: volume dan "Bisukan untuk saya" (hanya di HP ini);
 * Host juga mendapat aksi bisukan mic, pindahkan kontrol, dan keluarkan.
 */
@Composable
fun LiveRoomScreen(
    roomId: String,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    vm: LiveRoomViewModel = liveRoomViewModel(roomId),
) {
    // Dipanggil sebelum state dibaca, supaya room yang pernah ditinggalkan tidak langsung menutup layar lagi.
    remember(vm, roomId) { vm.start(roomId); true }
    val state by vm.state.collectAsState()
    val ctx = LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var menuFor by remember { mutableStateOf<String?>(null) }

    val micPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[Manifest.permission.RECORD_AUDIO] == true) {
            if (!vm.state.value.micOn) vm.toggleMyMic()
        } else {
            Toast.makeText(ctx, "Izin mikrofon diperlukan untuk berbicara. Bisa diaktifkan di Pengaturan aplikasi.", Toast.LENGTH_LONG).show()
        }
    }
    fun onMicButton() {
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (state.micOn || granted) {
            vm.toggleMyMic()
        } else {
            val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
            // Opsional: supaya headset Bluetooth bisa dipakai.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) wanted += Manifest.permission.BLUETOOTH_CONNECT
            micPermissions.launch(wanted.toTypedArray())
        }
    }

    BackHandler(onBack = vm::leave)

    // Polling dan suara hanya jalan saat layar terlihat (STARTED).
    LaunchedEffect(vm, roomId, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.runSession() }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(ctx, messageText(it), Toast.LENGTH_SHORT).show()
            vm.messageShown()
        }
    }
    LaunchedEffect(state.closed) {
        vm.state.value.closed?.let { reason ->
            closedText(reason)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
            onExit()
        }
    }

    val room = state.room
    Column(modifier.fillMaxSize().background(VyoraBackground).statusBarsPadding()) {
        // Header
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (room?.isPrivate == true) {
                        Icon(Icons.Filled.Lock, contentDescription = "Private", tint = VyoraTextMuted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        room?.name ?: "Live Room",
                        color = VyoraText, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (room != null) {
                    Text(
                        "${room.members.size} peserta · ${if (room.isPrivate) "Private" else "Public"}",
                        color = VyoraTextMuted, fontSize = 13.sp,
                    )
                }
            }
            TextButton(onClick = vm::leave) { Text("Keluar", color = VyoraDestructive) }
        }

        if (state.offline) {
            Text(
                "Menyambungkan ulang…",
                color = VyoraTextMuted, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().background(VyoraSurface).padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        VoiceStatus(state, onRetry = vm::retryVoice)

        // Daftar peserta
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (room == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(room.members, key = { it.username }) { m ->
                        val isMe = m.username.equals(state.me, ignoreCase = true)
                        MemberRow(
                            member = m,
                            isMe = isMe,
                            micMuted = if (isMe) !state.micOn else m.micMuted,
                            speaking = state.isSpeaking(m),
                            audio = state.audioOf(m.username),
                            busy = state.busyTarget.equals(m.username, ignoreCase = true),
                            onMenu = { menuFor = m.username },
                        )
                    }
                }
            }
        }

        // Mic milik sendiri
        val mine = state.myMember
        if (mine != null) {
            val locked = mine.mutedByHost
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp + LocalBottomBarInset.current),
            ) {
                Button(onClick = { onMicButton() }, enabled = !locked && (state.micOn || state.voiceConnected), modifier = Modifier.fillMaxWidth()) {
                    Icon(if (state.micOn) Icons.Filled.Mic else Icons.Filled.MicOff, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.micOn) "Matikan mic" else "Nyalakan mic")
                }
                val note = when {
                    locked -> "Mic kamu dibisukan oleh Host"
                    state.micOn && state.voiceConnected && !state.voice.canPublish -> "Menunggu izin bicara dari server suara…"
                    else -> null
                }
                if (note != null) {
                    Text(note, color = if (locked) VyoraDestructive else VyoraTextMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }

    val menuMember = menuFor?.let { room?.member(it) }
    if (menuMember != null && !menuMember.username.equals(state.me, ignoreCase = true)) {
        MemberSheet(
            member = menuMember,
            audio = state.audioOf(menuMember.username),
            isHost = state.isHost,
            onDismiss = { menuFor = null },
            onVolume = { vm.setPeerVolume(menuMember.username, it) },
            onLocalMute = { vm.toggleLocalMute(menuMember.username) },
            onHostMute = { menuFor = null; vm.hostMute(menuMember.username, !menuMember.mutedByHost) },
            onTransfer = { menuFor = null; vm.askTransferControl(menuMember.username) },
            onKick = { menuFor = null; vm.askKick(menuMember.username) },
        )
    }

    state.pending?.let { p ->
        val kick = p is PendingHostAction.Kick
        AlertDialog(
            onDismissRequest = vm::cancelPending,
            title = { Text(if (kick) "Keluarkan @${p.target}?" else "Pindahkan kontrol ke @${p.target}?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (kick) "@${p.target} akan dikeluarkan dari room ini."
                    else "Kamu akan menjadi peserta biasa dan tidak bisa lagi mengeluarkan atau membisukan peserta."
                )
            },
            confirmButton = {
                TextButton(onClick = vm::confirmPending) {
                    Text(if (kick) "Keluarkan" else "Pindahkan", color = if (kick) VyoraDestructive else VyoraAccent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = vm::cancelPending) { Text("Batal") } },
        )
    }
}

@Composable
private fun liveRoomViewModel(roomId: String): LiveRoomViewModel {
    val app = LocalContext.current.applicationContext
    return viewModel(key = "room:$roomId") {
        LiveRoomViewModel(voice = LiveKitVoiceEngine(app), audioStore = PrefsPeerAudioStore(app))
    }
}

@Composable
private fun VoiceStatus(state: LiveRoomUiState, onRetry: () -> Unit) {
    if (state.room == null) return
    val connection = state.voice.connection
    val problem = connection != VoiceConnection.CONNECTED &&
        (state.voiceIssue != null || connection == VoiceConnection.FAILED)
    val text = when {
        connection == VoiceConnection.CONNECTED -> "Suara tersambung"
        connection == VoiceConnection.RECONNECTING -> "Menyambungkan ulang suara…"
        connection == VoiceConnection.CONNECTING -> "Menyambungkan suara…"
        state.voiceIssue == VoiceIssue.NOT_CONFIGURED -> "Voice chat belum diaktifkan di server"
        !state.voice.retryable -> "Suara terputus: akun ini masuk dari perangkat lain"
        problem -> "Suara gagal tersambung"
        else -> "Menyambungkan suara…"
    }
    Row(
        Modifier.fillMaxWidth().background(VyoraSurface).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = if (connection == VoiceConnection.CONNECTED) SystemColors.Green else VyoraTextMuted,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        if (problem) TextButton(onClick = onRetry) { Text("Coba lagi", color = VyoraAccent) }
    }
}

/** Avatar dengan cincin menyala saat peserta sedang berbicara. Ruang cincin selalu dipesan supaya baris tidak bergeser. */
@Composable
private fun SpeakingAvatar(member: RoomMember, speaking: Boolean) {
    val ring by animateColorAsState(
        targetValue = if (speaking) SystemColors.Green else Color.Transparent,
        animationSpec = tween(durationMillis = if (speaking) 80 else 350),
        label = "speakingRing",
    )
    Box(
        Modifier.size(54.dp).border(3.dp, ring, CircleShape).semantics { if (speaking) stateDescription = "Sedang berbicara" },
        contentAlignment = Alignment.Center,
    ) {
        UserAvatar(member.username, member.av, 44.dp)
    }
}

@Composable
private fun MemberRow(
    member: RoomMember,
    isMe: Boolean,
    micMuted: Boolean,
    speaking: Boolean,
    audio: PeerAudio,
    busy: Boolean,
    onMenu: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (isMe) Modifier else Modifier.clickable(onClick = onMenu))
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpeakingAvatar(member, speaking)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                buildString {
                    append(member.username)
                    if (isMe) append(" (kamu)")
                },
                color = VyoraText, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val sub = listOfNotNull(
                "Host".takeIf { member.isHost },
                "Dibisukan Host".takeIf { member.mutedByHost && !member.isHost },
                if (isMe) null else if (audio.mutedForMe) "Dibisukan untukmu" else "Volume ${audio.percent}%".takeIf { audio.percent < 100 },
            ).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, color = if (member.mutedByHost && !member.isHost) VyoraDestructive else VyoraAccent, fontSize = 12.sp)
        }
        if (!isMe && audio.mutedForMe) {
            Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = "Dibisukan untukmu", tint = VyoraDestructive, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Icon(
            if (micMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
            contentDescription = if (micMuted) "Mic mati" else "Mic menyala",
            tint = if (member.mutedByHost) VyoraDestructive else if (micMuted) VyoraTextMuted else VyoraAccent,
            modifier = Modifier.size(22.dp),
        )
        if (!isMe) {
            if (busy) {
                CircularProgressIndicator(Modifier.padding(14.dp).size(20.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = onMenu) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Menu peserta", tint = VyoraTextMuted)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberSheet(
    member: RoomMember,
    audio: PeerAudio,
    isHost: Boolean,
    onDismiss: () -> Unit,
    onVolume: (Float) -> Unit,
    onLocalMute: () -> Unit,
    onHostMute: () -> Unit,
    onTransfer: () -> Unit,
    onKick: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = VyoraSurface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(member.username, member.av, 44.dp)
                Spacer(Modifier.width(12.dp))
                Text("@${member.username}", color = VyoraText, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(
                    if (audio.mutedForMe) "Volume ${audio.percent}% (dibisukan)" else "Volume ${audio.percent}%",
                    color = VyoraText, fontSize = 14.sp,
                )
                Slider(
                    value = audio.volume,
                    onValueChange = onVolume,
                    valueRange = 0f..1f,
                    enabled = !audio.mutedForMe,
                    colors = SliderDefaults.colors(thumbColor = VyoraAccent, activeTrackColor = VyoraAccent),
                )
                Text("Hanya berlaku di HP kamu.", color = VyoraTextMuted, fontSize = 12.sp)
            }
            SheetAction(if (audio.mutedForMe) "Bunyikan lagi untuk saya" else "Bisukan untuk saya", VyoraText, onLocalMute)
            if (isHost) {
                SheetAction(if (member.mutedByHost) "Izinkan mic lagi (semua orang)" else "Bisukan mic (semua orang)", VyoraText, onHostMute)
                SheetAction("Pindahkan kontrol ke dia", VyoraText, onTransfer)
                SheetAction("Keluarkan dari room", VyoraDestructive, onKick)
            }
        }
    }
}

@Composable
private fun SheetAction(label: String, color: Color, onClick: () -> Unit) {
    Text(label, color = color, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp))
}

private fun messageText(m: RoomMessage): String = when (m) {
    RoomMessage.NOT_ALLOWED -> "Hanya Host yang bisa melakukan ini"
    RoomMessage.NETWORK -> "Tidak bisa tersambung ke server"
    RoomMessage.MIC_LOCKED_BY_HOST -> "Mic kamu dibisukan oleh Host"
    RoomMessage.VOICE_NOT_READY -> "Suara belum tersambung"
    RoomMessage.MIC_FAILED -> "Mic tidak bisa dinyalakan"
    RoomMessage.RATE_LIMITED -> "Terlalu cepat, coba lagi sebentar"
    RoomMessage.UNKNOWN -> "Terjadi kesalahan, coba lagi"
}

private fun closedText(r: RoomClosedReason): String? = when (r) {
    RoomClosedReason.KICKED -> "Kamu dikeluarkan dari room oleh Host"
    RoomClosedReason.ROOM_GONE -> "Room sudah ditutup"
    RoomClosedReason.LEFT -> null
}
