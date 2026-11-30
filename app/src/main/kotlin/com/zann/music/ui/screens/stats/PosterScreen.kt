package com.zann.music.ui.screens.stats

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.zann.music.ui.poster.PosterCutout
import com.zann.music.ui.poster.PosterRenderer
import com.zann.music.ui.poster.PosterSong
import com.zann.music.ui.poster.PosterStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

private val Tabs = listOf("Foto", "Kartu", "Gaya kartu", "Gaya latar", "Efek", "Teks", "Stiker", "Lagu", "Ekspor")
private val StickerSet = listOf("✨", "🎧", "🎵", "💿", "🔥", "💜", "🌙", "⭐", "🖤", "🎤", "🌊", "🦋")

/** Poster lagu ala Auralys: editor bertab. Foto + kartu pemutar mini, teks, stiker, lalu ekspor PNG/JPEG. */
@Composable
fun PosterScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by ListeningStats.snapshot.collectAsState()
    val candidates = remember(snapshot) { snapshot.topSongs(null, 30) }
    val chosen = remember { mutableStateListOf<String>() }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var cut by remember { mutableStateOf<Bitmap?>(null) }
    var cutting by remember { mutableStateOf(false) }
    var style by remember { mutableStateOf(PosterStyle(seed = Random.nextLong())) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var tab by remember { mutableStateOf(0) }
    var jpeg by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf(0.92f) }
    val covers = remember { HashMap<String, Bitmap?>() }

    LaunchedEffect(candidates) { if (chosen.isEmpty()) chosen.addAll(candidates.take(2).map { it.id }) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { cut = null; photo = withContext(Dispatchers.IO) { PosterRenderer.loadBitmap(context, uri, 1600) } }
    }
    LaunchedEffect(photo, cut, style, chosen.toList(), candidates) {
        val songs = withContext(Dispatchers.IO) {
            chosen.mapNotNull { id -> candidates.firstOrNull { it.id == id } }.map { s ->
                if (!covers.containsKey(s.id)) covers[s.id] = PosterRenderer.loadBitmap(context, s.thumbnail, 600)
                PosterSong(s.title, s.artist, covers[s.id])
            }
        }
        preview = withContext(Dispatchers.Default) { PosterRenderer.renderPoster(photo, songs, style, cut) }
    }
    fun save() {
        val b = preview ?: return
        scope.launch {
            val ok = withContext(Dispatchers.IO) { LyricsCardRenderer.saveToGallery(context, b, jpeg, (quality * 100).toInt(), "VIBELYS-poster") }
            Toast.makeText(context, if (ok) "Tersimpan di Pictures/VIBELYS" else "Gagal menyimpan", Toast.LENGTH_SHORT).show()
        }
    }
    fun share() { preview?.let { LyricsCardRenderer.share(context, LyricsCardRenderer.writeShareFile(context, it), "Bagikan poster") } }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Kembali") }
            Text("Poster lagu", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { style = PosterStyle(seed = Random.nextLong()) }) { Text("Reset") }
            Button(onClick = { save() }, enabled = preview != null) { Text("Simpan") }
        }
        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            preview?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(style.portrait, { style = style.copy(portrait = true) }, label = { Text("9:16 TikTok") })
            FilterChip(!style.portrait, { style = style.copy(portrait = false) }, label = { Text("16:9 YouTube") })
            FilledTonalButton(onClick = { style = style.copy(seed = Random.nextLong(), cardStyle = Random.nextInt(3), cardGlow = 0.2f + Random.nextFloat() * 0.5f) }) { Text("Acak desain") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tabs.forEachIndexed { i, n -> FilterChip(tab == i, { tab = i }, label = { Text(n) }) }
        }
        Column(Modifier.fillMaxWidth().height(230.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            when (tab) {
                0 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(if (photo == null) "Pilih foto" else "Ganti foto") }
                        FilledTonalButton(onClick = { photo = null; cut = null }, enabled = photo != null) { Text("Hapus foto") }
                    }
                    FilledTonalButton(
                        enabled = photo != null && !cutting,
                        onClick = {
                            val src = photo ?: return@FilledTonalButton
                            if (cut != null) { cut = null; return@FilledTonalButton }
                            cutting = true
                            scope.launch {
                                val r = withContext(Dispatchers.Default) { runCatching { PosterCutout.cut(src) }.getOrNull() }
                                cutting = false
                                if (r == null) Toast.makeText(context, "Gagal memotong latar", Toast.LENGTH_SHORT).show() else cut = r
                            }
                        },
                    ) { Text(if (cutting) "Memotong…" else if (cut != null) "Kembalikan latar" else "Potong latar (orang)") }
                    Labeled("Ukuran", style.photoScale, 0.5f..3f) { style = style.copy(photoScale = it) }
                    Labeled("Geser kiri-kanan", style.photoX, -1f..1f) { style = style.copy(photoX = it) }
                    Labeled("Geser atas-bawah", style.photoY, -1f..1f) { style = style.copy(photoY = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { style = style.copy(mirror = !style.mirror) }) { Text("Cermin") }
                        FilledTonalButton(onClick = { style = style.copy(rotateQuarter = style.rotateQuarter + 1) }) { Text("Putar") }
                        FilledTonalButton(onClick = { style = style.copy(grayscale = !style.grayscale) }) { Text(if (style.grayscale) "Warna asli" else "Hitam-putih") }
                    }
                }
                1 -> {
                    Labeled("Ukuran kartu", style.cardScale, 0.5f..1.6f) { style = style.copy(cardScale = it) }
                    Labeled("Cahaya kartu", style.cardGlow, 0f..1f) { style = style.copy(cardGlow = it) }
                    FilledTonalButton(onClick = { style = style.copy(seed = Random.nextLong()) }) { Text("Acak posisi kartu") }
                }
                2 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Kaca", "Gelap", "Terang").forEachIndexed { i, n -> FilterChip(style.cardStyle == i, { style = style.copy(cardStyle = i) }, label = { Text(n) }) }
                }
                3 -> {
                    Labeled("Gelap", style.dark, 0f..0.85f) { style = style.copy(dark = it) }
                    Labeled("Kabur", style.blur, 0f..1f) { style = style.copy(blur = it) }
                }
                4 -> Labeled("Vinyet (tepi gelap)", style.vignette, 0f..0.9f) { style = style.copy(vignette = it) }
                5 -> {
                    OutlinedTextField(style.text, { style = style.copy(text = it.take(40)) }, label = { Text("Teks di poster") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Labeled("Ukuran teks", style.textSize, 0.03f..0.12f) { style = style.copy(textSize = it) }
                    Labeled("Posisi teks", style.textY, 0.1f..0.95f) { style = style.copy(textY = it) }
                }
                6 -> {
                    Text("Ketuk untuk menambah/menghapus stiker", color = mutedColor())
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StickerSet.forEach { e ->
                            FilterChip(e in style.stickers, { style = style.copy(stickers = if (e in style.stickers) style.stickers - e else style.stickers + e) }, label = { Text(e) })
                        }
                    }
                }
                7 -> {
                    if (candidates.isEmpty()) Text("Dengarkan beberapa lagu dulu, nanti muncul di sini.", color = mutedColor())
                    Text("Pilih lagu (maks. 5)", color = mutedColor())
                    candidates.forEach { s ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = s.id in chosen, onCheckedChange = { on -> if (on && chosen.size < 5) chosen.add(s.id) else if (!on) chosen.remove(s.id) })
                            Column(Modifier.weight(1f)) {
                                Text(s.title, maxLines = 1, color = MaterialTheme.colorScheme.onSurface)
                                Text(s.artist, maxLines = 1, color = mutedColor())
                            }
                        }
                    }
                }
                else -> {
                    Text("Format", color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!jpeg, { jpeg = false }, label = { Text("PNG") })
                        FilterChip(jpeg, { jpeg = true }, label = { Text("JPEG") })
                    }
                    if (jpeg) Labeled("Kualitas", quality, 0.5f..1f) { quality = it }
                    Text("Ukuran: ${if (style.portrait) "1080 × 1920 px 9:16" else "1920 × 1080 px 16:9"}", color = mutedColor(), modifier = Modifier.padding(vertical = 6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { save() }) { Text("Simpan") }
                        FilledTonalButton(onClick = { share() }) { Text("Bagikan") }
                    }
                }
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
