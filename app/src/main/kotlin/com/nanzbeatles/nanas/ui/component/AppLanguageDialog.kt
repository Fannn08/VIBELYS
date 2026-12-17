/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nanzbeatles.nanas.R
import com.nanzbeatles.nanas.utils.AppLocaleManager

@Composable
fun appLanguageDisplayName(prefValue: String): String {
    return when (AppLocaleManager.normalizePreference(prefValue)) {
        AppLocaleManager.LANG_ENGLISH -> stringResource(R.string.language_english)
        AppLocaleManager.LANG_INDONESIAN -> stringResource(R.string.language_indonesian)
        else -> {
            val detected = if (AppLocaleManager.getSystemDetectedLanguageCode() == AppLocaleManager.LANG_INDONESIAN) {
                stringResource(R.string.language_indonesian)
            } else {
                stringResource(R.string.language_english)
            }
            stringResource(R.string.language_auto_with_detected, detected)
        }
    }
}

@Composable
fun AppLanguageDialog(
    currentLanguage: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val normalizedCurrent = AppLocaleManager.normalizePreference(currentLanguage)
    val detectedLabel = if (AppLocaleManager.getSystemDetectedLanguageCode() == AppLocaleManager.LANG_INDONESIAN) {
        stringResource(R.string.language_indonesian)
    } else {
        stringResource(R.string.language_english)
    }

    val options = listOf(
        Triple(
            AppLocaleManager.LANG_AUTO,
            stringResource(R.string.language_auto),
            stringResource(R.string.language_auto_desc, detectedLabel),
        ),
        Triple(
            AppLocaleManager.LANG_ENGLISH,
            stringResource(R.string.language_english),
            "English",
        ),
        Triple(
            AppLocaleManager.LANG_INDONESIAN,
            stringResource(R.string.language_indonesian),
            "Bahasa Indonesia",
        ),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.app_language),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                options.forEach { (code, title, subtitle) ->
                    val selected = normalizedCurrent == code
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .minimumInteractiveComponentSize()
                            .testTag("language_option_$code")
                            .clickable { onSelect(code) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("language_dialog_close"),
            ) {
                Text(stringResource(R.string.close))
            }
        },
    )
}
