package com.zann.music.ui.screens.room

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zann.music.data.room.LiveRoom
import com.zann.music.data.room.RoomError
import com.zann.music.data.room.RoomRules
import com.zann.music.ui.components.VyoraTextField
import com.zann.music.ui.screens.settings.IosSwitch
import com.zann.music.ui.theme.VyoraDestructive

/**
 * Dialog "Buat Room": nama bebas + satu toggle.
 *  - Toggle mati  -> Public (Tanpa Password)
 *  - Toggle nyala -> Private (Gunakan Password), kolom password muncul
 *
 * [onCreated] dipanggil sekali dengan room yang baru dibuat; pembuatnya otomatis menjadi Host.
 */
@Composable
fun CreateRoomDialog(
    onDismiss: () -> Unit,
    onCreated: (LiveRoom) -> Unit,
    vm: CreateRoomViewModel = viewModel(key = "create-room"),
) {
    val s by vm.state.collectAsState()

    LaunchedEffect(s.created) {
        s.created?.let {
            vm.createdHandled()
            onCreated(it)
        }
    }
    DisposableEffect(Unit) { onDispose { vm.reset() } }

    AlertDialog(
        onDismissRequest = { if (!s.submitting) onDismiss() },
        title = { Text("Buat Room", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                VyoraTextField(
                    value = s.name,
                    onValueChange = vm::onName,
                    label = "Nama room",
                    placeholder = "mis. Santai malam minggu",
                    error = s.nameError?.let { "Nama room tidak boleh kosong" },
                    modifier = Modifier.fillMaxWidth(),
                )

                PrivacyRow(isPrivate = s.isPrivate, enabled = !s.submitting, onChange = vm::onPrivate)

                AnimatedVisibility(visible = s.isPrivate) {
                    VyoraTextField(
                        value = s.password,
                        onValueChange = vm::onPassword,
                        label = "Password room",
                        password = true,
                        error = s.passwordError?.let { "Minimal ${RoomRules.PASSWORD_MIN} karakter" },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                s.serverError?.let {
                    Text(errorText(it), color = VyoraDestructive, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = vm::submit, enabled = !s.submitting) {
                if (s.submitting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Buat Room", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !s.submitting) { Text("Batal") }
        },
    )
}

@Composable
private fun PrivacyRow(isPrivate: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Gunakan Password", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (isPrivate) "Private: hanya yang tahu password bisa masuk"
                else "Public: tanpa password, siapa saja bisa masuk",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
        Spacer(Modifier.width(12.dp))
        IosSwitch(checked = isPrivate, onCheckedChange = if (enabled) onChange else null)
    }
}

private fun errorText(e: RoomError): String = when (e) {
    RoomError.NETWORK -> "Tidak bisa tersambung ke server"
    RoomError.INVALID_NAME -> "Nama room tidak valid"
    RoomError.INVALID_PASSWORD -> "Password tidak valid (minimal ${RoomRules.PASSWORD_MIN} karakter)"
    RoomError.RATE_LIMITED -> "Terlalu cepat, coba lagi sebentar"
    RoomError.ROOM_LIMIT -> "Kamu sudah mencapai batas room aktif"
    else -> "Gagal membuat room, coba lagi"
}
