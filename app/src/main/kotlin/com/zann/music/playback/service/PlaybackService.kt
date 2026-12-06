package com.zann.music.playback.service

import android.net.wifi.WifiManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.media3.cast.RemoteCastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.MediaItem
import com.google.android.gms.cast.framework.CastContext
import com.zann.music.R
import com.zann.music.data.discord.DiscordPresence
import com.zann.music.data.discord.PresenceTrack
import com.zann.music.playback.cast.CastItemConverter
import com.zann.music.playback.cast.CastProxy
import com.zann.music.playback.cast.CastSupport
import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.common.PlaybackParameters
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.zann.music.data.scrobble.Scrobbler
import com.zann.music.ui.widget.NowPlayingWidget
import com.zann.music.MainActivity
import com.zann.music.data.library.LibraryManager
import com.zann.music.data.settings.SettingsRepository
import com.zann.music.data.youtube.StreamResolver
import com.zann.music.data.youtube.SimpleItem
import com.zann.music.data.youtube.YouTubeClient
import com.zann.music.playback.MediaItems
import com.zann.music.playback.SleepTimer
import com.zann.zlys.constants.CrossfadeGaplessKey
import com.zann.zlys.constants.CrossmixAlwaysMixKey
import com.zann.zlys.constants.CrossmixLength
import com.zann.zlys.constants.CrossmixLengthKey
import com.zann.zlys.constants.CrossmixMode
import com.zann.zlys.constants.CrossmixModeKey
import com.zann.zlys.constants.CrossmixStartLatencyKey
import com.zann.zlys.constants.CrossmixStyleAuto
import com.zann.zlys.constants.CrossmixStyleKey
import com.zann.zlys.constants.CrossmixStuntsKey
import com.zann.zlys.constants.CrossmixTempoMatch
import com.zann.zlys.constants.CrossmixTempoMatchKey
import com.zann.zlys.crossmix.CrossmixAnalysisRepository
import com.zann.zlys.crossmix.CrossmixSettings
import com.zann.zlys.crossmix.CrossmixStatus
import com.zann.zlys.crossmix.CrossmixStyle
import com.zann.zlys.extensions.toEnum
import com.zann.zlys.playback.CrossmixDirector
import com.zann.zlys.playback.audio.CrossmixTransitionAudioProcessor
import com.zann.zlys.utils.AudioLabPrefsCache
import com.zann.zlys.utils.audioLabStore
import com.zann.zlys.eq.AudioLabGraph
import com.zann.zlys.eq.stage.StageOutput
import com.zann.zlys.playback.audio.AudioOutputs
import kotlinx.coroutines.flow.combine
import com.zann.music.playback.audio.OutputStatus
import com.zann.music.playback.audio.VyoraRenderersFactory
import com.zann.music.data.youtube.Loudness
import com.zann.music.playback.source.MediaCache
import com.zann.music.playback.source.YouTubeDataSource
import kotlinx.coroutines.Job
import com.zann.zlys.constants.TransportEffect
import com.zann.zlys.constants.TransportEffectKey
import com.zann.zlys.constants.TransportFadeDefaultSeconds
import com.zann.zlys.constants.TransportFadeEnabledKey
import com.zann.zlys.constants.TransportFadeMaxSeconds
import com.zann.zlys.constants.TransportFadeMinSeconds
import com.zann.zlys.constants.TransportFadeSecondsKey
import com.zann.zlys.playback.TransportFadingPlayer
import com.zann.zlys.playback.TransportTransitions
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer
    private var labOutputs: AudioOutputs? = null
    private val scope = MainScope()
    private var settingsJob: Job? = null
    private var screenOnReceiver: android.content.BroadcastReceiver? = null
    private val retriedIds = mutableSetOf<String>()
    private lateinit var crossfader: Crossfader
    private lateinit var sourceFactory: DefaultMediaSourceFactory
    private lateinit var mainListener: Player.Listener
    private val playbackAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    /** pemutar + rantai audionya + id lagu yang sedang dimainkannya (dibaca dari thread audio) */
    private class Slot(val renderers: VyoraRenderersFactory) {
        @Volatile var mediaId: String? = null
    }
    private val slots = HashMap<Player, Slot>()

    // ---- Crossmix ----
    private var transitionMode = CrossmixMode.OFF
    private var crossmixSettings = CrossmixSettings.Default
    private var crossmixGapless = true
    private var fadingPlayer: ExoPlayer? = null
    private var crossmixPairListener: Pair<ExoPlayer, Player.Listener>? = null
    private var promotingCrossmix = false
    private var crossmixDirectorInit = false
    private val crossmixAnalysisRepository by lazy {
        CrossmixAnalysisRepository(applicationContext) { YouTubeDataSource.audioFactory(this) }
    }
    private val crossmixDirector by lazy {
        crossmixDirectorInit = true
        CrossmixDirector(scope, CrossmixHost(), crossmixAnalysisRepository)
    }
    private val crossmixListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (transitionMode != CrossmixMode.CROSSMIX && !crossmixDirectorInit) return
            if (crossmixDirectorInit && events.containsAny(
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY,
                )
            ) crossmixDirector.nudge()
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                )
            ) crossmixDirector.schedule()
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK && (transitionMode == CrossmixMode.CROSSMIX || crossmixDirectorInit)) {
                crossmixDirector.onUserSeek()
            }
        }
    }
    private val listening = ListeningTracker { item, ms ->
        LibraryManager.recordPlay(item, ms)
        Scrobbler.onListened(item, ms)
    }
    private var tickerJob: Job? = null
    private var autoplayJob: Job? = null
    private val autoplayed = LinkedHashSet<String>()
    private var autoplayFailedSeed: String? = null
    private var castPlayer: RemoteCastPlayer? = null
    private var castSnapshot: QueueSnapshot? = null
    private var castPollJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    /** fade jeda, putar, dan lewati; dipakai pembungkus sesi dan tombol di aplikasi */
    private val transport by lazy { TransportTransitions({ scope }, TransportHost()) }
    /** pemutar yang dipegang sesi, tanpa pembungkus fade: dipakai untuk membandingkan dengan [player] atau pemutar cast */
    private val active: Player get() = (mediaSession?.player ?: player).let { if (it is TransportFadingPlayer) it.exoPlayer else it }
    /** pemutar lokal masuk ke sesi lewat pembungkus fade; pemutar cast tetap polos */
    private fun forSession(p: Player): Player = if (p is ExoPlayer) TransportFadingPlayer(p, transport) else p
    @Volatile private var mainMediaId: String? = null
    private var mainRenderers: VyoraRenderersFactory? = null

    private class QueueSnapshot(
        val items: List<MediaItem>,
        val index: Int,
        val positionMs: Long,
        val playWhenReady: Boolean,
        val repeatMode: Int,
    )

    // Lyric line shown on Discord: loaded per track, then followed by a light ticker while playing.
    private var presenceLyrics: com.zann.music.data.lyrics.Lyrics? = null
    private var presenceLyricsFor: String? = null
    private var presenceLyricJob: kotlinx.coroutines.Job? = null
    private var presenceLyricLine: String? = null
    private var presenceLyricPushedAt = 0L

    private fun currentLyricLine(p: Player): String? {
        val lines = presenceLyrics?.synced ?: return null
        if (lines.isEmpty() || presenceLyricsFor != p.currentMediaItem?.mediaId) return null
        val pos = p.currentPosition
        val line = lines.lastOrNull { it.timeMs <= pos } ?: return null
        // A line that ended long ago (instrumental gap) is dropped instead of hanging on the status.
        if (line.endMs > 0 && pos > line.endMs + 6_000L) return null
        return line.text.trim().takeIf { it.isNotEmpty() }
    }

    private fun syncPresenceLyrics(p: Player) {
        val item = p.currentMediaItem
        val id = item?.mediaId
        if (id == null || !SettingsRepository.current.discordPresence || !SettingsRepository.current.discordLyrics) {
            presenceLyricJob?.cancel()
            presenceLyrics = null
            presenceLyricsFor = null
            presenceLyricLine = null
            return
        }
        if (presenceLyricsFor != id) {
            presenceLyricJob?.cancel()
            presenceLyrics = null
            presenceLyricLine = null
            presenceLyricsFor = id
            val md = item.mediaMetadata
            val durationSec = (p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L) / 1000L
            presenceLyricJob = scope.launch {
                presenceLyrics = runCatching {
                    com.zann.music.data.lyrics.LyricsRepository.lyricsFor(
                        id, md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(), durationSec,
                    )
                }.getOrNull()
                while (isActive) {
                    val pl = active
                    if (pl.currentMediaItem?.mediaId != id) break
                    if (pl.isPlaying) {
                        val line = currentLyricLine(pl)
                        val now = System.currentTimeMillis()
                        // Discord rate-limits presence updates, so lines change at most every 3 s.
                        if (line != presenceLyricLine && now - presenceLyricPushedAt >= 3_000L) {
                            presenceLyricLine = line
                            presenceLyricPushedAt = now
                            pushPresence(pl)
                        }
                    }
                    delay(500L)
                }
            }
        }
    }

    private val presenceListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_PLAYBACK_STATE_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_MEDIA_METADATA_CHANGED,
                )
            ) {
                pushPresence(player)
                NowPlayingWidget.update(this@PlaybackService, player)
            }
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED) && player.isPlaying) {
                Scrobbler.nowPlaying(player.currentMediaItem?.let(MediaItems::toSimpleItem))
            }
        }
    }

    private val castListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (player === active) rememberCast(player)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = maybeAutoplay()

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) maybeAutoplay()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = holdCastLocks(playWhenReady)

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Cast playback error (${error.errorCodeName})", error)
        }
    }

    override fun onCreate() {
        super.onCreate()
        SettingsRepository.init(this)
        screenOnReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: Intent) {
                com.zann.music.ui.lockscreen.LockLyrics.onScreenOn(context)
            }
        }.also {
            androidx.core.content.ContextCompat.registerReceiver(
                this, it, android.content.IntentFilter(Intent.ACTION_SCREEN_ON), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }

        sourceFactory = DefaultMediaSourceFactory(YouTubeDataSource.audioFactory(this), com.zann.music.playback.extractor.VyoraExtractorsFactory())
        player = buildPlayer(initialMediaId = null, handleFocus = true, handleNoisy = SettingsRepository.current.pauseOnDisconnect)
        mainRenderers = slots[player]?.renderers
        AudioLabPrefsCache.ensureStarted(applicationContext.audioLabStore)
        CrossmixStatus.testHandler = { if (transitionMode == CrossmixMode.CROSSMIX) crossmixDirector.testMix() }

        mainListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = handleError(error)

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                retriedIds.clear()
                mainMediaId = mediaItem?.mediaId
                slots[player]?.mediaId = mediaItem?.mediaId
                if (!promotingCrossmix && (transitionMode == CrossmixMode.CROSSMIX || crossmixDirectorInit)) crossmixDirector.onItemChanged()
                mainRenderers?.loudness?.onTrackChanged()
                publishLoudness()
                if (!crossfader.isActive && !transport.isFading) player.volume = sleepFactor()
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) keepCurrentFirstInShuffle()
                saveQueue()
                maybeAutoplay()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) startTicker()
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
                    SleepTimer.mode.value == SleepTimer.Mode.EndOfTrack
                ) finishSleep(pause = false)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK && oldPosition.mediaItemIndex == newPosition.mediaItemIndex) {
                    if (!crossfader.isActive && !transport.isFading) player.volume = sleepFactor()
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) = maybeAutoplay()

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) maybeAutoplay()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (shuffleModeEnabled) keepCurrentFirstInShuffle()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) saveQueue()
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                    saveQueue()
                    maybeAutoplay()
                }
            }
        }
        player.addListener(mainListener)
        player.addListener(crossmixListener)
        player.addListener(presenceListener)
        player.addAnalyticsListener(outputListener)
        mainMediaId = player.currentMediaItem?.mediaId
        slots[player]?.mediaId = mainMediaId
        crossfader = Crossfader(scope, CrossfadeHost())
        listening.attach(player)

        player.setShuffleOrder(PlayNextShuffleOrder(IntArray(0)))
        restoreQueue()

        // Stage (ruang 3D) terdengar beda di headphone dan speaker, jadi ikuti perangkat keluaran
        val labStore = AudioLabGraph.get(this).store
        val outputs = AudioOutputs(this).also { it.start() }
        labOutputs = outputs
        scope.launch {
            outputs.devices.collect {
                labStore.setStageOutput(StageOutput.of(this@PlaybackService, outputs.activeDevice()))
            }
        }

        settingsJob = scope.launch {
            var autoplayWas: Boolean? = null
            var discordWas: Boolean? = null
            var focusHandled: Boolean? = null
            SettingsRepository.settings.combine(labStore.playback) { s, lab -> s to lab }.collect { (s, lab) ->
                if (discordWas != s.discordPresence) {
                    if (s.discordPresence) pushPresence(active) else DiscordPresence.stop()
                    discordWas = s.discordPresence
                }
                player.skipSilenceEnabled = s.skipSilence
                // "Tetap putar saat bermain game": jangan berhenti ketika aplikasi lain meminta fokus audio.
                if (focusHandled != !s.playDuringGames) {
                    focusHandled = !s.playDuringGames
                    player.setAudioAttributes(player.audioAttributes, !s.playDuringGames)
                }
                slots.values.forEach {
                    it.renderers.spatial.enabled = s.spatialAudio
                    it.renderers.style.style = s.soundStyle
                }
                refreshTransition()
                applyPreferredDevice(s.preferUsbDac)
                publishLoudness()
                val params = PlaybackParameters(
                    (s.playbackSpeed * s.soundStyle.speed * lab.speed).coerceIn(0.25f, 4f),
                    (s.playbackPitch * s.soundStyle.pitch * lab.pitch).coerceIn(0.25f, 4f),
                )
                if (player.playbackParameters != params) player.playbackParameters = params
                MediaCache.setMaxBytes(s.mediaCache.bytes)
                player.setHandleAudioBecomingNoisy(s.pauseOnDisconnect)
                if (crossfadeOn() && player.playWhenReady) startTicker()
                if (autoplayWas != null && autoplayWas != s.autoplay) {
                    if (s.autoplay) maybeAutoplay() else removeUpcomingAutoplay()
                }
                autoplayWas = s.autoplay
            }
        }
        scope.launch {
            applicationContext.audioLabStore.data.collect {
                labPrefs = it
                refreshTransition()
                transport.enabled = it[TransportFadeEnabledKey] ?: true
                transport.lengthMs = (it[TransportFadeSecondsKey] ?: TransportFadeDefaultSeconds)
                    .coerceIn(TransportFadeMinSeconds, TransportFadeMaxSeconds) * 1_000f
                transport.effect = it[TransportEffectKey].toEnum(TransportEffect.OFF)
            }
        }
        scope.launch {
            com.zann.music.data.local.LosslessOutput.state.collect {
                applyPreferredDevice(SettingsRepository.current.preferUsbDac)
                publishLoudness()
            }
        }
        scope.launch {
            SleepTimer.mode.collect { mode ->
                player.pauseAtEndOfMediaItems = mode == SleepTimer.Mode.EndOfTrack
                if (mode == null && !transport.isFading) player.volume = 1f
                if (mode != null) startTicker()
            }
        }

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaLibrarySession.Builder(this, forSession(player), LibraryCallback(this, scope))
            .setSessionActivity(sessionActivity)
            .build()
        setupCast()
    }

    /** satu pemutar lengkap dengan rantai audionya sendiri; pemutar utama, ekor crossfade, dan sisi masuk Crossmix semuanya lewat sini */
    private fun buildPlayer(initialMediaId: String?, handleFocus: Boolean, handleNoisy: Boolean): ExoPlayer {
        val r = VyoraRenderersFactory(this)
        val slot = Slot(r).also { it.mediaId = initialMediaId }
        r.loudness.targetGain = { loudnessGainFor(slot.mediaId) }
        r.spatial.enabled = SettingsRepository.current.spatialAudio
        r.style.style = SettingsRepository.current.soundStyle
        val p = ExoPlayer.Builder(this, r)
            .setMediaSourceFactory(sourceFactory)
            .setAudioAttributes(playbackAttributes, handleFocus)
            .setHandleAudioBecomingNoisy(handleNoisy)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        slots[p] = slot
        return p
    }

    private fun dropPlayer(p: ExoPlayer) {
        runCatching {
            p.stop()
            p.clearMediaItems()
            p.release()
        }
        slots.remove(p)?.renderers?.lab?.release()
    }

    /** urutan acak pemutar [from] disalin ke [to] supaya lagu berikutnya sama di kedua sisi */
    private fun copyPlayOrder(from: Player, to: ExoPlayer) {
        val timeline = from.currentTimeline
        if (timeline.isEmpty || timeline.windowCount != to.mediaItemCount) return
        val order = ArrayList<Int>(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET && order.size < timeline.windowCount) {
            order += index
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
        }
        if (order.size != timeline.windowCount) return
        to.setShuffleOrder(PlayNextShuffleOrder(order.toIntArray()))
    }

    private fun crossfadeOn(): Boolean =
        transitionMode == CrossmixMode.AUTO_CROSSFADE || transitionMode == CrossmixMode.MANUAL_CROSSFADE

    private fun crossfadeSeconds(manual: Float): Float =
        if (transitionMode == CrossmixMode.AUTO_CROSSFADE) 5f else manual

    private var labPrefs: androidx.datastore.preferences.core.Preferences? = null

    /** mode transisi dan pilihan Crossmix dari DataStore Audio Lab; tanpa pilihan tersimpan, saklar crossfade lama yang berlaku */
    private fun refreshTransition() {
        val prefs = labPrefs
        val saved = prefs?.get(CrossmixModeKey)?.let { name -> runCatching { CrossmixMode.valueOf(name) }.getOrNull() }
        val mode = saved ?: if (SettingsRepository.current.crossfade) CrossmixMode.MANUAL_CROSSFADE else CrossmixMode.OFF
        val settings = CrossmixSettings(
            length = prefs?.get(CrossmixLengthKey).toEnum(CrossmixLength.MEDIUM),
            tempoMatch = prefs?.get(CrossmixTempoMatchKey).toEnum(CrossmixTempoMatch.FULL),
            style = prefs?.get(CrossmixStyleKey)?.takeIf { it != CrossmixStyleAuto }
                ?.let { name -> CrossmixStyle.entries.firstOrNull { it.name == name } },
            stunts = prefs?.get(CrossmixStuntsKey) ?: true,
            alwaysMix = prefs?.get(CrossmixAlwaysMixKey) ?: true,
        )
        crossmixGapless = prefs?.get(CrossfadeGaplessKey) ?: true
        val changed = mode != transitionMode || settings != crossmixSettings
        transitionMode = mode
        crossmixSettings = settings
        if (!changed) return
        if (mode == CrossmixMode.CROSSMIX || crossmixDirectorInit) crossmixDirector.onSettingsChanged()
        if (crossfadeOn() && player.playWhenReady) startTicker()
    }

    /** apa yang dibutuhkan fade jeda/putar/lewati dari layanan: pemutar saat ini, volume, dan kapan fade tidak boleh jalan */
    private inner class TransportHost : TransportTransitions.Host {
        override val player: ExoPlayer get() = this@PlaybackService.player

        override fun processorFor(player: ExoPlayer): CrossmixTransitionAudioProcessor? = slots[player]?.renderers?.crossmix

        override fun targetVolume(): Float = sleepFactor()

        // tidak saat cast, saat Crossmix/crossfade jalan, atau saat pemutar lama masih memudar: semuanya mengatur volume sendiri
        override fun canFade(): Boolean =
            active === this@PlaybackService.player && !crossfader.isActive && fadingPlayer == null &&
                !(crossmixDirectorInit && crossmixDirector.isTransitioning)

        override fun beatMsFor(mediaId: String?): Double? =
            mediaId?.let { crossmixAnalysisRepository.cached(it)?.bpm }?.takeIf { it in 40f..240f }?.let { 60_000.0 / it }
    }

    /** Crossfade biasa (Auto/Manual) memakai mesin pemutar kedua yang sama dengan Crossmix. */
    private inner class CrossfadeHost : Crossfader.Host {
        private val crossmixHost = CrossmixHost()
        override val currentPlayer: ExoPlayer get() = player
        override fun createIncoming(index: Int, positionMs: Long, parameters: PlaybackParameters): ExoPlayer =
            crossmixHost.createIncoming(index, positionMs, parameters)
        override fun promote(incoming: ExoPlayer, outgoing: ExoPlayer) = crossmixHost.swapIn(incoming, outgoing)
        override fun release(outgoing: ExoPlayer) = crossmixHost.release(outgoing)
        override fun targetVolume(): Float = sleepFactor()
        override fun isGaplessNext(player: Player): Boolean {
            val current = player.currentMediaItem?.mediaMetadata?.albumTitle?.toString()?.takeIf { it.isNotBlank() } ?: return false
            val next = player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET } ?: return false
            return current == player.getMediaItemAt(next).mediaMetadata.albumTitle?.toString()
        }
    }

    /** Menjalankan peralihan Crossmix: pemutar baru memegang antrean, lalu diserahkan ke sesi saat siap. */
    private inner class CrossmixHost : CrossmixDirector.Host {
        override val currentPlayer: ExoPlayer get() = player

        override fun processorFor(player: Player): CrossmixTransitionAudioProcessor? = slots[player]?.renderers?.crossmix

        override fun createIncoming(index: Int, positionMs: Long, parameters: PlaybackParameters): ExoPlayer {
            val items = List(player.mediaItemCount) { player.getMediaItemAt(it) }
            val incoming = buildPlayer(items.getOrNull(index)?.mediaId, handleFocus = false, handleNoisy = false)
            incoming.setMediaItems(items, index, positionMs)
            copyPlayOrder(player, incoming)
            incoming.repeatMode = player.repeatMode
            incoming.shuffleModeEnabled = player.shuffleModeEnabled
            // tempo diatur sebelum apa pun diputar: mengubahnya belakangan menguras rantai audio dan memotong transisi
            incoming.playbackParameters = parameters
            incoming.volume = sleepFactor()
            runCatching { incoming.setPreferredAudioDevice(preferredUsb) }
            incoming.playWhenReady = false
            // belum di-prepare di sini: direktur mempersenjatai prosesornya dulu
            return incoming
        }

        override fun promote(incoming: ExoPlayer, outgoing: ExoPlayer) {
            crossfader.cancel()
            swapIn(incoming, outgoing)
        }

        /** pemutar masuk jadi pemutar utama dan sesi; dipakai Crossmix dan crossfade biasa */
        fun swapIn(incoming: ExoPlayer, outgoing: ExoPlayer) {
            fadingPlayer = outgoing
            outgoing.removeListener(mainListener)
            outgoing.removeListener(crossmixListener)
            outgoing.removeListener(presenceListener)
            outgoing.removeAnalyticsListener(outputListener)
            // sisi keluar tidak boleh melanjutkan ke lagu berikutnya sendiri
            outgoing.pauseAtEndOfMediaItems = true
            // fokus audio: sisi keluar melepas dulu sebelum sisi masuk meminta, supaya yang memudar tidak diminta berhenti
            outgoing.setAudioAttributes(playbackAttributes, false)
            outgoing.setHandleAudioBecomingNoisy(false)

            val s = SettingsRepository.current
            player = incoming
            mainRenderers = slots[incoming]?.renderers
            incoming.setAudioAttributes(playbackAttributes, !s.playDuringGames)
            incoming.setHandleAudioBecomingNoisy(s.pauseOnDisconnect)
            incoming.skipSilenceEnabled = s.skipSilence
            incoming.addListener(mainListener)
            incoming.addListener(crossmixListener)
            incoming.addListener(presenceListener)
            incoming.addAnalyticsListener(outputListener)
            listening.attach(incoming)

            crossmixPairListener?.let { (p, l) -> runCatching { p.removeListener(l) } }
            val pairedOutgoing = outgoing
            val pairListener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (!(crossfader.isActive || (crossmixDirectorInit && crossmixDirector.isTransitioning)) || fadingPlayer !== pairedOutgoing) {
                        incoming.removeListener(this)
                        return
                    }
                    // jeda dan lanjut keduanya bersama; sisi keluar yang sudah habis tetap diam
                    if (isPlaying) {
                        val finished = pairedOutgoing.playbackState == Player.STATE_ENDED ||
                            (pairedOutgoing.duration > 0 && pairedOutgoing.currentPosition >= pairedOutgoing.duration - 250)
                        if (!finished) pairedOutgoing.play()
                    } else {
                        pairedOutgoing.pause()
                    }
                }
            }
            incoming.addListener(pairListener)
            crossmixPairListener = incoming to pairListener

            mediaSession?.let { if (active === outgoing) it.player = forSession(incoming) }
            incoming.volume = if (crossfader.isActive) 0f else sleepFactor()

            // yang dijalankan tiap pergantian lagu (loudness, antrean, simpan) untuk lagu yang kini diputar,
            // yang dicapai pemutar ini lewat seek sebelum menjadi milik sesi
            promotingCrossmix = true
            try {
                mainListener.onMediaItemTransition(incoming.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            } finally {
                promotingCrossmix = false
            }
            pushPresence(incoming)
            NowPlayingWidget.update(this@PlaybackService, incoming)
        }

        override fun release(outgoing: ExoPlayer) {
            crossmixPairListener?.let { (p, l) -> runCatching { p.removeListener(l) } }
            crossmixPairListener = null
            dropPlayer(outgoing)
            if (fadingPlayer === outgoing) fadingPlayer = null
        }

        override fun discard(incoming: ExoPlayer) {
            dropPlayer(incoming)
        }

        override fun crossmixBlocker(hasCustomTransition: Boolean): String? = when {
            transitionMode != CrossmixMode.CROSSMIX -> "Transition is not set to Crossmix"
            crossfader.isActive -> "A plain crossfade is running"
            player.repeatMode == Player.REPEAT_MODE_ONE -> "Repeat one plays the song straight round"
            active !== player -> "Casting: Crossmix waits until you're back"
            SleepTimer.mode.value == SleepTimer.Mode.EndOfTrack -> "The sleep timer stops after this song"
            SettingsRepository.current.skipSilence -> "Skip silence is on, it moves the song's timing"
            else -> null
        }

        // dengan album tanpa jeda, lagu dari satu album dicek apakah mengalir ke lagu berikutnya;
        // direktur hanya memutarnya lurus bila audionya memang menyambung
        override fun albumOf(index: Int): String? {
            if (!crossmixGapless || index !in 0 until player.mediaItemCount) return null
            return player.getMediaItemAt(index).mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }
        }

        override fun onStatus(status: String) = CrossmixStatus.publishStatus(status)

        override fun nextIndex(): Int =
            if (player.repeatMode == Player.REPEAT_MODE_ONE) player.currentMediaItemIndex else player.nextMediaItemIndex

        override fun nextIndexAfter(index: Int): Int {
            if (player.repeatMode == Player.REPEAT_MODE_ONE) return index
            val timeline = player.currentTimeline
            if (timeline.isEmpty || index !in 0 until timeline.windowCount) return C.INDEX_UNSET
            return timeline.getNextWindowIndex(index, player.repeatMode, player.shuffleModeEnabled)
        }

        // lirik bertanda waktu menunjukkan di mana suara masuk; diubah ke bentuk LRC untuk planner
        override suspend fun lyrics(item: MediaItem): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val md = item.mediaMetadata
            val seconds = md.extras?.getLong(MediaItems.EXTRA_DURATION_SEC, 0L) ?: 0L
            val found = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                runCatching {
                    com.zann.music.data.lyrics.LyricsRepository.lyricsFor(
                        item.mediaId, md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(), seconds,
                    )
                }.getOrNull()
            } ?: return@withContext null
            if (!found.isSynced) return@withContext null
            found.synced.joinToString("\n") {
                java.lang.String.format(java.util.Locale.ROOT, "[%02d:%02d.%02d]%s", it.timeMs / 60_000, it.timeMs / 1_000 % 60, it.timeMs % 1_000 / 10, it.text)
            }
        }

        override fun baseParameters(): PlaybackParameters = player.playbackParameters

        override fun onMixingChanged(mixing: Boolean) = CrossmixStatus.publishMixing(mixing)

        override fun settings(): CrossmixSettings = crossmixSettings

        override fun learnedStartLatencyMs(): Double? =
            AudioLabPrefsCache.snapshot.value[CrossmixStartLatencyKey]?.toDouble()

        override fun onStartLatencyLearned(ms: Double) =
            AudioLabPrefsCache.set(applicationContext.audioLabStore, CrossmixStartLatencyKey, ms.toFloat())
    }

    private fun setupCast() {
        if (!CastSupport.hasPlayServices(this)) return
        val task = runCatching { CastContext.getSharedInstance(this, ContextCompat.getMainExecutor(this)) }
            .onFailure { Log.w(TAG, "Cast framework unavailable", it) }
            .getOrNull() ?: return
        task.addOnSuccessListener { _ ->
            if (mediaSession == null) return@addOnSuccessListener
            val cp = RemoteCastPlayer.Builder(this)
                .setMediaItemConverter(CastItemConverter { id -> CastProxy.urlFor(id) })
                .build()
            cp.addListener(presenceListener)
            cp.addListener(castListener)
            cp.setSessionAvailabilityListener(object : SessionAvailabilityListener {
                override fun onCastSessionAvailable() = switchTo(cp)
                override fun onCastSessionUnavailable() = switchTo(player)
            })
            castPlayer = cp
            CastSupport.publish(true, null)
            if (cp.isCastSessionAvailable) switchTo(cp)
        }.addOnFailureListener { Log.w(TAG, "Cast framework unavailable", it) }
    }

    private fun switchTo(target: Player) {
        val session = mediaSession ?: return
        val previous = active
        if (previous === target) return
        listening.attach(target)
        val toCast = target !== player
        if (crossmixDirectorInit) crossmixDirector.onSettingsChanged()
        val snapshot = if (toCast) snapshotOf(previous) else castSnapshot ?: snapshotOf(previous)
        if (toCast) {
            runCatching { CastProxy.start(this) }.onFailure { Log.e(TAG, "Cast proxy failed", it) }
            crossfader.cancel()
            transport.cancel()
            player.pause()
            player.volume = 1f
        } else {
            castPollJob?.cancel()
            castPollJob = null
            holdCastLocks(false)
            runCatching { previous.stop() }
            CastProxy.stop()
        }
        session.player = forSession(target)
        if (snapshot.items.isNotEmpty()) {
            target.setMediaItems(snapshot.items, snapshot.index.coerceIn(0, snapshot.items.lastIndex), snapshot.positionMs)
            target.repeatMode = snapshot.repeatMode
            target.playWhenReady = snapshot.playWhenReady
            target.prepare()
        }
        castSnapshot = null
        if (toCast) {
            rememberCast(target)
            holdCastLocks(snapshot.playWhenReady)
            castPollJob = scope.launch {
                while (isActive) {
                    delay(2_000)
                    if (active === target) rememberCast(target)
                }
            }
        } else {
            saveQueue()
        }
        val device = if (toCast) {
            runCatching { CastSupport.context(this)?.sessionManager?.currentCastSession?.castDevice?.friendlyName }.getOrNull()
                ?: getString(R.string.cast_device_fallback)
        } else null
        CastSupport.publish(true, device)
        pushPresence(target)
    }

    private fun snapshotOf(p: Player): QueueSnapshot = QueueSnapshot(
        items = List(p.mediaItemCount) { p.getMediaItemAt(it) },
        index = p.currentMediaItemIndex.coerceAtLeast(0),
        positionMs = p.currentPosition.coerceAtLeast(0L),
        playWhenReady = p.playWhenReady,
        repeatMode = p.repeatMode,
    )

    private fun rememberCast(p: Player) {
        if (p.mediaItemCount == 0) return
        castSnapshot = snapshotOf(p)
    }

    @Suppress("DEPRECATION")
    private fun holdCastLocks(hold: Boolean) {
        val casting = active !== player
        if (hold && casting) {
            if (wakeLock == null) {
                wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VYORA:cast")
                    .apply { setReferenceCounted(false) }
            }
            if (wifiLock == null) {
                wifiLock = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager)
                    .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "VYORA:cast")
                    .apply { setReferenceCounted(false) }
            }
            runCatching { wakeLock?.acquire(4 * 60 * 60 * 1000L) }
            runCatching { wifiLock?.acquire() }
        } else {
            runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
            runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        }
    }

    private fun pushPresence(p: Player) {
        if (p !== active) return
        val item = p.currentMediaItem
        val playing = p.playWhenReady &&
            (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING)
        val paused = !p.playWhenReady && p.playbackState != Player.STATE_IDLE && p.playbackState != Player.STATE_ENDED
        // Status "sedang mendengarkan" untuk profil (sendiri dan teman).
        val meta = item?.mediaMetadata
        val hasTrack = item != null && (playing || paused)
        com.zann.music.data.profile.ListeningPresence.update(
            title = if (hasTrack) meta?.title?.toString() else null,
            artist = if (hasTrack) meta?.artist?.toString() else null,
            artwork = if (hasTrack) meta?.artworkUri?.toString() else null,
            playing = playing,
        )
        if (item == null || (!playing && !paused)) {
            presenceLyricJob?.cancel()
            presenceLyricsFor = null
            presenceLyrics = null
            presenceLyricLine = null
            DiscordPresence.update(null)
            return
        }
        syncPresenceLyrics(p)
        val md = item.mediaMetadata
        val now = System.currentTimeMillis()
        val started = now - p.currentPosition.coerceAtLeast(0L)
        val duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0 }
            ?: (md.extras?.getLong(MediaItems.EXTRA_DURATION_SEC, 0L) ?: 0L) * 1000L
        val id = item.mediaId
        val youtube = com.zann.music.data.youtube.SimpleItem.isYouTubeId(id)
        val soundCloud = com.zann.music.data.youtube.SimpleItem.isSoundCloudId(id)
        // Only public artwork goes to Discord: server cover URLs carry credentials and local covers are content://
        // URIs. A photo the person picked for a song (file://, see SongOverrides) is theirs to show.
        val artwork = md.artworkUri?.toString()?.takeIf {
            ((youtube || soundCloud) && it.startsWith("https://")) ||
                (it.startsWith("file:") && com.zann.music.data.library.SongOverrides.get(id)?.cover == it)
        }
        DiscordPresence.update(
            PresenceTrack(
                title = md.title?.toString().orEmpty().ifBlank { id },
                artist = md.artist?.toString().orEmpty(),
                album = md.albumTitle?.toString().orEmpty(),
                startedAt = started,
                endsAt = if (duration > 0) started + duration else 0L,
                artworkUrl = artwork,
                youtubeId = id.takeIf { youtube },
                soundCloudUrl = com.zann.music.data.youtube.SimpleItem.playbackUrl(id).takeIf { soundCloud },
                paused = paused,
                lyric = presenceLyricLine,
            )
        )
    }

    /**
     * Sound Check's gain for [mediaId]: YouTube's loudness figure turned into a bounded linear gain, or
     * exactly 1 when it is off, the phone speaker is playing and the user asked to leave it alone there,
     * or nothing is known about the track. Runs on the audio thread — only reads volatile state.
     */
    private fun loudnessGainFor(mediaId: String?): Float {
        val db = loudnessDbFor(mediaId) ?: return 1f
        return Loudness.gainFor(db)
    }

    private fun loudnessDbFor(mediaId: String?): Double? {
        val s = SettingsRepository.current
        if (!s.loudnessNormalization) return null
        if (s.loudnessOffOnSpeaker &&
            com.zann.music.data.local.LosslessOutput.state.value.via == com.zann.music.data.local.LosslessOutput.Kind.SPEAKER
        ) return null
        val id = mediaId?.takeIf { SimpleItem.isYouTubeId(it) } ?: return null
        return StreamResolver.loudnessDbFor(id)
    }

    private fun publishLoudness() {
        val db = loudnessDbFor(mainMediaId)
        OutputStatus.publishLoudness(db?.let { (-it).coerceIn(-15.0, 3.0).toFloat() })
    }

    private var preferredUsb: android.media.AudioDeviceInfo? = null

    /** Prefer USB DAC: pin the player to an attached USB output; let Android choose again once it is gone. */
    private fun applyPreferredDevice(prefer: Boolean) {
        val usb = if (prefer) com.zann.music.data.local.LosslessOutput.usbDevice() else null
        if (usb?.id == preferredUsb?.id) return
        preferredUsb = usb
        runCatching { player.setPreferredAudioDevice(usb) }.onFailure { Log.w(TAG, "Preferred device not applied", it) }
    }

    private val outputListener = object : androidx.media3.exoplayer.analytics.AnalyticsListener {
        override fun onAudioTrackInitialized(
            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
            audioTrackConfig: androidx.media3.exoplayer.audio.AudioSink.AudioTrackConfig,
        ) = OutputStatus.publishSink(audioTrackConfig.encoding, audioTrackConfig.sampleRate, audioTrackConfig.offload)

        override fun onAudioTrackReleased(
            eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
            audioTrackConfig: androidx.media3.exoplayer.audio.AudioSink.AudioTrackConfig,
        ) = OutputStatus.clearSink()
    }

    private fun handleError(error: PlaybackException) {
        val item = player.currentMediaItem
        val id = item?.mediaId.orEmpty()
        Log.e(TAG, "Playback error on item $id (${error.errorCodeName})", error)

        val http = generateSequence(error as Throwable) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        if (http != null && (http.responseCode == 403 || http.responseCode == 410) && id !in retriedIds) {
            retriedIds += id
            (YouTubeDataSource.videoIdOf(item?.localConfiguration?.uri) ?: id).let(StreamResolver::invalidate)
            player.seekTo(player.currentMediaItemIndex, player.currentPosition)
            player.prepare()
            player.play()
            return
        }

        val offline = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        if (offline) return

        if (SettingsRepository.current.skipUnavailable && player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.prepare()
            player.play()
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                val busy = tick()
                if (!busy) break
                delay(if (crossfader.isActive || sleepFactor() < 1f) 50L else 250L)
            }
            tickerJob = null
        }
    }

    private fun tick(): Boolean {
        val mode = SleepTimer.mode.value
        if (mode is SleepTimer.Mode.At && SleepTimer.remainingMs() == 0L) {
            finishSleep(pause = true)
            return false
        }
        if (!player.playWhenReady && !crossfader.isActive) return mode != null
        val s = SettingsRepository.current
        val outer = sleepFactor()
        crossfader.tick(
            enabled = crossfadeOn() && mode != SleepTimer.Mode.EndOfTrack && active === player && !transport.isFading,
            seconds = crossfadeSeconds(s.crossfadeSeconds),
            gaplessAlbums = crossmixGapless,
        )
        // selama crossfade, rampa milik Crossfader yang mengatur volume kedua pemutar
        if (!crossfader.isActive && !transport.isFading) player.volume = outer
        return crossfadeOn() || mode != null || crossfader.isActive
    }

    private fun sleepFactor(): Float = when (val mode = SleepTimer.mode.value) {
        is SleepTimer.Mode.At -> ((SleepTimer.remainingMs() ?: 0L).toFloat() / SleepTimer.FADE_MS).coerceIn(0f, 1f)
        SleepTimer.Mode.EndOfTrack -> {
            val d = player.duration
            if (d == C.TIME_UNSET || d < SleepTimer.FADE_MS * 2) 1f
            else ((d - player.currentPosition).toFloat() / SleepTimer.FADE_MS).coerceIn(0f, 1f)
        }
        null -> 1f
    }

    private fun finishSleep(pause: Boolean) {
        crossfader.cancel()
        if (pause) active.pause()
        SleepTimer.cancel()
        player.pauseAtEndOfMediaItems = false
        player.volume = 1f
        if (!pause && player.hasNextMediaItem()) player.seekToNextMediaItem()
    }

    private fun maybeAutoplay() {
        val player = active
        if (!SettingsRepository.current.autoplay) return
        if (player.repeatMode != Player.REPEAT_MODE_OFF || player.mediaItemCount == 0) return
        if (autoplayJob?.isActive == true) return
        val timeline = player.currentTimeline
        val shuffle = player.shuffleModeEnabled
        var left = 0
        var index = player.currentMediaItemIndex
        while (left <= AUTOPLAY_WHEN_LEFT) {
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
            if (index == C.INDEX_UNSET) break
            left++
        }
        if (left > AUTOPLAY_WHEN_LEFT) return
        val lastIndex = timeline.getLastWindowIndex(shuffle).takeIf { it != C.INDEX_UNSET } ?: return
        // Radio needs a YouTube seed; for a queue of device files use the last streamed song, if any.
        val queueSeed = (lastIndex downTo 0).asSequence()
            .map { player.getMediaItemAt(it) }
            .firstOrNull { it.mediaId.isNotBlank() && SimpleItem.isYouTubeId(it.mediaId) } ?: return
        val tail = (lastIndex downTo maxOf(0, lastIndex - 6)).mapNotNull { MediaItems.toSimpleItem(player.getMediaItemAt(it)) }
            .asReversed().let { listOfNotNull(MediaItems.toSimpleItem(queueSeed)) + it }
        val seeds = com.zann.music.data.library.Recommend.seeds(
            queueTail = tail,
            recent = LibraryManager.recentSongs.value,
            liked = LibraryManager.likedSongs.value,
        ).filter { it.id != autoplayFailedSeed }
        val seed = seeds.firstOrNull() ?: return

        autoplayJob = scope.launch {
            val s = SettingsRepository.current
            val existing = (0 until player.mediaItemCount).mapNotNull { MediaItems.toSimpleItem(player.getMediaItemAt(it)) }
            val inQueue = existing.mapTo(HashSet()) { it.id }
            val exclude = if (s.dontRepeatSuggestions) inQueue + autoplayed else inQueue
            // Hanya lagu yang memang dikenal pengguna (antrean, favorit, riwayat, playlist) yang boleh masuk otomatis.
            // Lagu radio asing tidak lagi dipakai sebagai cadangan.
            val known = buildSet {
                existing.forEach { add(it.id) }
                LibraryManager.likedSongs.value.forEach { add(it.id) }
                LibraryManager.recentSongs.value.forEach { add(it.id) }
                LibraryManager.playlists.value.forEach { pl -> pl.songs.forEach { add(it.id) } }
            }
            var picks = emptyList<SimpleItem>()
            // An exhausted or failing station falls through to the next seed instead of ending playback.
            for (candidate in seeds) {
                val songs = YouTubeClient.radio(candidate.id).getOrNull().orEmpty().filter { it.id in known }
                if (songs.isEmpty()) continue
                val orderedExisting = existing.filter { it.id != candidate.id } + candidate
                picks = com.zann.music.data.library.Recommend.extend(
                    existing = orderedExisting,
                    candidates = songs,
                    limit = AUTOPLAY_BATCH,
                    songsOnly = s.preferSongsOverVideos,
                    exclude = exclude,
                )
                if (picks.isNotEmpty()) break
            }
            if (picks.isEmpty()) {
                autoplayFailedSeed = seed.id
                return@launch
            }
            autoplayFailedSeed = null
            if (!SettingsRepository.current.autoplay || player.mediaItemCount == 0) return@launch
            picks.forEach { autoplayed += it.id }
            while (autoplayed.size > 500) autoplayed.remove(autoplayed.first())
            val ended = player.playbackState == Player.STATE_ENDED
            val firstNew = player.mediaItemCount
            player.addMediaItems(picks.map { MediaItems.from(it, autoplay = true) })
            if (ended) {
                player.seekTo(firstNew, 0L)
                player.prepare()
                player.play()
            }
        }
    }

    private fun removeUpcomingAutoplay() {
        autoplayJob?.cancel()
        val current = player.currentMediaItemIndex
        for (i in player.mediaItemCount - 1 downTo 0) {
            if (i != current && i > current && MediaItems.isAutoplay(player.getMediaItemAt(i))) player.removeMediaItem(i)
        }
    }

    private fun keepCurrentFirstInShuffle() {
        if (!player.shuffleModeEnabled || player.mediaItemCount < 2) return
        val current = player.currentMediaItemIndex
        if (player.currentTimeline.getFirstWindowIndex(true) == current) return
        player.setShuffleOrder(PlayNextShuffleOrder.startingWith(current, player.mediaItemCount))
    }

    private fun saveQueue() {
        val count = player.mediaItemCount
        if (count == 0) {
            QueueStore.clear(this)
            return
        }
        val items = List(count) { player.getMediaItemAt(it) }
        QueueStore.save(this, items, player.currentMediaItemIndex, player.currentPosition.coerceAtLeast(0L))
    }

    private fun restoreQueue() {
        if (player.mediaItemCount > 0) return
        val saved = QueueStore.load(this) ?: return
        player.setMediaItems(saved.items, saved.index, saved.positionMs)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || !SettingsRepository.current.backgroundPlayback || SettingsRepository.current.stopOnClose) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        listening.detach()
        saveQueue()
        settingsJob?.cancel()
        screenOnReceiver?.let { runCatching { unregisterReceiver(it) } }
        transport.cancel()
        crossfader.release()
        if (crossmixDirectorInit) {
            crossmixDirector.release()
            crossmixAnalysisRepository.release()
        }
        CrossmixStatus.testHandler = null
        fadingPlayer?.let { dropPlayer(it) }
        fadingPlayer = null
        slots.values.toList().forEach { it.renderers.lab.release() }
        scope.cancel()
        labOutputs?.release()
        presenceLyricJob?.cancel()
        DiscordPresence.stop()
        holdCastLocks(false)
        CastProxy.stop()
        castPlayer?.let {
            it.setSessionAvailabilityListener(null)
            it.removeListener(castListener)
            it.removeListener(presenceListener)
            it.release()
        }
        castPlayer = null
        CastSupport.publish(false, null)
        NowPlayingWidget.update(this, null)
        mediaSession?.run {
            release()
            mediaSession = null
        }
        player.release()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "VYORA-Service"
        private const val AUTOPLAY_WHEN_LEFT = 2
        private const val AUTOPLAY_BATCH = 15
    }
}
