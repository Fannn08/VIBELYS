package com.zann.music.ui.screens.friends

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.data.friends.FriendProfile
import com.zann.music.data.friends.FriendsApi
import com.zann.music.data.profile.BadgeKind
import com.zann.music.data.profile.NameEffect
import com.zann.music.data.profile.ProfileFx
import com.zann.music.ui.screens.profile.BadgeCircle
import com.zann.music.ui.screens.profile.EffectName
import com.zann.music.ui.screens.profile.ProfileFxOverlay
import com.zann.music.ui.screens.profile.VerifiedBadge
import com.zann.music.ui.screens.profile.bannerBrush

/**
 * Profil teman. Hanya bisa dibuka kalau sudah berteman (server memeriksa). Menampilkan centang biru, badge, efek nama,
 * efek profil, dan daftar temannya. Teman dari teman bisa dilihat, tapi profil mereka tetap terkunci sampai berteman.
 */
@Composable
fun FriendProfileScreen(username: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var state by remember(username) { mutableStateOf<FriendProfile?>(null) }
    var failed by remember(username) { mutableStateOf(false) }
    suspend fun load() { FriendsApi.profile(username)?.let { state = it; failed = false } ?: run { failed = true } }
    LaunchedEffect(username) { load() }
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    val p = state
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                val fx = ProfileFx.entries.firstOrNull { f -> f != ProfileFx.NONE && p != null && f.key == p.fx && f.grantKey in p.user.effects } ?: ProfileFx.NONE
                Box(Modifier.fillMaxWidth().height(200.dp).background(bannerBrush(p?.banner ?: 2))) { ProfileFxOverlay(fx, Modifier.fillMaxSize()) }
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    if (p == null) {
                        Text(if (failed) "Profil hanya bisa dilihat teman, atau server belum tersambung." else "Memuat…", color = muted)
                    } else {
                        val effect = NameEffect.fromKey(p.effect).takeIf { it != NameEffect.NONE && it.key in p.user.effects } ?: NameEffect.NONE
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EffectName("@" + p.user.username, effect, 28.sp, Modifier.weight(1f, fill = false))
                            if (p.user.verified) { Spacer(Modifier.width(8.dp)); VerifiedBadge(24.dp) }
                        }
                        if (p.user.official) Text("Akun resmi", color = Color(0xFF4DA3FF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                        val badges = (p.pinned.filter { it in p.user.badges }.ifEmpty { p.user.badges }).mapNotNull { BadgeKind.fromKey(it) }
                        if (badges.isNotEmpty()) Row(Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            badges.forEach { BadgeCircle(it, earned = true, size = 46.dp) }
                        }
                        if (p.bio.isNotBlank()) Text(p.bio, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp))
                        if (p.favorites.isNotEmpty()) {
                            Text("Lagu favorit", color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 20.dp, bottom = 6.dp))
                            p.favorites.forEach { f ->
                                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    coil.compose.AsyncImage(f.thumbnail, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.size(52.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)))
                                    Column(Modifier.padding(start = 12.dp)) {
                                        Text(f.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, maxLines = 1)
                                        Text(f.artist, color = muted, fontSize = 13.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                        Text("Berteman dengan (${p.friends.size})", color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 22.dp))
                    }
                }
            }
            if (p != null) {
                if (p.friends.isEmpty()) item { Text("Belum punya teman.", color = muted, modifier = Modifier.padding(horizontal = 20.dp)) }
                items(p.friends, key = { "pf_" + it.username }) { u ->
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        if (u.relation == "self") Text(u.username + " (kamu)", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                        else UserRow(u, scope, { load() }, onOpen)
                    }
                }
            }
            item { Spacer(Modifier.height(120.dp)) }
        }
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp)) { TextButton(onClick = onBack) { Text("‹ Kembali", color = Color.White) } }
    }
}
