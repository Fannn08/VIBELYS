package com.zann.music.feature.discord

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.zann.music.R
import com.zann.music.core.feature.ScreenScope
import com.zann.music.data.discord.DiscordAccount
import com.zann.music.data.discord.DiscordAuthState
import com.zann.music.data.discord.DiscordPresence
import com.zann.music.data.discord.DiscordStatus
import com.zann.music.data.discord.DiscordUser
import com.zann.music.data.discord.PresenceButtonTarget
import com.zann.music.data.discord.PresenceImage
import com.zann.music.data.discord.savePresencePictureFor
import com.zann.music.data.settings.AppSettings
import com.zann.music.data.settings.DiscordActivityKind
import com.zann.music.data.settings.DiscordOnlineStatus
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.ui.components.Toasts
import com.zann.music.ui.icons.AuIcons
import com.zann.music.ui.settings.ChoiceDialog
import com.zann.music.ui.settings.ConfirmDialog
import com.zann.music.ui.settings.SettingsHeaderFirst
import com.zann.music.ui.settings.SettingsPageScaffold
import com.zann.music.ui.settings.SettingsRow
import com.zann.music.ui.settings.SettingsSection
import com.zann.music.ui.settings.TextInputDialog
import com.zann.music.ui.settings.ToggleRow
import com.zann.music.ui.settings.ValueSliderDialog
import com.zann.music.ui.theme.Au
import kotlinx.coroutines.launch

private val Blurple = Color(0xFF5865F2)
private val CardBg = Color(0xFF232428)
private val CardText = Color(0xFFF2F3F5)
private val CardMuted = Color(0xFFB5BAC1)
private val SpinFpsSteps = listOf(10, 12, 14, 17, 20, 25, 33, 50)

/**
 * Halaman Discord lengkap (dibawa dari VIBELYS 2.1.17): akun, hidup/mati, gaya aktivitas, gambar besar dan kecil
 * (termasuk foto sendiri dan cover berputar), teks, tombol, dan pratinjau. Memakai komponen pengaturan v3.
 */
@Composable
internal fun DiscordPage(scope: ScreenScope) {
    val context = LocalContext.current
    val user by DiscordAccount.user.collectAsState()
    val auth by DiscordAccount.auth.collectAsState()
    val status by DiscordPresence.status.collectAsState()
    var settings by remember { mutableStateOf(SettingsRepository.current) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val signedIn = stringResource(R.string.dcx_signed_in)
    val signedOut = stringResource(R.string.dcx_signed_out)
    val noBrowser = stringResource(R.string.dcx_no_browser)

    fun change(next: AppSettings) {
        settings = next
        SettingsRepository.save(next)
        DiscordPresence.refresh()
    }

    // Browser mengembalikan kode lewat DiscordOAuthCallbackActivity; begitu akun muncul, hidupkan tampilan lagu.
    var hadUser by remember { mutableStateOf(user != null) }
    LaunchedEffect(user) {
        if (user != null && !hadUser) {
            change(settings.copy(discordPresence = true))
            Toasts.show(signedIn)
        }
        hadUser = user != null
    }

    fun connect() {
        if (!DiscordAccount.launchLogin(context)) Toasts.show(noBrowser, failure = true)
    }

    SettingsPageScaffold(stringResource(R.string.dc_title), onBack = scope.back, onBackLong = null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SettingsHeaderFirst()
            AccountCard(user, auth, status, settings.discordPresence, onConnect = ::connect, onCancel = DiscordAccount::cancelLogin)

            if (user != null) {
                SettingsSection(null as Int?) {
                    ToggleRow(
                        stringResource(R.string.dcx_show_presence),
                        settings.discordPresence,
                        onChange = { v ->
                            settings = settings.copy(discordPresence = v)
                            SettingsRepository.save(settings)
                            if (v) DiscordPresence.refresh() else DiscordPresence.stop()
                        },
                        subtitle = stringResource(R.string.dcx_footer),
                    )
                    ToggleRow(
                        stringResource(R.string.dcx_show_paused),
                        settings.discordShowPaused,
                        onChange = { change(settings.copy(discordShowPaused = it)) },
                        enabled = settings.discordPresence,
                    )
                    ToggleRow(
                        "Lirik real-time",
                        settings.discordLyrics,
                        onChange = { change(settings.copy(discordLyrics = it)) },
                        subtitle = "Baris lirik yang sedang dinyanyikan tampil langsung di status Discord",
                        enabled = settings.discordPresence,
                    )
                    ToggleRow(
                        stringResource(R.string.dcx_buttons),
                        settings.discordButtons,
                        onChange = { change(settings.copy(discordButtons = it)) },
                        subtitle = stringResource(R.string.dcx_buttons_sub),
                        enabled = settings.discordPresence,
                    )
                }

                SettingsSection(stringResource(R.string.dcx_style)) {
                    PickRow(
                        title = stringResource(R.string.dcx_activity_type),
                        options = DiscordActivityKind.entries,
                        selected = settings.discordActivity,
                        label = { stringResource(if (it == DiscordActivityKind.LISTENING) R.string.dcx_listening else R.string.dcx_playing) },
                        enabled = settings.discordPresence,
                        onPick = { change(settings.copy(discordActivity = it)) },
                    )
                    PickRow(
                        title = stringResource(R.string.dcx_online_status),
                        options = DiscordOnlineStatus.entries,
                        selected = settings.discordStatus,
                        label = {
                            stringResource(
                                when (it) {
                                    DiscordOnlineStatus.ONLINE -> R.string.dcx_online
                                    DiscordOnlineStatus.IDLE -> R.string.dcx_idle
                                    DiscordOnlineStatus.DND -> R.string.dcx_dnd
                                },
                            )
                        },
                        enabled = settings.discordPresence,
                        onPick = { change(settings.copy(discordStatus = it)) },
                    )
                }

                SettingsSection(stringResource(R.string.dcx_large_image)) {
                    PickRow(
                        title = stringResource(R.string.dcx_picture),
                        options = PresenceImage.ForLarge,
                        selected = settings.discordLargeImage,
                        label = { imageLabel(it) },
                        onPick = { change(settings.copy(discordLargeImage = it)) },
                    )
                    if (settings.discordLargeImage == PresenceImage.CUSTOM) {
                        PhotoRows("large", settings.discordLargeCustom, onPicked = { change(settings.copy(discordLargeCustom = it)) }, onRemove = { change(settings.copy(discordLargeCustom = "")) })
                    }
                }
                SettingsSection(stringResource(R.string.dcx_small_image)) {
                    PickRow(
                        title = stringResource(R.string.dcx_picture),
                        options = PresenceImage.ForSmall,
                        selected = settings.discordSmallImage,
                        label = { imageLabel(it) },
                        onPick = { change(settings.copy(discordSmallImage = it)) },
                    )
                    if (settings.discordSmallImage == PresenceImage.CUSTOM) {
                        PhotoRows("small", settings.discordSmallCustom, onPicked = { change(settings.copy(discordSmallCustom = it)) }, onRemove = { change(settings.copy(discordSmallCustom = "")) })
                    }
                }
                Note(stringResource(R.string.dcx_pictures_footer))

                if (settings.discordLargeImage.isRotating || settings.discordSmallImage.isRotating) {
                    SettingsSection(stringResource(R.string.dcx_spin_header)) {
                        var secondsDialog by remember { mutableStateOf(false) }
                        var fpsDialog by remember { mutableStateOf(false) }
                        SettingsRow(
                            stringResource(R.string.dcx_spin_seconds),
                            onClick = { secondsDialog = true },
                            value = "${settings.discordSpinSeconds} s",
                        )
                        SettingsRow(
                            stringResource(R.string.dcx_spin_fps),
                            onClick = { fpsDialog = true },
                            value = "${settings.discordSpinFps} fps",
                        )
                        if (secondsDialog) {
                            ValueSliderDialog(
                                stringResource(R.string.dcx_spin_seconds),
                                settings.discordSpinSeconds.toFloat(),
                                2f..20f,
                                17,
                                8f,
                                { "${it.toInt()} s" },
                                onSave = { change(settings.copy(discordSpinSeconds = it.toInt().coerceIn(2, 20))) },
                                onDismiss = { secondsDialog = false },
                            )
                        }
                        if (fpsDialog) {
                            ChoiceDialog(
                                stringResource(R.string.dcx_spin_fps),
                                SpinFpsSteps,
                                settings.discordSpinFps,
                                { "$it fps" },
                                onPick = { change(settings.copy(discordSpinFps = it)); fpsDialog = false },
                                onDismiss = { fpsDialog = false },
                            )
                        }
                    }
                }

                SettingsSection(stringResource(R.string.dcx_text_header)) {
                    TextRow(stringResource(R.string.dcx_text_details), settings.discordDetails) { change(settings.copy(discordDetails = it)) }
                    TextRow(stringResource(R.string.dcx_text_state), settings.discordState) { change(settings.copy(discordState = it)) }
                    TextRow(stringResource(R.string.dcx_text_large), settings.discordLargeText) { change(settings.copy(discordLargeText = it)) }
                    TextRow(stringResource(R.string.dcx_text_small), settings.discordSmallText) { change(settings.copy(discordSmallText = it)) }
                }
                Note(stringResource(R.string.dcx_text_footer))

                SettingsSection(stringResource(R.string.dcx_buttons_header)) {
                    ButtonRows(
                        stringResource(R.string.dcx_button1),
                        settings.discordButton1Text,
                        settings.discordButton1Target,
                        onText = { change(settings.copy(discordButton1Text = it)) },
                        onTarget = { change(settings.copy(discordButton1Target = it)) },
                    )
                    ButtonRows(
                        stringResource(R.string.dcx_button2),
                        settings.discordButton2Text,
                        settings.discordButton2Target,
                        onText = { change(settings.copy(discordButton2Text = it)) },
                        onTarget = { change(settings.copy(discordButton2Target = it)) },
                    )
                }
                Note(stringResource(R.string.dcx_buttons_footer))

                SettingsSection(stringResource(R.string.dcx_preview)) {
                    PresencePreview(
                        name = user?.name.orEmpty(),
                        avatar = user?.avatarUrl,
                        listening = settings.discordActivity == DiscordActivityKind.LISTENING,
                        buttons = settings.discordButtons,
                        button2 = settings.discordButton2Text.ifBlank { null },
                    )
                }

                SettingsSection(null as Int?) {
                    SettingsRow(stringResource(R.string.dcx_reconnect), icon = AuIcons.Update, onClick = ::connect)
                    SettingsRow(stringResource(R.string.dcx_sign_out), icon = AuIcons.Trash, onClick = { confirmSignOut = true }, chevron = false)
                }
                Note(stringResource(R.string.dcx_risk))
            }
            Spacer(Modifier.height(scope.bottomPadding.calculateBottomPadding() + 24.dp))
        }
    }

    if (confirmSignOut) {
        ConfirmDialog(
            title = null,
            message = stringResource(R.string.dcx_sign_out_confirm),
            onConfirm = {
                confirmSignOut = false
                DiscordPresence.stop()
                DiscordAccount.signOut()
                change(settings.copy(discordPresence = false))
                Toasts.show(signedOut)
            },
            onDismiss = { confirmSignOut = false },
            destructive = true,
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        color = Au.colors.muted,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
    )
}

/** A row that shows the current choice on the right and opens the chooser dialog. */
@Composable
private fun <T> PickRow(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onPick: (T) -> Unit,
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    SettingsRow(title, enabled = enabled, onClick = { open = true }, value = label(selected))
    if (open) {
        ChoiceDialog(title, options, selected, label, onPick = { onPick(it); open = false }, onDismiss = { open = false })
    }
}

/** A row that edits one line of text in a dialog; the current text is the grey value on the right. */
@Composable
private fun TextRow(title: String, value: String, onSave: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingsRow(title, onClick = { open = true }, value = value.ifBlank { "—" })
    if (open) {
        TextInputDialog(title = title, initial = value, onSave = { onSave(it.trim()); open = false }, onDismiss = { open = false })
    }
}

@Composable
private fun imageLabel(image: PresenceImage): String = stringResource(
    when (image) {
        PresenceImage.OFF -> R.string.dcx_img_off
        PresenceImage.ARTWORK -> R.string.dcx_img_artwork
        PresenceImage.ARTIST -> R.string.dcx_img_artist
        PresenceImage.APP_LOGO -> R.string.dcx_img_logo
        PresenceImage.SPINNING_ARTWORK -> R.string.dcx_img_spin_artwork
        PresenceImage.SPINNING_ARTIST -> R.string.dcx_img_spin_artist
        PresenceImage.CUSTOM -> R.string.dcx_img_custom
    },
)

@Composable
private fun PhotoRows(slot: String, current: String, onPicked: (String) -> Unit, onRemove: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.dcx_photo_failed)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = savePresencePictureFor(context, uri, slot)
                if (saved == null) Toasts.show(failed, failure = true) else onPicked(saved)
            }
        }
    }
    SettingsRow(
        stringResource(if (current.isBlank()) R.string.dcx_pick_photo else R.string.dcx_change_photo),
        icon = AuIcons.Image,
        onClick = { picker.launch("image/*") },
        trailing = if (current.isNotBlank()) {
            { AsyncImage(model = current, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp))) }
        } else null,
    )
    if (current.isNotBlank()) {
        SettingsRow(stringResource(R.string.dcx_remove_photo), icon = AuIcons.Trash, onClick = onRemove, chevron = false)
    }
}

@Composable
private fun ButtonRows(
    title: String,
    text: String,
    target: PresenceButtonTarget,
    onText: (String) -> Unit,
    onTarget: (PresenceButtonTarget) -> Unit,
) {
    PickRow(
        title = title,
        options = PresenceButtonTarget.entries,
        selected = target,
        label = {
            stringResource(
                when (it) {
                    PresenceButtonTarget.NONE -> R.string.dcx_btn_none
                    PresenceButtonTarget.SONG -> R.string.dcx_btn_song
                    PresenceButtonTarget.VIBELYS -> R.string.dcx_btn_app
                },
            )
        },
        onPick = onTarget,
    )
    if (target != PresenceButtonTarget.NONE) TextRow(stringResource(R.string.dcx_btn_text), text, onText)
}

@Composable
private fun AccountCard(
    user: DiscordUser?,
    auth: DiscordAuthState,
    status: DiscordStatus,
    presenceOn: Boolean,
    onConnect: () -> Unit,
    onCancel: () -> Unit,
) {
    val c = Au.colors
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(Blurple), contentAlignment = Alignment.Center) {
            if (user?.avatarUrl != null) {
                AsyncImage(model = user.avatarUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(76.dp).clip(CircleShape))
            } else {
                androidx.compose.material3.Icon(AuIcons.Music, null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        if (user != null) {
            Text(user.name, color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (user.username != user.name) Text("@${user.username}", color = c.muted, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (label, tint) = statusOf(status, presenceOn)
                Box(Modifier.size(9.dp).clip(CircleShape).background(tint))
                Spacer(Modifier.width(6.dp))
                Text(label, color = c.muted, fontSize = 13.sp)
            }
        } else {
            Text(stringResource(R.string.dcx_connect_title), color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.dcx_connect_body), color = c.muted, fontSize = 14.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            when (auth) {
                DiscordAuthState.Waiting, DiscordAuthState.Exchanging -> {
                    Text(
                        stringResource(if (auth == DiscordAuthState.Waiting) R.string.dcx_waiting_browser else R.string.dcx_checking),
                        color = c.text,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton(stringResource(R.string.dcx_open_again), onConnect)
                        PillButton(stringResource(R.string.look_cancel), onCancel)
                    }
                }
                else -> {
                    if (auth is DiscordAuthState.Failed) {
                        Text(
                            stringResource(R.string.dcx_sign_in_failed) + "\n" + auth.message,
                            color = Color(0xFFFF6B6B),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Blurple).clickable(onClick = onConnect).padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(stringResource(R.string.dc_login), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.dcx_browser_hint), color = c.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun PillButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(Au.colors.surfaceHigh).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Au.colors.text, fontSize = 14.sp) }
}

@Composable
private fun statusOf(status: DiscordStatus, enabled: Boolean): Pair<String, Color> = when {
    !enabled -> stringResource(R.string.dcx_status_off) to Color(0xFF8B92A0)
    status == DiscordStatus.CONNECTED -> stringResource(R.string.dcx_status_connected) to Color(0xFF3BA55D)
    status == DiscordStatus.CONNECTING -> stringResource(R.string.dcx_status_connecting) to Color(0xFFFAA61A)
    status == DiscordStatus.AUTH_FAILED -> stringResource(R.string.dcx_status_auth_failed) to Color(0xFFED4245)
    status == DiscordStatus.ERROR -> stringResource(R.string.dcx_status_error) to Color(0xFFED4245)
    else -> stringResource(R.string.dcx_status_idle) to Color(0xFF8B92A0)
}

/** Tiruan kecil kartu aktivitas supaya terlihat seperti apa yang dilihat teman. */
@Composable
private fun PresencePreview(name: String, avatar: String?, listening: Boolean, buttons: Boolean, button2: String?) {
    Column(
        Modifier
            .padding(12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .border(1.dp, Color(0xFF3F4147), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = avatar,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(26.dp).clip(CircleShape).background(Blurple),
            )
            Spacer(Modifier.width(8.dp))
            Text(name, color = CardText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(if (listening) R.string.dcx_preview_listening else R.string.dcx_preview_playing).uppercase(),
            color = CardMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF3F4147)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("VIBELYS", color = CardText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(stringResource(R.string.dcx_preview_title), color = CardText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.dcx_preview_artist), color = CardMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (buttons && button2 != null) {
            Box(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF4E5058)).padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(button2, color = CardText, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
        }
    }
}
