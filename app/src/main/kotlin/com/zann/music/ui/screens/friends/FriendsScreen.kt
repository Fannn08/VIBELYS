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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Cari username lalu berteman. Teman = kedua pihak setuju (kirim permintaan, lawan menerima). */
@Composable
fun FriendsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<FriendUser>>(emptyList()) }
    var lists by remember { mutableStateOf(FriendLists(emptyList(), emptyList(), emptyList())) }
    var offline by remember { mutableStateOf(false) }

    suspend fun reload() {
        FriendsApi.list()?.let { lists = it; offline = false } ?: run { offline = true }
        if (query.trim().length >= 2) FriendsApi.search(query.trim())?.let { results = it }
    }
    LaunchedEffect(Unit) { reload() }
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
            }
        }
        item { VyoraTextField(value = query, onValueChange = { query = it.take(20) }, label = "Cari username", placeholder = "contoh: zann") }
        if (offline) item { Text("Belum tersambung ke server VIBELYS. Pastikan internet aktif dan sudah masuk akun.", color = MaterialTheme.colorScheme.error) }

        if (query.trim().length >= 2) {
            item { Text("Hasil pencarian", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
            if (results.isEmpty() && !offline) item { Text("Tidak ada username yang cocok.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
            items(results, key = { "r_" + it.username }) { u -> UserRow(u, scope, ::reload) }
        }
        if (lists.incoming.isNotEmpty()) {
            item { Text("Permintaan masuk", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
            items(lists.incoming, key = { "i_" + it.username }) { u -> UserRow(u.copy(relation = "incoming"), scope, ::reload) }
        }
        item { Text("Teman (${lists.friends.size})", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
        if (lists.friends.isEmpty()) item { Text("Belum ada teman. Cari username di atas.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
        items(lists.friends, key = { "f_" + it.username }) { u -> UserRow(u.copy(relation = "friends"), scope, ::reload) }
        if (lists.sent.isNotEmpty()) {
            item { Text("Permintaan terkirim", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
            items(lists.sent, key = { "s_" + it.username }) { u -> UserRow(u.copy(relation = "sent"), scope, ::reload) }
        }
    }
}

@Composable
private fun UserRow(u: FriendUser, scope: kotlinx.coroutines.CoroutineScope, reload: suspend () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(u.username + if (u.verified) "  ✔" else "", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            if (u.official) Text("Akun resmi", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        when (u.relation) {
            "none" -> Button(onClick = { scope.launch { FriendsApi.add(u.username); reload() } }) { Text("Tambah") }
            "sent" -> FilledTonalButton(onClick = { scope.launch { FriendsApi.remove(u.username); reload() } }) { Text("Batalkan") }
            "incoming" -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { scope.launch { FriendsApi.respond(u.username, true); reload() } }) { Text("Terima") }
                FilledTonalButton(onClick = { scope.launch { FriendsApi.respond(u.username, false); reload() } }) { Text("Tolak") }
            }
            else -> FilledTonalButton(onClick = { scope.launch { FriendsApi.remove(u.username); reload() } }) { Text("Hapus") }
        }
    }
}
