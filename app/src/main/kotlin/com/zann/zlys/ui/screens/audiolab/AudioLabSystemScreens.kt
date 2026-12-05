// halaman Audio Quality, Transition dan Audio Pass di Audio Lab.
// Versi 2.1.15: tampilannya gaya Audio Lab, isinya tersambung langsung ke SettingsRepository
// Transition memakai mesin Crossmix penuh dari src-final; Audio Quality masih versi ringkas.

package com.zann.zlys.ui.screens.audiolab

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.zann.music.R
import com.zann.music.data.local.LosslessOutput
import com.zann.music.data.settings.AudioQuality
import com.zann.music.data.settings.DownloadQuality
import com.zann.music.data.settings.OutputPcmMode
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.playback.audio.OutputStatus
import com.zann.music.ui.screens.settings.downloadQualityLabel
import com.zann.music.ui.screens.settings.outputModeLabel
import com.zann.music.ui.screens.settings.outputStatusLine
import com.zann.music.ui.screens.settings.qualityHourly
import com.zann.music.ui.screens.settings.qualityLabel
import com.zann.zlys.ui.theme.InterFontFamily
import com.zann.zlys.constants.CrossfadeGaplessKey
import com.zann.zlys.constants.CrossmixAlwaysMixKey
import com.zann.zlys.constants.CrossmixLength
import com.zann.zlys.constants.CrossmixLengthKey
import com.zann.zlys.constants.CrossmixMode
import com.zann.zlys.constants.CrossmixModeKey
import com.zann.zlys.constants.CrossmixStyleAuto
import com.zann.zlys.constants.CrossmixStyleKey
import com.zann.zlys.constants.CrossmixStuntsKey
import com.zann.zlys.constants.CrossmixTempoMatch
import com.zann.zlys.constants.CrossmixTempoMatchKey
import com.zann.zlys.crossmix.CrossmixStatus
import com.zann.zlys.crossmix.CrossmixStyle
import com.zann.zlys.utils.rememberEnumPreference
import com.zann.zlys.utils.rememberPreference
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Audio Quality
// ---------------------------------------------------------------------------------------------

@Composable
fun AudioQualityPage(navController: NavController) {
    val settings by SettingsRepository.settings.collectAsState()
    AudioLabPage(
        title = LabTitle("Audio", "Quality", firstSize = 40.sp, secondSize = 56.sp),
        onBack = { navController.navigateUp() },
        subtitle = qualityLabel(settings.audioQuality),
    ) {
        LabSheetTitle(stringResource(R.string.streaming_wifi))
        LabGroup {
            AudioQuality.entries.reversed().forEach { q ->
                QualityRow(
                    title = qualityLabel(q),
                    description = qualityHourly(q),
                    selected = settings.audioQuality == q,
                ) {
                    SettingsRepository.update { it.copy(audioQuality = q, separateMobileQuality = true) }
                }
            }
        }
        Footnote(stringResource(R.string.audio_quality_footer))

        Spacer(Modifier.height(24.dp))
        LabSheetTitle(stringResource(R.string.streaming_mobile))
        LabGroup {
            AudioQuality.entries.reversed().forEach { q ->
                QualityRow(
                    title = qualityLabel(q),
                    description = qualityHourly(q),
                    selected = settings.mobileQuality == q,
                ) {
                    SettingsRepository.update { it.copy(mobileQuality = q, separateMobileQuality = true) }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        LabSheetTitle(stringResource(R.string.download_quality))
        LabGroup {
            DownloadQuality.entries.reversed().forEach { q ->
                QualityRow(
                    title = downloadQualityLabel(q),
                    description = stringResource(R.string.download_per_track, q.perTrackMb),
                    selected = settings.downloadQuality == q,
                ) {
                    SettingsRepository.update { it.copy(downloadQuality = q) }
                }
            }
        }
        Footnote(stringResource(R.string.download_quality_footer))
    }
}

// ---------------------------------------------------------------------------------------------
// Transition
// ---------------------------------------------------------------------------------------------

/**
 * Mode transisi yang berlaku: pilihan tersimpan di Audio Lab, atau (belum pernah memilih) saklar crossfade lama.
 * Layanan pemutar memakai aturan yang sama.
 */
@Composable
fun rememberTransitionMode(): CrossmixMode {
    val saved by rememberPreference(CrossmixModeKey, "")
    val legacy by SettingsRepository.settings.collectAsState()
    return runCatching { CrossmixMode.valueOf(saved) }.getOrNull()
        ?: if (legacy.crossfade) CrossmixMode.MANUAL_CROSSFADE else CrossmixMode.OFF
}

@Composable
fun transitionStatusLine(mode: CrossmixMode, manualSeconds: Float): String = when (mode) {
    CrossmixMode.OFF -> stringResource(R.string.vyora_off)
    CrossmixMode.AUTO_CROSSFADE -> stringResource(R.string.transition_auto)
    CrossmixMode.MANUAL_CROSSFADE -> stringResource(R.string.seconds_short, manualSeconds.roundToInt())
    CrossmixMode.CROSSMIX -> stringResource(R.string.transition_crossmix)
}

@Composable
fun AudioTransitionPage(navController: NavController) {
    val settings by SettingsRepository.settings.collectAsState()
    val mode = rememberTransitionMode()
    var savedMode by rememberPreference(CrossmixModeKey, "")
    var length by rememberEnumPreference(CrossmixLengthKey, CrossmixLength.MEDIUM)
    var tempo by rememberEnumPreference(CrossmixTempoMatchKey, CrossmixTempoMatch.FULL)
    var styleName by rememberPreference(CrossmixStyleKey, CrossmixStyleAuto)
    var stunts by rememberPreference(CrossmixStuntsKey, true)
    var alwaysMix by rememberPreference(CrossmixAlwaysMixKey, true)
    var gapless by rememberPreference(CrossfadeGaplessKey, true)
    val status by CrossmixStatus.status.collectAsState()
    val mixing by CrossmixStatus.mixing.collectAsState()

    fun pick(m: CrossmixMode) {
        savedMode = m.name
        // saklar crossfade lama ikut, supaya menu Settings lama dan kartu hub tetap sejalan
        val fade = m == CrossmixMode.AUTO_CROSSFADE || m == CrossmixMode.MANUAL_CROSSFADE
        SettingsRepository.update { it.copy(crossfade = fade) }
    }

    AudioLabPage(
        title = LabTitle("Song", "Transition", firstSize = 40.sp, secondSize = 52.sp),
        onBack = { navController.navigateUp() },
        subtitle = transitionStatusLine(mode, settings.crossfadeSeconds),
    ) {
        LabSheetTitle(stringResource(R.string.transition_mode))
        LabGroup {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QualityRow(stringResource(R.string.vyora_off), stringResource(R.string.transition_off_desc), mode == CrossmixMode.OFF) { pick(CrossmixMode.OFF) }
                QualityRow(stringResource(R.string.transition_auto), stringResource(R.string.transition_auto_desc), mode == CrossmixMode.AUTO_CROSSFADE) { pick(CrossmixMode.AUTO_CROSSFADE) }
                QualityRow(stringResource(R.string.transition_manual), stringResource(R.string.transition_manual_desc), mode == CrossmixMode.MANUAL_CROSSFADE) { pick(CrossmixMode.MANUAL_CROSSFADE) }
                QualityRow(stringResource(R.string.transition_crossmix), stringResource(R.string.transition_crossmix_desc), mode == CrossmixMode.CROSSMIX) { pick(CrossmixMode.CROSSMIX) }
            }
        }

        LabCollapsible(mode == CrossmixMode.MANUAL_CROSSFADE) {
            LabPanel {
                val seconds = settings.crossfadeSeconds.roundToInt()
                LabSlider(
                    label = stringResource(R.string.crossfade_duration),
                    valueText = stringResource(R.string.seconds_short, seconds),
                    value = settings.crossfadeSeconds,
                    onValueChange = { v -> SettingsRepository.update { it.copy(crossfadeSeconds = v.roundToInt().toFloat()) } },
                    valueRange = 1f..12f,
                    steps = 10,
                )
            }
        }

        LabCollapsible(mode == CrossmixMode.CROSSMIX) {
            Column {
                LabSheetTitle(stringResource(R.string.crossmix_options))
                LabGroup {
                    Text(stringResource(R.string.crossmix_length), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    val lengths = CrossmixLength.entries.toList()
                    LabSegmented(
                        options = listOf(R.string.crossmix_length_short, R.string.crossmix_length_medium, R.string.crossmix_length_long).map { stringResource(it) },
                        selectedIndex = lengths.indexOf(length).coerceAtLeast(0),
                        onSelect = { length = lengths[it] },
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.crossmix_tempo), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    val tempos = CrossmixTempoMatch.entries.toList()
                    LabSegmented(
                        options = listOf(R.string.crossmix_tempo_off, R.string.crossmix_tempo_gentle, R.string.crossmix_tempo_full).map { stringResource(it) },
                        selectedIndex = tempos.indexOf(tempo).coerceAtLeast(0),
                        onSelect = { tempo = tempos[it] },
                    )
                    Footnote(stringResource(R.string.crossmix_tempo_footer))
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.crossmix_style), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    val styles = CrossmixStyle.entries.toList()
                    val autoLabel = stringResource(R.string.crossmix_style_auto)
                    LabSelect(
                        options = listOf(autoLabel) + styles.map { it.label },
                        selectedIndex = styles.indexOfFirst { it.name == styleName }.let { if (it < 0) 0 else it + 1 },
                        onSelect = { i -> styleName = if (i == 0) CrossmixStyleAuto else styles[i - 1].name },
                        contentDescription = stringResource(R.string.crossmix_style),
                    )
                    Spacer(Modifier.height(8.dp))
                    LabToggleRow(
                        title = stringResource(R.string.crossmix_stunts),
                        subtitle = stringResource(R.string.crossmix_stunts_desc),
                        checked = stunts,
                        onCheckedChange = { stunts = it },
                    )
                    LabToggleRow(
                        title = stringResource(R.string.crossmix_always_mix),
                        subtitle = stringResource(R.string.crossmix_always_mix_desc),
                        checked = alwaysMix,
                        onCheckedChange = { alwaysMix = it },
                    )
                    LabToggleRow(
                        title = stringResource(R.string.crossmix_gapless),
                        subtitle = stringResource(R.string.crossmix_gapless_desc),
                        checked = gapless,
                        onCheckedChange = { gapless = it },
                    )
                }

                LabSheetTitle(stringResource(R.string.crossmix_status))
                LabGroup {
                    Text(
                        text = when {
                            mixing -> stringResource(R.string.crossmix_mixing)
                            status.isNotBlank() -> status
                            else -> stringResource(R.string.crossmix_status_idle)
                        },
                        fontFamily = InterFontFamily, fontSize = 13.sp, lineHeight = 18.sp, color = LabColors.Secondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                    LabTextAction(text = stringResource(R.string.crossmix_try), onClick = { CrossmixStatus.test() })
                    Footnote(stringResource(R.string.crossmix_limits))
                }
            }
        }

        // fade saat jeda, putar, dan lewati: berlaku di semua mode transisi
        TransportFadeSection()
    }
}

// ---------------------------------------------------------------------------------------------
// Audio Pass
// ---------------------------------------------------------------------------------------------

@Composable
fun AudioPassPage(navController: NavController) {
    val settings by SettingsRepository.settings.collectAsState()
    val output by LosslessOutput.state.collectAsState()
    val status by OutputStatus.state.collectAsState()
    val modes = OutputPcmMode.entries.toList()
    AudioLabPage(
        title = LabTitle("Audio", "Pass", firstSize = 40.sp, secondSize = 56.sp),
        onBack = { navController.navigateUp() },
        subtitle = outputStatusLine(output, status),
    ) {
        LabSheetTitle(stringResource(R.string.output_header))
        LabGroup {
            LabSegmented(
                options = modes.map { outputModeLabel(it) },
                selectedIndex = modes.indexOf(settings.outputPcmMode).coerceAtLeast(0),
                onSelect = { i -> SettingsRepository.update { it.copy(outputPcmMode = modes[i]) } },
            )
            Footnote(stringResource(R.string.output_precision_footer))
            LabToggleRow(
                title = stringResource(R.string.prefer_usb_dac),
                subtitle = if (output.usbConnected) stringResource(R.string.connected) else null,
                checked = settings.preferUsbDac,
                onCheckedChange = { v -> SettingsRepository.update { it.copy(preferUsbDac = v) } },
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// bagian bersama
// ---------------------------------------------------------------------------------------------

@Composable
private fun Footnote(text: String) {
    Text(
        text,
        fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 16.sp, color = LabColors.Secondary,
        modifier = Modifier.padding(top = 10.dp, start = 6.dp, end = 6.dp),
    )
}

@Composable
private fun QualityRow(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) LabColors.RowSelected else LabColors.Row, tween(200), label = "row")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
            Text(description, fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 16.sp, color = LabColors.Secondary)
        }
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (selected) Color.White else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Default.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
        }
    }
}
