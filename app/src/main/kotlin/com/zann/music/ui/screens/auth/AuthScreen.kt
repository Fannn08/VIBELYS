package com.zann.music.ui.screens.auth

import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zann.music.R
import com.zann.music.core.AppRestart
import com.zann.music.data.profile.AuthError
import com.zann.music.data.profile.ProfileStore
import com.zann.music.ui.components.VyoraTextField
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraGroupedBackground
import com.zann.music.ui.theme.VyoraGroupedCell
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.launch

/** Aplikasi baru terbuka setelah seseorang masuk; selama belum, layar masuk/daftar tampil. */
@Composable
fun ProfileGate(content: @Composable () -> Unit) {
    val activeId by ProfileStore.activeId.collectAsState()
    val ban by com.zann.music.data.profile.AccountSync.ban.collectAsState()
    when {
        activeId == null -> AuthScreen()
        ban != null -> BannedScreen(ban!!.reason)
        else -> content()
    }
}

/** Akun diblokir admin: pemutar dan isi app tidak tampil sampai blokir dibuka. */
@Composable
private fun BannedScreen(reason: String) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(VyoraGroupedBackground).systemBarsPadding().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.banned_title), color = VyoraText, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.banned_text), color = VyoraTextMuted, textAlign = TextAlign.Center)
        if (reason.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.banned_reason, reason), color = VyoraText, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                if (checking) return@Button
                checking = true
                scope.launch {
                    com.zann.music.data.profile.AccountSync.sync(force = true)
                    checking = false
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = VyoraAccent),
        ) { Text(stringResource(if (checking) R.string.banned_checking else R.string.banned_retry)) }
    }
}

@Composable
fun authErrorText(error: AuthError): String = stringResource(
    when (error) {
        AuthError.USERNAME_INVALID -> R.string.auth_err_username_invalid
        AuthError.USERNAME_TAKEN -> R.string.auth_err_username_taken
        AuthError.PASSWORD_SHORT -> R.string.auth_err_password_short
        AuthError.PASSWORD_MISMATCH -> R.string.auth_err_password_mismatch
        AuthError.WRONG_CREDENTIALS -> R.string.auth_err_wrong
        AuthError.TOO_MANY_ATTEMPTS -> R.string.auth_err_locked
        AuthError.NOT_FOUND -> R.string.auth_err_not_found
        AuthError.SERVER_UNREACHABLE -> R.string.auth_err_offline
    },
)

@Composable
fun AuthScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profiles by ProfileStore.profiles.collectAsState()
    var register by remember { mutableStateOf(ProfileStore.startInRegister) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<AuthError?>(null) }
    var busy by remember { mutableStateOf(false) }
    var forgot by remember { mutableStateOf(false) }

    // Tombol kembali saat "Tambah akun": kembali ke akun sebelumnya tanpa login ulang.
    androidx.activity.compose.BackHandler(enabled = ProfileStore.canCancelAddAccount()) {
        if (ProfileStore.cancelAddAccount() && ProfileStore.needsRestart()) AppRestart.restart(context)
    }

    val canSubmit = !busy && username.isNotBlank() && password.isNotEmpty() && (!register || confirm.isNotEmpty())

    fun submit() {
        if (!canSubmit) return
        busy = true
        error = null
        scope.launch {
            val result = if (register) ProfileStore.register(username, password, confirm) else ProfileStore.login(username, password)
            if (result != null) {
                error = result
                busy = false
            } else if (ProfileStore.needsRestart()) {
                // Akun ini memakai berkas data lain: mulai ulang proses supaya database-nya yang dibuka.
                AppRestart.restart(context)
            }
            // Bila tidak perlu mulai ulang, ProfileGate langsung menampilkan aplikasi.
        }
    }

    if (forgot) {
        ForgotPasswordScreen(initialUsername = username, onBack = { forgot = false })
        return
    }

    Box(Modifier.fillMaxSize().background(VyoraGroupedBackground)) {
        // Wallpaper + blur tipis (aktif di Android 12+, aman di versi lama) + gradasi gelap agar form terbaca.
        Image(painter = painterResource(R.drawable.login_bg), contentDescription = null, modifier = Modifier.fillMaxSize().blur(3.dp), contentScale = ContentScale.Crop)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.60f), Color.Black.copy(alpha = 0.72f))),
            ),
        )
        Column(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.splash_icon), contentDescription = null,
                modifier = Modifier.size(104.dp),
            )
            Text(
                stringResource(R.string.app_name),
                color = VyoraText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(if (register) R.string.auth_title_register else R.string.auth_title_login),
                color = VyoraTextMuted, style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(24.dp))

            // Kartu kaca: latar putih transparan tipis + garis tepi, di atas wallpaper yang sudah digelapkan.
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)), RoundedCornerShape(24.dp))
                    .padding(16.dp),
            ) {
                run {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModeTab(stringResource(R.string.auth_login_button), !register, Modifier.weight(1f)) { register = false; error = null }
                        ModeTab(stringResource(R.string.auth_register_button), register, Modifier.weight(1f)) { register = true; error = null }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                VyoraTextField(
                    value = username, onValueChange = { username = it; error = null },
                    label = stringResource(R.string.auth_username),
                    error = error?.takeIf { it == AuthError.USERNAME_INVALID || it == AuthError.USERNAME_TAKEN }?.let { authErrorText(it) },
                )
                Spacer(Modifier.height(4.dp))
                VyoraTextField(
                    value = password, onValueChange = { password = it; error = null },
                    label = stringResource(R.string.auth_password), password = true,
                    error = error?.takeIf { it == AuthError.PASSWORD_SHORT }?.let { authErrorText(it) },
                )
                if (register) {
                    Spacer(Modifier.height(4.dp))
                    VyoraTextField(
                        value = confirm, onValueChange = { confirm = it; error = null },
                        label = stringResource(R.string.auth_confirm), password = true,
                        error = error?.takeIf { it == AuthError.PASSWORD_MISMATCH }?.let { authErrorText(it) },
                    )
                }
                error?.takeIf { it == AuthError.WRONG_CREDENTIALS || it == AuthError.TOO_MANY_ATTEMPTS || it == AuthError.NOT_FOUND || it == AuthError.SERVER_UNREACHABLE }?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(authErrorText(it), color = VyoraDestructive, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { submit() },
                enabled = canSubmit,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VyoraAccent, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text(
                        stringResource(if (register) R.string.auth_register_button else R.string.auth_login_button),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            run {
                TextButton(onClick = { register = !register; error = null }) {
                    Text(
                        stringResource(if (register) R.string.auth_switch_to_login else R.string.auth_switch_to_register),
                        color = VyoraAccent,
                    )
                }
            }

            if (!register) {
                TextButton(onClick = { forgot = true }) { Text("Lupa password?", color = VyoraTextMuted) }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                stringResource(R.string.auth_note_local),
                color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
            if (profiles.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(if (register) R.string.auth_note_first else R.string.auth_note_relogin),
                    color = VyoraTextMuted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ModeTab(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) VyoraAccent else VyoraGroupedCell)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Color.White else VyoraText,
            fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium,
        )
    }
}
