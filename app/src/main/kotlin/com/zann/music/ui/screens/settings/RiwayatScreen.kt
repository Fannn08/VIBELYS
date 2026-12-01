package com.zann.music.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zann.music.data.library.LibraryManager
import com.zann.music.data.youtube.SimpleItem
import com.zann.music.playback.PlayerManager
import com.zann.music.ui.design.Artwork
import com.zann.music.ui.theme.VyoraGroupedCell
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted

/** Riwayat putar: lagu yang terakhir diputar (paling baru di atas), lengkap dengan thumbnail sampul. Ketuk untuk memutar dari daftar itu. */
@Composable
fun RiwayatScreen(onBack: () -> Unit) {
    val recent by LibraryManager.recentSongs.collectAsState()
    val songs: List<SimpleItem> = recent
    SettingsPage(title = "Riwayat", onBack = onBack) {
        if (songs.isEmpty()) {
            item(key = "riwayat_empty") {
                Text(
                    "Belum ada lagu yang diputar.", color = VyoraTextMuted,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                )
            }
        } else {
            itemsIndexed(songs, key = { i, s -> "riwayat_${i}_${s.id}" }) { i, s ->
                val shape = RoundedCornerShape(
                    topStart = if (i == 0) 22.dp else 0.dp, topEnd = if (i == 0) 22.dp else 0.dp,
                    bottomStart = if (i == songs.lastIndex) 22.dp else 0.dp, bottomEnd = if (i == songs.lastIndex) 22.dp else 0.dp,
                )
                Box(Modifier.fillMaxWidth().clip(shape).background(VyoraGroupedCell)) {
                    HistoryRow(s, onClick = { PlayerManager.setQueue(songs, i) })
                }
            }
        }
    }
}

/** Satu baris riwayat: thumbnail album/lagu yang rapi di kiri, judul dan artis di kanan. */
@Composable
fun HistoryRow(song: SimpleItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = song.thumbnail,
            shape = RoundedCornerShape(12.dp),
            placeholderSize = 22.dp,
            contentDescription = song.title,
            modifier = Modifier.size(54.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, color = VyoraText, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (song.artist.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(song.artist, color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
