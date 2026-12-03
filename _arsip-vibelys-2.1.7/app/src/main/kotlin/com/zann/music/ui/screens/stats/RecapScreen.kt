package com.zann.music.ui.screens.stats

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zann.music.data.stats.ArtistStat
import com.zann.music.data.stats.ListeningStats
import com.zann.music.data.stats.SongStat
import com.zann.music.data.stats.songsPlayed
import com.zann.music.data.stats.topArtists
import com.zann.music.data.stats.topSongs
import com.zann.music.data.stats.totalMs
import com.zann.music.ui.player.LyricsCardRenderer
import com.zann.music.ui.poster.PosterRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate

private enum class RecapRange(val label: String) { YEAR("Tahun ini"), D30("30 hari terakhir"), ALL("Sepanjang waktu") }

/**
 * Recap ala Auralys: kartu ringkasan, pilihan rentang, "Putar Recap" (cerita layar penuh + memutar lagu-lagu recap) dan "Tonton Recap" (cerita saja),
 * daftar lagu & artis teratas, lalu "Bagikan Recap" sebagai gambar 9:16.
 */
@Composable
fun RecapScreen(onBack: () -> Unit, onPlay: (List<SongStat>) -> Unit = {}, embedded: Boolean = false, onStoryChange: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val snapshot by ListeningStats.snapshot.collectAsState()
    var range by remember { mutableStateOf(RecapRange.YEAR) }
    var story by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    val today = remember { LocalDate.now() }
    val days: Int? = when (range) { RecapRange.YEAR -> today.dayOfYear; RecapRange.D30 -> 30; RecapRange.ALL -> null }
    val songs = remember(snapshot, range) { snapshot.topSongs(days, 5) }
    val artists = remember(snapshot, range) { snapshot.topArtists(days, 5) }
    val minutes = remember(snapshot, range) { snapshot.totalMs(days) / 60_000L }
    val songCount = remember(snapshot, range) { snapshot.songsPlayed(days) }
    val title = if (range == RecapRange.YEAR) "Recap kamu ${today.year}" else "Recap ${range.label.lowercase()}"

    LaunchedEffect(snapshot, range) {
        val covers = withContext(Dispatchers.IO) { songs.map { it to PosterRenderer.loadBitmap(context, it.thumbnail, 300) } }
        val all = snapshot.topSongs(days, 300)
        val artistCovers = withContext(Dispatchers.IO) {
            artists.associate { a -> a.name to all.firstOrNull { it.artist == a.name }?.let { PosterRenderer.loadBitmap(context, it.thumbnail, 200) } }
        }
        image = withContext(Dispatchers.Default) { PosterRenderer.renderRecap(today.year, minutes, songCount, covers, artists, title, artistCovers) }
    }

    // Beri tahu hub supaya judul/tab disembunyikan saat cerita layar penuh terbuka.
    LaunchedEffect(story) { onStoryChange(story) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onStoryChange(false) } }
    if (story) {
        BackHandler { story = false }
        RecapStory(title, minutes, songCount, songs, artists, image, onClose = { story = false })
        return
    }

    StatsPage(title = "Recap", subtitle = null, onBack = onBack, embedded = embedded) {
        item(key = "hero") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)).padding(20.dp)) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(minutes.toString(), fontSize = 56.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 6.dp))
                Text("menit didengarkan", color = mutedColor(), fontSize = 16.sp)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("$songCount lagu"); Pill("${artists.size} artis")
                }
            }
        }
        item(key = "range") {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecapRange.entries.forEach { r -> FilterChip(range == r, { range = r }, label = { Text(r.label) }) }
            }
        }
        item(key = "play") {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Putar Recap: cerita dibuka sambil memutar lagu-lagu yang ada di recap (urut dari paling sering).
                Button(onClick = { if (songs.isNotEmpty()) onPlay(songs); story = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("▶  Putar Recap", fontWeight = FontWeight.SemiBold) }
                FilledTonalButton(onClick = { story = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Tonton Recap") }
            }
        }
        item(key = "songs_label") { Text("Lagu teratas", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp)) }
        item(key = "songs") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)).padding(vertical = 6.dp)) {
                if (songs.isEmpty()) Text("Dengarkan beberapa lagu dulu.", color = mutedColor(), modifier = Modifier.padding(16.dp))
                songs.forEachIndexed { i, s ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", color = if (i == 0) Color(0xFFE8737C) else mutedColor(), fontWeight = FontWeight.Bold, modifier = Modifier.width(26.dp))
                        AsyncImage(s.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(s.title, maxLines = 1, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text("${s.artist} · ${maxOf(1L, s.ms / 60_000L)} mnt", maxLines = 1, color = mutedColor(), fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        item(key = "artists_label") { Text("Artis teratas", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp)) }
        item(key = "artists") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)).padding(vertical = 6.dp)) {
                artists.forEachIndexed { i, a ->
                    val cover = songs.firstOrNull { it.artist == a.name }?.thumbnail ?: snapshot.topSongs(days, 200).firstOrNull { it.artist == a.name }?.thumbnail
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", color = if (i == 0) Color(0xFFE8737C) else mutedColor(), fontWeight = FontWeight.Bold, modifier = Modifier.width(26.dp))
                        AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = Modifier.size(46.dp).clip(CircleShape))
                        Text(a.name, maxLines = 1, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f).padding(start = 12.dp))
                        Text("${maxOf(1L, a.ms / 60_000L)} mnt", color = mutedColor())
                    }
                }
            }
        }
        item(key = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 16.dp)) {
                Button(onClick = {
                    image?.let { Toast.makeText(context, if (LyricsCardRenderer.saveToGallery(context, it)) "Tersimpan di Pictures/VIBELYS" else "Gagal menyimpan", Toast.LENGTH_SHORT).show() }
                }) { Text("Simpan") }
                FilledTonalButton(onClick = { image?.let { LyricsCardRenderer.share(context, LyricsCardRenderer.writeShareFile(context, it), "Bagikan recap") } }) { Text("Bagikan Recap") }
            }
        }
    }
}

@Composable
private fun Pill(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)).padding(horizontal = 12.dp, vertical = 5.dp))
}

/** Cerita layar penuh: halaman otomatis maju tiap beberapa detik, ketuk untuk lanjut, tombol X untuk keluar. */
@Composable
private fun RecapStory(title: String, minutes: Long, songCount: Int, songs: List<SongStat>, artists: List<ArtistStat>, image: Bitmap?, onClose: () -> Unit) {
    val context = LocalContext.current
    val pageCount = 5
    var page by remember { mutableStateOf(0) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(page) {
        if (page >= pageCount - 1) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(4500))
        page++
    }
    val palettes = listOf(
        listOf(Color(0xFF9B5A7A), Color(0xFF3A2431)), listOf(Color(0xFF7A4A8F), Color(0xFF2A1B3A)),
        listOf(Color(0xFF8F5A4A), Color(0xFF301D1A)), listOf(Color(0xFF4A6A8F), Color(0xFF1A2430)), listOf(Color(0xFF8F5A7A), Color(0xFF241A2A)),
    )
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(palettes[page.coerceIn(0, 4)])).clickable { if (page < pageCount - 1) page++ },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(pageCount) { i ->
                    Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.3f))) {
                        val f = when { i < page -> 1f; i == page -> if (page >= pageCount - 1) 1f else progress.value; else -> 0f }
                        Box(Modifier.fillMaxWidth(f).height(3.dp).background(Color.White))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("✕", color = Color.White, fontSize = 22.sp, modifier = Modifier.clickable(onClick = onClose).padding(8.dp))
            }
            AnimatedContent(page, transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) }, modifier = Modifier.weight(1f).fillMaxWidth(), label = "recapPage") { p ->
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    when (p) {
                        0 -> { Text(title, color = Color.White.copy(alpha = 0.8f), fontSize = 18.sp); Spacer(Modifier.height(14.dp)); Text("Musik diputar selama", color = Color.White.copy(alpha = 0.85f), fontSize = 20.sp)
                            val shown by animateCount(minutes)
                            Text(shown.toString(), color = Color.White, fontSize = 120.sp, fontWeight = FontWeight.ExtraBold)
                            Text("menit", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
                            Text("$songCount lagu · ${artists.size} artis", color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp)) }
                        1 -> { Text("Lagu yang paling kamu putar", color = Color.White.copy(alpha = 0.85f), fontSize = 20.sp)
                            songs.firstOrNull()?.let { s ->
                                Spacer(Modifier.height(18.dp))
                                AsyncImage(s.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.size(220.dp).clip(RoundedCornerShape(22.dp)))
                                Text(s.title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 16.dp), maxLines = 2)
                                Text(s.artist, color = Color.White.copy(alpha = 0.75f), fontSize = 18.sp)
                            } }
                        2 -> { Text("Lagu teratas", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold); Spacer(Modifier.height(14.dp))
                            songs.forEachIndexed { i, s -> Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", color = Color.White.copy(alpha = 0.7f), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
                                AsyncImage(s.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
                                Column(Modifier.padding(start = 12.dp)) { Text(s.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 17.sp); Text(s.artist, color = Color.White.copy(alpha = 0.7f), maxLines = 1, fontSize = 14.sp) } } } }
                        3 -> { Text("Artis teratas", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold); Spacer(Modifier.height(14.dp))
                            artists.forEachIndexed { i, a -> Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", color = Color.White.copy(alpha = 0.7f), fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
                                Text(a.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                Text("${maxOf(1L, a.ms / 60_000L)} mnt", color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp) } } }
                        else -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(
                                painterResource(com.zann.music.R.drawable.vibelys_logo), null,
                                modifier = Modifier.size(96.dp).clip(CircleShape),
                            )
                            Text("VIBELYS", color = Color.White, fontSize = 22.sp, letterSpacing = 6.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                            Text("Itulah Recap kamu", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 24.dp), fontFamily = FontFamily.Serif)
                            Text("Terima kasih sudah mendengarkan bersama VIBELYS.", color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
                            Button(onClick = { image?.let { LyricsCardRenderer.share(context, LyricsCardRenderer.writeShareFile(context, it), "Bagikan recap") } }, enabled = image != null) { Text("Bagikan Recap") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun animateCount(target: Long): androidx.compose.runtime.State<Long> {
    val state = remember(target) { mutableStateOf(0L) }
    LaunchedEffect(target) {
        val steps = 40
        for (i in 1..steps) { state.value = target * i / steps; delay(25) }
        state.value = target
    }
    return state
}
