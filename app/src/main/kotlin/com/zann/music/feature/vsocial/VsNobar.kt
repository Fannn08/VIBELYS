package com.zann.music.feature.vsocial

import android.content.Context
import android.view.SurfaceView
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.zann.engine.model.SearchFilter
import com.zann.engine.model.Track
import com.zann.engine.model.pick
import androidx.compose.foundation.border
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.withStyle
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
    /** Durasi video (ms); 0 kalau belum diketahui atau siaran langsung. */
    fun durationMs(): Long
    /** Batas tinggi video (p). Hanya YouTube yang bisa memilih; tautan langsung memakai file apa adanya. */
    val supportsQuality: Boolean
    var quality: Int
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
    override fun durationMs(): Long = exo.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
    override val supportsQuality = false
    override var quality = 0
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
    private var lastUrl: String? = null
    override val supportsQuality = true
    override var quality = 720
        set(value) {
            if (field == value) return
            field = value
            // muat ulang di posisi sekarang dengan batas tinggi yang baru
            val url = lastUrl ?: return
            load(url, exo.currentPosition, exo.playWhenReady)
        }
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
        lastUrl = url
        job?.cancel()
        job = scope.launch {
            try {
                val yt = app.graph.youtube
                val (video, videoAgent) = withContext(Dispatchers.IO) { yt.videoStream(id, quality) } ?: run { failed = true; return@launch }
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
    override fun durationMs(): Long = exo.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
    override fun release() { job?.cancel(); scope.cancel(); exo.release() }
}

@Composable
internal fun VsNobarPanel(roomId: String, watch: WatchState?, isHost: Boolean, chat: List<VsRoomMsg>, onChanged: (WatchState?) -> Unit) {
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
            NobarScreen(
                player = current, title = watch.title, isHost = isHost, failed = message == R.string.nb_error,
                chat = chat, liveId = if (watch.kind == WatchKind.YOUTUBE) WatchSources.youtubeId(watch.url) else null,
                onPlay = { tasks.launch { send(WatchCommand.Play(current.snapshot().first)) } },
                onPause = { tasks.launch { send(WatchCommand.Pause(current.snapshot().first)) } },
                onSeek = { ms -> send(WatchCommand.Seek(ms.coerceAtLeast(0L))) },
                onRetry = { message = null; tasks.launch { send(WatchCommand.Play(current.snapshot().first)) } },
            )
        }
    }

    message?.let { Text(stringResource(it), color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
    if (!isHost) return

    fun at(offset: Long, then: (Long) -> Unit) {
        tasks.launch { then(((player?.snapshot()?.first ?: 0L) + offset).coerceAtLeast(0L)) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (watch != null) Row { Pill(stringResource(R.string.nb_stop), strong = false) { send(WatchCommand.Clear) } }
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

private fun fmt(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    val h = t / 3600; val m = (t % 3600) / 60; val sec = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

private tailrec fun Context.activity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.activity()
    else -> null
}

/**
 * Pemutar Nobar seperti 2.1.17: sudut membulat, ketuk untuk menampilkan kontrol (hilang sendiri setelah 3 detik),
 * pemutar tengah besar diapit mundur/maju 10 detik, waktu "0:06 / 5:25", seekbar tipis, dan layar penuh miring.
 * Hanya host yang bisa memutar, menjeda, dan menggeser; ketuk dua kali di kiri/kanan = loncat 10 detik.
 */
@Composable
private fun NobarScreen(player: NobarPlayer, title: String, isHost: Boolean, failed: Boolean, chat: List<VsRoomMsg>, liveId: String?, onPlay: () -> Unit, onPause: () -> Unit, onSeek: (Long) -> Unit, onRetry: () -> Unit) {
    var full by remember { mutableStateOf(false) }
    if (full) {
        val context = LocalContext.current
        DisposableEffect(Unit) {
            val a = context.activity()
            val before = a?.requestedOrientation
            a?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            onDispose { if (a != null && before != null) a.requestedOrientation = before }
        }
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { full = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                NobarSurface(player, title, isHost, failed, true, chat, liveId, { full = false }, onPlay, onPause, onSeek, onRetry, Modifier.fillMaxSize())
            }
        }
    } else {
        NobarSurface(
            player, title, isHost, failed, false, chat, liveId, { full = true }, onPlay, onPause, onSeek, onRetry,
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp)),
        )
    }
}

@Composable
private fun NobarSurface(
    player: NobarPlayer, title: String, isHost: Boolean, failed: Boolean, fullscreen: Boolean, chat: List<VsRoomMsg>, liveId: String?,
    onToggleFull: () -> Unit, onPlay: () -> Unit, onPause: () -> Unit, onSeek: (Long) -> Unit, onRetry: () -> Unit, modifier: Modifier,
) {
    val p = LocalPalette.current
    var pos by remember { mutableStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    var duration by remember { mutableStateOf(0L) }
    var controls by remember { mutableStateOf(true) }
    var nonce by remember { mutableStateOf(0) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var quality by remember(player) { mutableStateOf(player.quality) }
    var qMenu by remember { mutableStateOf(false) }
    var pinned by remember { mutableStateOf(false) }
    var source by remember { mutableStateOf(0) } // 0 = chat room, 1 = live chat YouTube
    LaunchedEffect(player) {
        while (true) {
            val (a, b, c) = player.snapshot()
            pos = a; playing = b; busy = c; duration = player.durationMs()
            delay(400)
        }
    }
    LaunchedEffect(controls, nonce, playing, drag, qMenu) {
        if (controls && playing && drag == null && !qMenu) { delay(3_000); controls = false; qMenu = false }
    }
    val shown = drag?.let { (it * duration).toLong() } ?: pos
    val pad = if (fullscreen) 20.dp else 10.dp

    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { player.view.also { v -> (v.parent as? android.view.ViewGroup)?.removeView(v) } },
            modifier = Modifier.fillMaxSize(),
        )
        // lapisan sentuh: ketuk = tampil/sembunyi kontrol; ketuk dua kali = loncat 10 detik (host)
        Box(
            Modifier.fillMaxSize().pointerInput(isHost, duration) {
                detectTapGestures(
                    onTap = { controls = !controls; nonce++ },
                    onDoubleTap = { o -> if (isHost && duration > 0) { onSeek((pos + if (o.x < size.width / 2f) -10_000L else 10_000L).coerceIn(0L, duration)); controls = true; nonce++ } },
                )
            },
        )
        if (busy && !failed) CircularProgressIndicator(Modifier.size(32.dp), color = Color.White, strokeWidth = 3.dp)
        if (failed) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.nb_error), color = Color.White, fontSize = 14.sp)
            if (isHost) Pill(stringResource(R.string.nb_retry)) { onRetry() }
        }
        if (!controls && duration > 0 && !failed) NobarSeek(pos, duration, false, false, {}, {}, Modifier.align(Alignment.BottomCenter))

        if (fullscreen) NobarFloatingChat(chat, liveId, source, pinned, Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = if (controls) 72.dp else 20.dp))
        androidx.compose.animation.AnimatedVisibility(visible = controls, enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().aspectRatio(if (fullscreen) 12f else 6f).align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))))
                Box(Modifier.fillMaxWidth().aspectRatio(if (fullscreen) 8f else 4f).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))))
                Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 14.dp, vertical = if (fullscreen) 18.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = Color.White, fontSize = if (fullscreen) 16.sp else 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("NOBAR", color = p.accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 8.dp))
                }
                Row(Modifier.align(Alignment.TopEnd).padding(top = if (fullscreen) 52.dp else 38.dp, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (fullscreen) {
                        NobarChip(stringResource(R.string.nb_chat), pinned) { pinned = !pinned; nonce++ }
                        if (liveId != null) NobarChip(stringResource(if (source == 0) R.string.nb_chat_room else R.string.nb_chat_yt), false) { source = 1 - source; pinned = true; nonce++ }
                    }
                    if (player.supportsQuality) NobarChip(quality.toString() + "p", qMenu) { qMenu = !qMenu; nonce++ }
                }
                if (qMenu && player.supportsQuality) Column(
                    Modifier.align(Alignment.TopEnd).padding(top = if (fullscreen) 84.dp else 70.dp, end = 12.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.82f)).padding(vertical = 4.dp),
                ) {
                    Text(stringResource(R.string.nb_quality), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    for (q in listOf(1080, 720, 480, 360, 240)) {
                        Text(
                            q.toString() + "p" + if (q == quality) "  ✓" else "", color = if (q == quality) p.accent else Color.White,
                            fontSize = 14.sp, fontWeight = if (q == quality) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.fillMaxWidth().clickable { quality = q; player.quality = q; qMenu = false; nonce++ }.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                if (isHost && !failed) Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                    if (duration > 0) NobarRoundButton("-10", 48.dp, 15.sp) { nonce++; onSeek((pos - 10_000L).coerceAtLeast(0L)) }
                    Spacer(Modifier.width(if (fullscreen) 28.dp else 16.dp))
                    Box(
                        Modifier.size(if (fullscreen) 68.dp else 58.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                            .clickable { nonce++; if (playing) onPause() else onPlay() },
                        contentAlignment = Alignment.Center,
                    ) { Text(if (playing) "❚❚" else "▶", color = Color.White, fontSize = if (fullscreen) 24.sp else 20.sp) }
                    Spacer(Modifier.width(if (fullscreen) 28.dp else 16.dp))
                    if (duration > 0) NobarRoundButton("+10", 48.dp, 15.sp) { nonce++; onSeek((pos + 10_000L).coerceAtMost(duration)) }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(start = pad + 2.dp, end = pad - 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(fmt(shown), color = if (drag != null) p.accent else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(" / " + if (duration > 0) fmt(duration) else "--:--", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text(if (fullscreen) "⤡" else "⤢", color = Color.White, fontSize = 22.sp, modifier = Modifier.clip(CircleShape).clickable { onToggleFull() }.padding(horizontal = 10.dp, vertical = 2.dp))
                    }
                    if (duration > 0) NobarSeek(pos, duration, isHost, true, { drag = it; nonce++ }, { f -> drag = null; onSeek((f * duration).toLong()) }, Modifier.padding(horizontal = pad - 4.dp, vertical = 2.dp))
                    else Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun NobarRoundButton(label: String, size: androidx.compose.ui.unit.Dp, sp: androidx.compose.ui.unit.TextUnit, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = sp, fontWeight = FontWeight.Bold)
    }
}

/** Seekbar tipis: jalur redup, bagian terputar beraksen, bulatan di ujung saat kontrol tampil. Hanya host yang bisa menggeser. */
@Composable
private fun NobarSeek(pos: Long, duration: Long, interactive: Boolean, thumb: Boolean, onDrag: (Float) -> Unit, onDone: (Float) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    val frac = dragging ?: (if (duration > 0) (pos.toFloat() / duration).coerceIn(0f, 1f) else 0f)
    Box(
        modifier.fillMaxWidth().height(if (thumb) 24.dp else 3.dp)
            .then(
                if (interactive) Modifier.pointerInput(duration) {
                    detectDragGestures(
                        onDragStart = { o -> val f = (o.x / size.width).coerceIn(0f, 1f); dragging = f; onDrag(f) },
                        onDragEnd = { dragging?.let(onDone); dragging = null },
                        onDragCancel = { dragging = null },
                        onDrag = { change, _ -> val f = (change.position.x / size.width).coerceIn(0f, 1f); dragging = f; onDrag(f) },
                    )
                } else Modifier,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(if (thumb) 24.dp else 3.dp)) {
            val h = if (thumb) 4.dp.toPx() else size.height
            val y = size.height / 2f
            drawRoundRect(Color.White.copy(alpha = 0.28f), androidx.compose.ui.geometry.Offset(0f, y - h / 2), androidx.compose.ui.geometry.Size(size.width, h), androidx.compose.ui.geometry.CornerRadius(h / 2))
            drawRoundRect(p.accent, androidx.compose.ui.geometry.Offset(0f, y - h / 2), androidx.compose.ui.geometry.Size(size.width * frac, h), androidx.compose.ui.geometry.CornerRadius(h / 2))
            if (thumb) drawCircle(Color.White, if (dragging != null) 9.dp.toPx() else 6.dp.toPx(), androidx.compose.ui.geometry.Offset(size.width * frac, y))
        }
    }
}

@Composable
private fun NobarChip(label: String, active: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(
        label, color = if (active) p.onAccent else Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (active) p.accent else Color.Black.copy(alpha = 0.5f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/**
 * Chat melayang di layar penuh (seperti 2.1.17): beberapa pesan terakhir muncul di atas video lalu memudar setelah beberapa detik,
 * kecuali disematkan. Sumbernya chat room, atau live chat YouTube kalau dipilih.
 */
@Composable
private fun NobarFloatingChat(chat: List<VsRoomMsg>, liveId: String?, source: Int, pinned: Boolean, modifier: Modifier) {
    val yt = rememberLiveChat(liveId, enabled = source == 1 && liveId != null)
    val lines: List<Pair<String, String>> =
        if (source == 1) yt.lines.takeLast(5).map { it.author to (if (it.amount != null) "[${it.amount}] " else "") + it.text }
        else chat.takeLast(5).map { it.user to it.text }
    var shown by remember { mutableStateOf(false) }
    val stamp = if (source == 1) yt.lines.size else chat.size
    LaunchedEffect(stamp, pinned, source) {
        shown = true
        if (!pinned) { delay(6_000); shown = false }
    }
    androidx.compose.animation.AnimatedVisibility(visible = (shown || pinned) && lines.isNotEmpty(), enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut(), modifier = modifier) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            for ((who, text) in lines) {
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        withStyle(androidx.compose.ui.text.SpanStyle(color = Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Bold)) { append(who) }
                        append("  "); append(text)
                    },
                    color = Color.White, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
