package com.zann.music.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.data.profile.RecoveryApi
import com.zann.music.ui.components.VyoraTextField
import kotlinx.coroutines.launch

/** Email pemulihan: dipakai kalau lupa password. Kode verifikasi dikirim ke email, harus dimasukkan dulu supaya sah. */
@Composable
fun RecoveryEmailCard() {
    val scope = rememberCoroutineScope()
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    var current by remember { mutableStateOf("") }
    var verified by remember { mutableStateOf(false) }
    var mailReady by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    suspend fun load() {
        val r = RecoveryApi.emailStatus()
        if (r.ok) {
            current = r.json?.optString("email").orEmpty()
            verified = r.json?.optBoolean("verified") == true
            mailReady = r.json?.optBoolean("mail_ready") != false
        }
    }
    LaunchedEffect(Unit) { load() }

    Column(
        Modifier.padding(horizontal = 20.dp, vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)).padding(18.dp),
    ) {
        Text("Email pemulihan", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(
            if (verified && current.isNotBlank()) "Terdaftar: $current. Kalau lupa password, kode pemulihan dikirim ke sini."
            else "Belum ada. Daftarkan email supaya akunmu bisa dipulihkan kalau lupa password.",
            color = muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp),
        )
        if (!mailReady) Text("Pengiriman email belum diaktifkan di server. Pemulihan lewat kode dari admin tetap bisa.", color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        VyoraTextField(value = email, onValueChange = { email = it; msg = null }, label = "Email (Gmail dll.)", keyboardType = KeyboardType.Email)
        Button(
            onClick = {
                if (busy) return@Button
                busy = true; msg = null
                scope.launch {
                    val r = RecoveryApi.emailSet(email)
                    busy = false
                    if (r.ok) { sent = true; msg = "Kode verifikasi dikirim ke $email. Cek juga folder Spam." }
                    else msg = when (r.error) {
                        "bad_email" -> "Format email tidak valid"
                        "too_soon" -> "Tunggu satu menit sebelum kirim ulang"
                        "mail_not_configured" -> "Pengiriman email belum diaktifkan di server"
                        "mail_failed" -> "Email gagal dikirim" + (r.json?.optString("detail").orEmpty().takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ", coba lagi")
                        "not registered" -> "Akunmu belum tersinkron ke server. Buka ulang app dengan internet aktif, lalu coba lagi."
                        "unauthorized" -> "Kunci server tidak cocok (ANALYTICS_KEY harus sama dengan INGEST_KEY)."
                        "banned" -> "Akun ini diblokir."
                        else -> "Tidak tersambung ke server"
                    }
                }
            },
            enabled = !busy && email.isNotBlank(),
        ) { Text(if (sent) "Kirim ulang kode" else "Kirim kode verifikasi") }
        if (sent) {
            Spacer(Modifier.height(8.dp))
            VyoraTextField(value = code, onValueChange = { code = it.take(6); msg = null }, label = "Kode 6 digit", keyboardType = KeyboardType.Number)
            Button(
                onClick = {
                    if (busy) return@Button
                    busy = true
                    scope.launch {
                        val r = RecoveryApi.emailVerify(code)
                        busy = false
                        if (r.ok) { msg = "Email terverifikasi."; sent = false; code = ""; email = ""; load() }
                        else msg = if (r.error == "bad_code") "Kode salah atau kedaluwarsa" else "Tidak tersambung ke server"
                    }
                },
                enabled = !busy && code.length >= 6,
            ) { Text("Verifikasi") }
        }
        msg?.let { Text(it, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}
