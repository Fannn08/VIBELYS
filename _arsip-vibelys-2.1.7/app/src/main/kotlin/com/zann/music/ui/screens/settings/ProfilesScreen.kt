package com.zann.music.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.music.core.AppRestart
import com.zann.music.data.profile.AuthError
import com.zann.music.data.profile.Profile
import com.zann.music.data.profile.ProfileStore
import com.zann.music.playback.PlayerManager
import com.zann.music.ui.components.VyoraTextField
import com.zann.music.ui.screens.auth.authErrorText
import com.zann.music.ui.theme.SystemColors
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraGroupedCell
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.launch

private val DialogShape = RoundedCornerShape(26.dp)

/** Kartu di Pengaturan: akun VIBELYS yang sedang masuk, dengan foto profilnya. Mengarah ke [ProfilesScreen]. */
@Composable
fun ProfileSettingsRow(onClick: () -> Unit) {
    val activeId by ProfileStore.activeId.collectAsState()
    val profiles by ProfileStore.profiles.collectAsState()
    val data by com.zann.music.data.profile.ProfileExtras.data.collectAsState()
    val name = profiles.firstOrNull { it.id == activeId }?.username ?: "—"
    val fxCols = com.zann.music.ui.screens.profile.fxColors(data.activeFx)
    val tintA = fxCols.firstOrNull() ?: VyoraAccent
    val tintB = fxCols.getOrNull(1) ?: Color(0xFFB36BFF)
    val shape = RoundedCornerShape(28.dp)
    androidx.compose.foundation.layout.Box(
        Modifier.padding(top = 26.dp).fillMaxWidth().clip(shape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(tintA.copy(alpha = 0.30f), VyoraGroupedCell, tintB.copy(alpha = 0.26f))))
            .border(1.dp, androidx.compose.ui.graphics.Brush.linearGradient(listOf(tintA.copy(alpha = 0.55f), Color.White.copy(alpha = 0.06f), tintB.copy(alpha = 0.45f))), shape)
            .clickable(onClick = onClick),
    ) {
        // Efek profil hidup di dalam kartu: partikel bergerak di belakang foto dan nama.
        com.zann.music.ui.components.FxField(data.activeFx, Modifier.matchParentSize(), strength = 0.7f, intro = false)
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            com.zann.music.ui.screens.profile.ProfileAvatar(data, name, 64.dp, fx = data.activeFx)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                com.zann.music.ui.screens.profile.EffectName("@$name", data.activeEffect, 22.sp)
                if (data.tags.isNotEmpty()) com.zann.music.ui.screens.profile.TagChips(data.tags, Modifier.padding(top = 4.dp, bottom = 2.dp))
                Text("Lihat dan atur profil", color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall)
            }
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = VyoraText)
            }
        }
    }
}

@Composable
fun ProfilesScreen(onBack: () -> Unit, onOpenProfile: () -> Unit = {}) {
    val context = LocalContext.current
    val profiles by ProfileStore.profiles.collectAsState()
    val activeId by ProfileStore.activeId.collectAsState()
    var picked by remember { mutableStateOf<Profile?>(null) }
    var signOutDialog by remember { mutableStateOf(false) }
    val deleted = stringResource(R.string.profiles_deleted)

    val current = profiles.firstOrNull { it.id == activeId }
    val others = profiles.filter { it.id != activeId }

    SettingsPage(title = stringResource(R.string.profiles_title), onBack = onBack) {
        if (current != null) {
            item(key = "current") {
                SettingsGroup {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        run {
                            val pd by com.zann.music.data.profile.ProfileExtras.data.collectAsState()
                            com.zann.music.ui.screens.profile.ProfileAvatar(pd, current.username, 56.dp, fx = pd.activeFx)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                current.username, color = VyoraText, style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                stringResource(R.string.profiles_signed_in), color = VyoraTextMuted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
        if (current != null) {
            item(key = "view_profile") {
                SettingsGroup {
                    SettingsNavRow(
                        title = stringResource(R.string.profile_title),
                        icon = Icons.Default.Person, iconTint = SystemColors.Blue,
                        onClick = onOpenProfile, divider = false,
                    )
                }
            }
        }
        if (others.isNotEmpty()) {
            item(key = "others") {
                SettingsGroup(header = stringResource(R.string.profiles_others)) {
                    others.forEachIndexed { i, p ->
                        SettingsRow(
                            title = p.username,
                            icon = Icons.Default.SwapHoriz, iconTint = SystemColors.Green,
                            onClick = { picked = p },
                            divider = i != others.lastIndex,
                        )
                    }
                }
            }
        }
        item(key = "actions") {
            SettingsGroup(footer = stringResource(R.string.profiles_footer)) {
                SettingsNavRow(
                    title = stringResource(R.string.profiles_add),
                    icon = Icons.Default.PersonAdd, iconTint = SystemColors.Blue,
                    onClick = {
                        PlayerManager.pause()
                        ProfileStore.logout(forRegister = true)
                    },
                )
                SettingsActionRow(
                    title = stringResource(R.string.profiles_logout),
                    icon = Icons.AutoMirrored.Filled.Logout, iconTint = SystemColors.Red,
                    destructive = true, divider = false,
                    onClick = { signOutDialog = true },
                )
            }
        }
    }

    picked?.let { target ->
        PasswordActionDialog(
            profile = target,
            onDismiss = { picked = null },
            onSwitched = {
                picked = null
                PlayerManager.pause()
                if (ProfileStore.needsRestart()) AppRestart.restart(context)
            },
            onDeleted = {
                picked = null
                Toast.makeText(context, deleted, Toast.LENGTH_SHORT).show()
            },
        )
    }

    if (signOutDialog) {
        AlertDialog(
            onDismissRequest = { signOutDialog = false },
            containerColor = VyoraGroupedCell,
            titleContentColor = VyoraText,
            textContentColor = VyoraTextMuted,
            shape = DialogShape,
            title = { Text(stringResource(R.string.profiles_logout_title)) },
            text = { Text(stringResource(R.string.profiles_logout_desc)) },
            confirmButton = {
                TextButton(onClick = {
                    signOutDialog = false
                    PlayerManager.pause()
                    ProfileStore.logout()
                }) { Text(stringResource(R.string.profiles_logout), color = VyoraDestructive) }
            },
            dismissButton = {
                TextButton(onClick = { signOutDialog = false }) { Text(stringResource(R.string.cancel), color = VyoraText) }
            },
        )
    }
}

/** Minta password akun lain, lalu pindah ke akun itu atau menghapusnya. */
@Composable
private fun PasswordActionDialog(
    profile: Profile,
    onDismiss: () -> Unit,
    onSwitched: () -> Unit,
    onDeleted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AuthError?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    // Akun yang berkasnya sedang terbuka tidak bisa dihapus dari sini.
    val canDelete = !ProfileStore.isLoaded(profile)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = VyoraGroupedCell,
        titleContentColor = VyoraText,
        textContentColor = VyoraTextMuted,
        shape = DialogShape,
        title = { Text(profile.username) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(if (confirmDelete) R.string.profiles_delete_desc else R.string.profiles_enter_password),
                    style = MaterialTheme.typography.bodySmall,
                )
                VyoraTextField(
                    value = password, onValueChange = { password = it; error = null },
                    label = stringResource(R.string.auth_password), password = true,
                    error = error?.let { authErrorText(it) },
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = VyoraAccent)
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                if (!confirmDelete) {
                    TextButton(
                        enabled = password.isNotEmpty() && !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                val result = ProfileStore.switchTo(profile.id, password)
                                busy = false
                                if (result == null) onSwitched() else error = result
                            }
                        },
                    ) { Text(stringResource(R.string.profiles_switch), color = VyoraAccent) }
                }
                if (canDelete) {
                    TextButton(
                        enabled = !busy && (!confirmDelete || password.isNotEmpty()),
                        onClick = {
                            if (!confirmDelete) {
                                confirmDelete = true
                            } else {
                                busy = true
                                scope.launch {
                                    val result = ProfileStore.delete(profile.id, password)
                                    busy = false
                                    if (result == null) onDeleted() else error = result
                                }
                            }
                        },
                    ) { Text(stringResource(R.string.profiles_delete), color = VyoraDestructive) }
                }
                TextButton(onClick = onDismiss, enabled = !busy) {
                    Text(stringResource(R.string.cancel), color = VyoraText)
                }
            }
        },
    )
}

@Composable
private fun Initial(name: String, sizeDp: Int) {
    Box(
        Modifier.size(sizeDp.dp).clip(CircleShape).background(VyoraAccent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge,
        )
    }
}
