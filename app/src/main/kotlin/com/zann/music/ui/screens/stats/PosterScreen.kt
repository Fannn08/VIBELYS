package com.zann.music.ui.screens.stats

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zann.music.data.stats.ListeningStats
import com.zann.music.data.stats.topSongs
import com.zann.music.ui.player.LyricsCardRenderer
import com.zann.music.ui.poster.PosterRenderer
import com.zann.music.ui.poster.PosterSong
import com.zann.music.ui.poster.PosterStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/** Poster lagu ala Auralys: foto sendiri + sampai 5 kartu pemutar, 9:16 (TikTok) atau 16:9 (YouTube). */
@Composable
fun PosterScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by ListeningStats.snapshot.collectAsState()
    val candidates = remember(snapshot) { snapshot.topSongs(null, 30) }
    val chosen = remember { mutableStateListOf<String>() }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var style by remember { mutableStateOf(PosterStyle(seed = Random.nextLong())) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    val covers = remember { HashMap<String, Bitmap?>() }

    LaunchedEffect(candidates) {
        if (chosen.isEmpty()) chosen.addAll(candidates.take(2).map { it.id })
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { photo = withContext(Dispatchers.IO) { PosterRenderer.loadBitmap(context, uri, 1600) } }
    }

    LaunchedEffect(photo, style, chosen.toList(), candidates) {
        val songs = withContext(Dispatchers.IO) {
            chosen.mapNotNull { id -> candidates.firstOrNull { it.id == id } }.map { s ->
                if (!covers.containsKey(s.id)) covers[s.id] = PosterRenderer.loadBitmap(context, s.thumbnail, 600)
                PosterSong(s.title, s.artist, covers[s.id])
            }
        }
        preview = withContext(Dispatchers.Default) { PosterRenderer.renderPoster(photo, songs, style) }
    }

    StatsPage(title = "Poster lagu", subtitle = "Foto kamu + kartu lagu, siap untuk TikTok atau YouTube", onBack = onBack) {
        item(key = "preview") {
            preview?.let {
                Image(
                    it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
        }
        item(key = "ratio") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(style.portrait, { style = style.copy(portrait = true) }, label = { Text("9:16 TikTok") })
                FilterChip(!style.portrait, { style = style.copy(portrait = false) }, label = { Text("16:9 YouTube") })
                FilledTonalButton(onClick = { style = style.copy(seed = Random.nextLong(), cardStyle = Random.nextInt(3), cardGlow = 0.2f + Random.nextFloat() * 0.5f) }) { Text("Acak desain") }
            }
        }
        item(key = "photo") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(if (photo == null) "Pilih foto" else "Ganti foto") }
                FilledTonalButton(onClick = { photo = null }, enabled = photo != null) { Text("Hapus foto") }
                FilledTonalButton(onClick = { style = style.copy(mirror = !style.mirror) }) { Text("Cermin") }
                FilledTonalButton(onClick = { style = style.copy(rotateQuarter = style.rotateQuarter + 1) }) { Text("Putar") }
            }
        }
        item(key = "sliders") {
            Column {
                Labeled("Ukuran", style.photoScale, 0.5f..3f) { style = style.copy(photoScale = it) }
                Labeled("Geser kiri-kanan", style.photoX, -1f..1f) { style = style.copy(photoX = it) }
                Labeled("Geser atas-bawah", style.photoY, -1f..1f) { style = style.copy(photoY = it) }
                Labeled("Gelap", style.dark, 0f..0.85f) { style = style.copy(dark = it) }
                Labeled("Kabur", style.blur, 0f..1f) { style = style.copy(blur = it) }
                Labeled("Cahaya kartu", style.cardGlow, 0f..1f) { style = style.copy(cardGlow = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Kaca", "Gelap", "Terang").forEachIndexed { i, n -> FilterChip(style.cardStyle == i, { style = style.copy(cardStyle = i) }, label = { Text(n) }) }
                }
            }
        }
        item(key = "songs_label") { SectionLabel("PILIH LAGU (MAKS. 5)") }
        if (candidates.isEmpty()) item(key = "empty") { Text("Dengarkan beberapa lagu dulu, nanti muncul di sini.", color = mutedColor()) }
        items(candidates.size, key = { candidates[it].id }) { i ->
            val s = candidates[i]
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = s.id in chosen, onCheckedChange = { on ->
                    if (on && chosen.size < 5) chosen.add(s.id) else if (!on) chosen.remove(s.id)
                })
                Column(Modifier.weight(1f)) {
                    Text(s.title, maxLines = 1, color = MaterialTheme.colorScheme.onSurface)
                    Text(s.artist, maxLines = 1, color = mutedColor())
                }
            }
        }
        item(key = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 12.dp)) {
                Button(onClick = {
                    preview?.let { b -> Toast.makeText(context, if (LyricsCardRenderer.saveToGallery(context, b)) "Tersimpan di Pictures/VIBELYS" else "Gagal menyimpan", Toast.LENGTH_SHORT).show() }
                }) { Text("Simpan") }
                FilledTonalButton(onClick = {
                    preview?.let { b -> LyricsCardRenderer.share(context, LyricsCardRenderer.writeShareFile(context, b), "Bagikan poster") }
                }) { Text("Bagikan") }
            }
        }
    }
}

@Composable
private fun Labeled(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = MaterialTheme.colorScheme.onSurface)
            Text("${(value * 100).toInt()}%", color = mutedColor())
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
