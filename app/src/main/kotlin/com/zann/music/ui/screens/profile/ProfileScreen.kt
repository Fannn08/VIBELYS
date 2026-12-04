package com.zann.music.ui.screens.profile

import androidx.compose.animation.core.animateFloat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.zann.music.R
import com.zann.music.data.profile.BadgeKind
import com.zann.music.data.profile.ProfileData
import com.zann.music.data.profile.ProfileExtras
import com.zann.music.data.profile.ProfileStore
import com.zann.music.data.stats.ListeningStats
import com.zann.music.data.stats.StatsSnapshot
import com.zann.music.data.stats.StreakCalculator
import com.zann.music.data.stats.activeDates
import com.zann.music.data.stats.msOn
import com.zann.music.data.stats.songsPlayed
import com.zann.music.data.stats.totalMs
import com.zann.music.data.youtube.SimpleItem
import com.zann.music.playback.PlayerManager
import com.zann.music.ui.screens.stats.FlameTier
import com.zann.music.ui.screens.stats.LivingFlame
import com.zann.music.ui.screens.stats.colors
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Badge yang sudah dimiliki: dari admin ([ProfileData.grantedBadges]) atau terbuka otomatis dari statistik dengar. */
internal fun earnedBadges(data: ProfileData, snapshot: StatsSnapshot): Set<BadgeKind> {
    val info = StreakCalculator.compute(snapshot.activeDates(), LocalDate.now())
    val out = mutableSetOf<BadgeKind>()
    data.grantedBadges.mapNotNull { BadgeKind.fromKey(it) }.forEach { out += it }
    if (info.longest >= 7) out += BadgeKind.STREAK7
    if (info.longest >= 30) out += BadgeKind.STREAK30
    if (info.longest >= 100) out += BadgeKind.STREAK100
    if (snapshot.totalMs(null) >= 10L * 3_600_000L) out += BadgeKind.LISTEN10H
    if (snapshot.songsPlayed(null) >= 100) out += BadgeKind.SONGS100
    return out
}

internal fun profileImage(context: android.content.Context, file: File, key: String, version: Long): ImageRequest =
    ImageRequest.Builder(context)
        .data(file)
        .memoryCacheKey("$key-$version")
        .diskCachePolicy(CachePolicy.DISABLED)
        .build()

@Composable
private fun listenTime(ms: Long): String {
    val h = ms / 3_600_000L
    val m = (ms / 60_000L) % 60L
    return if (h > 0) stringResource(R.string.profile_time_hm, h.toInt(), m.toInt()) else stringResource(R.string.profile_time_m, m.toInt())
}

/** Sampul + avatar. Dipakai layar profil dan layar edit profil. */
@Composable
internal fun ProfileHeader(data: ProfileData, username: String, bannerHeight: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, overlay: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val bg = MaterialTheme.colorScheme.background
    Box(modifier.fillMaxWidth().height(bannerHeight)) {
        if (data.hasBanner && data.bannerVideo) {
            // Sampul video: diputar berulang tanpa suara.
            com.zann.music.ui.components.LocalVideoBanner(
                file = ProfileExtras.bannerVideoFile(context), version = data.imageVersion, modifier = Modifier.fillMaxSize(),
            )
        } else if (data.hasBanner) {
            AsyncImage(
                model = profileImage(context, ProfileExtras.bannerFile(context), "banner${ProfileStore.loadedSuffix}", data.imageVersion),
                contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize().background(bannerBrush(data.bannerPreset)))
        }
        // Sampul eksklusif beranimasi digambar DI ATAS foto sampul, jadi foto tetap terlihat.
        if (data.activeCover != com.zann.music.data.profile.ProfileCover.NONE) {
            com.zann.music.ui.components.ExclusiveCover(data.activeCover, Modifier.fillMaxSize(), overPhoto = true)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to bg)))
        // Efek sampul di tepi atas, bawah, dan kanan sampul.
        com.zann.music.ui.components.CoverEdgeFx(data.activeCfx, Modifier.fillMaxSize())
        overlay()
    }
}

@Composable
internal fun ProfileAvatar(
    data: ProfileData, username: String, size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier, fx: com.zann.music.data.profile.ProfileFx = com.zann.music.data.profile.ProfileFx.NONE,
    frame: com.zann.music.data.profile.AvatarFrame = data.activeFrame,
) {
    val context = LocalContext.current
    val bg = MaterialTheme.colorScheme.background
    val ring = fxColors(fx)
    var viewing by remember { mutableStateOf(false) }
    // Cincin animasi efek profil memancar keluar dari foto (gaya Discord), foto tetap di tengah.
    com.zann.music.ui.components.AvatarFx(fx, size, modifier) {
        // Bingkai eksklusif (cincin logam): foto digeser ke dalam cincin; tanpa bingkai tampilan lama dipakai.
        val framed = frame != com.zann.music.data.profile.AvatarFrame.NONE
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size).clip(CircleShape).clickable(enabled = data.hasAvatar) { viewing = true }
                .background(if (framed || ring.isNotEmpty()) Color.Transparent else bg)
                .padding(if (framed) com.zann.music.ui.components.avatarFrameInset(frame, size) else 4.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            if (data.hasAvatar) {
                AsyncImage(
                    model = profileImage(context, ProfileExtras.avatarFile(context), "avatar${ProfileStore.loadedSuffix}", data.imageVersion),
                    contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(username.take(1).uppercase(), color = Color.White, fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.Bold)
            }
        }
        com.zann.music.ui.components.AvatarFrameRing(frame, Modifier.size(size))
        }
    }
    if (viewing && data.hasAvatar) {
        com.zann.music.ui.components.PhotoViewer(
            model = profileImage(context, ProfileExtras.avatarFile(context), "avatar${ProfileStore.loadedSuffix}", data.imageVersion),
            onDismiss = { viewing = false },
        )
    }
}

@Composable
fun ProfileScreen(onBack: () -> Unit, onEdit: () -> Unit, onOpenStreak: () -> Unit, onOpenFriends: () -> Unit = {}, onOpenRecap: () -> Unit = {}) {
    SecureScreen()
    val data by ProfileExtras.data.collectAsState()
    val snapshot by ListeningStats.snapshot.collectAsState()
    val profiles by ProfileStore.profiles.collectAsState()
    val activeId by ProfileStore.activeId.collectAsState()
    val me = profiles.firstOrNull { it.id == activeId }
    val username = me?.username ?: "—"
    val today = remember { LocalDate.now() }
    val info = remember(snapshot) { StreakCalculator.compute(snapshot.activeDates(), today) }
    val earned = remember(data, snapshot) { earnedBadges(data, snapshot) }
    val locale = LocalConfiguration.current.locales[0]
    val joined = remember(me?.createdAt, locale) {
        me?.let { Instant.ofEpochMilli(it.createdAt).atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofPattern("d MMM yyyy", locale)) }
    }
    var friendCount by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(me?.id) { friendCount = com.zann.music.data.friends.FriendsApi.list()?.friends?.size }

    // Sisi belakang kartu ID: gosok lapisan perak -> scanner membaca barcode -> Recap terbuka.
    val cardScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val flip = remember { Animatable(0f) }
    val scan = remember { Animatable(0f) }
    var scratch by remember { mutableStateOf(ScratchState()) }
    var verdict by remember { mutableStateOf<ScanVerdict?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var cardPressed by remember { mutableStateOf(false) }
    val showBack by remember { derivedStateOf { flip.value >= 0.5f } }
    val coatingGone by remember(scratch) { derivedStateOf { scratch.dissolve.value >= 1f } }
    val cardTime = rememberCardTime(running = showBack)
    // Recap dianggap siap kalau ada waktu dengar dalam 30 hari terakhir.
    val hasRecap = remember(snapshot) { snapshot.totalMs(30) > 0L }
    val payload = recapBarcodePayload(today.year.takeIf { hasRecap }, today.monthValue.takeIf { hasRecap })
    val cardNumber = remember(data.listenerNo, me?.createdAt) {
        data.listenerNo?.let { "%011d".format(it) }
            ?: me?.let { (10_000_000_000L + it.createdAt % 89_999_999_999L).toString() }
            ?: "00000000000"
    }

    fun closeBack() {
        cardScope.launch {
            scan.snapTo(0f)
            verdict = null
            scanning = false
            flip.animateTo(0f, tween(700, easing = FastOutSlowInEasing))
            scratch = ScratchState()
        }
    }

    fun onScratched() {
        if (scanning) return
        scanning = true
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        cardScope.launch {
            scratch.dissolve.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            if (hasRecap) {
                verdict = ScanVerdict.Valid
                scan.animateTo(1f, tween(1950, easing = LinearEasing))
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                delay(450)
                onOpenRecap()
                delay(400)
                scan.snapTo(0f)
                verdict = null
                scanning = false
                flip.snapTo(0f)
                scratch = ScratchState()
            } else {
                verdict = ScanVerdict.Invalid
                scan.animateTo(1f, tween(1950, easing = LinearEasing))
                haptics.performHapticFeedback(HapticFeedbackType.Reject)
            }
        }
    }

    BackHandler(enabled = showBack) { closeBack() }
    val tier = FlameTier.of(info.current)
    val tierColor = if (tier == FlameTier.RAINBOW) Color(0xFFFFC21A) else tier.colors().main
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    val card = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val line = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 140.dp)) {
            item(key = "head") {
                Box(Modifier.fillMaxWidth()) {
                    ProfileHeader(data, username, 230.dp)
                    // Aura efek profil di sekeliling avatar (pusatnya tepat di tengah foto profil).
                    com.zann.music.ui.components.AuraGlow(
                        data.activeFx,
                        Modifier.align(Alignment.TopStart).offset(x = (-58).dp, y = 100.dp).size(260.dp),
                    )
                    ProfileAvatar(data, username, 104.dp, fx = data.activeFx, modifier = Modifier.align(Alignment.BottomStart).padding(start = 20.dp).offset(y = 52.dp))
                }
                Spacer(Modifier.height(62.dp))
            }
            item(key = "name") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EffectName("@$username", data.activeEffect, 28.sp, Modifier.weight(1f, fill = false))
                        val n = checkCount(data.verified, data.checks)
                        if (n > 0) {
                            Spacer(Modifier.width(8.dp))
                            VerifiedBadges(n, 24.dp)
                        }
                        // Daftar teman tepat di samping nama; ketuk untuk membuka semua teman.
                        Spacer(Modifier.width(10.dp))
                        Row(
                            Modifier.clip(RoundedCornerShape(50)).background(card).clickable(onClick = onOpenFriends).padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(friendCount?.toString() ?: "–", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(" teman ›", color = muted, fontSize = 13.sp)
                        }
                    }
                    TagChips(data.tags, Modifier.padding(top = 8.dp))
                    val listenerTxt = data.listenerNo?.let { stringResource(R.string.profile_listener_no, it) }
                    val joinedTxt = joined?.let { stringResource(R.string.profile_joined, it) }
                    val meta = listOfNotNull(listenerTxt, joinedTxt).joinToString("  ·  ")
                    if (meta.isNotBlank()) Text(meta, color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    if (data.bio.isNotBlank()) Text(data.bio, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 12.dp))
                }
            }
            val pinned = data.pinned.mapNotNull { BadgeKind.fromKey(it) }.filter { it in earned }
            if (pinned.isNotEmpty()) item(key = "badges") {
                Row(Modifier.padding(start = 20.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pinned.forEach { BadgeCircle(it, earned = true, size = 46.dp) }
                }
            }
            item(key = "idcard") {
                val cardContext = LocalContext.current
                val cardPhoto = if (data.hasAvatar) {
                    profileImage(cardContext, ProfileExtras.avatarFile(cardContext), "idcard${ProfileStore.loadedSuffix}", data.imageVersion)
                } else null
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Box(
                        Modifier
                            .graphicsLayer {
                                rotationY = flip.value * 180f
                                cameraDistance = 14f * density
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        cardPressed = true
                                        tryAwaitRelease()
                                        cardPressed = false
                                    },
                                    onTap = {
                                        if (flip.isRunning || scanning) return@detectTapGestures
                                        if (!showBack) {
                                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                            cardScope.launch { flip.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
                                        } else closeBack()
                                    },
                                )
                            },
                    ) {
                        if (!showBack) {
                            ProfileIdCard(
                                username = username,
                                photo = cardPhoto,
                                cardNumber = cardNumber,
                                joinedText = joined?.let { stringResource(R.string.profile_joined, it) } ?: "",
                                showEditHint = true,
                                pressed = { cardPressed },
                                verified = checkCount(data.verified, data.checks) > 0,
                                tags = data.tags,
                                onPhotoClick = onEdit,
                            )
                        } else {
                            IdCardBack(
                                username = username,
                                payload = payload,
                                caption = recapBarcodeCaption(payload, cardNumber),
                                scratch = scratch.takeIf { !coatingGone },
                                time = cardTime,
                                scan = { scan.value },
                                verdict = { verdict },
                                onScratchProgress = { if (it >= 0.55f) onScratched() },
                                modifier = Modifier.graphicsLayer { rotationY = 180f },
                            )
                        }
                    }
                    if (showBack) {
                        val hint = when {
                            verdict == ScanVerdict.Invalid -> "Belum ada Recap. Dengarkan lagu dulu, lalu coba lagi."
                            scanning -> "Memindai kode…"
                            hasRecap -> "Gosok lapisan perak untuk membuka Recap"
                            else -> "Gosok lapisan perak untuk memindai kode"
                        }
                        Text(
                            hint, color = muted, fontSize = 13.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        )
                    }
                }
            }
            item(key = "editbtn") {
                Box(
                    Modifier.padding(horizontal = 20.dp, vertical = 20.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(50))
                        .border(1.dp, line, RoundedCornerShape(50)).clickable(onClick = onEdit),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Edit, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.profile_edit), fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            item(key = "stats") {
                val monthMs = snapshot.days.filter { it.key.month == today.month && it.key.year == today.year }.values.sumOf { it.ms }
                Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(Modifier.weight(1f), listenTime(snapshot.totalMs(null)), stringResource(R.string.profile_stat_time), card, line, muted)
                    StatTile(Modifier.weight(1f), snapshot.songsPlayed(null).toString(), stringResource(R.string.profile_stat_songs), card, line, muted)
                    // Peringkat butuh server (tahap panel admin). Sampai itu terisi, tampilkan waktu dengar bulan ini.
                    StatTile(Modifier.weight(1f), data.rank?.let { "#$it" } ?: listenTime(monthMs), stringResource(R.string.profile_stat_month), card, line, muted)
                }
            }
            item(key = "streak") {
                Box(
                    Modifier.padding(horizontal = 20.dp, vertical = 16.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
                        .background(card).border(1.dp, tierColor.copy(alpha = 0.45f), RoundedCornerShape(26.dp)).clickable(onClick = onOpenStreak),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LivingFlame(lit = info.current > 0, size = 76.dp, tier = tier)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(info.current.toString(), fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = tierColor)
                                    Text(
                                        stringResource(R.string.profile_streak_days), color = muted, fontSize = 17.sp,
                                        modifier = Modifier.padding(start = 10.dp, bottom = 8.dp),
                                    )
                                }
                                Text(
                                    stringResource(if (info.todayActive) R.string.profile_streak_alive else R.string.profile_streak_todo),
                                    color = muted, fontSize = 13.sp,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = muted)
                        }
                        Spacer(Modifier.height(16.dp))
                        val start = today.minusDays(27)
                        val empty = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (r in 0..1) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    for (c in 0..13) {
                                        val d = start.plusDays((r * 14 + c).toLong())
                                        val active = snapshot.msOn(d) >= ListeningStats.STREAK_GOAL_MS
                                        Box(
                                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(
                                                when {
                                                    active -> tierColor
                                                    d == today -> tierColor.copy(alpha = 0.35f)
                                                    else -> empty
                                                },
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                        Text(stringResource(R.string.profile_streak_best, info.longest), color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
            item(key = "listening") {
                // Lagu yang sedang kamu putar, tampil seperti Rich Presence Discord, di atas lagu favorit.
                val np by com.zann.music.data.profile.ListeningPresence.now.collectAsState()
                np?.let { n ->
                    com.zann.music.ui.components.ListeningCard(
                        n.title, n.artist, n.artwork, n.playing,
                        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 6.dp),
                        compact = true,
                    )
                }
            }
            item(key = "favlabel") {
                Text(
                    stringResource(R.string.profile_favs), color = muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp, modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 10.dp),
                )
            }
            if (data.favorites.isEmpty()) item(key = "favempty") {
                Text(stringResource(R.string.profile_favs_empty), color = muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 24.dp))
            } else data.favorites.forEachIndexed { i, s ->
                item(key = "fav_${s.id}") {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            PlayerManager.setQueue(data.favorites.map { SimpleItem(id = it.id, title = it.title, artist = it.artist, thumbnail = it.thumbnail, url = "") }, i)
                        }.padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = s.thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)).background(card),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.artist, color = muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        // Efek profil memenuhi SELURUH halaman (bukan hanya sampul), seperti profil Discord: partikel terus berjalan melintasi layar.
        com.zann.music.ui.components.FxField(data.activeFx, Modifier.fillMaxSize(), strength = 0.85f)
        // Animasi layar penuh dari bingkai eksklusif: diputar sekali setiap profil dibuka (hujan sakura, kilau emas).
        com.zann.music.ui.components.ProfileOpenFx(
            data.activeFrame,
            Modifier.fillMaxSize(),
        )
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CircleButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.stats_back), tint = Color.White) }
            CircleButton(onEdit) { Icon(Icons.Filled.Edit, stringResource(R.string.profile_edit), tint = Color.White) }
        }
    }
    }
}

@Composable
internal fun CircleButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun StatTile(modifier: Modifier, value: String, label: String, card: Color, line: Color, muted: Color) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(card).border(1.dp, line, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}
