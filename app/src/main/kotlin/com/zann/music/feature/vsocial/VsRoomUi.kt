package com.zann.music.feature.vsocial

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateMapOf
import com.zann.music.feature.vsocial.voice.LiveKitVoiceEngine
import com.zann.music.feature.vsocial.voice.VoiceConnection
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Layar "Live Room": daftar room, buat / gabung, lalu ruang dengan anggota dan chat. */
object VsRoomScreen {
    const val ID = "vibelys_rooms"

    @Composable
    fun Content(scope: ScreenScope) {
        val p = LocalPalette.current
        val context = LocalContext.current
        var me by remember { mutableStateOf<String?>(null) }
        var ready by remember { mutableStateOf(false) }
        var room by remember { mutableStateOf(VsRoomSession.room) }
        LaunchedEffect(Unit) { me = VsApi.me(context); ready = true }
        // keluar dari layar (tombol back) tidak otomatis keluar dari room: anggota tetap tercatat sampai menekan "Keluar"
        BackHandler(enabled = room != null) { room = null }

        Column(Modifier.fillMaxSize().background(p.background)) {
            Row(Modifier.fillMaxWidth().padding(top = 36.dp, start = 8.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { if (room != null) room = null else scope.back() }, contentAlignment = Alignment.Center) {
                    Icon(AuIcons.Back, null, tint = p.text)
                }
                Text(room?.name ?: stringResource(R.string.vs_rooms_title), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            when {
                !ready -> Unit
                me == null -> Notice(stringResource(R.string.vs_need_login))
                room != null -> InRoom(me!!, room!!, pauseMusic = { scope.player.pause() }, onLeft = { VsRoomSession.end(); room = null })
                else -> RoomList(onEnter = { room = it })
            }
        }
    }
}

@Composable
private fun errorText(code: String?): String = stringResource(
    when (code) {
        "wrong_password" -> R.string.vs_err_wrong_password
        "invalid_name" -> R.string.vs_err_invalid_name
        "invalid_password" -> R.string.vs_err_invalid_password
        "kicked" -> R.string.vs_err_kicked
        "not_found" -> R.string.vs_err_not_found
        "rate_limited" -> R.string.vs_err_rate
        "room_limit" -> R.string.vs_err_limit
        "room_full" -> R.string.vs_err_full
        "network" -> R.string.vs_offline
        else -> R.string.vs_err_unknown
    },
)

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false) {
    val p = LocalPalette.current
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = SolidColor(p.accent),
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surfaceHigher).padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (value.isEmpty()) Text(hint, color = p.faint, fontSize = 15.sp)
                inner()
            }
        },
    )
}

@Composable
private fun RoomList(onEnter: (VsRoomState) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rooms by remember { mutableStateOf<List<VsRoomSummary>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<VsRoomSummary?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(tick) {
        while (true) {
            val r = VsRoomApi.list(context)
            if (r.ok) { rooms = r.value; error = null } else error = r.error
            delay(8_000)
        }
    }
    fun join(r: VsRoomSummary, password: String?) {
        if (busy) return
        busy = true
        scope.launch {
            val res = VsRoomApi.join(context, r.id, password)
            busy = false
            if (res.ok) { asking = null; onEnter(res.value!!) } else error = res.error
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.vs_rooms_open), color = p.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Pill(stringResource(R.string.vs_room_create)) { creating = true }
        }
        if (error != null) Text(errorText(error), color = p.error, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
        val list = rooms
        if (list != null && list.isEmpty()) Notice(stringResource(R.string.vs_rooms_none))
        LazyColumn(Modifier.fillMaxSize()) {
            items(list.orEmpty(), key = { it.id }) { r ->
                Row2(
                    VsUser(r.host), stringResource(R.string.vs_room_sub, r.host, r.count, r.max) + if (r.isPrivate) "  🔒" else "",
                    trailing = { Text(r.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.dp)) },
                    onClick = {
                        when {
                            r.full && !r.joined -> error = "room_full"
                            r.isPrivate && !r.joined -> asking = r
                            else -> join(r, null)
                        }
                    },
                )
            }
        }
    }

    if (creating) CreateDialog(onDismiss = { creating = false }) { room ->
        creating = false
        onEnter(room)
    }
    val ask = asking
    if (ask != null) {
        var pw by remember(ask.id) { mutableStateOf("") }
        Dialog(onDismissRequest = { asking = null }) {
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(p.sheet).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(ask.name, color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Field(pw, { pw = it.take(32) }, stringResource(R.string.vs_password), secret = true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Pill(stringResource(R.string.vs_cancel), strong = false) { asking = null }
                    Pill(stringResource(R.string.vs_room_join)) { join(ask, pw) }
                }
            }
        }
    }
}

@Composable
private fun CreateDialog(onDismiss: () -> Unit, onCreated: (VsRoomState) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var priv by remember { mutableStateOf(false) }
    var pw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(p.sheet).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.vs_room_create), color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Field(name, { name = it.take(32) }, stringResource(R.string.vs_room_name_hint))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TabChip(stringResource(R.string.vs_public), !priv) { priv = false }
                TabChip(stringResource(R.string.vs_private), priv) { priv = true }
            }
            if (priv) Field(pw, { pw = it.take(32) }, stringResource(R.string.vs_password), secret = true)
            if (error != null) Text(errorText(error), color = p.error, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Pill(stringResource(R.string.vs_cancel), strong = false, onClick = onDismiss)
                Pill(stringResource(R.string.vs_room_create)) {
                    if (busy) return@Pill
                    busy = true
                    scope.launch {
                        val r = VsRoomApi.create(context, name.trim(), priv, pw.takeIf { priv })
                        busy = false
                        if (r.ok) onCreated(r.value!!) else error = r.error
                    }
                }
            }
        }
    }
}

@Composable
private fun InRoom(me: String, initial: VsRoomState, pauseMusic: () -> Unit, onLeft: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var room by remember(initial.id) { mutableStateOf(initial) }
    var tab by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val chat = remember(initial.id) { mutableStateListOf<VsRoomMsg>() }
    var lastChat by remember(initial.id) { mutableStateOf(0L) }
    var text by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<VsMember?>(null) }
    val listState = rememberLazyListState()
    var watch by remember(initial.id) { mutableStateOf<com.zann.music.data.room.watch.WatchState?>(null) }
    // setelah host mengirim perintah, hasil polling lama diabaikan sebentar
    var quietUntil by remember(initial.id) { mutableStateOf(0L) }
    val isHost = room.host.equals(me, ignoreCase = true)

    // voice chat (LiveKit): bergabung sebagai pendengar, mic dinyalakan sendiri
    val engine = remember(initial.id) { VsRoomSession.attach(context, initial) }
    val voice by engine.snapshot.collectAsState()
    val localMuted = remember(initial.id) { mutableStateMapOf<String, Boolean>().apply { putAll(VsRoomSession.muted()) } }
    var voiceBusy by remember { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf<String?>(null) }
    // keluar dari layar tidak memutus suara: sesi dijaga VsRoomSession sampai menekan "Keluar"
    DisposableEffect(initial.id) { onDispose { VsRoomSession.detach(context, initial.id) } }
    LaunchedEffect(room) { VsRoomSession.update(room) }
    LaunchedEffect(room.members.map { it.username }) { VsRoomSession.loadLooks(context, room.members.map { it.username }) }
    fun look(name: String, av: Long = 0L) = VsRoomSession.looks[name.lowercase()] ?: VsUser(name, av = av)
    var confirm by remember { mutableStateOf<Pair<VsMember, Boolean>?>(null) } // true = keluarkan
    val inVoice = voice.connection == VoiceConnection.CONNECTED || voice.connection == VoiceConnection.RECONNECTING
    val myMember = room.members.firstOrNull { it.username.equals(me, ignoreCase = true) }

    fun joinVoice() {
        if (voiceBusy) return
        voiceBusy = true
        voiceError = null
        scope.launch {
            val t = VsRoomApi.voiceTicket(context, initial.id)
            if (t.ok) {
                try { val (vu, vt) = t.value!!; engine.connect(vu, vt) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { android.util.Log.w("VibelysVoice", "voice connect failed", e); voiceError = "voice_failed" }
            } else voiceError = t.error
            voiceBusy = false
        }
    }
    fun setMic(on: Boolean) {
        scope.launch {
            if (on) {
                // izin dari host dulu (server menolak kalau dibisukan host), baru buka mic
                val r = VsRoomApi.setMyMic(context, initial.id, false)
                if (!r.ok) { voiceError = r.error; return@launch }
                r.value?.let { room = it }
                if (!engine.setMicEnabled(true)) voiceError = "voice_failed"
            } else {
                engine.setMicEnabled(false)
                VsRoomApi.setMyMic(context, initial.id, true).value?.let { room = it }
            }
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) setMic(true) else voiceError = "mic_denied" }
    fun toggleMic() {
        if (voice.micLive) { setMic(false); return }
        val has = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (has) setMic(true) else micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
    }

    // keadaan room (anggota) dan pesan baru
    LaunchedEffect(initial.id) {
        while (true) {
            val pr = VsRoomApi.poll(context, initial.id, room.rev)
            if (pr.ok) {
                pr.value!!.room?.let { room = it }
                if (pr.value!!.hasWatch && android.os.SystemClock.elapsedRealtime() >= quietUntil) watch = pr.value!!.watch
                error = null
                val newest = pr.value!!.lastChat
                if (newest == null || newest > lastChat) {
                    val page = VsRoomApi.chatList(context, initial.id, lastChat)
                    if (page.ok) {
                        val have = chat.mapNotNull { it.cid }.toSet()
                        val seen = chat.map { it.id }.toSet()
                        for (m in page.value!!.messages) {
                            if (m.id in seen) continue
                            // pesan kita sendiri yang masih "mengirim" digantikan oleh versi server
                            val mine = chat.indexOfFirst { it.pending && it.user.equals(m.user, true) && it.text == m.text }
                            if (mine >= 0 && m.user.equals(me, true)) chat[mine] = m.copy(cid = chat[mine].cid) else if (m.cid == null || m.cid !in have) chat.add(m)
                        }
                        lastChat = page.value!!.last
                    }
                }
            } else {
                error = pr.error
                if (pr.error == "kicked" || pr.error == "not_found" || pr.error == "forbidden") { onLeft(); return@LaunchedEffect }
            }
            delay(2_500)
        }
    }
    LaunchedEffect(chat.size) { if (chat.isNotEmpty()) listState.animateScrollToItem(chat.size - 1) }

    // musik aplikasi dijeda saat ada video nobar supaya suaranya tidak bertumpuk
    LaunchedEffect(watch?.url) { if (watch != null) pauseMusic() }
    val liveId = watch?.takeIf { it.kind == com.zann.music.data.room.watch.WatchKind.YOUTUBE }?.let { com.zann.music.data.room.watch.WatchSources.youtubeId(it.url) }
    LaunchedEffect(liveId) { if (liveId == null && tab == 2) tab = 0 }
    Column(Modifier.fillMaxSize()) {
        VsNobarPanel(initial.id, watch, isHost, chat) {
            watch = it
            quietUntil = android.os.SystemClock.elapsedRealtime() + com.zann.music.data.room.watch.WatchSync.HOST_QUIET_MS
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TabChip(stringResource(R.string.vs_tab_chat), tab == 0) { tab = 0 }
            TabChip(stringResource(R.string.vs_room_members, room.members.size), tab == 1) { tab = 1 }
            if (liveId != null) TabChip(stringResource(R.string.vs_tab_live), tab == 2) { tab = 2 }
            Spacer(Modifier.weight(1f))
            Pill(stringResource(R.string.vs_room_leave), strong = false) {
                scope.launch { withContext(NonCancellable) { VsRoomApi.leave(context, initial.id) }; onLeft() }
            }
        }
        if (error != null) Text(errorText(error), color = p.error, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!inVoice) {
                Pill(stringResource(if (voiceBusy || voice.connection == VoiceConnection.CONNECTING) R.string.vs_voice_connecting else R.string.vs_voice_join)) { joinVoice() }
            } else {
                Pill(stringResource(if (voice.micLive) R.string.vs_mic_mute else R.string.vs_mic_on), strong = voice.micLive) {
                    if (!voice.canPublish || myMember?.mutedByHost == true) voiceError = "muted_by_host" else toggleMic()
                }
                Pill(stringResource(R.string.vs_voice_leave), strong = false) { engine.disconnect(); scope.launch { VsRoomApi.setMyMic(context, initial.id, true) } }
            }
            if (voiceError != null) Text(
                stringResource(when (voiceError) { "muted_by_host" -> R.string.vs_err_muted_host; "mic_denied" -> R.string.vs_err_mic; "voice_unavailable" -> R.string.vs_err_voice_server; else -> R.string.vs_err_voice }),
                color = p.error, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp),
            )
        }

        if (tab == 2 && liveId != null) {
            VsLiveChatPanel(liveId)
        } else if (tab == 1) {
            LazyColumn(Modifier.fillMaxSize()) {
                items(room.members, key = { it.username }) { m ->
                    Row2(
                        look(m.username, m.av),
                        listOfNotNull(
                            if (m.host) stringResource(R.string.vs_role_host) else null,
                            if (voice.speaking.contains(m.username.lowercase())) "\uD83D\uDD0A" else null,
                            if (m.micMuted) stringResource(R.string.vs_mic_off) else null,
                            if (localMuted[m.username.lowercase()] == true) stringResource(R.string.vs_muted_here) else null,
                        ).joinToString(" · "),
                        onClick = if (!m.username.equals(me, true)) ({ target = m }) else null,
                    )
                }
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(chat, key = { it.key }) { m ->
                    val mine = m.user.equals(me, true)
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                        if (!mine) Row(verticalAlignment = Alignment.CenterVertically) {
                            VsAvatar(look(m.user, room.members.firstOrNull { it.username.equals(m.user, ignoreCase = true) }?.av ?: 0L), 26.dp)
                            Text(m.user, color = p.faint, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
                        }
                        Column(Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(18.dp)).background(if (mine) p.accent else p.surfaceHigh).clickable(enabled = m.failed) {
                            // kirim ulang dengan cid yang sama: server tidak membuat pesan ganda
                            val i = chat.indexOfFirst { it.cid == m.cid }
                            if (i >= 0) chat[i] = m.copy(pending = true, failed = false)
                            scope.launch {
                                val r = VsRoomApi.chatSend(context, initial.id, m.text, m.cid ?: return@launch)
                                val k = chat.indexOfFirst { it.cid == m.cid }
                                if (k >= 0) chat[k] = if (r.ok) r.value!! else m
                            }
                        }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            val ink = if (mine) p.onAccent else p.text
                            if (m.media > 0L) VsRoomPhoto(initial.id, m.media)
                            if (m.text.isNotEmpty()) Text(m.text, color = ink, fontSize = 15.sp)
                            Text(clock(m.ts) + if (m.pending) "  ⏱" else if (m.failed) "  !" else "", color = ink.copy(alpha = 0.6f), fontSize = 11.sp, modifier = Modifier.align(Alignment.End))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                VsRoomPhotoButton(initial.id, caption = text, onSent = { m -> text = ""; if (chat.none { it.id == m.id }) chat.add(m) }, onError = { error = it })
                BasicTextField(
                    value = text, onValueChange = { text = it.take(500) },
                    textStyle = TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = SolidColor(p.accent), maxLines = 4, modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.surfaceHigh).padding(horizontal = 16.dp, vertical = 12.dp)) {
                            if (text.isEmpty()) Text(stringResource(R.string.vs_message_hint), color = p.faint, fontSize = 15.sp)
                            inner()
                        }
                    },
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(p.accent).clickable(enabled = text.isNotBlank()) {
                        val body = text.trim()
                        val cid = UUID.randomUUID().toString()
                        text = ""
                        chat.add(VsRoomMsg(0L, me, body, System.currentTimeMillis(), cid, pending = true))
                        scope.launch {
                            val r = VsRoomApi.chatSend(context, initial.id, body, cid)
                            val i = chat.indexOfFirst { it.cid == cid }
                            if (i >= 0) {
                                if (r.ok) {
                                    // kalau polling sudah memasukkan versi server, buang yang lokal
                                    if (chat.any { it.id == r.value!!.id }) chat.removeAt(i) else chat[i] = r.value!!
                                } else chat[i] = chat[i].copy(pending = false, failed = true)
                            }
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon(AuIcons.Send, null, tint = p.onAccent, modifier = Modifier.size(20.dp)) }
            }
        }
    }

    val t = target
    if (t != null) {
        Dialog(onDismissRequest = { target = null }) {
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(p.sheet).padding(vertical = 8.dp)) {
                Text(t.username, color = p.faint, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                val here = localMuted[t.username.lowercase()] == true
                MenuItem(stringResource(if (here) R.string.vs_unmute_here else R.string.vs_mute_here)) {
                    target = null
                    localMuted[t.username.lowercase()] = !here
                    VsRoomSession.setGain(t.username, if (here) 1f else 0f)
                }
                var gain by remember(t.username) { mutableStateOf(VsRoomSession.gain(t.username)) }
                androidx.compose.material3.Slider(
                    value = gain, onValueChange = { gain = it; VsRoomSession.setGain(t.username, it); localMuted[t.username.lowercase()] = it == 0f },
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                if (isHost) {
                    MenuItem(stringResource(if (t.mutedByHost) R.string.vs_unmute else R.string.vs_mute)) {
                        target = null
                        scope.launch { VsRoomApi.hostMute(context, initial.id, t.username, !t.mutedByHost).value?.let { room = it } }
                    }
                    MenuItem(stringResource(R.string.vs_make_host)) {
                        target = null
                        confirm = t to false
                    }
                    MenuItem(stringResource(R.string.vs_kick)) {
                        target = null
                        confirm = t to true
                    }
                }
            }
        }
    }

    confirm?.let { (m, kick) ->
        Dialog(onDismissRequest = { confirm = null }) {
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(p.sheet).padding(20.dp)) {
                Text(stringResource(if (kick) R.string.vr_kick_ask else R.string.vr_host_ask, m.username), color = p.text, fontSize = 16.sp)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                    Pill(stringResource(R.string.vs_cancel), strong = false) { confirm = null }
                    Pill(stringResource(if (kick) R.string.vs_kick else R.string.vs_make_host)) {
                        confirm = null
                        scope.launch {
                            val r = if (kick) VsRoomApi.kick(context, initial.id, m.username) else VsRoomApi.transfer(context, initial.id, m.username)
                            r.value?.let { room = it } ?: run { error = r.error }
                        }
                    }
                }
            }
        }
    }
}
