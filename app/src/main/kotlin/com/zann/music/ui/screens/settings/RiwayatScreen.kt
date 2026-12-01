package com.zann.music.ui.screens.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zann.music.data.library.LibraryManager
import com.zann.music.data.youtube.SimpleItem
import com.zann.music.playback.PlayerManager
import com.zann.music.ui.theme.SystemColors
import com.zann.music.ui.theme.VyoraTextMuted

/** Riwayat putar: lagu yang terakhir diputar, paling baru di atas. Ketuk untuk memutar dari daftar itu. */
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
            item(key = "riwayat_list") {
                SettingsGroup {
                    songs.forEachIndexed { i, s ->
                        SettingsRow(
                            title = s.title,
                            icon = Icons.Default.MusicNote, iconTint = SystemColors.Orange,
                            onClick = { PlayerManager.setQueue(songs, i) },
                            divider = i != songs.lastIndex,
                        )
                    }
                }
            }
        }
    }
}
