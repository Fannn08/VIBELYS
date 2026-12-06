package com.zann.music.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zann.music.R
import com.zann.music.data.library.LibraryManager
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.ui.design.Artwork
import com.zann.music.ui.theme.SystemColors
import com.zann.music.ui.theme.VyoraGroupedCell
import com.zann.music.ui.theme.VyoraTextFaint

/**
 * Halaman "Kamu". Urutan menu (tetap, jangan diubah):
 *  1. Akun VIBELYS utama (foto, nama, tag kustom)   2. Streak            3. Kelola akun
 *  4. Riwayat (dengan thumbnail lagu)               5. Statistik dan recap (sudah termasuk Top Listener)
 *  6. Dengar bersama, Kenali lagu, Teman            7. Equalizer
 *  8. YouTube Music dan Spotify (berdampingan)      9. Pengaturan dan Tentang
 * Semua menu lain ada di halaman Pengaturan.
 */
@Composable
fun YouScreen(onBack: () -> Unit, onOpen: (String) -> Unit, onOpenProfile: () -> Unit) {
    val settings by SettingsRepository.settings.collectAsState()
    val labContext = androidx.compose.ui.platform.LocalContext.current
    val labEq by androidx.compose.runtime.remember { com.zann.zlys.eq.AudioLabGraph.get(labContext).store.eq }.collectAsState()
    val pendingFriendRequests by com.zann.music.data.profile.AccountSync.friendRequests.collectAsState()
    val spotify by com.zann.music.data.spotify.SpotifyAccount.profile.collectAsState()
    val recent by LibraryManager.recentSongs.collectAsState()

    SettingsPage(title = "Kamu", onBack = onBack) {
        // 1. Akun VIBELYS utama
        item(key = "you_profile") { ProfileSettingsRow(onClick = onOpenProfile) }
        // 2. Streak
        item(key = "you_streak") {
            com.zann.music.ui.screens.HomeStreakCard(
                onClick = { onOpen("streak") },
                modifier = Modifier.padding(horizontal = 0.dp, vertical = 12.dp),
            )
        }
        // 3. Kelola akun
        item(key = "you_manage") {
            SettingsGroup {
                SettingsNavRow(
                    title = "Kelola akun",
                    icon = Icons.Default.SwapHoriz, iconTint = SystemColors.Green,
                    onClick = { onOpen("profiles") }, divider = false,
                )
            }
        }
        // 4 + 5. Riwayat (dengan thumbnail) dan Statistik dan recap
        item(key = "you_history_stats") {
            SettingsGroup {
                SettingsRow(
                    title = "Riwayat",
                    icon = Icons.Default.History, iconTint = SystemColors.Orange,
                    onClick = { onOpen("riwayat") },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val thumbs = recent.take(3)
                            // Thumbnail 3 lagu terakhir, bertumpuk rapi.
                            Box {
                                thumbs.forEachIndexed { i, s ->
                                    Artwork(
                                        url = s.thumbnail, shape = CircleShape, placeholderSize = 12.dp,
                                        modifier = Modifier.offset(x = (i * 16).dp).size(28.dp)
                                            .border(1.5.dp, VyoraGroupedCell, CircleShape),
                                    )
                                }
                                if (thumbs.isNotEmpty()) Box(Modifier.width((28 + (thumbs.size - 1) * 16).dp).size(1.dp))
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = VyoraTextFaint, modifier = Modifier.padding(start = 4.dp).size(22.dp))
                        }
                    },
                )
                SettingsNavRow(
                    title = "Statistik dan recap",
                    icon = Icons.Default.Insights, iconTint = SystemColors.Blue,
                    subtitle = "Statistik, Recap, dan Top Listener",
                    onClick = { onOpen("stats") }, divider = false,
                )
            }
        }
        // 6. Dengar bersama, Kenali lagu, Teman
        item(key = "you_social") {
            SettingsGroup {
                SettingsNavRow(
                    title = "Dengar bersama",
                    icon = Icons.Default.Groups, iconTint = SystemColors.Green,
                    onClick = { onOpen("listen_together") },
                )
                SettingsNavRow(
                    title = "Kenali lagu",
                    icon = Icons.Default.Mic, iconTint = SystemColors.Red,
                    onClick = { onOpen("voice_search") },
                )
                SettingsNavRow(
                    title = "Teman",
                    icon = Icons.Default.Person, iconTint = SystemColors.Purple,
                    onClick = { onOpen("friends") },
                    badge = pendingFriendRequests.size.takeIf { it > 0 }?.toString(),
                    divider = false,
                )
            }
        }
        // 7. Audio Lab (dulu "Equalizer")
        item(key = "you_eq") {
            SettingsGroup {
                SettingsNavRow(
                    title = stringResource(R.string.settings_audio_lab),
                    icon = Icons.Default.Equalizer, iconTint = SystemColors.Pink,
                    value = stringResource(if (labEq.enabled) R.string.vyora_on else R.string.vyora_off),
                    onClick = { onOpen("equalizer") }, divider = false,
                )
            }
        }
        // 8. YouTube Music dan Spotify, berdampingan
        item(key = "you_accounts") {
            Box(Modifier.padding(vertical = 4.dp)) {
                IntegrationCards(
                    spotifyName = spotify?.name,
                    onYouTube = { onOpen("account") },
                    onSpotify = { onOpen("spotify") },
                )
            }
        }
        // 9. Pengaturan dan Tentang
        item(key = "you_settings") {
            SettingsGroup {
                SettingsNavRow(
                    title = "Pengaturan",
                    icon = Icons.Default.Settings, iconTint = SystemColors.Gray,
                    onClick = { onOpen("main") },
                )
                SettingsNavRow(
                    title = "Tentang",
                    icon = Icons.Default.Info, iconTint = SystemColors.Gray,
                    onClick = { onOpen("about") }, divider = false,
                )
            }
        }
    }
}
