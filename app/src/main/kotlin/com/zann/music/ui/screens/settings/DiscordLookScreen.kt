package com.zann.music.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zann.music.R
import com.zann.music.data.discord.PresenceButtonTarget
import com.zann.music.data.discord.PresenceImage
import com.zann.music.data.discord.savePresencePictureFor
import com.zann.music.data.settings.AppSettings
import com.zann.music.ui.theme.SystemColors
import kotlinx.coroutines.launch

private val SpinFpsSteps = listOf(10, 12, 14, 17, 20, 25, 33, 50)

/**
 * The part of the Discord page that lets the person edit how the status looks: the two pictures (the song's cover,
 * the artist, the app logo, a photo of their own, or the cover turning round), the words on each line, and the
 * buttons. Brought over from the VIBELYS source project's Discord page.
 */
fun LazyListScope.discordLookItems(settings: AppSettings, change: ((AppSettings) -> AppSettings) -> Unit) {
    item(key = "look_large") {
        SettingsGroup(header = stringResource(R.string.dsc_large_image)) {
            val options = PresenceImage.ForLarge
            options.forEachIndexed { i, option ->
                SettingsChoiceRow(
                    title = imageLabel(option),
                    selected = settings.discordLargeImage == option,
                    onClick = { change { it.copy(discordLargeImage = option) } },
                    divider = i < options.lastIndex || settings.discordLargeImage == PresenceImage.CUSTOM,
                )
            }
            if (settings.discordLargeImage == PresenceImage.CUSTOM) {
                PhotoRows(
                    slot = "large",
                    current = settings.discordLargeCustom,
                    onPicked = { uri -> change { it.copy(discordLargeCustom = uri) } },
                    onRemove = { change { it.copy(discordLargeCustom = "") } },
                )
            }
        }
    }
    item(key = "look_small") {
        SettingsGroup(header = stringResource(R.string.dsc_small_image), footer = stringResource(R.string.dsc_pictures_footer)) {
            val options = PresenceImage.ForSmall
            options.forEachIndexed { i, option ->
                SettingsChoiceRow(
                    title = imageLabel(option),
                    selected = settings.discordSmallImage == option,
                    onClick = { change { it.copy(discordSmallImage = option) } },
                    divider = i < options.lastIndex || settings.discordSmallImage == PresenceImage.CUSTOM,
                )
            }
            if (settings.discordSmallImage == PresenceImage.CUSTOM) {
                PhotoRows(
                    slot = "small",
                    current = settings.discordSmallCustom,
                    onPicked = { uri -> change { it.copy(discordSmallCustom = uri) } },
                    onRemove = { change { it.copy(discordSmallCustom = "") } },
                )
            }
        }
    }
    if (settings.discordLargeImage.isRotating || settings.discordSmallImage.isRotating) {
        item(key = "look_spin") {
            SettingsGroup(header = stringResource(R.string.dsc_spin_header)) {
                SettingsSliderRow(
                    title = stringResource(R.string.dsc_spin_seconds, settings.discordSpinSeconds),
                    value = settings.discordSpinSeconds.toFloat(),
                    onValueChange = { v -> change { it.copy(discordSpinSeconds = v.toInt().coerceIn(2, 20)) } },
                    valueRange = 2f..20f,
                    valueLabel = "${settings.discordSpinSeconds}s",
                    steps = 17,
                )
                val fpsIndex = SpinFpsSteps.indexOf(settings.discordSpinFps).takeIf { it >= 0 } ?: SpinFpsSteps.indexOf(25)
                SettingsSliderRow(
                    title = stringResource(R.string.dsc_spin_fps, SpinFpsSteps[fpsIndex]),
                    value = fpsIndex.toFloat(),
                    onValueChange = { v -> change { it.copy(discordSpinFps = SpinFpsSteps[v.toInt().coerceIn(0, SpinFpsSteps.lastIndex)]) } },
                    valueRange = 0f..SpinFpsSteps.lastIndex.toFloat(),
                    valueLabel = "${SpinFpsSteps[fpsIndex]} fps",
                    steps = SpinFpsSteps.size - 2,
                    divider = false,
                )
            }
        }
    }
    item(key = "look_text") {
        SettingsGroup(header = stringResource(R.string.dsc_text_header), footer = stringResource(R.string.dsc_text_footer)) {
            PresenceTextField(stringResource(R.string.dsc_text_details), settings.discordDetails) { v -> change { it.copy(discordDetails = v) } }
            PresenceTextField(stringResource(R.string.dsc_text_state), settings.discordState) { v -> change { it.copy(discordState = v) } }
            PresenceTextField(stringResource(R.string.dsc_text_large), settings.discordLargeText) { v -> change { it.copy(discordLargeText = v) } }
            PresenceTextField(stringResource(R.string.dsc_text_small), settings.discordSmallText, divider = false) { v -> change { it.copy(discordSmallText = v) } }
        }
    }
    item(key = "look_buttons") {
        SettingsGroup(header = stringResource(R.string.dsc_buttons_header), footer = stringResource(R.string.dsc_buttons_footer)) {
            ButtonRows(
                title = stringResource(R.string.dsc_button1),
                text = settings.discordButton1Text,
                target = settings.discordButton1Target,
                onText = { v -> change { it.copy(discordButton1Text = v) } },
                onTarget = { v -> change { it.copy(discordButton1Target = v) } },
                divider = true,
            )
            ButtonRows(
                title = stringResource(R.string.dsc_button2),
                text = settings.discordButton2Text,
                target = settings.discordButton2Target,
                onText = { v -> change { it.copy(discordButton2Text = v) } },
                onTarget = { v -> change { it.copy(discordButton2Target = v) } },
                divider = false,
            )
        }
    }
}

@Composable
private fun imageLabel(image: PresenceImage): String = stringResource(
    when (image) {
        PresenceImage.OFF -> R.string.dsc_img_off
        PresenceImage.ARTWORK -> R.string.dsc_img_artwork
        PresenceImage.ARTIST -> R.string.dsc_img_artist
        PresenceImage.APP_LOGO -> R.string.dsc_img_logo
        PresenceImage.SPINNING_ARTWORK -> R.string.dsc_img_spin_artwork
        PresenceImage.SPINNING_ARTIST -> R.string.dsc_img_spin_artist
        PresenceImage.CUSTOM -> R.string.dsc_img_custom
    }
)

@Composable
private fun PhotoRows(slot: String, current: String, onPicked: (String) -> Unit, onRemove: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.dsc_photo_failed)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = savePresencePictureFor(context, uri, slot)
                if (saved == null) Toast.makeText(context, failed, Toast.LENGTH_SHORT).show() else onPicked(saved)
            }
        }
    }
    SettingsRow(
        title = stringResource(if (current.isBlank()) R.string.dsc_pick_photo else R.string.dsc_change_photo),
        icon = Icons.Default.AddPhotoAlternate, iconTint = SystemColors.Blue,
        divider = current.isNotBlank(),
        onClick = { picker.launch("image/*") },
        trailing = if (current.isNotBlank()) {
            { AsyncImage(model = current, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))) }
        } else null,
    )
    if (current.isNotBlank()) {
        SettingsActionRow(
            title = stringResource(R.string.dsc_remove_photo),
            destructive = true,
            icon = Icons.Default.Delete, iconTint = SystemColors.Red,
            onClick = onRemove,
            divider = false,
        )
    }
}

@Composable
private fun PresenceTextField(label: String, value: String, divider: Boolean = true, onValueChange: (String) -> Unit) {
    var text by remember { mutableStateOf(value) }
    SettingsControlRow(divider = divider) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; onValueChange(it) },
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ButtonRows(
    title: String,
    text: String,
    target: PresenceButtonTarget,
    onText: (String) -> Unit,
    onTarget: (PresenceButtonTarget) -> Unit,
    divider: Boolean,
) {
    SettingsControlRow(title = title, divider = false) {}
    PresenceButtonTarget.entries.forEach { option ->
        SettingsChoiceRow(
            title = stringResource(
                when (option) {
                    PresenceButtonTarget.NONE -> R.string.dsc_btn_none
                    PresenceButtonTarget.SONG -> R.string.dsc_btn_song
                    PresenceButtonTarget.VIBELYS -> R.string.dsc_btn_app
                }
            ),
            selected = target == option,
            onClick = { onTarget(option) },
            divider = option != PresenceButtonTarget.entries.last() || target != PresenceButtonTarget.NONE,
        )
    }
    if (target != PresenceButtonTarget.NONE) {
        PresenceTextField(stringResource(R.string.dsc_btn_text), text, divider = divider, onValueChange = onText)
    }
}
