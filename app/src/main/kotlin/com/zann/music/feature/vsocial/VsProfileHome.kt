package com.zann.music.feature.vsocial

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.collectAsState
import com.zann.music.feature.profile.ProfileStreak
import com.zann.music.feature.you.FlameTiers
import com.zann.music.feature.you.SpecFlame
import com.zann.music.feature.you.Streak
import com.zann.music.feature.you.UnlitTier
import com.zann.music.feature.you.tierOf
import org.json.JSONObject
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.data.profile.ProfileFx
import com.zann.music.ui.components.AuraWash
import com.zann.music.ui.components.EffectName
import com.zann.music.ui.components.FrameWash
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.nav.Route
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Profil: sampul + foto dengan bingkai dan aura, nama dengan efek, bio, lagu yang sedang didengar, daftar teman.
 * Tampilan saja, seperti 2.1.17: aura memenuhi halaman, statistik, lagu yang sedang didengar. Mengubah foto, sampul, bio, dan hiasan ada di VsProfileEdit.
 */
object VsProfileHome {
    const val ID = "vibelys_profile"

    @Composable
    fun Content(scope: ScreenScope) {
        val p = LocalPalette.current
        val context = LocalContext.current
        val tasks = rememberCoroutineScope()
        var me by remember { mutableStateOf<String?>(null) }
        var shown by remember { mutableStateOf(scope.args["user"]) }
        var profile by remember { mutableStateOf<VsProfile?>(null) }
        var failed by remember { mutableStateOf(false) }
        var tick by remember { mutableStateOf(0) }
        var status by remember { mutableStateOf<String?>(null) }
        var bio by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) { me = VsApi.me(context); if (shown == null) shown = me }
        LaunchedEffect(shown, tick) {
            val u = shown ?: return@LaunchedEffect
            val r = VsApi.profile(context, u)
            if (r != null) { profile = r; failed = false; if (bio == null || !u.equals(me, true)) bio = r.bio } else failed = true
        }
        val own = me != null && shown.equals(me, ignoreCase = true)

        Box(Modifier.fillMaxSize().background(p.background)) {
        profile?.user?.takeIf { it.fx != ProfileFx.NONE }?.let { AuraWash(it.fx, Modifier.fillMaxSize(), strength = 0.55f) }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(top = 36.dp, start = 8.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { scope.back() }, contentAlignment = Alignment.Center) { Icon(AuIcons.Back, null, tint = p.text) }
                Text(stringResource(R.string.vs_profile), color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            val pr = profile
            when {
                me == null && !failed -> Unit
                pr == null -> Notice(stringResource(if (failed) R.string.vs_offline else R.string.vs_loading))
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        val u = pr.user
                        val banner = VsApi.bannerUrl(u.username, pr.bannerVer)
                        Box(Modifier.fillMaxWidth().height(215.dp)) {
                            Box(Modifier.fillMaxWidth().height(165.dp).background(p.surfaceHigher)) {
                                if (banner != null) AsyncImage(banner, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                FrameWash(u.frame, u.cover, Modifier.fillMaxSize())
                                if (u.fx != ProfileFx.NONE) AuraWash(u.fx, Modifier.fillMaxSize())
                            }
                            Box(Modifier.align(Alignment.BottomStart).padding(start = 20.dp)) { VsAvatar(u, 96.dp) }
                        }
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                EffectName("@" + u.username, u.effect, 26.sp, fontWeight = FontWeight.Black)
                                if (u.verified || u.official) VerifiedBadge(24.dp, Modifier.padding(start = 8.dp), checkColorOf(pr.checkColor))
                            }
                            TagChips(pr.tags, Modifier.padding(top = 8.dp))
                            val since = remember(pr.joined) {
                                runCatching { java.time.LocalDate.parse(pr.joined).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")) }.getOrNull()
                            }
                            val line = listOfNotNull(
                                pr.listenerNo?.let { stringResource(R.string.vs_listener_no, it) },
                                since?.let { stringResource(R.string.vs_joined, it) },
                            ).joinToString("  ·  ")
                            if (line.isNotEmpty()) Text(line, color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                            val medals = pr.badges.mapNotNull { BadgeKind.fromKey(it) }
                            if (medals.isNotEmpty()) Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                medals.forEach { BadgeCircle(it, earned = true, size = 46.dp) }
                            }
                            if (pr.hidden && !own) Text(stringResource(R.string.vs_private_profile), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                            if (!pr.hidden && pr.bio.isNotBlank()) Text(pr.bio, color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                            if (own) Row(Modifier.padding(top = 12.dp)) { Pill(stringResource(R.string.vs_edit_profile)) { scope.open(Route.Feature(VsProfileEdit.ID)) } }
                            if (!own) Row(Modifier.padding(top = 12.dp)) {
                                when (u.relation) {
                                    "friends" -> Pill(stringResource(R.string.vs_chat)) { scope.open(Route.Feature(VsScreen.ID, mapOf("peer" to u.username))) }
                                    "sent" -> Pill(stringResource(R.string.vs_cancel), strong = false) { tasks.launch { VsApi.remove(context, u.username); tick++ } }
                                    "incoming" -> Pill(stringResource(R.string.vs_accept)) { tasks.launch { VsApi.respond(context, u.username, true); tick++ } }
                                    else -> Pill(stringResource(R.string.vs_add)) { tasks.launch { VsApi.add(context, u.username); tick++ } }
                                }
                            }
                        }
                    }
                    if (!pr.hidden) item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            pr.stats?.takeIf { it.timeMs > 0 || it.songs > 0 }?.let { st ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    StatTile(Modifier.weight(1f), listenTime(st.timeMs), stringResource(R.string.vs_stat_time))
                                    StatTile(Modifier.weight(1f), st.songs.toString(), stringResource(R.string.vs_stat_songs))
                                }
                            }
                            StreakBox(scope, own, pr.hidden, pr.stats)
                            pr.listening?.let { (t, a, playing) ->
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surfaceHigh).padding(16.dp)) {
                                    Text(stringResource(if (playing) R.string.vs_listening_now else R.string.vs_listening_last), color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(t, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                    if (a.isNotBlank()) Text(a, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    if (!pr.hidden) item(key = "favorites") {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { FavoritesBox(scope, own, pr.favorites) }
                    }
                    item { Header(stringResource(R.string.vs_friends) + " (" + pr.friends.size + ")") }
                    items(pr.friends, key = { it.username }) { f -> Row2(f, null, onClick = { shown = f.username; profile = null }) }
                }
            }
        }
        }
    }
}

/**
 * Api streak 3.0.0, angkanya sama dengan tab Kamu. Profil sendiri memakai streak di HP ini lalu mengirimnya ke server
 * supaya teman melihat angka yang sama; profil teman memakai data server.
 */
@Composable
private fun StreakBox(scope: ScreenScope, own: Boolean, hidden: Boolean, stats: VsStats?) {
    val p = LocalPalette.current
    val context = LocalContext.current
    LaunchedEffect(Unit) { Streak.start(scope.graph) }
    val local by Streak.state.collectAsState()
    val mine = local?.takeIf { own }
    val days = mine?.count ?: stats?.streak ?: 0
    val best = mine?.longest ?: stats?.best ?: 0
    val tier = when {
        mine != null -> tierOf(mine)
        days > 0 -> FlameTiers[ProfileStreak.hero(days, best).level]
        else -> UnlitTier
    }
    val lit = mine?.lit ?: (days > 0)
    LaunchedEffect(mine?.count, mine?.longest, mine?.lit) {
        val st = mine ?: return@LaunchedEffect
        // streak yang padam dikirim 0 agar teman tidak melihat api menyala
        val sent = if (st.lit) st.count else 0
        if (hidden || (stats?.streak == sent && stats.best == st.longest)) return@LaunchedEffect
        VsApi.patchProfile(context) {
            put("stats", (optJSONObject("stats") ?: JSONObject()).put("streak", sent).put("best", st.longest))
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.surfaceHigh).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpecFlame(tier, lit, Modifier.size(80.dp, 92.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(days.toString(), color = if (lit) p.text else p.muted, fontSize = 40.sp, fontWeight = FontWeight.Black)
                Text(stringResource(R.string.vs_stat_streak_days), color = p.muted, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
            }
            Text(stringResource(R.string.vs_streak_best, best), color = p.faint, fontSize = 13.sp)
        }
    }
}

@Composable
private fun LinkRow(label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surfaceHigh).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = p.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text("›", color = p.faint, fontSize = 20.sp)
    }
}

@Composable
private fun StatTile(modifier: Modifier, value: String, label: String) {
    val p = LocalPalette.current
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(p.surfaceHigh).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = p.muted, fontSize = 12.sp)
    }
}

private fun listenTime(ms: Long): String {
    val min = ms / 60_000
    return if (min >= 60) "${min / 60}j ${min % 60}m" else "${min}m"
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
