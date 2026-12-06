@file:OptIn(UnstableApi::class)

package com.zann.music.data.room.watch

import android.content.Context
import android.view.SurfaceView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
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
 * Tautan langsung: semua video https publik. HLS (.m3u8, juga siaran langsung) lewat modul HLS; berkas biasa
 * (.mp4 .mov .webm .mkv .ts .3gp .flv, audio) dan tautan tanpa ekstensi lewat sumber progresif, yang mengenali
 * formatnya dari isi berkas. Jenis tautan ditentukan [DirectStreamProbe]. DASH (.mpd) belum didukung.
 *
 * Halaman web (https apa saja yang bukan video): [WebStreamSniffer] membukanya di WebView tersembunyi, mencegat
 * jaringannya, dan mengembalikan URL stream asli + header `Referer` / `User-Agent` (dan `Origin` / `Cookie`) yang
 * diteruskan ke [DefaultHttpDataSource.Factory.setDefaultRequestProperties] supaya server sumber tidak membalas 403.
 * Tiap perangkat (Host dan penonton) mencari stream-nya sendiri karena URL stream sering terikat IP / token.
 * Kalau tautan yang dikira video langsung ternyata gagal diputar, sniffer dicoba satu kali sebagai cadangan.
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
    private val probe: suspend (url: String) -> DirectStreamProbe.Kind = { DirectStreamProbe.probe(it) },
    private val sniff: suspend (pageUrl: String) -> WebStreamSniffer.Result? = { WebStreamSniffer.sniff(context.applicationContext, it) },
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

    /** Sumber yang sedang dimuat: dipakai untuk mencoba sniffer sebagai cadangan kalau pemutaran langsung gagal. */
    private var curKind: WatchKind? = null
    private var curUrl: String = ""
    private var sniffTried = false

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                _status.update {
                    it.copy(
                        buffering = state == Player.STATE_BUFFERING,
                        ended = state == Player.STATE_ENDED,
                    )
                }
                refreshTimeline()
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                refreshTimeline()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (_status.value.loading) return // niat selama memuat diatur lewat play()/pause()
                _status.update { it.copy(playWhenReady = playWhenReady) }
            }

            override fun onPlayerError(error: PlaybackException) {
                // Tautan "langsung" yang ternyata dilindungi / halaman web: coba cari stream aslinya satu kali.
                if (curKind == WatchKind.DIRECT && !sniffTried && !released && !_status.value.loading &&
                    DirectStreamProbe.fromExtension(curUrl) == null
                ) {
                    resniffCurrent()
                    return
                }
                _status.update { it.copy(error = WatchPlayerError.PLAYBACK_FAILED, buffering = false) }
            }
        })
    }

    /** Durasi dan status siaran langsung, dibaca ulang tiap timeline / status pemutar berubah (HLS baru tahu durasi setelah dimuat). */
    private fun refreshTimeline() {
        if (released) return
        val live = player.isCurrentMediaItemLive
        val d = player.duration.takeIf { it != C.TIME_UNSET && it > 0L && !live } ?: 0L
        _status.update { it.copy(durationMs = if (live) 0L else if (d > 0L) d else it.durationMs, isLive = live) }
    }

    override fun load(key: String, kind: WatchKind, url: String, startMs: Long, playWhenReady: Boolean) {
        if (released) return
        loadJob?.cancel()
        beforePlay()
        player.stop()
        player.clearMediaItems()
        pendingStartMs = startMs.coerceAtLeast(0L)
        curKind = kind
        curUrl = url
        sniffTried = false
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

    /** Cadangan: pemutaran langsung gagal, cari stream asli lewat [WebStreamSniffer] lalu putar ulang dari posisi terakhir. */
    private fun resniffCurrent() {
        sniffTried = true
        val resumeAt = player.currentPosition.coerceAtLeast(0L)
        loadJob?.cancel()
        player.stop()
        player.clearMediaItems()
        pendingStartMs = resumeAt
        _status.update { it.copy(loading = true, buffering = false, error = null, ended = false) }
        loadJob = scope.launch {
            val source = try {
                sniffedSource(curUrl)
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

    /** Buka halaman web di WebView tersembunyi, tangkap stream aslinya, lalu bangun sumber media dengan header dari browser. */
    private suspend fun sniffedSource(pageUrl: String): MediaSource {
        sniffTried = true
        val found = sniff(pageUrl) ?: throw IllegalStateException("tidak ada stream video yang ditemukan di halaman ini")
        val factory = DefaultMediaSourceFactory(DefaultDataSource.Factory(app, httpFactory(found.headers, found.userAgent)))
        return if (found.isHls) {
            factory.createMediaSource(MediaItem.Builder().setUri(found.url).setMimeType(MimeTypes.APPLICATION_M3U8).build())
        } else {
            factory.createMediaSource(MediaItem.fromUri(found.url))
        }
    }

    /**
     * Sumber data HTTP bersama: izinkan pengalihan antar-protokol, batas waktu wajar, dan User-Agent yang diterima CDN.
     * [headers] (mis. `Referer`, `Origin`, `Cookie` hasil [WebStreamSniffer]) dikirim di setiap permintaan, termasuk segmen HLS.
     */
    private fun httpFactory(headers: Map<String, String> = emptyMap(), userAgent: String = DEFAULT_UA) = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(12_000)
        .setReadTimeoutMs(20_000)
        .setUserAgent(userAgent)
        .setDefaultRequestProperties(headers)

    private suspend fun buildSource(kind: WatchKind, url: String): MediaSource = when (kind) {
        WatchKind.YOUTUBE -> {
            val id = WatchSources.youtubeId(url) ?: throw IllegalArgumentException("bukan tautan YouTube")
            val (streamUrl, headers) = resolveYoutube(id)
            val http = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setDefaultRequestProperties(headers)
            ProgressiveMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(streamUrl))
        }
        WatchKind.DIRECT -> {
            val factory = DefaultMediaSourceFactory(DefaultDataSource.Factory(app, httpFactory()))
            when (probe(url)) {
                DirectStreamProbe.Kind.HLS ->
                    factory.createMediaSource(MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build())
                DirectStreamProbe.Kind.PROGRESSIVE -> factory.createMediaSource(MediaItem.fromUri(url))
                // Halaman web biasa: cari alamat video aslinya lewat WebView tersembunyi.
                DirectStreamProbe.Kind.NOT_MEDIA -> sniffedSource(url)
                DirectStreamProbe.Kind.UNSUPPORTED -> throw IllegalArgumentException("format DASH / Smooth Streaming belum didukung")
            }
        }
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

    override fun bufferedMs(): Long {
        val st = _status.value
        return if (released || st.loading || st.loadedKey == null || st.isLive) 0L else player.bufferedPosition.coerceAtLeast(0L)
    }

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

    private companion object {
        const val DEFAULT_UA = "Mozilla/5.0 (Linux; Android) VIBELYS-Nobar"
    }
}
