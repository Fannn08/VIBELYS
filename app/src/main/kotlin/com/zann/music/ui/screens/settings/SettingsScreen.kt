@file:OptIn(coil.annotation.ExperimentalCoilApi::class)

package com.zann.music.ui.screens.settings

import com.zann.zlys.utils.audioLabStore
import android.content.Context
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.FolderDelete
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil.imageLoader
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.music.data.library.LibraryManager
import com.zann.music.data.library.SearchHistory
import com.zann.music.data.lyrics.LyricsRepository
import com.zann.music.data.settings.AccentChoice
import com.zann.music.data.settings.AppLanguage
import com.zann.music.data.settings.AudioQuality
import com.zann.music.data.settings.CacheSize
import com.zann.music.data.settings.GlassLook
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.data.settings.ThemeMode
import com.zann.music.data.settings.VideoArtwork
import com.zann.music.data.youtube.StreamResolver
import com.zann.music.playback.source.MediaCache
import com.zann.music.ui.theme.SystemColors
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraGroupedCell
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings root, laid out like Apple Music's settings: one short list of sections, details on their own pages
 * (Appearance, Audio Quality, Song Transitions, Downloads, Storage, Backup).
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpen: (String) -> Unit, onOpenProfile: () -> Unit = {}, section: String? = null) {
    val settings by SettingsRepository.settings.collectAsState()
    val pendingFriendRequests by com.zann.music.data.profile.AccountSync.friendRequests.collectAsState()
    val context = LocalContext.current
    var confirmReset by remember { mutableStateOf(false) }
    val clearedText = stringResource(R.string.cleared)
    val downloads by com.zann.music.data.download.Downloads.entries.collectAsState()
    val server by com.zann.music.data.server.MusicServer.config.collectAsState()
    val spotify by com.zann.music.data.spotify.SpotifyAccount.profile.collectAsState()
    val islandSettings by com.zann.music.data.island.IslandSettings.config.collectAsState()

    var settingsQuery by remember { mutableStateOf("") }
    // Judul halaman memakai nama akun yang sedang masuk, seperti nama di halaman "Kamu".
    val profiles by com.zann.music.data.profile.ProfileStore.profiles.collectAsState()
    val activeId by com.zann.music.data.profile.ProfileStore.activeId.collectAsState()
    val accountName = profiles.firstOrNull { it.id == activeId }?.username

    val sectionTitle = when (section) {
        "audio" -> "Suara dan pemutaran"
        "display" -> "Efek tampilan"
        "language" -> "Bahasa dan konten"
        "storage" -> "Penyimpanan"
        "integrations" -> "Integrasi"
        "privacy" -> "Privasi dan riwayat"
        else -> "Pengaturan"
    }
    SettingsPage(title = sectionTitle, onBack = onBack) {
        if (section == null) item(key = "settings_search") {
            SettingsSearchBar(settingsQuery) { settingsQuery = it }
        }
        if (section == null && settingsQuery.isNotBlank()) {
            item(key = "settings_search_results") {
                SettingsSearchResults(settingsQuery, onOpen)
            }
        } else {
        if (section == null) {
        item(key = "root_groups") {
            Column {
                SettingsGroup(header = "Umum") {
                    SettingsNavRow(
                        title = "Suara dan pemutaran", icon = Icons.Default.PlayArrow, iconTint = SystemColors.Red,
                        subtitle = "Kualitas, output, transisi, putar otomatis",
                        onClick = { onOpen("section/audio") },
                    )
                    SettingsNavRow(
                        title = stringResource(R.string.settings_appearance), icon = Icons.Default.Palette, iconTint = SystemColors.Indigo,
                        value = themeLabel(settings.themeMode),
                        onClick = { onOpen("appearance") },
                    )
                    SettingsNavRow(
                        title = "Efek tampilan", icon = Icons.Default.WaterDrop, iconTint = SystemColors.Teal,
                        subtitle = "Pulau dinamis, kaca cair, getar",
                        onClick = { onOpen("section/display") },
                    )
                    SettingsNavRow(
                        title = "Bahasa dan konten", icon = Icons.Default.Language, iconTint = SystemColors.Blue,
                        value = languageLabel(settings.language),
                        onClick = { onOpen("section/language") },
                    )
                    SettingsNavRow(
                        title = "Lirik dan terjemahan", icon = Icons.Default.Lyrics, iconTint = SystemColors.Pink,
                        onClick = { onOpen("lyrics") }, divider = false,
                    )
                }
                SettingsGroup(header = "Data") {
                    SettingsNavRow(
                        title = "Privasi dan riwayat", icon = Icons.Default.Info, iconTint = SystemColors.Green,
                        onClick = { onOpen("section/privacy") },
                    )
                    SettingsNavRow(
                        title = "Penyimpanan", icon = Icons.Default.Storage, iconTint = SystemColors.Gray,
                        subtitle = "Unduhan, cache, server musik",
                        onClick = { onOpen("section/storage") },
                    )
                    SettingsNavRow(
                        title = "Cadangan dan impor", icon = Icons.Default.Backup, iconTint = SystemColors.Blue,
                        onClick = { onOpen("backup") }, divider = false,
                    )
                }
                SettingsGroup(header = "Layanan") {
                    SettingsNavRow(
                        title = "Integrasi", icon = Icons.Default.Gamepad, iconTint = SystemColors.Indigo,
                        subtitle = "VIBELYS Tube, Discord, Scrobble",
                        onClick = { onOpen("section/integrations") }, divider = false,
                    )
                }
                SettingsGroup {
                    SettingsNavRow(
                        title = "Tentang VIBELYS", icon = Icons.Default.Info, iconTint = SystemColors.Gray,
                        onClick = { onOpen("about") }, divider = false,
                    )
                }
                SettingsGroup {
                    SettingsActionRow(
                        title = stringResource(R.string.reset_settings),
                        destructive = true,
                        onClick = { confirmReset = true },
                        divider = false,
                    )
                }
            }
        }
        }
        if (section == "audio") {
            item(key = "audio") {
                SettingsGroup(header = "Suara dan pemutaran") {
                    SettingsNavRow(
                        title = stringResource(R.string.audio_quality),
                        icon = Icons.Default.HighQuality, iconTint = SystemColors.Red,
                        value = qualityLabel(settings.audioQuality),
                        onClick = { onOpen("audio_quality") },
                    )
                    SettingsNavRow(
                        title = stringResource(R.string.settings_output),
                        icon = Icons.Default.SettingsInputComponent, iconTint = SystemColors.Teal,
                        value = outputModeLabel(settings.outputPcmMode),
                        onClick = { onOpen("output") },
                    )
                    SettingsNavRow(
                        title = stringResource(R.string.settings_transitions),
                        icon = Icons.Default.Tune, iconTint = SystemColors.Orange,
                        value = if (settings.crossfade) stringResource(R.string.seconds_short, settings.crossfadeSeconds.roundToInt())
                        else stringResource(R.string.vyora_off),
                        onClick = { onOpen("transitions") },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.sound_check),
                        icon = Icons.AutoMirrored.Filled.VolumeUp, iconTint = SystemColors.Purple,
                        checked = settings.loudnessNormalization,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(loudnessNormalization = v) } },
                        divider = false,
                    )
                }
            }
            item(key = "playback") {
                SettingsGroup(
                    header = stringResource(R.string.settings_playback),
                    footer = stringResource(R.string.autoplay_footer),
                ) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.autoplay),
                        icon = Icons.Default.AllInclusive, iconTint = SystemColors.Purple,
                        checked = settings.autoplay,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(autoplay = v) } },
                    )
                    if (settings.autoplay) {
                        SettingsSwitchRow(
                            title = stringResource(R.string.dont_repeat_suggestions),
                            icon = Icons.Default.Repeat, iconTint = SystemColors.Indigo,
                            checked = settings.dontRepeatSuggestions,
                            onCheckedChange = { v -> SettingsRepository.update { it.copy(dontRepeatSuggestions = v) } },
                        )
                        SettingsSwitchRow(
                            title = stringResource(R.string.prefer_songs),
                            icon = Icons.Default.MusicNote, iconTint = SystemColors.Red,
                            checked = settings.preferSongsOverVideos,
                            onCheckedChange = { v -> SettingsRepository.update { it.copy(preferSongsOverVideos = v) } },
                        )
                    }
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_background_playback),
                        subtitle = stringResource(R.string.settings_background_playback_desc),
                        icon = Icons.Default.PlayCircle, iconTint = SystemColors.Green,
                        checked = settings.backgroundPlayback,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(backgroundPlayback = v) } },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.pause_on_disconnect),
                        icon = Icons.Default.Headphones, iconTint = SystemColors.Blue,
                        checked = settings.pauseOnDisconnect,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(pauseOnDisconnect = v) } },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.skip_unavailable),
                        icon = Icons.Default.SkipNext, iconTint = SystemColors.Indigo,
                        checked = settings.skipUnavailable,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(skipUnavailable = v) } },
                    )
                    SettingsSwitchRow(
                        title = "Cegah lagu yang sama di antrean",
                        subtitle = "Lagu yang sudah ada di antrean tidak ditambahkan lagi.",
                        icon = Icons.Default.MusicNote, iconTint = SystemColors.Orange,
                        checked = settings.preventDuplicateQueue,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(preventDuplicateQueue = v) } },
                    )
                    SettingsSwitchRow(
                        title = "Jeda musik saat media dibisukan",
                        subtitle = "Musik berhenti saat volume media diturunkan sampai 0.",
                        icon = Icons.Default.Headphones, iconTint = SystemColors.Red,
                        checked = settings.pauseOnMute,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(pauseOnMute = v) } },
                    )
                    SettingsSwitchRow(
                        title = "Lanjutkan saat Bluetooth tersambung",
                        subtitle = "Musik otomatis diputar saat headset atau speaker Bluetooth tersambung.",
                        icon = Icons.Default.PlayCircle, iconTint = SystemColors.Blue,
                        checked = settings.resumeOnBluetooth,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(resumeOnBluetooth = v) } },
                    )
                    SettingsSwitchRow(
                        title = "Tetap putar saat bermain game",
                        subtitle = "Musik tidak berhenti saat game atau aplikasi lain meminta fokus suara.",
                        icon = Icons.Default.PlayCircle, iconTint = SystemColors.Green,
                        checked = settings.playDuringGames,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(playDuringGames = v) } },
                    )
                    SettingsSwitchRow(
                        title = "Hentikan musik saat aplikasi ditutup",
                        subtitle = "Musik berhenti saat aplikasi digeser dari daftar aplikasi terbuka.",
                        icon = Icons.Default.SkipNext, iconTint = SystemColors.Red,
                        checked = settings.stopOnClose,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(stopOnClose = v) } },
                        divider = false,
                    )
                }
            }
        }
        if (section == "display") {
            item(key = "general") {
                SettingsGroup(header = "Tampilan") {
                    SettingsNavRow(
                        title = stringResource(R.string.settings_appearance),
                        icon = Icons.Default.Palette, iconTint = SystemColors.Indigo,
                        value = themeLabel(settings.themeMode),
                        onClick = { onOpen("appearance") },
                    )
                    SettingsNavRow(
                        title = stringResource(R.string.island_title),
                        icon = Icons.Default.PhoneAndroid, iconTint = SystemColors.Purple,
                        value = if (islandSettings.enabled) stringResource(R.string.island_on) else stringResource(R.string.vyora_off),
                        onClick = { onOpen("island") },
                    )
                    SettingsNavRow(
                        title = stringResource(R.string.settings_liquid_glass),
                        icon = Icons.Default.WaterDrop, iconTint = SystemColors.Teal,
                        value = if (!settings.glass.enabled) stringResource(R.string.vyora_off) else glassLookLabel(settings.glass.style),
                        onClick = { onOpen("glass") },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_haptics),
                        icon = Icons.Default.Vibration, iconTint = SystemColors.Gray,
                        checked = settings.haptics,
                        onCheckedChange = { v -> SettingsRepository.update { it.copy(haptics = v) } },
                        divider = false,
                    )
                }
            }
        }
        if (section == "language") {
            item(key = "language") {
                SettingsGroup(header = "Bahasa dan konten") {
                    SettingsNavRow(
                        title = stringResource(R.string.settings_language),
                        icon = Icons.Default.Language, iconTint = SystemColors.Blue,
                        value = languageLabel(settings.language),
                        onClick = { onOpen("language") },
                        divider = false,
                    )
                }
            }
        }
        if (section == "storage") {
            item(key = "library") {
                SettingsGroup(header = "Penyimpanan") {
                    SettingsNavRow(
                        title = stringResource(R.string.downloads),
                        icon = Icons.Default.Download, iconTint = SystemColors.Blue,
                        value = downloads.size.takeIf { it > 0 }?.toString(),
                        onClick = { onOpen("downloads") },
                    )
                    SettingsNavRow(
                        title = stringResource(R.string.settings_storage),
                        icon = Icons.Default.Storage, iconTint = SystemColors.Gray,
                        value = cacheSizeLabel(settings.mediaCache),
                        onClick = { onOpen("storage") },
                    )
                    SettingsNavRow(
                        title = stringResource(R.string.server_title),
                        icon = Icons.Default.Dns, iconTint = SystemColors.Indigo,
                        value = stringResource(if (server != null) R.string.on else R.string.off),
                        onClick = { onOpen("server") },
                        divider = false,
                    )
                }
            }
        }
        if (section == "integrations") {
            item(key = "integrations") {
                SettingsGroup(header = stringResource(R.string.settings_integrations)) {
                    SettingsNavRow(
                        title = "VIBELYS Tube",
                        icon = Icons.Default.PlayArrow, iconTint = Color(0xFFFF0033),
                        onClick = { onOpen("zanntube") },
                    )
                    SettingsNavRow(
                        title = stringResource(R.string.discord_title),
                        icon = Icons.Default.Gamepad, iconTint = Color(0xFF5865F2),
                        value = stringResource(if (settings.discordPresence) R.string.on else R.string.off),
                        onClick = { onOpen("discord") },
                    )
                    SettingsNavRow(
                        title = stringResource(R.string.scrobble_title),
                        icon = Icons.Default.GraphicEq, iconTint = Color(0xFFD51007),
                        value = stringResource(if (settings.scrobbleLastFm || settings.scrobbleListenBrainz) R.string.on else R.string.off),
                        onClick = { onOpen("scrobble") },
                        divider = false,
                    )
                }
            }
        }
        if (section == "privacy") {
            item(key = "privacy_profile") {
                val pd by com.zann.music.data.profile.ProfileExtras.data.collectAsState()
                SettingsGroup(
                    header = "Profil",
                    footer = "Profil publik: orang lain bisa melihat bio, sampul, foto, favorit, dan statistikmu.",
                ) {
                    SettingsSwitchRow(
                        title = "Profil publik", icon = Icons.Default.Person, iconTint = SystemColors.Purple,
                        checked = pd.publicProfile,
                        onCheckedChange = { v -> com.zann.music.data.profile.ProfileExtras.setPublicProfile(v) },
                    )
                    SettingsSwitchRow(
                        title = "Tampilkan lagu yang sedang diputar", icon = Icons.Default.Headphones, iconTint = SystemColors.Green,
                        checked = pd.showListening,
                        onCheckedChange = { v -> com.zann.music.data.profile.ProfileExtras.setShowListening(v) },
                        divider = false,
                    )
                }
            }
            item(key = "privacy_data") {
                SettingsGroup(
                    header = "Riwayat dan data",
                    footer = if (com.zann.music.BuildConfig.ANALYTICS_URL.isNotBlank()) stringResource(R.string.analytics_footer) else null,
                ) {
                    if (com.zann.music.BuildConfig.ANALYTICS_URL.isNotBlank()) {
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_analytics),
                            icon = Icons.Default.Insights, iconTint = SystemColors.Blue,
                            checked = settings.analytics,
                            onCheckedChange = { v -> SettingsRepository.update { it.copy(analytics = v) } },
                        )
                    }
                    SettingsNavRow(
                        title = "Hapus riwayat dan cache", icon = Icons.Default.DeleteSweep, iconTint = SystemColors.Red,
                        subtitle = "Riwayat dengar, riwayat pencarian, cache media",
                        onClick = { onOpen("storage") }, divider = false,
                    )
                }
            }
        }
        }
    }

    if (confirmReset) {
        ConfirmDialog(
            message = stringResource(R.string.confirm_reset),
            onDismiss = { confirmReset = false },
            onConfirm = {
                confirmReset = false
                SettingsRepository.resetAll()
                Toast.makeText(context, clearedText, Toast.LENGTH_SHORT).show()
            },
        )
    }
}

/** Appearance: theme, accent, backgrounds and animated artwork. */
@Composable
fun AppearanceSettingsScreen(onBack: () -> Unit, onOpenCustomise: () -> Unit = {}) {
    val settings by SettingsRepository.settings.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var wallpaperReady by remember { mutableStateOf(com.zann.music.ui.design.HomeWallpaper.exists(context)) }
    val wallpaperFailed = stringResource(R.string.settings_home_bg_failed)
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) scope.launch {
            val isVideo = context.contentResolver.getType(uri)?.startsWith("video/") == true
            val ok = withContext(Dispatchers.IO) {
                if (isVideo) com.zann.music.ui.design.HomeWallpaper.importVideo(context, uri)
                else com.zann.music.ui.design.HomeWallpaper.import(context, uri)
            }
            if (ok) {
                wallpaperReady = true
                SettingsRepository.update { it.copy(customBackground = true) }
            } else {
                Toast.makeText(context, wallpaperFailed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    SettingsPage(title = stringResource(R.string.settings_appearance), onBack = onBack) {
        item(key = "customise_entry") {
            SettingsGroup {
                SettingsNavRow(
                    title = stringResource(R.string.customise_title),
                    subtitle = stringResource(R.string.customise_entry_subtitle),
                    icon = Icons.Default.Palette, iconTint = SystemColors.Purple,
                    onClick = { onOpenCustomise() },
                    divider = false,
                )
            }
        }
        item(key = "app_icon") {
            SettingsGroup(
                header = "Gaya ikon aplikasi",
                footer = "Ikon di layar utama berganti langsung. Launcher bisa butuh beberapa detik untuk menampilkan ikon baru.",
            ) {
                AppIconPicker(
                    selected = settings.appIcon,
                    onSelect = { k -> SettingsRepository.update { it.copy(appIcon = k) } },
                )
            }
        }
        item(key = "glass_quick") {
            SettingsGroup(header = "Efek kaca") {
                SettingsSwitchRow(
                    title = "Efek kaca",
                    subtitle = "Nyalakan atau matikan semua efek kaca. Matikan jika terasa berat.",
                    checked = settings.glass.enabled,
                    onCheckedChange = { v -> SettingsRepository.updateGlass { it.copy(enabled = v) } },
                )
                SettingsSwitchRow(
                    title = "Kaburkan latar (blur)",
                    checked = settings.glass.blur > 0f,
                    enabled = settings.glass.enabled,
                    onCheckedChange = { v -> SettingsRepository.updateGlass { it.copy(blur = if (v) 4f else 0f) } },
                )
                SettingsSwitchRow(
                    title = "Efek lensa kaca",
                    checked = settings.glass.refraction > 0f,
                    enabled = settings.glass.enabled,
                    onCheckedChange = { v -> SettingsRepository.updateGlass { it.copy(refraction = if (v) 0.65f else 0f) } },
                    divider = false,
                )
            }
        }
        item(key = "display_misc") {
            SettingsGroup(header = "Layar dan awal aplikasi") {
                SettingsSwitchRow(
                    title = "Aktifkan refresh rate tinggi",
                    subtitle = "Memakai refresh rate tertinggi layar HP kamu.",
                    checked = settings.highRefreshRate,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(highRefreshRate = v) } },
                )
                SettingsSwitchRow(
                    title = "Streak di Beranda",
                    subtitle = "Tampilkan kartu streak di halaman Beranda.",
                    checked = settings.showHomeStreak,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(showHomeStreak = v) } },
                )
                SettingsSwitchRow(
                    title = "Ciutkan bilah navigasi saat menggulir",
                    checked = settings.collapseNavOnScroll,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(collapseNavOnScroll = v) } },
                )
                SettingsSwitchRow(
                    title = "Animasi ala iOS",
                    subtitle = "Peralihan halaman bergeser seperti iOS. Matikan untuk animasi memudar yang lebih ringan.",
                    checked = settings.iosAnimations,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(iosAnimations = v) } },
                )
                SettingsSwitchRow(
                    title = "Skala landscape",
                    subtitle = "Kecilkan tampilan saat HP diputar mendatar agar lebih muat.",
                    checked = settings.landscapeScale,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(landscapeScale = v) } },
                )
                SettingsSwitchRow(
                    title = "Jaga layar tetap menyala",
                    subtitle = "Layar tidak mati selama aplikasi terbuka.",
                    checked = settings.keepScreenOn,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(keepScreenOn = v) } },
                    divider = false,
                )
            }
        }
        item(key = "player_bg_style") {
            SettingsGroup(header = "Gaya latar pemutar") {
                listOf("cover" to "Sampul (buram berwarna)", "black" to "Hitam polos").forEachIndexed { i, (key, label) ->
                    SettingsChoiceRow(
                        title = label,
                        selected = settings.playerBgStyle == key,
                        onClick = { SettingsRepository.update { it.copy(playerBgStyle = key) } },
                        divider = i < 1,
                    )
                }
            }
        }
        item(key = "start_tab") {
            SettingsGroup(header = "Tab awal", footer = "Berlaku saat aplikasi dibuka ulang.") {
                listOf("home" to "Beranda", "search" to "Cari", "library" to "Pustaka").forEachIndexed { i, (key, label) ->
                    SettingsChoiceRow(
                        title = label,
                        selected = settings.startTab == key,
                        onClick = { SettingsRepository.update { it.copy(startTab = key) } },
                        divider = i < 2,
                    )
                }
            }
        }
        item(key = "theme") {
            SettingsGroup(header = stringResource(R.string.settings_theme)) {
                ThemeMode.entries.forEachIndexed { i, mode ->
                    SettingsChoiceRow(
                        title = themeLabel(mode),
                        selected = settings.themeMode == mode,
                        onClick = { SettingsRepository.update { it.copy(themeMode = mode) } },
                        divider = i < ThemeMode.entries.lastIndex,
                    )
                }
            }
        }
        item(key = "accent") {
            SettingsGroup(header = stringResource(R.string.settings_accent)) {
                SettingsControlRow(divider = false) {
                    AccentSwatches(
                        selected = settings.accent,
                        onSelect = { accent -> SettingsRepository.update { it.copy(accent = accent) } },
                    )
                }
            }
        }
        item(key = "home_background") {
            SettingsGroup(
                header = stringResource(R.string.settings_home_bg_heading),
                footer = stringResource(R.string.settings_home_bg_footer),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_home_bg),
                    subtitle = stringResource(R.string.settings_home_bg_desc),
                    checked = settings.customBackground && wallpaperReady,
                    onCheckedChange = { on ->
                        if (on && !wallpaperReady) {
                            picker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        } else {
                            SettingsRepository.update { it.copy(customBackground = on) }
                        }
                    },
                    divider = true,
                )
                SettingsActionRow(
                    title = stringResource(
                        if (wallpaperReady) R.string.settings_home_bg_change else R.string.settings_home_bg_choose,
                    ),
                    onClick = {
                        picker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    divider = wallpaperReady,
                )
                if (wallpaperReady) {
                    SettingsSliderRow(
                        title = stringResource(R.string.settings_home_bg_dim),
                        value = settings.customBackgroundDim,
                        onValueChange = { v -> SettingsRepository.update { it.copy(customBackgroundDim = v) } },
                        valueRange = 0f..0.9f,
                        valueLabel = "${(settings.customBackgroundDim * 100).toInt()}%",
                        enabled = settings.customBackground,
                    )
                    SettingsActionRow(
                        title = stringResource(R.string.settings_home_bg_remove),
                        onClick = {
                            com.zann.music.ui.design.HomeWallpaper.remove(context)
                            wallpaperReady = false
                            SettingsRepository.update { it.copy(customBackground = false) }
                        },
                        destructive = true,
                        divider = false,
                    )
                }
            }
        }
        item(key = "backgrounds") {
            SettingsGroup {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_ambient),
                    subtitle = stringResource(R.string.settings_ambient_desc),
                    checked = settings.ambientBackground,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(ambientBackground = v) } },
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_player_bg),
                    checked = settings.animatedPlayerBackground,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(animatedPlayerBackground = v) } },
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.full_bleed_artwork),
                    subtitle = stringResource(R.string.full_bleed_artwork_desc),
                    checked = settings.fullBleedArtwork,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(fullBleedArtwork = v) } },
                    divider = false,
                )
            }
        }
        item(key = "video") {
            SettingsGroup(header = stringResource(R.string.video_artwork), footer = stringResource(R.string.video_artwork_footer)) {
                VideoArtwork.entries.forEachIndexed { i, mode ->
                    SettingsChoiceRow(
                        title = videoArtworkLabel(mode),
                        selected = settings.videoArtwork == mode,
                        onClick = { SettingsRepository.update { it.copy(videoArtwork = mode) } },
                        divider = i < VideoArtwork.entries.lastIndex,
                    )
                }
            }
        }
        item(key = "motion") {
            SettingsGroup(header = stringResource(R.string.motion_artwork), footer = stringResource(R.string.motion_artwork_footer)) {
                VideoArtwork.entries.forEachIndexed { i, mode ->
                    SettingsChoiceRow(
                        title = videoArtworkLabel(mode),
                        selected = settings.motionArtwork == mode,
                        onClick = { SettingsRepository.update { it.copy(motionArtwork = mode) } },
                        divider = i < VideoArtwork.entries.lastIndex,
                    )
                }
            }
        }
    }
}

/** Audio Quality, like Apple Music's: one checklist for Wi-Fi and, optionally, one for mobile data. */
/** Song Transitions: crossfade on/off and its length. */
@Composable
fun TransitionsScreen(onBack: () -> Unit) {
    val settings by SettingsRepository.settings.collectAsState()
    val labContext = androidx.compose.ui.platform.LocalContext.current
    com.zann.zlys.utils.AudioLabPrefsCache.ensureStarted(labContext.audioLabStore)
    SettingsPage(title = stringResource(R.string.settings_transitions), onBack = onBack) {
        item(key = "crossfade") {
            SettingsGroup(footer = stringResource(R.string.crossfade_footer)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.crossfade),
                    checked = settings.crossfade,
                    onCheckedChange = { v ->
                        SettingsRepository.update { it.copy(crossfade = v) }
                        // mode Audio Lab ikut, supaya saklar ini tetap berpengaruh
                        com.zann.zlys.utils.AudioLabPrefsCache.set(
                            labContext.audioLabStore, com.zann.zlys.constants.CrossmixModeKey,
                            (if (v) com.zann.zlys.constants.CrossmixMode.MANUAL_CROSSFADE else com.zann.zlys.constants.CrossmixMode.OFF).name,
                        )
                    },
                    divider = settings.crossfade,
                )
                if (settings.crossfade) {
                    SettingsSliderRow(
                        title = stringResource(R.string.crossfade_duration),
                        value = settings.crossfadeSeconds,
                        onValueChange = { v -> SettingsRepository.update { it.copy(crossfadeSeconds = v.roundToInt().toFloat()) } },
                        valueRange = 1f..12f,
                        steps = 10,
                        valueLabel = stringResource(R.string.seconds_short, settings.crossfadeSeconds.roundToInt()),
                        divider = false,
                    )
                }
            }
        }
    }
}

/** Downloads: quality, Wi-Fi only, exporting to the Music folder and removing everything. */
@Composable
fun DownloadsSettingsScreen(onBack: () -> Unit, onOpen: (String) -> Unit = {}) {
    val settings by SettingsRepository.settings.collectAsState()
    val metered by com.zann.music.core.NetworkState.metered.collectAsState()
    val context = LocalContext.current
    val downloads by com.zann.music.data.download.Downloads.entries.collectAsState()
    var offlineBytes by remember { mutableStateOf(0L) }
    var confirm by remember { mutableStateOf(false) }
    val clearedText = stringResource(R.string.cleared)
    LaunchedEffect(downloads.size) {
        offlineBytes = withContext(Dispatchers.IO) { com.zann.music.data.download.Downloads.usedBytes(context) }
    }
    SettingsPage(title = stringResource(R.string.downloads), onBack = onBack) {
        item(key = "quality") {
            SettingsGroup(footer = stringResource(R.string.download_quality_footer)) {
                SettingsNavRow(
                    title = stringResource(R.string.download_quality),
                    value = downloadQualityLabel(settings.downloadQuality),
                    onClick = { onOpen("quality/download") },
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.download_wifi_only),
                    checked = settings.downloadWifiOnly,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(downloadWifiOnly = v) } },
                    badge = stringResource(R.string.waiting_for_wifi).takeIf { settings.downloadWifiOnly && metered },
                    divider = false,
                )
            }
        }
        item(key = "export") {
            SettingsGroup(footer = stringResource(R.string.export_downloads_footer)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.export_downloads),
                    subtitle = com.zann.music.data.download.DownloadExport.FOLDER.takeIf { settings.exportDownloads },
                    checked = settings.exportDownloads,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(exportDownloads = v) } },
                    divider = false,
                )
            }
        }
        item(key = "remove") {
            SettingsGroup(footer = stringResource(R.string.downloads_usage, downloads.size, Formatter.formatShortFileSize(context, offlineBytes))) {
                SettingsActionRow(
                    title = stringResource(R.string.downloads_remove_all),
                    destructive = true,
                    onClick = { if (downloads.isNotEmpty()) confirm = true },
                    divider = false,
                )
            }
        }
    }
    if (confirm) {
        ConfirmDialog(
            message = stringResource(R.string.confirm_remove_downloads),
            onDismiss = { confirm = false },
            onConfirm = {
                confirm = false
                com.zann.music.data.download.Downloads.removeAll(context)
                Toast.makeText(context, clearedText, Toast.LENGTH_SHORT).show()
            },
        )
    }
}

/** Storage: song cache size, clearing caches and listening history. */
@Composable
fun StorageSettingsScreen(onBack: () -> Unit) {
    val settings by SettingsRepository.settings.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cacheBytes by remember { mutableStateOf<Long?>(null) }
    var confirmHistory by remember { mutableStateOf(false) }
    val clearedText = stringResource(R.string.cleared)
    fun toast() = Toast.makeText(context, clearedText, Toast.LENGTH_SHORT).show()
    LaunchedEffect(Unit) { cacheBytes = withContext(Dispatchers.IO) { cacheUsage(context) } }
    SettingsPage(title = stringResource(R.string.settings_storage), onBack = onBack) {
        item(key = "cache") {
            SettingsGroup(footer = stringResource(R.string.clear_cache_usage, Formatter.formatShortFileSize(context, cacheBytes ?: 0L))) {
                SettingsSliderRow(
                    title = stringResource(R.string.media_cache_size),
                    value = settings.mediaCache.ordinal.toFloat(),
                    onValueChange = { v ->
                        val size = CacheSize.entries[v.roundToInt().coerceIn(0, CacheSize.entries.lastIndex)]
                        SettingsRepository.update { it.copy(mediaCache = size) }
                    },
                    valueRange = 0f..CacheSize.entries.lastIndex.toFloat(),
                    steps = CacheSize.entries.size - 2,
                    valueLabel = cacheSizeLabel(settings.mediaCache),
                )
                SettingsActionRow(
                    title = stringResource(R.string.clear_cache),
                    divider = false,
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                context.imageLoader.diskCache?.clear()
                                MediaCache.clear(context)
                                StreamResolver.clear()
                                LyricsRepository.clearCache()
                            }
                            context.imageLoader.memoryCache?.clear()
                            cacheBytes = withContext(Dispatchers.IO) { cacheUsage(context) }
                            toast()
                        }
                    },
                )
            }
        }
        item(key = "history") {
            SettingsGroup {
                SettingsActionRow(
                    title = stringResource(R.string.clear_search_history),
                    onClick = { SearchHistory.clear(); toast() },
                )
                SettingsActionRow(
                    title = stringResource(R.string.clear_listening_history),
                    destructive = true,
                    onClick = { confirmHistory = true },
                    divider = false,
                )
            }
        }
    }
    if (confirmHistory) {
        ConfirmDialog(
            message = stringResource(R.string.confirm_clear_history),
            onDismiss = { confirmHistory = false },
            onConfirm = {
                confirmHistory = false
                LibraryManager.clearRecent()
                toast()
            },
        )
    }
}

@Composable
fun BackupSettingsScreen(onBack: () -> Unit) {
    SettingsPage(title = stringResource(R.string.backup_header), onBack = onBack) {
        item(key = "backup") { BackupGroup() }
    }
}

private fun cacheUsage(context: Context): Long =
    runCatching { MediaCache.usedBytes(context) }.getOrDefault(0L) + (context.imageLoader.diskCache?.size ?: 0L)

private fun cacheSizeLabel(size: CacheSize): String =
    if (size.megabytes >= 1024) "${size.megabytes / 1024} GB" else "${size.megabytes} MB"

@Composable
private fun videoArtworkLabel(mode: VideoArtwork) = stringResource(
    when (mode) {
        VideoArtwork.ALWAYS -> R.string.video_artwork_always
        VideoArtwork.WIFI_ONLY -> R.string.video_artwork_wifi
        VideoArtwork.OFF -> R.string.vyora_off
    }
)

@Composable
fun ConfirmDialog(message: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VyoraGroupedCell,
        titleContentColor = VyoraText,
        textContentColor = VyoraTextMuted,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
        title = { Text(stringResource(R.string.confirm_title)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_continue), color = VyoraDestructive) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = VyoraText) }
        },
    )
}

@Composable
private fun AccentSwatches(selected: AccentChoice, onSelect: (AccentChoice) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        AccentChoice.entries.forEach { choice ->
            val color = Color(choice.argb)
            val isSelected = choice == selected
            val ring by animateDpAsState(if (isSelected) 2.5.dp else 0.dp, label = "accentRing")
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(ring, VyoraText.copy(alpha = 0.85f), CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null, role = Role.RadioButton,
                    ) { onSelect(choice) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(if (isSelected) 26.dp else 34.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                    if (isSelected) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun themeLabel(mode: ThemeMode) = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }
)

@Composable
fun qualityLabel(q: AudioQuality) = stringResource(
    when (q) {
        AudioQuality.LOSSLESS -> R.string.quality_lossless
        AudioQuality.HIGH -> R.string.quality_high
        AudioQuality.NORMAL -> R.string.quality_normal
        AudioQuality.LOW -> R.string.quality_low
    }
)

@Composable
fun glassLookLabel(look: GlassLook) = stringResource(
    when (look) {
        GlassLook.LIQUID -> R.string.glass_style_liquid
        GlassLook.FROSTED -> R.string.glass_style_frosted
        GlassLook.TINTED -> R.string.glass_style_tinted
    }
)

@Composable
fun languageLabel(language: AppLanguage) =
    if (language == AppLanguage.SYSTEM) stringResource(R.string.language_system) else language.nativeName


/** Dua kartu berdampingan: akun YouTube Music dan Spotify. */
@Composable
internal fun IntegrationCards(spotifyName: String?, onYouTube: () -> Unit, onSpotify: () -> Unit) {
    val ytAccount by com.zann.music.data.account.AccountStore.account.collectAsState()
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        IntegrationCard(
            Modifier.weight(1f), Color(0xFF2A1518), Icons.Default.PlayArrow, Color(0xFFFF0033),
            "YouTube Music", ytAccount?.name ?: "Sinkronkan pustaka dan playlist",
            if (ytAccount == null) "Masuk" else "Kelola", onYouTube,
        )
        IntegrationCard(
            Modifier.weight(1f), Color(0xFF14241B), Icons.Default.MusicNote, Color(0xFF1DB954),
            "Spotify", spotifyName ?: "Playlist tampil di Pustaka",
            if (spotifyName == null) "Hubungkan" else "Kelola", onSpotify,
        )
    }
}

@Composable
private fun IntegrationCard(
    modifier: Modifier, bg: Color, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color,
    title: String, subtitle: String, button: String, onClick: () -> Unit,
) {
    androidx.compose.foundation.layout.Column(
        modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(tint.copy(alpha = 0.34f), bg, bg)))
            .border(1.dp, tint.copy(alpha = 0.35f), androidx.compose.foundation.shape.RoundedCornerShape(26.dp)).padding(18.dp),
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(52.dp).clip(androidx.compose.foundation.shape.CircleShape).background(tint),
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Icon(icon, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
        androidx.compose.foundation.layout.Spacer(Modifier.height(14.dp))
        androidx.compose.material3.Text(title, color = VyoraText, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        androidx.compose.material3.Text(subtitle, color = VyoraTextMuted, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, maxLines = 2, minLines = 2)
        androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(Color(0xFFF1F2F6)).clickable(onClick = onClick).padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Text(button, color = Color.Black, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium) }
    }
}


/** Bar pencarian di atas Pengaturan, seperti di Auralys. */
@Composable
private fun SettingsSearchBar(query: String, onChange: (String) -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(VyoraGroupedCell)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Search, null, tint = VyoraTextMuted, modifier = Modifier.size(20.dp))
        androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text("Cari pengaturan", color = VyoraTextMuted)
            }
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = VyoraText, fontSize = 16.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(VyoraText),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                Icons.Default.Close, "Hapus", tint = VyoraTextMuted,
                modifier = Modifier.size(20.dp).clickable { onChange("") },
            )
        }
    }
}

private data class SettingsHit(val title: String, val key: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val tint: Color, val words: String = "")

@Composable
private fun SettingsSearchResults(query: String, onOpen: (String) -> Unit) {
    val hits = listOf(
        SettingsHit(stringResource(R.string.settings_appearance), "appearance", Icons.Default.Palette, SystemColors.Indigo, "tema warna aksen latar beranda background"),
        SettingsHit(stringResource(R.string.island_title), "island", Icons.Default.PhoneAndroid, SystemColors.Purple, "pulau island"),
        SettingsHit(stringResource(R.string.settings_liquid_glass), "glass", Icons.Default.WaterDrop, SystemColors.Teal, "kaca glass"),
        SettingsHit(stringResource(R.string.settings_language), "language", Icons.Default.Language, SystemColors.Blue, "bahasa language"),
        SettingsHit(stringResource(R.string.audio_quality), "audio_quality", Icons.Default.HighQuality, SystemColors.Red, "kualitas audio suara"),
        SettingsHit(stringResource(R.string.settings_output), "output", Icons.Default.Tune, SystemColors.Orange, "output perangkat speaker bluetooth"),
        SettingsHit(stringResource(R.string.settings_audio_lab), "equalizer", Icons.Default.Tune, SystemColors.Orange, "audio lab equalizer bass"),
        SettingsHit(stringResource(R.string.settings_transitions), "transitions", Icons.Default.Tune, SystemColors.Green, "transisi crossfade"),
        SettingsHit(stringResource(R.string.lyrics), "lyrics", Icons.Default.Lyrics, SystemColors.Pink, "lirik lyrics terjemahan"),
        SettingsHit(stringResource(R.string.downloads), "downloads", Icons.Default.Download, SystemColors.Green, "unduh download offline"),
        SettingsHit(stringResource(R.string.settings_storage), "storage", Icons.Default.Storage, SystemColors.Gray, "penyimpanan cache riwayat"),
        SettingsHit(stringResource(R.string.discord_title), "discord", Icons.Default.Gamepad, SystemColors.Indigo, "discord presence"),
        SettingsHit(stringResource(R.string.scrobble_title), "scrobble", Icons.Default.MusicNote, SystemColors.Red, "scrobble lastfm"),
        SettingsHit(stringResource(R.string.backup_header), "backup", Icons.Default.Backup, SystemColors.Blue, "cadangan backup pulihkan"),
        SettingsHit(stringResource(R.string.settings_about), "about", Icons.Default.MusicNote, SystemColors.Gray, "tentang versi"),
    ).filter { it.title.contains(query.trim(), ignoreCase = true) || it.words.contains(query.trim(), ignoreCase = true) }

    if (hits.isEmpty()) {
        Text("Tidak ada pengaturan yang cocok", color = VyoraTextMuted, modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
    } else {
        SettingsGroup {
            hits.forEachIndexed { i, h ->
                SettingsNavRow(title = h.title, icon = h.icon, iconTint = h.tint, onClick = { onOpen(h.key) }, divider = i < hits.lastIndex)
            }
        }
    }
}
