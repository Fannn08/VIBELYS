package com.zann.music.feature.appearance

// Latar belakang foto/video, dipindahkan dari VIBELYS 2.1.19 (ui/design/HomeWallpaper.kt).

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zann.music.R
import com.zann.music.graph
import com.zann.music.ui.components.AuSlider
import com.zann.music.ui.components.LocalVideoBanner
import com.zann.music.ui.theme.Au
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The picture behind the home screen: copied into app storage so it survives the picker's permission ending. */
object HomeWallpaper {
    private const val FILE = "home_background.jpg"
    private const val MAX_EDGE = 1600

    fun file(context: Context): File = File(context.filesDir, FILE)

    private const val VIDEO_PREFIX = "home_background_video_"
    private const val MAX_VIDEO_BYTES = 100L * 1024 * 1024

    /** The chosen picture, or null when the background is a video (or nothing is chosen). */
    /** Berkas yang sedang dipakai: video kalau ada, kalau tidak gambar. */
    fun current(context: Context): File? = video(context) ?: image(context)

    fun image(context: Context): File? = file(context).takeIf { it.isFile && it.length() > 0 }

    /** The chosen video. Every import gets a fresh name so the player's cache never serves a stale one. */
    fun video(context: Context): File? = context.filesDir
        .listFiles { f -> f.name.startsWith(VIDEO_PREFIX) && f.length() > 0 }
        ?.maxByOrNull { it.lastModified() }

    /** A picture or a video is chosen. */
    fun exists(context: Context): Boolean = image(context) != null || video(context) != null

    fun remove(context: Context) {
        runCatching { file(context).delete() }
        removeVideos(context)
    }

    private fun removeVideos(context: Context) {
        context.filesDir.listFiles { f -> f.name.startsWith(VIDEO_PREFIX) }?.forEach { runCatching { it.delete() } }
    }

    /** Copies a video into app storage (silent loop behind the home screen). False if unreadable or over 100 MB. */
    fun importVideo(context: Context, uri: Uri): Boolean = runCatching {
        val target = File(context.filesDir, "$VIDEO_PREFIX${System.currentTimeMillis()}.mp4")
        var copied = 0L
        val input = context.contentResolver.openInputStream(uri) ?: return@runCatching false
        input.use { source ->
            target.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = source.read(buffer)
                    if (n < 0) break
                    copied += n
                    if (copied > MAX_VIDEO_BYTES) {
                        target.delete()
                        return@runCatching false
                    }
                    out.write(buffer, 0, n)
                }
            }
        }
        if (copied == 0L) { target.delete(); return@runCatching false }
        context.filesDir.listFiles { f -> f.name.startsWith(VIDEO_PREFIX) && f != target }?.forEach { runCatching { it.delete() } }
        file(context).delete()
        true
    }.getOrDefault(false)

    /** Decodes [uri] down to a screen-sized JPEG. Returns false when the picture could not be read. */
    fun import(context: Context, uri: Uri): Boolean = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_EDGE) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@runCatching false
        val degrees = resolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val bitmap = if (degrees == 0f) decoded else {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees) }, true)
                .also { if (it !== decoded) decoded.recycle() }
        }
        val temp = File(context.filesDir, "$FILE.tmp")
        temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        bitmap.recycle()
        val target = file(context)
        target.delete()
        val saved = temp.renameTo(target)
        if (saved) removeVideos(context)
        saved
    }.getOrDefault(false)
}

/** Lapisan di belakang halaman utama. Video hanya diputar selagi [videoActive]. */
@Composable
internal fun HomeBackgroundLayer(file: File, videoActive: () -> Boolean) {
    val dim by LocalContext.current.graph.prefs.state(LookPrefs.HomeBgDim)
    Box(Modifier.fillMaxSize()) {
        if (file.extension == "mp4") {
            if (videoActive()) LocalVideoBanner(file, file.lastModified(), Modifier.fillMaxSize())
        } else {
            val bitmap by produceState<Bitmap?>(null, file.path, file.lastModified()) {
                value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() }
            }
            bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        // diredupkan dengan warna halaman: gelap di tema gelap, terang di tema terang, supaya teks tetap terbaca
        Box(Modifier.fillMaxSize().background(Au.colors.background.copy(alpha = dim.coerceIn(0f, 0.9f))))
    }
}

/** Isi kartu pengaturan di "Tema & Warna". */
@Composable
internal fun HomeBackgroundControls() {
    val context = LocalContext.current
    val prefs = context.graph.prefs
    val c = Au.colors
    val on by prefs.state(LookPrefs.HomeBg)
    val dim by prefs.state(LookPrefs.HomeBgDim)
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.look_bg_failed)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val isVideo = context.contentResolver.getType(uri)?.startsWith("video/") == true
                if (isVideo) HomeWallpaper.importVideo(context, uri) else HomeWallpaper.import(context, uri)
            }
            if (ok) {
                prefs.put(LookPrefs.HomeBg, true)
                prefs.put(LookPrefs.HomeBgStamp, System.currentTimeMillis())
            } else {
                Toast.makeText(context, failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    @Composable
    fun Button(label: String, onClick: () -> Unit) {
        Box(
            Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(50)).border(1.dp, c.faint, RoundedCornerShape(50)).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text(label, style = Au.type.button, color = c.text) }
    }

    Text(stringResource(R.string.look_bg_title), style = Au.type.body, color = c.text)
    Spacer(Modifier.height(4.dp))
    Text(stringResource(R.string.look_bg_note), style = Au.type.caption, color = c.muted)
    Spacer(Modifier.height(12.dp))
    Button(stringResource(if (on) R.string.look_bg_change else R.string.look_bg_choose)) { picker.launch(arrayOf("image/*", "video/*")) }
    if (on) {
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.look_bg_dim), style = Au.type.small, color = c.muted)
        AuSlider(dim, { prefs.put(LookPrefs.HomeBgDim, it) }, valueRange = 0f..0.9f)
        Spacer(Modifier.height(8.dp))
        Button(stringResource(R.string.look_bg_remove)) {
            prefs.put(LookPrefs.HomeBg, false)
            HomeWallpaper.remove(context)
        }
    }
}
