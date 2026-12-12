package com.zann.music.feature.canvas

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.zann.music.AppGraph
import com.zann.music.feature.spotify.SpotifyFeature
import com.zann.music.feature.spotify.SpotifySignInException
import com.zann.engine.applemusic.AppleMusicClient
import com.zann.engine.applemusic.AppleTokenStore
import com.zann.engine.spotify.CanvasMatch
import com.zann.engine.spotify.PlayingSong
import com.zann.engine.spotify.SpotifyException
import com.zann.engine.spotify.SpotifyTrack
import com.zann.engine.spotify.TextMatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.security.MessageDigest

/** Seams other features set (video mode, the app's data saver); the defaults keep animated covers working alone. */
object CanvasHooks {
    /** Video mode is showing a video for the current song: animated covers step aside (one decoder at a time). */
    val videoModeActive = MutableStateFlow(false)

    /** Ambient mode is on screen (the full player's clip pauses behind it). */
    val ambientVisible = MutableStateFlow(false)

    /** The app's own data saver applies right now (the playback feature decides, including "only on mobile data"). */
    @Volatile var appDataSaver: (Context) -> Boolean = { false }
}

/**
 * Finds and keeps animated covers (FEATURES 20): Spotify Canvas first (when connected and allowed; the lookup is the
 * one of VIBELYS 2.1.19, see [ClassicSpotify]), otherwise or on any miss Apple Music motion artwork; one lookup at a time; memory and disk cache with misses (hit 14 days, miss
 * 3 days, failure retried after 10 minutes; index at most 600 entries; files at most 12 MB each, 60 MB in all, oldest
 * used deleted first). Lookup limit 20 s (26 s with Spotify), download limit 45 s.
 */
class AnimatedCovers(private val context: Context, private val graph: AppGraph) {
    private val dir = File(context.cacheDir, "canvas").apply { mkdirs() }
    // v5: jalur Canvas diganti ke cara 2.1.19 (ClassicSpotify); jawaban "tidak ada" dan klip Apple dari build lama tidak dipakai
    private val indexFile = File(dir, "index_v5.json")
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private class Entry(val file: String?, val at: Long)

    private val index = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean = size > 600
    }
    private var indexLoaded = false

    /** Clip files of the last 8 songs of this session. */
    private val recent = object : LinkedHashMap<String, File>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, File>?): Boolean = size > 8
    }
    private val failedAt = HashMap<String, Long>()
    private val spotifyBadUntil = HashMap<String, Long>()

    private val apple = AppleMusicClient(graph.http, PrefsAppleTokens(context))

    /** Cara 2.1.19 untuk Canvas Spotify (token TOTP + cookie sp_dc); jalur utama. */
    private val classic by lazy { ClassicSpotify(context, graph.http, SpotifyFeature.api.session) }

    /** Alasan gagalnya pencarian Canvas terakhir lewat [classic] (untuk teks status). */
    @Volatile private var classicReason = ""

    /** The clip for [item], or null. Never throws. */
    suspend fun clipFor(item: MediaItem, allowSpotify: Boolean): File? =
        debugClip() ?: runCatching {
            lock.withLock { withContext(Dispatchers.IO) { lookup(item, allowSpotify) } }
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            Log.w(TAG, "lookup failed: ${e.javaClass.simpleName}")
            null
        }

    /**
     * Debug builds only: a local test clip used for every song, to check other shapes than the clips a lookup finds
     * (for example a 9:16 Spotify-style clip without a Spotify account): `adb push clip.mp4 /data/local/tmp/` and
     * `adb shell run-as <app id> cp /data/local/tmp/clip.mp4 files/canvas-test.mp4`. Release and preview builds never
     * look.
     */
    private suspend fun debugClip(): File? {
        if (!com.zann.music.BuildConfig.DEBUG) return null
        return withContext(Dispatchers.IO) { File(context.filesDir, "canvas-test.mp4").takeIf { it.isFile } }
    }

    /** A clip that failed to play: delete it and keep the normal cover. */
    fun forget(item: MediaItem, file: File) {
        val song = songOf(item) ?: return
        val key = CanvasMatch.cacheKey(song)
        synchronized(this) {
            recent.remove(item.mediaId)
            index.remove(key)
            failedAt[key] = System.currentTimeMillis()
        }
        runCatching { file.delete() }
        saveIndex()
    }

    private suspend fun lookup(item: MediaItem, allowSpotify: Boolean): File? {
        synchronized(this) { recent[item.mediaId]?.takeIf { it.exists() }?.let { return it } }
        val song = songOf(item) ?: return null
        val key = CanvasMatch.cacheKey(song)
        loadIndex()
        val now = System.currentTimeMillis()
        synchronized(this) {
            index[key]?.let { e ->
                val age = now - e.at
                if (e.file == null && age < MISS_MS) return null
                if (e.file != null && age < HIT_MS) {
                    val f = File(dir, e.file)
                    if (f.exists()) {
                        f.setLastModified(now)
                        recent[item.mediaId] = f
                        return f
                    }
                }
            }
            failedAt[key]?.let { if (now - it < FAIL_MS) return null }
        }
        // no lookups and no downloads while saving data; cached clips above still show
        if (dataSaver()) return null

        val spotify = allowSpotify && spotifyAllowed(key)
        // false = Spotify seharusnya dipakai tetapi belum menjawab: jangan simpan "tidak ada"
        var spotifyAnswered = !allowSpotify
        val outcome =
            withTimeoutOrNull(if (spotify) 150_000L else 20_000L) {
                if (spotify) {
                    when (val answer = spotifyCanvas(song)) {
                        is Canvas.Found -> {
                            download(SPOTIFY_PREFIX, key) { sink -> SpotifyFeature.api.downloadClip(answer.url, MAX_FILE, sink) }
                                ?.let {
                                    CanvasStatus.set("Canvas \"${song.title}\" tampil")
                                    return@withTimeoutOrNull it
                                }
                            CanvasStatus.set("klip Canvas \"${song.title}\" gagal diunduh")
                            // the clip could not be fetched: drop this answer for 10 minutes; Apple gets its turn now
                            synchronized(this@AnimatedCovers) { spotifyBadUntil[key] = System.currentTimeMillis() + FAIL_MS }
                        }
                        Canvas.None -> {
                            spotifyAnswered = true
                            CanvasStatus.set("\"${song.title}\" tidak punya Canvas")
                        }
                        Canvas.Unavailable -> CanvasStatus.set("Spotify tidak menjawab untuk \"${song.title}\"" + classicReason.let { if (it.isEmpty()) "" else " ($it)" })
                    }
                }
                for (master in runCatching { apple.motionArtwork(song) }.getOrDefault(emptyList())) {
                    val mp4 = runCatching { apple.resolveMp4(master) }.getOrNull() ?: continue
                    download("", key) { sink -> apple.download(mp4, MAX_FILE, sink) }?.let { return@withTimeoutOrNull it }
                }
                MISS
            }
        synchronized(this) {
            when {
                outcome == null -> failedAt[key] = System.currentTimeMillis() // timed out
                // Spotify belum menjawab: coba lagi 1 menit lagi, tidak disimpan ke disk
                outcome === MISS && !spotifyAnswered -> failedAt[key] = System.currentTimeMillis() - FAIL_MS + RETRY_MS
                outcome === MISS -> index[key] = Entry(null, System.currentTimeMillis())
                outcome is File -> {
                    // klip Apple saat Spotify belum menjawab hanya untuk sesi ini, supaya Canvas dicoba lagi nanti
                    if (spotifyAnswered || outcome.name.startsWith(SPOTIFY_PREFIX)) index[key] = Entry(outcome.name, System.currentTimeMillis())
                    recent[item.mediaId] = outcome
                }
            }
        }
        saveIndex()
        return outcome as? File
    }

    /** Token boleh makan waktu (terutama lewat peramban tersembunyi), jadi ditunggu di luar batas pencarian. */
    private suspend fun tokenReady(): Boolean {
        val api = SpotifyFeature.api
        if (api.cachedToken() != null) return true
        return withTimeoutOrNull(45_000) {
            try {
                api.token()
                true
            } catch (e: SpotifySignInException) {
                Log.w(TAG, "canvas token: ${e.reason.javaClass.simpleName}")
                false
            }
        } ?: false
    }

    private fun spotifyAllowed(key: String): Boolean {
        val api = SpotifyFeature.api
        if (!api.session.connected.value) return false
        if (System.currentTimeMillis() < api.canvasPausedUntil) return false
        synchronized(this) { spotifyBadUntil[key]?.let { if (System.currentTimeMillis() < it) return false } }
        return true
    }

    private sealed interface Canvas {
        class Found(val url: String) : Canvas

        data object None : Canvas

        data object Unavailable : Canvas
    }

    /**
     * Cara 2.1.19 dulu (token TOTP + cookie sp_dc, cari lagu, ambil Canvas). Hanya kalau Spotify tidak menjawab
     * (bukan kalau lagunya memang tidak punya Canvas), dicoba jalur peramban tersembunyi yang lebih ketat.
     */
    private suspend fun spotifyCanvas(song: PlayingSong): Canvas {
        classicReason = ""
        val first = withTimeoutOrNull(CLASSIC_MS) { classicCanvas(song) } ?: Canvas.Unavailable.also { if (classicReason.isEmpty()) classicReason = "waktu habis" }
        if (first !is Canvas.Unavailable) return first
        if (System.currentTimeMillis() < SpotifyFeature.api.canvasPausedUntil) return first
        if (!tokenReady()) return first
        val second = withTimeoutOrNull(25_000) { currentCanvas(song) } ?: Canvas.Unavailable
        return if (second is Canvas.Unavailable) first else second
    }

    /** Cara VIBELYS 2.1.19 apa adanya, lewat [ClassicSpotify]: tidak ada klip = tidak ada Canvas untuk lagu ini. */
    private suspend fun classicCanvas(song: PlayingSong): Canvas {
        val api = SpotifyFeature.api
        try {
            val url =
                classic.canvasFor(song.title, song.artists.joinToString(", "), (song.durationSec ?: 0) * 1000L)
                    ?: return Canvas.None
            return Canvas.Found(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotifyException.Busy) {
            classicReason = "Spotify membatasi permintaan"
            api.canvasPausedUntil = System.currentTimeMillis() + 10 * 60_000L
        } catch (e: SpotifyException.SignInExpired) {
            classicReason = "sesi Spotify kedaluwarsa, hubungkan ulang"
        } catch (e: SpotifyException.Offline) {
            classicReason = "tidak ada jaringan"
        } catch (e: SpotifyException.Changed) {
            classicReason = "kunci kueri Spotify berubah"
        } catch (e: SpotifyException) {
            classicReason = e.message.orEmpty().take(60)
        } catch (e: Exception) {
            classicReason = e.javaClass.simpleName
            Log.w(TAG, "classic canvas lookup: ${e.javaClass.simpleName}")
        }
        return Canvas.Unavailable
    }

    /** Spotify Canvas: search, strict match (loose as a fallback), then the canvas of up to 3 ranked candidates. */
    private suspend fun currentCanvas(song: PlayingSong): Canvas {
        val api = SpotifyFeature.api
        try {
            val candidates = api.searchTracksForCanvas(CanvasMatch.searchQuery(song))
            val picks = CanvasMatch.rank(song, candidates).ifEmpty { candidates.filter { looseMatch(song, it) } }
            for (c in picks.take(3)) {
                val uri = c.uri ?: continue
                val url = api.canvasUrl(uri) ?: continue
                if (url.startsWith("https://") && url.substringBefore('?').endsWith(".mp4")) return Canvas.Found(url)
            }
            return Canvas.None
        } catch (e: CancellationException) {
            throw e
        } catch (e: SpotifyException.Busy) {
            api.canvasPausedUntil = System.currentTimeMillis() + 10 * 60_000L
        } catch (e: SpotifySignInException) {
            api.canvasPausedUntil = System.currentTimeMillis() + 60_000
        } catch (e: Exception) {
            Log.w(TAG, "canvas lookup: ${e.javaClass.simpleName}")
        }
        return Canvas.Unavailable
    }

    /** Judul dari YouTube sering berbeda tipis: artis sama, judul saling memuat, durasi selisih maksimal 10 detik. */
    private fun looseMatch(song: PlayingSong, c: SpotifyTrack): Boolean {
        val mine = TextMatch.parts(song.title, song.artists)
        val theirs = TextMatch.parts(c.title, c.artists)
        if (mine.core.isEmpty() || theirs.core.isEmpty()) return false
        if (mine.markers != theirs.markers) return false
        if (mine.core != theirs.core && !mine.core.contains(theirs.core) && !theirs.core.contains(mine.core)) return false
        if (!TextMatch.sameArtist(song.artists, c.artists)) return false
        val a = song.durationSec ?: return mine.core == theirs.core
        val b = c.durationMs?.let { (it / 1000).toInt() } ?: return mine.core == theirs.core
        return kotlin.math.abs(a - b) <= 10
    }

    private suspend fun download(prefix: String, key: String, fetch: suspend (java.io.OutputStream) -> Unit): File? {
        val name = prefix + sha(key) + ".mp4"
        val target = File(dir, name)
        val tmp = File(dir, "$name.part")
        val ok =
            withTimeoutOrNull(45_000) {
                runCatching {
                    tmp.outputStream().use { fetch(it) }
                    tmp.length() > 0 && tmp.renameTo(target)
                }.getOrElse { e -> if (e is CancellationException) throw e else false }
            } ?: false
        if (!ok) {
            tmp.delete()
            return null
        }
        trim()
        return target
    }

    /** At most 60 MB of clips; the least recently used go first. */
    private fun trim() {
        val files = dir.listFiles { f -> f.name.endsWith(".mp4") }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= MAX_TOTAL) break
            total -= f.length()
            f.delete()
        }
    }

    private fun dataSaver(): Boolean {
        if (runCatching { CanvasHooks.appDataSaver(context) }.getOrDefault(false)) return true
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return Build.VERSION.SDK_INT >= 24 && cm.isActiveNetworkMetered &&
            cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }

    private fun loadIndex() {
        if (indexLoaded) return
        indexLoaded = true
        runCatching {
            val arr = json.parseToJsonElement(indexFile.readText()) as JsonArray
            synchronized(this) {
                for (e in arr) {
                    val o = e as? JsonObject ?: continue
                    val k = (o["k"] as? JsonPrimitive)?.content ?: continue
                    val f = (o["f"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    val at = (o["t"] as? JsonPrimitive)?.longOrNull ?: continue
                    index[k] = Entry(f, at)
                }
            }
        }
    }

    private fun saveIndex() {
        runCatching {
            val text =
                synchronized(this) {
                    JsonArray(
                        index.map { (k, e) ->
                            buildJsonObject {
                                put("k", k)
                                if (e.file != null) put("f", e.file)
                                put("t", e.at)
                            }
                        },
                    ).toString()
                }
            val tmp = File(dir, "index.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(indexFile)) {
                indexFile.delete()
                tmp.renameTo(indexFile)
            }
        }
    }

    /** Drops Spotify answers when the account changes (Apple ones stay). */
    fun onSpotifyAccountChange() {
        runCatching { classic.forget() }
        loadIndex()
        synchronized(this) {
            spotifyBadUntil.clear()
            failedAt.clear()
            recent.clear()
            // hanya klip Spotify yang dipertahankan; yang lain dicari ulang dengan akun baru
            index.entries.removeAll { it.value.file?.startsWith(SPOTIFY_PREFIX) != true }
        }
        saveIndex()
    }

    companion object {
        private const val TAG = "VibelysCanvas"
        private val MISS = Any()
        private const val HIT_MS = 14L * 24 * 3600 * 1000
        private const val MISS_MS = 3L * 24 * 3600 * 1000
        private const val FAIL_MS = 10 * 60_000L
        /** Nama berkas klip Canvas (tampil layar penuh). */
        const val SPOTIFY_PREFIX = "sp_"
        private const val RETRY_MS = 60_000L

        /** Batas pencarian Canvas lewat cara 2.1.19 (token + dua kueri, termasuk ulang saat dibatasi). */
        private const val CLASSIC_MS = 40_000L
        const val MAX_FILE = 12L * 1024 * 1024
        private const val MAX_TOTAL = 60L * 1024 * 1024

        private fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(12).joinToString("") { "%02x".format(it) }

        /** The playing item as the lookups see it; null for podcast episodes and items without a title. */
        fun songOf(item: MediaItem): PlayingSong? {
            val m = item.mediaMetadata
            if (m.mediaType == MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE || item.mediaId.startsWith("local:")) return null
            val title = m.title?.toString()?.takeIf { it.isNotBlank() } ?: return null
            val artists = m.artist?.toString()?.split(", ")?.filter { it.isNotBlank() }.orEmpty()
            val extras = m.extras
            return PlayingSong(
                title = title,
                artists = artists,
                album = m.albumTitle?.toString(),
                durationSec = extras?.getInt("duration_sec", 0)?.takeIf { it > 0 },
                isVideo = extras?.getBoolean("is_video", false) == true,
            )
        }
    }
}

/** The public Apple Music web token, kept in the cache folder (it is not a secret and needs no backup). */
private class PrefsAppleTokens(context: Context) : AppleTokenStore {
    private val prefs = context.getSharedPreferences("canvas_apple", Context.MODE_PRIVATE)

    override fun load(): Pair<String, Long>? {
        val t = prefs.getString("token", null) ?: return null
        return t to prefs.getLong("exp", 0L)
    }

    override fun save(token: String, expiresAtMs: Long) {
        prefs.edit().putString("token", token).putLong("exp", expiresAtMs).apply()
    }
}
