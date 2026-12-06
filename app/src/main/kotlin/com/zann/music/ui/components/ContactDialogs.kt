package com.zann.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.data.contacts.ContactNames
import com.zann.music.data.contacts.rememberContactName
import com.zann.music.data.friends.FriendUser
import com.zann.music.data.notify.DeepLink
import com.zann.music.data.notify.InAppAlerts
import com.zann.music.ui.screens.friends.UserAvatar
import kotlinx.coroutines.delay

/**
 * Popup saat foto profil / nama pengguna di room chat diketuk: dua pilihan, seperti WhatsApp.
 * [onViewProfile] membuka halaman profil lengkap, [onViewPhoto] membuka penampil foto layar penuh.
 */
@Composable
fun ProfileActionDialog(
    user: FriendUser,
    onDismiss: () -> Unit,
    onViewProfile: () -> Unit,
    onViewPhoto: () -> Unit,
) {
    val shown = rememberContactName(user.username)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(user.username, user.av, 48.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(shown, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                    if (!shown.equals(user.username, ignoreCase = false)) {
                        Text("@${user.username}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                }
            }
        },
        text = {
            Column {
                ActionRow("Lihat Profil") { onDismiss(); onViewProfile() }
                ActionRow("Lihat Foto Profil") { onDismiss(); onViewPhoto() }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 14.dp),
    )
}

/**
 * Ganti nama kontak. Hanya tersimpan di HP ini ([ContactNames]); nama asli akun di server tidak berubah
 * dan tidak ada orang lain yang melihat nama ini.
 */
@Composable
fun RenameContactDialog(username: String, onDismiss: () -> Unit) {
    val current = ContactNames.nickname(username).orEmpty()
    var text by remember(username) { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ganti nama kontak") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Nama ini hanya terlihat olehmu di HP ini. Nama asli @$username tidak berubah.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
                VyoraTextField(
                    value = text, onValueChange = { text = it.take(ContactNames.MAX_LEN) },
                    label = "Nama kontak", placeholder = username,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { ContactNames.set(username, text); onDismiss() }) { Text("Simpan") }
        },
        dismissButton = {
            Row {
                if (current.isNotEmpty()) TextButton(onClick = { ContactNames.set(username, null); onDismiss() }) { Text("Kembalikan") }
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        },
    )
}

/**
 * Banner notifikasi di dalam aplikasi (saat app terbuka): muncul di atas, hilang sendiri setelah 4 detik, dan kalau diketuk
 * membuka tujuannya lewat [DeepLink] (room chat / halaman Teman). Taruh di dalam Box akar aplikasi.
 */
@Composable
fun InAppAlertHost(modifier: Modifier = Modifier) {
    val alert by InAppAlerts.current.collectAsState()
    // Simpan alert terakhir supaya teksnya tidak kosong selama animasi keluar.
    var last by remember { mutableStateOf(alert) }
    if (alert != null) last = alert
    LaunchedEffect(alert?.id) {
        val id = alert?.id ?: return@LaunchedEffect
        delay(4_000)
        InAppAlerts.dismiss(id)
    }
    Box(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        AnimatedVisibility(
            visible = alert != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
        ) {
            last?.let { a ->
                Row(
                    Modifier.fillMaxWidth()
                        .shadow(8.dp, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { DeepLink.post(a.target); InAppAlerts.dismiss(a.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (a.avatarUser.isNotBlank()) {
                        UserAvatar(a.avatarUser, 1L, 40.dp)
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(a.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                        Text(a.body, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                    }
                }
            }
        }
    }
}
