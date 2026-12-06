package com.zann.music.ui.screens.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zann.music.data.friends.FriendLists
import com.zann.music.data.friends.FriendUser
import com.zann.music.data.friends.FriendsApi
import com.zann.music.ui.components.VyoraTextField
import com.zann.music.ui.screens.profile.VerifiedBadge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Cari username, buka profilnya (terbuka untuk semua), lalu berteman. Teman = kedua pihak setuju (kirim permintaan, lawan menerima). */
@Composable
fun FriendsScreen(onBack: () -> Unit) {
    var openProfile by remember { mutableStateOf<String?>(null) }
    var openChat by remember { mutableStateOf<String?>(null) }
    var showChats by remember { mutableStateOf(false) }
    var unreadChats by remember { mutableStateOf(0) }
    // Deep link dari notifikasi / banner in-app: buka room chat, profil, atau daftar permintaan yang tepat.
    val deepLink by com.zann.music.data.notify.DeepLink.pending.collectAsState()
    LaunchedEffect(deepLink) {
        val t = deepLink ?: return@LaunchedEffect
        showChats = false
        when (t.type) {
            com.zann.music.data.notify.DeepLink.Type.CHAT -> { openProfile = null; openChat = t.user }
            com.zann.music.data.notify.DeepLink.Type.PROFILE -> { openChat = null; openProfile = t.user }
            com.zann.music.data.notify.DeepLink.Type.FRIEND_REQUESTS -> { openProfile = null; openChat = null }
        }
        com.zann.music.data.notify.DeepLink.consume(t)
    }
    // Live Room: layar penuh di atas daftar teman.
    var openRoomId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var showJoinRoom by remember { mutableStateOf(false) }
    var showCreateRoom by remember { mutableStateOf(false) }
    if (showCreateRoom) com.zann.music.ui.screens.room.CreateRoomDialog(
        onDismiss = { showCreateRoom = false },
        onCreated = { room -> showCreateRoom = false; showJoinRoom = false; openRoomId = room.id },
    )
    openRoomId?.let { id -> com.zann.music.ui.screens.room.LiveRoomScreen(roomId = id, onExit = { openRoomId = null }); return }
    if (showJoinRoom) {
        androidx.activity.compose.BackHandler { showJoinRoom = false }
        com.zann.music.ui.screens.room.JoinRoomScreen(
            onBack = { showJoinRoom = false },
            onCreate = { showCreateRoom = true },
            onJoined = { room -> showJoinRoom = false; openRoomId = room.id },
        )
        return
    }
    // Profil dibuka dari room chat: tombol kembali di profil mengembalikan ke room chat yang sama.
    openProfile?.let { FriendProfileScreen(it, onBack = { openProfile = null }, onOpen = { u -> openProfile = u }); return }
    openChat?.let { chatUser ->
        androidx.compose.runtime.key(chatUser.lowercase()) {
            com.zann.music.ui.screens.chat.ChatRoomScreen(chatUser, onBack = { openChat = null }, onOpenProfile = { u -> openProfile = u })
        }
        return
    }
    if (showChats) { com.zann.music.ui.screens.chat.ChatListScreen(onBack = { showChats = false }, onOpenChat = { openChat = it }); return }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<FriendUser>>(emptyList()) }
    var lists by remember { mutableStateOf(FriendLists(emptyList(), emptyList(), emptyList())) }
    var offline by remember { mutableStateOf(false) }

    suspend fun reload() {
        FriendsApi.list()?.let { lists = it; offline = false } ?: run { offline = true }
        com.zann.music.data.chat.ChatApi.rooms()?.let { rooms -> unreadChats = rooms.sumOf { r -> r.unread } }
        if (query.trim().length >= 2) FriendsApi.search(query.trim())?.let { results = it }
    }
    LaunchedEffect(Unit) { while (true) { reload(); delay(8_000) } }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
        delay(350)
        FriendsApi.search(query.trim())?.let { results = it; offline = false } ?: run { offline = true }
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹ Kembali") }
                Text("Teman", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showChats = true }) { Text(if (unreadChats > 0) "💬 Pesan ($unreadChats)" else "💬 Pesan") }
                if (lists.incoming.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${lists.incoming.size} permintaan baru", color = androidx.compose.ui.graphics.Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showCreateRoom = true }, modifier = Modifier.weight(1f)) { Text("🎙️ Buat Room") }
                FilledTonalButton(onClick = { showJoinRoom = true }, modifier = Modifier.weight(1f)) { Text("Gabung Room") }
            }
        }
        item { VyoraTextField(value = query, onValueChange = { query = it.take(20) }, label = "Cari username") }
        if (offline) item { Text("Belum tersambung ke server VIBELYS. Pastikan internet aktif dan sudah masuk akun.", color = MaterialTheme.colorScheme.error) }

        if (query.trim().length >= 2) {
            item { Text("Hasil pencarian", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
            if (results.isEmpty() && !offline) item { Text("Tidak ada username yang cocok.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
            items(results, key = { "r_" + it.username }) { u -> UserRow(u, scope, ::reload, onChat = { openChat = it }) { openProfile = it } }
        }
        if (lists.incoming.isNotEmpty()) {
            item { Text("Permintaan masuk", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
            items(lists.incoming, key = { "i_" + it.username }) { u -> UserRow(u.copy(relation = "incoming"), scope, ::reload) { openProfile = it } }
        }
        item { Text("Teman (${lists.friends.size})", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
        if (lists.friends.isEmpty()) item { Text("Belum ada teman. Cari username di atas.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
        items(lists.friends, key = { "f_" + it.username }) { u -> UserRow(u.copy(relation = "friends"), scope, ::reload, onChat = { openChat = it }) { openProfile = it } }
        if (lists.sent.isNotEmpty()) {
            item { Text("Permintaan terkirim", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
            items(lists.sent, key = { "s_" + it.username }) { u -> UserRow(u.copy(relation = "sent"), scope, ::reload) { openProfile = it } }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun UserRow(u: FriendUser, scope: kotlinx.coroutines.CoroutineScope, reload: suspend () -> Unit, onChat: ((String) -> Unit)? = null, onOpen: (String) -> Unit) {
    val shownName = com.zann.music.data.contacts.rememberContactName(u.username)
    var renaming by remember(u.username) { mutableStateOf(false) }
    if (renaming) com.zann.music.ui.components.RenameContactDialog(u.username, onDismiss = { renaming = false })
    Row(
        // Ketuk = buka profil; tekan lama = ganti nama kontak (lokal, hanya di HP ini).
        Modifier.fillMaxWidth()
            .combinedClickable(onClick = { onOpen(u.username) }, onLongClick = { renaming = true })
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        UserAvatar(u.username, u.av, 48.dp, fx = u.fx, effects = u.effects)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(shownName, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                val n = com.zann.music.ui.screens.profile.checkCount(u.verified, u.checks)
                if (n > 0) { Spacer(Modifier.width(6.dp)); com.zann.music.ui.screens.profile.VerifiedBadges(n, 18.dp, com.zann.music.ui.screens.profile.checkColorOf(u.checkColor)) }
            }
            if (shownName != u.username) Text("@${u.username}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
            com.zann.music.ui.screens.profile.TagChips(u.tags, Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.width(8.dp))
        when (u.relation) {
            "self" -> Text("kamu", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            "none" -> Button(onClick = { scope.launch { FriendsApi.add(u.username); reload() } }) { Text("Tambah") }
            "sent" -> FilledTonalButton(onClick = { scope.launch { FriendsApi.remove(u.username); reload() } }) { Text("Batalkan") }
            "incoming" -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { scope.launch { FriendsApi.respond(u.username, true); reload() } }) { Text("Terima") }
                FilledTonalButton(onClick = { scope.launch { FriendsApi.respond(u.username, false); reload() } }) { Text("Tolak") }
            }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onChat != null) Button(onClick = { onChat(u.username) }) { Text("Chat") }
                FilledTonalButton(onClick = { scope.launch { FriendsApi.remove(u.username); reload() } }) { Text("Hapus") }
            }
        }
    }
}

/** Seluruh daftar teman milik [username]. Dibuka dengan mengetuk jumlah teman di sebelah namanya di profil. */
@Composable
fun FriendListScreen(username: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var friends by remember(username) { mutableStateOf<List<FriendUser>?>(null) }
    var failed by remember(username) { mutableStateOf(false) }
    suspend fun load() { FriendsApi.profile(username)?.let { friends = it.friends; failed = false } ?: run { failed = true } }
    LaunchedEffect(username) { load() }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp + com.zann.music.ui.components.LocalBottomBarInset.current),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹ Kembali") }
                Text("Teman @$username" + (friends?.let { " (${it.size})" } ?: ""), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        if (failed) item { Text("Daftar teman tidak bisa dimuat. Pastikan internet aktif.", color = MaterialTheme.colorScheme.error) }
        else if (friends == null) item { Text("Memuat…", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
        else if (friends!!.isEmpty()) item { Text("Belum punya teman.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
        items(friends.orEmpty(), key = { "fl_" + it.username }) { u -> UserRow(u, scope, { load() }, onOpen = onOpen) }
    }
}
