// Exporting BERKELAS to a video: the lyrics page plays through once on its own clock while every frame drawn is taken and handed to the
// encoder (see AetherExportMedia.kt); the song's sound is joined to it at the end and the MP4 is saved to Movies/VIBELYS.
package com.zann.music.feature.aether

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.zann.music.R
import com.zann.music.feature.aether.kit.Ink
import com.zann.music.feature.aether.kit.Txt
import com.zann.music.feature.aether.kit.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private enum class ExportPhase { RECORD, JOIN, DONE, FAIL }

/** Where a finished video went, and whether the song's sound is in it. [uri] is null when it was saved as a plain file ([where] says where). */
private class SavedVideo(val uri: Uri?, val where: String, val sound: Boolean)

private fun saveVideo(context: Context, video: File, audio: Uri?, limitUs: Long, work: File, title: String): SavedVideo? {
    val name = "VIBELYS-" + title.filter { it.isLetterOrDigit() }.take(24).ifEmpty { "lirik" } + "-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".mp4"
    if (Build.VERSION.SDK_INT >= 29) {
        val rs = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/VIBELYS")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = rs.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val pfd = rs.openFileDescriptor(uri, "rw") ?: throw IllegalStateException("no file")
            val sound = pfd.use { muxVideoAndAudio(context, video, audio, limitUs, work, it.fileDescriptor) }
            rs.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            SavedVideo(uri, Environment.DIRECTORY_MOVIES + "/VIBELYS", sound)
        } catch (e: Exception) {
            runCatching { rs.delete(uri, null, null) }
            null
        }
    }
    return try {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val file = File(dir, name)
        val sound = RandomAccessFile(file, "rw").use { muxVideoAndAudio(context, video, audio, limitUs, work, it.fd) }
        SavedVideo(null, file.absolutePath, sound)
    } catch (e: Exception) {
        null
    }
}

/**
 * The export screen: the BERKELAS page plays through (as long as the song, or its lyrics and a little more) while it is recorded.
 * Only the lyrics page is recorded; the progress and the buttons sit over it and are not in the video.
 */
@Composable
internal fun BerkelasExport(lines: List<SkyLine>, song: SongTag, audio: Uri?, durationMs: Long, onClose: () -> Unit, kinetic: Boolean = false) {
    val context = LocalContext.current
    val view = LocalView.current
    val clock = remember { mutableStateOf(0L) }
    val position = remember { mutableStateOf(0L) }
    val layer = rememberGraphicsLayer()
    var area by remember { mutableStateOf(IntSize.Zero) }
    var phase by remember { mutableStateOf(ExportPhase.RECORD) }
    var progress by remember { mutableStateOf(0f) }
    var saved by remember { mutableStateOf<SavedVideo?>(null) }
    var cancelled by remember { mutableStateOf(false) }
    val totalMs = remember(lines, durationMs) {
        val toLyrics = lines.last().endMs + 6_000L
        max(5_000L, if (durationMs > 0) min(durationMs, toLyrics) else toLyrics)
    }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler {
        if (phase == ExportPhase.RECORD) {
            cancelled = true
        } else if (phase != ExportPhase.JOIN) {
            onClose()
        }
    }

    val ready = area.width > 0 && area.height > 0
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        val work = File(context.cacheDir, "berkelas-export").apply { mkdirs() }
        val videoFile = File(work, "video.mp4")
        var recorder: FrameRecorder? = null
        try {
            val outW = 720
            val outH = max(2, (outW * area.height / area.width) / 2 * 2)
            val r = FrameRecorder(videoFile, outW, outH)
            recorder = r
            val t0 = System.nanoTime()
            while (isActive && !cancelled) {
                val t = (System.nanoTime() - t0) / 1_000_000L
                if (t >= totalMs) break
                clock.value = t
                position.value = t
                progress = t / totalMs.toFloat()
                // let the page draw this time, then take what it last drew
                withFrameNanos { }
                r.post(layer.toImageBitmap().asAndroidBitmap())
            }
            if (cancelled) {
                r.release()
                onClose()
                return@LaunchedEffect
            }
            val ok = r.finish()
            val limitUs = r.lengthUs
            if (!ok) {
                phase = ExportPhase.FAIL
                return@LaunchedEffect
            }
            phase = ExportPhase.JOIN
            progress = 1f
            val result = withContext(Dispatchers.IO) { saveVideo(context, videoFile, audio, limitUs, work, song.title) }
            saved = result
            phase = if (result != null) ExportPhase.DONE else ExportPhase.FAIL
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            phase = ExportPhase.FAIL
        } finally {
            recorder?.release()
            runCatching { videoFile.delete() }
            runCatching { File(work, "berkelas-audio.m4a").delete() }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // what is recorded: the lyrics page alone
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
                .background(Color.Black)
                .onSizeChanged { area = it },
        ) {
            if (kinetic) KineticLyrics(lines, clock, song, Modifier.fillMaxSize()) else BerkelasLyrics(lines, position, clock, true, song, Modifier.fillMaxSize())
        }
        // what is not: the progress and the buttons
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 18.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.78f)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val s = saved
            val text =
                when (phase) {
                    ExportPhase.RECORD -> stringResource(R.string.aether_export_recording, (progress * 100).toInt())
                    ExportPhase.JOIN -> stringResource(R.string.aether_export_saving)
                    ExportPhase.DONE -> stringResource(R.string.aether_export_done, s?.where.orEmpty()) + if (s != null && !s.sound) "\n" + stringResource(R.string.aether_export_nosound) else ""
                    ExportPhase.FAIL -> stringResource(R.string.aether_export_failed)
                }
            Txt(text, Type.Body, align = TextAlign.Center)
            if (phase == ExportPhase.RECORD || phase == ExportPhase.JOIN) {
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Ink.White.copy(alpha = 0.18f))) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).height(4.dp).background(Ink.White))
                }
            }
            if (phase == ExportPhase.RECORD) {
                Spacer(Modifier.height(10.dp))
                Txt(stringResource(R.string.aether_export_hint), Type.Meta, color = Ink.Grey, align = TextAlign.Center)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (phase == ExportPhase.RECORD) Pill(stringResource(R.string.aether_export_cancel), false) { cancelled = true }
                if (phase == ExportPhase.DONE || phase == ExportPhase.FAIL) {
                    val uri = s?.uri
                    if (uri != null) Pill(stringResource(R.string.aether_export_share), true) { shareVideo(context, uri) }
                    Pill(stringResource(R.string.aether_close), false, onClose)
                }
            }
        }
    }
}

@Composable
private fun Pill(label: String, strong: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(18.dp)).background(if (strong) Ink.White else Ink.White.copy(alpha = 0.14f))
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp),
    ) { Txt(label, Type.TitleSmall, color = if (strong) Ink.Black else Ink.White, maxLines = 1) }
}

private fun shareVideo(context: Context, uri: Uri) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
