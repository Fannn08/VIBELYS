@file:OptIn(UnstableApi::class)

package com.zann.music.data.room.watch

import android.content.Context
import android.view.SurfaceView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.zann.music.data.youtube.StreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Pemutar nobar berbasis Media3/ExoPlayer. Dimiliki [com.zann.music.ui.screens.room.RoomSession] (level aplikasi),
 * bukan layar, jadi video/suara tetap jalan saat layar room dicutkan jadi mini-bar. Layar hanya "menempelkan"
 * SurfaceView lewat [attachVideo] / [detachVideo].
 *
 * YouTube: hanya stream progresif (video+audio dalam satu berkas, tanpa penggabungan).
 * Tautan langsung: .mp4/.webm/.m3u8 (HLS) dst. lewat DefaultMediaSourceFactory.
 *
 * Audio memakai USAGE_MEDIA tanpa audio focus: fokus sudah dipegang LiveKit untuk voice chat, dan
 * kalau pemutar ini ikut meminta fokus keduanya bisa saling menjeda.
 *
 * @param beforePlay dipanggil setiap nobar mulai dimuat; pasang untuk menjeda musik aplikasi.
 */
class ExoWatchPlayer(
    context: Context,
    private val beforePlay: () -> Unit = {},
    private val resolveYoutube: suspend (videoId: String) -> Pair<String, Map<String, String>> = { id ->
        withContext(Dispatchers.IO) { StreamResolver.resolveMuxed(id).let { it.url to it.headers } }
    },
) : WatchPlayer {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val player: ExoPlayer = ExoPlayer.Builder(app)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            /* handleAudioFocus = */ false,
        )
        // Cabut headset tidak boleh menjeda sendiri: penonton harus tetap ikut Host.
        .setHandleAudioBecomingNoisy(false)
        .build()

    private val _status = MutableStateFlow(WatchPlayerStatus())
    override val status: StateFlow<WatchPlayerStatus> = _status.asStateFlow()

    private var loadJob: Job? = null
    private var pendingStartMs = 0L
    private var released = false

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                _status.update {
                    it.copy(
                        buffering = state == Player.STATE_BUFFERING,
                        ended = state == Player.STATE_ENDED,
                        durationMs = player.duration.takeIf { d -> d != C.TIME_UNSET && d > 0 } ?: it.durationMs,
                    )
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (_status.value.loading) return // niat selama memuat diatur lewat play()/pause()
                _status.update { it.copy(playWhenReady = playWhenReady) }
            }

            override fun onPlayerError(error: PlaybackException) {
                _status.update { it.copy(error = WatchPlayerError.PLAYBACK_FAILED, buffering = false) }
            }
        })
    }

    override fun load(key: String, kind: WatchKind, url: String, startMs: Long, playWhenReady: Boolean) {
        if (released) return
        loadJob?.cancel()
        beforePlay()
        player.stop()
        player.clearMediaItems()
        pendingStartMs = startMs.coerceAtLeast(0L)
        _status.value = WatchPlayerStatus(loadedKey = key, loading = true, playWhenReady = playWhenReady)
        loadJob = scope.launch {
            val source = try {
                buildSource(kind, url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.update { it.copy(loading = false, error = WatchPlayerError.RESOLVE_FAILED) }
                return@launch
            }
            player.setMediaSource(source, pendingStartMs)
            player.playWhenReady = _status.value.playWhenReady
            player.prepare()
            _status.update { it.copy(loading = false) }
        }
    }

    private suspend fun buildSource(kind: WatchKind, url: String): MediaSource = when (kind) {
        WatchKind.YOUTUBE -> {
            val id = WatchSources.youtubeId(url) ?: throw IllegalArgumentException("bukan tautan YouTube")
            val (streamUrl, headers) = resolveYoutube(id)
            val http = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setDefaultRequestProperties(headers)
            ProgressiveMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(streamUrl))
        }
        WatchKind.DIRECT -> DefaultMediaSourceFactory(app).createMediaSource(MediaItem.fromUri(url))
    }

    override fun play() {
        if (_status.value.loadedKey == null) return
        _status.update { it.copy(playWhenReady = true) }
        if (!_status.value.loading) player.playWhenReady = true
    }

    override fun pause() {
        if (_status.value.loadedKey == null) return
        _status.update { it.copy(playWhenReady = false) }
        if (!_status.value.loading) player.playWhenReady = false
    }

    override fun seekTo(ms: Long) {
        val target = ms.coerceAtLeast(0L)
        if (_status.value.loading) {
            pendingStartMs = target
        } else if (_status.value.loadedKey != null) {
            player.seekTo(target)
            _status.update { it.copy(ended = false) }
        }
    }

    override fun positionMs(): Long =
        if (_status.value.loading) pendingStartMs else player.currentPosition.coerceAtLeast(0L)

    override fun stop() {
        loadJob?.cancel()
        if (released) return
        player.stop()
        player.clearMediaItems()
        _status.value = WatchPlayerStatus()
    }

    override fun release() {
        if (released) return
        released = true
        loadJob?.cancel()
        scope.cancel()
        player.release()
        _status.value = WatchPlayerStatus()
    }

    override fun attachVideo(view: SurfaceView) {
        if (!released) player.setVideoSurfaceView(view)
    }

    override fun detachVideo(view: SurfaceView) {
        if (!released) player.clearVideoSurfaceView(view)
    }
}
