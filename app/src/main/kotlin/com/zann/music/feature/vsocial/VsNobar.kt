package com.zann.music.feature.vsocial

import android.content.Context
import android.view.SurfaceView
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.zann.engine.model.SearchFilter
import com.zann.engine.model.Track
import com.zann.engine.model.pick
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
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.zann.music.graph
import com.zann.music.playback.RangedDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import com.zann.music.R
import com.zann.music.data.room.watch.WatchClock
import com.zann.music.data.room.watch.WatchCommand
import com.zann.music.data.room.watch.WatchKind
import com.zann.music.data.room.watch.WatchSources
import com.zann.music.data.room.watch.WatchState
import com.zann.music.data.room.watch.WatchSync
import com.zann.music.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
        exo.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), false)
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
 * YouTube seperti di 2.1.17: stream video dan suara diambil langsung (bukan IFrame, yang ditolak YouTube di WebView
 * dan membuat layar hitam), lalu digabung dan diputar ExoPlayer. Tiap perangkat mengambil stream-nya sendiri.
 */
@OptIn(UnstableApi::class)
private class YouTubePlayer(private val context: Context) : NobarPlayer {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val exo = ExoPlayer.Builder(app).build()
    private var job: Job? = null
    @Volatile private var resolving = false
    override var failed = false
    override val view: View = SurfaceView(context).also { exo.setVideoSurfaceView(it) }

    init {
        // fokus audio dipegang LiveKit untuk voice; kalau pemutar ini ikut meminta, keduanya bisa saling menjeda
        exo.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), false)
        exo.setHandleAudioBecomingNoisy(false)
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failed = true }
        })
    }

    private fun source(url: String, agent: String): MediaSource {
        val http = OkHttpDataSource.Factory(app.graph.http).setUserAgent(agent)
        return ProgressiveMediaSource.Factory(RangedDataSource.Factory(http)).createMediaSource(MediaItem.fromUri(url))
    }

    override fun load(url: String, startMs: Long, play: Boolean) {
        val id = WatchSources.youtubeId(url) ?: run { failed = true; return }
        failed = false
        resolving = true
        job?.cancel()
        job = scope.launch {
            try {
                val yt = app.graph.youtube
                val (video, videoAgent) = withContext(Dispatchers.IO) { yt.videoStream(id, 720) } ?: run { failed = true; return@launch }
                val set = withContext(Dispatchers.IO) { yt.stream(id) }
                val audio = set.formats.firstOrNull { it.mimeType.startsWith("audio/mp4") } ?: set.formats.firstOrNull()
                val merged: MediaSource =
                    if (audio == null) source(video.url, videoAgent)
                    else MergingMediaSource(source(video.url, videoAgent), source(audio.url, set.userAgent))
                exo.setMediaSource(merged, startMs)
                exo.playWhenReady = play
                exo.prepare()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                android.util.Log.w("VibelysNobar", "youtube stream of $id failed", e)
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
        NobarSearch { video -> send(WatchCommand.Load(WatchKind.YOUTUBE, "https://www.youtube.com/watch?v=" + video.videoId, video.title.take(120))) }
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

/** Cari video YouTube untuk host (tanpa menempel tautan): kolom cari, lalu daftar hasil bergambar. */
@Composable
private fun NobarSearch(onPick: (Track) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val tasks = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun run() {
        val q = query.trim()
        if (q.isEmpty() || busy) return
        busy = true
        tasks.launch {
            results = runCatching {
                withContext(Dispatchers.IO) {
                    context.graph.youtube.search(q, SearchFilter.VIDEOS, withLogin = false).shelves.flatMap { it.items }.filterIsInstance<Track>().filter { !it.isEpisode }.take(12)
                }
            }.getOrDefault(emptyList())
            busy = false
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            BasicTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = 14.sp), cursorBrush = SolidColor(p.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { run() }),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surfaceHigh).padding(horizontal = 12.dp, vertical = 9.dp)) {
                        if (query.isEmpty()) Text(stringResource(R.string.nb_search), color = p.faint, fontSize = 13.sp, maxLines = 1)
                        inner()
                    }
                },
            )
            Pill(stringResource(if (busy) R.string.nb_searching else R.string.nb_search_go)) { run() }
        }
        val list = results
        if (list != null && list.isEmpty() && !busy) Text(stringResource(R.string.nb_none), color = p.muted, fontSize = 13.sp)
        list?.forEach { t ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(t); results = null; query = "" }.padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AsyncImage(
                    model = t.thumbnails.pick(240)?.url, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(p.surfaceHigh),
                )
                Column(Modifier.weight(1f)) {
                    Text(t.title, color = p.text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(t.artists.firstOrNull()?.name, t.plays).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
