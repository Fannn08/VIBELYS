package com.zann.vibelys

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

/**
 * The song's clock: the one place the position of the song is kept for the screen. Every lyric style is a function of [positionMs],
 * so a seek, a pause or a new song puts every word exactly where the music is. Since stage 2 the position is the real one: it is
 * read from the [SongPlayer] on every frame, so the words follow the sound and not a timer of their own.
 */
@Stable
class SongClock(private val player: SongPlayer, fallbackDurationMs: Long) {
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(fallbackDurationMs)
        private set
    var playing by mutableStateOf(false)
        private set

    // After a seek the player may still report the old position for a moment; a few frames of the new one are kept instead.
    private var hold = 0

    internal fun poll() {
        playing = player.playing
        val d = player.durationMs
        if (d > 0L && d != durationMs) durationMs = d
        if (hold > 0) {
            hold--
            return
        }
        positionMs = player.positionMs.coerceIn(0L, durationMs)
    }

    fun seekTo(ms: Long) {
        val target = ms.coerceIn(0L, durationMs)
        player.seekTo(target)
        positionMs = target
        hold = 10
    }

    fun toggle() {
        if (player.playing) {
            player.pause()
        } else {
            if (positionMs >= durationMs - 300L) seekTo(0L)
            player.play()
        }
        playing = player.playing
    }
}

@Composable
fun rememberSongClock(player: SongPlayer, fallbackDurationMs: Long): SongClock {
    val clock = remember(player) { SongClock(player, fallbackDurationMs) }
    LaunchedEffect(clock) {
        while (true) {
            withFrameNanos { }
            clock.poll()
        }
    }
    return clock
}
