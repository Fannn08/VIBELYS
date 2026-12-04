package com.zann.music.ui.screens.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.data.stats.SongStat

/** Tab di hub: 0 = Statistik, 1 = Recap, 2 = Top Listener. */
object StatsTab {
    const val STATS = 0
    const val RECAP = 1
    const val TOP = 2
}

/**
 * "Statistik dan recap": satu halaman, tiga tab.
 *  - Statistik: waktu dengar, grafik harian, ringkasan hari aktif/streak, artis dan lagu teratas.
 *  - Recap: kartu recap, cerita layar penuh, bagikan gambar.
 *  - Top Listener: peringkat lagu yang paling sering didengar.
 */
@Composable
fun StatsHubScreen(
    onBack: () -> Unit,
    onPlayRecap: (List<SongStat>) -> Unit,
    initialTab: Int = StatsTab.STATS,
) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    // Saat cerita recap layar penuh terbuka, judul dan tab disembunyikan supaya tidak menumpuk.
    var storyOpen by remember { mutableStateOf(false) }
    val labels = listOf("Statistik", "Recap", "Top Listener")

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            if (!storyOpen) {
                Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp)) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
                        Text(
                            "Statistik dan recap", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                    Row(Modifier.padding(top = 4.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        labels.forEachIndexed { i, label -> Pill(label, tab == i) { tab = i } }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    StatsTab.STATS -> TopListenerScreen(onBack = onBack, embedded = true, section = 0)
                    StatsTab.RECAP -> RecapScreen(onBack = onBack, onPlay = onPlayRecap, embedded = true, onStoryChange = { storyOpen = it })
                    else -> TopListenerScreen(onBack = onBack, embedded = true, section = 1)
                }
            }
        }
    }
}
