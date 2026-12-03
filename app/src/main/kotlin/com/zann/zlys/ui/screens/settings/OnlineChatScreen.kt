// OnlineChatScreen.kt
//
// Cari teman, tambah teman, dan chat teks dengan api streak (muncul dari 3 hari berturut-turut kedua orang saling
// kirim pesan). Data ada di online/OnlineAccount.kt; centang dan tag teman dibaca langsung dari profil mereka.

package com.zann.zlys.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.zann.zlys.LocalPlayerAwareWindowInsets
import com.zann.zlys.online.ChatMessage
import com.zann.zlys.online.ChatMeta
import com.zann.zlys.online.OnlineAccount
import com.zann.zlys.online.OnlineFriend
import com.zann.zlys.online.OnlineProfile
import com.zann.zlys.online.OnlineResult
import com.zann.zlys.ui.component.OnlineAvatar
import com.zann.zlys.ui.component.OnlineNameRow
import com.zann.zlys.ui.component.OnlineProfileView
import com.zann.zlys.ui.component.VoiceBubble
import com.zann.zlys.ui.component.VoiceRecorder
import com.zann.zlys.ui.component.StreakBadge
import com.zann.zlys.ui.component.rememberMyOnlineProfile
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val OnlineChatRoute = "online_chat"

@Composable
fun OnlineChatScreen(navController: NavController) {
    val me = rememberMyOnlineProfile()
    var chatUid by rememberSaveable { mutableStateOf<String?>(null) }
    var chatName by rememberSaveable { mutableStateOf("") }
    var profileUid by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        when {
            me == null -> {
                TextButton(onClick = { navController.navigateUp() }) { Text("Kembali") }
                Text("Masuk dulu lewat Akun online untuk memakai teman dan chat.", color = Color.White)
            }
            profileUid != null -> {
                val uid = profileUid.orEmpty()
                BackHandler { profileUid = null }
                val shown by remember(uid) { OnlineAccount.observeProfile(uid) }.collectAsState(initial = null)
                val friends by remember(me.uid) { OnlineAccount.observeFriends(me.uid) }.collectAsState(initial = emptyList())
                val scope = rememberCoroutineScope()
                shown?.let { p ->
                    OnlineProfileView(
                        profile = p,
                        isFriend = friends.any { it.uid == p.uid },
                        isMe = p.uid == me.uid,
                        onBack = { profileUid = null },
                        onChat = { chatName = p.username; chatUid = p.uid; profileUid = null },
                        onAdd = { scope.launch { OnlineAccount.addFriend(me, p) } },
                    )
                } ?: Text("Memuat profil...", color = Color.White)
            }
            chatUid != null -> {
                BackHandler { chatUid = null }
                ChatView(
                    me = me,
                    otherUid = chatUid.orEmpty(),
                    otherName = chatName,
                    onBack = { chatUid = null },
                    onOpenProfile = { profileUid = it },
                )
            }
            else -> FriendsView(
                me = me,
                onOpenProfile = { profileUid = it },
                onBack = { navController.navigateUp() },
                onOpenChat = { uid, name ->
                    chatName = name
                    chatUid = uid
                },
            )
        }
    }
}

@Composable
private fun FriendsView(
    me: OnlineProfile,
    onBack: () -> Unit,
    onOpenChat: (uid: String, name: String) -> Unit,
    onOpenProfile: (uid: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val friends by remember(me.uid) { OnlineAccount.observeFriends(me.uid) }.collectAsState(initial = emptyList())
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<OnlineProfile>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }

    TextButton(onClick = onBack) { Text("Kembali") }
    Text("Teman dan chat", style = MaterialTheme.typography.headlineMedium, color = Color.White)
    Spacer(Modifier.height(8.dp))

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Cari username") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = {
                if (searching) return@Button
                searching = true
                info = null
                scope.launch {
                    when (val r = OnlineAccount.searchUsers(query)) {
                        is OnlineResult.Ok -> {
                            results = r.value.filter { it.uid != me.uid }
                            if (results.isEmpty()) info = "Tidak ada hasil."
                        }
                        is OnlineResult.Err -> info = r.message
                    }
                    searching = false
                }
            },
            enabled = !searching && query.isNotBlank(),
        ) { Text(if (searching) "..." else "Cari") }
    }
    info?.let { Text(it, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 6.dp)) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (results.isNotEmpty()) {
            item { Text("Hasil pencarian", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp) }
            items(results, key = { "r_" + it.uid }) { p ->
                val isFriend = friends.any { it.uid == p.uid }
                PersonRow(
                    onClick = { onOpenProfile(p.uid) },
                    name = OnlineNameRowSlot(p.username, p),
                    trailing = {
                        if (isFriend) {
                            OutlinedButton(onClick = { onOpenChat(p.uid, p.username) }) { Text("Chat") }
                        } else {
                            Button(onClick = {
                                scope.launch {
                                    when (val r = OnlineAccount.addFriend(me, p)) {
                                        is OnlineResult.Ok -> info = "${p.username} sekarang temanmu."
                                        is OnlineResult.Err -> info = r.message
                                    }
                                }
                            }) { Text("Tambah") }
                        }
                    },
                )
            }
        }
        item { Text("Teman (${friends.size})", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp) }
        if (friends.isEmpty()) {
            item { Text("Belum ada teman. Cari username di atas lalu tekan Tambah.", color = Color.White.copy(alpha = 0.8f)) }
        }
        items(friends, key = { "f_" + it.uid }) { f ->
            FriendRow(me = me, friend = f, onClick = { onOpenChat(f.uid, f.username) }, onProfile = { onOpenProfile(f.uid) })
        }
    }
}

/** Pembungkus kecil supaya PersonRow menerima nama + profil sebagai satu paket. */
private data class OnlineNameRowSlot(val name: String, val profile: OnlineProfile?)

@Composable
private fun PersonRow(
    onClick: (() -> Unit)?,
    name: OnlineNameRowSlot,
    subtitle: (@Composable () -> Unit)? = null,
    onAvatarClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnlineAvatar(name.profile, name.name, 44.dp, onClick = onAvatarClick)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            OnlineNameRow(name = name.name, profile = name.profile)
            subtitle?.invoke()
        }
        trailing()
    }
}

@Composable
private fun FriendRow(me: OnlineProfile, friend: OnlineFriend, onClick: () -> Unit, onProfile: () -> Unit) {
    val profile by remember(friend.uid) { OnlineAccount.observeProfile(friend.uid) }.collectAsState(initial = null)
    val meta by remember(me.uid, friend.uid) { OnlineAccount.observeChatMeta(me.uid, friend.uid) }
        .collectAsState(initial = ChatMeta(0, null))
    PersonRow(
        onClick = onClick,
        name = OnlineNameRowSlot(profile?.username ?: friend.username, profile),
        onAvatarClick = onProfile,
        trailing = { StreakBadge(days = meta.streak) },
    )
}

@Composable
private fun ColumnScope.ChatView(
    me: OnlineProfile,
    otherUid: String,
    otherName: String,
    onBack: () -> Unit,
    onOpenProfile: (uid: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var recordMs by remember { mutableStateOf(0L) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { recorder.cancel() } }
    LaunchedEffect(recording) {
        val start = System.currentTimeMillis()
        while (recording) { recordMs = System.currentTimeMillis() - start; kotlinx.coroutines.delay(200) }
    }
    val micPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) recording = recorder.start() else error = "Izin mikrofon dibutuhkan untuk voice note." }
    val other by remember(otherUid) { OnlineAccount.observeProfile(otherUid) }.collectAsState(initial = null)
    val meta by remember(me.uid, otherUid) { OnlineAccount.observeChatMeta(me.uid, otherUid) }
        .collectAsState(initial = ChatMeta(0, null))
    var ready by remember(otherUid) { mutableStateOf(false) }
    LaunchedEffect(otherUid) {
        OnlineAccount.ensureChat(me.uid, otherUid)
        ready = true
    }
    val messages by remember(me.uid, otherUid, ready) {
        if (ready) OnlineAccount.observeMessages(me.uid, otherUid) else kotlinx.coroutines.flow.emptyFlow<List<ChatMessage>>()
    }.collectAsState(initial = emptyList())

    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("Kembali") }
        Box(modifier = Modifier.weight(1f)) {
            OnlineNameRow(name = other?.username ?: otherName, profile = other, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        StreakBadge(days = meta.streak)
    }
    if (meta.streak in 1..2) {
        Text(
            "Streak ${meta.streak} hari. Api muncul di hari ke-3 kalau kalian saling kirim pesan tiap hari.",
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(messages, key = { it.id }) { m ->
            val mine = m.from == me.uid
            val sender = if (mine) me else other
            val senderName = if (mine) me.username else (other?.username ?: otherName)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.Top,
            ) {
                if (!mine) {
                    OnlineAvatar(sender, senderName, 38.dp, onClick = { onOpenProfile(otherUid) })
                    Spacer(Modifier.width(10.dp))
                }
                Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                    // nama + centang + tag; ketuk untuk membuka profil (seperti Discord)
                    Box(Modifier.clickable { onOpenProfile(if (mine) me.uid else otherUid) }) {
                        OnlineNameRow(name = senderName, profile = sender, fontSize = 13.sp)
                    }
                    Column(
                        modifier = Modifier
                            .padding(top = 3.dp)
                            .widthIn(max = 260.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (mine) Color(0xFF1D9BF0) else Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        if (m.voiceUrl != null) VoiceBubble(m.voiceUrl, m.voiceMs, mine) else Text(m.text, color = Color.White)
                        if (m.atMillis > 0L) {
                            Text(
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.atMillis)),
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
                if (mine) {
                    Spacer(Modifier.width(10.dp))
                    OnlineAvatar(sender, senderName, 38.dp, onClick = { onOpenProfile(me.uid) })
                }
            }
        }
    }

    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
    if (recording) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Text("\u25CF Merekam  %d:%02d".format(recordMs / 60000, (recordMs / 1000) % 60), color = Color(0xFFFF4D4D), modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { recorder.cancel(); recording = false }) { Text("Batal") }
            Button(onClick = {
                recording = false
                val rec = recorder.stop()
                if (rec == null) { error = "Rekaman terlalu pendek."; return@Button }
                sending = true
                scope.launch {
                    when (val r = OnlineAccount.sendVoice(me.uid, otherUid, rec.first, rec.second)) {
                        is OnlineResult.Ok -> Unit
                        is OnlineResult.Err -> error = r.message
                    }
                    rec.first.delete()
                    sending = false
                }
            }) { Text("Kirim") }
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(1000) },
            placeholder = { Text("Tulis pesan") },
            modifier = Modifier.weight(1f),
            maxLines = 4,
        )
        if (text.isBlank()) {
            OutlinedButton(
                onClick = {
                    if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) recording = recorder.start().also { if (!it) error = "Tidak bisa memulai rekaman." }
                    else micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                },
                enabled = !sending,
            ) { Text("Rekam") }
        }
        Button(
            onClick = {
                if (sending || text.isBlank()) return@Button
                val body = text
                sending = true
                error = null
                scope.launch {
                    when (val r = OnlineAccount.sendMessage(me.uid, otherUid, body)) {
                        is OnlineResult.Ok -> text = ""
                        is OnlineResult.Err -> error = r.message
                    }
                    sending = false
                }
            },
            enabled = !sending && text.isNotBlank(),
        ) { Text("Kirim") }
    }
}
