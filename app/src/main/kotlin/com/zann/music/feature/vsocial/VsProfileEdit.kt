package com.zann.music.feature.vsocial

import com.zann.music.ui.components.FramedAvatar
import com.zann.music.ui.components.AvatarFx
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.data.profile.ProfileFx
import com.zann.music.feature.social.SocialIdentity
import com.zann.music.feature.you.Streak
import com.zann.music.ui.components.AuraWash
import com.zann.music.ui.components.FrameWash
import com.zann.music.ui.components.RemoteVideoBanner
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.nav.Route
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val MAX_FAVORITES = 3
private const val MAX_PINNED = 6

/** Edit profil seperti 2.1.17: foto, sampul (foto atau video), bio, lagu favorit, badge, dan hiasan. Discord ada di Pengaturan. */
object VsProfileEdit {
    const val ID = "vibelys_profile_edit"

    // unggahan tetap jalan walau layar ditutup
    private val sender = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Composable
    fun Content(scope: ScreenScope) {
        val p = LocalPalette.current
        val context = LocalContext.current
        val tasks = rememberCoroutineScope()
        val identity by SocialIdentity.state.collectAsState()
        val streak by Streak.state.collectAsState()
        var profile by remember { mutableStateOf<VsProfile?>(null) }
        var bio by remember { mutableStateOf("") }
        var favs by remember { mutableStateOf<List<VsFav>>(emptyList()) }
        // null = belum pernah diatur: profil menampilkan maksimal 4 badge yang sudah didapat
        var pins by remember { mutableStateOf<List<String>?>(null) }
        var status by remember { mutableStateOf<String?>(null) }
        var tick by remember { mutableStateOf(0) }
        var loaded by remember { mutableStateOf(false) }
        var addSong by remember { mutableStateOf(false) }
        var scopeTick by remember { mutableStateOf(0) }
        var ownsDevice by remember { mutableStateOf(false) }
        var local by remember { mutableStateOf<Pair<Long, Int>?>(null) }
        val me = identity?.username

        LaunchedEffect(Unit) { Streak.start(scope.graph) }
        LaunchedEffect(tick) {
            val name = VsApi.me(context) ?: return@LaunchedEffect
            VsApi.profile(context, name)?.let {
                profile = it
                if (!loaded) { bio = it.bio; favs = it.favorites; pins = it.pinned; loaded = true }
            }
        }
        // angka dengar HP hanya dipakai kalau data HP ini milik akun ini (VsStatsScope); kalau bukan, badge memakai angka server
        LaunchedEffect(me, scopeTick) {
            ownsDevice = withContext(Dispatchers.IO) { VsStatsScope.owns(context, me) }
            local = if (!ownsDevice) null else withContext(Dispatchers.IO) {
                runCatching {
                    val dao = scope.graph.db.ytYou()
                    dao.playedMsSince(0L) to dao.playCount().first()
                }.getOrNull()
            }
        }
        var newPhoto by remember { mutableStateOf<Uri?>(null) }
        var dropPhoto by remember { mutableStateOf(false) }
        var newCover by remember { mutableStateOf<Uri?>(null) }
        var newVideo by remember { mutableStateOf<Uri?>(null) }
        var dropCover by remember { mutableStateOf(false) }
        val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) { newPhoto = uri; dropPhoto = false; status = "pending" }
        }
        val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) { newCover = uri; newVideo = null; dropCover = false; status = "pending" }
        }
        val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) { newVideo = uri; newCover = null; dropCover = false; status = "pending" }
        }
        fun saveAll() {
            if (status == "saving") return
            status = "saving"
            val app = context.applicationContext
            val text = bio.trim()
            sender.launch {
                var error: String? = null
                newPhoto?.let { uri ->
                    val b64 = jpeg(app, uri, 256, 256, 65_000)
                    if (b64 == null) error = "bad_image" else if (VsApi.setAvatar(app, b64) == null) error = "offline" else newPhoto = null
                }
                if (dropPhoto) {
                    if (VsApi.setAvatar(app, null) == null) error = "offline" else dropPhoto = false
                }
                newCover?.let { uri ->
                    val b64 = jpeg(app, uri, 720, 405, 115_000)
                    if (b64 == null) error = "bad_image" else if (VsApi.setBanner(app, b64) == null) error = "offline" else newCover = null
                }
                newVideo?.let { uri ->
                    when (VsBannerVideo.upload(app, uri)) {
                        VsBannerVideo.Result.Done -> newVideo = null
                        VsBannerVideo.Result.TooBig -> error = "video_big"
                        VsBannerVideo.Result.Unusable -> error = "video_bad"
                        VsBannerVideo.Result.Offline -> error = "offline"
                    }
                }
                if (dropCover) {
                    if (VsApi.setBanner(app, null) == null) error = "offline" else dropCover = false
                }
                // loaded = false berarti bio lama belum terbaca: jangan ditimpa teks kosong
                if (loaded && !VsApi.patchProfile(app) { put("bio", text) }) error = "offline"
                VsApi.me(app)?.let { n -> VsApi.profile(app, n)?.let { profile = it } }
                status = error ?: "saved"
            }
        }

        val pr = profile
        val earned: List<BadgeKind> = if (pr == null) emptyList() else {
            val st = pr.stats
            val time = if (ownsDevice) local?.first ?: 0L else st?.timeMs ?: 0L
            val songs = if (ownsDevice) local?.second ?: 0 else st?.songs ?: 0
            val best = if (ownsDevice) streak?.longest ?: 0 else st?.best ?: 0
            earnedBadges(pr, best, time, songs)
        }
        fun saveFavs(list: List<VsFav>) {
            favs = list
            tasks.launch {
                val arr = JSONArray()
                list.forEach { arr.put(JSONObject().put("id", it.id).put("title", it.title).put("artist", it.artist).put("thumbnail", it.thumbnail)) }
                status = if (VsApi.patchProfile(context) { put("favorites", arr) }) "saved" else "offline"
            }
        }
        fun savePins(list: List<String>) {
            pins = list
            tasks.launch {
                status = if (VsApi.patchProfile(context) { put("pinned", JSONArray(list)) }) "saved" else "offline"
            }
        }

        Column(Modifier.fillMaxSize().background(p.background).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(top = 36.dp, start = 8.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { scope.back() }, contentAlignment = Alignment.Center) { Icon(AuIcons.Back, null, tint = p.text) }
                Text(stringResource(R.string.vs_edit_profile), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            if (pr != null) {
                val u = pr.user
                val banner = VsApi.bannerUrl(u.username, pr.bannerVer)
                val bannerVideo = VsApi.bannerVideoUrl(u.username, pr.bannerVideoVer)
                // pratinjau langsung: sampul (foto atau video) + aura + foto berbingkai
                Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().height(160.dp).align(Alignment.TopCenter).background(p.surfaceHigher)) {
                        if (newCover != null) AsyncImage(newCover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else if (banner != null && !dropCover && newVideo == null) AsyncImage(banner, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (bannerVideo != null && newCover == null && newVideo == null && !dropCover) RemoteVideoBanner(bannerVideo, u.username, pr.bannerVideoVer, Modifier.fillMaxSize())
                        FrameWash(u.frame, u.cover, Modifier.fillMaxSize())
                        if (u.fx != ProfileFx.NONE) AuraWash(u.fx, Modifier.fillMaxSize())
                    }
                    val local = newPhoto
                    if (local == null) VsAvatar(if (dropPhoto) u.copy(av = 0L) else u, 96.dp)
                    else AvatarFx(u.fx, 96.dp) {
                        FramedAvatar(u.frame, 96.dp) { AsyncImage(local, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(stringResource(R.string.vs_photo_change)) { pickPhoto.launch("image/*") }
                    Pill(stringResource(R.string.vs_photo_remove), strong = false) { newPhoto = null; dropPhoto = true; status = "pending" }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(stringResource(R.string.vs_cover_change)) { pickCover.launch("image/*") }
                    Pill(stringResource(R.string.vsx_cover_video)) { pickVideo.launch("video/*") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(stringResource(R.string.vs_cover_remove), strong = false) { newCover = null; newVideo = null; dropCover = true; status = "pending" }
                }
                Row { Pill(stringResource(R.string.vs_save)) { saveAll() } }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.vs_bio), color = p.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                BasicTextField(
                    value = bio, onValueChange = { bio = it.take(160) }, maxLines = 4,
                    textStyle = TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = SolidColor(p.accent), modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surfaceHigh).padding(14.dp)) { inner() } },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(stringResource(R.string.vs_save)) {
                        saveAll()
                    }
                    if (status != null) Text(
                        stringResource(
                            when (status) {
                                "saved" -> R.string.vs_saved
                                "bad_image" -> R.string.vs_bad_image
                                "pending" -> R.string.vsx_pending
                                "saving" -> R.string.vsx_saving
                                "video_big" -> R.string.vsx_video_big
                                "video_bad" -> R.string.vsx_video_bad
                                else -> R.string.vs_offline
                            },
                        ),
                        color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp),
                    )
                }

                // ---- lagu favorit (maks 3) ----
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.vsx_favs_title), color = p.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.vsx_favs_hint), color = p.muted, fontSize = 13.sp)
                favs.forEach { s ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surfaceHigh).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(s.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(p.surfaceHigher))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.artist, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(Modifier.size(36.dp).clip(CircleShape).clickable { saveFavs(favs.filterNot { it.id == s.id }) }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Close, null, tint = p.muted)
                        }
                    }
                }
                if (favs.size < MAX_FAVORITES) Row { Pill(stringResource(R.string.vsx_add_song)) { addSong = true } }

                // ---- badge: ketuk untuk menyematkan ----
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.vsx_badges_title), color = p.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val shownPins: List<String> = pins?.filter { BadgeKind.fromKey(it) in earned } ?: earned.take(4).map { it.key }
                Text(stringResource(R.string.vsx_badges_hint, shownPins.size, MAX_PINNED), color = p.muted, fontSize = 13.sp)
                LazyRow(contentPadding = PaddingValues(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(BadgeKind.entries.toList()) { kind ->
                        val has = kind in earned
                        val pinned = kind.key in shownPins
                        Column(
                            Modifier.width(82.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled = has) {
                                val next = if (pinned) shownPins - kind.key else (shownPins + kind.key).take(MAX_PINNED)
                                savePins(next)
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BadgeCircle(kind, earned = has, size = 62.dp, selected = pinned)
                            Text(
                                badgeLabel(kind), color = if (has) p.text else p.muted, fontSize = 11.sp,
                                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }

                // ---- email pemulihan (lupa password) ----
                Spacer(Modifier.height(8.dp))
                VsMailSection()

                // ---- statistik HP: milik satu akun saja ----
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.vsx_scope_title), color = p.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val statsOwner = VsStatsScope.owner(context)
                if (ownsDevice || statsOwner == null) {
                    Text(stringResource(R.string.vsx_scope_mine), color = p.muted, fontSize = 13.sp)
                } else {
                    Text(stringResource(R.string.vsx_scope_other, statsOwner), color = p.muted, fontSize = 13.sp)
                    Row {
                        Pill(stringResource(R.string.vsx_scope_claim), strong = false) {
                            me?.let { VsStatsScope.claim(context, it); scopeTick++ }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surfaceHigh).clickable { scope.open(Route.Feature(VsProfileScreen.ID)) }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.vs_look_title), color = p.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("›", color = p.faint, fontSize = 20.sp)
                }
            }
        }

        if (addSong) SongPicker(
            exclude = favs.map { it.id }.toSet(),
            load = { q -> scope.graph.db.ytYou().playedSongs(q, 60) },
            onPick = { s ->
                addSong = false
                saveFavs((favs + VsFav(s.id, s.title, s.artistNames, s.thumbnailUrl.orEmpty())).take(MAX_FAVORITES))
            },
            onClose = { addSong = false },
        )
    }

    /** Lagu yang pernah kamu putar (YouTube saja, karena teman tidak punya berkas lokalmu), bisa dicari. */
    @Composable
    private fun SongPicker(
        exclude: Set<String>,
        load: suspend (String) -> List<com.zann.music.core.db.SongEntity>,
        onPick: (com.zann.music.core.db.SongEntity) -> Unit,
        onClose: () -> Unit,
    ) {
        val p = LocalPalette.current
        var query by remember { mutableStateOf("") }
        var songs by remember { mutableStateOf<List<com.zann.music.core.db.SongEntity>?>(null) }
        LaunchedEffect(query) {
            songs = withContext(Dispatchers.IO) { runCatching { load(query.trim()) }.getOrDefault(emptyList()) }
                .filter { !it.id.startsWith("local:") && it.id !in exclude }
        }
        AlertDialog(
            onDismissRequest = onClose,
            containerColor = p.surfaceHigh,
            titleContentColor = p.text,
            shape = RoundedCornerShape(26.dp),
            title = { Text(stringResource(R.string.vsx_add_song)) },
            text = {
                Column {
                    BasicTextField(
                        value = query, onValueChange = { query = it.take(60) }, singleLine = true,
                        textStyle = TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = SolidColor(p.accent),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surfaceHigher).padding(12.dp)) {
                                if (query.isEmpty()) Text(stringResource(R.string.vsx_search_song), color = p.faint, fontSize = 15.sp)
                                inner()
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    val list = songs
                    if (list != null && list.isEmpty()) {
                        Text(stringResource(R.string.vsx_add_song_empty), color = p.muted, fontSize = 14.sp)
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().height(320.dp)) {
                            items(list.orEmpty(), key = { it.id }) { s ->
                                Row(Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(s.thumbnailUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(p.surfaceHigher))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(s.title, color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(s.artistNames, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.vsx_close), color = p.accent) } },
        )
    }
}

@Composable
internal fun badgeLabel(kind: BadgeKind): String = stringResource(
    when (kind) {
        BadgeKind.EARLY -> R.string.badge_early
        BadgeKind.STREAK7 -> R.string.badge_streak7
        BadgeKind.STREAK30 -> R.string.badge_streak30
        BadgeKind.STREAK100 -> R.string.badge_streak100
        BadgeKind.LISTEN10H -> R.string.badge_listen10h
        BadgeKind.SONGS100 -> R.string.badge_songs100
        BadgeKind.CROWN -> R.string.badge_crown
        BadgeKind.DIAMOND -> R.string.badge_diamond
        BadgeKind.SKULL -> R.string.badge_skull
        BadgeKind.GHOST -> R.string.badge_ghost
        BadgeKind.DEVIL -> R.string.badge_devil
        BadgeKind.BOLT -> R.string.badge_bolt
        BadgeKind.HEART -> R.string.badge_heart
        BadgeKind.CAT -> R.string.badge_cat
        BadgeKind.ALIEN -> R.string.badge_alien
        BadgeKind.DEV -> R.string.badge_dev
        BadgeKind.DRAGON -> R.string.badge_dragon
        BadgeKind.CLOWN -> R.string.badge_clown
    },
)
