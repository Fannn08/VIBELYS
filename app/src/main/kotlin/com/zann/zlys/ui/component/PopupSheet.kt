package com.zann.zlys.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// versi ringkas PopupSheet src-final: API sama, digambar dengan ModalBottomSheet bawaan Material 3

class PopupSheetState {
    internal class Frame(
        val buttonBar: (@Composable () -> Unit)?,
        val content: @Composable ColumnScope.() -> Unit,
    ) {
        var closing by mutableStateOf(false)
    }

    internal val frames = mutableStateListOf<Frame>()

    fun show(buttonBar: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
        showWithHandle(buttonBar, content)
    }

    fun showWithHandle(buttonBar: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit): PopupSheetHandle {
        val frame = Frame(buttonBar, content)
        frames.add(frame)
        return PopupSheetHandle(frame)
    }

    fun dismiss() {
        frames.lastOrNull { !it.closing }?.closing = true
    }
}

class PopupSheetHandle internal constructor(private val frame: PopupSheetState.Frame) {
    fun dismiss() {
        frame.closing = true
    }
}

val LocalZoomOutOverlayState = compositionLocalOf { PopupSheetState() }

/** ruang di atas isi sheet untuk gagangnya; di sini gagang sudah punya tempat sendiri */
@Composable
fun sheetHandleRoom(): Dp = 0.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PopupSheetHost(state: PopupSheetState) {
    state.frames.forEach { frame ->
        key(frame) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            LaunchedEffect(frame.closing) {
                if (frame.closing) {
                    try {
                        sheetState.hide()
                    } finally {
                        state.frames.remove(frame)
                    }
                }
            }
            ModalBottomSheet(
                onDismissRequest = { state.frames.remove(frame) },
                sheetState = sheetState,
                containerColor = MenuSurface,
                contentColor = Color.White,
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Column(Modifier.weight(1f, fill = false), content = frame.content)
                    frame.buttonBar?.let { bar ->
                        Spacer(Modifier.height(8.dp))
                        bar()
                    }
                    Spacer(Modifier.navigationBarsPadding().height(12.dp))
                }
            }
        }
    }
}
