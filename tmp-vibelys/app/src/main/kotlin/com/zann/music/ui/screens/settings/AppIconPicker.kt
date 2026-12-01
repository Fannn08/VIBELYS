package com.zann.music.ui.screens.settings

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zann.music.R
import com.zann.music.ui.design.AppIconManager
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraText

/** Kisi pilihan ikon aplikasi; memilih langsung mengganti ikon di launcher. */
@Composable
fun AppIconPicker(selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AppIconManager.styles.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { style ->
                    val on = style.key == selected
                    Column(
                        Modifier.weight(1f).clickable { onSelect(style.key) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(62.dp).clip(RoundedCornerShape(18.dp))
                                .background(Color(style.background))
                                .border(if (on) 2.5.dp else 0.dp, if (on) VyoraAccent else Color.Transparent, RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painterResource(R.mipmap.ic_launcher_foreground),
                                contentDescription = style.label,
                                modifier = Modifier.size(62.dp),
                                colorFilter = style.tint?.let { ColorFilter.tint(Color(it)) },
                            )
                        }
                        Text(
                            style.label,
                            color = VyoraText,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 5.dp),
                        )
                    }
                }
                repeat(4 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}
