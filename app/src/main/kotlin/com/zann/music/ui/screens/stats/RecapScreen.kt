package com.zann.music.ui.screens.stats

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.zann.music.data.stats.ListeningStats
import com.zann.music.data.stats.songsPlayed
import com.zann.music.data.stats.topArtists
import com.zann.music.data.stats.topSongs
import com.zann.music.data.stats.totalMs
import com.zann.music.ui.player.LyricsCardRenderer
import com.zann.music.ui.poster.PosterRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Recap tahunan: menit didengarkan, lagu teratas, artis teratas, dalam satu kartu yang bisa dibagikan. */
@Composable
fun RecapScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val snapshot by ListeningStats.snapshot.collectAsState()
    var image by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(snapshot) {
        val year = LocalDate.now().year
        val days = LocalDate.now().dayOfYear
        val songs = snapshot.topSongs(days, 5)
        val covers = withContext(Dispatchers.IO) { songs.map { it to PosterRenderer.loadBitmap(context, it.thumbnail, 300) } }
        image = withContext(Dispatchers.Default) {
            PosterRenderer.renderRecap(year, snapshot.totalMs(days) / 60_000L, snapshot.songsPlayed(days), covers, snapshot.topArtists(days, 5))
        }
    }

    StatsPage(title = "Recap", subtitle = "Rangkuman dengarmu tahun ini", onBack = onBack) {
        item(key = "card") {
            image?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth()) }
        }
        item(key = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 12.dp)) {
                Button(onClick = {
                    image?.let { Toast.makeText(context, if (LyricsCardRenderer.saveToGallery(context, it)) "Tersimpan di Pictures/VIBELYS" else "Gagal menyimpan", Toast.LENGTH_SHORT).show() }
                }) { Text("Simpan") }
                FilledTonalButton(onClick = {
                    image?.let { LyricsCardRenderer.share(context, LyricsCardRenderer.writeShareFile(context, it), "Bagikan recap") }
                }) { Text("Bagikan") }
            }
        }
    }
}
