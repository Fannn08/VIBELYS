package com.zann.music.ui.screens.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zann.music.data.chat.ChatApi
import com.zann.music.data.chat.ChatMessage
import com.zann.music.data.chat.ChatWall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** Foto, suara, dan wallpaper chat disimpan sementara di cacheDir/chat_media supaya tidak diunduh berulang. */
internal object ChatFiles {
    private fun dir(ctx: Context): File = File(ctx.cacheDir, "chat_media").apply { mkdirs() }

    fun mediaFile(ctx: Context, id: Long, kind: String): File = File(dir(ctx), "m_$id." + when (kind) { "voice" -> "m4a"; "sticker" -> "webp"; else -> "jpg" })

    fun tempFile(ctx: Context, name: String): File = File(dir(ctx), name)

    private fun wallFile(ctx: Context, user: String, ver: Long): File = File(dir(ctx), "w_${user.lowercase()}_$ver.jpg")

    /** Simpan foto wallpaper yang baru kita pasang sendiri, supaya tidak perlu diunduh lagi. */
    fun saveWall(ctx: Context, user: String, ver: Long, bytes: ByteArray) {
        runCatching { wallFile(ctx, user, ver).writeBytes(bytes) }
    }

    /** Berkas pesan [m] (foto/suara): berkas lokal kalau milik kita yang baru dikirim, cache, atau unduh dari server. null = gagal. */
    suspend fun fileFor(ctx: Context, peer: String, m: ChatMessage): File? = withContext(Dispatchers.IO) {
        val local = m.localPath?.let { File(it) }
        if (local != null && local.exists()) return@withContext local
        if (m.mediaId <= 0L) return@withContext null
        val f = mediaFile(ctx, m.mediaId, m.kind)
        if (f.exists() && f.length() > 0L) return@withContext f
        val bytes = ChatApi.media(peer, m.mediaId) ?: return@withContext null
        try {
            f.writeBytes(bytes)
        } catch (e: Exception) {
            return@withContext null
        }
        f
    }

    /** Lebar / tinggi foto (tanpa memuat seluruh gambar). */
    fun aspect(file: File): Float {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, o)
        return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth.toFloat() / o.outHeight.toFloat() else 1f
    }

    /** Wallpaper berupa foto untuk versi [ver]; diunduh kalau belum ada di cache. */
    suspend fun wallBitmap(ctx: Context, user: String, ver: Long): ImageBitmap? = withContext(Dispatchers.IO) {
        val f = wallFile(ctx, user, ver)
        if (!f.exists() || f.length() == 0L) {
            val bytes = ChatApi.wallImage(user) ?: return@withContext null
            try {
                f.writeBytes(bytes)
            } catch (e: Exception) {
                return@withContext null
            }
        }
        BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
    }

    /** Buang berkas cache chat yang sudah lebih dari 14 hari. */
    fun trim(ctx: Context) {
        val limit = System.currentTimeMillis() - 14L * 24 * 3600 * 1000
        dir(ctx).listFiles()?.forEach { if (it.lastModified() < limit) it.delete() }
    }
}

/**
 * Kecilkan foto jadi JPEG (sisi terpanjang [maxEdge], kualitas awal [quality]) supaya muat dikirim lewat server.
 * Orientasi EXIF sudah ditangani ImageDecoder. null = gagal dibuka / masih terlalu besar.
 */
internal fun prepareJpeg(source: ImageDecoder.Source, maxEdge: Int, quality: Int): ByteArray? = runCatching {
    val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val w = info.size.width
        val h = info.size.height
        val longest = maxOf(w, h)
        if (longest > maxEdge) {
            val k = maxEdge.toFloat() / longest.toFloat()
            decoder.setTargetSize((w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1))
        }
    }
    var q = quality
    var out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, q, out)
    while (out.size() > 600_000 && q > 35) {
        q -= 10
        out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, q, out)
    }
    bmp.recycle()
    out.toByteArray().takeIf { it.size <= 650_000 }
}.getOrNull()

internal fun durText(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)

// ---------------------------------------------------------------------------------------------
// Rekam & putar pesan suara
// ---------------------------------------------------------------------------------------------

@Suppress("DEPRECATION")
private fun newRecorder(ctx: Context): MediaRecorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()

/** Perekam pesan suara: AAC mono 32 kbps (±4 KB per detik), tahan tombol untuk merekam. */
internal class VoiceRecorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var startAt = 0L

    fun start(): Boolean {
        cancel()
        val f = ChatFiles.tempFile(ctx, "vn_${System.currentTimeMillis()}.m4a")
        val r = newRecorder(ctx)
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(22050)
            r.setAudioEncodingBitRate(32000)
            r.setMaxDuration(125_000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            rec = r
            file = f
            startAt = SystemClock.elapsedRealtime()
            true
        } catch (e: Exception) {
            runCatching { r.release() }
            f.delete()
            false
        }
    }

    fun elapsedMs(): Int = if (rec == null) 0 else (SystemClock.elapsedRealtime() - startAt).toInt()

    /** Selesai merekam: berkas + durasi (ms). null = terlalu pendek (<1 detik) atau gagal. */
    fun finish(): Pair<File, Int>? {
        val r = rec ?: return null
        val f = file
        val ms = elapsedMs()
        rec = null
        file = null
        val ok = try {
            r.stop()
            true
        } catch (e: Exception) {
            false
        }
        runCatching { r.release() }
        if (!ok || f == null || ms < 900) {
            f?.delete()
            return null
        }
        return f to ms
    }

    fun cancel() {
        val r = rec ?: return
        rec = null
        runCatching { r.stop() }
        runCatching { r.release() }
        file?.delete()
        file = null
    }
}

/** Pemutar pesan suara: satu suara dalam satu waktu (memutar yang baru menghentikan yang lama). */
internal object VoicePlayer {
    var playingKey by mutableStateOf<String?>(null)
        private set
    var positionMs by mutableIntStateOf(0)
        private set
    private var mp: MediaPlayer? = null

    fun toggle(key: String, file: File) {
        if (playingKey == key) {
            stop()
            return
        }
        stop()
        val p = MediaPlayer()
        try {
            p.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            p.setDataSource(file.absolutePath)
            p.setOnCompletionListener { stop() }
            p.setOnErrorListener { _, _, _ ->
                stop()
                true
            }
            p.prepare()
            p.start()
            mp = p
            playingKey = key
            positionMs = 0
        } catch (e: Exception) {
            runCatching { p.release() }
        }
    }

    fun refresh() {
        positionMs = runCatching { mp?.currentPosition ?: 0 }.getOrDefault(0)
    }

    fun stop() {
        val p = mp
        mp = null
        playingKey = null
        positionMs = 0
        if (p != null) {
            runCatching { p.stop() }
            runCatching { p.release() }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Wallpaper ruang chat
// ---------------------------------------------------------------------------------------------

internal class ChatWallPreset(val key: String, val label: String, val colors: List<Color>)

private fun wp(key: String, label: String, vararg c: Long) = ChatWallPreset(key, label, c.map { Color(it) })

/** Tema wallpaper bawaan. Nama tema (key) dikirim ke server dan dipakai kedua pihak. */
internal val ChatWallPresets: List<ChatWallPreset> = listOf(
    wp("midnight", "Tengah Malam", 0xFF0F0C29, 0xFF302B63, 0xFF24243E),
    wp("ocean", "Samudra", 0xFF0F2027, 0xFF203A43, 0xFF2C5364),
    wp("aurora", "Aurora", 0xFF0B3B3C, 0xFF1B6B63, 0xFF5B3A9E),
    wp("sakura", "Sakura", 0xFF3A1C2E, 0xFF8E3E67, 0xFFE58FB5),
    wp("sunset", "Senja", 0xFF2B1055, 0xFFB24592, 0xFFF15F79),
    wp("forest", "Hutan", 0xFF0B1F14, 0xFF1E4D2B, 0xFF3F7D4E),
    wp("lavender", "Lavender", 0xFF241B3F, 0xFF5B4B8A, 0xFF9B8CD0),
    wp("mocha", "Mocha", 0xFF1E1410, 0xFF4A3426, 0xFF7A5A44),
    wp("candy", "Permen", 0xFF4A1D5C, 0xFFC2569B, 0xFFFFB3D9),
    wp("slate", "Batu Tulis", 0xFF101418, 0xFF1F2933, 0xFF323F4B),
    wp("rose", "Mawar", 0xFF2A0F18, 0xFF7A2540, 0xFFC65D7B),
    wp("mint", "Mint", 0xFF08262A, 0xFF1D6B62, 0xFF6FD1B0),
)

internal fun wallBrush(key: String): Brush? =
    ChatWallPresets.firstOrNull { it.key == key }?.let { Brush.verticalGradient(it.colors) }

/** Apakah [wall] benar-benar tampil sebagai wallpaper (tema dikenal atau foto sudah termuat). */
internal fun wallVisible(wall: ChatWall, image: ImageBitmap?): Boolean =
    (wall.preset.isNotEmpty() && wallBrush(wall.preset) != null) || (wall.image && image != null)

/** Lapisan wallpaper di belakang seluruh ruang chat, dengan peredup supaya teks tetap terbaca. */
@Composable
internal fun ChatWallLayer(wall: ChatWall, image: ImageBitmap?, modifier: Modifier = Modifier) {
    val brush = if (wall.preset.isNotEmpty()) wallBrush(wall.preset) else null
    Box(modifier) {
        if (wall.image && image != null) {
            Image(bitmap = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else if (brush != null) {
            Box(Modifier.fillMaxSize().background(brush))
        }
        if (wallVisible(wall, image)) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
    }
}

@Composable
internal fun WallpaperDialog(
    current: ChatWall,
    onPreset: (String) -> Unit,
    onGallery: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wallpaper chat") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Wallpaper ini terlihat oleh kamu dan temanmu di ruang chat ini.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
                Spacer(Modifier.height(10.dp))
                ChatWallPresets.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { p ->
                            val selected = current.preset == p.key
                            Box(
                                Modifier.weight(1f).aspectRatio(0.8f).clip(RoundedCornerShape(12.dp))
                                    .background(Brush.verticalGradient(p.colors))
                                    .then(if (selected) Modifier.border(2.dp, primary, RoundedCornerShape(12.dp)) else Modifier)
                                    .clickable { onPreset(p.key) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onGallery) { Text("Pilih foto dari galeri") }
                TextButton(onClick = onReset) { Text("Hapus wallpaper") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}

// ---------------------------------------------------------------------------------------------
// Kirim foto: pratinjau + keterangan
// ---------------------------------------------------------------------------------------------

@Composable
internal fun PhotoSendDialog(bytes: ByteArray, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var caption by remember { mutableStateOf("") }
    val bmp = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onSend(caption.trim()) }) { Text("Kirim") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
        text = {
            Column {
                if (bmp != null) {
                    Image(
                        bitmap = bmp, contentDescription = "Pratinjau foto", contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(12.dp)),
                    )
                }
                Spacer(Modifier.height(10.dp))
                TextField(
                    value = caption, onValueChange = { caption = it.take(300) },
                    placeholder = { Text("Tambahkan keterangan") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                )
            }
        },
    )
}

// ---------------------------------------------------------------------------------------------
// Isi gelembung: foto & pesan suara
// ---------------------------------------------------------------------------------------------

/** Foto di dalam gelembung. Ketuk untuk membuka layar penuh ([onOpen]). */
@Composable
internal fun ImageBubbleBody(m: ChatMessage, peer: String, textColor: Color, onOpen: (File) -> Unit) {
    val ctx = LocalContext.current
    var file by remember(m.id, m.localPath) { mutableStateOf<File?>(null) }
    var ratio by remember(m.id, m.localPath) { mutableStateOf(1f) }
    var failed by remember(m.id, m.localPath) { mutableStateOf(false) }
    LaunchedEffect(m.id, m.localPath, m.mediaId) {
        val f = ChatFiles.fileFor(ctx, peer, m)
        if (f == null) {
            failed = true
        } else {
            ratio = withContext(Dispatchers.IO) { ChatFiles.aspect(f) }.coerceIn(0.6f, 1.6f)
            file = f
            failed = false
        }
    }
    Column {
        Box(
            Modifier.width(240.dp).aspectRatio(ratio).clip(RoundedCornerShape(10.dp))
                .background(textColor.copy(alpha = 0.08f))
                .clickable(enabled = file != null) { file?.let(onOpen) },
            contentAlignment = Alignment.Center,
        ) {
            val f = file
            if (f != null) {
                AsyncImage(model = f, contentDescription = "Foto", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(if (failed) "Foto tidak bisa dimuat" else "Memuat foto", color = textColor.copy(alpha = 0.7f), fontSize = 12.sp)
            }
        }
        if (m.text.isNotBlank()) {
            Text(m.text, color = textColor, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 6.dp))
        }
    }
}

/** Pesan suara: tombol putar/jeda, gelombang suara yang terisi saat diputar, dan durasi. */
@Composable
internal fun VoiceBubbleBody(m: ChatMessage, peer: String, textColor: Color, accent: Color) {
    val ctx = LocalContext.current
    var file by remember(m.id, m.localPath) { mutableStateOf<File?>(null) }
    LaunchedEffect(m.id, m.localPath, m.mediaId) { file = ChatFiles.fileFor(ctx, peer, m) }
    val key = if (m.localId != 0L && m.id <= 0L) "l${m.localId}" else "m${m.id}"
    val playing = VoicePlayer.playingKey == key
    LaunchedEffect(playing) {
        while (playing) {
            VoicePlayer.refresh()
            delay(80)
        }
    }
    val total = (m.dur * 1000).coerceAtLeast(1)
    val progress = if (playing) (VoicePlayer.positionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val seed = if (m.mediaId > 0L) m.mediaId else m.localId
    val bars = remember(seed) {
        val r = java.util.Random(seed)
        FloatArray(30) { 0.25f + r.nextFloat() * 0.75f }
    }
    Row(Modifier.width(220.dp).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(accent)
                .clickable(enabled = file != null) { file?.let { VoicePlayer.toggle(key, it) } },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (playing) "Jeda" else "Putar", tint = Color.White)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(26.dp)) {
                val n = bars.size
                val slot = size.width / n
                val barW = slot * 0.55f
                for (i in 0 until n) {
                    val h = size.height * bars[i]
                    val c = if ((i.toFloat() + 0.5f) / n <= progress) textColor else textColor.copy(alpha = 0.35f)
                    drawRoundRect(
                        color = c, topLeft = Offset(i * slot + (slot - barW) / 2f, (size.height - h) / 2f),
                        size = Size(barW, h), cornerRadius = CornerRadius(barW / 2f),
                    )
                }
            }
            Text(
                durText(if (playing) VoicePlayer.positionMs / 1000 else m.dur),
                color = textColor.copy(alpha = 0.65f), fontSize = 11.sp,
            )
        }
    }
}
