// OnlineBadges.kt
//
// Potongan tampilan akun online yang dipakai di banyak layar: centang verifikasi (warna bebas), tag di samping nama
// (OWNER, DEVELOPER, dst.), api streak chat, dan pembaca profil akun yang sedang masuk.

package com.zann.zlys.ui.component

import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.edit
import com.zann.zlys.constants.UsernameKey
import com.zann.zlys.utils.dataStore
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.zlys.online.OnlineAccount
import com.zann.zlys.online.OnlineProfile
import com.zann.zlys.utils.CrashHandler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.io.File

val OnlineBadgeBlue = Color(0xFF1D9BF0)

/** Pilihan warna centang yang bisa diberikan Owner. */
val OnlineBadgePalette: List<Pair<String, Color>> = listOf(
    "Biru" to Color(0xFF1D9BF0),
    "Merah" to Color(0xFFFF3B30),
    "Hijau" to Color(0xFF34C759),
    "Emas" to Color(0xFFFFC107),
    "Ungu" to Color(0xFFB04CFF),
    "Pink" to Color(0xFFFF2D92),
)

/** Centang berbentuk lencana bergerigi; [color] null berarti biru bawaan. */
@Composable
fun VerifiedBadge(
    color: Color = OnlineBadgeBlue,
    badgeSize: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(badgeSize)) {
        val s = this.size.minDimension
        val inset = s * 0.12f
        val side = s - inset * 2f
        val corner = CornerRadius(side * 0.28f)
        drawRoundRect(color, topLeft = Offset(inset, inset), size = Size(side, side), cornerRadius = corner)
        rotate(45f, pivot = center) {
            drawRoundRect(color, topLeft = Offset(inset, inset), size = Size(side, side), cornerRadius = corner)
        }
        val check = Path().apply {
            moveTo(s * 0.30f, s * 0.52f)
            lineTo(s * 0.45f, s * 0.67f)
            lineTo(s * 0.72f, s * 0.36f)
        }
        drawPath(
            check,
            Color.White,
            style = Stroke(width = s * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** Tag kecil di samping nama, misalnya OWNER atau DEVELOPER. */
@Composable
fun OnlineTagPill(
    text: String,
    color: Color = OnlineBadgeBlue,
    fontSize: TextUnit = 10.sp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Text(
        text = text.uppercase(),
        color = color,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.5f), shape)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** Nama + centang + tag dalam satu baris; dipakai di daftar teman, hasil pencarian, dan chat. */
@Composable
fun OnlineNameRow(
    name: String,
    profile: OnlineProfile?,
    modifier: Modifier = Modifier,
    textColor: Color = Color.White,
    fontSize: TextUnit = 16.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
) {
    val accent = profile?.badgeColor?.let { Color(it) } ?: OnlineBadgeBlue
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = name,
            color = textColor,
            fontSize = fontSize,
            fontWeight = fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (profile?.verified == true) {
            Spacer(Modifier.width(5.dp))
            VerifiedBadge(color = accent, badgeSize = (fontSize.value * 1.15f).dp)
        }
        profile?.badgeTag?.let {
            Spacer(Modifier.width(6.dp))
            OnlineTagPill(text = it, color = accent, fontSize = (fontSize.value * 0.62f).sp)
        }
    }
}

/** Warna api menurut jumlah hari: makin tinggi makin garang. */
fun streakColor(days: Int): Color = when {
    days <= 10 -> Color(0xFFFF3B30) // merah menyala
    days <= 20 -> Color(0xFF1E90FF) // biru elektrik
    days <= 30 -> Color(0xFFB04CFF) // ungu
    days <= 50 -> Color(0xFF39FF14) // hijau toksik
    days <= 99 -> Color(0xFFE6E0FF) // putih panas
    else -> Color(0xFFB00020) // merah tua pekat
}

/** Api streak; makin banyak hari, makin besar cahayanya dan makin cepat berkedip. */
@Composable
fun StreakFlame(days: Int, flameSize: Dp = 22.dp, modifier: Modifier = Modifier) {
    val color = streakColor(days)
    val level = when {
        days <= 10 -> 0
        days <= 20 -> 1
        days <= 30 -> 2
        days <= 50 -> 3
        days <= 99 -> 4
        else -> 5
    }
    val transition = rememberInfiniteTransition(label = "flame")
    val flicker by transition.animateFloat(
        initialValue = 0.93f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(520 - level * 60, easing = LinearEasing), RepeatMode.Reverse),
        label = "flicker",
    )
    Canvas(modifier.size(flameSize)) {
        val w = this.size.width
        val h = this.size.height
        // cahaya di belakang api
        drawCircle(
            brush = Brush.radialGradient(
                listOf(color.copy(alpha = 0.30f + level * 0.06f), Color.Transparent),
                center = Offset(w / 2f, h * 0.62f),
                radius = w * (0.55f + level * 0.08f),
            ),
            radius = w * (0.55f + level * 0.08f),
            center = Offset(w / 2f, h * 0.62f),
        )
        scale(scaleX = 1f, scaleY = flicker, pivot = Offset(w / 2f, h)) {
            val outer = flamePath(w * 0.8f, h * 0.9f).also { it.translate(Offset(w * 0.1f, h * 0.05f)) }
            drawPath(outer, Brush.verticalGradient(listOf(color, color.copy(alpha = 0.75f))))
            val inner = flamePath(w * 0.4f, h * 0.5f).also { it.translate(Offset(w * 0.3f, h * 0.45f)) }
            drawPath(inner, Color.White.copy(alpha = 0.85f))
        }
    }
}

private fun flamePath(w: Float, h: Float): Path = Path().apply {
    moveTo(0.5f * w, 0f)
    cubicTo(0.55f * w, 0.25f * h, 0.9f * w, 0.4f * h, 0.9f * w, 0.65f * h)
    cubicTo(0.9f * w, 0.88f * h, 0.72f * w, h, 0.5f * w, h)
    cubicTo(0.28f * w, h, 0.1f * w, 0.88f * h, 0.1f * w, 0.65f * h)
    cubicTo(0.1f * w, 0.5f * h, 0.2f * w, 0.4f * h, 0.3f * w, 0.32f * h)
    cubicTo(0.32f * w, 0.45f * h, 0.38f * w, 0.5f * h, 0.42f * w, 0.5f * h)
    cubicTo(0.4f * w, 0.3f * h, 0.45f * w, 0.12f * h, 0.5f * w, 0f)
    close()
}

/** Dua streak yang dibedakan: dengar musik dan chat. Api menyala kalau streak-nya hidup. */
@Composable
fun StreakPair(music: Int, chat: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StreakChip("\u266A", "Streak musik", music, Modifier.weight(1f))
        StreakChip("\u2709", "Streak chat", chat, Modifier.weight(1f))
    }
}

@Composable
private fun StreakChip(glyph: String, label: String, days: Int, modifier: Modifier = Modifier) {
    val on = days > 0
    val c = if (on) streakColor(days) else Color.White.copy(alpha = 0.35f)
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.07f)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) StreakFlame(days = days, flameSize = 26.dp) else Text(glyph, color = c, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Column {
            Text("$days hari", color = if (on) Color.White else Color.White.copy(alpha = 0.55f), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("$glyph $label", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 1)
        }
    }
}

/** Streak musik + streak chat milik akun yang sedang dipakai; dipakai di Beranda dan di bawah ID card. */
@Composable
fun MyStreakPairRow(modifier: Modifier = Modifier) {
    val online = rememberMyOnlineProfile()
    val vm: com.zann.zlys.viewmodels.UserProfileViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    val music by vm.streak.collectAsState()
    val chat by remember(online?.uid) {
        online?.uid?.let { OnlineAccount.observeMyChatStreak(it) } ?: kotlinx.coroutines.flow.flowOf(0)
    }.collectAsState(initial = 0)
    StreakPair(music = music.first, chat = chat, modifier = modifier)
}

/** Api + angka hari, hanya tampil dari 3 hari berturut-turut. */
@Composable
fun StreakBadge(days: Int, modifier: Modifier = Modifier) {
    if (days < 3) return
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        StreakFlame(days = days, flameSize = 22.dp)
        Text(
            text = days.toString(),
            color = streakColor(days),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * Profil online akun yang sedang masuk, null kalau belum masuk atau Firebase tidak ada. Tidak dibaca sama sekali
 * selama masih ada catatan force close, supaya halaman utama tidak ikut mogok kalau lapisan online bermasalah.
 */
@Composable
fun rememberMyOnlineProfile(): OnlineProfile? {
    val context = LocalContext.current
    val flow: Flow<OnlineProfile?> = remember {
        val crashed = runCatching { File(context.filesDir, CrashHandler.LAST_CRASH_FILE).exists() }.getOrDefault(false)
        if (crashed || !OnlineAccount.isAvailable) emptyFlow<OnlineProfile?>() else OnlineAccount.observeMyProfile()
    }
    val profile by flow.collectAsState(initial = null)
    return profile
}


/**
 * Keeps the local profile name (what the ID card and profile page show) equal to the signed-in online account's
 * username. Sign in on a fresh install with an old account and the card takes that username, check mark and tag included.
 */
@Composable
fun OnlineNameSync() {
    val context = LocalContext.current.applicationContext
    val online = rememberMyOnlineProfile()
    val username = online?.username
    val createdAt = online?.createdAt
    // foto profil ke akun (supaya terlihat di chat, pencarian, dan HP lain)
    val (picPath) = com.zann.zlys.utils.rememberPreference(com.zann.zlys.constants.ProfilePicUriKey, "")
    val (uploaded, setUploaded) = com.zann.zlys.utils.rememberPreference(com.zann.zlys.constants.ProfilePhotoUploadedKey, "")
    androidx.compose.runtime.LaunchedEffect(online?.uid, picPath) {
        val o = online ?: return@LaunchedEffect
        if (picPath.isEmpty() || !java.io.File(picPath).isFile) return@LaunchedEffect
        if (o.photoUrl == null || uploaded != picPath) {
            if (com.zann.zlys.online.OnlineAccount.uploadAvatar(picPath) is com.zann.zlys.online.OnlineResult.Ok) setUploaded(picPath)
        }
    }
    // aura yang dipakai: di HP baru diambil dari akun, setelah itu perubahan lokal dikirim ke akun
    val (fxKey, setFxKey) = com.zann.zlys.utils.rememberPreference(com.zann.zlys.constants.ProfileFxKey, "")
    var fxPulled by androidx.compose.runtime.remember(online?.uid) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(online?.uid) {
        val o = online ?: return@LaunchedEffect
        if (fxKey.isEmpty() && o.fxActive != null) setFxKey(o.fxActive)
        fxPulled = true
    }
    androidx.compose.runtime.LaunchedEffect(online?.uid, fxKey, fxPulled) {
        val o = online ?: return@LaunchedEffect
        if (fxPulled && o.fxActive.orEmpty() != fxKey) com.zann.zlys.online.OnlineAccount.setActiveFx(fxKey)
    }
    OnlineStatsSync()
    ChatNotificationWatcher()
    // animasi ID card/pencarian: sama seperti aura, tapi kuncinya terpisah
    val (animKey, setAnimKey) = com.zann.zlys.utils.rememberPreference(com.zann.zlys.constants.ProfileAnimKey, "")
    var animPulled by androidx.compose.runtime.remember(online?.uid) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(online?.uid) {
        val o = online ?: return@LaunchedEffect
        if (animKey.isEmpty() && o.animActive != null) setAnimKey(o.animActive)
        animPulled = true
    }
    androidx.compose.runtime.LaunchedEffect(online?.uid, animKey, animPulled) {
        val o = online ?: return@LaunchedEffect
        if (animPulled && o.animActive.orEmpty() != animKey) com.zann.zlys.online.OnlineAccount.setActiveAnim(animKey)
    }
    androidx.compose.runtime.LaunchedEffect(username, createdAt) {
        val name = username?.trim().orEmpty()
        if (name.isEmpty()) return@LaunchedEffect
        runCatching {
            context.dataStore.edit { prefs ->
                if (prefs[UsernameKey] != name) prefs[UsernameKey] = name
                // "Bergabung" = kapan akun dibuat, bukan kapan app dipasang di HP ini
                if (createdAt != null) {
                    val day = java.time.Instant.ofEpochMilli(createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
                    if (prefs[com.zann.zlys.constants.ProfileJoinedEpochDayKey] != day) {
                        prefs[com.zann.zlys.constants.ProfileJoinedEpochDayKey] = day
                    }
                }
            }
        }
    }
}


/**
 * Mengirim statistik dengar dan streak ke akun supaya terlihat di profil publik. Nilai tidak pernah turun karena
 * riwayat lokal dibersihkan saat ganti akun (total & terbaik memakai nilai terbesar antara lokal dan akun).
 */
@Composable
fun OnlineStatsSync() {
    val online = rememberMyOnlineProfile() ?: return
    val vm: com.zann.zlys.viewmodels.UserProfileViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    val listens by vm.listens.collectAsState()
    val streak by vm.streak.collectAsState()
    val friends by remember(online.uid) { OnlineAccount.observeFriends(online.uid) }.collectAsState(initial = emptyList())
    val total = listens?.firstOrNull()
    // streak chat dikirim terpisah dari streak dengar musik
    val chatNow by remember(online.uid) { OnlineAccount.observeMyChatStreak(online.uid) }.collectAsState(initial = 0)
    androidx.compose.runtime.LaunchedEffect(online.uid, chatNow) {
        kotlinx.coroutines.delay(2_000)
        if (chatNow != online.chatStreak) OnlineAccount.publishChatStreak(chatNow)
    }
    androidx.compose.runtime.LaunchedEffect(online.uid, total?.songs, total?.playTimeMs, streak, friends.size) {
        val t = total ?: return@LaunchedEffect
        kotlinx.coroutines.delay(5_000)
        val ms = maxOf(t.playTimeMs, online.listenMs)
        val songs = maxOf(t.songs, online.listenSongs)
        val cur = maxOf(streak.first, online.aliveListenStreak)
        val best = maxOf(streak.second, online.listenBest, cur)
        val day = if (streak.first > 0) java.time.LocalDate.now().toString() else null
        val same = ms == online.listenMs && songs == online.listenSongs && cur == online.listenStreak &&
            best == online.listenBest && friends.size == online.friendCount && (day == null || day == online.listenDay)
        if (!same) OnlineAccount.publishStats(ms, songs, cur, best, day, friends.size)
    }
}
