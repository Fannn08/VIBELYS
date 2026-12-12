package com.zann.music.feature.vsocial

import android.content.Context
import android.view.SurfaceView
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.zann.engine.stream.choose
import com.zann.engine.stream.chooseVideo
import com.zann.music.R
import com.zann.music.graph
import com.zann.music.data.room.watch.WatchClock
import com.zann.music.data.room.watch.WatchCommand
import com.zann.music.data.room.watch.WatchKind
import com.zann.music.data.room.watch.WatchSources
import com.zann.music.data.room.watch.WatchState
import com.zann.music.data.room.watch.WatchSync
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel

/** Pemutar video nobar. YouTube dan tautan langsung sama-sama lewat ExoPlayer. */
private interface NobarPlayer {
    val view: View
    var failed: Boolean
    fun load(url: String, startMs: Long, play: Boolean)
    fun play()
    fun pause()
    fun seek(ms: Long)
    fun stop()
    /** (posisi ms, berniat memutar, sedang sibuk) */
    suspend fun snapshot(): Triple<Long, Boolean, Boolean>
    fun release()
}

private class DirectPlayer(context: Context) : NobarPlayer {
    private val exo = ExoPlayer.Builder(context).build()
    override var failed = false
    override val view: View = SurfaceView(context).also { exo.setVideoSurfaceView(it) }

    init {
        exo.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failed = true }
        })
    }

    override fun load(url: String, startMs: Long, play: Boolean) {
        failed = false
        exo.setMediaItem(MediaItem.fromUri(url), startMs)
        exo.playWhenReady = play
        exo.prepare()
    }

    override fun play() { exo.play() }
    override fun pause() { exo.pause() }
    override fun seek(ms: Long) { exo.seekTo(ms) }
    override fun stop() { exo.stop() }
    override suspend fun snapshot() = Triple(exo.currentPosition, exo.playWhenReady, exo.playbackState != Player.STATE_READY)
    override fun release() { exo.release() }
}

/**
 * YouTube lewat ExoPlayer, seperti VIBELYS 2.1.17: URL stream asli di-resolve sendiri (bukan IFrame/WebView, yang memberi
 * layar hitam bila penyematan ditolak). Trek video H.264 (maks 720p) dan audio digabung lewat [MergingMediaSource].
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private class YouTubePlayer(private val context: Context) : NobarPlayer {
    private val exo = ExoPlayer.Builder(context).build()
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    private var job: kotlinx.coroutines.Job? = null
    @Volatile private var resolving = false
    override var failed = false
    override val view: View = SurfaceView(context).also { exo.setVideoSurfaceView(it) }

    init {
        exo.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), false)
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failed = true }
        })
    }

    override fun load(url: String, startMs: Long, play: Boolean) {
        val id = WatchSources.youtubeId(url) ?: return
        failed = false
        job?.cancel()
        resolving = true
        exo.stop()
        job = scope.launch {
            try {
                val set = kotlinx.coroutines.withTimeout(25_000) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.zann.engine.stream.StreamResolver(context.graph.youtube.innerTube).resolve(id)
                    }
                }
                val audio = set.choose(preferOpus = false) ?: error("no audio")
                val video = set.chooseVideo(720)
                val http = androidx.media3.datasource.DefaultHttpDataSource.Factory().setUserAgent(set.userAgent).setAllowCrossProtocolRedirects(true)
                val factory = androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(http)
                val audioSource = factory.createMediaSource(MediaItem.fromUri(audio.url))
                val source = if (video != null) {
                    androidx.media3.exoplayer.source.MergingMediaSource(factory.createMediaSource(MediaItem.fromUri(video.url)), audioSource)
                } else audioSource
                exo.setMediaSource(source, startMs)
                exo.playWhenReady = play
                exo.prepare()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            } finally {
                resolving = false
            }
        }
    }

    override fun play() { exo.play() }
    override fun pause() { exo.pause() }
    override fun seek(ms: Long) { exo.seekTo(ms) }
    override fun stop() { job?.cancel(); resolving = false; exo.stop() }
    override suspend fun snapshot() = Triple(exo.currentPosition, exo.playWhenReady, resolving || exo.playbackState != Player.STATE_READY)
    override fun release() { job?.cancel(); scope.cancel(); exo.release() }
}

@Composable
internal fun VsNobarPanel(roomId: String, watch: WatchState?, isHost: Boolean, onChanged: (WatchState?) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val tasks = rememberCoroutineScope()
    var link by remember(roomId) { mutableStateOf("") }
    var message by remember(roomId) { mutableStateOf<Int?>(null) }
    var player by remember(roomId) { mutableStateOf<NobarPlayer?>(null) }
    var picking by remember(roomId) { mutableStateOf(false) }

    fun send(c: WatchCommand) {
        tasks.launch {
            val r = VsRoomApi.watch(context, roomId, c)
            if (r.ok) { message = null; onChanged(r.value!!.watch) } else message = R.string.nb_bad
        }
    }

    if (watch != null) {
        key(watch.kind) {
            val current = remember { if (watch.kind == WatchKind.YOUTUBE) YouTubePlayer(context) else DirectPlayer(context) }
            DisposableEffect(current) {
                player = current
                onDispose { player = null; current.release() }
            }
            val latest by rememberUpdatedState(watch)
            val host by rememberUpdatedState(isHost)
            LaunchedEffect(current) {
                var loaded: String? = null
                var lastSeq = -1L
                var lastSeek = 0L
                var lastSync = 0L
                while (true) {
                    val state = latest
                    val (pos, playing, busy) = current.snapshot()
                    val now = WatchClock.now()
                    val steps = WatchSync.reconcile(state, now, WatchSync.PlayerSnapshot(loaded, pos, playing, busy), lastSeek, lastSeq)
                    for (step in steps) when (step) {
                        WatchSync.Step.Stop -> current.stop()
                        is WatchSync.Step.Load -> { current.load(step.state.url, step.startMs, step.state.playing); loaded = step.state.sourceKey; lastSeek = now }
                        WatchSync.Step.Play -> current.play()
                        WatchSync.Step.Pause -> current.pause()
                        // host adalah sumber posisi: ia hanya melompat karena perintah baru
                        is WatchSync.Step.SeekTo -> if (!host || state.seq != lastSeq) { current.seek(step.ms); lastSeek = now }
                    }
                    val steady = state.seq == lastSeq
                    lastSeq = state.seq
                    if (current.failed) message = R.string.nb_error
                    if (host && steady && state.playing && playing && !busy && pos > 0 && now - lastSync >= WatchSync.HOST_SYNC_MS) {
                        lastSync = now
                        VsRoomApi.watch(context, roomId, WatchCommand.Sync(pos))
                    }
                    delay(1_000)
                }
            }
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
                AndroidView({ current.view }, Modifier.fillMaxSize())
            }
        }
        if (watch.title.isNotBlank()) Text(watch.title, color = p.muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
    }

    if (picking) VsNobarPicker(
        onDismiss = { picking = false },
        onPick = { v ->
            picking = false
            val url = "https://www.youtube.com/watch?v=${v.id}"
            val parsed = WatchSources.parse(url)
            send(
                WatchCommand.Load(
                    parsed?.kind ?: WatchKind.YOUTUBE, parsed?.url ?: url, v.title.take(120),
                    channel = v.channel, channelAvatar = v.channelAvatar.orEmpty(),
                ),
            )
        },
    )

    message?.let { Text(stringResource(it), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
    if (!isHost) return

    fun at(offset: Long, then: (Long) -> Unit) {
        tasks.launch { then(((player?.snapshot()?.first ?: 0L) + offset).coerceAtLeast(0L)) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (watch != null) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (watch.playing) Pill(stringResource(R.string.nb_pause)) { at(0) { send(WatchCommand.Pause(it)) } }
            else Pill(stringResource(R.string.nb_play)) { at(0) { send(WatchCommand.Play(it)) } }
            Pill("-10s", strong = false) { at(-10_000) { send(WatchCommand.Seek(it)) } }
            Pill("+10s", strong = false) { at(10_000) { send(WatchCommand.Seek(it)) } }
            Pill(stringResource(R.string.nb_stop), strong = false) { send(WatchCommand.Clear) }
        }
        Row { Pill(stringResource(R.string.nbp_pick)) { picking = true } }
        Row {
            BasicTextField(
                value = link, onValueChange = { link = it }, singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = 14.sp), cursorBrush = SolidColor(p.accent),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surfaceHigh).padding(horizontal = 12.dp, vertical = 9.dp)) {
                        if (link.isEmpty()) Text(stringResource(R.string.nb_link), color = p.faint, fontSize = 13.sp, maxLines = 1)
                        inner()
                    }
                },
            )
            Pill(stringResource(R.string.nb_load)) {
                val parsed = WatchSources.parse(link)
                if (parsed == null) message = R.string.nb_bad
                else { link = ""; send(WatchCommand.Load(parsed.kind, parsed.url, parsed.suggestedTitle)) }
            }
        }
    }
}
