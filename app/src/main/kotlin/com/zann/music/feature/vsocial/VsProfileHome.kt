package com.zann.music.feature.vsocial

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.zann.engine.model.ArtistRef
import com.zann.engine.model.Thumbnail
import com.zann.engine.model.Track
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.feature.library.PlayerOps
import com.zann.music.feature.social.SocialIdentity
import com.zann.music.feature.you.Days
import com.zann.music.data.profile.FlameGrant
import com.zann.music.feature.you.FlameTiers
import com.zann.music.feature.you.Flames
import com.zann.music.feature.you.SpecFlame
import com.zann.music.feature.you.Streak
import com.zann.music.feature.you.UnlitTier
import com.zann.music.feature.you.tierOf
import com.zann.music.ui.components.AuraGlow
import com.zann.music.ui.components.EffectName
import com.zann.music.ui.components.FrameWash
import com.zann.music.ui.components.FxField
import com.zann.music.ui.components.ProfileOpenFx
import com.zann.music.ui.components.RemoteVideoBanner
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.nav.Route
import com.zann.music.ui.theme.LocalPalette
import com.zann.music.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Angka dari data di HP sendiri (profil sendiri), seperti 2.1.19. */
private data class LocalFigures(val timeMs: Long, val songs: Int, val monthMs: Long, val days: Set<Long>, val today: Long)

private val Presets = listOf(
    listOf(Color(0xFF0F4C5C), Color(0xFF3A2E83)), listOf(Color(0xFF6A1B9A), Color(0xFFFF7043)),
    listOf(Color(0xFF05020F), Color(0xFF2A0F3D)), listOf(Color(0xFF14204A), Color(0xFF5B2A86)),
    listOf(Color(0xFF020617), Color(0xFF0B1B4B)), listOf(Color(0xFF134E4A), Color(0xFF65A30D)),
    listOf(Color(0xFF831843), Color(0xFFF472B6)), listOf(Color(0xFF111111), Color(0xFF4B4B52)),
)

/**
 * Profil bergaya VIBELYS 2.1.19: sampul dengan efek tepi, aura dan foto di kiri, nama, tag, badge, tombol Edit profil,
 * ubin statistik, kartu api streak (api 3.0.0), lagu favorit, dan partikel efek yang memenuhi seluruh halaman.
 * Mengubah foto, sampul, bio, dan hiasan ada di VsProfileEdit.
 */
object VsProfileHome {
    const val ID = "vibelys_profile"

    @Composable
    fun Content(scope: ScreenScope) {
        val p = LocalPalette.current
        val context = LocalContext.current
        val tasks = rememberCoroutineScope()
        val identity by SocialIdentity.state.collectAsState()
        val me = identity?.username
        var picked by remember { mutableStateOf(scope.args["user"]) }
        // profil sendiri langsung tampil dari salinan di HP; yang tidak cocok dengan nama yang dibuka disaring di bawah
        var profile by remember { mutableStateOf(VsMeCache.read(context)) }
        var failed by remember { mutableStateOf(false) }
        var tick by remember { mutableStateOf(0) }
        var figures by remember { mutableStateOf<LocalFigures?>(null) }
        var viewing by remember { mutableStateOf<String?>(null) }
        var owner by remember { mutableStateOf(false) }
        var flameDialog by remember { mutableStateOf(false) }
        // angka dengar di HP hanya milik satu akun (VsStatsScope); akun lain melihat angka dari server saja
        var ownsDevice by remember { mutableStateOf(false) }
        val shown = picked ?: me
        val own = me != null && shown.equals(me, ignoreCase = true)
        val streak by Streak.state.collectAsState()

        LaunchedEffect(Unit) {
            SocialIdentity.current(context.applicationContext)
            Streak.start(scope.graph)
        }
        LaunchedEffect(own) { owner = !own && VsApi.isOwner(context) }
        LaunchedEffect(own, me) {
            ownsDevice = !own || withContext(Dispatchers.IO) { VsStatsScope.owns(context, me) }
        }
        LaunchedEffect(shown, tick) {
            val u = shown ?: return@LaunchedEffect
            val r = VsApi.profile(context, u)
            if (r != null) { profile = r; failed = false } else failed = true
        }
        LaunchedEffect(own, ownsDevice) {
            if (!own || !ownsDevice) { figures = null; return@LaunchedEffect }
            figures = withContext(Dispatchers.IO) {
                runCatching {
                    val dao = scope.graph.db.ytYou()
                    val now = System.currentTimeMillis()
                    val offset = Days.offset(now)
                    val month = LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    LocalFigures(dao.playedMsSince(0L), dao.playCount().first(), dao.playedMsSince(month), dao.playDaysNow(offset).toHashSet(), Days.dayOf(now, offset))
                }.getOrNull()
            }
        }

        val pr = profile?.takeIf { it.user.username.equals(shown, ignoreCase = true) }
        Box(Modifier.fillMaxSize().background(p.background)) {
            if (pr == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(if (failed) R.string.vs_offline else R.string.vs_loading), color = p.muted, fontSize = 14.sp)
                }
            } else {
                val u = pr.user
                val onDevice = own && ownsDevice
                val local = figures.takeIf { onDevice }
                // API Streak pemberian owner DITAMBAHKAN ke streak asli (3 + 40 = 43), bukan kartu terpisah
                val grant = u.flame
                val bonus = grant?.value ?: 0
                val baseStreak = if (onDevice) streak?.count ?: 0 else pr.stats?.streak ?: 0
                val current = baseStreak + bonus
                val baseBest = if (onDevice) streak?.longest ?: 0 else pr.stats?.best ?: 0
                val best = maxOf(baseBest + bonus, current)
                val tier = when {
                    grant != null && bonus > 0 -> flameTierOf(FlameGrant(current, grant.style, grant.label))
                    onDevice -> streak?.let { tierOf(it) } ?: UnlitTier
                    current > 0 -> FlameTiers[Flames.levelOf(current)]
                    else -> UnlitTier
                }
                val litReal = if (onDevice) streak?.lit == true else baseStreak > 0
                val lit = litReal || bonus > 0
                val timeMs = local?.timeMs ?: pr.stats?.timeMs
                val songs = local?.songs ?: pr.stats?.songs
                val monthMs = local?.monthMs ?: pr.stats?.monthMs

                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = scope.bottomPadding.calculateBottomPadding() + 40.dp)) {
                    item(key = "head") {
                        Box(Modifier.fillMaxWidth().height(260.dp)) {
                            val banner = VsApi.bannerUrl(u.username, pr.bannerVer)
                            Box(Modifier.fillMaxWidth().height(230.dp)) {
                                Box(Modifier.fillMaxSize().background(Brush.linearGradient(Presets[pr.bannerPreset.coerceIn(0, Presets.lastIndex)])))
                                if (banner != null) AsyncImage(banner, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                // sampul video: bergerak otomatis (juga di akun orang lain); fotonya jadi poster selama video dimuat
                                val bannerVideo = VsApi.bannerVideoUrl(u.username, pr.bannerVideoVer)
                                if (bannerVideo != null && (own || !pr.hidden)) RemoteVideoBanner(bannerVideo, u.username, pr.bannerVideoVer, Modifier.fillMaxSize())
                                FrameWash(u.frame, u.cover, Modifier.fillMaxSize())
                                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to p.background)))
                                VsCoverEdgeFx(pr.coverFx, Modifier.fillMaxSize())
                            }
                            AuraGlow(u.fx, Modifier.align(Alignment.TopStart).offset(x = (-58).dp, y = 100.dp).size(260.dp))
                            Box(
                                Modifier.align(Alignment.TopStart).padding(start = 20.dp).offset(y = 208.dp)
                                    .clickable { viewing = VsApi.avatarUrl(u.username, u.av) },
                            ) { VsAvatar(u, 104.dp) }
                        }
                        Spacer(Modifier.height(62.dp))
                    }
                    item(key = "name") {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                EffectName("@" + u.username, u.effect, 28.sp, Modifier.weight(1f, fill = false))
                                if (u.verified || u.official || u.checks > 0) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.Filled.Verified, null, tint = checkColor(u.checkColor), modifier = Modifier.size(24.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Row(
                                    Modifier.clip(RoundedCornerShape(50)).background(p.text.copy(alpha = 0.06f))
                                        .clickable(enabled = own) { scope.open(Route.Feature(VsScreen.ID)) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(pr.friends.size.toString(), color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(stringResource(R.string.vsp_friends_pill), color = p.muted, fontSize = 13.sp)
                                }
                            }
                            VsTagChips(u.tags, Modifier.padding(top = 8.dp))
                            val listener = pr.listenerNo?.let { stringResource(R.string.vs_listener_no, it) }
                            val joined = joinedDate(pr.created)?.let { stringResource(R.string.vsp_joined, it) }
                            val meta = listOfNotNull(listener, joined).joinToString("  ·  ")
                            if (meta.isNotBlank()) Text(meta, color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                            if (pr.hidden && !own) Text(stringResource(R.string.vs_private_profile), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                            if (!pr.hidden && pr.bio.isNotBlank()) Text(pr.bio, color = p.text, fontSize = 16.sp, modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                    val earned = earnedBadges(pr, best, timeMs ?: 0L, songs ?: 0)
                    val badges = pr.pinned?.mapNotNull { BadgeKind.fromKey(it) }?.filter { it in earned } ?: earned.take(4)
                    if (badges.isNotEmpty() && (own || !pr.hidden)) item(key = "badges") {
                        Row(Modifier.padding(start = 20.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            badges.forEach { BadgeCircle(it, earned = true, size = 46.dp) }
                        }
                    }
                    item(key = "action") {
                        Box(
                            Modifier.padding(horizontal = 20.dp, vertical = 20.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(50))
                                .border(1.dp, p.text.copy(alpha = 0.10f), RoundedCornerShape(50))
                                .clickable {
                                    when {
                                        own -> scope.open(Route.Feature(VsProfileEdit.ID))
                                        u.relation == "friends" -> scope.open(Route.Feature(VsScreen.ID, mapOf("peer" to u.username)))
                                        else -> tasks.launch {
                                            when (u.relation) {
                                                "sent" -> VsApi.remove(context, u.username)
                                                "incoming" -> VsApi.respond(context, u.username, true)
                                                else -> VsApi.add(context, u.username)
                                            }
                                            tick++
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (own) {
                                    Icon(Icons.Filled.Edit, null, tint = p.text, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(10.dp))
                                }
                                val label = when {
                                    own -> R.string.vs_edit_profile
                                    u.relation == "friends" -> R.string.vs_chat
                                    u.relation == "sent" -> R.string.vs_cancel
                                    u.relation == "incoming" -> R.string.vs_accept
                                    else -> R.string.vs_add
                                }
                                Text(stringResource(label), color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            }
                        }
                    }
                    if (own || !pr.hidden) {
                        if (timeMs != null && songs != null) item(key = "stats") {
                            Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                StatTile(Modifier.weight(1f), listenTime(timeMs), stringResource(R.string.vs_stat_time), p)
                                StatTile(Modifier.weight(1f), songs.toString(), stringResource(R.string.vs_stat_songs), p)
                                StatTile(Modifier.weight(1f), listenTime(monthMs ?: 0L), stringResource(R.string.vsp_this_month), p)
                            }
                        }
                        if (onDevice || pr.stats != null || grant != null) item(key = "streak") {
                            val tint = if (lit) tier.accent else p.muted
                            Column(
                                Modifier.padding(horizontal = 20.dp, vertical = 16.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
                                    .background(p.text.copy(alpha = 0.06f)).border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
                                    .clickable(enabled = onDevice) { scope.open(Route.Feature(com.zann.music.ui.screens.common.YtScreens.STATS)) }
                                    .padding(18.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SpecFlame(tier, lit, Modifier.size(68.dp, 80.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.Bottom) {
                                            Text(current.toString(), fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = tint)
                                            Text(stringResource(R.string.vsp_days_row), color = p.muted, fontSize = 17.sp, modifier = Modifier.padding(start = 10.dp, bottom = 8.dp))
                                        }
                                        if (onDevice) Text(stringResource(if (litReal) R.string.vsp_streak_alive else R.string.vsp_streak_todo), color = p.muted, fontSize = 13.sp)
                                        grant?.label?.takeIf { it.isNotBlank() }?.let { tag ->
                                            Text(tag.uppercase(), color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                        }
                                    }
                                    if (onDevice) Text("›", color = p.muted, fontSize = 26.sp)
                                }
                                if (local != null) {
                                    Spacer(Modifier.height(16.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        for (r in 0..1) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                for (c in 0..13) {
                                                    val day = local.today - 27 + r * 14 + c
                                                    val color = when {
                                                        day in local.days -> tier.accent
                                                        day == local.today -> tier.accent.copy(alpha = 0.35f)
                                                        else -> p.text.copy(alpha = 0.07f)
                                                    }
                                                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(color))
                                                }
                                            }
                                        }
                                    }
                                }
                                Text(stringResource(R.string.vsp_best, best), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
                            }
                        }
                        // API Streak pemberian owner sudah digabung ke kartu streak di atas
                        if (owner && !own) item(key = "api_streak_owner") {
                            Text(
                                stringResource(if (u.flame != null) R.string.vsx_flame_change else R.string.vsx_flame_give),
                                color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 20.dp).clickable { flameDialog = true }.padding(vertical = 6.dp),
                            )
                        }
                        pr.listening?.let { (title, artist, playing) ->
                            item(key = "listening") {
                                Column(Modifier.padding(horizontal = 32.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surfaceHigh).padding(16.dp)) {
                                    Text(stringResource(if (playing) R.string.vs_listening_now else R.string.vs_listening_last), color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                    if (artist.isNotBlank()) Text(artist, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        item(key = "favlabel") {
                            Text(stringResource(R.string.vsp_favorites), color = p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 10.dp))
                        }
                        if (pr.favorites.isEmpty()) item(key = "favempty") {
                            Text(stringResource(R.string.vsp_favorites_empty), color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 24.dp))
                        }
                        pr.favorites.forEachIndexed { index, song ->
                            item(key = "fav_" + index) {
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        val tracks = pr.favorites.map {
                                            Track(
                                                videoId = it.id, title = it.title, artists = listOf(ArtistRef(it.artist)),
                                                thumbnails = if (it.thumbnail.isBlank()) emptyList() else listOf(Thumbnail(it.thumbnail)),
                                            )
                                        }
                                        PlayerOps.play(context, tasks, scope.player, tracks, index)
                                    }.padding(horizontal = 20.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AsyncImage(song.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)).background(p.surfaceHigh))
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(song.title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(song.artist, color = p.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    // di profil orang lain, daftar temannya tetap bisa dibuka berantai
                    if (!own && pr.friends.isNotEmpty()) {
                        item(key = "friendlabel") { Header(stringResource(R.string.vs_friends) + " (" + pr.friends.size + ")") }
                        items(pr.friends, key = { "friend_" + it.username }) { f -> Row2(f, null, onClick = { picked = f.username }) }
                    }
                }
                // efek profil memenuhi seluruh halaman, seperti 2.1.19 (tidak menangkap sentuhan)
                FxField(u.fx, Modifier.fillMaxSize(), strength = 0.85f)
                // animasi layar penuh dari bingkai eksklusif: diputar sekali setiap profil dibuka (hujan sakura, kilau emas, dst.)
                ProfileOpenFx(u.frame, Modifier.fillMaxSize())
                if (flameDialog) VsOwnerFlameDialog(u.username, u.flame, onDismiss = { flameDialog = false }, onSaved = { tick++ })
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                CircleButton({ scope.back() }) { Icon(AuIcons.Back, null, tint = Color.White) }
                if (own) CircleButton({ scope.open(Route.Feature(VsProfileEdit.ID)) }) { Icon(Icons.Filled.Edit, null, tint = Color.White) }
            }
        }
        viewing?.let { url ->
            Dialog(onDismissRequest = { viewing = null }) {
                AsyncImage(url, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).clickable { viewing = null })
            }
        }
    }
}

internal fun earnedBadges(pr: VsProfile, best: Int, timeMs: Long, songs: Int): List<BadgeKind> {
    val out = LinkedHashSet<BadgeKind>()
    pr.badges.mapNotNull { BadgeKind.fromKey(it) }.forEach { out += it }
    if (best >= 7) out += BadgeKind.STREAK7
    if (best >= 30) out += BadgeKind.STREAK30
    if (best >= 100) out += BadgeKind.STREAK100
    if (timeMs >= 10L * 3_600_000L) out += BadgeKind.LISTEN10H
    if (songs >= 100) out += BadgeKind.SONGS100
    return out.toList()
}

private fun checkColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF1D9BF0))

private fun joinedDate(iso: String): String? = runCatching {
    val day = runCatching { Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate() }.getOrElse { LocalDate.parse(iso.take(10)) }
    day.format(DateTimeFormatter.ofPattern("d MMM yyyy"))
}.getOrNull()

@Composable
private fun CircleButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun StatTile(modifier: Modifier, value: String, label: String, p: Palette) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(p.text.copy(alpha = 0.06f))
            .border(1.dp, p.text.copy(alpha = 0.10f), RoundedCornerShape(20.dp)).padding(14.dp),
    ) {
        Text(value, color = p.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun listenTime(ms: Long): String {
    val h = (ms / 3_600_000L).toInt()
    val m = ((ms / 60_000L) % 60L).toInt()
    return if (h > 0) stringResource(R.string.vsp_time_hm, h, m) else stringResource(R.string.vsp_time_m, m)
}

/** Foto galeri -> JPEG dipotong ke rasio [w]:[h], diperkecil ke [w] x [h], kualitas diturunkan sampai <= [maxBytes]; base64 atau null. */
internal suspend fun jpeg(context: android.content.Context, uri: Uri, w: Int, h: Int, maxBytes: Int): String? = withContext(Dispatchers.IO) {
    runCatching {
        val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
        val target = w.toFloat() / h
        val cw: Int; val ch: Int
        if (src.width.toFloat() / src.height > target) { ch = src.height; cw = (ch * target).toInt() } else { cw = src.width; ch = (cw / target).toInt() }
        val crop = Bitmap.createBitmap(src, (src.width - cw) / 2, (src.height - ch) / 2, cw, ch)
        val scaled = Bitmap.createScaledBitmap(crop, w, h, true)
        var q = 88
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
            bytes = out.toByteArray()
            q -= 8
        } while (bytes.size > maxBytes && q > 20)
        if (bytes.size > maxBytes) null else Base64.encodeToString(bytes, Base64.NO_WRAP)
    }.getOrNull()
}
