package com.zann.music.feature.canvas

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Tahap terakhir pencarian Canvas, tampil di bawah sakelar Spotify (untuk melacak masalah). */
internal object CanvasStatus {
    private val flow = MutableStateFlow("belum ada pencarian")
    val text: StateFlow<String> = flow

    fun set(value: String) {
        flow.value = value
    }
}
