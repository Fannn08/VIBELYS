package com.zann.zlys

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow

/** yang dibutuhkan layar Audio Lab dari pemutar */
class PlayerConnection(
    val isPlaying: StateFlow<Boolean>,
)

val LocalPlayerConnection = staticCompositionLocalOf<PlayerConnection?> { null }
