// OnlineAccountScreen.kt
//
// Daftar, masuk, dan keluar akun online VIBELYS (lihat online/OnlineAccount.kt).
// Sesi Firebase tersimpan di data aplikasi, jadi tiap profil lokal punya login online sendiri.

package com.zann.zlys.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.zann.zlys.LocalPlayerAwareWindowInsets
import com.zann.zlys.online.OnlineAccount
import com.zann.zlys.online.OnlineProfile
import com.zann.zlys.online.OnlineResult
import com.zann.zlys.ui.component.OnlineNameRow
import com.zann.zlys.utils.CrashHandler
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

const val OnlineAccountRoute = "online_account"

@Composable
fun OnlineAccountScreen(navController: NavController) {
    val scope = rememberCoroutineScope()
    val available = remember { OnlineAccount.isAvailable }
    var uid by remember { mutableStateOf(OnlineAccount.currentUid) }
    var profile by remember { mutableStateOf<OnlineProfile?>(null) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var registerMode by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // catatan force close terakhir; profil tidak dimuat dulu selama catatan ini masih tampil
    val context = LocalContext.current
    val database = com.zann.zlys.LocalDatabase.current
    val clipboard = LocalClipboardManager.current
    val crashFile = remember { File(context.filesDir, CrashHandler.LAST_CRASH_FILE) }
    var crash by remember { mutableStateOf(runCatching { crashFile.readText() }.getOrNull()) }

    LaunchedEffect(uid, crash) {
        if (crash != null) return@LaunchedEffect
        val id = uid ?: return@LaunchedEffect
        OnlineAccount.observeProfile(id).collect { profile = it }
    }

    fun submit(action: suspend (String, String) -> OnlineResult<OnlineProfile>) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            // pendaftaran tidak boleh terpotong di tengah kalau layar ditutup
            when (val result = withContext(NonCancellable) { action(username, password) }) {
                is OnlineResult.Ok -> {
                    profile = result.value
                    uid = result.value.uid
                    password = ""
                    // akun berbeda dari yang datanya ada di HP ini: reset lokal lalu mulai ulang
                    com.zann.zlys.online.AccountSwitch.onLogin(context, database, result.value.uid)
                }
                is OnlineResult.Err -> error = result.message
            }
            busy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = { navController.navigateUp() }) { Text("Kembali") }
        Text("Akun online", style = MaterialTheme.typography.headlineMedium, color = Color.White)

        when {
            crash != null -> {
                val log = crash.orEmpty()
                Button(onClick = { clipboard.setText(AnnotatedString(log)) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Salin catatan error")
                }
                TextButton(
                    onClick = {
                        crashFile.delete()
                        crash = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Hapus catatan dan lanjut") }
                Text(log.take(4000), style = MaterialTheme.typography.bodySmall, color = Color.White)
            }
            !available -> Text("Build ini tidak menyertakan Firebase.", color = Color.White)
            uid != null -> {
                val current = profile
                if (current != null) {
                    OnlineNameRow(
                        name = current.username,
                        profile = current,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    Text("Memuat profil...", style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
                Button(
                    onClick = { navController.navigate(OnlineChatRoute) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Teman dan chat") }
                com.zann.zlys.ui.component.ChatNotifPicker()
                if (OnlineAccount.isOwner(current)) {
                    OnlineOwnerPanel()
                }
                OutlinedButton(
                    onClick = {
                        OnlineAccount.logout()
                        uid = null
                        profile = null
                        scope.launch { com.zann.zlys.online.AccountSwitch.onLogout(context, database) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Keluar") }
            }
            else -> {
                Text(
                    if (registerMode) "Buat akun baru" else "Masuk ke akunmu",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it
                        error = null
                    },
                    label = { Text("Username") },
                    supportingText = { Text("3-20 karakter: huruf, angka, titik, atau garis bawah") },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    label = { Text("Password") },
                    supportingText = { Text(if (registerMode) "Minimal 6 karakter" else "") },
                    singleLine = true,
                    enabled = !busy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    onClick = {
                        submit { u, p -> if (registerMode) OnlineAccount.register(u, p) else OnlineAccount.login(u, p) }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "Tunggu..." else if (registerMode) "Daftar" else "Masuk") }
                TextButton(
                    onClick = {
                        registerMode = !registerMode
                        error = null
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (registerMode) "Sudah punya akun? Masuk" else "Daftar akun baru") }
            }
        }
    }
}
