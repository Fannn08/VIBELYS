package com.zann.music.ui.screens.friends

import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.border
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
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var state by remember(username) { mutableStateOf<FriendProfile?>(null) }
    var failed by remember(username) { mutableStateOf(false) }
    suspend fun load() { FriendsApi.profile(username)?.let { state = it; failed = false } ?: run { failed = true } }
    LaunchedEffect(username) { load() }
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    val card = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val bg = MaterialTheme.colorScheme.background
    val p = state
    val fx = ProfileFx.entries.firstOrNull { f -> f != ProfileFx.NONE && p != null && f.key == p.fx && f.grantKey in p.user.effects } ?: ProfileFx.NONE
    val ring = fxColors(fx)
    val spin = androidx.compose.animation.core.rememberInfiniteTransition(label = "ring").animateFloat(
        0f, 360f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(3600, easing = androidx.compose.animation.core.LinearEasing)),
        label = "spin",
    )
    Box(Modifier.fillMaxSize().background(bg)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 140.dp)) {
            // Sampul + avatar, sama seperti profil sendiri.
            item {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(230.dp).background(bannerBrush(p?.banner ?: 2)))
                    Box(Modifier.fillMaxWidth().height(230.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(0.55f to Color.Transparent, 1f to bg)))
                    Box(
                        Modifier.align(Alignment.BottomStart).padding(start = 20.dp).offset(y = 52.dp).size(104.dp)
                            .let { m ->
                                if (ring.isEmpty()) m else m.drawBehind {
                                    rotate(spin.value) {
                                        drawCircle(androidx.compose.ui.graphics.Brush.sweepGradient(ring + ring.first()), radius = this.size.minDimension / 2f)
                                    }
                                }
                            }
                            .clip(androidx.compose.foundation.shape.CircleShape).background(if (ring.isEmpty()) bg else Color.Transparent)
                            .padding(4.dp).clip(androidx.compose.foundation.shape.CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text((p?.user?.username ?: username).take(1).uppercase(), color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.Bold)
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
                            if (n > 0) { Spacer(Modifier.width(8.dp)); com.zann.music.ui.screens.profile.VerifiedBadges(n, 24.dp) }
                        }
                        com.zann.music.ui.screens.profile.TagChips(p.user.tags, Modifier.padding(top = 8.dp))
                        if (p.user.official) {
                            Text(
                                "Akun resmi", color = Color(0xFF4DA3FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                                    .border(1.dp, Color(0xFF4DA3FF).copy(alpha = 0.6f), androidx.compose.foundation.shape.RoundedCornerShape(50))
                                    .background(Color(0xFF4DA3FF).copy(alpha = 0.10f)).padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                        if (p.bio.isNotBlank()) Text(p.bio, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp))
                        val badges = (p.pinned.filter { it in p.user.badges }.ifEmpty { p.user.badges }).mapNotNull { BadgeKind.fromKey(it) }
                        if (badges.isNotEmpty()) Row(Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            badges.forEach { BadgeCircle(it, earned = true, size = 46.dp) }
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
                item {
                    Text(
                        "BERTEMAN DENGAN (${p.friends.size})", color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp),
                    )
                }
                if (p.friends.isEmpty()) item { Text("Belum punya teman.", color = muted, modifier = Modifier.padding(horizontal = 20.dp)) }
                items(p.friends, key = { "pf_" + it.username }) { u ->
                    Box(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                        if (u.relation == "self") Text(u.username + " (kamu)", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                        else UserRow(u, scope, { load() }, onOpen)
                    }
                }
            }
        }
        // Efek profil menutupi seluruh halaman, seperti Discord.
        ProfileFxOverlay(fx, Modifier.fillMaxSize())
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp)) { TextButton(onClick = onBack) { Text("‹ Kembali", color = Color.White) } }
    }
}
