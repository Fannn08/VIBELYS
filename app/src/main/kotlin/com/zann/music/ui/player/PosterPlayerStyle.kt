package com.zann.music.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zann.music.data.lyrics.LyricLine
import com.zann.music.data.lyrics.LyricsRepository
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.playback.PlayerManager
import com.zann.zlys.ui.player.flagship.AnimatedPlayGlyph
import com.zann.zlys.ui.player.flagship.AnimatedSkipGlyph
import com.zann.zlys.ui.player.flagship.SkipCycleState
import com.zann.zlys.ui.player.flagship.pressShrink
import com.zann.zlys.ui.theme.InterFontFamily
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/*
 * Gaya Poster layar penuh, ditulis ulang untuk VIBELYS 2.1.17 mengikuti rancangan Poster di VIBELYS src-final
 * (bukan salinan kodenya, karena aslinya terikat ke mesin skin src-final): sampul dipotong jadi lingkaran besar
 * yang masuk dari pojok kiri atas, di bawahnya lirik "dipentaskan" besar (judul besar kalau lagu tanpa lirik
 * bertanda waktu), artis dan judul kecil di bawahnya, tiga tombol kaca di kanan bawah, dan seekbar melengkung
 * di tepi lingkaran. Latarnya latar Flagship milik pemutar. Mode potret saja; mendatar memakai tampilan biasa.
 */

private val PillWidth = 59.dp
private val PillHeight = 66.dp

// lingkaran sampul, dalam kelipatan lebar layar: dari pojok kiri atas, menembus tepi kanan di 0,8 W dan tepi kiri di 1,19 W
private const val CircleCenterX = 0.13f
private const val CircleCenterY = 0.06f
private const val CircleRadius = 1.14f
private const val CoverHeight = 1.22f

@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationApi::class)
@Composable
internal fun PosterPlayerScreen(
    thumbnail: String?,
    title: String,
    artist: String,
    isLiked: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val item by PlayerManager.currentItem.collectAsState()
    val isPlaying by PlayerManager.isPlaying.collectAsState()
    val positionMs by PlayerManager.positionMs.collectAsState()
    val durationMs by PlayerManager.durationMs.collectAsState()
    val settings by SettingsRepository.settings.collectAsState()
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val lines = rememberPosterLyrics(item?.id, item?.title, item?.artist, item?.duration ?: 0L, durationMs, settings.lyricsProvider)
    val scope = rememberCoroutineScope()
    val previousCycle = remember { SkipCycleState() }
    val nextCycle = remember { SkipCycleState() }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        val coverH = w * CoverHeight
        val wPx = with(density) { w.toPx() }
        val center = Offset(CircleCenterX * wPx, CircleCenterY * wPx)
        val radius = CircleRadius * wPx
        val shape = remember(center, radius) {
            GenericShape { _, _ -> addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)) }
        }
        val bottom = bottomInset + 36.dp

        // dua ujung busur yang kelihatan: tempat lingkaran memotong tepi kiri dan tepi kanan layar
        val rightAngle = remember(wPx) {
            val dx = wPx - center.x
            atan2(sqrt((radius * radius - dx * dx).coerceAtLeast(0f)), dx)
        }
        val leftAngle = remember(wPx) {
            val dx = -center.x
            atan2(sqrt((radius * radius - dx * dx).coerceAtLeast(0f)), dx)
        }
        var dragProgress by remember { mutableStateOf<Float?>(null) }
        val shownProgress = dragProgress ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

        // sampul + busur seek; geser kiri/kanan di sampul ganti lagu, geser di tepi lingkaran untuk seek, ketuk untuk putar/jeda
        Box(
            Modifier
                .fillMaxWidth()
                .height(coverH)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.9f to Color.Black.copy(alpha = 0.22f),
                            1f to Color.Transparent,
                            center = center + Offset(0f, 10.dp.toPx()),
                            radius = radius * 1.06f,
                        ),
                        radius = radius * 1.06f,
                        center = center + Offset(0f, 10.dp.toPx()),
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { PlayerManager.togglePlayPause() })
                }
                // geser kiri/kanan di sampul: lagu berikutnya / sebelumnya (geser ke atas-bawah dibiarkan untuk menutup pemutar)
                .pointerInput(Unit) {
                    var travelled = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { travelled = 0f },
                        onHorizontalDrag = { _, amount -> travelled += amount },
                        onDragEnd = {
                            if (travelled > 140f) PlayerManager.previous() else if (travelled < -140f) PlayerManager.next()
                        },
                    )
                }
                // sentuh di tepi lingkaran lalu geser: seek
                .pointerInput(wPx, durationMs) {
                    val band = 56.dp.toPx()
                    fun progressAt(p: Offset): Float {
                        val angle = atan2(p.y - center.y, p.x - center.x)
                        return ((leftAngle - angle) / (leftAngle - rightAngle)).coerceIn(0f, 1f)
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val d = hypot(down.position.x - center.x, down.position.y - center.y)
                        if (durationMs > 0 && d > radius - band && d < radius + band / 2) {
                            dragProgress = progressAt(down.position)
                            down.consume()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) break
                                dragProgress = progressAt(change.position)
                                change.consume()
                            }
                            dragProgress?.let { PlayerManager.seekTo((it * durationMs).toLong()) }
                            dragProgress = null
                        }
                    }
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .drawWithContent {
                        drawContent()
                        // tepi lingkaran digelapkan sedikit supaya terlihat terangkat dari latar
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.82f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.28f),
                                center = center,
                                radius = radius,
                            ),
                            radius = radius,
                            center = center,
                        )
                    },
            ) {
                Crossfade(targetState = thumbnail, animationSpec = tween(350), label = "posterCover") { url ->
                    if (url != null) {
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            // seekbar melengkung di tepi lingkaran: jalur redup, bagian yang sudah diputar terang, titik di ujungnya
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val arcRadius = radius - 12.dp.toPx()
                val topLeft = Offset(center.x - arcRadius, center.y - arcRadius)
                val arcSize = Size(arcRadius * 2, arcRadius * 2)
                val startDeg = Math.toDegrees(rightAngle.toDouble()).toFloat()
                val spanDeg = Math.toDegrees((leftAngle - rightAngle).toDouble()).toFloat()
                val width = if (dragProgress != null) 6.dp.toPx() else 4.dp.toPx()
                drawArc(
                    color = Color.White.copy(alpha = 0.28f),
                    startAngle = startDeg, sweepAngle = spanDeg, useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = Stroke(width = width, cap = StrokeCap.Round),
                )
                val playedDeg = spanDeg * shownProgress
                drawArc(
                    color = Color.White,
                    startAngle = startDeg + spanDeg - playedDeg, sweepAngle = playedDeg, useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = Stroke(width = width, cap = StrokeCap.Round),
                )
                val knobAngle = (leftAngle - (leftAngle - rightAngle) * shownProgress)
                drawCircle(
                    color = Color.White,
                    radius = width * 1.35f,
                    center = Offset(center.x + arcRadius * kotlin.math.cos(knobAngle), center.y + arcRadius * kotlin.math.sin(knobAngle)),
                )
            }
        }

        // kata-kata: lirik besar (atau judul besar), lalu artis dan judul kecil
        val baseSize = (w.value * 0.12f).coerceIn(34f, 56f).sp
        Box(
            Modifier
                .fillMaxSize()
                .padding(
                    top = (w * 1.24f).coerceAtMost(h * 0.6f),
                    start = 28.dp,
                    end = 22.dp + PillWidth + 16.dp,
                    bottom = bottom,
                ),
        ) {
            PosterWords(lines = lines, positionMs = positionMs, title = title, artist = artist, baseSize = baseSize)
        }

        // tiga tombol kaca di kanan bawah
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = bottom),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        ) {
            PosterPill("Sebelumnya", onClick = {
                scope.launch { previousCycle.step() }
                PlayerManager.previous()
            }) { AnimatedSkipGlyph(previousCycle, backwards = true, color = Color.White, width = 26.dp) }
            PosterPill(if (isPlaying) "Jeda" else "Putar", onClick = { PlayerManager.togglePlayPause() }) {
                AnimatedPlayGlyph(playing = isPlaying, color = Color.White, height = 28.dp)
            }
            PosterPill("Berikutnya", onClick = {
                scope.launch { nextCycle.step() }
                PlayerManager.next()
            }) { AnimatedSkipGlyph(nextCycle, backwards = false, color = Color.White, width = 26.dp) }
        }

        // suka dan menu ••• di kanan atas, menu terbuka ke bawah
        Row(
            Modifier.align(Alignment.TopEnd).padding(top = topInset + 16.dp, end = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerActions(isLiked)
        }
    }
}

@Composable
private fun PosterPill(description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .width(PillWidth)
            .height(PillHeight)
            .pressShrink(source)
            .clip(RoundedCornerShape(PillWidth / 2))
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Lirik bertanda waktu untuk lagu yang sedang diputar; kosong kalau belum ada atau tidak ketemu. */
@Composable
private fun rememberPosterLyrics(
    id: String?,
    title: String?,
    artist: String?,
    durationSec: Long,
    durationMs: Long,
    provider: Any?,
): List<LyricLine> {
    var lines by remember(id) { mutableStateOf<List<LyricLine>>(emptyList()) }
    LaunchedEffect(id, provider) {
        if (id == null) return@LaunchedEffect
        lines = emptyList()
        val seconds = if (durationSec > 0) durationSec else durationMs / 1000
        val found = runCatching { LyricsRepository.lyricsFor(id, title.orEmpty(), artist.orEmpty(), seconds) }.getOrNull()
        lines = found?.synced.orEmpty()
    }
    return lines
}

private fun posterType(size: androidx.compose.ui.unit.TextUnit, weight: FontWeight) =
    TextStyle(fontFamily = InterFontFamily, fontSize = size, fontWeight = weight, letterSpacing = (-0.02).sp)

@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationApi::class)
@Composable
private fun PosterWords(
    lines: List<LyricLine>,
    positionMs: Long,
    title: String,
    artist: String,
    baseSize: androidx.compose.ui.unit.TextUnit,
) {
    val hasLyrics = lines.isNotEmpty()
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (hasLyrics) {
                val index = lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
                AnimatedContent(
                    targetState = index,
                    transitionSpec = {
                        (fadeIn(tween(380)) + slideInVertically(tween(380)) { it / 8 }) togetherWith
                            (fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it / 10 })
                    },
                    label = "posterLyric",
                ) { i ->
                    val line = lines[i.coerceIn(0, lines.lastIndex)]
                    Column(Modifier.fillMaxSize()) {
                        val sung = if (i == index) line.revealedChars(positionMs).toInt().coerceIn(0, line.text.length) else line.text.length
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = Color.White)) { append(line.text.take(sung)) }
                                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.42f))) { append(line.text.drop(sung)) }
                            },
                            style = posterType(baseSize, FontWeight.ExtraBold).copy(lineHeight = baseSize * 1.08f),
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                        lines.getOrNull(i + 1)?.let { next ->
                            Text(
                                text = next.text,
                                style = posterType(baseSize * 0.55f, FontWeight.Bold),
                                color = Color.White.copy(alpha = 0.38f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                Crossfade(targetState = title, animationSpec = tween(300), label = "posterTitle") { t ->
                    Text(
                        text = t,
                        style = posterType(baseSize, FontWeight.ExtraBold).copy(lineHeight = baseSize * 1.08f),
                        color = Color.White,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (artist.isNotBlank()) {
            Text(
                text = artist,
                style = posterType(14.sp, FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500),
            )
            Spacer(Modifier.height(3.dp))
        }
        // dengan lirik, judul kecil di bawah; tanpa lirik, judul sudah jadi kata besar jadi tidak diulang
        if (hasLyrics) {
            Text(
                text = title,
                style = posterType(20.sp, FontWeight.Bold),
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500),
            )
        }
    }
}
