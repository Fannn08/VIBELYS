package com.zann.music.ui.screens.room

import com.zann.music.data.room.watch.WatchSources
import com.zann.music.data.room.watch.WatchKind
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.net.Uri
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Image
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zann.music.data.room.ChatLog
import com.zann.music.data.room.ChatMessage
import com.zann.music.data.room.ChatStatus
import com.zann.music.data.room.MemberStyle
import com.zann.music.data.room.MemberStyles
import com.zann.music.data.room.RoomMember
import com.zann.music.data.room.voice.PeerAudio
import com.zann.music.data.room.voice.VoiceConnection
import com.zann.music.ui.components.LocalBottomBarInset
import com.zann.music.ui.screens.friends.UserAvatar
import com.zann.music.ui.theme.SystemColors
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraBackground
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.components.PhotoViewer
import com.zann.music.ui.screens.chat.ChatFiles
import com.zann.music.ui.screens.chat.PhotoSendDialog
import com.zann.music.ui.screens.chat.prepareJpeg
import com.zann.music.ui.theme.VyoraOnAccent
import com.zann.music.ui.theme.VyoraSurface
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Layar penuh Live Room dengan voice chat. Sesinya (suara + polling) dimiliki [RoomSession], bukan layar ini:
 * [onCollapse] hanya menutup tampilan (mini-bar muncul), sedangkan "Keluar" mengakhiri sesi.
 * Setiap peserta lain punya menu: volume dan "Bisukan untuk saya" (hanya di HP ini);
 * Host juga mendapat aksi bisukan mic, pindahkan kontrol, dan keluarkan.
 * Di bawah video ada tab "Peserta | Chat": Chat = pesan teks room (kirim optimis, lihat [LiveRoomViewModel.sendChat]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveRoomScreen(
    vm: LiveRoomViewModel,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by vm.state.collectAsState()
    val ctx = LocalContext.current
    var menuFor by remember { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableStateOf(RoomTab.MEMBERS) }
    val imeVisible = WindowInsets.isImeVisible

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

    // Kirim foto ke chat: galeri (GetContent) -> dikecilkan jadi JPEG -> pratinjau + keterangan -> kirim.
    val scope = rememberCoroutineScope()
    var pickedPhoto by remember { mutableStateOf<ByteArray?>(null) }
    var viewingPhoto by remember { mutableStateOf<File?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val bytes = withContext(Dispatchers.IO) { prepareJpeg(ImageDecoder.createSource(ctx.contentResolver, uri), 1280, 72) }
            if (bytes == null) {
                Toast.makeText(ctx, "Foto tidak bisa dibuka atau terlalu besar", Toast.LENGTH_SHORT).show()
            } else {
                pickedPhoto = bytes
            }
        }
    }
    fun sendPhoto(bytes: ByteArray, caption: String) {
        scope.launch {
            // Simpan salinan lokal supaya gelembung langsung menampilkan foto selagi dikirim (tanpa diunduh balik).
            val file = withContext(Dispatchers.IO) {
                RoomChatFiles.newOutgoing(ctx).also { runCatching { it.writeBytes(bytes) } }
            }
            vm.sendChatImage(bytes, file.absolutePath, caption)
        }
    }

    // Foto chat yang diunduh disimpan di cache; buang yang sudah lebih dari 14 hari (sama seperti chat teman).
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { ChatFiles.trim(ctx) } }

    // Back hanya menciutkan ke mini-bar; tetap terhubung sampai pengguna menekan "Keluar".
    BackHandler(onBack = onCollapse)

    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(ctx, messageText(it), Toast.LENGTH_SHORT).show()
            vm.messageShown()
        }
    }
    // Sesi berakhir (keluar / dikeluarkan / room tutup): RoomSession yang menampilkan pesan dan membereskannya.

    // Selama tab Chat terbuka, pesan yang masuk langsung dianggap terbaca.
    LaunchedEffect(tab, state.chatNewestId) {
        if (tab == RoomTab.CHAT) vm.markChatRead()
    }

    val room = state.room
    // Id video YouTube yang sedang siaran langsung; null = tidak ada, tab Live Chat disembunyikan.
    val liveVideoId = state.watch
        ?.takeIf { it.kind == WatchKind.YOUTUBE && state.watchPlayer.isLive }
        ?.let { WatchSources.youtubeId(it.url) }
    LaunchedEffect(liveVideoId) { if (liveVideoId == null && tab == RoomTab.LIVE) tab = RoomTab.MEMBERS }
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
            TextButton(onClick = onCollapse) { Text("Perkecil") }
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

        // Nobar: video di atas. Host mengontrol, penonton hanya melihat. Saat mengetik chat (keyboard terbuka) video
        // disembunyikan supaya daftar pesan punya ruang; suara dan posisinya tetap berjalan (pemutar milik RoomSession).
        if (!(imeVisible && tab == RoomTab.CHAT)) WatchSection(vm = vm, state = state)

        RoomTabs(selected = tab, unread = state.chatUnread, showLive = liveVideoId != null, onSelect = { tab = it })

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                room == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                tab == RoomTab.MEMBERS -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                tab == RoomTab.LIVE -> {
                    liveVideoId?.let { YouTubeLiveChatPanel(it, Modifier.fillMaxSize()) }
                }
                else -> ChatPanel(
                    messages = state.chat,
                    me = state.me,
                    members = room.members,
                    onRetry = vm::retryChat,
                    onDiscard = vm::discardChat,
                    loadImage = { m -> RoomChatFiles.load(ctx, m) { vm.chatImageBytes(it) } },
                    onOpenImage = { viewingPhoto = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val mine = state.myMember
        if (tab == RoomTab.LIVE) {
            // Live chat hanya dibaca: tanpa kolom ketik dan tombol mic besar supaya daftar pesannya lega.
            Spacer(Modifier.navigationBarsPadding().padding(bottom = LocalBottomBarInset.current))
        } else if (mine != null) {
            val locked = mine.mutedByHost
            if (tab == RoomTab.CHAT) {
                // Tab Chat: kolom ketik, dengan tombol mic kecil di kirinya (tombol mic besar hanya di tab Peserta).
                ChatInputBar(
                    micOn = state.micOn,
                    micEnabled = !locked && (state.micOn || state.voiceConnected),
                    micLocked = locked,
                    imeVisible = imeVisible,
                    onMic = { onMicButton() },
                    onPickImage = { photoPicker.launch("image/*") },
                    onSend = vm::sendChat,
                )
            } else {
                // Mic milik sendiri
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
    }

    pickedPhoto?.let { bytes ->
        PhotoSendDialog(
            bytes = bytes,
            onSend = { caption -> pickedPhoto = null; sendPhoto(bytes, caption) },
            onDismiss = { pickedPhoto = null },
        )
    }
    // Foto chat layar penuh: cubit untuk zoom, ketuk dua kali 2,5x, ketuk sekali (saat 1x) untuk menutup.
    PhotoViewer(model = viewingPhoto, contentDescription = "Foto chat", onDismiss = { viewingPhoto = null })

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

private enum class RoomTab { MEMBERS, CHAT, LIVE }

/** Toggle "Peserta | Chat". Lencana merah di Chat = jumlah pesan orang lain yang belum dilihat. */
@Composable
private fun RoomTabs(selected: RoomTab, unread: Int, showLive: Boolean, onSelect: (RoomTab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp)).background(VyoraSurface).padding(3.dp),
    ) {
        TabPill("Peserta", selected == RoomTab.MEMBERS, badge = 0, modifier = Modifier.weight(1f)) { onSelect(RoomTab.MEMBERS) }
        TabPill("Chat", selected == RoomTab.CHAT, badge = unread, modifier = Modifier.weight(1f)) { onSelect(RoomTab.CHAT) }
        if (showLive) TabPill("Live Chat", selected == RoomTab.LIVE, badge = 0, modifier = Modifier.weight(1f)) { onSelect(RoomTab.LIVE) }
    }
}

@Composable
private fun TabPill(label: String, isSelected: Boolean, badge: Int, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (isSelected) VyoraAccent else Color.Transparent, tween(150), label = "tabBg")
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(bg).clickable(onClick = onClick)
            .padding(vertical = 8.dp).semantics { selected = isSelected },
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = if (isSelected) VyoraOnAccent else VyoraText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (badge > 0 && !isSelected) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier.defaultMinSize(minWidth = 18.dp, minHeight = 18.dp).clip(CircleShape).background(VyoraDestructive)
                        .padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (badge > 99) "99+" else badge.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Daftar pesan. `reverseLayout`: pesan terbaru di indeks 0 (paling bawah), jadi daftar tetap menempel di bawah saat
 * pesan baru masuk, dan tidak melompat kalau pengguna sedang membaca pesan lama di atas.
 */
@Composable
private fun ChatPanel(
    messages: List<ChatMessage>,
    me: String?,
    members: List<RoomMember>,
    onRetry: (String) -> Unit,
    onDiscard: (String) -> Unit,
    loadImage: suspend (ChatMessage) -> RoomImageLoad,
    onOpenImage: (File) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (messages.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("Belum ada pesan.\nSapa peserta lain!", color = VyoraTextMuted, fontSize = 14.sp)
        }
        return
    }
    val listState = rememberLazyListState()
    val reversed = remember(messages) { messages.asReversed() }
    val newest = messages.last()
    // Foto profil + bingkai + aura pengirim. Versi foto dari daftar peserta room; bingkai dan aura diambil sekali
    // per pengirim dari profil publiknya (di-cache, lihat MemberStyles), jadi pesan tetap tampil walau belum sempat dimuat.
    val styles by MemberStyles.styles.collectAsState()
    val memberAv = remember(members) { members.associate { it.username.lowercase() to it.av } }
    val senders = remember(messages) { messages.map { it.user.lowercase() }.distinct().takeLast(40) }
    LaunchedEffect(senders) { MemberStyles.ensure(senders) }
    // Pesan milikku baru dikirim sementara aku sedang membaca ke atas: loncat ke bawah.
    LaunchedEffect(newest.key) {
        if (newest.user.equals(me, ignoreCase = true) && listState.firstVisibleItemIndex > 0) listState.animateScrollToItem(0)
    }
    LazyColumn(
        modifier,
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(reversed, key = { _, m -> m.key }) { index, m ->
            val mine = m.user.equals(me, ignoreCase = true)
            // Pesan yang lebih lama ada di indeks berikutnya (daftar dibalik): nama hanya di awal rentetan satu pengirim.
            val older = reversed.getOrNull(index + 1)
            val showName = !mine && older?.user?.equals(m.user, ignoreCase = true) != true
            val key = m.user.lowercase()
            val style = styles[key] ?: MemberStyle.NONE
            ChatBubbleItem(
                m = m, mine = mine, showName = showName,
                av = memberAv[key]?.takeIf { it > 0L } ?: style.av,
                style = style,
                onRetry = { m.cid?.let(onRetry) },
                onDiscard = { m.cid?.let(onDiscard) },
                loadImage = loadImage,
                onOpenImage = onOpenImage,
            )
        }
    }
}

/** Kolom ketik chat. Dikosongkan hanya kalau pesan diterima ViewModel ([onSend] true). */
@Composable
private fun ChatInputBar(
    micOn: Boolean,
    micEnabled: Boolean,
    micLocked: Boolean,
    imeVisible: Boolean,
    onMic: () -> Unit,
    onPickImage: () -> Unit,
    onSend: (String) -> Boolean,
) {
    var text by rememberSaveable { mutableStateOf("") }
    val submit: () -> Unit = { if (onSend(text)) text = "" }
    Row(
        Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp + if (imeVisible) 0.dp else LocalBottomBarInset.current),
        verticalAlignment = Alignment.Bottom,
    ) {
        IconButton(onClick = onMic, enabled = micEnabled) {
            Icon(
                if (micOn) Icons.Filled.Mic else Icons.Filled.MicOff,
                contentDescription = if (micOn) "Matikan mic" else if (micLocked) "Mic dibisukan Host" else "Nyalakan mic",
                tint = if (micLocked) VyoraDestructive else if (micOn) VyoraAccent else VyoraTextMuted,
            )
        }
        IconButton(onClick = onPickImage) {
            Icon(Icons.Filled.Image, contentDescription = "Kirim foto dari galeri", tint = VyoraTextMuted)
        }
        OutlinedTextField(
            value = text,
            onValueChange = { if (it.length <= ChatLog.MAX_LENGTH) text = it },
            modifier = Modifier.weight(1f),
            placeholder = { Text("Tulis pesan…", color = VyoraTextMuted) },
            maxLines = 4,
            shape = RoundedCornerShape(22.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { submit() }),
            supportingText = if (text.length > ChatLog.MAX_LENGTH - 50) {
                { Text("${text.length}/${ChatLog.MAX_LENGTH}", color = VyoraTextMuted, fontSize = 11.sp) }
            } else null,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = VyoraText, unfocusedTextColor = VyoraText,
                focusedContainerColor = VyoraSurface, unfocusedContainerColor = VyoraSurface,
                focusedBorderColor = VyoraAccent, unfocusedBorderColor = Color.Transparent,
                cursorColor = VyoraAccent,
            ),
        )
        IconButton(onClick = submit, enabled = text.isNotBlank()) {
            Icon(
                Icons.AutoMirrored.Filled.Send, contentDescription = "Kirim",
                tint = if (text.isNotBlank()) VyoraAccent else VyoraTextMuted,
            )
        }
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

internal fun messageText(m: RoomMessage): String = when (m) {
    RoomMessage.NOT_ALLOWED -> "Hanya Host yang bisa melakukan ini"
    RoomMessage.NETWORK -> "Tidak bisa tersambung ke server"
    RoomMessage.MIC_LOCKED_BY_HOST -> "Mic kamu dibisukan oleh Host"
    RoomMessage.VOICE_NOT_READY -> "Suara belum tersambung"
    RoomMessage.MIC_FAILED -> "Mic tidak bisa dinyalakan"
    RoomMessage.RATE_LIMITED -> "Terlalu cepat, coba lagi sebentar"
    RoomMessage.UNKNOWN -> "Terjadi kesalahan, coba lagi"
    RoomMessage.INVALID_SOURCE -> "Tautan tidak didukung. Pakai tautan YouTube atau tautan video langsung https (.mp4, .mov, .webm, .mkv, .m3u8, dll.)"
    RoomMessage.WATCH_FAILED -> "Nobar belum bisa dikontrol, coba muat ulang videonya"
    RoomMessage.INVALID_MESSAGE -> "Pesan tidak valid"
    RoomMessage.INVALID_IMAGE -> "Foto tidak bisa dikirim (format atau ukuran tidak sah)"
}
