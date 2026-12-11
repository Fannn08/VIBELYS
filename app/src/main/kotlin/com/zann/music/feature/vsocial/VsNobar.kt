package com.zann.music.feature.vsocial

import android.annotation.SuppressLint
import android.content.Context
import android.view.SurfaceView
import android.view.View
import android.webkit.WebView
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
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import kotlin.coroutines.resume

/** Pemutar video nobar. YouTube lewat pemutar resmi (IFrame) di WebView, tautan langsung lewat ExoPlayer. */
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

@SuppressLint("SetJavaScriptEnabled")
private class YouTubePlayer(context: Context) : NobarPlayer {
    private val web = WebView(context)
    override var failed = false
    override val view: View get() = web

    init {
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.loadDataWithBaseURL("https://com.zann.music", PAGE, "text/html", "utf-8", null)
    }

    private fun js(code: String) = web.evaluateJavascript(code, null)

    override fun load(url: String, startMs: Long, play: Boolean) {
        val id = WatchSources.youtubeId(url) ?: return
        failed = false
        // halaman mungkin belum selesai dimuat: ulangi sampai fungsinya ada
        val call = "load('$id'," + (startMs / 1000.0) + "," + play + ")"
        fun send() {
            web.evaluateJavascript("typeof load=='function' ? ($call, true) : false") { if (it != "true") web.postDelayed({ send() }, 300) }
        }
        send()
    }

    override fun play() = js("if(ready)p.playVideo()")
    override fun pause() = js("if(ready)p.pauseVideo()")
    override fun seek(ms: Long) = js("if(ready)p.seekTo(" + (ms / 1000.0) + ",true)")
    override fun stop() = js("if(ready)p.stopVideo()")

    override suspend fun snapshot(): Triple<Long, Boolean, Boolean> = suspendCancellableCoroutine { c ->
        web.evaluateJavascript("typeof state=='function' ? state() : [0,-1,0]") { raw ->
            val a = runCatching { JSONArray(raw) }.getOrNull()
            val s = a?.optInt(1, -1) ?: -1
            if ((a?.optInt(2) ?: 0) != 0) failed = true
            // 0 = selesai (dianggap tetap "memutar" supaya tidak diulang terus), 1 = memutar, 3 = buffering
            c.resume(Triple(a?.optLong(0) ?: 0L, s == 0 || s == 1 || s == 3, s == -1 || s == 3 || s == 5))
        }
    }

    override fun release() = web.destroy()

    private companion object {
        const val PAGE = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;height:100%;background:#000}#p{width:100%;height:100%}</style></head><body><div id="p"></div>
<script src="https://www.youtube.com/iframe_api"></script><script>
var p,ready=false,pending=null,err=0;
function onYouTubeIframeAPIReady(){p=new YT.Player('p',{width:'100%',height:'100%',playerVars:{playsinline:1,controls:0,rel:0},
events:{onReady:function(){ready=true;if(pending){pending();pending=null}},onError:function(e){err=e.data}}})}
function load(id,s,play){err=0;var f=function(){if(play)p.loadVideoById(id,s);else p.cueVideoById(id,s)};if(ready)f();else pending=f}
function state(){return ready?[Math.round(p.getCurrentTime()*1000),p.getPlayerState(),err]:[0,-1,err]}
</script></body></html>"""
    }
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
