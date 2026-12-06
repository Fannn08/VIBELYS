package com.zann.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/** Sampul eksklusif "Badai Menggelegar 3D": awan tebal bergulung, kilat menyambar, dan hujan deras. */
@Composable
fun ThunderCover(modifier: Modifier = Modifier, overPhoto: Boolean = false) {
    val t by rememberInfiniteTransition(label = "thunderCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart), label = "thunderCoverT",
    )
    Canvas(modifier.overPhotoAlpha(overPhoto)) { drawThunderCover(t, overPhoto) }
}

/** Sampul eksklusif "Awan Gula-gula Imut 3D": latar pastel, gelembung dan hati mengkilap melayang naik. */
@Composable
fun CuteCover(modifier: Modifier = Modifier, overPhoto: Boolean = false) {
    val t by rememberInfiniteTransition(label = "cuteCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart), label = "cuteCoverT",
    )
    Canvas(modifier.overPhotoAlpha(overPhoto)) { drawCuteCover(t, overPhoto) }
}

/** Sampul eksklusif "Bulan Gotik Aesthetic 3D": bulan purnama bercahaya, kelelawar terbang, kabut ungu. */
@Composable
fun GothicCover(modifier: Modifier = Modifier, overPhoto: Boolean = false) {
    val t by rememberInfiniteTransition(label = "gothicCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart), label = "gothicCoverT",
    )
    Canvas(modifier.overPhotoAlpha(overPhoto)) { drawGothicCover(t, overPhoto) }
}

/** Sampul eksklusif "Kabut Hantu Seram": kabut hijau yang bergerak, mata hantu yang berkedip, abu yang turun. */
@Composable
fun GhostFogCover(modifier: Modifier = Modifier, overPhoto: Boolean = false) {
    val t by rememberInfiniteTransition(label = "ghostCover").animateFloat(
        0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Restart), label = "ghostCoverT",
    )
    Canvas(modifier.overPhotoAlpha(overPhoto)) { drawGhostFogCover(t, overPhoto) }
}

/** Di atas foto sampul: sampul dibuat sedikit transparan supaya foto tetap terlihat di baliknya. */
private fun Modifier.overPhotoAlpha(on: Boolean): Modifier = if (on) this.then(Modifier.graphicsLayer { alpha = 0.8f }) else this

/** Nilai pecahan (0..1) dari x: dipakai untuk gerak yang berputar mulus. */
private fun fract(x: Float): Float = x - floor(x)

/** Awan 3D: gumpalan dengan sisi terang di atas dan bayangan di bawah, bergeser pelan. */
private fun DrawScope.drawCloudBlob(c: Offset, r: Float, lit: Color, shade: Color) {
    drawCircle(
        Brush.verticalGradient(listOf(lit, shade), startY = c.y - r, endY = c.y + r),
        radius = r, center = c,
    )
}

private fun DrawScope.drawThunderCover(t: Float, overPhoto: Boolean) {
    val w = size.width
    val h = size.height
    if (!overPhoto) drawRect(Brush.verticalGradient(listOf(Color(0xFF07071A), Color(0xFF1C1034), Color(0xFF3A1F5E))))
    // Tiga sambaran per putaran; tiap sambaran di posisi acak yang berbeda.
    val slot = floor(t * 3f).toInt()
    val local = t * 3f - slot
    val flash = (1f - local * 10f).coerceIn(0f, 1f)
    val drift = sin(t * 2f * PI.toFloat()) * w * 0.03f
    // Awan berlapis dari belakang ke depan.
    for (layer in 0 until 3) {
        val y = h * (0.10f + layer * 0.07f)
        val rr = h * (0.22f - layer * 0.02f)
        for (k in 0 until 7) {
            val x = w * (k / 6f) + drift * (layer + 1) * (if (k % 2 == 0) 1f else -0.6f)
            val lit = Color(0xFF8E7AC4).copy(alpha = 0.35f + 0.1f * layer + 0.25f * flash)
            val shade = Color(0xFF120A26).copy(alpha = 0.9f)
            drawCloudBlob(Offset(x, y), rr * (0.7f + 0.3f * fract(k * 0.37f + layer)), lit, shade)
        }
    }
    // Kilat utama yang menyambar dari awan.
    if (flash > 0.05f) {
        val x0 = w * (0.25f + 0.5f * fract(slot * 0.618f))
        val path = Path().apply {
            moveTo(x0, h * 0.28f)
            var x = x0
            for (s in 1..7) {
                val y = h * (0.28f + s * 0.09f)
                x += (fract(slot * 3.1f + s * 1.7f) - 0.5f) * w * 0.10f
                lineTo(x, y)
            }
        }
        drawPath(path, Color(0xFFBFA6FF).copy(alpha = 0.6f * flash), style = Stroke(h * 0.035f, cap = StrokeCap.Round))
        drawPath(path, Color.White.copy(alpha = flash), style = Stroke(h * 0.01f, cap = StrokeCap.Round))
    }
    // Hujan deras: enam belas garis, tiga jatuhan per putaran.
    for (i in 0 until 16) {
        val f = fract(fract(i * 0.381f) + t * 3f)
        val x = w * fract(i * 0.713f)
        val y = f * h
        drawLine(Color(0xFFB9C8FF).copy(alpha = 0.35f), Offset(x, y), Offset(x - w * 0.018f, y + h * 0.07f), strokeWidth = h * 0.006f)
    }
    drawRect(Color.White.copy(alpha = 0.32f * flash))
}

private fun DrawScope.drawCuteCover(t: Float, overPhoto: Boolean) {
    val w = size.width
    val h = size.height
    if (!overPhoto) drawRect(Brush.verticalGradient(listOf(Color(0xFFFFD9EC), Color(0xFFE6D8FF), Color(0xFFD3F4FF))))
    // Awan lembut di atas.
    for (k in 0 until 5) {
        val x = w * (k / 4f) + sin(t * 2f * PI.toFloat() + k) * w * 0.03f
        drawCloudBlob(Offset(x, h * 0.08f), h * 0.12f, Color.White.copy(alpha = 0.9f), Color(0xFFFFE3F2).copy(alpha = 0.9f))
    }
    // Gelembung dan hati yang naik pelan, sedikit bergoyang.
    for (i in 0 until 16) {
        val f = fract(fract(i * 0.531f) + t)
        val y = h * (1.05f - f * 1.1f)
        val x = w * fract(i * 0.237f) + sin(t * 2f * PI.toFloat() + i) * w * 0.035f
        val tint = when (i % 4) {
            0 -> Color(0xFFFF9CCB)
            1 -> Color(0xFFB9A6FF)
            2 -> Color(0xFF9EF0DD)
            else -> Color(0xFFFFE28A)
        }
        if (i % 3 == 0) {
            drawHeart(Offset(x, y), h * 0.035f, Color(0xFFFF6FAE).copy(alpha = 0.9f))
        } else {
            drawGlossyBubble(Offset(x, y), h * (0.025f + 0.02f * fract(i * 0.9f)), tint)
        }
    }
}

private fun DrawScope.drawGothicCover(t: Float, overPhoto: Boolean) {
    val w = size.width
    val h = size.height
    if (!overPhoto) drawRect(Brush.verticalGradient(listOf(Color(0xFF03000A), Color(0xFF1A0B2E), Color(0xFF3B1F5C))))
    // Bulan purnama 3D dengan cahaya di sekelilingnya.
    val moon = Offset(w * 0.74f, h * 0.36f)
    val moonR = h * 0.20f
    drawCircle(Brush.radialGradient(listOf(Color(0xFFE7D9FF).copy(alpha = 0.45f), Color.Transparent), center = moon, radius = moonR * 2.4f), radius = moonR * 2.4f, center = moon)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFFF7E0), Color(0xFFD9C9A8), Color(0xFF7D6E62)), center = moon + Offset(-moonR * 0.35f, -moonR * 0.35f), radius = moonR * 1.8f),
        radius = moonR, center = moon,
    )
    drawCircle(Color(0xFF6B5C56).copy(alpha = 0.25f), radius = moonR * 0.18f, center = moon + Offset(-moonR * 0.3f, moonR * 0.1f))
    drawCircle(Color(0xFF6B5C56).copy(alpha = 0.22f), radius = moonR * 0.13f, center = moon + Offset(moonR * 0.35f, -moonR * 0.2f))
    // Kabut ungu yang bergeser di dasar.
    for (k in 0 until 3) {
        val x = w * fract(k * 0.33f + t) * 1.4f - w * 0.2f
        val y = h * (0.85f + k * 0.05f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF9B6BD6).copy(alpha = 0.28f), Color.Transparent), center = Offset(x, y), radius = h * 0.35f), radius = h * 0.35f, center = Offset(x, y))
    }
    // Kelelawar terbang melintasi sampul, mengepak tiga kali per putaran.
    for (i in 0 until 5) {
        val x = w * (fract(i * 0.21f + t) * 1.2f - 0.1f)
        val y = h * (0.18f + 0.55f * fract(i * 0.43f)) + sin(t * 2f * PI.toFloat() + i) * h * 0.03f
        val flap = (sin(t * 2f * PI.toFloat() * 3f + i) + 1f) / 2f
        val s = h * (0.07f + 0.04f * fract(i * 0.77f))
        drawPath(batPath(Offset(x, y), s, flap), Color(0xFF07000F).copy(alpha = 0.95f))
    }
}

private fun DrawScope.drawGhostFogCover(t: Float, overPhoto: Boolean) {
    val w = size.width
    val h = size.height
    if (!overPhoto) drawRect(Brush.verticalGradient(listOf(Color(0xFF010A08), Color(0xFF0A2A24), Color(0xFF021212))))
    // Pita kabut yang melayang horizontal, arah bergantian dan mulus.
    for (k in 0 until 5) {
        val dir = if (k % 2 == 0) 1f else -1f
        val x = w * fract(k * 0.2f + t * dir) * 1.4f - w * 0.2f
        val y = h * (0.2f + k * 0.16f)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFBDFFE3).copy(alpha = 0.22f), Color.Transparent), center = Offset(x, y), radius = w * 0.45f),
            radius = w * 0.45f, center = Offset(x, y),
        )
    }
    // Mata hantu: sepasang mata hijau pucat yang berkedip pelan di tiga titik.
    for (i in 0 until 3) {
        val blink = fract(t * 2f + i * 0.33f)
        val alpha = if (blink > 0.85f) (1f - blink) * 6f else 0.12f
        val cx = w * (0.22f + 0.28f * i)
        val cy = h * (0.25f + 0.2f * ((i * 7) % 3) / 2f)
        for (dx in listOf(-w * 0.03f, w * 0.03f)) {
            drawCircle(Color(0xFFB8FFE0).copy(alpha = alpha.coerceIn(0f, 1f) * 0.35f), radius = h * 0.05f, center = Offset(cx + dx, cy))
            drawCircle(Color(0xFFE8FFF4).copy(alpha = alpha.coerceIn(0f, 1f)), radius = h * 0.012f, center = Offset(cx + dx, cy))
        }
    }
    // Abu yang turun pelan.
    for (i in 0 until 14) {
        val f = fract(fract(i * 0.413f) + t * 2f)
        val x = w * fract(i * 0.677f) + sin(t * 2f * PI.toFloat() + i) * w * 0.02f
        drawCircle(Color(0xFFD9FFF0).copy(alpha = 0.45f), radius = h * 0.008f, center = Offset(x, f * h))
    }
}

/**
 * Video sebagai sampul profil (dari berkas lokal). Diputar berulang tanpa suara, dipotong agar memenuhi kotak.
 *
 * Dibuat aman dari crash:
 *  - memakai TextureView (bukan VideoView/SurfaceView) supaya stabil di dalam LazyColumn, efek kaca, dan layar FLAG_SECURE;
 *  - berkas diperiksa dulu di thread IO; kalau rusak/tidak bisa diputar, jatuh ke gambar bingkai pertama (poster), tidak crash;
 *  - semua panggilan MediaPlayer dibungkus runCatching dan error listener selalu mengembalikan true (tanpa dialog/force close);
 *  - MediaPlayer dilepas (release) saat layar ditutup, saat aplikasi ke latar belakang, dan saat video diganti (tidak bocor memori).
 *
 * [version] dipakai untuk memuat ulang saat video diganti.
 */
@Composable
fun LocalVideoBanner(file: File, version: Long, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    // null = sedang memeriksa, true = bisa diputar, false = tidak bisa (pakai poster).
    var playable by remember(file.path, version) { mutableStateOf<Boolean?>(null) }
    var poster by remember(file.path, version) { mutableStateOf<android.graphics.Bitmap?>(null) }
    androidx.compose.runtime.LaunchedEffect(file.path, version) {
        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { SafeBannerVideo.probe(file) }
        poster = result.second
        playable = result.first
    }
    val holder = remember(file.path, version) { SafeBannerVideo.Holder() }
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle, holder) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> { resumed = true; holder.play() }
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { resumed = false; holder.pause() }
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs); holder.release() }
    }
    Box(modifier.fillMaxSize()) {
        poster?.let {
            androidx.compose.foundation.Image(
                bitmap = it.asImageBitmap(), contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        }
        if (playable == true) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> SafeBannerVideo.createView(ctx, file, holder) },
                onRelease = { holder.release() },
            )
        }
    }
}

/**
 * Video sampul milik pengguna LAIN (profil teman): diunduh sekali ke cache lalu diputar otomatis dan berulang lewat
 * [LocalVideoBanner], sama seperti di akun sendiri. Sebelum video siap, atau kalau unduhan gagal, yang tampil
 * tetap gambar poster di bawahnya (tidak crash, tidak kosong). [version] = versi video di server; cache per versi.
 */
@Composable
fun RemoteVideoBanner(url: String, username: String, version: Long, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var file by remember(url, version) { mutableStateOf<File?>(null) }
    androidx.compose.runtime.LaunchedEffect(url, version) {
        file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "banner_video").apply { mkdirs() }
                val safe = username.lowercase().filter { it.isLetterOrDigit() || it == '_' }
                val target = File(dir, "${safe}_$version.mp4")
                if (target.isFile && target.length() > 0L) return@runCatching target
                // Buang versi lama milik pengguna yang sama supaya cache tidak menumpuk.
                dir.listFiles()?.filter { it.name.startsWith("${safe}_") && it != target }?.forEach { it.delete() }
                val tmp = File(dir, "${safe}_$version.part")
                val client = okhttp3.OkHttpClient.Builder().callTimeout(60, java.util.concurrent.TimeUnit.SECONDS).build()
                client.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) return@runCatching null
                    r.body?.byteStream()?.use { input -> tmp.outputStream().use { input.copyTo(it) } } ?: return@runCatching null
                }
                if (tmp.length() > 0L && tmp.renameTo(target)) target else null
            }.getOrNull()
        }
    }
    file?.let { LocalVideoBanner(it, version, modifier) }
}

/** Isi pemutar video sampul. Dipisah supaya semua urusan MediaPlayer ada di satu tempat yang aman. */
internal object SafeBannerVideo {
    class Holder {
        @Volatile var player: android.media.MediaPlayer? = null
        @Volatile var ready = false
        fun play() { runCatching { if (ready) player?.start() } }
        fun pause() { runCatching { if (ready && player?.isPlaying == true) player?.pause() } }
        @Synchronized fun release() {
            ready = false
            val p = player
            player = null
            runCatching { p?.setSurface(null) }
            runCatching { p?.reset() }
            runCatching { p?.release() }
        }
    }

    /** Periksa berkas: ada, tidak kosong, dan bisa dibaca metadatanya. Mengembalikan (bisa diputar, gambar poster). */
    fun probe(file: File): Pair<Boolean, android.graphics.Bitmap?> {
        if (!file.isFile || file.length() <= 0L) return false to null
        val r = android.media.MediaMetadataRetriever()
        return try {
            r.setDataSource(file.path)
            val hasVideo = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val frame = runCatching { r.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull()
            val small = frame?.let { downscale(it, 960) }
            hasVideo to small
        } catch (_: Throwable) {
            false to null
        } finally {
            runCatching { r.release() }
        }
    }

    private fun downscale(b: android.graphics.Bitmap, max: Int): android.graphics.Bitmap {
        val longest = maxOf(b.width, b.height)
        if (longest <= max) return b
        val f = max.toFloat() / longest
        return runCatching { android.graphics.Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true) }.getOrDefault(b)
    }

    /** Ambil satu bingkai video sebagai JPEG (untuk diunggah supaya teman bisa melihat sampulnya). Null kalau gagal. */
    fun posterJpeg(file: File, maxWidth: Int = 720): ByteArray? {
        val (_, frame) = probe(file)
        val bmp = frame ?: return null
        val w = minOf(maxWidth, bmp.width)
        val h = (bmp.height.toLong() * w / bmp.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        val out = java.io.ByteArrayOutputStream()
        return runCatching {
            android.graphics.Bitmap.createScaledBitmap(bmp, w, h, true).compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out)
            out.toByteArray()
        }.getOrNull()
    }

    fun createView(ctx: android.content.Context, file: File, holder: Holder): android.view.TextureView {
        val tv = android.view.TextureView(ctx)
        var surface: android.view.Surface? = null
        tv.surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                holder.release()
                try {
                    val s = android.view.Surface(st).also { surface = it }
                    val mp = android.media.MediaPlayer()
                    holder.player = mp
                    mp.setDataSource(file.path)
                    mp.setSurface(s)
                    mp.isLooping = true
                    mp.setVolume(0f, 0f)
                    mp.setOnVideoSizeChangedListener { _, vw, vh -> runCatching { fillCrop(tv, vw, vh) } }
                    mp.setOnPreparedListener { p ->
                        runCatching {
                            holder.ready = true
                            fillCrop(tv, p.videoWidth, p.videoHeight)
                            p.start()
                        }
                    }
                    // Error apa pun: ditelan (return true), tidak ada dialog dan tidak force close. Poster tetap terlihat.
                    mp.setOnErrorListener { _, _, _ -> holder.release(); true }
                    mp.prepareAsync()
                } catch (_: Throwable) {
                    holder.release()
                }
            }
            override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                runCatching { holder.player?.let { fillCrop(tv, it.videoWidth, it.videoHeight) } }
            }
            override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                holder.release()
                runCatching { surface?.release() }
                surface = null
                return true
            }
            override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) = Unit
        }
        return tv
    }

    /** Skala TextureView agar video memenuhi kotak dengan pemotongan (center-crop). */
    private fun fillCrop(tv: android.view.TextureView, vw: Int, vh: Int) {
        val w = tv.width.toFloat()
        val h = tv.height.toFloat()
        if (vw <= 0 || vh <= 0 || w <= 0f || h <= 0f) return
        val scale = maxOf(w / vw, h / vh)
        val m = android.graphics.Matrix()
        m.setScale(vw * scale / w, vh * scale / h, w / 2f, h / 2f)
        tv.setTransform(m)
    }
}
