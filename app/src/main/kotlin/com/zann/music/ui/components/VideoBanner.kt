package com.zann.music.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File

// Sampul video profil, dipindahkan dari VIBELYS 2.1.19 (ui/components/ExclusiveCovers.kt) tanpa perubahan perilaku.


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
