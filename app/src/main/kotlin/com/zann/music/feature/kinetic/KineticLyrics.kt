package com.zann.music.feature.kinetic

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/**
 * Lirik kinetik. Tidak menyimpan animasi sendiri: semua dihitung dari [currentPositionMs],
 * sehingga seek, pause, resume, ganti lagu, dan ekspor video selalu sinkron.
 */
@Composable
fun KineticLyrics(
    lines: List<KineticLine>,
    currentPositionMs: () -> Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
    only: KineticStyle? = null,
) {
    val timeline = remember(lines, durationMs) { buildTimeline(lines, durationMs) }
    Box(modifier.clipToBounds().background(Color(0xFF07070A))) {
        if (timeline.cues.isEmpty()) return@Box
        val ms = currentPositionMs()
        val index = timeline.indexAt(ms)
        if (index < 0) return@Box
        val frame = Frame(timeline, index, ms)
        val pace = timeline.mood.pace
        val since = ms - frame.cue.start
        val enter = (since * pace / 320f).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) * (1f - it) }
        val next = timeline.cues.getOrNull(index + 1)
        val leave = if (next == null) 0f else (1f - (next.start - ms) * pace / 180f).coerceIn(0f, 1f)
        val haze = maxOf(1f - enter, leave)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val push = 1f + 0.05f * frame.progress * pace
                    scaleX = push * (1f + 0.06f * (1f - enter))
                    scaleY = scaleX
                    rotationX = 1.6f * sin(ms / 2300f)
                    rotationY = 2.4f * sin(ms / 3100f)
                    rotationZ = 0.7f * sin(ms / 4100f)
                    translationY = (1f - enter) * 46f - leave * 34f
                    alpha = (0.25f + 0.75f * enter) * (1f - 0.7f * leave)
                    cameraDistance = 14f * density
                }
                .then(if (haze > 0.02f) Modifier.blur((10 * haze).dp) else Modifier),
        ) {
            when (only ?: timeline.style(frame.cue.section)) {
                KineticStyle.CODE -> CodeStyle(frame)
                KineticStyle.CHAT -> ChatStyle(frame)
                KineticStyle.EDITORIAL -> EditorialStyle(frame)
                KineticStyle.ACTIVE -> ActiveStyle(frame)
                KineticStyle.STACK -> StackStyle(frame)
                KineticStyle.NOTES_LOCK -> NotesLockStyle(frame)
            }
        }
    }
}
