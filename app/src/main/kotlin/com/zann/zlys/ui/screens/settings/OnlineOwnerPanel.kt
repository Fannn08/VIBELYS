// OnlineOwnerPanel.kt
//
// Panel khusus Owner (username ZANN): cari username lain, lalu beri atau cabut centang (warna bebas) dan tag.
// Yang menentukan boleh atau tidaknya tetap firestore.rules; kalau yang menekan bukan Owner, server menolak.

package com.zann.zlys.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.zlys.online.OnlineAccount
import com.zann.zlys.online.OnlineProfile
import com.zann.zlys.online.OnlineResult
import com.zann.zlys.ui.component.OnlineBadgeBlue
import com.zann.zlys.ui.component.OnlineBadgePalette
import com.zann.zlys.ui.component.OnlineNameRow
import kotlinx.coroutines.launch

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun OnlineOwnerPanel() {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<OnlineProfile?>(null) }
    var verified by remember { mutableStateOf(false) }
    var color by remember { mutableStateOf(OnlineBadgeBlue) }
    var tag by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun load(p: OnlineProfile) {
        target = p
        verified = p.verified
        color = p.badgeColor?.let { Color(it) } ?: OnlineBadgeBlue
        tag = p.badgeTag.orEmpty()
    }

    fun save(v: Boolean, c: Color, t: String, done: String) {
        val t0 = target ?: return
        if (busy) return
        busy = true
        message = null
        scope.launch {
            val result = OnlineAccount.ownerSetBadge(
                targetUid = t0.uid,
                verified = v,
                badgeColor = if (v) c.toArgb() else null,
                badgeTag = t.trim().take(20).ifEmpty { null },
            )
            when (result) {
                is OnlineResult.Ok -> {
                    message = done
                    OnlineAccount.fetchProfile(t0.uid)?.let { load(it) }
                }
                is OnlineResult.Err -> message = result.message
            }
            busy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Panel Owner", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(
            "Beri atau cabut centang dan tag untuk username lain.",
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Username target") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                if (busy) return@Button
                busy = true
                message = null
                scope.launch {
                    val found = OnlineAccount.findByUsername(query)
                    if (found == null) {
                        target = null
                        message = "Username tidak ditemukan."
                    } else {
                        load(found)
                    }
                    busy = false
                }
            },
            enabled = !busy && query.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Cari") }

        val current = target
        if (current != null) {
            OnlineNameRow(name = current.username, profile = current, fontSize = 18.sp)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Centang verifikasi", color = Color.White)
                Switch(checked = verified, onCheckedChange = { verified = it })
            }

            Text("Warna centang", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OnlineBadgePalette.forEach { (_, c) ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(if (c == color) 3.dp else 0.dp, Color.White, CircleShape)
                            .clickable { color = c },
                    )
                }
            }

            OutlinedTextField(
                value = tag,
                onValueChange = { tag = it.take(20) },
                label = { Text("Tag (kosongkan kalau tidak ada)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("OWNER", "DEVELOPER").forEach { preset ->
                    OutlinedButton(onClick = { tag = preset }) { Text(preset) }
                }
            }

            // aura profil yang diberikan ke akun ini
            Text("Aura & animasi (yang dipilih boleh dipakai pengguna ini)", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            var granted by remember(current.uid) { mutableStateOf(current.fxGranted.toSet()) }
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                com.zann.zlys.ui.fx.ProfileFx.entries.filter { it != com.zann.zlys.ui.fx.ProfileFx.NONE }.forEach { fx ->
                    val on = fx.key in granted
                    Text(
                        fx.label,
                        color = if (on) Color.Black else Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (on) Color.White else Color.White.copy(alpha = 0.1f))
                            .clickable { granted = if (on) granted - fx.key else granted + fx.key }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    if (busy) return@OutlinedButton
                    busy = true
                    scope.launch {
                        message = when (val r = OnlineAccount.ownerSetFx(current.uid, granted.toList())) {
                            is OnlineResult.Ok -> "Aura tersimpan."
                            is OnlineResult.Err -> r.message
                        }
                        busy = false
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Simpan aura") }

            // badge 2D estetik (20 pilihan) yang tampil di profil pengguna ini
            Text("Badge 2D (yang dipilih tampil di profil pengguna ini)", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            var badgeSet by remember(current.uid) { mutableStateOf(current.badges.toSet()) }
            com.zann.zlys.ui.component.BadgeGrantPicker(badgeSet) { badgeSet = it }
            OutlinedButton(
                onClick = {
                    if (busy) return@OutlinedButton
                    busy = true
                    scope.launch {
                        message = when (val r = OnlineAccount.ownerSetBadges(current.uid, badgeSet.toList())) {
                            is OnlineResult.Ok -> "Badge tersimpan."
                            is OnlineResult.Err -> r.message
                        }
                        busy = false
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Simpan badge") }

            Button(
                onClick = { save(verified, color, tag, "Tersimpan.") },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (busy) "Tunggu..." else "Simpan") }
            OutlinedButton(
                onClick = { save(false, OnlineBadgeBlue, "", "Centang dan tag dicabut.") },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Cabut centang dan tag") }
        }

        message?.let { Text(it, color = Color.White) }
    }
}
