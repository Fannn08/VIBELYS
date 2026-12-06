package com.zann.zlys

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zann.music.playback.PlayerManager
import com.zann.zlys.ui.component.LocalNavAnimatedContentScope
import com.zann.zlys.ui.component.LocalZoomOutOverlayState
import com.zann.zlys.ui.component.PopupSheetHost
import com.zann.zlys.ui.component.PopupSheetState

/** semua yang dibutuhkan halaman Audio Lab dari aplikasi 2.1.13: tema gelap, sheet, jarak bawah, status putar */
@Composable
fun AudioLabHost(
    animatedScope: AnimatedVisibilityScope,
    bottomInset: Dp,
    content: @Composable () -> Unit,
) {
    val sheets = remember { PopupSheetState() }
    val player = remember { PlayerConnection(PlayerManager.isPlaying) }
    MaterialTheme(colorScheme = darkColorScheme()) {
        CompositionLocalProvider(
            LocalPlayerConnection provides player,
            LocalZoomOutOverlayState provides sheets,
            LocalNavAnimatedContentScope provides animatedScope,
            LocalPlayerAwareWindowInsets provides WindowInsets(0.dp, 0.dp, 0.dp, bottomInset),
        ) {
            content()
            PopupSheetHost(sheets)
        }
    }
}
