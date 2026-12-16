package com.zann.music.feature.lyrics.story

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.zann.music.feature.lyrics.SongLyrics
import kotlin.random.Random

private const val LINES_PER_SCENE = 3

/** [time] = posisi pemutar + offset lirik (ticker lirik), jadi seek, pause, dan geser slider langsung terikut. */
@Composable
fun KineticUiStory(item: MediaItem, lyrics: SongLyrics, durationMs: Long, time: () -> Long, modifier: Modifier = Modifier) = key(item.mediaId) {
    val engine = remember(lyrics.text, durationMs) { LyricSyncEngine(lyrics.doc.lines, lyrics.doc.synced, durationMs) }
    val meta = item.mediaMetadata
    val mood = remember(lyrics.text) {
        LyricMoodClassifier.classify("${meta.title} ${meta.artist} ${meta.genre}", engine.texts.joinToString(" "))
    }
    val index by remember(engine) { derivedStateOf { engine.indexAt(time()) } }
    // huruf selesai pada 85% durasi baris
    val shown by remember(engine) {
        derivedStateOf {
            val i = engine.indexAt(time())
            if (i < 0) 0 else (engine.texts[i].length * (engine.progress(i, time()) / 0.85f).coerceAtMost(1f)).toInt()
        }
    }
    Box(
        modifier.clipToBounds().background(Brush.verticalGradient(listOf(mood.top, mood.bottom)))
            .pointerInput(Unit) { detectTapGestures { } },
        Alignment.Center,
    ) {
        AnimatedContent(
            targetState = index,
            contentKey = { it.coerceAtLeast(0) / LINES_PER_SCENE },
            transitionSpec = {
                (fadeIn(tween(mood.enterMs)) + scaleIn(tween(mood.enterMs), 0.92f)) togetherWith fadeOut(tween(mood.enterMs / 2))
            },
            label = "scene",
        ) { i ->
            val line = engine.texts.getOrNull(i) ?: meta.title?.toString().orEmpty()
            val frame = Frame(
                mood, i, line, if (i < 0) line else line.take(if (i == index) shown else line.length),
                engine.texts.getOrNull(i - 1).orEmpty(), engine.texts.getOrNull(i + 1).orEmpty(), meta.artworkUri, time,
            )
            val group = i.coerceAtLeast(0) / LINES_PER_SCENE
            Box(
                Modifier.fillMaxWidth().padding(20.dp).graphicsLayer {
                    val s = 1f + 0.06f * engine.progress(i, time())
                    scaleX = s
                    scaleY = s
                    rotationZ = ((i * 37).mod(9) - 4) * 0.7f * mood.calm.coerceAtMost(1f)
                    rotationX = 8f
                    cameraDistance = 14f * density
                },
            ) {
                when (group % 8) {
                    0 -> CodeScene(frame)
                    1 -> ChatScene(frame)
                    2 -> DocScene(frame)
                    3 -> VinylScene(frame)
                    4 -> CalendarScene(frame)
                    5 -> ControlScene(frame)
                    6 -> SilhouetteScene(frame)
                    else -> if (group / 8 % 2 == 0) NotesScene(frame) else LockScene(frame)
                }
            }
        }
        // film grain + vignette
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0xB3000000)), radius = size.maxDimension * 0.7f))
            val r = Random(time() / 80)
            val grain = List(if (mood == LyricMood.SAD) 900 else 350) { Offset(r.nextFloat() * size.width, r.nextFloat() * size.height) }
            drawPoints(grain, PointMode.Points, Color.White.copy(alpha = 0.12f), 2f)
        }
    }
}
