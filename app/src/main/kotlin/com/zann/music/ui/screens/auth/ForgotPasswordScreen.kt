package com.zann.music.ui.screens.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zann.music.R
import com.zann.music.core.AppRestart
import com.zann.music.data.profile.ProfileStore
import com.zann.music.data.profile.RecoveryApi
import com.zann.music.ui.components.VyoraTextField
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraDestructive
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.launch

/**
 * Lupa password. Langkah 1: username, lalu kirim kode ke email pemulihan (atau langsung "sudah punya kode" dari admin).
 * Langkah 2: kode + password baru. Kode dicek server; kalau benar, password lokal diganti dan langsung masuk.
 */
@Composable
fun ForgotPasswordScreen(initialUsername: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) }
    var username by remember { mutableStateOf(initialUsername) }
    var code by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun sendCode() {
        if (busy || !ProfileStore.validUsername(username)) { error = "Username tidak valid (3-20 karakter)"; return }
        busy = true; error = null; info = null
        scope.launch {
            val r = RecoveryApi.request(username)
            busy = false
            if (r.error == "offline") { error = "Tidak tersambung ke server. Cek internet."; return@launch }
            if (r.error == "mail_failed" || r.error == "mail_not_configured") {
                error = "Kode belum bisa dikirim ke email pemulihan. Coba lagi beberapa menit lagi, atau minta kode ke admin VIBELYS."
                return@launch
            }
            info = "Kalau akun ini punya email pemulihan, kode 6 digit sudah dikirim (berlaku 15 menit). Cek juga folder Spam."
            step = 1
        }
    }

    fun submit() {
        if (busy) return
        if (!ProfileStore.validUsername(username)) { error = "Username tidak valid (3-20 karakter)"; return }
        if (code.isBlank()) { error = "Isi kodenya dulu"; return }
        if (pass.length < ProfileStore.PASSWORD_MIN) { error = "Password minimal 6 karakter"; return }
        if (pass != confirm) { error = "Password tidak sama"; return }
        busy = true; error = null
        scope.launch {
            val secret = ProfileStore.syncSecret(username, pass)
            val r = RecoveryApi.confirm(username, code, secret)
            if (!r.ok) {
                busy = false
                error = when (r.error) {
                    "bad_code" -> "Kode salah, sudah kedaluwarsa, atau terlalu banyak percobaan. Minta kode baru."
                    else -> "Tidak tersambung ke server. Cek internet."
                }
                return@launch
            }
            val err = ProfileStore.resetPassword(username, pass)
            if (err != null) { busy = false; error = "Gagal memasang password baru"; return@launch }
            if (ProfileStore.needsRestart()) AppRestart.restart(context)
            // Kalau tidak perlu mulai ulang, ProfileGate langsung membuka aplikasi.
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Image(painter = painterResource(R.drawable.login_bg), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
        Column(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Lupa password", color = VyoraText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                if (step == 0) "Masukkan username akunmu. Kode pemulihan dikirim ke email yang terdaftar di akun. Tidak punya email terdaftar? Minta kode ke admin, lalu pilih \"Saya sudah punya kode\"."
                else "Masukkan kode, lalu buat password baru.",
                color = VyoraTextMuted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))

            VyoraTextField(value = username, onValueChange = { username = it; error = null }, label = "Username")
            if (step == 1) {
                Spacer(Modifier.height(4.dp))
                VyoraTextField(value = code, onValueChange = { code = it.take(12); error = null }, label = "Kode (dari email atau admin)")
                Spacer(Modifier.height(4.dp))
                VyoraTextField(value = pass, onValueChange = { pass = it; error = null }, label = "Password baru", password = true)
                Spacer(Modifier.height(4.dp))
                VyoraTextField(value = confirm, onValueChange = { confirm = it; error = null }, label = "Ulangi password baru", password = true)
            }
            info?.let { Spacer(Modifier.height(8.dp)); Text(it, color = VyoraText, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center) }
            error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = VyoraDestructive, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center) }

            Spacer(Modifier.height(16.dp))
            if (step == 0) {
                Button(
                    onClick = { sendCode() }, enabled = !busy && username.isNotBlank(), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VyoraAccent, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (busy) "Mengirim…" else "Kirim kode ke email", fontWeight = FontWeight.SemiBold) }
                TextButton(onClick = { error = null; info = null; step = 1 }) { Text("Saya sudah punya kode", color = VyoraAccent) }
            } else {
                Button(
                    onClick = { submit() }, enabled = !busy, shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VyoraAccent, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (busy) "Memproses…" else "Ubah password dan masuk", fontWeight = FontWeight.SemiBold) }
                TextButton(onClick = { sendCode() }, enabled = !busy) { Text("Kirim ulang kode", color = VyoraAccent) }
            }
            TextButton(onClick = onBack) { Text("Kembali ke Masuk", color = VyoraTextMuted) }
        }
    }
}
