package com.zann.zlys.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.zlys.LocalPlayerAwareWindowInsets
import com.zann.zlys.ui.theme.InterFontFamily
import com.zann.zlys.ui.utils.stableStatusBars

/** halaman bergulir dengan tombol kembali dan judul besar; versi ringkas dari src-final */
@Composable
fun SubSettingsScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backLabel: String? = null,
    titleBadge: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val settingsScroll = remember(scroll, statusTop) { SettingsScroll(scroll, statusTop + 24.dp) }

    CompositionLocalProvider(LocalSettingsScroll provides settingsScroll) {
        Column(
            modifier
                .fillMaxSize()
                .background(Color.Black)
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(statusTop + 16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF222225)).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.arrow_back_ios), backLabel, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                if (backLabel != null) {
                    Spacer(Modifier.width(12.dp))
                    Text(backLabel, color = Color(0xFF8E8E93), fontSize = 15.sp, modifier = Modifier.clickable(onClick = onBack))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = Color.White,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (titleBadge != null) {
                    Spacer(Modifier.width(10.dp))
                    titleBadge()
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth(), content = content)
            Spacer(Modifier.height(bottom + 32.dp))
        }
    }
}
