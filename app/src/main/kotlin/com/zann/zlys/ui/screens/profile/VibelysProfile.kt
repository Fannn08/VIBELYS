package com.zann.zlys.ui.screens.profile

import androidx.compose.foundation.lazy.items
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.preferences.core.edit
import coil3.compose.AsyncImage
import com.zann.zlys.LocalPlayerConnection
import com.zann.zlys.constants.ProfileCoverKindKey
import com.zann.zlys.constants.ProfileCoverVersionKey
import com.zann.zlys.online.OnlineProfile
import com.zann.zlys.ui.component.OnlineBadgeBlue
import com.zann.zlys.ui.component.OnlineTagPill
import com.zann.zlys.ui.component.VerifiedBadge
import com.zann.zlys.utils.dataStore
import com.zann.zlys.utils.rememberPreference
import com.zann.zlys.viewmodels.ListenTotal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Halaman profil gaya VIBELYS 2.1.7: sampul foto/video, nama + centang, tag, statistik, "Sedang mendengarkan".

/** Sampul profil: satu berkas di folder app (foto atau video), jenisnya disimpan di DataStore. */
object ProfileCoverStore {
    fun file(context: Context, video: Boolean) = File(context.filesDir, if (video) "profile_cover.mp4" else "profile_cover.jpg")

    suspend fun save(context: Context, uri: Uri, video: Boolean): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        runCatching {
            val tmp = File(app.filesDir, "profile_cover.tmp")
            tmp.delete()
            if (video) {
                app.contentResolver.openInputStream(uri)!!.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (tmp.length() <= 0L || !SafeBannerVideo.probe(tmp).first) { tmp.delete(); return@runCatching false }
            } else {
                // foto: didekode lalu disimpan ulang sebagai JPEG (maks 1600 px), jadi PNG/HEIC/foto besar tetap bisa
                val src = android.graphics.ImageDecoder.createSource(app.contentResolver, uri)
                val bmp = android.graphics.ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > 1600) {
                        val f = 1600f / longest
                        decoder.setTargetSize((info.size.width * f).toInt().coerceAtLeast(1), (info.size.height * f).toInt().coerceAtLeast(1))
                    }
                }
                val ok = tmp.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
                if (!ok || tmp.length() <= 0L) { tmp.delete(); return@runCatching false }
            }
            file(app, !video).delete()
            val target = file(app, video)
            target.delete()
            if (!tmp.renameTo(target)) return@runCatching false
            app.dataStore.edit {
                it[ProfileCoverKindKey] = if (video) "video" else "image"
                it[ProfileCoverVersionKey] = System.currentTimeMillis()
            }
            true
        }.getOrDefault(false)
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        file(app, true).delete(); file(app, false).delete()
        app.dataStore.edit {
            it[ProfileCoverKindKey] = ""
            it[ProfileCoverVersionKey] = System.currentTimeMillis()
        }
    }
}

/** Sampul di bagian atas halaman, memudar ke hitam di bawah. Foto atau video (video diputar tanpa suara, berulang). */
@Composable
internal fun ProfileBanner(height: Dp, modifier: Modifier = Modifier, online: OnlineProfile? = null) {
    val context = LocalContext.current
    val (kind) = rememberPreference(ProfileCoverKindKey, "")
    val (version) = rememberPreference(ProfileCoverVersionKey, 0L)
    // di HP baru belum ada sampul lokal: pakai yang tersimpan di akun
    val remoteUrl = online?.coverUrl.takeIf { kind.isNullOrEmpty() }
    Box(modifier.fillMaxWidth().height(height)) {
        when (kind) {
            "video" -> LocalVideoBanner(ProfileCoverStore.file(context, true), version, Modifier.fillMaxSize())
            "image" -> AsyncImage(
                model = coil3.request.ImageRequest.Builder(context)
                    .data(ProfileCoverStore.file(context, false))
                    .memoryCacheKey("profile_cover_$version")
                    .diskCacheKey("profile_cover_$version")
                    .build(),
                contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
            else -> if (remoteUrl != null) {
                RemoteCover(remoteUrl, online?.coverKind, online?.coverVer ?: 0L, Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3A0A12), Color(0xFF0A0A0A)))))
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black)))
    }
}

/**
 * Tombol "Sampul": pasang, ganti, atau hapus. Harus digambar DI ATAS kolom yang bisa digulir, kalau tidak
 * sentuhannya ditelan kolom itu (penyebab sampul tidak bisa dipasang).
 */
@Composable
internal fun ProfileCoverMenu(online: OnlineProfile?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val (kind) = rememberPreference(ProfileCoverKindKey, "")
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val hasCover = !kind.isNullOrEmpty() || online?.coverUrl != null
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val isVideo = context.contentResolver.getType(uri)?.startsWith("video") == true
        busy = true
        scope.launch {
            val saved = ProfileCoverStore.save(context, uri, isVideo)
            if (!saved) {
                android.widget.Toast.makeText(context, "Sampul gagal dipasang. Coba pilih berkas lain.", android.widget.Toast.LENGTH_LONG).show()
            } else if (com.zann.zlys.online.OnlineAccount.currentUid != null) {
                val r = com.zann.zlys.online.OnlineAccount.uploadCover(ProfileCoverStore.file(context, isVideo), isVideo)
                if (r is com.zann.zlys.online.OnlineResult.Err) {
                    android.widget.Toast.makeText(context, "Tersimpan di HP, tapi belum terkirim: ${r.message}", android.widget.Toast.LENGTH_LONG).show()
                }
            }
            busy = false
        }
    }
    Box(modifier) {
        Text(
            text = if (busy) "Memproses..." else "Sampul",
            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.45f))
                .clickable(enabled = !busy) { menu = true }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(if (hasCover) "Ganti sampul" else "Pilih foto/video sampul") },
                onClick = {
                    menu = false
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                },
            )
            if (hasCover) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Hapus sampul", color = Color(0xFFFF5A5F)) },
                    onClick = {
                        menu = false
                        busy = true
                        scope.launch {
                            ProfileCoverStore.clear(context)
                            if (com.zann.zlys.online.OnlineAccount.currentUid != null) com.zann.zlys.online.OnlineAccount.removeCover()
                            busy = false
                        }
                    },
                )
            }
        }
    }
}

/** Sampul milik akun (punyamu di HP baru, atau milik pengguna lain): foto langsung dari URL, video diunduh ke cache lalu diputar. */
@Composable
fun RemoteCover(url: String, kind: String?, version: Long, modifier: Modifier = Modifier) {
    if (kind != "video") {
        AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
        return
    }
    val context = LocalContext.current
    var file by remember(url, version) { mutableStateOf<File?>(null) }
    LaunchedEffect(url, version) {
        file = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "cover_video").apply { mkdirs() }
                val target = File(dir, "${url.hashCode()}_$version.mp4")
                if (target.isFile && target.length() > 0L) return@runCatching target
                dir.listFiles()?.forEach { it.delete() }
                val tmp = File(dir, "dl.part")
                java.net.URL(url).openStream().use { i -> tmp.outputStream().use { i.copyTo(it) } }
                if (tmp.length() > 0L && tmp.renameTo(target)) target else null
            }.getOrNull()
        }
    }
    file?.let { LocalVideoBanner(it, version, modifier) }
}

private fun listenText(ms: Long): String {
    val h = ms / 3_600_000L
    val m = (ms / 60_000L) % 60L
    return if (h > 0) "${h}j ${m}m" else "${m}m"
}

/** Tag di bawah nama, meta, tiga kotak statistik, dan kartu "Sedang mendengarkan" (seperti 2.1.7). */
@Composable
internal fun ProfileInfoBlock(
    online: OnlineProfile?,
    friendCount: Int?,
    allTime: ListenTotal?,
    streakCurrent: Int,
    streakBest: Int,
    joinedText: String,
    inset: Dp,
    showNowListening: Boolean = true,
    chatStreak: Int = 0,
) {
    val accent = online?.badgeColor?.let { Color(it) } ?: OnlineBadgeBlue
    val card = Color.White.copy(alpha = 0.07f)
    val muted = Color.White.copy(alpha = 0.6f)
    val tags = buildList {
        online?.badgeTag?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (online?.username?.equals("zann", true) == true) { if ("DEVELOPER" !in this) add(0, "DEVELOPER"); if ("OWNER" !in this) add("OWNER") }
    }.distinct()
    Column(Modifier.padding(horizontal = inset)) {
        if (tags.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                tags.forEach { OnlineTagPill(text = it, color = accent, fontSize = 12.sp) }
            }
        }
        Text(
            text = listOfNotNull(friendCount?.let { "$it teman" }, joinedText.takeIf { it.isNotBlank() }).joinToString("  ·  "),
            color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp),
        )
        online?.bio?.let {
            Text(it, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
        }
        com.zann.zlys.ui.component.ProfileBadgeRow(online, allTime?.songs ?: 0, Modifier.padding(top = 16.dp))
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(Modifier.weight(1f), listenText(allTime?.playTimeMs ?: 0L), "Waktu dengar", card)
            StatTile(Modifier.weight(1f), (allTime?.songs ?: 0).toString(), "Lagu diputar", card)
            StatTile(Modifier.weight(1f), "$streakCurrent hari", "Streak musik (terbaik $streakBest)", card)
        }
        com.zann.zlys.ui.component.StreakPair(streakCurrent, chatStreak, Modifier.padding(top = 12.dp))
        if (showNowListening) NowListeningCard(Modifier.padding(top = 14.dp))
    }
}

/** "LAGU FAVORIT" (maksimal 3, dipilih sendiri dari lagu yang disukai); ketuk untuk memutar. [onEdit] null = tidak bisa diedit (profil orang lain). */
@Composable
internal fun FavoriteSongsSection(
    songs: List<com.zann.zlys.online.FavSong>,
    inset: Dp,
    onEdit: (() -> Unit)? = null,
    onPlay: (com.zann.zlys.online.FavSong) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = inset, end = inset, top = 28.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "LAGU FAVORIT", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp, modifier = Modifier.weight(1f),
            )
            if (onEdit != null) {
                Text(
                    "Edit", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onEdit).padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
        if (songs.isEmpty()) {
            Text(
                if (onEdit != null) "Belum ada lagu favorit. Ketuk Edit untuk memilih maksimal 3 lagu yang sudah kamu sukai."
                else "Belum ada lagu favorit.",
                color = Color.White.copy(alpha = 0.5f), fontSize = 14.sp, modifier = Modifier.padding(horizontal = inset),
            )
        } else songs.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clickable { onPlay(s) }.padding(horizontal = inset, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = s.thumb, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f)),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Dialog edit: pilih maksimal 3 dari lagu yang sudah ditandai suka. */
@Composable
internal fun FavoriteSongsEditor(
    liked: List<com.zann.zlys.db.entities.Song>?,
    current: List<com.zann.zlys.online.FavSong>,
    onDismiss: () -> Unit,
    onSave: (List<com.zann.zlys.online.FavSong>) -> Unit,
) {
    var picked by remember { mutableStateOf(current.map { it.id }) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lagu favorit (${picked.size}/3)") },
        text = {
            when {
                liked == null -> Text("Memuat...")
                liked.isEmpty() -> Text("Belum ada lagu yang disukai. Sukai (♥) lagu dulu, lalu pilih di sini.")
                else -> androidx.compose.foundation.lazy.LazyColumn(Modifier.height(380.dp)) {
                    items(liked, key = { it.id }) { song ->
                        val on = song.id in picked
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                picked = if (on) picked - song.id else if (picked.size < 3) picked + song.id else picked
                            }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = song.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                                Text(song.artists.joinToString(", ") { a -> a.name }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                            }
                            androidx.compose.material3.Checkbox(checked = on, onCheckedChange = null)
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                val byId = liked.orEmpty().associateBy { it.id }
                val prev = current.associateBy { it.id }
                onSave(picked.mapNotNull { id ->
                    byId[id]?.let { com.zann.zlys.online.FavSong(it.id, it.title, it.artists.joinToString(", ") { a -> a.name }, it.thumbnailUrl) } ?: prev[id]
                })
            }) { Text("Simpan") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun StatTile(modifier: Modifier, value: String, label: String, bg: Color) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 14.dp, vertical = 14.dp)) {
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Lagu yang sedang diputar, gaya Rich Presence: sampul, judul, artis, dan equalizer mini. */
@Composable
private fun NowListeningCard(modifier: Modifier = Modifier) {
    val connection = LocalPlayerConnection.current ?: return
    val meta by connection.mediaMetadata.collectAsState()
    val playing by connection.isPlaying.collectAsState()
    val m = meta ?: return
    val red = Color(0xFFFF3B5C)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(red.copy(alpha = 0.16f))
            .border(1.dp, red.copy(alpha = 0.25f), RoundedCornerShape(20.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = m.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f)),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("SEDANG MENDENGARKAN", color = red, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(m.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(m.artists.joinToString { it.name }, color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MiniEqualizer(playing, red)
    }
}

@Composable
private fun MiniEqualizer(playing: Boolean, color: Color) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "eq")
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.height(18.dp)) {
        listOf(520, 380, 640).forEach { ms ->
            val h by t.animateFloat(
                0.3f, 1f,
                androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(ms), androidx.compose.animation.core.RepeatMode.Reverse),
                label = "bar$ms",
            )
            Box(Modifier.width(4.dp).height((18f * (if (playing) h else 0.3f)).dp).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

/**
 * Video sebagai sampul profil (dari berkas lokal). Diputar berulang tanpa suara, dipotong agar memenuhi kotak.
 *
 * Dibuat aman dari crash:
 *  - memakai TextureView (bukan VideoView/SurfaceView) supaya stabil di dalam LazyColumn, efek kaca, dan layar FLAG_SECURE;
 *  - berkas diperiksa dulu di thread IO; kalau rusak/tidak bisa diputar, jatuh ke gambar bingkai pertama (poster), tidak crash;
 *  - semua panggilan MediaPlayer dibungkus runCatching dan error listener selalu mengembalikan true (tanpa dialog/force close);
 *  - MediaPlayer dilepas (release) saat layar ditutup, saat aplikasi ke latar belakang, dan saat video diganti (tidak bocor memori).
 *
 * [version] dipakai untuk memuat ulang saat video diganti.
 */
@Composable
internal fun LocalVideoBanner(file: File, version: Long, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    // null = sedang memeriksa, true = bisa diputar, false = tidak bisa (pakai poster).
    var playable by remember(file.path, version) { mutableStateOf<Boolean?>(null) }
    var poster by remember(file.path, version) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(file.path, version) {
        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { SafeBannerVideo.probe(file) }
        poster = result.second
        playable = result.first
    }
    val holder = remember(file.path, version) { SafeBannerVideo.Holder() }
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle, holder) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> { resumed = true; holder.play() }
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { resumed = false; holder.pause() }
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); holder.release() }
    }
    Box(modifier.fillMaxSize()) {
        poster?.let {
            androidx.compose.foundation.Image(
                bitmap = it.asImageBitmap(), contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
        if (playable == true) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> SafeBannerVideo.createView(ctx, file, holder) },
                onRelease = { holder.release() },
            )
        }
    }
}

/** Isi pemutar video sampul. Dipisah supaya semua urusan MediaPlayer ada di satu tempat yang aman. */
internal object SafeBannerVideo {
    class Holder {
        @Volatile var player: android.media.MediaPlayer? = null
        @Volatile var ready = false
        fun play() { runCatching { if (ready) player?.start() } }
        fun pause() { runCatching { if (ready && player?.isPlaying == true) player?.pause() } }
        @Synchronized fun release() {
            ready = false
            val p = player
            player = null
            runCatching { p?.setSurface(null) }
            runCatching { p?.reset() }
            runCatching { p?.release() }
        }
    }

    /** Periksa berkas: ada, tidak kosong, dan bisa dibaca metadatanya. Mengembalikan (bisa diputar, gambar poster). */
    fun probe(file: File): Pair<Boolean, android.graphics.Bitmap?> {
        if (!file.isFile || file.length() <= 0L) return false to null
        val r = android.media.MediaMetadataRetriever()
        return try {
            r.setDataSource(file.path)
            val hasVideo = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val frame = runCatching { r.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull()
            val small = frame?.let { downscale(it, 960) }
            hasVideo to small
        } catch (_: Throwable) {
            false to null
        } finally {
            runCatching { r.release() }
        }
    }

    private fun downscale(b: android.graphics.Bitmap, max: Int): android.graphics.Bitmap {
        val longest = maxOf(b.width, b.height)
        if (longest <= max) return b
        val f = max.toFloat() / longest
        return runCatching { android.graphics.Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true) }.getOrDefault(b)
    }

    /** Ambil satu bingkai video sebagai JPEG (untuk diunggah supaya teman bisa melihat sampulnya). Null kalau gagal. */
    fun posterJpeg(file: File, maxWidth: Int = 720): ByteArray? {
        val (_, frame) = probe(file)
        val bmp = frame ?: return null
        val w = minOf(maxWidth, bmp.width)
        val h = (bmp.height.toLong() * w / bmp.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        val out = java.io.ByteArrayOutputStream()
        return runCatching {
            android.graphics.Bitmap.createScaledBitmap(bmp, w, h, true).compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out)
            out.toByteArray()
        }.getOrNull()
    }

    fun createView(ctx: android.content.Context, file: File, holder: Holder): android.view.TextureView {
        val tv = android.view.TextureView(ctx)
        var surface: android.view.Surface? = null
        tv.surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                holder.release()
                try {
                    val s = android.view.Surface(st).also { surface = it }
                    val mp = android.media.MediaPlayer()
                    holder.player = mp
                    mp.setDataSource(file.path)
                    mp.setSurface(s)
                    mp.isLooping = true
                    mp.setVolume(0f, 0f)
                    mp.setOnVideoSizeChangedListener { _, vw, vh -> runCatching { fillCrop(tv, vw, vh) } }
                    mp.setOnPreparedListener { p ->
                        runCatching {
                            holder.ready = true
                            fillCrop(tv, p.videoWidth, p.videoHeight)
                            p.start()
                        }
                    }
                    // Error apa pun: ditelan (return true), tidak ada dialog dan tidak force close. Poster tetap terlihat.
                    mp.setOnErrorListener { _, _, _ -> holder.release(); true }
                    mp.prepareAsync()
                } catch (_: Throwable) {
                    holder.release()
                }
            }
            override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                runCatching { holder.player?.let { fillCrop(tv, it.videoWidth, it.videoHeight) } }
            }
            override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                holder.release()
                runCatching { surface?.release() }
                surface = null
                return true
            }
            override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) = Unit
        }
        return tv
    }

    /** Skala TextureView agar video memenuhi kotak dengan pemotongan (center-crop). */
    private fun fillCrop(tv: android.view.TextureView, vw: Int, vh: Int) {
        val w = tv.width.toFloat()
        val h = tv.height.toFloat()
        if (vw <= 0 || vh <= 0 || w <= 0f || h <= 0f) return
        val scale = maxOf(w / vw, h / vh)
        val m = android.graphics.Matrix()
        m.setScale(vw * scale / w, vh * scale / h, w / 2f, h / 2f)
        tv.setTransform(m)
    }
}
