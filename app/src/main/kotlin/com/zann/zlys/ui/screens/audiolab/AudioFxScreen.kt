// audio lab's effects as cards, each with a live picture, a switch and options that fold away while it is off

package com.zann.zlys.ui.screens.audiolab

import android.media.AudioManager
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.zlys.viewmodels.audioLabViewModel
import com.zann.zlys.viewmodels.mixerViewModel
import androidx.navigation.NavController
import com.zann.music.R
import com.zann.zlys.eq.MaxSpeed
import com.zann.zlys.eq.MinSpeed
import com.zann.zlys.eq.ReverbPresets
import com.zann.zlys.eq.audio.SpatialMode
import com.zann.zlys.ui.theme.InterFontFamily
import com.zann.zlys.viewmodels.AudioLabViewModel
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.log10

@Composable
fun AudioFxScreen(
    navController: NavController,
    viewModel: AudioLabViewModel = audioLabViewModel(),
) {
    ListenToAudio()
    val reverb by viewModel.reverb.collectAsState()
    val loudness by viewModel.loudness.collectAsState()
    val spatial by viewModel.spatial.collectAsState()
    val eightD by viewModel.eightD.collectAsState()
    val playback by viewModel.playback.collectAsState()
    val volume by viewModel.volume.collectAsState()
    val stage by viewModel.stage.collectAsState()
    val effects = activeEffects(reverb, loudness, spatial, eightD, playback, volume, stage)

    AudioLabPage(
        title = LabTitle(stringResource(R.string.fx_title_audio), "FX", firstSize = 40.sp, secondSize = 84.sp, firstDim = true),
        onBack = { navController.navigateUp() },
        art = { hidden -> FxCardStack(effects, hidden) },
    ) {
        FxPresetsSection(viewModel)
        Spacer(Modifier.height(24.dp))
        com.zann.zlys.ui.screens.audiolab.stage.StageCard(viewModel) { navController.navigate("audio_stage") }
        Spacer(Modifier.height(14.dp))
        com.zann.zlys.ui.screens.audiolab.mixer.MixerCard(onOpen = { navController.navigate("audio_mixer") })
        Spacer(Modifier.height(14.dp))
        ReverbCard(viewModel)
        Spacer(Modifier.height(14.dp))
        EightDAudioCard(viewModel)
        Spacer(Modifier.height(14.dp))
        LoudnessCard(viewModel)
        Spacer(Modifier.height(14.dp))
        SpatialCard(viewModel)
        Spacer(Modifier.height(14.dp))
        MonoCard(viewModel)
        Spacer(Modifier.height(14.dp))
        SpeedCard(viewModel)
    }
}

/** the shape every effect takes: picture, switch, then its options */
@Composable
internal fun EffectCard(
    picture: @Composable () -> Unit,
    header: @Composable () -> Unit,
    expanded: Boolean,
    options: @Composable ColumnScope.() -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    LabCard(padding = 14.dp) {
        LabStage(height = 132.dp) { picture() }
        Spacer(Modifier.height(10.dp))
        header()
        LabCollapsible(expanded) {
            Spacer(Modifier.height(10.dp))
            options()
        }
        footer?.invoke(this)
    }
}

internal fun pct(v: Float) = "${(v * 100).roundToInt()}%"

// ---- loudness ------------------------------------------------------------------------------

@Composable
private fun LoudnessCard(viewModel: AudioLabViewModel) {
    val loudness by viewModel.loudness.collectAsState()
    EffectCard(
        picture = { LoudnessPicture(loudness, viewModel.fx) },
        header = {
            LabToggleRow(stringResource(R.string.fx_loudness_title), stringResource(R.string.fx_loudness_sub), loudness.enabled,
                { on -> viewModel.updateLoudness { it.copy(enabled = on) } }, highlightKey = "Loudness")
        },
        expanded = loudness.enabled,
        options = {
            LabChips(
                chips = listOf(
                    LabChip("gentle", stringResource(R.string.fx_loudness_gentle)),
                    LabChip("punchy", stringResource(R.string.fx_loudness_punchy)),
                    LabChip("night", stringResource(R.string.fx_loudness_night)),
                    LabChip("max", stringResource(R.string.fx_loudness_max)),
                ),
                selectedKey = when {
                    loudness.boostDb == 2f && loudness.compression == 0.15f -> "gentle"
                    loudness.boostDb == 4f && loudness.compression == 0.3f -> "punchy"
                    loudness.boostDb == 3f && loudness.compression == 0.85f -> "night"
                    loudness.boostDb == 9f && loudness.compression == 0.5f -> "max"
                    else -> null
                },
                onSelect = { key ->
                    val (boost, comp) = when (key) {
                        "gentle" -> 2f to 0.15f
                        "night" -> 3f to 0.85f
                        "max" -> 9f to 0.5f
                        else -> 4f to 0.3f
                    }
                    viewModel.updateLoudness { it.copy(boostDb = boost, compression = comp) }
                },
            )
            Spacer(Modifier.height(10.dp))
            LabPanel {
                LabSlider(stringResource(R.string.fx_boost), "+${String.format("%.1f", loudness.boostDb)} dB", loudness.boostDb,
                    { v -> viewModel.updateLoudness { it.copy(boostDb = (v * 2).roundToInt() / 2f) } }, 0f..12f)
                LabSlider(stringResource(R.string.fx_compression), pct(loudness.compression), loudness.compression,
                    { v -> viewModel.updateLoudness { it.copy(compression = (v * 100).roundToInt() / 100f) } }, 0f..1f)
                Text(
                    stringResource(R.string.fx_compression_note),
                    fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 16.sp, color = LabColors.Secondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
    )
}

// ---- spatial -------------------------------------------------------------------------------

private class CrossfeedLevel(val key: String, @StringRes val label: Int, val cutoff: Float, val feed: Float)

private val CrossfeedLevels = listOf(
    CrossfeedLevel("light", R.string.fx_xf_light, 700f, 4.5f),
    CrossfeedLevel("natural", R.string.fx_xf_natural, 700f, 6f),
    CrossfeedLevel("strong", R.string.fx_xf_strong, 650f, 9.5f),
)

@Composable
private fun SpatialCard(viewModel: AudioLabViewModel) {
    val spatial by viewModel.spatial.collectAsState()
    val stage by viewModel.stage.collectAsState()
    EffectCard(
        picture = { SpatialPicture(spatial) },
        header = {
            LabToggleRow(stringResource(R.string.fx_spatial_title), stringResource(R.string.fx_spatial_sub), spatial.enabled,
                { on -> viewModel.updateSpatial { it.copy(enabled = on) } }, highlightKey = "Spatial audio")
        },
        expanded = spatial.enabled,
        options = {
            LabSegmented(
                options = listOf(stringResource(R.string.fx_mode_crossfeed), stringResource(R.string.fx_mode_speakers)),
                selectedIndex = if (spatial.mode == SpatialMode.Crossfeed) 0 else 1,
                onSelect = { i -> viewModel.updateSpatial { it.copy(mode = if (i == 0) SpatialMode.Crossfeed else SpatialMode.Speakers) } },
                height = 42.dp,
            )
            Spacer(Modifier.height(10.dp))
            if (spatial.mode == SpatialMode.Crossfeed) {
                LabChips(
                    chips = CrossfeedLevels.map { LabChip(it.key, stringResource(it.label)) },
                    selectedKey = CrossfeedLevels.firstOrNull { it.cutoff == spatial.cutoffHz && it.feed == spatial.feedDb }?.key,
                    onSelect = { key ->
                        CrossfeedLevels.firstOrNull { it.key == key }?.let { l ->
                            viewModel.updateSpatial { it.copy(cutoffHz = l.cutoff, feedDb = l.feed) }
                        }
                    },
                )
                Spacer(Modifier.height(10.dp))
                LabPanel {
                    LabSlider(stringResource(R.string.fx_head_shadow), "${spatial.cutoffHz.roundToInt()} Hz", spatial.cutoffHz,
                        { v -> viewModel.updateSpatial { it.copy(cutoffHz = (v / 10).roundToInt() * 10f) } }, 300f..1500f)
                    LabSlider(stringResource(R.string.fx_mode_crossfeed), "−${String.format("%.1f", spatial.feedDb)} dB", 16f - spatial.feedDb,
                        { v -> viewModel.updateSpatial { it.copy(feedDb = ((16f - v) * 2).roundToInt() / 2f) } }, 1f..15f)
                    LabSlider(stringResource(R.string.fx_amount), pct(spatial.amount), spatial.amount,
                        { v -> viewModel.updateSpatial { it.copy(amount = v) } }, 0f..1f)
                }
            } else {
                LabPanel {
                    LabSlider(stringResource(R.string.fx_speaker_angle), "±${spatial.speakerAngle.roundToInt()}°", spatial.speakerAngle,
                        { v -> viewModel.updateSpatial { it.copy(speakerAngle = v.roundToInt().toFloat()) } }, 10f..90f)
                    LabSlider(stringResource(R.string.fx_amount), pct(spatial.amount), spatial.amount,
                        { v -> viewModel.updateSpatial { it.copy(amount = v) } }, 0f..1f)
                    Text(
                        stringResource(R.string.fx_speakers_note),
                        fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 16.sp, color = LabColors.Secondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
        footer = if (stage.enabled && spatial.enabled) {
            {
                Text(
                    stringResource(R.string.stage_spatial_note),
                    fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 16.sp, color = LabColors.Secondary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                )
            }
        } else null,
    )
}

// ---- mono --------------------------------------------------------------------------------

@Composable
private fun MonoCard(viewModel: AudioLabViewModel) {
    val spatial by viewModel.spatial.collectAsState()
    LabCard(padding = 10.dp) {
        LabToggleRow(
            title = stringResource(R.string.fx_mono_title),
            subtitle = stringResource(R.string.fx_mono_sub),
            checked = spatial.mono,
            onCheckedChange = { on -> viewModel.updateSpatial { it.copy(mono = on) } },
            leadingDot = true,
        )
    }
}

// ---- speed & pitch -------------------------------------------------------------------------

private class SpeedPreset(val key: String, @StringRes val labelRes: Int?, val rawLabel: String?, val speed: Float, val preservePitch: Boolean, val withReverb: Boolean = false)

private val SpeedPresets = listOf(
    SpeedPreset("normal", R.string.fx_speed_normal, null, 1f, true),
    SpeedPreset("slowed", R.string.fx_speed_slowed, null, 0.85f, false),
    SpeedPreset("slowed_reverb", R.string.fx_speed_slowed_reverb, null, 0.85f, false, withReverb = true),
    SpeedPreset("nightcore", R.string.fx_speed_nightcore, null, 1.25f, false),
    SpeedPreset("0.75", null, "0.75×", 0.75f, true),
    SpeedPreset("1.25", null, "1.25×", 1.25f, true),
    SpeedPreset("1.5", null, "1.5×", 1.5f, true),
    SpeedPreset("2", null, "2×", 2f, true),
)

@Composable
private fun SpeedCard(viewModel: AudioLabViewModel) {
    val playback by viewModel.playback.collectAsState()
    val reverb by viewModel.reverb.collectAsState()
    EffectCard(
        picture = { SpeedPicture(playback) },
        header = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.fx_speed_title), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color.White)
                    Text(
                        stringResource(if (playback.preservePitch) R.string.fx_pitch_stays else R.string.fx_pitch_follows),
                        fontFamily = InterFontFamily, fontSize = 12.sp, color = LabColors.Secondary,
                    )
                }
                StepButton("−") { viewModel.updatePlayback { it.copy(speed = ((it.speed - 0.05f) * 100).roundToInt() / 100f) } }
                Text(
                    String.format("%.2f×", playback.speed),
                    fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
                StepButton("+") { viewModel.updatePlayback { it.copy(speed = ((it.speed + 0.05f) * 100).roundToInt() / 100f) } }
            }
        },
        expanded = true,
        options = {
            LabChips(
                chips = SpeedPresets.map { LabChip(it.key, it.labelRes?.let { id -> stringResource(id) } ?: it.rawLabel.orEmpty()) },
                selectedKey = if (playback.speed == 0.85f && !playback.preservePitch) {
                    if (reverb.enabled) "slowed_reverb" else "slowed"
                } else {
                    SpeedPresets.firstOrNull { p ->
                        !p.withReverb && p.speed == playback.speed && p.preservePitch == playback.preservePitch &&
                            (!p.preservePitch || playback.pitchSemitones == 0f)
                    }?.key
                },
                onSelect = { key ->
                    val p = SpeedPresets.first { it.key == key }
                    viewModel.updatePlayback { it.copy(speed = p.speed, preservePitch = p.preservePitch, pitchSemitones = 0f) }
                    if (p.withReverb) {
                        ReverbPresets.All.firstOrNull { it.id == "hall" }?.let { hall ->
                            viewModel.updateReverb { it.withPreset(hall).copy(enabled = true) }
                        }
                    } else if (key == "slowed" && reverb.enabled) {
                        // otherwise the tap does nothing: the chip stays on slowed + reverb while the reverb plays
                        viewModel.updateReverb { it.copy(enabled = false) }
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            LabPanel {
                LabSlider(
                    stringResource(R.string.fx_speed), String.format("%.2f×", playback.speed), log10(playback.speed),
                    { v -> viewModel.updatePlayback { it.copy(speed = (10f.pow(v) * 100).roundToInt() / 100f) } },
                    log10(MinSpeed.toFloat())..log10(MaxSpeed.toFloat()),
                )
                LabToggleRow(stringResource(R.string.fx_preserve_pitch), stringResource(R.string.fx_preserve_pitch_sub), playback.preservePitch,
                    { on -> viewModel.updatePlayback { it.copy(preservePitch = on) } })
                LabCollapsible(playback.preservePitch) {
                    LabSlider(
                        stringResource(R.string.fx_pitch),
                        stringResource(R.string.fx_semitones, (if (playback.pitchSemitones > 0) "+" else "") + playback.pitchSemitones.roundToInt()),
                        playback.pitchSemitones,
                        { v -> viewModel.updatePlayback { it.copy(pitchSemitones = v.roundToInt().toFloat()) } },
                        -12f..12f,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                LabTextAction(stringResource(R.string.fx_reset), R.drawable.refresh, enabled = !playback.isNormal) {
                    viewModel.updatePlayback { com.zann.zlys.eq.PlaybackSettings() }
                }
            }
        },
    )
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(32.dp).clip(CircleShape).background(LabColors.Row).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
    }
}
