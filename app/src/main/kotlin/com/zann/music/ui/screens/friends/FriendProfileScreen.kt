package com.zann.music.ui.screens.friends

import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawBehind
import com.zann.music.ui.screens.profile.fxColors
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
 * Profil pengguna. Bisa dibuka siapa saja lewat pencarian username (tidak perlu berteman). Menampilkan centang biru,
 * badge, efek nama, efek profil, bio, lagu favorit, dan daftar temannya.
 */
@Composable
fun FriendProfileScreen(username: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    com.zann.music.ui.screens.profile.SecureScreen()
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var state by remember(username) { mutableStateOf<FriendProfile?>(null) }
    var failed by remember(username) { mutableStateOf(false) }
    var showFriends by remember(username) { mutableStateOf(false) }
    var renaming by remember(username) { mutableStateOf(false) }
    var flameDialog by remember(username) { mutableStateOf(false) }
    val selfProfile by com.zann.music.data.profile.ProfileExtras.data.collectAsState()
    val ownerMode = selfProfile.owner
    if (renaming) com.zann.music.ui.components.RenameContactDialog(username, onDismiss = { renaming = false })
    if (showFriends) { FriendListScreen(username, onBack = { showFriends = false }, onOpen = onOpen); return }
    suspend fun load() { FriendsApi.profile(username)?.let { state = it; failed = false } ?: run { failed = true } }
    LaunchedEffect(username) { load() }
    if (flameDialog) com.zann.music.ui.components.OwnerFlameDialog(
        username = username, current = state?.user?.flame,
        onDismiss = { flameDialog = false },
        onSaved = { scope.launch { load() } },
    )
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    val card = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val bg = MaterialTheme.colorScheme.background
    val p = state
    val fx = ProfileFx.entries.firstOrNull { f -> f != ProfileFx.NONE && p != null && f.key == p.fx && f.grantKey in p.user.effects } ?: ProfileFx.NONE
    // Satu animasi untuk semuanya (sampul, avatar, seluruh halaman); kunci cfx lama tidak dipakai lagi.
    val cfx = fx
    val frame = com.zann.music.data.profile.AvatarFrame.entries.firstOrNull { f -> f != com.zann.music.data.profile.AvatarFrame.NONE && p != null && f.key == p.frm && f.grantKey in p.user.effects }
        ?: com.zann.music.data.profile.AvatarFrame.NONE
    val cover = com.zann.music.data.profile.ProfileCover.entries.firstOrNull { c -> c != com.zann.music.data.profile.ProfileCover.NONE && p != null && c.key == p.cvr && c.grantKey in p.user.effects }
        ?: com.zann.music.data.profile.ProfileCover.NONE
    val ring = fxColors(fx)
    Box(Modifier.fillMaxSize().background(bg)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 40.dp + com.zann.music.ui.components.LocalBottomBarInset.current)) {
            if (p?.hidden == true) item(key = "private") {
                Text("Profil ini privat. Pemiliknya menyembunyikan detail profilnya.", color = muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
            }
            // Sampul + avatar, sama seperti profil sendiri.
            item {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(230.dp).background(bannerBrush(p?.banner ?: 2)))
                    // Sampul foto kustom (kalau ada) tampil di atas preset, supaya terlihat oleh semua orang.
                    val bannerImg = if (p != null && p.bannerVer > 0L) {
                        com.zann.music.data.friends.FriendsApi.bannerUrl(p.user.username, p.bannerVer)
                    } else null
                    if (bannerImg != null) {
                        coil.compose.AsyncImage(
                            model = bannerImg, contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(230.dp),
                        )
                    }
                    // Video sampul: bergerak otomatis juga di akun orang lain (foto di atas jadi poster saat video dimuat).
                    val bannerVid = if (p != null && p.bannerVideoVer > 0L) {
                        com.zann.music.data.friends.FriendsApi.bannerVideoUrl(p.user.username, p.bannerVideoVer)
                    } else null
                    if (bannerVid != null && p != null) {
                        com.zann.music.ui.components.RemoteVideoBanner(
                            bannerVid, p.user.username, p.bannerVideoVer,
                            Modifier.fillMaxWidth().height(230.dp),
                        )
                    }
                    // Sampul eksklusif beranimasi menggantikan sampul biasa, terlihat oleh semua orang.
                    if (cover != com.zann.music.data.profile.ProfileCover.NONE) {
                        com.zann.music.ui.components.ExclusiveCover(cover, Modifier.fillMaxWidth().height(230.dp), overPhoto = true)
                    }
                    // Efek sampul: animasi di atas foto sampul saja (terpisah dari efek profil).
                    com.zann.music.ui.components.CoverEdgeFx(cfx, Modifier.matchParentSize())
                    Box(Modifier.fillMaxWidth().height(230.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(0.55f to Color.Transparent, 1f to bg)))
                    // Cincin animasi efek profil memancar dari foto, sama seperti profil sendiri.
                    com.zann.music.ui.components.AvatarFx(
                        fx, 104.dp,
                        Modifier.align(Alignment.BottomStart).padding(start = 20.dp).offset(y = 52.dp),
                    ) {
                        val framed = frame != com.zann.music.data.profile.AvatarFrame.NONE
                        val inset = if (framed) com.zann.music.ui.components.avatarFrameInset(frame, 104.dp) else 4.dp
                        Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.size(104.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape).background(if (ring.isEmpty() && !framed) bg else Color.Transparent)
                                    .padding(inset).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                UserAvatar(p?.user?.username ?: username, p?.user?.av ?: 0L, 104.dp - inset * 2, zoomable = true)
                            }
                            com.zann.music.ui.components.AvatarFrameRing(frame, Modifier.size(104.dp))
                        }
                    }
                }
                Spacer(Modifier.height(62.dp))
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    if (p == null) {
                        Text(if (failed) "Profil tidak bisa dimuat. Pastikan internet aktif dan sudah masuk akun." else "Memuat…", color = muted)
                    } else {
                        val effect = NameEffect.fromKey(p.effect).takeIf { it != NameEffect.NONE && it.key in p.user.effects } ?: NameEffect.NONE
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EffectName("@" + p.user.username, effect, 28.sp, Modifier.weight(1f, fill = false))
                            val n = com.zann.music.ui.screens.profile.checkCount(p.user.verified, p.user.checks)
                            if (n > 0) { Spacer(Modifier.width(8.dp)); com.zann.music.ui.screens.profile.VerifiedBadges(n, 24.dp, com.zann.music.ui.screens.profile.checkColorOf(p.user.checkColor)) }
                            Spacer(Modifier.width(10.dp))
                            // Daftar teman tepat di samping nama; ketuk untuk melihat semuanya.
                            Row(
                                Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(card)
                                    .clickable { showFriends = true }.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${p.friends.size}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(" teman ›", color = muted, fontSize = 13.sp)
                            }
                        }
                        com.zann.music.ui.screens.profile.TagChips(p.user.tags, Modifier.padding(top = 8.dp))
                        // Nama kontak lokal: hanya terlihat olehmu di HP ini, tidak mengubah nama asli akunnya.
                        val nick = com.zann.music.data.contacts.rememberContactName(p.user.username)
                        Row(
                            Modifier.padding(top = 8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(card)
                                .clickable { renaming = true }.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (nick != p.user.username) "Disimpan sebagai $nick  ·  Ganti" else "Ganti nama kontak",
                                color = muted, fontSize = 13.sp,
                            )
                        }
                        val meta = listOfNotNull(
                            p.listenerNo?.let { "Pendengar #$it" },
                            p.created.takeIf { it.length >= 10 }?.let { "Bergabung ${it.take(10)}" },
                        ).joinToString("  ·  ")
                        if (meta.isNotBlank()) Text(meta, color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                        if (p.bio.isNotBlank()) Text(p.bio, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp))
                        val badges = (p.pinned.filter { it in p.user.badges }.ifEmpty { p.user.badges }).mapNotNull { BadgeKind.fromKey(it) }
                        if (badges.isNotEmpty()) Row(Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            badges.forEach { BadgeCircle(it, earned = true, size = 46.dp) }
                        }
                        p.stats?.let { st ->
                            Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FriendStatTile(Modifier.weight(1f), listenTime(st.timeMs), "Waktu dengar", card, muted)
                                FriendStatTile(Modifier.weight(1f), st.songs.toString(), "Lagu diputar", card, muted)
                                FriendStatTile(Modifier.weight(1f), "${st.streak} hari", "Streak (terbaik ${st.best})", card, muted)
                            }
                        }
                        // API Streak pemberian owner: api hidup di profil, terlihat oleh semua orang.
                        p.user.flame?.let { fl ->
                            com.zann.music.ui.components.ApiStreakCard(fl, Modifier.padding(top = 14.dp).fillMaxWidth())
                        }
                        if (ownerMode) {
                            Text(
                                if (p.user.flame != null) "Ubah API Streak (owner)" else "Beri API Streak (owner)",
                                color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 8.dp).clickable { flameDialog = true }.padding(vertical = 6.dp),
                            )
                        }
                        // Lagu yang sedang didengarkan teman: di sini (di atas favorit), sama seperti di profil sendiri.
                        p.listening?.let { lis ->
                            com.zann.music.ui.components.ListeningCard(
                                lis.title, lis.artist, lis.artwork, lis.playing,
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                compact = true,
                            )
                        }
                        Text(
                            "LAGU FAVORIT", color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(top = 24.dp, bottom = 10.dp),
                        )
                        if (p.favorites.isEmpty()) Text("Belum ada lagu favorit.", color = muted, fontSize = 14.sp)
                    }
                }
            }
            if (p != null) {
                items(p.favorites, key = { "fav_" + it.id }) { f ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        coil.compose.AsyncImage(
                            f.thumbnail, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.size(58.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(card),
                        )
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(f.title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                            Text(f.artist, color = muted, fontSize = 14.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        // Efek profil teman juga memenuhi seluruh halaman, sama seperti profil sendiri.
        com.zann.music.ui.components.FxField(fx, Modifier.fillMaxSize(), strength = 0.85f)
        // Animasi layar penuh dari bingkai/sampul eksklusif teman: diputar sekali saat profilnya dibuka.
        com.zann.music.ui.components.ProfileOpenFx(
            frame,
            Modifier.fillMaxSize(),
        )
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp)) { TextButton(onClick = onBack) { Text("‹ Kembali", color = Color.White) } }
    }
}

private fun listenTime(ms: Long): String {
    val h = ms / 3_600_000L
    val m = (ms / 60_000L) % 60L
    return if (h > 0) "${h}j ${m}m" else "${m}m"
}

@Composable
private fun FriendStatTile(modifier: Modifier, value: String, label: String, card: Color, muted: Color) {
    Column(modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(card).padding(horizontal = 14.dp, vertical = 14.dp)) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(label, color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp), maxLines = 1)
    }
}
