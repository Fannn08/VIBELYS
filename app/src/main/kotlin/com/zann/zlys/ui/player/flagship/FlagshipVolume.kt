package com.zann.zlys.ui.player.flagship

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.zann.music.R
import com.zann.zlys.ui.player.rememberMusicVolume
import com.zann.zlys.ui.utils.rubberBand
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private val VolumeRowHeight = 28.dp
private val TrackThin = 6.5.dp
private val TrackThick = 12.dp
private val StretchMax = 26.dp
private val SpeakerGap = 10.dp
private val VolumeGlide = spring<Float>(dampingRatio = 1f, stiffness = 400f)

// the volume the way the iphone does it: a thin line that swells under the finger, stretches past its ends and springs back
@Composable
internal fun FlagshipVolume(listening: Boolean) {
    val volume = rememberMusicVolume(listening)
    val scope = rememberCoroutineScope()
    // read while drawing only, so a drag redraws the line at the screen's own rate and recomposes nothing
    val held = remember { Animatable(0f) }
    val stretch = remember { mutableFloatStateOf(0f) }
    val settle = remember { arrayOfNulls<Job>(1) }
    // the volume the line shows, so the volume keys slide it along instead of jumping it a step at a time
    val line = remember(volume) { Animatable(volume.shown) }
    LaunchedEffect(volume) {
        snapshotFlow { volume.shown }.collect { target ->
            // under the finger the line is drawn straight from the drag, so nothing needs launching on every move
            if (volume.isDragging) return@collect
            // a fresh launch per change keeps the speed it had, so holding a key glides in one go
            launch { line.animateTo(target, VolumeGlide) }
        }
    }
    val speakers = rememberSpeakerMotion(volume)
    val description = stringResource(R.string.volume)

    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(VolumeRowHeight)
            .pointerInput(volume) {
                val reach = StretchMax.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var travelled = 0f
                    // up and down is left to the player sheet; only a sideways move takes the line
                    val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        change.consume()
                        travelled = over
                    } ?: return@awaitEachGesture
                    settle[0]?.cancel()
                    scope.launch { held.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 500f)) }
                    val track = (size.width - speakersWidth(SpeakerHeight.toPx()) - SpeakerGap.toPx() * 2f).coerceAtLeast(1f)
                    // grab the line where it's drawn, even if it's still gliding after a key press
                    val start = line.value
                    fun follow() {
                        val raw = start + travelled / track
                        volume.drag(raw.coerceIn(0f, 1f))
                        val over = when {
                            raw > 1f -> (raw - 1f) * track
                            raw < 0f -> raw * track
                            else -> 0f
                        }
                        stretch.floatValue = rubberBand(over, reach)
                    }
                    follow()
                    horizontalDrag(first.id) { change ->
                        travelled += change.positionChange().x
                        change.consume()
                        follow()
                    }
                    // the line glides on from where the finger left it, onto the step the phone took
                    val lifted = volume.shown
                    scope.launch { line.snapTo(lifted) }
                    volume.release()
                    // a bouncy spring back, the way the iphone's slider snaps home
                    val from = stretch.floatValue
                    settle[0] = scope.launch {
                        animate(from, 0f, animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f)) { v, _ ->
                            stretch.floatValue = v
                        }
                    }
                    scope.launch { held.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 380f)) }
                }
            }
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(volume.shown, 0f..1f)
                setProgress { target ->
                    volume.drag(target.coerceIn(0f, 1f))
                    volume.release()
                    true
                }
            }
            .drawWithCache {
                val iconPx = SpeakerHeight.toPx()
                val quietPx = QuietSpeakerWidth * iconPx
                val loudPx = LoudSpeakerWidth * iconPx
                val gapPx = SpeakerGap.toPx()
                val reach = StretchMax.toPx()
                val body = speakerBody(iconPx)
                val stroke = waveStroke(iconPx)
                onDrawBehind {
                    val h = held.value.coerceIn(0f, 1.2f)
                    val s = stretch.floatValue
                    val pull = (abs(s) / reach).coerceIn(0f, 1f)
                    val cy = size.height / 2f
                    val left = quietPx + gapPx + minOf(s, 0f)
                    val right = size.width - loudPx - gapPx + maxOf(s, 0f)
                    // a little thinner the further it's stretched, like a band pulled tight
                    val thickness = (TrackThin.toPx() + (TrackThick.toPx() - TrackThin.toPx()) * h) * (1f - 0.18f * pull)
                    val radius = CornerRadius(thickness / 2f)
                    val top = cy - thickness / 2f
                    drawRoundRect(Color.White.copy(alpha = 0.22f + 0.08f * h), Offset(left, top), Size(right - left, thickness), radius)
                    val level = if (volume.isDragging) volume.shown else line.value
                    val filled = (right - left) * level.coerceIn(0f, 1f)
                    if (filled > 0.5f) {
                        drawRoundRect(Color.White, Offset(left, top), Size(filled.coerceAtLeast(thickness), thickness), radius)
                    }
                    val alpha = 0.6f + 0.4f * h.coerceAtMost(1f)
                    drawQuietSpeaker(
                        body, x = minOf(s, 0f) * 0.55f, cy, iconPx,
                        grow = 1f + 0.1f * h + 0.12f * if (s < 0f) pull else 0f,
                        alpha = alpha, mute = speakers.mute.value,
                    )
                    drawLoudSpeaker(
                        body, stroke, x = size.width - loudPx + maxOf(s, 0f) * 0.55f, cy, iconPx,
                        grow = 1f + 0.1f * h + 0.12f * if (s > 0f) pull else 0f,
                        alpha = alpha, level = level, echo = speakers.echo.value,
                    )
                }
            },
    )
}

// both speakers side by side, so the line knows how much of the row is its own
private fun speakersWidth(heightPx: Float): Float = (QuietSpeakerWidth + LoudSpeakerWidth) * heightPx
