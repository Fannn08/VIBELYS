package com.zann.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.data.friends.FriendsApi
import com.zann.music.data.profile.FlameGrant
import com.zann.music.ui.screens.stats.FlameTier
import com.zann.music.ui.screens.stats.LivingFlame
import com.zann.music.ui.screens.stats.colors
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraGroupedCell
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted
import kotlinx.coroutines.launch

/** Tingkat api untuk API Streak: gaya dipaksa owner, atau "auto" = ikut angka. */
fun flameTierOf(g: FlameGrant): FlameTier = when (g.style) {
    "orange" -> FlameTier.ORANGE
    "blue" -> FlameTier.BLUE
    "purple" -> FlameTier.PURPLE
    "gold" -> FlameTier.GOLD
    "rainbow" -> FlameTier.RAINBOW
    else -> FlameTier.of(g.value)
}

/** Kartu API Streak dengan api hidup (animasi menyala, percikan, halo). Dipakai di profil sendiri dan profil teman. */
@Composable
fun ApiStreakCard(flame: FlameGrant, modifier: Modifier = Modifier) {
    val tier = flameTierOf(flame)
    val color = if (tier == FlameTier.RAINBOW) Color(0xFFFFC21A) else tier.colors().main
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier.clip(shape)
            .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.24f), color.copy(alpha = 0.05f))))
            .border(1.dp, color.copy(alpha = 0.55f), shape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LivingFlame(lit = true, size = 64.dp, tier = tier)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(flame.value.toString(), fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = color)
                Text("API Streak", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, bottom = 7.dp))
            }
            if (flame.label.isNotBlank()) {
                Text(flame.label.uppercase(), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            }
        }
    }
}

private val STYLE_NAMES = mapOf(
    "auto" to "Otomatis", "orange" to "Oranye", "blue" to "Biru", "purple" to "Ungu", "gold" to "Emas", "rainbow" to "Pelangi",
)

/**
 * Dialog khusus OWNER untuk menyetel API Streak akun [username]. Server memeriksa ulang bahwa pemanggil memang owner,
 * jadi dialog ini hanya kemudahan. [onSaved] menerima api baru (null = dicabut).
 */
@Composable
fun OwnerFlameDialog(username: String, current: FlameGrant?, onDismiss: () -> Unit, onSaved: (FlameGrant?) -> Unit) {
    val scope = rememberCoroutineScope()
    var value by remember { mutableStateOf(current?.value?.toString().orEmpty()) }
    var style by remember { mutableStateOf(current?.style ?: FlameGrant.STYLE_AUTO) }
    var label by remember { mutableStateOf(current?.label.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun send(clear: Boolean) {
        val n = value.toIntOrNull()
        if (!clear && n == null) { error = "Isi angka 0 sampai 99999"; return }
        scope.launch {
            busy = true; error = null
            val r = FriendsApi.ownerSetFlame(username, value = n, style = style, label = label.trim(), clear = clear)
            busy = false
            if (r == null) {
                error = "Gagal. Pastikan kamu owner dan sedang online."
            } else {
                onSaved(r.takeIf { it.value > 0 })
                onDismiss()
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = VyoraGroupedCell,
        titleContentColor = VyoraText,
        textContentColor = VyoraTextMuted,
        shape = RoundedCornerShape(26.dp),
        title = { Text("API Streak untuk @$username") },
        text = {
            Column {
                OutlinedTextField(
                    value = value, onValueChange = { value = it.filter(Char::isDigit).take(5) },
                    label = { Text("Nilai (0 = padam)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = label, onValueChange = { label = it.take(16) },
                    label = { Text("Label lencana (opsional)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text("Warna api", color = VyoraText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlameGrant.STYLES.forEach { key ->
                        val on = key == style
                        Text(
                            STYLE_NAMES[key] ?: key,
                            color = if (on) VyoraAccent else VyoraText, fontSize = 13.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .background(if (on) VyoraAccent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f))
                                .border(1.dp, if (on) VyoraAccent else Color.Transparent, RoundedCornerShape(50))
                                .clickable(enabled = !busy) { style = key }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)) }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = { send(clear = false) }) { Text(if (busy) "Menyimpan…" else "Simpan", color = VyoraAccent) } },
        dismissButton = {
            Row {
                if (current != null) TextButton(enabled = !busy, onClick = { send(clear = true) }) { Text("Cabut", color = MaterialTheme.colorScheme.error) }
                TextButton(enabled = !busy, onClick = onDismiss) { Text("Batal", color = VyoraText) }
            }
        },
    )
}
