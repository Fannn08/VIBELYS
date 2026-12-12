package com.zann.music.feature.vsocial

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.music.data.profile.FlameGrant
import com.zann.music.feature.you.FlameTier
import com.zann.music.feature.you.FlameTiers
import com.zann.music.feature.you.Flames
import com.zann.music.feature.you.SpecFlame
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.launch

/**
 * API Streak pemberian owner (dari 2.1.19). 3.0.0 punya sepuluh tingkat api; gaya pilihan owner dipetakan ke tingkat
 * yang warnanya paling dekat dengan api lama: oranye = Menyala, biru = Api Biru, ungu = Plasma, emas = Legenda,
 * pelangi = Abadi (api berwarna-warni). "auto" mengikuti angkanya.
 */
internal fun flameTierOf(g: FlameGrant): FlameTier {
    val level = when (g.style) {
        "orange" -> 2
        "blue" -> 6
        "purple" -> 7
        "gold" -> 8
        "rainbow" -> 9
        else -> Flames.levelOf(g.value).coerceAtLeast(1)
    }
    return FlameTiers[level.coerceIn(0, FlameTiers.lastIndex)]
}

/** Kartu API Streak dengan api hidup. Dipakai di profil sendiri dan profil orang lain. */
@Composable
internal fun VsApiStreakCard(flame: FlameGrant, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val tier = flameTierOf(flame)
    val color = tier.accent
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier.clip(shape)
            .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.24f), color.copy(alpha = 0.05f))))
            .border(1.dp, color.copy(alpha = 0.55f), shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SpecFlame(tier, true, Modifier.size(60.dp, 72.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(flame.value.toString(), fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = color)
                Text(stringResource(R.string.vsx_api_streak), color = p.muted, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, bottom = 7.dp))
            }
            if (flame.label.isNotBlank()) {
                Text(flame.label.uppercase(), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            }
        }
    }
}

/**
 * Dialog khusus OWNER untuk menyetel API Streak akun [username]. Server memeriksa ulang bahwa pemanggil memang owner,
 * jadi dialog ini hanya kemudahan. [onSaved] dipanggil setelah berhasil (api dicabut atau diganti).
 */
@Composable
internal fun VsOwnerFlameDialog(username: String, current: FlameGrant?, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val tasks = rememberCoroutineScope()
    var value by remember { mutableStateOf(current?.value?.toString().orEmpty()) }
    var style by remember { mutableStateOf(current?.style ?: FlameGrant.STYLE_AUTO) }
    var label by remember { mutableStateOf(current?.label.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val badNumber = stringResource(R.string.vsx_flame_err_number)
    val failed = stringResource(R.string.vsx_flame_err_fail)

    fun send(clear: Boolean) {
        val n = value.toIntOrNull()
        if (!clear && n == null) { error = badNumber; return }
        tasks.launch {
            busy = true; error = null
            val r = VsApi.ownerSetFlame(context, username, n, style, label.trim(), clear)
            busy = false
            if (r == null) error = failed else { onSaved(); onDismiss() }
        }
    }

    val styleNames = mapOf(
        "auto" to stringResource(R.string.vsx_flame_auto), "orange" to stringResource(R.string.vsx_flame_orange),
        "blue" to stringResource(R.string.vsx_flame_blue), "purple" to stringResource(R.string.vsx_flame_purple),
        "gold" to stringResource(R.string.vsx_flame_gold), "rainbow" to stringResource(R.string.vsx_flame_rainbow),
    )

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = p.surfaceHigh,
        titleContentColor = p.text,
        textContentColor = p.muted,
        shape = RoundedCornerShape(26.dp),
        title = { Text(stringResource(R.string.vsx_flame_title, username)) },
        text = {
            Column {
                OutlinedTextField(
                    value = value, onValueChange = { value = it.filter(Char::isDigit).take(5) },
                    label = { Text(stringResource(R.string.vsx_flame_value)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = label, onValueChange = { label = it.take(16) },
                    label = { Text(stringResource(R.string.vsx_flame_label)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.vsx_flame_color), color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlameGrant.STYLES.forEach { key ->
                        val on = key == style
                        Text(
                            styleNames[key] ?: key,
                            color = if (on) p.accent else p.text, fontSize = 13.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .background(if (on) p.accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f))
                                .border(1.dp, if (on) p.accent else Color.Transparent, RoundedCornerShape(50))
                                .clickable(enabled = !busy) { style = key }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
                error?.let { Text(it, color = Color(0xFFFF5A5F), fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = { send(clear = false) }) {
                Text(stringResource(if (busy) R.string.vsx_flame_saving else R.string.vsx_flame_save), color = p.accent)
            }
        },
        dismissButton = {
            Row {
                if (current != null) TextButton(enabled = !busy, onClick = { send(clear = true) }) { Text(stringResource(R.string.vsx_flame_revoke), color = Color(0xFFFF5A5F)) }
                TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.vsx_cancel), color = p.text) }
            }
        },
    )
}
