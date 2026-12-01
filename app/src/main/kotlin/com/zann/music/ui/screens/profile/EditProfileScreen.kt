package com.zann.music.ui.screens.profile

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zann.music.R
import com.zann.music.data.profile.BadgeKind
import com.zann.music.data.profile.FavSong
import com.zann.music.data.profile.NameEffect
import com.zann.music.data.profile.ProfileExtras
import com.zann.music.data.profile.ProfileStore
import com.zann.music.data.stats.ListeningStats
import com.zann.music.data.stats.topSongs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun EditProfileScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val data by ProfileExtras.data.collectAsState()
    val snapshot by ListeningStats.snapshot.collectAsState()
    val profiles by ProfileStore.profiles.collectAsState()
    val activeId by ProfileStore.activeId.collectAsState()
    val username = profiles.firstOrNull { it.id == activeId }?.username ?: "—"
    val earned = remember(data, snapshot) { earnedBadges(data, snapshot) }
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    val card = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val line = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val savedText = stringResource(R.string.edit_saved)
    val failedText = stringResource(R.string.edit_save_failed)
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()

    var bio by remember { mutableStateOf(data.bio) }
    var addSong by remember { mutableStateOf(false) }

    // Bio disimpan otomatis sebentar setelah berhenti mengetik, dan sekali lagi saat layar ditutup.
    LaunchedEffect(bio) {
        delay(600)
        ProfileExtras.setBio(bio)
    }
    val latestBio by rememberUpdatedState(bio)
    DisposableEffect(Unit) { onDispose { ProfileExtras.setBio(latestBio) } }

    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch { toast(if (ProfileExtras.importAvatar(context, uri)) savedText else failedText) }
    }
    val pickBanner = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch { toast(if (ProfileExtras.importBanner(context, uri)) savedText else failedText) }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 140.dp)) {
            item(key = "bar") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircleButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.stats_back), tint = Color.White) }
                    Text(stringResource(R.string.profile_edit), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp))
                }
            }
            item(key = "head") {
                Box(Modifier.fillMaxWidth().height(194.dp)) {
                    ProfileHeader(data, username, 150.dp)
                    Row(
                        Modifier.align(Alignment.TopEnd).padding(16.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.5f))
                            .clickable { pickBanner.launch("image/*") }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Edit, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.edit_cover), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Box(Modifier.align(Alignment.BottomStart).padding(start = 20.dp)) {
                        ProfileAvatar(data, username, 96.dp, fx = data.activeFx)
                        Box(
                            Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(Color.White).clickable { pickAvatar.launch("image/*") },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Edit, stringResource(R.string.edit_avatar), tint = Color.Black, modifier = Modifier.size(16.dp)) }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            item(key = "priv_label") { Label("Privasi", muted) }
            item(key = "priv_pub") {
                PrivacyRow(
                    "Profil terlihat orang lain",
                    "Kalau dimatikan, teman hanya melihat nama. Sampul, bio, favorit, dan foto disembunyikan.",
                    data.publicProfile, card, line,
                ) { ProfileExtras.setPublicProfile(it) }
            }
            item(key = "priv_listen") {
                PrivacyRow(
                    "Tampilkan lagu yang diputar",
                    "Teman bisa melihat lagu yang sedang kamu dengarkan. Kamu tetap melihat kartumu sendiri.",
                    data.showListening, card, line,
                ) { on ->
                    ProfileExtras.setShowListening(on)
                    if (!on) com.zann.music.data.profile.ListeningPresence.clearRemote()
                }
            }

            item(key = "bg_label") { Label(stringResource(R.string.edit_bg), muted) }
            item(key = "bg") {
                LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(ProfileExtras.PRESET_COUNT) { i ->
                        val selected = !data.hasBanner && data.bannerPreset == i
                        Box(
                            Modifier.size(width = 64.dp, height = 56.dp).clip(RoundedCornerShape(14.dp)).background(bannerBrush(i))
                                .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else line, RoundedCornerShape(14.dp))
                                .clickable { ProfileExtras.setBannerPreset(i) },
                        )
                    }
                }
            }

            item(key = "bio_label") { Label(stringResource(R.string.edit_bio), muted) }
            item(key = "bio") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    OutlinedTextField(
                        value = bio, onValueChange = { bio = it.take(ProfileExtras.MAX_BIO) },
                        placeholder = { Text(stringResource(R.string.edit_bio_hint), color = muted) },
                        modifier = Modifier.fillMaxWidth().height(116.dp), shape = RoundedCornerShape(20.dp),
                    )
                    Text("${bio.length}/${ProfileExtras.MAX_BIO}", color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }

            item(key = "fav_label") { Label(stringResource(R.string.edit_favs), muted) }
            item(key = "fav_hint") { Hint(stringResource(R.string.edit_favs_hint), muted) }
            items(data.favorites, key = { "fav_${it.id}" }) { s ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(s.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(card))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist, color = muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).clickable { ProfileExtras.setFavorites(data.favorites.filterNot { it.id == s.id }) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Close, null, tint = muted) }
                }
            }
            if (data.favorites.size < ProfileExtras.MAX_FAVORITES) item(key = "fav_add") {
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 10.dp).clip(RoundedCornerShape(50)).border(1.dp, line, RoundedCornerShape(50))
                        .clickable { addSong = true }.padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.edit_add_song), fontWeight = FontWeight.SemiBold)
                }
            }

            item(key = "badge_label") { Label(stringResource(R.string.edit_badges), muted) }
            item(key = "badge_hint") { Hint(stringResource(R.string.edit_badges_hint, data.pinned.count { BadgeKind.fromKey(it) in earned }, ProfileExtras.MAX_PINNED), muted) }
            item(key = "badges") {
                LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(BadgeKind.entries.toList()) { kind ->
                        val has = kind in earned
                        val pinned = kind.key in data.pinned
                        Column(
                            Modifier.width(82.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled = has) {
                                val next = if (pinned) data.pinned - kind.key else data.pinned + kind.key
                                ProfileExtras.setPinned(next.filter { BadgeKind.fromKey(it) in earned })
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BadgeCircle(kind, earned = has, size = 62.dp, selected = pinned)
                            Text(
                                badgeLabel(kind), color = if (has) MaterialTheme.colorScheme.onSurface else muted, fontSize = 11.sp,
                                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }

            item(key = "fx_label") { Label(stringResource(R.string.edit_effects), muted) }
            item(key = "fx_hint") { Hint(stringResource(R.string.edit_effects_hint), muted) }
            items(NameEffect.entries.toList(), key = { "fx_${it.key}" }) { fx ->
                val unlocked = fx == NameEffect.NONE || fx.key in data.grantedEffects
                val selected = data.effect == fx
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card)
                        .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else line, RoundedCornerShape(18.dp))
                        .clickable(enabled = unlocked) { ProfileExtras.setEffect(fx) }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        EffectName("@$username", fx, 20.sp)
                        Text(effectLabel(fx), color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    if (!unlocked) Icon(Icons.Filled.Lock, stringResource(R.string.edit_locked), tint = muted, modifier = Modifier.size(18.dp))
                }
            }

            item(key = "pfx_label") { Label("Efek profil", muted) }
            item(key = "pfx_hint") { Hint("Dekorasi bergerak di sekeliling foto profil: partikel mengorbit dan memancar, lalu mengalir ke seluruh halaman profil dan beranda.", muted) }
            items(com.zann.music.data.profile.ProfileFx.entries.toList(), key = { "pfx_${it.key}" }) { f ->
                val unlocked = f == com.zann.music.data.profile.ProfileFx.NONE || f.grantKey in data.grantedEffects
                val selected = data.fx == f
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card)
                        .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else line, RoundedCornerShape(18.dp))
                        .clickable(enabled = unlocked) { ProfileExtras.setFx(f) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Pratinjau hidup: foto kecil dengan dekorasi efek yang bergerak.
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        com.zann.music.ui.components.AvatarFx(f, 36.dp) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(f.label, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    if (!unlocked) Icon(Icons.Filled.Lock, stringResource(R.string.edit_locked), tint = muted, modifier = Modifier.size(18.dp))
                }
            }

            item(key = "frm_label") { Label("Bingkai eksklusif", muted) }
            item(key = "frm_hint") { Hint("Bingkai dan dekorasi bergerak di foto profil. Tampil di halaman profil dan di tombol profil beranda (kanan atas), dan memutar animasi layar penuh saat profilmu dibuka. Hanya bisa dipakai kalau sudah diberikan admin.", muted) }
            items(com.zann.music.data.profile.AvatarFrame.entries.toList(), key = { "frm_${it.key}" }) { f ->
                val unlocked = f == com.zann.music.data.profile.AvatarFrame.NONE || f.grantKey in data.grantedEffects
                val selected = data.frame == f
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card)
                        .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else line, RoundedCornerShape(18.dp))
                        .clickable(enabled = unlocked) { ProfileExtras.setFrame(f) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Pratinjau: foto kecil di dalam bingkai.
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        com.zann.music.ui.components.FramedAvatar(f, 56.dp) {
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.label, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                        if (f.exclusive) Text("Eksklusif", color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    if (!unlocked) Icon(Icons.Filled.Lock, stringResource(R.string.edit_locked), tint = muted, modifier = Modifier.size(18.dp))
                }
            }

            item(key = "cvr_label") { Label("Sampul eksklusif", muted) }
            item(key = "cvr_hint") { Hint("Sampul beranimasi yang menggantikan foto sampul: gagak bayangan hitam putih atau bingkai Sakura Mekar yang bergoyang dengan kelopak berjatuhan. Hanya bisa dipakai kalau sudah diberikan admin.", muted) }
            items(com.zann.music.data.profile.ProfileCover.entries.toList(), key = { "cvr_${it.key}" }) { cv ->
                val unlocked = cv == com.zann.music.data.profile.ProfileCover.NONE || cv.grantKey in data.grantedEffects
                val selected = data.cover == cv
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card)
                        .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else line, RoundedCornerShape(18.dp))
                        .clickable(enabled = unlocked) { ProfileExtras.setCover(cv) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(88.dp).height(52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B1B26))) {
                        if (cv != com.zann.music.data.profile.ProfileCover.NONE) com.zann.music.ui.components.ExclusiveCover(cv, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(cv.label, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                        if (cv != com.zann.music.data.profile.ProfileCover.NONE) Text("Eksklusif", color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    if (!unlocked) Icon(Icons.Filled.Lock, stringResource(R.string.edit_locked), tint = muted, modifier = Modifier.size(18.dp))
                }
            }

            item(key = "cfx_label") { Label("Efek sampul", muted) }
            item(key = "cfx_hint") { Hint("Animasi di atas foto sampul. Nama dan gayanya berbeda dari efek profil, jadi bisa dipadukan.", muted) }
            items(com.zann.music.data.profile.ProfileFx.entries.toList(), key = { "cfx_${it.key}" }) { f ->
                val unlocked = f == com.zann.music.data.profile.ProfileFx.NONE || f.grantKey in data.grantedEffects
                val selected = data.cfx == f
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card)
                        .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else line, RoundedCornerShape(18.dp))
                        .clickable(enabled = unlocked) { ProfileExtras.setCfx(f) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Pratinjau hidup: kotak sampul mini dengan partikel bergerak.
                    Box(Modifier.width(88.dp).height(52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B1B26))) {
                        com.zann.music.ui.screens.profile.ProfileFxOverlay(f, Modifier.matchParentSize(), strength = 1f)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(f.coverLabel, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    if (!unlocked) Icon(Icons.Filled.Lock, stringResource(R.string.edit_locked), tint = muted, modifier = Modifier.size(18.dp))
                }
            }

            item(key = "recovery_email") { RecoveryEmailCard() }

            item(key = "ver_label") { Label(stringResource(R.string.edit_verified), muted) }
            item(key = "ver") {
                Column(
                    Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(card)
                        .border(1.dp, line, RoundedCornerShape(20.dp)).padding(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.edit_verified_title), fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f, fill = false))
                        if (data.verified) {
                            Spacer(Modifier.width(8.dp))
                            VerifiedBadge(20.dp)
                        }
                    }
                    Text(stringResource(R.string.edit_verified_desc), color = muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }

    if (addSong) {
        val candidates = remember(snapshot, data.favorites) {
            val have = data.favorites.map { it.id }.toSet()
            snapshot.topSongs(null, 60).filter { it.id !in have }
        }
        AlertDialog(
            onDismissRequest = { addSong = false },
            title = { Text(stringResource(R.string.edit_add_song)) },
            text = {
                if (candidates.isEmpty()) {
                    Text(stringResource(R.string.edit_add_song_empty), color = muted)
                } else {
                    LazyColumn(Modifier.fillMaxWidth().height(360.dp)) {
                        items(candidates, key = { it.id }) { s ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    ProfileExtras.setFavorites(data.favorites + FavSong(s.id, s.title, s.artist, s.thumbnail))
                                    addSong = false
                                    toast(savedText)
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(s.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(card))
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(s.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(s.artist, color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { addSong = false }) { Text(stringResource(R.string.profile_close)) } },
        )
    }
}

@Composable
private fun Label(text: String, muted: Color) {
    Text(text, color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, modifier = Modifier.padding(start = 20.dp, top = 28.dp, bottom = 10.dp))
}

@Composable
private fun Hint(text: String, muted: Color) {
    Text(text, color = muted, fontSize = 13.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp))
}

@Composable
private fun PrivacyRow(
    title: String, hint: String, checked: Boolean, card: Color, line: Color,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card)
            .border(1.dp, line, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
            Text(hint, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange)
    }
}
