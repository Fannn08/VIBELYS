package com.zann.music.feature.kinetic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lirik kinetik. Tidak menyimpan animasi sendiri: semua dihitung dari [currentPositionMs],
 * sehingga seek, pause, resume, ganti lagu, dan ekspor video selalu sinkron.
 *
 * [songKey] (mis. id lagu) menentukan watak, palet, dan urutan adegan; lagu berbeda mendapat alur berbeda,
 * lagu yang sama selalu mendapat alur yang sama. Kosong = diturunkan dari isi lirik.
 */
@Composable
fun KineticLyrics(
    lines: List<KineticLine>,
    currentPositionMs: () -> Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
    only: KineticStyle? = null,
    songKey: String = "",
) {
    val timeline = remember(lines, durationMs, songKey, only) { buildTimeline(lines, durationMs, songKey, only) }
    val fonts = rememberFonts()
    Box(modifier.clipToBounds().background(timeline.mood.dark)) {
        if (timeline.cues.isEmpty()) return@Box
        val ms = currentPositionMs()
        val shownLine = timeline.indexAt(ms + 700L).let { i ->
            if (i < 0) null else timeline.cues[i].takeIf { ms <= it.end + 400 }?.text
        }
        SideEffect { com.zann.music.data.discord.DiscordPresence.setLyric(shownLine) }
        val mood = timeline.mood
        val index = timeline.indexAt(ms)
        if (index < 0) {
            Backdrop(mood, ms, timeline.cues.first().start - ms)
            return@Box
        }
        val frame = Frame(timeline, index, ms, fonts)
        val cue = frame.cue
        val next = frame.next
        val gap = (next?.start ?: Long.MAX_VALUE) - cue.end
        if (ms > cue.end + 400 && gap > 3500) {
            // jeda panjang atau lagu selesai: adegan memudar, latar bernapas
            Backdrop(mood, ms, if (next == null) -1L else next.start - ms)
            return@Box
        }
        val sc = frame.scene
        val sceneIdx = sc.index
        val pace = mood.pace
        val calm = mood.calm
        val enterMs = 360f / pace
        val exitMs = 200f / pace
        val sinceScene = (ms - timeline.cues[sc.first].start).toFloat()
        val inAway = if (sinceScene < enterMs) 1f - easeOut(sinceScene / enterMs) else 0f
        val nextScene = timeline.scenes.getOrNull(sceneIdx + 1)
        val remain = if (next == null) Float.MAX_VALUE else (next.start - ms).toFloat()
        val outAway = if (index == sc.last && nextScene != null && remain < exitMs) easeIn(1f - remain / exitMs) else 0f
        val dirIn = if (mood.rnd(sceneIdx, 91) < 0.5f) 1f else -1f
        val dirOut = if (mood.rnd(sceneIdx + 1, 91) < 0.5f) 1f else -1f
        val phase = mood.rnd(sceneIdx, 5) * 6.28f
        val since = frame.since.toFloat()
        val tail = if (next == null) seg(ms.toFloat(), cue.end.toFloat(), cue.end + 400f) else 0f

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val amp = mood.tilt * (1f - 0.5f * calm)
                    val beat = 1f - easeOut(since / 380f)
                    // pegas tiap baris baru: arah selang-seling, memantul sekali lalu tenang
                    val lineDir = if (mood.rnd(index, 77) < 0.5f) 1f else -1f
                    val punch = (1f - easeOut(since / 560f)) * (0.55f + 0.45f * cos(since / 85f))
                    val live = 0.55f + 0.45f * (1f - calm)
                    val zoom = 1f + (0.045f + 0.03f * (1f - calm)) * frame.progress + 0.03f * (1f - calm) * beat + 0.045f * live * punch
                    scaleX = zoom
                    scaleY = zoom
                    rotationX = 1.8f * amp * sin(ms / 2300f + phase) + 2.2f * live * punch * lineDir
                    rotationY = 2.6f * amp * sin(ms / 3100f + phase * 2f) - 3.2f * live * punch * lineDir
                    rotationZ = 0.8f * amp * sin(ms / 4100f + phase * 3f) + 2.0f * live * punch * lineDir
                    translationX = (lineDir * (1f - easeOut(since / 360f)) * 34f + 7f * sin(ms / 1700f + phase)) * density
                    translationY = (1f - easeOut(since / 320f)) * 14f + 5f * density * sin(ms / 1300f + phase * 2f)
                    alpha = 1f - tail
                    cameraDistance = 14f * density
                    if (inAway > 0f) transitionPose(sc.move, inAway, true, dirIn, calm)
                    else if (outAway > 0f && nextScene != null) transitionPose(nextScene.move, outAway, false, dirOut, calm)
                },
        ) {
            when (sc.style) {
                KineticStyle.CODE -> CodeStyle(frame)
                KineticStyle.CHAT -> ChatStyle(frame)
                KineticStyle.EDITORIAL -> EditorialStyle(frame)
                KineticStyle.ACTIVE -> ActiveStyle(frame)
                KineticStyle.STACK -> StackStyle(frame)
                KineticStyle.NOTES_LOCK -> NotesLockStyle(frame)
                KineticStyle.NOTES -> NotesStyle(frame)
                KineticStyle.BROWSER -> BrowserStyle(frame)
                KineticStyle.PAPER -> PaperStyle(frame)
                KineticStyle.SEARCH -> SearchStyle(frame)
                KineticStyle.BOLD -> BoldStyle(frame)
                KineticStyle.ZINE -> ZineStyle(frame)
            }
            LifeLayer(frame)
            // kilat cahaya beraksen tiap baris baru, posisinya berpindah-pindah
            Canvas(Modifier.fillMaxSize()) {
                val glow = 1f - easeOut(since / 700f)
                if (glow > 0.01f) {
                    drawRect(
                        Brush.radialGradient(
                            listOf(mood.accent.copy(alpha = 0.26f * glow * (1f - 0.55f * calm)), Color.Transparent),
                            center = Offset(size.width * (0.2f + 0.6f * mood.rnd(index, 78)), size.height * (0.3f + 0.35f * mood.rnd(index, 79))),
                            radius = size.minDimension * 0.95f,
                        ),
                    )
                }
            }
        }
    }
}

/** Latar saat belum ada baris (awal lagu, jeda panjang, akhir lagu): cahaya bernapas dan tiga titik. */
@Composable
private fun Backdrop(mood: Mood, ms: Long, untilNext: Long) {
    Canvas(Modifier.fillMaxSize()) {
        val breathe = 0.5f + 0.5f * sin(ms / 900f)
        drawRect(
            Brush.radialGradient(
                listOf(mood.accent.copy(alpha = 0.10f + 0.10f * breathe), mood.dark),
                center = Offset(size.width / 2f, size.height * 0.46f),
                radius = size.minDimension * (0.75f + 0.1f * breathe),
            ),
        )
        if (untilNext >= 0L) {
            val gapPx = 14.dp.toPx()
            for (n in 0 until 3) {
                // satu titik menyala bergantian; menjelang baris berikut semuanya menyala
                val wave = 0.5f + 0.5f * sin(ms / 340f - n * 1.1f)
                val soon = if (untilNext < 900L) 1f else 0f
                drawCircle(
                    mood.accent.copy(alpha = (0.25f + 0.6f * maxOf(wave, soon)).coerceAtMost(1f)),
                    radius = (4f + 2.5f * wave).dp.toPx(),
                    center = Offset(size.width / 2f + (n - 1) * gapPx * 1.8f, size.height * 0.5f),
                )
            }
        }
    }
}
