package com.zann.music.ui.screens.settings

import androidx.compose.material.icons.automirrored.filled.Send
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import com.zann.music.data.update.UpdateManager
import com.zann.music.data.update.UpdateState
import com.zann.music.ui.components.updateErrorText
import com.zann.music.ui.theme.SystemColors
import com.zann.music.ui.theme.VyoraGroupedCell
import com.zann.music.R
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Update
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import java.io.File
import com.zann.music.core.LocaleHelper.findActivity
import com.zann.music.data.settings.AppLanguage
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted

@Composable
fun LanguageScreen(onBack: () -> Unit) {
    val settings by SettingsRepository.settings.collectAsState()
    val context = LocalContext.current
    SettingsPage(title = stringResource(R.string.settings_language), onBack = onBack) {
        item(key = "languages") {
            SettingsGroup(footer = stringResource(R.string.language_footer)) {
                AppLanguage.entries.forEachIndexed { i, lang ->
                    SettingsChoiceRow(
                        title = languageLabel(lang),
                        subtitle = if (lang == AppLanguage.SYSTEM) null else lang.tag.uppercase(),
                        selected = settings.language == lang,
                        divider = i < AppLanguage.entries.lastIndex,
                        onClick = {
                            if (settings.language != lang) {
                                SettingsRepository.update { it.copy(language = lang) }
                                context.findActivity()?.recreate()
                            }
                        },
                    )
                }
            }
        }
    }
}

const val TELEGRAM_URL = "https://t.me/zannhdr"
const val TIKTOK_URL = "https://www.tiktok.com/@hydrococoz"
private const val DEVELOPER_NAME = "ZANN"
private const val QRIS_MERCHANT = "TOKO TASHIMA"

private data class Credit(val name: String, val license: String, val url: String)

private val Credits = listOf(
    Credit("NewPipe Extractor", "GPL-3.0", "https://github.com/TeamNewPipe/NewPipeExtractor"),
    Credit("Convx (glass modifier, nav bar, mini player)", "GPL-3.0", "https://github.com/cosmictaserdev-creator/Convx"),
    Credit("Kyant0 / backdrop", "Apache-2.0", "https://github.com/Kyant0/backdrop"),
    Credit("Kyant0 / Capsule", "Apache-2.0", "https://github.com/Kyant0/Capsule"),
    Credit("compose-floating-tab-bar", "Apache-2.0", "https://github.com/elyesmansour/compose-floating-tab-bar"),
    Credit("AndroidX Media3", "Apache-2.0", "https://github.com/androidx/media"),
    Credit("Coil", "Apache-2.0", "https://github.com/coil-kt/coil"),
    Credit("BitChord (lossless output detection)", "GPL-3.0", "https://github.com/kushagrasinghx/BitChord"),
    Credit("YumaPlayer (word-synced lyrics approach)", "GPL-3.0", "https://github.com/MuwMx/YumaPlayer"),
    Credit("BetterLyrics (word-synced lyrics)", "", "https://lyrics-api.boidu.dev"),
    Credit("LRCLIB (lyrics)", "", "https://lrclib.net"),
)

@Composable
fun AboutScreen(onBack: () -> Unit, onOpenLicenses: () -> Unit = {}) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
            "${info.versionName} ($code)"
        }.getOrDefault("")
    }
    val icon = remember {
        runCatching { context.packageManager.getApplicationIcon(context.packageName).toBitmap(192, 192).asImageBitmap() }.getOrNull()
    }
    fun open(url: String) = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    val settings by SettingsRepository.settings.collectAsState()
    var showSupport by rememberSaveable { mutableStateOf(false) }
    val updateState by UpdateManager.state.collectAsState()
    val currentVersion = UpdateManager.currentVersion?.toString() ?: com.zann.music.BuildConfig.VERSION_NAME
    val updateStatus = when (val s = updateState) {
        UpdateState.Idle -> stringResource(R.string.update_current_version, currentVersion)
        UpdateState.Checking -> stringResource(R.string.update_checking)
        UpdateState.UpToDate -> stringResource(R.string.update_up_to_date, currentVersion)
        is UpdateState.Available -> stringResource(R.string.update_new_version, s.release.version.toString())
        is UpdateState.Downloading ->
            if (s.progress < 0f) stringResource(R.string.update_downloading)
            else stringResource(R.string.update_downloading_percent, (s.progress * 100).toInt())
        is UpdateState.ReadyToInstall -> stringResource(R.string.update_ready, s.release.version.toString())
        is UpdateState.Failed -> updateErrorText(s.reason)
    }

    if (showSupport) SupportDialog(onDismiss = { showSupport = false })

    SettingsPage(title = stringResource(R.string.settings_about), onBack = onBack) {
        item(key = "hero") {
            Row(
                Modifier.fillMaxWidth().padding(top = 18.dp, start = 16.dp, end = 16.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(VyoraGroupedCell)
                    .padding(horizontal = 24.dp, vertical = 26.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Image(icon, null, Modifier.size(76.dp).clip(RoundedCornerShape(19.dp)))
                    Spacer(Modifier.size(20.dp))
                }
                Column {
                    Text(
                        stringResource(R.string.app_name), color = VyoraText,
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${com.zann.music.BuildConfig.VERSION_NAME} \u00B7 universal", color = VyoraTextMuted,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
        item(key = "update") {
            SettingsGroup {
                SettingsRow(
                    title = stringResource(R.string.update_check_now),
                    subtitle = updateStatus,
                    icon = Icons.Default.CloudDownload, iconTint = SystemColors.Green,
                    onClick = {
                        when (updateState) {
                            is UpdateState.Available, is UpdateState.Downloading, is UpdateState.ReadyToInstall -> UpdateManager.showPrompt()
                            UpdateState.Checking -> Unit
                            else -> UpdateManager.check(context, manual = true)
                        }
                    },
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.update_auto_check),
                    icon = Icons.Default.Update, iconTint = SystemColors.Blue,
                    checked = settings.autoUpdateCheck,
                    onCheckedChange = { v -> UpdateManager.setAutoCheck(context, v) },
                    divider = false,
                )
            }
        }
        item(key = "developer") {
            Box(
                Modifier.fillMaxWidth().padding(top = 22.dp, start = 16.dp, end = 16.dp)
                    .aspectRatio(0.92f)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.Black),
            ) {
                Image(
                    painterResource(R.drawable.about_photo), null,
                    Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1f to Color(0xE6000000),
                        )
                    )
                )
                Row(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            DEVELOPER_NAME, color = Color.White,
                            style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            stringResource(R.string.about_developer), color = Color(0xCCFFFFFF),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    Image(
                        painterResource(R.drawable.about_avatar), null,
                        Modifier.size(104.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
        item(key = "social") {
            SettingsGroup(header = stringResource(R.string.about_social)) {
                SettingsNavRow(
                    title = "Telegram",
                    icon = androidx.compose.material.icons.Icons.AutoMirrored.Filled.Send,
                    iconTint = Color(0xFF229ED9),
                    value = "@zannhdr",
                    onClick = { open(TELEGRAM_URL) },
                )
                SettingsNavRow(
                    title = "TikTok",
                    icon = Icons.Default.MusicNote,
                    iconTint = Color(0xFFFF2D55),
                    value = "@hydrococoz",
                    onClick = { open(TIKTOK_URL) },
                    divider = false,
                )
            }
        }
        item(key = "coffee") {
            Row(
                Modifier.fillMaxWidth().padding(top = 22.dp, start = 16.dp, end = 16.dp)
                    .clip(RoundedCornerShape(50))
                    .background(VyoraText)
                    .clickable { showSupport = true }
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Favorite, null, tint = VyoraGroupedCell, modifier = Modifier.size(30.dp))
                Spacer(Modifier.size(20.dp))
                Column {
                    Text(
                        stringResource(R.string.about_coffee_title), color = VyoraGroupedCell,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.about_coffee_desc), color = VyoraGroupedCell.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        item(key = "info") {
            SettingsGroup {
                SettingsRow(
                    title = stringResource(R.string.about_version),
                    trailing = { Text(version, color = VyoraTextMuted, style = MaterialTheme.typography.bodyLarge) },
                )
                SettingsNavRow(
                    title = stringResource(R.string.about_license),
                    value = "GPL-3.0",
                    onClick = onOpenLicenses,
                )
                SettingsNavRow(
                    title = stringResource(R.string.about_source_code),
                    value = "GitHub",
                    onClick = { open("https://github.com/Fannn08/zann-music") },
                    divider = false,
                )
            }
        }
        item(key = "credits") {
            SettingsGroup(
                header = stringResource(R.string.about_credits),
                footer = stringResource(R.string.about_disclaimer),
            ) {
                Credits.forEachIndexed { i, c ->
                    SettingsNavRow(
                        title = c.name,
                        value = c.license.ifBlank { null },
                        onClick = { open(c.url) },
                        divider = i < Credits.lastIndex,
                    )
                }
            }
        }
    }
}


@Composable
private fun SupportDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val qris = remember { BitmapFactory.decodeResource(context.resources, R.drawable.qris_tashima) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .background(VyoraGroupedCell)
                .padding(horizontal = 18.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.support_title), color = VyoraText,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(16.dp))
            Image(
                painterResource(R.drawable.qris_tashima), null,
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(Color.White),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.support_merchant), color = VyoraTextMuted, style = MaterialTheme.typography.bodyMedium)
            Text(
                QRIS_MERCHANT, color = VyoraText,
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.support_scan_hint), color = VyoraTextMuted,
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                SupportButton(stringResource(R.string.support_save), filled = false, modifier = Modifier.weight(1f)) {
                    val ok = saveQris(context, qris)
                    Toast.makeText(
                        context,
                        context.getString(if (ok) R.string.support_saved else R.string.support_save_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                SupportButton(stringResource(R.string.support_share), filled = true, modifier = Modifier.weight(1f)) {
                    shareQris(context, qris)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(R.string.support_footer), color = VyoraTextMuted,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SupportButton(label: String, filled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(54.dp)
            .clip(RoundedCornerShape(50))
            .then(
                if (filled) Modifier.background(VyoraText)
                else Modifier.border(1.dp, VyoraTextMuted.copy(alpha = 0.35f), RoundedCornerShape(50))
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (filled) VyoraGroupedCell else VyoraText,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium,
        )
    }
}

private fun saveQris(context: android.content.Context, bitmap: Bitmap): Boolean = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "QRIS-TOKO-TASHIMA-${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ZANN MUSIC")
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("insert")
    context.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    true
}.getOrDefault(false)

private fun shareQris(context: android.content.Context, bitmap: Bitmap) {
    runCatching {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "QRIS-TOKO-TASHIMA.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
