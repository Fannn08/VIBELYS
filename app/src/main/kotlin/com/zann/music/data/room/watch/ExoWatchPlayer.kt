@file:OptIn(UnstableApi::class)

package com.zann.music.data.room.watch

import android.content.Context
import android.net.Uri
import android.view.SurfaceView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.zann.music.data.youtube.AdaptiveStreams
import com.zann.music.data.youtube.StreamResolver
import com.zann.music.data.youtube.YoutubeDashManifest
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
 * YouTube: utamanya adaptif. Trek video-only (360p..1080p) + audio dari NewPipe disusun jadi manifes DASH buatan sendiri
 * ([YoutubeDashManifest]); semua trek video ada di satu grup, jadi TrackSelector ([DefaultTrackSelector]) bisa memilih
 * resolusi (Auto = ABR, atau dikunci lewat [TrackSelectionOverride]; lihat [setQuality]). Kalau trek adaptif tidak lengkap
 * atau gagal diputar, otomatis kembali ke stream progresif gabungan (video+audio satu berkas, 360p / kadang 720p).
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
    private val resolveAdaptive: suspend (videoId: String) -> AdaptiveStreams? = { id ->
        withContext(Dispatchers.IO) { StreamResolver.resolveAdaptive(id) }
    },
    private val resolveLive: suspend (videoId: String) -> Pair<String, Map<String, String>>? = { id ->
        withContext(Dispatchers.IO) { StreamResolver.resolveLive(id)?.let { it.url to it.headers } }
    },
) : WatchPlayer {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** TrackSelector pemutar: dasar pemilihan resolusi (Auto / kunci trek) lewat [applyQuality]. */
    private val trackSelector = DefaultTrackSelector(app)

    private val prefs by lazy { app.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    /** Kualitas pilihan perangkat ini; diingat antar video dan antar sesi. */
    private var chosenQuality: WatchQuality = WatchQuality.of(runCatching { prefs.getString(KEY_QUALITY, null) }.getOrNull())

    private val player: ExoPlayer = ExoPlayer.Builder(app)
        .setTrackSelector(trackSelector)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            /* handleAudioFocus = */ false,
        )
        // Cabut headset tidak boleh menjeda sendiri: penonton harus tetap ikut Host.
        .setHandleAudioBecomingNoisy(false)
        .build()

    private val _status = MutableStateFlow(WatchPlayerStatus(quality = chosenQuality))
    override val status: StateFlow<WatchPlayerStatus> = _status.asStateFlow()

    private var loadJob: Job? = null
    private var pendingStartMs = 0L
    private var released = false

    /** YouTube siaran langsung (HLS): posisi mengikuti tepi siaran, bukan posisi Host. */
    private var youtubeLive = false

    /** Sumber yang sedang dimuat: dipakai untuk mencoba sniffer sebagai cadangan kalau pemutaran langsung gagal. */
    private var curKind: WatchKind? = null
    private var curUrl: String = ""
    private var sniffTried = false

    /** YouTube: sedang memutar manifes adaptif (true) atau stream gabungan (false). Gagal adaptif -> gabungan, sekali. */
    private var usingAdaptive = false
    private var muxedTried = false

    /** Grup trek video sumber yang sedang diputar (yang paling banyak trek), untuk [TrackSelectionOverride]. */
    private var videoGroup: Tracks.Group? = null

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
                // Siaran langsung tertinggal terlalu jauh (mis. sempat dijeda): loncat ke tepi siaran.
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && !released) {
                    player.seekToDefaultPosition()
                    player.prepare()
                    return
                }
                // Tautan "langsung" yang ternyata dilindungi / halaman web: coba cari stream aslinya satu kali.
                if (curKind == WatchKind.DIRECT && !sniffTried && !released && !_status.value.loading &&
                    DirectStreamProbe.fromExtension(curUrl) == null
                ) {
                    resniffCurrent()
                    return
                }
                // YouTube adaptif gagal (mis. URL trek terpisah ditolak): kembali ke stream gabungan satu kali.
                if (curKind == WatchKind.YOUTUBE && usingAdaptive && !muxedTried && !released && !_status.value.loading) {
                    fallbackToMuxed()
                    return
                }
                _status.update { it.copy(error = WatchPlayerError.PLAYBACK_FAILED, buffering = false) }
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshTracks(tracks)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val h = WatchQualityPicker.heightOf(videoSize.width, videoSize.height)
                _status.update { it.copy(videoHeight = h) }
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

    /** Trek video yang tersedia dibaca ulang tiap daftar trek berubah (sumber baru dimuat, atau ABR / override berpindah). */
    private fun refreshTracks(tracks: Tracks) {
        if (released) return
        val group = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }.maxByOrNull { it.length }
        videoGroup = group
        val rungs = if (group == null) emptyList() else (0 until group.length).filter { group.isTrackSupported(it) }.map { i ->
            val f = group.getTrackFormat(i)
            VideoRung(i, WatchQualityPicker.heightOf(f.width, f.height), f.bitrate.coerceAtLeast(0))
        }
        _status.update { it.copy(rungs = rungs) }
        applyQuality()
    }

    /**
     * Terapkan [quality] ke TrackSelector. Auto = hapus override video (ABR bebas). Pilihan lain = kunci satu trek
     * ([WatchQualityPicker.pick]). Aman dipanggil berulang: parameter hanya diganti kalau berubah, jadi tidak ada
     * putaran `onTracksChanged` tak berujung.
     */
    private fun applyQuality() {
        if (released) return
        val group = videoGroup
        val current = player.trackSelectionParameters
        val builder = current.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        val pick = if (group != null) WatchQualityPicker.pick(_status.value.rungs, chosenQuality) else null
        if (group != null && pick != null) builder.addOverride(TrackSelectionOverride(group.mediaTrackGroup, pick.index))
        val next = builder.build()
        if (next != current) player.trackSelectionParameters = next
    }

    override fun setQuality(quality: WatchQuality) {
        if (released || chosenQuality == quality) return
        chosenQuality = quality
        runCatching { prefs.edit().putString(KEY_QUALITY, quality.key).apply() }
        _status.update { it.copy(quality = quality) }
        applyQuality()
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
        usingAdaptive = false
        muxedTried = false
        youtubeLive = false
        videoGroup = null
        _status.value = WatchPlayerStatus(loadedKey = key, loading = true, playWhenReady = playWhenReady, quality = chosenQuality)
        loadJob = scope.launch {
            val source = try {
                buildSource(kind, url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.update { it.copy(loading = false, error = WatchPlayerError.RESOLVE_FAILED) }
                return@launch
            }
            if (youtubeLive) player.setMediaSource(source) else player.setMediaSource(source, pendingStartMs)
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

    /** Cadangan YouTube: manifes adaptif gagal diputar, putar ulang dari posisi terakhir lewat stream gabungan. */
    private fun fallbackToMuxed() {
        muxedTried = true
        usingAdaptive = false
        val resumeAt = player.currentPosition.coerceAtLeast(0L)
        val id = WatchSources.youtubeId(curUrl)
        loadJob?.cancel()
        player.stop()
        player.clearMediaItems()
        pendingStartMs = resumeAt
        _status.update { it.copy(loading = true, buffering = false, error = null, ended = false, rungs = emptyList(), videoHeight = 0) }
        loadJob = scope.launch {
            val source = try {
                muxedSource(id ?: throw IllegalArgumentException("bukan tautan YouTube"))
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

    private suspend fun buildSource(kind: WatchKind, url: String): MediaSource {
        return when (kind) {
        WatchKind.YOUTUBE -> {
            val id = WatchSources.youtubeId(url) ?: throw IllegalArgumentException("bukan tautan YouTube")
            // Siaran langsung diputar lewat manifes HLS; video biasa lanjut ke jalur di bawah.
            val live = try {
                resolveLive(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (live != null) {
                youtubeLive = true
                val factory = DefaultMediaSourceFactory(DefaultDataSource.Factory(app, httpFactory(live.second)))
                return factory.createMediaSource(MediaItem.Builder().setUri(live.first).setMimeType(MimeTypes.APPLICATION_M3U8).build())
            }
            // Adaptif dulu (pemilih kualitas bekerja); kalau tidak lengkap / gagal disusun, stream gabungan seperti dulu.
            val adaptive = try {
                adaptiveSource(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            usingAdaptive = adaptive != null
            adaptive ?: muxedSource(id)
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
    }

    /** Stream progresif gabungan (video+audio satu URL): satu kualitas, paling kompatibel. */
    private suspend fun muxedSource(id: String): MediaSource {
        val (streamUrl, headers) = resolveYoutube(id)
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(headers)
        return ProgressiveMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(streamUrl))
    }

    /** Sumber DASH adaptif dari trek terpisah YouTube, atau null kalau trek tidak lengkap. Manifes diurai di perangkat. */
    private suspend fun adaptiveSource(id: String): MediaSource? {
        val a = resolveAdaptive(id) ?: return null
        val mpd = YoutubeDashManifest.build(a.durationMs, a.video, a.audio)
        val manifest = withContext(Dispatchers.Default) {
            DashManifestParser().parse(Uri.parse("https://www.youtube.com/"), mpd.byteInputStream(Charsets.UTF_8))
        }
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(20_000)
            .setDefaultRequestProperties(a.headers)
        return DashMediaSource.Factory(http).createMediaSource(manifest)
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
        // Siaran langsung: sinkron posisi Host diabaikan, kalau tidak penonton terus meloncat.
        if (youtubeLive) return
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
        videoGroup = null
        usingAdaptive = false
        youtubeLive = false
        _status.value = WatchPlayerStatus(quality = chosenQuality)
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
        const val PREFS = "nobar_player"
        const val KEY_QUALITY = "quality"
    }
}
