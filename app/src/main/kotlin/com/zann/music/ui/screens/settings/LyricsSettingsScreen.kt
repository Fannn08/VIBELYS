package com.zann.music.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.zann.music.R
import com.zann.music.data.settings.LyricsProviderPreference
import com.zann.music.data.settings.LyricsTranslateLang
import com.zann.music.data.settings.SettingsRepository

private data class LyricsProviderChoice(
    val provider: LyricsProviderPreference,
    val title: Int,
)

/** Localized label shared by the settings root summary and provider picker. */
fun lyricsProviderTitleRes(provider: LyricsProviderPreference): Int = when (provider) {
    LyricsProviderPreference.AUTO -> R.string.lyrics_provider_auto
    LyricsProviderPreference.LRC_RED -> R.string.lyrics_provider_lrc_red
    LyricsProviderPreference.BETTER_LYRICS -> R.string.lyrics_provider_better
    LyricsProviderPreference.BETTER_LYRICS_PORTATO -> R.string.lyrics_provider_portato
    LyricsProviderPreference.LYRICS_PLUS -> R.string.lyrics_provider_plus
    LyricsProviderPreference.UNISON -> R.string.lyrics_provider_unison
    LyricsProviderPreference.KUGOU -> R.string.lyrics_provider_kugou
    LyricsProviderPreference.LRCLIB -> R.string.lyrics_provider_lrclib
}

@Composable
fun LyricsSettingsScreen(onBack: () -> Unit) {
    val settings by SettingsRepository.settings.collectAsState()
    val choices = listOf(
        LyricsProviderChoice(LyricsProviderPreference.AUTO, R.string.lyrics_provider_auto),
        LyricsProviderChoice(LyricsProviderPreference.LRC_RED, R.string.lyrics_provider_lrc_red),
        LyricsProviderChoice(LyricsProviderPreference.BETTER_LYRICS, R.string.lyrics_provider_better),
        LyricsProviderChoice(LyricsProviderPreference.BETTER_LYRICS_PORTATO, R.string.lyrics_provider_portato),
        LyricsProviderChoice(LyricsProviderPreference.LYRICS_PLUS, R.string.lyrics_provider_plus),
        LyricsProviderChoice(LyricsProviderPreference.UNISON, R.string.lyrics_provider_unison),
        LyricsProviderChoice(LyricsProviderPreference.KUGOU, R.string.lyrics_provider_kugou),
        LyricsProviderChoice(LyricsProviderPreference.LRCLIB, R.string.lyrics_provider_lrclib),
    )

    SettingsPage(title = stringResource(R.string.lyrics), onBack = onBack) {
        item(key = "lyrics_provider") {
            SettingsGroup(
                header = stringResource(R.string.lyrics_provider_heading),
                footer = stringResource(R.string.lyrics_provider_footer),
            ) {
                choices.forEachIndexed { index, choice ->
                    SettingsChoiceRow(
                        title = stringResource(choice.title),
                        selected = settings.lyricsProvider == choice.provider,
                        divider = index < choices.lastIndex,
                        onClick = {
                            if (settings.lyricsProvider != choice.provider) {
                                SettingsRepository.update { it.copy(lyricsProvider = choice.provider) }
                            }
                        },
                    )
                }
            }
        }
        item(key = "lyrics_translate") {
            SettingsGroup(
                header = stringResource(R.string.lyrics_translate_heading),
                footer = stringResource(R.string.lyrics_translate_footer),
            ) {
                SettingsSwitchRow(
                    title = stringResource(R.string.lyrics_translate_toggle),
                    subtitle = stringResource(R.string.lyrics_translate_toggle_desc),
                    checked = settings.lyricsTranslate,
                    onCheckedChange = { on -> SettingsRepository.update { it.copy(lyricsTranslate = on) } },
                    icon = Icons.Default.Translate,
                    iconTint = com.zann.music.ui.theme.SystemColors.Blue,
                    divider = true,
                )
                val langs = LyricsTranslateLang.entries
                langs.forEachIndexed { index, lang ->
                    SettingsChoiceRow(
                        title = lang.nativeName,
                        selected = settings.lyricsTranslateLang == lang,
                        divider = index < langs.lastIndex,
                        onClick = {
                            if (settings.lyricsTranslateLang != lang) {
                                SettingsRepository.update { it.copy(lyricsTranslateLang = lang) }
                            }
                        },
                    )
                }
            }
        }
        item(key = "lyrics_mode") {
            SettingsGroup(
                header = "Mode lirik",
                footer = "Real-Time: lirik mengikuti lagu otomatis dengan sorotan per kata (gaya karaoke). Standar: lirik statis tanpa gulir otomatis, kamu bebas menggulir sendiri.",
            ) {
                listOf("realtime" to "Real-Time (karaoke)", "standard" to "Standar (statis)").forEachIndexed { index, (key, label) ->
                    SettingsChoiceRow(
                        title = label,
                        selected = settings.lyricsMode == key,
                        divider = index < 1,
                        onClick = { SettingsRepository.update { it.copy(lyricsMode = key) } },
                    )
                }
            }
        }
        item(key = "lyrics_look") {
            SettingsGroup(header = "Tampilan lirik") {
                listOf("left" to "Kiri", "center" to "Tengah", "right" to "Kanan").forEach { (key, label) ->
                    SettingsChoiceRow(
                        title = "Posisi teks lirik: $label",
                        selected = settings.lyricsAlign == key,
                        onClick = { SettingsRepository.update { it.copy(lyricsAlign = key) } },
                    )
                }
                SettingsSwitchRow(
                    title = "Buramkan baris lain",
                    subtitle = "Baris yang tidak sedang dinyanyikan diburamkan.",
                    checked = settings.lyricsBlurOthers,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(lyricsBlurOthers = v) } },
                )
                SettingsSwitchRow(
                    title = "Gulir lirik otomatis",
                    checked = settings.lyricsAutoScroll,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(lyricsAutoScroll = v) } },
                )
                SettingsSwitchRow(
                    title = "Ganti lirik saat diketuk",
                    subtitle = "Mengetuk baris lirik memindahkan lagu ke baris itu.",
                    checked = settings.lyricsTapSeek,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(lyricsTapSeek = v) } },
                )
                SettingsSwitchRow(
                    title = "Sembunyikan bilah status pada layar penuh",
                    subtitle = "Bilah status disembunyikan selama lirik layar penuh terbuka.",
                    checked = settings.lyricsHideStatusBar,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(lyricsHideStatusBar = v) } },
                    divider = false,
                )
            }
        }
        item(key = "lock_lyrics") {
            val context = androidx.compose.ui.platform.LocalContext.current
            SettingsGroup(
                header = "Layar kunci",
                footer = "Saat layar menyala di layar kunci dan musik diputar, lirik tampil layar penuh dengan tombol putar. Agar muncul, izinkan \"Tampil di atas aplikasi lain\" dan, di HP tertentu, \"Tampilkan di layar kunci\" di Info aplikasi.",
            ) {
                SettingsSwitchRow(
                    title = "Lirik di layar kunci",
                    subtitle = "Muncul saat layar dinyalakan ketika lagu diputar.",
                    checked = settings.lockScreenLyrics,
                    onCheckedChange = { v -> SettingsRepository.update { it.copy(lockScreenLyrics = v) } },
                )
                SettingsActionRow(
                    title = "Izin tampil di atas aplikasi lain",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    android.net.Uri.parse("package:${context.packageName}"),
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                )
                SettingsActionRow(
                    title = "Info aplikasi (izin layar kunci)",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.parse("package:${context.packageName}"),
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                    divider = false,
                )
            }
        }
        item(key = "player_lyrics") {
            SettingsGroup(header = stringResource(R.string.lyrics_player_section)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.lyrics_player_strip),
                    subtitle = stringResource(R.string.lyrics_player_strip_desc),
                    checked = settings.showPlayerLyricsStrip,
                    onCheckedChange = { visible ->
                        SettingsRepository.update { it.copy(showPlayerLyricsStrip = visible) }
                    },
                    icon = Icons.Default.Lyrics,
                    iconTint = com.zann.music.ui.theme.SystemColors.Purple,
                    divider = false,
                )
            }
        }
    }
}
