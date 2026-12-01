package com.zann.music.ui.components

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.zann.music.R
import com.zann.music.data.update.ReleaseApi
import com.zann.music.data.update.UpdateError
import com.zann.music.data.update.UpdateManager
import com.zann.music.data.update.UpdateState
import com.zann.music.data.update.release
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraGroupedCell
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted

@Composable
fun UpdateDialogHost() {
    val visible by UpdateManager.prompt.collectAsState()
    val state by UpdateManager.state.collectAsState()
    val release = state.release
    if (!visible || release == null) return
    val context = LocalContext.current
    val size = if (release.apkSize > 0) Formatter.formatShortFileSize(context, release.apkSize) else null
    val downloading = state is UpdateState.Downloading

    AlertDialog(
        onDismissRequest = { if (downloading) UpdateManager.hidePrompt() else UpdateManager.dismiss(context) },
        properties = DialogProperties(dismissOnClickOutside = !downloading),
        containerColor = VyoraGroupedCell,
        titleContentColor = VyoraText,
        textContentColor = VyoraTextMuted,
        shape = RoundedCornerShape(26.dp),
        title = { Text(stringResource(R.string.update_available_title)) },
        text = {
            Column {
                Text(
                    if (size != null) stringResource(R.string.update_available_size, release.version.toString(), size)
                    else stringResource(R.string.update_available_body, release.version.toString()),
                    color = VyoraText,
                    style = MaterialTheme.typography.bodyMedium,
                )
                val whatsNew = remember(release.notes) { parseWhatsNew(release.notes) }
                if (whatsNew.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(listOf(VyoraAccent.copy(alpha = 0.20f), Color.White.copy(alpha = 0.04f))))
                            .border(1.dp, VyoraAccent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                            .padding(14.dp),
                    ) {
                        Text("✨ Yang baru di v${release.version}", color = VyoraText, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            whatsNew.forEach { line ->
                                if (line.startsWith("• ")) {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Box(Modifier.padding(top = 6.dp).size(6.dp).clip(CircleShape).background(VyoraAccent))
                                        Spacer(Modifier.width(9.dp))
                                        Text(line.removePrefix("• "), color = VyoraText, style = MaterialTheme.typography.bodySmall)
                                    }
                                } else {
                                    Text(line, color = VyoraAccent, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                                }
                            }
                        }
                    }
                } else if (release.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                        Text(release.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
                when (val s = state) {
                    is UpdateState.Downloading -> {
                        Spacer(Modifier.height(14.dp))
                        if (s.progress < 0f) {
                            LinearProgressIndicator(Modifier.fillMaxWidth(), color = VyoraAccent)
                        } else {
                            LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth(), color = VyoraAccent)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (s.progress < 0f) stringResource(R.string.update_downloading)
                            else stringResource(R.string.update_downloading_percent, (s.progress * 100).toInt()),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    is UpdateState.Failed -> {
                        Spacer(Modifier.height(12.dp))
                        Text(errorText(s.reason), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    else -> Unit
                }
            }
        },
        confirmButton = {
            when (val s = state) {
                is UpdateState.Downloading -> TextButton(onClick = { UpdateManager.cancelDownload() }) {
                    Text(stringResource(R.string.cancel), color = VyoraText)
                }
                is UpdateState.ReadyToInstall -> TextButton(onClick = { UpdateManager.install(context) }) {
                    Text(stringResource(R.string.update_install), color = VyoraAccent)
                }
                is UpdateState.Failed -> if (s.reason == UpdateError.SIGNATURE) {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl.ifBlank { ReleaseApi.RELEASES_PAGE }))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        UpdateManager.hidePrompt()
                    }) { Text(stringResource(R.string.update_open_releases), color = VyoraAccent) }
                } else {
                    TextButton(onClick = { UpdateManager.download(context) }) {
                        Text(stringResource(R.string.update_retry), color = VyoraAccent)
                    }
                }
                else -> TextButton(onClick = { UpdateManager.download(context) }) {
                    Text(stringResource(R.string.update_now), color = VyoraAccent)
                }
            }
        },
        dismissButton = {
            if (downloading) {
                TextButton(onClick = { UpdateManager.hidePrompt() }) {
                    Text(stringResource(R.string.update_background), color = VyoraTextMuted)
                }
            } else {
                TextButton(onClick = { UpdateManager.dismiss(context) }) {
                    Text(stringResource(R.string.update_later), color = VyoraText)
                }
            }
        },
    )
}

/**
 * Ambil bagian "Yang baru" dari catatan rilis (tanpa bagian cara pasang dll) sebagai daftar baris:
 * baris berawalan "• " = poin, baris lain = judul kelompok.
 */
internal fun parseWhatsNew(notes: String): List<String> {
    if (notes.isBlank()) return emptyList()
    val lines = notes.lines().map { it.trim() }
    val start = lines.indexOfFirst { it.contains("Yang baru", ignoreCase = true) || it.contains("What's new", ignoreCase = true) }
    val body = if (start >= 0) lines.drop(start + 1) else lines
    val end = body.indexOfFirst { it.contains("Cara pasang", ignoreCase = true) || it.contains("Riwayat lengkap", ignoreCase = true) }
    return (if (end >= 0) body.take(end) else body).filter { it.isNotBlank() }
}

@Composable
fun updateErrorText(reason: UpdateError): String = errorText(reason)

@Composable
private fun errorText(reason: UpdateError): String = stringResource(
    when (reason) {
        UpdateError.NETWORK -> R.string.update_error_network
        UpdateError.DOWNLOAD -> R.string.update_error_download
        UpdateError.INVALID_APK -> R.string.update_error_invalid
        UpdateError.SIGNATURE -> R.string.update_error_signature
    }
)
