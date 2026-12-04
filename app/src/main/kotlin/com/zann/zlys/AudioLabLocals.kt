package com.zann.zlys

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf

// pengganti CompositionLocal yang di src-final ada di MainActivity; diisi oleh AudioLabHost

val LocalAppContentObscured = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(false) }

val LocalPlayerAwareWindowInsets = staticCompositionLocalOf { WindowInsets(0, 0, 0, 0) }
