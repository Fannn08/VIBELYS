// The lyrics page of the AETHER player style: a black sky where each word is a star as it is sung (see AetherSky.kt).
// Shape follows AETHER 3.1.1 (GPL-3.0, ui/lyrics/Constellations.kt: LyricsStage); the words come from VIBELYS's lyrics store.
package com.zann.music.feature.aether

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import com.zann.engine.lyrics.SyncKind
import com.zann.music.AppGraph
import com.zann.music.R
import com.zann.music.feature.aether.kit.Ink
import com.zann.music.feature.aether.kit.Txt
import com.zann.music.feature.aether.kit.Type
import com.zann.music.feature.aether.kit.drawLightCross
import com.zann.music.feature.lyrics.LyricsRepository
import com.zann.music.feature.lyrics.LyricsState
import com.zann.music.playback.PlayerConnection
import kotlinx.coroutines.delay

/** The lyrics page. It plays on its own; pull it down (or the grabber, or Back) to leave. */
@Composable
internal fun AetherLyricsStage(player: PlayerConnection, graph: AppGraph, item: MediaItem, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val repo = remember { LyricsRepository.get(graph) }
    val state by remember(item.mediaId) { repo.state(item) }.collectAsState(initial = LyricsState.Loading)
    val closeAt = with(LocalDensity.current) { 140.dp.toPx() }
    val lyricsView by graph.prefs.state(AetherPrefs.LyricsView)
    // "Latin": the words of a song in another script, read in the Latin alphabet (the phone's own transliterator)
    var latin by remember { mutableStateOf(false) }
    // BERKELAS being recorded to a video (see AetherExport.kt)
    var exporting by remember { mutableStateOf(false) }
    val romaniser = remember(latin) {
        if (latin && android.os.Build.VERSION.SDK_INT >= 29) runCatching { android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII") }.getOrNull() else null
    }

    // the song's time for the sky (the lyrics' own offset added), read a few times a second; the sky carries it on between reads
    val offset = (state as? LyricsState.Ready)?.lyrics?.offsetMs ?: 0L
    val position = remember { mutableStateOf(player.positionMs()) }
    LaunchedEffect(offset, player.current?.mediaId) {
        while (true) {
            position.value = player.positionMs() + offset
            delay(if (player.isPlaying) 50L else 250L)
        }
    }

    // the page follows the finger down and either goes or settles back
    val scope = rememberCoroutineScope()
    val dragY = remember { Animatable(0f) }
    val screenPx = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = dragY.value }
            .background(Ink.Black)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {},
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        scope.launch { dragY.snapTo((dragY.value + dy).coerceAtLeast(0f)) }
                    },
                    onDragEnd = {
                        scope.launch {
                            if (dragY.value > closeAt) {
                                dragY.animateTo(screenPx, tween(220))
                                onClose()
                            } else {
                                dragY.animateTo(0f, spring(0.8f, 420f))
                            }
                        }
                    },
                    onDragCancel = { scope.launch { dragY.animateTo(0f, spring(0.8f, 420f)) } },
                )
            },
    ) {
        when (val s = state) {
            LyricsState.Loading -> Canvas(Modifier.align(Alignment.Center).size(56.dp)) { drawLightCross(0.5f) }
            LyricsState.NotFound -> Quiet(stringResource(R.string.aether_no_lyrics_title), stringResource(R.string.aether_no_lyrics_body), Modifier.align(Alignment.Center))
            LyricsState.Offline -> Quiet(stringResource(R.string.aether_offline_title), stringResource(R.string.aether_offline_body), Modifier.align(Alignment.Center))
            is LyricsState.Ready -> {
                val doc = s.lyrics.doc
                // lyrics without times are shared out evenly over the song's length, so they still play through (and follow a seek)
                val duration = player.durationMs
                val base = remember(doc, duration) { if (doc.kind == SyncKind.NONE) evenSkyLines(doc, duration) else skyLines(doc) }
                val lines = remember(base, romaniser) { if (romaniser == null) base else base.map { it.romanised { w -> romaniser.transliterate(w) } } }
                val foreign = remember(doc) {
                    android.os.Build.VERSION.SDK_INT >= 29 && doc.lines.any { l ->
                        l.text.any { c ->
                            c.isLetter() && Character.UnicodeScript.of(c.code).let { it != Character.UnicodeScript.LATIN && it != Character.UnicodeScript.COMMON && it != Character.UnicodeScript.INHERITED }
                        }
                    }
                }
                if (foreign && lines.isNotEmpty()) {
                    Box(
                        Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp, end = 18.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Ink.White.copy(alpha = if (latin) 0.24f else 0.09f))
                            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { latin = !latin }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) { Txt(stringResource(R.string.aether_latin), Type.Label, color = if (latin) Ink.White else Ink.Grey, upper = true, maxLines = 1) }
                }
                if (lines.isEmpty()) {
                    UntimedLyrics(doc, Modifier.fillMaxSize())
                } else {
                    if (lyricsView == LyricsView.BERKELAS || lyricsView == LyricsView.KINETIC) {
                        val kinetic = lyricsView == LyricsView.KINETIC
                        val clock = rememberSongClock(position, player.isPlaying)
                        val tag = SongTag(item.mediaMetadata.title?.toString().orEmpty(), item.mediaMetadata.artist?.toString().orEmpty(), item.mediaMetadata.artworkUri)
                        if (exporting) {
                            BerkelasExport(lines, tag, item.localConfiguration?.uri, player.durationMs, onClose = { exporting = false }, kinetic = kinetic)
                        } else {
                            if (kinetic) KineticLyrics(lines, clock, tag, Modifier.fillMaxSize())
                        else BerkelasLyrics(lines, position, clock, player.isPlaying, tag, Modifier.fillMaxSize())
                            Box(
                                Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp, start = 18.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Ink.White.copy(alpha = 0.09f))
                                    .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                                        player.pause()
                                        exporting = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) { Txt(stringResource(R.string.aether_export_mp4), Type.Label, color = Ink.Grey, upper = true, maxLines = 1) }
                        }
                    } else {
                        LyricsSky(lines, position, player.isPlaying, Modifier.fillMaxSize())
                    }
                }
                val credit =
                    stringResource(R.string.aether_words_from, s.lyrics.sourceId?.displayName ?: s.lyrics.source) +
                        when {
                            lines.isEmpty() -> ""
                            doc.kind == SyncKind.WORD -> "  ·  " + stringResource(R.string.aether_word_by_word)
                            else -> "  ·  " + stringResource(R.string.aether_timed_estimate)
                        }
                Txt(
                    credit,
                    Type.Label,
                    color = Ink.Dim,
                    upper = true,
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 18.dp, start = 24.dp, end = 24.dp),
                )
            }
        }
        // the grabber and the song's name, at the top
        Column(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(top = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 8.dp).size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(Ink.White.copy(alpha = 0.3f)))
            Spacer(Modifier.height(10.dp))
            Txt(item.mediaMetadata.title?.toString().orEmpty(), Type.Label, color = Ink.Grey, upper = true, maxLines = 1, modifier = Modifier.padding(horizontal = 96.dp))
        }
    }
}

@Composable
private fun Quiet(title: String, body: String, modifier: Modifier) {
    Column(modifier.padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(56.dp)) { drawLightCross(0.7f) }
        Spacer(Modifier.height(18.dp))
        Txt(title, Type.Display, align = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Txt(body, Type.Body, color = Ink.Grey, align = TextAlign.Center)
    }
}

/** VIBELYS's own lyrics view, full screen over the AETHER player (the player style and the lyrics style are chosen apart). */
@Composable
internal fun VibelysLyricsOverlay(
    player: PlayerConnection,
    lyrics: @Composable (PlayerConnection, Modifier) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    // the lyrics view ticks and looks lyrics up only while it is "shown"
    androidx.compose.runtime.DisposableEffect(Unit) {
        com.zann.music.ui.player.LyricsBridge.shown = true
        com.zann.music.ui.player.LyricsBridge.covered = true
        onDispose {
            com.zann.music.ui.player.LyricsBridge.shown = false
            com.zann.music.ui.player.LyricsBridge.covered = false
        }
    }
    Box(Modifier.fillMaxSize().background(Ink.Black)) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).padding(top = 56.dp, start = 24.dp, end = 24.dp, bottom = 12.dp)) {
            lyrics(player, Modifier.fillMaxSize())
        }
        Box(
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(top = 10.dp).size(width = 56.dp, height = 36.dp)
                .clip(RoundedCornerShape(18.dp)).background(Ink.White.copy(alpha = 0.1f))
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(com.zann.music.ui.icons.AuIcons.ChevronDown, null, tint = Ink.White, modifier = Modifier.size(22.dp))
        }
    }
}
