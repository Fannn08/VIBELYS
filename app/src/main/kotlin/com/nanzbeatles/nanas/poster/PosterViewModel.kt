/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.poster

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import androidx.datastore.preferences.core.edit
import androidx.media3.datasource.cache.SimpleCache
import com.nanzbeatles.innertube.YouTube
import com.nanzbeatles.innertube.models.WatchEndpoint
import com.nanzbeatles.innertube.utils.completed
import com.nanzbeatles.nanas.BuildConfig
import com.nanzbeatles.nanas.constants.RemoveBgApiKey
import com.nanzbeatles.nanas.db.MusicDatabase
import com.nanzbeatles.nanas.db.entities.LyricsEntity
import com.nanzbeatles.nanas.di.DownloadCache
import com.nanzbeatles.nanas.di.PlayerCache
import com.nanzbeatles.nanas.lyrics.BetterLyricsProvider
import com.nanzbeatles.nanas.lyrics.KuGouLyricsProvider
import com.nanzbeatles.nanas.lyrics.LrcLibLyricsProvider
import com.nanzbeatles.nanas.lyrics.LyricsEntry
import com.nanzbeatles.nanas.lyrics.LyricsHelper
import com.nanzbeatles.nanas.lyrics.LyricsProvider
import com.nanzbeatles.nanas.lyrics.LyricsUtils
import com.nanzbeatles.nanas.lyrics.LyricsWithProvider
import com.nanzbeatles.nanas.lyrics.MusixmatchLyricsProvider
import com.nanzbeatles.nanas.lyrics.PaxsenixLyricsProvider
import com.nanzbeatles.nanas.lyrics.RushLyricsProvider
import com.nanzbeatles.nanas.lyrics.SimpMusicLyricsProvider
import com.nanzbeatles.nanas.lyricvideo.LyricVideoShareUtils
import com.nanzbeatles.nanas.models.MediaMetadata
import com.nanzbeatles.nanas.utils.dataStore
import com.nanzbeatles.nanas.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

sealed interface PosterSaveResult {
    data class Success(val label: String) : PosterSaveResult
    data object NeedsPermission : PosterSaveResult
    data class Failed(val message: String) : PosterSaveResult
}

@HiltViewModel
class PosterViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val lyricsHelper: LyricsHelper,
    @DownloadCache private val downloadCache: SimpleCache,
    @PlayerCache private val playerCache: SimpleCache,
) : ViewModel() {

    // ------------------------------------------------------------------ navigasi wizard
    var step by mutableStateOf(PosterStep.MODE)
        private set
    var returnToEditorFromCutout by mutableStateOf(false)
        private set

    fun goTo(target: PosterStep) {
        step = target
    }

    /** Kembali satu langkah. Return false jika sudah di langkah pertama (layar harus ditutup). */
    fun back(): Boolean {
        val prev = when (step) {
            PosterStep.MODE -> return false
            PosterStep.SONGS -> PosterStep.MODE
            PosterStep.PHOTOS -> PosterStep.SONGS
            PosterStep.CUTOUT -> if (returnToEditorFromCutout) {
                returnToEditorFromCutout = false
                PosterStep.EDITOR
            } else {
                PosterStep.PHOTOS
            }
            PosterStep.BACKGROUND -> {
                if (readyPhotos.isNotEmpty() || photos.any { it.original != null }) {
                    PosterStep.CUTOUT
                } else {
                    PosterStep.PHOTOS
                }
            }
            PosterStep.EDITOR -> if (mode == PosterMode.PHOTO3D) PosterStep.SONGS else PosterStep.BACKGROUND
        }
        step = prev
        return true
    }

    // ------------------------------------------------------------------ mode
    var mode by mutableStateOf(PosterMode.COLLAGE)
        private set
    var outputFormat by mutableStateOf(PosterOutputFormat.PHOTO)
        private set
    val isFotoLiveMode: Boolean
        get() = mode == PosterMode.PHOTO3D && outputFormat == PosterOutputFormat.FOTO_LIVE
    val isVideoMode: Boolean
        get() = mode == PosterMode.PHOTO3D && outputFormat == PosterOutputFormat.VIDEO

    var mode2CardTheme by mutableStateOf(Mode2CardTheme.GLASSMORPHISM)
    var fotoLiveAnimMode by mutableStateOf(FotoLiveAnimMode.WAVE)
    /** Pengali kecepatan animasi Wave (0.3x – 2.5x, default 1.0x). */
    var waveSpeed by mutableFloatStateOf(1.0f)
    /** Pengali kecepatan animasi Flip 3D (0.4x – 2.5x, default 1.0x). */
    var flipSpeed by mutableFloatStateOf(1.0f)
    var sparkle by mutableStateOf(true)
    /** Efek pancaran cahaya (shine) khusus di kartu kaca (tidak menutupi gambar asli). */
    var posterShine by mutableStateOf(true)
    /** Animasi zoom-in & zoom-out sangat pelan pada background foto + karakter (aktif di Foto Live & Video). */
    var bgBreathZoom by mutableStateOf(true)

    // Pengaturan Video Poster (.MP4) — bebas rentang awal..akhir + pratinjau lirik sinkron + kualitas HD/FHD
    var videoAudioSource by mutableStateOf(VideoAudioSource.SONG)
    var videoAudioSong by mutableStateOf<PosterSong?>(null)
    var videoAudioStartSec by mutableFloatStateOf(0f)
    var videoAudioEndSec by mutableFloatStateOf(15f)
    var manualVideoDurationSec by mutableIntStateOf(15)
    val videoDurationSec: Int
        get() = if (videoAudioSource == VideoAudioSource.SONG) {
            (videoAudioEndSec - videoAudioStartSec).roundToInt().coerceIn(3, 300)
        } else {
            manualVideoDurationSec.coerceIn(3, 300)
        }
    var videoQuality by mutableStateOf(PosterVideoQuality.FHD_1080)

    // Lirik sinkron / teks untuk pratinjau rentang klip lagu (mirip Video Lyrics)
    var videoSongLyrics by mutableStateOf<List<LyricsEntry>>(emptyList())
        private set
    var videoSongLyricsSynced by mutableStateOf(false)
        private set
    var videoSongLyricsProvider by mutableStateOf<String?>(null)
        private set
    var videoSongLyricsLoading by mutableStateOf(false)
        private set
    private var loadedVideoLyricsSongId: String? = null
    private var videoLyricsJob: Job? = null

    val minSongs: Int get() = if (mode == PosterMode.PHOTO3D) 1 else PosterMetrics.SONG_COUNT
    val hasMaxSongs: Boolean get() = mode != PosterMode.PHOTO3D
    val maxSongs: Int get() = if (mode == PosterMode.PHOTO3D) Int.MAX_VALUE else PosterMetrics.SONG_COUNT
    val maxPhotos: Int get() = if (mode == PosterMode.PHOTO3D) 1 else PosterMetrics.MAX_PHOTOS

    /** Pilih mode & format output (Foto / Foto Live / Video). */
    fun selectMode(
        value: PosterMode,
        output: PosterOutputFormat = PosterOutputFormat.PHOTO,
        cardTheme: Mode2CardTheme = mode2CardTheme,
        animMode: FotoLiveAnimMode = fotoLiveAnimMode,
    ) {
        val effectiveOutput = if (value == PosterMode.PHOTO3D) output else PosterOutputFormat.PHOTO
        if (value == PosterMode.PHOTO3D) {
            mode2CardTheme = cardTheme
            if (effectiveOutput != PosterOutputFormat.PHOTO) {
                fotoLiveAnimMode = animMode
            }
        }
        val modeChanged = value != mode
        mode = value
        outputFormat = effectiveOutput
        if (modeChanged) {
            selectedSongs.clear()
            cards = emptyList()
            photos.clear()
            currentPhoto = 0
            customMode2Bg = null
            mode2BgChoice = Mode2BackgroundChoice.ORIGINAL_PHOTO
            bgMode = BackgroundMode.SOLID
            solidColor = SOLID_BG_PRESETS[0]
            bgRaw.clear()
            bgBlurred = emptyList()
            bgCount = 0
            videoAudioSong = null
            videoAudioStartSec = 0f
            videoAudioEndSec = 15f
            manualVideoDurationSec = 15
            videoAudioSource = VideoAudioSource.SONG
            videoSongLyrics = emptyList()
            videoSongLyricsSynced = false
            videoSongLyricsProvider = null
            videoSongLyricsLoading = false
            loadedVideoLyricsSongId = null
            videoLyricsJob?.cancel()
            waveSpeed = 1.0f
            flipSpeed = 1.0f
            returnToEditorFromCutout = false
            elements = emptyList()
            selectedId = null
            undoStack.clear()
            redoStack.clear()
            layoutSignature = ""
            historyVersion++
        }
        // Mode 2 default menggunakan rasio & resolusi Asli Foto; Mode 1 default Poster
        aspect = if (value == PosterMode.PHOTO3D) PosterAspect.ORIGINAL else PosterAspect.COLLAGE
        loadPlaylistSongsIfNeeded()
        step = PosterStep.SONGS
    }

    /** Ubah format output Mode 2 langsung di dalam Editor (Foto / Foto Live / Video). */
    fun changeOutputFormat(target: PosterOutputFormat) {
        if (mode != PosterMode.PHOTO3D) return
        outputFormat = target
        if (target == PosterOutputFormat.VIDEO) {
            if (videoAudioSong == null) {
                val song = cards.firstOrNull()?.song ?: selectedSongs.firstOrNull()
                if (song != null) selectVideoAudioSong(song)
            } else {
                loadLyricsForVideoSong(videoAudioSong)
            }
        }
    }

    fun selectVideoAudioSong(song: PosterSong) {
        val changed = videoAudioSong?.id != song.id
        videoAudioSong = song
        videoAudioSource = VideoAudioSource.SONG
        val songDur = song.durationSec.coerceAtLeast(3).toFloat()
        if (changed) {
            val prevDur = (videoAudioEndSec - videoAudioStartSec).coerceIn(3f, songDur.coerceAtMost(300f))
            val targetDur = if (prevDur < 3f) minOf(15f, songDur) else prevDur
            videoAudioStartSec = 0f
            videoAudioEndSec = targetDur.coerceAtMost(songDur)
        } else {
            val s = videoAudioStartSec.coerceIn(0f, (songDur - 3f).coerceAtLeast(0f))
            val e = videoAudioEndSec.coerceIn(s + 3f, songDur).coerceAtMost(s + 300f)
            videoAudioStartSec = s
            videoAudioEndSec = e
        }
        loadLyricsForVideoSong(song)
    }

    fun updateVideoClipRange(startSec: Float, endSec: Float) {
        val songDur = (videoAudioSong?.durationSec ?: 180).coerceAtLeast(3).toFloat()
        val s = startSec.coerceIn(0f, (songDur - 3f).coerceAtLeast(0f))
        val e = endSec.coerceIn((s + 3f).coerceAtMost(songDur), minOf(songDur, s + 300f))
        videoAudioStartSec = s
        videoAudioEndSec = e
    }

    fun applyVideoDurationPreset(seconds: Int) {
        if (videoAudioSource == VideoAudioSource.SONG) {
            val songDur = (videoAudioSong?.durationSec ?: 180).coerceAtLeast(3).toFloat()
            if (seconds <= 0) {
                videoAudioStartSec = 0f
                videoAudioEndSec = songDur.coerceAtMost(300f)
            } else {
                val dur = seconds.toFloat().coerceIn(3f, minOf(songDur, 300f))
                val targetEnd = videoAudioStartSec + dur
                if (targetEnd <= songDur) {
                    videoAudioEndSec = targetEnd
                } else {
                    videoAudioStartSec = (songDur - dur).coerceAtLeast(0f)
                    videoAudioEndSec = songDur
                }
            }
        } else {
            manualVideoDurationSec = if (seconds <= 0) 15 else seconds.coerceIn(3, 300)
        }
    }

    fun updateVideoDurationSec(sec: Int) {
        if (videoAudioSource == VideoAudioSource.SONG) {
            applyVideoDurationPreset(sec)
        } else {
            manualVideoDurationSec = sec.coerceIn(3, 300)
        }
    }

    fun loadLyricsForVideoSong(song: PosterSong?, force: Boolean = false) {
        if (song == null) {
            videoLyricsJob?.cancel()
            videoSongLyrics = emptyList()
            videoSongLyricsSynced = false
            videoSongLyricsProvider = null
            videoSongLyricsLoading = false
            loadedVideoLyricsSongId = null
            return
        }
        if (!force && song.id == loadedVideoLyricsSongId && (videoSongLyrics.isNotEmpty() || videoSongLyricsLoading)) {
            return
        }
        videoLyricsJob?.cancel()
        loadedVideoLyricsSongId = song.id
        videoSongLyricsLoading = true
        if (force || videoSongLyrics.isEmpty()) {
            videoSongLyrics = emptyList()
            videoSongLyricsSynced = false
            videoSongLyricsProvider = null
        }
        videoLyricsJob = viewModelScope.launch {
            val fetched = withContext(Dispatchers.IO) {
                fetchBestLyricsForPosterSong(song, skipCache = force)
            }
            if (loadedVideoLyricsSongId == song.id) {
                videoSongLyrics = fetched.entries
                videoSongLyricsSynced = fetched.synced
                videoSongLyricsProvider = fetched.provider
                videoSongLyricsLoading = false
            }
        }
    }

    private data class PosterLyricsFetchResult(
        val entries: List<LyricsEntry>,
        val synced: Boolean,
        val provider: String?,
    )

    private suspend fun fetchBestLyricsForPosterSong(
        song: PosterSong,
        skipCache: Boolean = false,
    ): PosterLyricsFetchResult {
        try {
            val dbSong = runCatching { database.song(song.id).firstOrNull() }.getOrNull()
            val actualDurSec = dbSong?.song?.duration?.takeIf { it > 0 } ?: song.durationSec.takeIf { it > 0 } ?: 200
            val albumTitle = dbSong?.album?.title ?: dbSong?.song?.albumName

            // 1. Cek cache DB terlebih dulu (lewati saat pengguna ketuk Muat Ulang)
            if (!skipCache) {
                val dbEntity = runCatching { database.lyrics(song.id).firstOrNull() }.getOrNull()
                val dbRaw = dbEntity?.lyrics
                if (LyricsHelper.isValidLyricsContent(dbRaw) && dbRaw != null) {
                    val (parsed, synced) = parsePosterLyricsFlexible(dbRaw, actualDurSec)
                    if (parsed.isNotEmpty()) {
                        return PosterLyricsFetchResult(parsed, synced, dbEntity.provider)
                    }
                }
            }

            val cleanedTitle = LyricsUtils.cleanTitleForSearch(song.title).ifBlank { song.title }
            val providers: List<LyricsProvider> = listOf(
                SimpMusicLyricsProvider,
                BetterLyricsProvider,
                LrcLibLyricsProvider,
                RushLyricsProvider,
                PaxsenixLyricsProvider,
                KuGouLyricsProvider,
                MusixmatchLyricsProvider,
            ).filter { it.isEnabled(context) }

            suspend fun queryAllParallel(durParam: Int): LyricsWithProvider? = coroutineScope {
                val deferreds = providers.map { provider ->
                    async {
                        try {
                            val res = withTimeoutOrNull(7_500L) {
                                provider.getLyrics(song.id, cleanedTitle, song.artist, durParam, albumTitle)
                            }
                            val text = res?.getOrNull()
                            if (LyricsHelper.isValidLyricsContent(text) && text != null) {
                                LyricsWithProvider(text, provider.name)
                            } else null
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            null
                        }
                    }
                }
                val candidates = deferreds.awaitAll().filterNotNull()
                if (candidates.isEmpty()) return@coroutineScope null
                val lrcDetect = Regex("""\[\s*\d{1,3}:\d{2}""")
                // Prioritaskan hasil yang punya timestamp sinkron daripada lirik polos
                candidates.firstOrNull { lrcDetect.containsMatchIn(it.lyrics) } ?: candidates.first()
            }

            // 2. Cari paralel ke semua provider aktif dengan durasi asli (hanya ~1-4 detik, tanpa menunggu 30 detik berurutan)
            var found = queryAllParallel(actualDurSec)

            // 3. Fallback tanpa filter durasi ketat (duration = -1) jika versi MV berbeda durasi dari versi studio
            if (found == null) {
                found = queryAllParallel(-1)
            }

            // 4. Fallback terakhir lewat endpoint resmi YouTube Music (`YouTube.next` -> `YouTube.lyrics`)
            if (found == null) {
                val ytLyrics = withTimeoutOrNull(6_000L) {
                    runCatching {
                        val endpoint = YouTube.next(WatchEndpoint(videoId = song.id)).getOrNull()?.lyricsEndpoint
                        if (endpoint != null) YouTube.lyrics(endpoint).getOrNull() else null
                    }.getOrNull()
                }
                if (LyricsHelper.isValidLyricsContent(ytLyrics) && ytLyrics != null) {
                    found = LyricsWithProvider(ytLyrics, "YouTube Music")
                }
            }

            if (found != null) {
                // Simpan ke Room DB agar pemanggilan berikutnya instan
                runCatching {
                    database.query {
                        upsert(LyricsEntity(song.id, found.lyrics, found.provider))
                    }
                }
                val (parsed, synced) = parsePosterLyricsFlexible(found.lyrics, actualDurSec)
                return PosterLyricsFetchResult(parsed, synced, found.provider)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
        }
        return PosterLyricsFetchResult(emptyList(), synced = false, provider = null)
    }

    private fun parsePosterLyricsFlexible(rawLyrics: String, durationSec: Int): Pair<List<LyricsEntry>, Boolean> {
        val strict = LyricsUtils.parseLyrics(rawLyrics)
            .mapNotNull { entry ->
                val primaryLine = entry.text.substringBefore("\n").trim()
                if (primaryLine.isBlank()) null else entry.copy(text = primaryLine)
            }
            .sortedBy { it.time }
        if (strict.isNotEmpty()) {
            return strict to true
        }

        val unescaped = rawLyrics
            .trim()
            .removePrefix("\"")
            .removeSuffix("\"")
            .replace("\\\\", "\\")
            .replace("\\n", "\n")
            .replace("\\r", "\r")

        // Fallback LRC longgar: mendukung [0:12.34], [00:12], atau multi-timestamp [00:12][01:02] teks
        val relaxedTimeRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
        val relaxedEntries = ArrayList<LyricsEntry>()
        for (rawLine in unescaped.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isBlank()) continue
            val times = relaxedTimeRegex.findAll(trimmed).toList()
            if (times.isNotEmpty()) {
                val textPart = trimmed.replace(relaxedTimeRegex, "").replace(Regex("""<\d{1,2}:\d{2}\.\d{2,3}>"""), "").trim()
                val cleaned = LyricsUtils.extractVocalistAndCleanText(textPart).first.trim()
                if (cleaned.isNotBlank()) {
                    for (m in times) {
                        val min = m.groupValues[1].toLongOrNull() ?: 0L
                        val sec = m.groupValues[2].toLongOrNull() ?: 0L
                        val fracStr = m.groupValues[3]
                        val ms = when (fracStr.length) {
                            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                            3 -> fracStr.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        relaxedEntries.add(LyricsEntry(time = min * 60_000L + sec * 1000L + ms, text = cleaned))
                    }
                }
            }
        }
        if (relaxedEntries.isNotEmpty()) {
            return relaxedEntries.sortedBy { it.time } to true
        }

        // Fallback lirik polos (tanpa timestamp): tetap tampilkan baris lirik tersebar rapi di sepanjang durasi lagu
        val metaPrefixRegex = Regex("""^\[(ti|ar|al|by|offset|re|ve|length|kana|id|au):.*]$""", RegexOption.IGNORE_CASE)
        val plainLines = unescaped.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && !metaPrefixRegex.matches(it) }
            .mapNotNull { line ->
                val cleaned = LyricsUtils.extractVocalistAndCleanText(line).first.trim()
                cleaned.takeIf { it.isNotBlank() }
            }
        if (plainLines.isEmpty()) return emptyList<LyricsEntry>() to false

        val totalMs = (durationSec.coerceIn(30, 600) * 1000L).coerceAtLeast(plainLines.size * 1500L)
        val spanMs = (totalMs - 2000L).coerceAtLeast(plainLines.size * 1000L)
        val mapped = plainLines.mapIndexed { idx, line ->
            val tMs = 1000L + (spanMs * idx) / plainLines.size.coerceAtLeast(1)
            LyricsEntry(time = tMs, text = line)
        }
        return mapped to false
    }

    /** Pilihan background Mode 2 (default Latar Foto Asli bila ada foto; fallback hitam #000000 saat belum ada foto). */
    var mode2BgChoice by mutableStateOf(Mode2BackgroundChoice.ORIGINAL_PHOTO)
        private set

    /** Background kustom foto opsional untuk Mode 2 jika user ingin mengganti background dengan foto lain. */
    var customMode2Bg by mutableStateOf<Bitmap?>(null)
        private set

    fun selectMode2BackgroundChoice(choice: Mode2BackgroundChoice) {
        mode2BgChoice = choice
        if (choice == Mode2BackgroundChoice.BLACK_DEFAULT) {
            solidColor = SOLID_BG_PRESETS[0]
        }
        syncMode2BackgroundLayer()
    }

    fun setCustomMode2Background(uri: Uri) {
        viewModelScope.launch {
            try {
                val bmp = PosterImageLoader.decode(context, uri, 1920)
                customMode2Bg = bmp
                if (mode == PosterMode.PHOTO3D) {
                    mode2BgChoice = Mode2BackgroundChoice.CUSTOM_PHOTO
                    syncMode2BackgroundLayer()
                } else {
                    bgRaw.clear()
                    bgRaw.add(bmp)
                    bgCount = bgRaw.size
                    bgMode = BackgroundMode.PHOTO
                    rebuildBlur()
                    syncMode1BackgroundLayers()
                }
            } catch (_: Exception) {
            }
        }
    }

    fun clearCustomMode2Background() {
        customMode2Bg = null
        if (mode2BgChoice == Mode2BackgroundChoice.CUSTOM_PHOTO) {
            mode2BgChoice = Mode2BackgroundChoice.ORIGINAL_PHOTO
        }
        syncMode2BackgroundLayer()
    }

    private fun syncMode2BackgroundLayer() {
        if (mode != PosterMode.PHOTO3D || elements.isEmpty()) return
        val wantsPhotoBg = (mode2BgChoice == Mode2BackgroundChoice.CUSTOM_PHOTO && customMode2Bg != null) ||
            (mode2BgChoice == Mode2BackgroundChoice.ORIGINAL_PHOTO &&
                (readyPhotos.firstOrNull()?.cleanBackground ?: readyPhotos.firstOrNull()?.original) != null)
        if (wantsPhotoBg) {
            ensureBackgroundElementPresent()
        } else {
            elements = elements.filterNot { it.kind == ElementKind.BACKGROUND }
        }
        layoutSignature = computeLayoutSignature()
    }

    fun syncMode1BackgroundLayers() {
        if (mode != PosterMode.COLLAGE || elements.isEmpty()) return
        val withoutBg = elements.filterNot { it.kind == ElementKind.BACKGROUND }
        elements = if (bgMode == BackgroundMode.PHOTO && bgBlurred.isNotEmpty()) {
            val n = bgBlurred.size
            val bgEls = (0 until n).map { i ->
                PosterElement(
                    id = UUID.randomUUID().toString(),
                    kind = ElementKind.BACKGROUND,
                    refIndex = i,
                    cx = 0.5f,
                    cy = (i + 0.5f) / n,
                    bgCount = n,
                )
            }
            bgEls + withoutBg
        } else {
            withoutBg
        }
        layoutSignature = computeLayoutSignature()
    }

    private fun ensureBackgroundElementPresent() {
        if (elements.none { it.kind == ElementKind.BACKGROUND }) {
            val bgEl = PosterElement(
                id = UUID.randomUUID().toString(),
                kind = ElementKind.BACKGROUND,
                refIndex = 0,
                cx = 0.5f,
                cy = 0.5f,
                group = null,
                fill = true,
            )
            elements = listOf(bgEl) + elements
        }
    }

    /** Background yang dikirim ke kanvas: background opsional (foto asli / kustom di Mode 2, atau kolase blur di Mode 1). */
    val canvasBackgrounds: List<Bitmap>
        get() = if (mode == PosterMode.PHOTO3D) {
            when (mode2BgChoice) {
                Mode2BackgroundChoice.CUSTOM_PHOTO -> listOfNotNull(customMode2Bg)
                Mode2BackgroundChoice.ORIGINAL_PHOTO -> {
                    val slot = readyPhotos.firstOrNull()
                    listOfNotNull(slot?.cleanBackground ?: slot?.original)
                }
                else -> emptyList()
            }
        } else {
            bgBlurred
        }

    val effectiveBgMode: BackgroundMode
        get() = if (mode == PosterMode.PHOTO3D) {
            when (mode2BgChoice) {
                Mode2BackgroundChoice.BLACK_DEFAULT,
                Mode2BackgroundChoice.SOLID_COLOR -> BackgroundMode.SOLID
                Mode2BackgroundChoice.GRADIENT -> BackgroundMode.GRADIENT
                Mode2BackgroundChoice.ORIGINAL_PHOTO,
                Mode2BackgroundChoice.CUSTOM_PHOTO -> {
                    if (canvasBackgrounds.isNotEmpty()) BackgroundMode.PHOTO else BackgroundMode.SOLID
                }
            }
        } else {
            if (bgMode == BackgroundMode.PHOTO && bgBlurred.isEmpty()) BackgroundMode.SOLID else bgMode
        }

    val effectiveSolidColor: Int
        get() = if (mode == PosterMode.PHOTO3D &&
            (mode2BgChoice == Mode2BackgroundChoice.BLACK_DEFAULT ||
                (mode2BgChoice == Mode2BackgroundChoice.ORIGINAL_PHOTO && canvasBackgrounds.isEmpty()))
        ) {
            SOLID_BG_PRESETS[0]
        } else {
            solidColor
        }

    /** Rasio kanvas efektif (lebar / tinggi). Jika ORIGINAL, mengikuti rasio foto yang dipilih. */
    val effectiveAspectRatio: Float
        get() {
            if (aspect == PosterAspect.ORIGINAL) {
                val refBmp = if (mode == PosterMode.PHOTO3D) {
                    canvasBackgrounds.firstOrNull() ?: readyPhotos.firstOrNull()?.original
                } else {
                    bgBlurred.firstOrNull() ?: readyPhotos.firstOrNull()?.original
                }
                if (refBmp != null && refBmp.width > 0 && refBmp.height > 0) {
                    return (refBmp.width.toFloat() / refBmp.height.toFloat()).coerceIn(0.35f, 2.4f)
                }
            }
            return aspect.ratio
        }

    // ------------------------------------------------------------------ lagu dari daftar putar (playlist)
    var playlistName by mutableStateOf(PosterSession.playlistName)
        private set
    var playlistLoading by mutableStateOf(false)
        private set

    private val _playlistSongs = MutableStateFlow<List<PosterSong>>(PosterSession.songs)
    val playlistSongs: StateFlow<List<PosterSong>> = _playlistSongs.asStateFlow()

    private var loadedSessionVersion = -1

    init {
        loadPlaylistSongsIfNeeded()
    }

    fun loadPlaylistSongsIfNeeded() {
        val ver = PosterSession.sessionVersion
        if (ver == loadedSessionVersion && _playlistSongs.value.isNotEmpty()) return
        loadedSessionVersion = ver
        playlistName = PosterSession.playlistName.ifBlank { "Daftar Putar" }

        val initial = PosterSession.songs
        if (initial.isNotEmpty()) {
            _playlistSongs.value = initial
            return
        }

        val pid = PosterSession.playlistId
        val bid = PosterSession.browseId
        playlistLoading = true
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                var list = emptyList<PosterSong>()
                if (!pid.isNullOrBlank()) {
                    val dbSongs = database.playlistSongs(pid).firstOrNull().orEmpty()
                    list = dbSongs
                        .map { it.song.toPosterSong() }
                }
                if (list.isEmpty() && !bid.isNullOrBlank()) {
                    val ytSongs = YouTube.playlist(bid.removePrefix("VL")).completed().getOrNull()?.songs.orEmpty()
                    list = ytSongs.map { it.toPosterSong() }
                }
                if (list.isEmpty()) {
                    val all = database.allSongs().firstOrNull().orEmpty()
                    list = all.map { it.toPosterSong() }
                }
                list
            }
            _playlistSongs.value = loaded
            playlistLoading = false
        }
    }

    val selectedSongs = mutableStateListOf<PosterSong>()

    fun toggleSong(song: PosterSong) {
        val existing = selectedSongs.indexOfFirst { it.id == song.id }
        if (existing >= 0) {
            selectedSongs.removeAt(existing)
        } else if (selectedSongs.size < maxSongs) {
            selectedSongs.add(song)
        }
    }

    var cards by mutableStateOf<List<PosterCardData>>(emptyList())
        private set
    var cardsLoading by mutableStateOf(false)
        private set

    /** Muat cover + warna kartu untuk lagu terpilih dari daftar putar, lalu lanjut ke langkah foto. */
    fun confirmSongs() {
        if (selectedSongs.size !in minSongs..maxSongs) return
        val songs = selectedSongs.toList()
        cardsLoading = true
        viewModelScope.launch {
            val defaults = if (mode == PosterMode.PHOTO3D) floatArrayOf(0.38f, 0.44f, 0.68f, 0.30f)
            else floatArrayOf(0.24f, 0.38f, 0.68f)
            val built = withContext(Dispatchers.IO) {
                songs.mapIndexed { i, s ->
                    val cover = loadCover(s.thumbnailUrl)
                    val frosted = if (cover != null) {
                        try {
                            PosterBlur.blur(cover, 0.62f)
                        } catch (_: Exception) {
                            null
                        }
                    } else null
                    val autoCol = if (mode == PosterMode.PHOTO3D) {
                        PosterColors.autoCardColor(cover)
                    } else {
                        0xFF141519.toInt()
                    }
                    PosterCardData(
                        song = s,
                        cover = cover,
                        autoColor = autoCol,
                        progress = defaults[i % defaults.size],
                        blurredCover = frosted,
                    )
                }
            }
            cards = built
            if (videoAudioSong == null || songs.none { it.id == videoAudioSong?.id }) {
                val firstSong = songs.firstOrNull()
                if (firstSong != null) {
                    selectVideoAudioSong(firstSong)
                } else {
                    videoAudioSong = null
                    videoAudioStartSec = 0f
                    videoAudioEndSec = 15f
                }
            } else {
                loadLyricsForVideoSong(videoAudioSong)
            }
            cardsLoading = false
            if (mode == PosterMode.PHOTO3D) {
                // Mode 2 langsung masuk ke Editor tanpa foto (hitam default + kartu); foto opsional ditambah dari Editor.
                enterEditor()
            } else {
                step = PosterStep.PHOTOS
            }
        }
    }

    private suspend fun loadCover(url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        return try {
            val loader = ImageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(512)
                .allowHardware(false)
                .build()
            loader.execute(request).image?.toBitmap()
        } catch (_: Exception) {
            null
        }
    }

    fun updateCardProgress(index: Int, progress: Float) {
        cards = cards.mapIndexed { i, c -> if (i == index) c.copy(progress = progress.coerceIn(0f, 1f)) else c }
    }

    fun updateCardColor(index: Int, color: Int?) {
        cards = cards.mapIndexed { i, c -> if (i == index) c.copy(color = color) else c }
    }

    // ------------------------------------------------------------------ foto orang + cutout
    val photos = mutableStateListOf<PhotoSlot>()
    var currentPhoto by mutableIntStateOf(0)
    var photoValidationMessage by mutableStateOf<String?>(null)
        private set

    var removeBgApiKey by mutableStateOf(
        context.dataStore.get(RemoveBgApiKey, "").ifBlank { BuildConfig.REMOVE_BG_API_KEY }
    )
        private set

    fun updateRemoveBgApiKey(newKey: String) {
        val cleaned = newKey.trim()
        removeBgApiKey = cleaned
        viewModelScope.launch {
            context.dataStore.edit { prefs ->
                if (cleaned.isEmpty()) prefs.remove(RemoveBgApiKey)
                else prefs[RemoveBgApiKey] = cleaned
            }
        }
    }

    private fun effectiveRemoveBgApiKey(): String =
        removeBgApiKey.ifBlank { BuildConfig.REMOVE_BG_API_KEY }.trim()

    private val remover: BackgroundRemover = HybridBackgroundRemover { effectiveRemoveBgApiKey() }
    private val processMutex = Mutex()

    fun addPhotos(uris: List<Uri>) {
        photoValidationMessage = null
        val room = maxPhotos - photos.size
        uris.take(room.coerceAtLeast(0)).forEach { uri ->
            val slot = PhotoSlot(UUID.randomUUID().toString(), uri)
            photos.add(slot)
            process(slot)
        }
    }

    fun removePhoto(slot: PhotoSlot) {
        photos.remove(slot)
        if (currentPhoto >= photos.size) currentPhoto = (photos.size - 1).coerceAtLeast(0)
    }

    fun retry(slot: PhotoSlot) = process(slot, autoAttachToEditor = step == PosterStep.EDITOR)

    fun setAndAttachPhotoInEditor(uri: Uri, useOriginalAsBg: Boolean = false) {
        photoValidationMessage = null
        photos.clear()
        currentPhoto = 0
        if (useOriginalAsBg && mode == PosterMode.PHOTO3D) {
            mode2BgChoice = Mode2BackgroundChoice.ORIGINAL_PHOTO
        }
        val slot = PhotoSlot(UUID.randomUUID().toString(), uri)
        photos.add(slot)
        process(slot, autoAttachToEditor = true)
    }

    fun addPhotosFromEditor(uris: List<Uri>) {
        if (uris.isEmpty()) return
        photoValidationMessage = null
        if (mode == PosterMode.PHOTO3D) {
            setAndAttachPhotoInEditor(uris.first())
            return
        }
        val room = maxPhotos - photos.size
        if (room <= 0) return
        uris.take(room).forEach { uri ->
            val slot = PhotoSlot(UUID.randomUUID().toString(), uri)
            photos.add(slot)
            process(slot, autoAttachToEditor = true)
        }
    }

    fun openCutoutEditorFromEditor(photoIndex: Int = 0) {
        val readyCount = photos.count { it.original != null }
        if (readyCount == 0) return
        currentPhoto = photoIndex.coerceIn(0, readyCount - 1)
        returnToEditorFromCutout = true
        step = PosterStep.CUTOUT
    }

    fun removePhotoFromEditor(photoIndex: Int = 0) {
        if (photos.isEmpty() && elements.none { it.kind == ElementKind.CUTOUT }) return
        pushHistory()
        if (mode == PosterMode.PHOTO3D) {
            photos.clear()
            currentPhoto = 0
            elements = elements.filterNot { it.kind == ElementKind.CUTOUT }
            syncMode2BackgroundLayer()
        } else {
            if (photoIndex in photos.indices) {
                photos.removeAt(photoIndex)
            }
            if (currentPhoto >= photos.size) currentPhoto = (photos.size - 1).coerceAtLeast(0)
            elements = elements.mapNotNull { el ->
                if (el.kind != ElementKind.CUTOUT) el
                else when {
                    el.refIndex == photoIndex -> null
                    el.refIndex > photoIndex -> el.copy(refIndex = el.refIndex - 1)
                    else -> el
                }
            }
        }
        if (selected == null) selectedId = null
        layoutSignature = computeLayoutSignature()
    }

    private fun process(slot: PhotoSlot, autoAttachToEditor: Boolean = false) {
        slot.status = SlotStatus.LOADING
        slot.error = null
        slot.notice = null
        slot.statusMessage = "Menyiapkan foto..."
        viewModelScope.launch {
            processMutex.withLock {
                try {
                    val decodeMax = if (mode == PosterMode.PHOTO3D) 1920 else 1440
                    val hdMax = if (mode == PosterMode.PHOTO3D) 2160 else 1920
                    if (!slot.hdEnhanced || slot.original == null) {
                        val decoded = PosterImageLoader.decode(context, slot.uri, decodeMax)
                        val hdResult = PosterHdUpscaler.upscaleBeforeCutout(
                            source = decoded,
                            targetMaxSide = hdMax,
                            onProgress = { msg -> slot.statusMessage = msg },
                        )
                        if (hdResult.bitmap !== decoded) decoded.recycle()
                        slot.original = hdResult.bitmap
                        slot.hdEngineLabel = hdResult.engineLabel
                        slot.hdEnhanced = true
                    }
                    val original = slot.original!!
                    try {
                        val outcome = CutoutEditor.create(
                            original = original,
                            remover = remover,
                            onProgress = { msg -> slot.statusMessage = msg },
                        )
                        slot.editor = outcome.editor
                        slot.engineLabel = outcome.engineLabel
                        slot.isCloudCutout = outcome.isCloud
                        slot.notice = outcome.notice
                        slot.keepOriginal = false
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (e: Throwable) {
                        slot.editor = null
                        slot.engineLabel = null
                        slot.isCloudCutout = false
                        slot.keepOriginal = false
                        slot.error = "Gagal memproses otomatis: ${e.message ?: "Error"}"
                    }
                    slot.statusMessage = null
                    slot.status = SlotStatus.DONE
                    if (autoAttachToEditor || step == PosterStep.EDITOR) {
                        slot.statusMessage = "Menyiapkan karakter ke editor..."
                        withContext(Dispatchers.Default) {
                            finalizeSlot(slot, isMode2 = mode == PosterMode.PHOTO3D)
                        }
                        slot.statusMessage = null
                        if (elements.isNotEmpty()) {
                            syncCutoutsIntoEditor(preserveCutoutTransform = false)
                        } else if (step == PosterStep.EDITOR) {
                            enterEditor()
                        }
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (e: OutOfMemoryError) {
                    slot.statusMessage = null
                    slot.status = SlotStatus.ERROR
                    slot.error = "Memori tidak cukup untuk foto ini. Coba foto yang lebih kecil."
                } catch (e: Exception) {
                    slot.statusMessage = null
                    slot.status = SlotStatus.ERROR
                    slot.error = e.message ?: "Foto gagal diproses"
                }
            }
        }
    }

    private fun finalizeSlot(slot: PhotoSlot, isMode2: Boolean) {
        val editor = slot.editor
        when {
            slot.status != SlotStatus.DONE -> {
                slot.finalBitmap = null
                slot.cleanBackground = null
                slot.cutoutBoundsInOriginal = null
            }
            slot.keepOriginal || editor == null -> {
                slot.finalBitmap = if (isMode2 && mode2BgChoice == Mode2BackgroundChoice.ORIGINAL_PHOTO) null else slot.original
                slot.cleanBackground = slot.original
                slot.cutoutBoundsInOriginal = null
            }
            else -> {
                val (cropped, bounds) = editor.finalCroppedWithBounds()
                slot.finalBitmap = cropped
                slot.cutoutBoundsInOriginal = bounds
                slot.cleanBackground = if (isMode2) {
                    editor.buildCleanBackground()
                } else {
                    slot.original
                }
            }
        }
    }

    /**
     * Pangkas cutout karakter rapat ke batas tubuh & siapkan background bersih (inpainted)
     * agar di Mode 2 karakter dan background benar-benar terpisah dan bisa digerakkan masing-masing.
     */
    fun finishCutouts() {
        viewModelScope.launch {
            val isMode2 = mode == PosterMode.PHOTO3D
            withContext(Dispatchers.Default) {
                photos.forEach { slot -> finalizeSlot(slot, isMode2 = isMode2) }
            }
            if (isMode2 || returnToEditorFromCutout) {
                returnToEditorFromCutout = false
                if (elements.isNotEmpty()) {
                    syncCutoutsIntoEditor(preserveCutoutTransform = true)
                    step = PosterStep.EDITOR
                } else {
                    enterEditor()
                }
            } else {
                step = PosterStep.BACKGROUND
            }
        }
    }

    val readyPhotos: List<PhotoSlot> get() = photos.filter { it.status == SlotStatus.DONE }

    // ------------------------------------------------------------------ background
    var bgMode by mutableStateOf(BackgroundMode.SOLID)
    var bgBlur by mutableFloatStateOf(0.72f)
    var solidColor by mutableIntStateOf(SOLID_BG_PRESETS[0])
    var gradientIndex by mutableIntStateOf(0)

    private val bgRaw = ArrayList<Bitmap>()
    var bgBlurred by mutableStateOf<List<Bitmap>>(emptyList())
        private set
    var bgLoading by mutableStateOf(false)
        private set
    var bgCount by mutableIntStateOf(0)
        private set
    private var blurJob: Job? = null

    fun addBackgrounds(uris: List<Uri>) {
        val room = PosterMetrics.MAX_BACKGROUNDS - bgRaw.size
        if (room <= 0 || uris.isEmpty()) return
        bgMode = BackgroundMode.PHOTO
        bgLoading = true
        viewModelScope.launch {
            uris.take(room).forEach { uri ->
                try {
                    bgRaw.add(PosterImageLoader.decode(context, uri, 1280))
                } catch (_: Exception) {
                    // lewati foto yang gagal dibaca
                }
            }
            bgCount = bgRaw.size
            rebuildBlur()
            syncMode1BackgroundLayers()
        }
    }

    fun removeBackgroundPhoto(index: Int) {
        if (index !in bgRaw.indices) return
        bgRaw.removeAt(index)
        bgCount = bgRaw.size
        if (bgRaw.isEmpty() && bgMode == BackgroundMode.PHOTO) {
            bgMode = BackgroundMode.SOLID
        }
        bgLoading = true
        viewModelScope.launch {
            rebuildBlur()
            syncMode1BackgroundLayers()
        }
    }

    fun useDefaultBlackBackground() {
        solidColor = SOLID_BG_PRESETS[0]
        if (mode == PosterMode.PHOTO3D) {
            selectMode2BackgroundChoice(Mode2BackgroundChoice.BLACK_DEFAULT)
        } else {
            bgMode = BackgroundMode.SOLID
            syncMode1BackgroundLayers()
        }
    }

    fun applyBlur(level: Float) {
        bgBlur = level
        bgLoading = true
        viewModelScope.launch { rebuildBlur() }
    }

    private suspend fun rebuildBlur() {
        blurJob?.cancel()
        val job = viewModelScope.launch {
            val level = bgBlur
            val result = withContext(Dispatchers.Default) { bgRaw.map { PosterBlur.blur(it, level) } }
            bgBlurred = result
            bgLoading = false
        }
        blurJob = job
        job.join()
    }

    fun canContinueFromBackground(): Boolean = true

    private fun computeLayoutSignature(): String {
        val hasCutout = readyPhotos.firstOrNull()?.finalBitmap != null
        return "$mode|$effectiveBgMode|$mode2BgChoice|${canvasBackgrounds.size}|${readyPhotos.size}|$hasCutout|${cards.joinToString(",") { it.song.id }}"
    }

    private fun syncCutoutsIntoEditor(preserveCutoutTransform: Boolean) {
        pushHistory()
        val ready = readyPhotos
        val oldCutouts = elements.filter { it.kind == ElementKind.CUTOUT }.associateBy { it.refIndex }
        val withoutCutouts = elements.filterNot { it.kind == ElementKind.CUTOUT }
        val stickers = withoutCutouts.filter { it.kind == ElementKind.STICKER }
        val baseLayers = withoutCutouts.filterNot { it.kind == ElementKind.STICKER }
        val newCutouts = ArrayList<PosterElement>()

        if (mode == PosterMode.PHOTO3D) {
            val hasCutout = ready.firstOrNull()?.finalBitmap != null
            if (hasCutout) {
                val prev = oldCutouts[0]
                val cutoutEl = if (preserveCutoutTransform && prev != null) {
                    prev.copy()
                } else {
                    val (initCx, initCy) = characterInitialCenterMode2(0)
                    PosterElement(
                        id = prev?.id ?: UUID.randomUUID().toString(),
                        kind = ElementKind.CUTOUT,
                        refIndex = 0,
                        cx = initCx,
                        cy = initCy,
                        group = null,
                        fill = false,
                    )
                }
                newCutouts.add(cutoutEl)
            }
            elements = baseLayers + newCutouts + stickers
            syncMode2BackgroundLayer()
        } else {
            val ratio = effectiveAspectRatio
            val canvasH = 1f / ratio
            val cardH = PosterMetrics.CARD_W * PosterMetrics.CARD_ASPECT
            val cardSlots = listOf(0.54f to 0.217f, 0.35f to 0.515f, 0.54f to 0.815f)
            ready.forEachIndexed { idx, slot ->
                if (slot.finalBitmap != null) {
                    val prev = oldCutouts[idx]
                    if (preserveCutoutTransform && prev != null) {
                        newCutouts.add(prev.copy())
                    } else {
                        val probe = PosterElement(
                            id = "probe",
                            kind = ElementKind.CUTOUT,
                            refIndex = idx,
                            cx = 0f,
                            cy = 0f,
                        )
                        val (cutW, cutH) = baseSize(probe, 1f, canvasH)
                        val (cardCx, cardCy) = cardSlots[idx % cardSlots.size]
                        val cardBottom = cardCy * canvasH + cardH / 2f
                        val cutCenterY = ((cardBottom - cutH / 2f) / canvasH).coerceIn(0.15f, 0.88f)
                        val lo = cutW / 2f
                        val hi = 1f - cutW / 2f
                        val rawX = cardCx + 0.118f
                        val cutCenterX = if (lo <= hi) rawX.coerceIn(lo, hi) else 0.5f
                        newCutouts.add(
                            PosterElement(
                                id = prev?.id ?: UUID.randomUUID().toString(),
                                kind = ElementKind.CUTOUT,
                                refIndex = idx,
                                cx = cutCenterX,
                                cy = cutCenterY,
                            )
                        )
                    }
                }
            }
            elements = baseLayers + newCutouts + stickers
        }
        newCutouts.lastOrNull()?.let { selectedId = it.id }
        layoutSignature = computeLayoutSignature()
    }

    fun enterEditor() {
        val sig = computeLayoutSignature()
        if (elements.isEmpty() || sig != layoutSignature) {
            buildDefaultLayout()
            layoutSignature = sig
        }
        step = PosterStep.EDITOR
    }

    // ------------------------------------------------------------------ editor: elemen & layer
    var aspect by mutableStateOf(PosterAspect.COLLAGE)
    var elements by mutableStateOf<List<PosterElement>>(emptyList())
        private set
    var selectedId by mutableStateOf<String?>(null)
        private set

    private val undoStack = ArrayList<List<PosterElement>>()
    private val redoStack = ArrayList<List<PosterElement>>()
    var historyVersion by mutableIntStateOf(0)
        private set
    private var layoutSignature = ""
    private var lastTransformMs = 0L

    val canUndo: Boolean get() = historyVersion >= 0 && undoStack.isNotEmpty()
    val canRedo: Boolean get() = historyVersion >= 0 && redoStack.isNotEmpty()

    val selected: PosterElement? get() = elements.firstOrNull { it.id == selectedId }

    private fun pushHistory() {
        undoStack.add(elements)
        if (undoStack.size > 40) undoStack.removeAt(0)
        redoStack.clear()
        historyVersion++
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(elements)
        elements = undoStack.removeAt(undoStack.size - 1)
        if (selected == null) selectedId = null
        historyVersion++
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(elements)
        elements = redoStack.removeAt(redoStack.size - 1)
        if (selected == null) selectedId = null
        historyVersion++
    }

    fun select(id: String?) {
        selectedId = id
    }

    /** Aspek (tinggi/lebar) bitmap cutout untuk foto ke-[index]; 1.5 jika tidak ada. */
    fun cutoutAspect(index: Int): Float {
        val b = readyPhotos.getOrNull(index)?.finalBitmap ?: return 1.5f
        return b.height.toFloat() / b.width.toFloat()
    }

    fun cutoutBitmap(index: Int): Bitmap? = readyPhotos.getOrNull(index)?.finalBitmap

    /** Daftar bitmap cutout per indeks foto. */
    val cutoutBitmaps: List<Bitmap?> get() = readyPhotos.map { it.finalBitmap }

    /**
     * Hitung posisi tengah default karakter (cx, cy) di kanvas Mode 2 agar pada awal dibuka
     * karakter berdiri tepat di posisi aslinya terhadap foto background, untuk rasio kanvas apa pun.
     */
    private fun characterInitialCenterMode2(photoIndex: Int): Pair<Float, Float> {
        val slot = readyPhotos.getOrNull(photoIndex) ?: return 0.5f to 0.5f
        val orig = slot.original ?: return 0.5f to 0.5f
        val bounds = slot.cutoutBoundsInOriginal ?: return 0.5f to 0.5f
        if (orig.width <= 0 || orig.height <= 0) return 0.5f to 0.5f

        val canvasRatio = effectiveAspectRatio
        val origRatio = orig.width.toFloat() / orig.height.toFloat()
        val dispWOverCw = max(1f, origRatio / canvasRatio)
        val dispHOverCh = max(1f, canvasRatio / origRatio)

        val cx = 0.5f + (bounds[0] - 0.5f) * dispWOverCw
        val cy = 0.5f + (bounds[1] - 0.5f) * dispHOverCh
        return cx to cy
    }

    /** Tata letak default zig-zag Mode 1 (100% mirip referensi Mode 1). */
    fun buildDefaultLayout() {
        if (mode == PosterMode.PHOTO3D) {
            buildPhoto3dLayout()
            return
        }
        val list = ArrayList<PosterElement>()
        val ratio = effectiveAspectRatio // lebar/tinggi
        val canvasH = 1f / ratio // tinggi poster dalam satuan lebar
        if (bgMode == BackgroundMode.PHOTO && bgBlurred.isNotEmpty()) {
            val n = bgBlurred.size
            for (i in 0 until n) {
                list.add(
                    PosterElement(
                        id = UUID.randomUUID().toString(),
                        kind = ElementKind.BACKGROUND,
                        refIndex = i,
                        cx = 0.5f,
                        cy = (i + 0.5f) / n,
                        bgCount = n,
                    )
                )
            }
        }
        val cardH = PosterMetrics.CARD_W * PosterMetrics.CARD_ASPECT
        // Koordinat zig-zag persis sesuai referensi Mode 1: kanan-atas, kiri-tengah, kanan-bawah
        val cardSlots = listOf(0.54f to 0.217f, 0.35f to 0.515f, 0.54f to 0.815f)
        val cutCount = readyPhotos.size
        cards.forEachIndexed { i, _ ->
            val (cx, cy) = cardSlots[i % cardSlots.size]
            list.add(
                PosterElement(
                    id = UUID.randomUUID().toString(),
                    kind = ElementKind.CARD,
                    refIndex = i,
                    cx = cx,
                    cy = cy,
                )
            )
            if (i < cutCount) {
                val probe = PosterElement(
                    id = "probe", kind = ElementKind.CUTOUT, refIndex = i, cx = 0f, cy = 0f
                )
                val (cutW, cutH) = baseSize(probe, 1f, canvasH)
                // Dasar cutout rata dengan tepi bawah kartu, kepala menonjol keluar dari atas kartu
                val cardBottom = cy * canvasH + cardH / 2f
                val cutCenterY = (cardBottom - cutH / 2f) / canvasH
                val lo = cutW / 2f
                val hi = 1f - cutW / 2f
                val rawX = cx + 0.118f
                val cutCenterX = if (lo <= hi) rawX.coerceIn(lo, hi) else 0.5f
                list.add(
                    PosterElement(
                        id = UUID.randomUUID().toString(),
                        kind = ElementKind.CUTOUT,
                        refIndex = i,
                        cx = cutCenterX,
                        cy = cutCenterY,
                    )
                )
            }
        }
        elements = list
        selectedId = null
        undoStack.clear()
        redoStack.clear()
        historyVersion++
    }

    /**
     * Mode 2:
     * 1. Layer BACKGROUND (foto background yang karakternya sudah dihapus/inpaint, group = null -> bisa digeser sendiri)
     * 2. Layer CARD (kartu vertikal miring perspektif 3D menghadap ke tengah)
     * 3. Layer CUTOUT (karakter yang sudah dipangkas rapat, group = null -> bisa digeser/di-zoom sendiri terpisah dari background)
     */
    private fun buildPhoto3dLayout() {
        val list = ArrayList<PosterElement>()
        val hasBg = effectiveBgMode == BackgroundMode.PHOTO && canvasBackgrounds.isNotEmpty()
        val hasCutout = readyPhotos.firstOrNull()?.finalBitmap != null
        if (hasBg) {
            list.add(
                PosterElement(
                    id = UUID.randomUUID().toString(),
                    kind = ElementKind.BACKGROUND,
                    refIndex = 0,
                    cx = 0.5f,
                    cy = 0.5f,
                    group = null,
                    fill = true,
                )
            )
        }
        // [cx, cy, rotationZ, rotY (perspektif kiri/kanan menghadap tengah), rotX, sparkleStyle]
        val baseSlots = listOf(
            floatArrayOf(0.21f, 0.24f, -5f, 14f, -2.5f, 0f),   // Kiri-atas
            floatArrayOf(0.79f, 0.23f, 5f, -14f, -2.5f, 2f),   // Kanan-atas
            floatArrayOf(0.21f, 0.71f, 4f, 15f, 3f, 3f),       // Kiri-bawah
            floatArrayOf(0.80f, 0.68f, -4f, -15f, 3f, 0f),     // Kanan-bawah
        )
        // Layout 5 kartu bergaya referensi TikTok (TL, TR, Center Hero, BL, BR) saat tidak ada cutout di tengah
        val fiveCardHeroSlots = listOf(
            floatArrayOf(0.20f, 0.25f, -5.5f, 11f, -2f, 0f),   // Kiri-atas
            floatArrayOf(0.80f, 0.20f, 5.5f, -11f, -2f, 2f),   // Kanan-atas
            floatArrayOf(0.50f, 0.42f, 0f, 0f, 0f, 1f),        // Tengah (Hero)
            floatArrayOf(0.20f, 0.72f, 3.5f, 11f, 2.5f, 3f),   // Kiri-bawah
            floatArrayOf(0.80f, 0.69f, -4.5f, -11f, 2.5f, 0f), // Kanan-bawah
        )
        val totalCards = cards.size
        val useFiveCardHero = (!hasCutout && totalCards == 5)
        val autoScale = when {
            useFiveCardHero -> 0.88f
            totalCards <= 4 -> 1f
            totalCards <= 6 -> 0.88f
            else -> (0.82f - (totalCards - 6) * 0.03f).coerceAtLeast(0.58f)
        }
        cards.forEachIndexed { i, _ ->
            val s = when {
                useFiveCardHero -> fiveCardHeroSlots[i]
                totalCards <= 4 -> baseSlots[i % baseSlots.size]
                else -> {
                    val isLeft = (i % 2 == 0)
                    val sideIndex = i / 2
                    val sideCount = ((totalCards + if (isLeft) 1 else 0) / 2).coerceAtLeast(1)
                    val yFrac = if (sideCount == 1) 0.45f else 0.18f + (0.64f * sideIndex / (sideCount - 1).toFloat())
                    val xFrac = if (isLeft) 0.21f + (sideIndex % 2) * 0.03f else 0.79f - (sideIndex % 2) * 0.03f
                    val rotZ = if (isLeft) (if (sideIndex % 2 == 0) -5f else 4f) else (if (sideIndex % 2 == 0) 5f else -4f)
                    val rotYVal = if (isLeft) 14f else -14f
                    val rotXVal = if (yFrac < 0.5f) -2.5f else 3f
                    floatArrayOf(xFrac, yFrac, rotZ, rotYVal, rotXVal, (i % 4).toFloat())
                }
            }
            list.add(
                PosterElement(
                    id = UUID.randomUUID().toString(),
                    kind = ElementKind.CARD,
                    refIndex = i,
                    cx = s[0],
                    cy = s[1],
                    scale = autoScale,
                    rotation = s[2],
                    rotY = s[3],
                    rotX = s[4],
                    sparkleStyle = s[5].toInt(),
                )
            )
        }
        if (hasCutout) {
            val (initCx, initCy) = characterInitialCenterMode2(0)
            list.add(
                PosterElement(
                    id = UUID.randomUUID().toString(),
                    kind = ElementKind.CUTOUT,
                    refIndex = 0,
                    cx = initCx,
                    cy = initCy,
                    group = null,
                    fill = false,
                )
            )
        }
        elements = list
        selectedId = null
        undoStack.clear()
        redoStack.clear()
        historyVersion++
    }

    fun resetLayout() {
        val keep = undoStack.toList()
        val before = elements
        buildDefaultLayout()
        undoStack.addAll(keep)
        undoStack.add(before)
        historyVersion++
    }

    /** Reset posisi/skala/rotasi elemen yang sedang dipilih saja (mis. hanya Karakter atau hanya Background). */
    fun resetSelectedElement() {
        val sel = selected ?: return
        pushHistory()
        elements = elements.map { el ->
            if (el.id != sel.id) el else {
                when (el.kind) {
                    ElementKind.BACKGROUND -> el.copy(
                        cx = 0.5f,
                        cy = if (mode == PosterMode.PHOTO3D) 0.5f else (el.refIndex + 0.5f) / el.bgCount.coerceAtLeast(1),
                        scale = 1f,
                        rotation = 0f,
                        flipX = false,
                    )
                    ElementKind.CUTOUT -> {
                        val (initCx, initCy) = if (mode == PosterMode.PHOTO3D) {
                            characterInitialCenterMode2(el.refIndex)
                        } else {
                            0.5f to 0.5f
                        }
                        el.copy(cx = initCx, cy = initCy, scale = 1f, rotation = 0f, flipX = false)
                    }
                    else -> el.copy(scale = 1f, rotation = 0f, flipX = false)
                }
            }
        }
    }

    fun changeAspect(value: PosterAspect) {
        if (aspect == value) return
        val oldRatio = effectiveAspectRatio
        aspect = value
        val newRatio = effectiveAspectRatio
        if (mode == PosterMode.PHOTO3D && oldRatio != newRatio) {
            // Sesuaikan posisi default karakter jika belum digeser jauh atau proporsikan dengan rasio baru
            val slot = readyPhotos.firstOrNull()
            val orig = slot?.original
            val bounds = slot?.cutoutBoundsInOriginal
            if (orig != null && bounds != null && orig.width > 0 && orig.height > 0) {
                val origRatio = orig.width.toFloat() / orig.height.toFloat()
                val oldDispW = max(1f, origRatio / oldRatio)
                val oldDispH = max(1f, oldRatio / origRatio)
                val newDispW = max(1f, origRatio / newRatio)
                val newDispH = max(1f, newRatio / origRatio)
                elements = elements.map { el ->
                    if (el.kind == ElementKind.CUTOUT) {
                        val relX = (el.cx - 0.5f) / oldDispW
                        val relY = (el.cy - 0.5f) / oldDispH
                        el.copy(
                            cx = 0.5f + relX * newDispW,
                            cy = 0.5f + relY * newDispH,
                        )
                    } else el
                }
            }
        }
    }

    private fun targetIds(): Set<String> {
        val sel = selected ?: return emptySet()
        val g = sel.group
        return if (g == null) setOf(sel.id) else elements.filter { it.group == g }.map { it.id }.toSet()
    }

    fun transformSelected(dxFrac: Float, dyFrac: Float, zoom: Float, rotationDeg: Float) {
        val ids = targetIds()
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastTransformMs > 500L) pushHistory()
        lastTransformMs = now
        elements = elements.map {
            if (it.id !in ids) it else it.copy(
                cx = it.cx + dxFrac,
                cy = it.cy + dyFrac,
                scale = (it.scale * zoom).coerceIn(0.15f, 5f),
                rotation = it.rotation + rotationDeg,
            )
        }
    }

    fun setSelectedX(cxFrac: Float) = editSelectedDebounced(single = true) { it.copy(cx = cxFrac.coerceIn(-0.5f, 1.5f)) }
    fun setSelectedY(cyFrac: Float) = editSelectedDebounced(single = true) { it.copy(cy = cyFrac.coerceIn(-0.5f, 1.5f)) }
    fun setSelectedRotation(deg: Float) = editSelectedDebounced { it.copy(rotation = deg) }
    fun setSelectedScale(s: Float) = editSelectedDebounced { it.copy(scale = s.coerceIn(0.15f, 5f)) }
    fun setSelectedTiltX(deg: Float) = editSelectedDebounced(single = true) { it.copy(rotX = deg.coerceIn(-70f, 70f)) }
    fun setSelectedTiltY(deg: Float) = editSelectedDebounced(single = true) { it.copy(rotY = deg.coerceIn(-70f, 70f)) }
    fun flipSelected() = editSelected { it.copy(flipX = !it.flipX) }

    /** Untuk slider: riwayat undo hanya dicatat sekali per gerakan, bukan per tick. */
    private fun editSelectedDebounced(single: Boolean = false, block: (PosterElement) -> PosterElement) {
        val ids = if (single) setOfNotNull(selectedId) else targetIds()
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastTransformMs > 500L) pushHistory()
        lastTransformMs = now
        elements = elements.map { if (it.id in ids) block(it) else it }
    }

    private fun editSelected(block: (PosterElement) -> PosterElement) {
        val ids = targetIds()
        if (ids.isEmpty()) return
        pushHistory()
        elements = elements.map { if (it.id in ids) block(it) else it }
    }

    fun bringForward() = moveLayer(+1)
    fun sendBackward() = moveLayer(-1)

    private fun moveLayer(delta: Int) {
        val id = selectedId ?: return
        val idx = elements.indexOfFirst { it.id == id }
        val target = idx + delta
        if (idx < 0 || target !in elements.indices) return
        pushHistory()
        val mutable = elements.toMutableList()
        val item = mutable.removeAt(idx)
        mutable.add(target, item)
        elements = mutable
    }

    fun deleteSelected() {
        val ids = targetIds()
        if (ids.isEmpty()) return
        pushHistory()
        elements = elements.filter { it.id !in ids }
        selectedId = null
    }

    /**
     * Cari elemen yang disentuh di posisi ([px],[py]) pada kanvas berukuran [cw] x [ch] piksel.
     * Area transparan cutout diabaikan agar elemen di belakangnya (kartu atau background) bisa dipilih.
     */
    fun hitTest(px: Float, py: Float, cw: Float, ch: Float): String? {
        for (el in elements.asReversed()) {
            val (bw, bh) = baseSize(el, cw, ch)
            val dx = px - el.cx * cw
            val dy = py - el.cy * ch
            val rad = Math.toRadians(el.rotation.toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            var lx = (dx * c + dy * s) / el.scale
            val ly = (-dx * s + dy * c) / el.scale
            if (el.flipX) lx = -lx
            if (lx < -bw / 2f || lx > bw / 2f || ly < -bh / 2f || ly > bh / 2f) continue
            if (el.kind == ElementKind.CUTOUT) {
                val bmp = cutoutBitmap(el.refIndex) ?: continue
                val bx = ((lx + bw / 2f) / bw * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                val by = ((ly + bh / 2f) / bh * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                val alpha = (bmp.getPixel(bx, by) ushr 24) and 255
                if (alpha < 16) continue
            }
            return el.id
        }
        return null
    }

    /** Ukuran dasar elemen (sebelum scale) dalam piksel kanvas. */
    fun baseSize(el: PosterElement, cw: Float, ch: Float): Pair<Float, Float> = when (el.kind) {
        ElementKind.CARD -> {
            if (mode == PosterMode.PHOTO3D) {
                // Proporsional di semua resolusi (9:16, 4:5, 3:4, 1:1, 4:3, 16:9) agar kartu tidak melebihi tinggi kanvas
                val maxWByHeight = (ch * 0.385f) / PosterMetrics.V_CARD_ASPECT
                val w = kotlin.math.min(cw * PosterMetrics.V_CARD_W, maxWByHeight)
                w to w * PosterMetrics.V_CARD_ASPECT
            } else {
                val maxWByHeight = (ch * 0.30f) / PosterMetrics.CARD_ASPECT
                val w = kotlin.math.min(cw * PosterMetrics.CARD_W, maxWByHeight)
                w to w * PosterMetrics.CARD_ASPECT
            }
        }
        ElementKind.CUTOUT -> {
            if (mode == PosterMode.PHOTO3D) {
                val slot = readyPhotos.getOrNull(el.refIndex)
                val orig = slot?.original
                val cutBmp = slot?.finalBitmap
                if (orig != null && cutBmp != null && orig.width > 0 && orig.height > 0) {
                    val sc = max(cw / orig.width.toFloat(), ch / orig.height.toFloat())
                    (cutBmp.width * sc) to (cutBmp.height * sc)
                } else {
                    var h = ch * 0.72f
                    var w = h / cutoutAspect(el.refIndex)
                    if (w > cw * 0.85f) {
                        val f = (cw * 0.85f) / w
                        w *= f
                        h *= f
                    }
                    w to h
                }
            } else if (el.fill) {
                cw to ch
            } else {
                var h = cw * PosterMetrics.CUTOUT_H
                var w = h / cutoutAspect(el.refIndex)
                val maxW = cw * 0.72f
                if (w > maxW) {
                    val f = maxW / w
                    w *= f
                    h *= f
                }
                w to h
            }
        }
        ElementKind.BACKGROUND -> {
            if (el.fill) {
                val bgBmp = canvasBackgrounds.getOrNull(el.refIndex)
                if (bgBmp != null && bgBmp.width > 0 && bgBmp.height > 0) {
                    val sc = max(cw / bgBmp.width.toFloat(), ch / bgBmp.height.toFloat())
                    (bgBmp.width * sc) to (bgBmp.height * sc)
                } else {
                    cw to ch
                }
            } else {
                cw to (ch / el.bgCount.coerceAtLeast(1))
            }
        }
        ElementKind.STICKER -> {
            val sz = kotlin.math.min(cw, ch) * 0.28f
            sz to sz
        }
    }

    fun addSticker(index: Int) {
        pushHistory()
        val el = PosterElement(
            id = UUID.randomUUID().toString(),
            kind = ElementKind.STICKER,
            refIndex = index.coerceIn(0, STAR_STICKER_RES.lastIndex),
            cx = 0.5f,
            cy = 0.5f,
            scale = 1f,
        )
        elements = elements + el
        selectedId = el.id
    }

    // ------------------------------------------------------------------ export
    fun save(bitmap: Bitmap, onDone: (PosterSaveResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { writeToGallery(bitmap) }
            onDone(result)
        }
    }

    fun share(bitmap: Bitmap, onReady: (Uri?) -> Unit) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                try {
                    val dir = File(context.cacheDir, "images").apply { mkdirs() }
                    val file = File(dir, "poster_${System.currentTimeMillis()}.png")
                    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
                } catch (_: Exception) {
                    null
                }
            }
            onReady(uri)
        }
    }

    private fun writeToGallery(bitmap: Bitmap): PosterSaveResult {
        val name = "Beatles_Poster_${System.currentTimeMillis()}"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.png")
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/VIBELYS")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return PosterSaveResult.Failed("Gagal membuat file di galeri")
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        resolver.delete(uri, null, null)
                        return PosterSaveResult.Failed("Gagal menulis gambar")
                    }
                } ?: return PosterSaveResult.Failed("Gagal membuka file tujuan")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                PosterSaveResult.Success("Pictures/VIBELYS")
            } else {
                val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                if (!granted) return PosterSaveResult.NeedsPermission
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "VIBELYS"
                ).apply { mkdirs() }
                val file = File(dir, "$name.png")
                FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                android.media.MediaScannerConnection.scanFile(
                    context, arrayOf(file.absolutePath), arrayOf("image/png"), null
                )
                PosterSaveResult.Success("Pictures/VIBELYS")
            }
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if (msg.contains("ENOSPC", ignoreCase = true) || msg.contains("space", ignoreCase = true)) {
                PosterSaveResult.Failed("Penyimpanan penuh")
            } else {
                PosterSaveResult.Failed(msg.ifBlank { "Gagal menyimpan poster" })
            }
        }
    }

    /**
     * Siapkan kanvas Mode 2 untuk fitur Foto Live (3,2 detik • 30fps • resolusi gambar asli):
     * - Mempertahankan rasio & resolusi foto asli (PosterAspect.ORIGINAL) atau rasio pilihan user
     * - Memastikan urutan layer: Latar Belakang (paling belakang) -> Kartu Musik (tengah) -> Karakter/Pria (paling depan)
     *   agar kartu melintas di belakang karakter dan frame terakhir tetap 100% identik dengan poster.
     */
    fun prepareLivePhotoMode2() {
        if (mode != PosterMode.PHOTO3D) return
        val bgs = elements.filter { it.kind == ElementKind.BACKGROUND }
        val cardsList = elements.filter { it.kind == ElementKind.CARD }
        val cutoutsList = elements.filter { it.kind == ElementKind.CUTOUT }
        val stickersList = elements.filter { it.kind == ElementKind.STICKER }
        val ordered = bgs + cardsList + cutoutsList + stickersList
        if (ordered.map { it.id } != elements.map { it.id }) {
            elements = ordered
        }
    }

    /**
     * Mengembalikan resolusi piksel tajam `(width, height)` untuk ekspor Foto `.PNG` & Foto Live `.JPG`.
     * Di Mode 2, sisi pendek dipastikan minimal `1080px` (maks sisi panjang `2160px`) agar kartu kaca,
     * teks, cover album, dan kilau bintang selalu tajam tanpa blur.
     */
    fun targetExportResolution(): Pair<Int, Int> {
        val rawPair = run {
            val refBmp = if (mode == PosterMode.PHOTO3D) {
                canvasBackgrounds.firstOrNull() ?: readyPhotos.firstOrNull()?.original
            } else {
                bgBlurred.firstOrNull() ?: readyPhotos.firstOrNull()?.original
            }
            val defaultH = (1080f / PosterAspect.ORIGINAL.ratio).roundToInt()
            val origW = refBmp?.width?.takeIf { it > 0 } ?: 1080
            val origH = refBmp?.height?.takeIf { it > 0 } ?: defaultH
            if (aspect == PosterAspect.ORIGINAL) {
                origW.coerceAtLeast(320) to origH.coerceAtLeast(320)
            } else {
                val r = effectiveAspectRatio.coerceIn(0.35f, 2.4f)
                val maxSide = max(origW, origH).coerceAtLeast(1080)
                if (r <= 1f) {
                    val h = maxSide
                    val w = (h * r).roundToInt().coerceAtLeast(320)
                    w to h
                } else {
                    val w = maxSide
                    val h = (w / r).roundToInt().coerceAtLeast(320)
                    w to h
                }
            }
        }
        if (mode != PosterMode.PHOTO3D) return rawPair
        var w = rawPair.first.toFloat()
        var h = rawPair.second.toFloat()
        val shortSide = min(w, h)
        if (shortSide < 1080f) {
            val up = 1080f / shortSide
            w *= up
            h *= up
        }
        val longSide = max(w, h)
        if (longSide > 2160f) {
            val down = 2160f / longSide
            w *= down
            h *= down
        }
        return w.roundToInt().coerceAtLeast(320) to h.roundToInt().coerceAtLeast(320)
    }

    /**
     * Membuat instance [PosterNativeRenderer] yang 100% thread-safe (mengambil snapshot seluruh state Compose
     * saat dipanggil) untuk merender Foto `.PNG`, Foto Live `.JPG`, dan Video `.MP4` pada resolusi penuh tajam.
     */
    fun createNativeRenderer(
        width: Int,
        height: Int,
        loopContinuous: Boolean,
        animDurationSec: Float,
    ): PosterNativeRenderer {
        val currentMode = mode
        val elementsSnapshot = elements.toList()
        val cardsSnapshot = cards.toList()
        val readySnapshot = readyPhotos.toList()
        val cutoutsSnapshot = readySnapshot.map { it.finalBitmap }
        val backgroundsSnapshot = canvasBackgrounds.toList()
        val origPhotoDims: Map<Int, Pair<Int, Int>> = readySnapshot.mapIndexedNotNull { idx, slot ->
            val o = slot.original
            if (o != null && o.width > 0 && o.height > 0) idx to (o.width to o.height) else null
        }.toMap()
        val cutoutDims: Map<Int, Pair<Int, Int>> = readySnapshot.mapIndexedNotNull { idx, slot ->
            val c = slot.finalBitmap
            if (c != null && c.width > 0 && c.height > 0) idx to (c.width to c.height) else null
        }.toMap()
        val bgDims: Map<Int, Pair<Int, Int>> = backgroundsSnapshot.mapIndexedNotNull { idx, b ->
            if (!b.isRecycled && b.width > 0 && b.height > 0) idx to (b.width to b.height) else null
        }.toMap()

        val pureBaseSize: (PosterElement, Float, Float) -> Pair<Float, Float> = { el, cw, ch ->
            when (el.kind) {
                ElementKind.CARD -> {
                    if (currentMode == PosterMode.PHOTO3D) {
                        val maxWByHeight = (ch * 0.385f) / PosterMetrics.V_CARD_ASPECT
                        val w = min(cw * PosterMetrics.V_CARD_W, maxWByHeight)
                        w to w * PosterMetrics.V_CARD_ASPECT
                    } else {
                        val maxWByHeight = (ch * 0.30f) / PosterMetrics.CARD_ASPECT
                        val w = min(cw * PosterMetrics.CARD_W, maxWByHeight)
                        w to w * PosterMetrics.CARD_ASPECT
                    }
                }
                ElementKind.CUTOUT -> {
                    val cDim = cutoutDims[el.refIndex]
                    val cAspect = if (cDim != null && cDim.first > 0) cDim.second.toFloat() / cDim.first.toFloat() else 1.5f
                    if (currentMode == PosterMode.PHOTO3D) {
                        val oDim = origPhotoDims[el.refIndex]
                        if (oDim != null && cDim != null) {
                            val sc = max(cw / oDim.first.toFloat(), ch / oDim.second.toFloat())
                            (cDim.first * sc) to (cDim.second * sc)
                        } else {
                            var h = ch * 0.72f
                            var w = h / cAspect
                            if (w > cw * 0.85f) {
                                val f = (cw * 0.85f) / w
                                w *= f
                                h *= f
                            }
                            w to h
                        }
                    } else if (el.fill) {
                        cw to ch
                    } else {
                        var h = cw * PosterMetrics.CUTOUT_H
                        var w = h / cAspect
                        val maxW = cw * 0.72f
                        if (w > maxW) {
                            val f = maxW / w
                            w *= f
                            h *= f
                        }
                        w to h
                    }
                }
                ElementKind.BACKGROUND -> {
                    if (el.fill) {
                        val bDim = bgDims[el.refIndex]
                        if (bDim != null) {
                            val sc = max(cw / bDim.first.toFloat(), ch / bDim.second.toFloat())
                            (bDim.first * sc) to (bDim.second * sc)
                        } else {
                            cw to ch
                        }
                    } else {
                        cw to (ch / el.bgCount.coerceAtLeast(1))
                    }
                }
                ElementKind.STICKER -> {
                    val sz = min(cw, ch) * 0.28f
                    sz to sz
                }
            }
        }

        return PosterNativeRenderer(
            context = context,
            width = width,
            height = height,
            elements = elementsSnapshot,
            cards = cardsSnapshot,
            cutouts = cutoutsSnapshot,
            backgrounds = backgroundsSnapshot,
            bgMode = effectiveBgMode,
            solidColor = effectiveSolidColor,
            gradient = GRADIENT_BG_PRESETS[gradientIndex.coerceIn(0, GRADIENT_BG_PRESETS.lastIndex)],
            baseSize = pureBaseSize,
            mode = currentMode,
            mode2CardTheme = mode2CardTheme,
            fotoLiveAnimMode = fotoLiveAnimMode,
            sparkle = sparkle,
            posterShine = posterShine,
            bgBreathZoom = bgBreathZoom,
            animDurationSec = animDurationSec,
            loopContinuous = loopContinuous,
            waveSpeed = waveSpeed,
            flipSpeed = flipSpeed,
        )
    }

    /** Menyiapkan file audio AAC (.m4a) untuk ekspor Video Poster sesuai pilihan user. */
    suspend fun resolveVideoAudioFile(
        onProgress: (String, Float) -> Unit,
    ): Result<File?> {
        val durMs = videoDurationSec.coerceIn(3, 300) * 1000L
        return when (videoAudioSource) {
            VideoAudioSource.MUTE -> Result.success(null)
            VideoAudioSource.SONG -> {
                val song = videoAudioSong ?: cards.firstOrNull()?.song ?: return Result.success(null)
                val startMs = (videoAudioStartSec.coerceAtLeast(0f) * 1000f).toLong()
                runCatching {
                    LyricVideoShareUtils.resolveAudioClip(
                        context = context,
                        mediaId = song.id,
                        startTimeMs = startMs,
                        durationMs = durMs,
                        downloadCache = downloadCache,
                        playerCache = playerCache,
                        onProgress = { msg, p -> onProgress(msg, (p * 0.18f).coerceIn(0f, 0.18f)) },
                    )
                }
            }
        }
    }

    fun createTempPosterVideoFile(): File {
        val dir = File(context.cacheDir, "images").apply { mkdirs() }
        return File(dir, "Beatles_Poster_${System.currentTimeMillis()}.mp4")
    }

    fun sharePosterVideoFile(file: File): Uri? {
        return try {
            FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
        } catch (_: Exception) {
            null
        }
    }

    fun savePosterVideoFile(file: File, onDone: (PosterSaveResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { writePosterVideoToGallery(file) }
            onDone(result)
        }
    }

    private fun writePosterVideoToGallery(mp4File: File): PosterSaveResult {
        if (!mp4File.exists() || mp4File.length() <= 0L) {
            return PosterSaveResult.Failed("File video poster tidak ditemukan")
        }
        val name = "Beatles_Poster_${System.currentTimeMillis()}"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.mp4")
                    put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/VIBELYS")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return PosterSaveResult.Failed("Gagal membuat file video di galeri")
                resolver.openOutputStream(uri)?.use { out ->
                    mp4File.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: return PosterSaveResult.Failed("Gagal membuka file tujuan video")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                PosterSaveResult.Success("Movies/VIBELYS ($name.mp4 • Video Poster)")
            } else {
                val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                if (!granted) return PosterSaveResult.NeedsPermission
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "VIBELYS"
                ).apply { mkdirs() }
                val outFile = File(dir, "$name.mp4")
                mp4File.copyTo(outFile, overwrite = true)
                android.media.MediaScannerConnection.scanFile(
                    context, arrayOf(outFile.absolutePath), arrayOf("video/mp4"), null
                )
                PosterSaveResult.Success("Movies/VIBELYS ($name.mp4 • Video Poster)")
            }
        } catch (e: Exception) {
            PosterSaveResult.Failed(e.message?.ifBlank { null } ?: "Gagal menyimpan video poster")
        }
    }

    fun createTempLivePhotoFile(): File {
        val dir = File(context.cacheDir, "images").apply { mkdirs() }
        return File(dir, "MVIMG_Beatles_${System.currentTimeMillis()}.jpg")
    }

    fun shareLivePhotoFile(file: File): Uri? {
        return try {
            FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
        } catch (_: Exception) {
            null
        }
    }

    fun saveLivePhotoFile(file: File, onDone: (PosterSaveResult) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { writeMotionPhotoToGallery(file) }
            onDone(result)
        }
    }

    private fun writeMotionPhotoToGallery(motionJpegFile: File): PosterSaveResult {
        if (!motionJpegFile.exists() || motionJpegFile.length() <= 0L) {
            return PosterSaveResult.Failed("File Foto Live tidak ditemukan")
        }
        val name = "MVIMG_Beatles_${System.currentTimeMillis()}"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.jpg")
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/VIBELYS")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return PosterSaveResult.Failed("Gagal membuat file Foto Live di galeri")
                resolver.openOutputStream(uri)?.use { out ->
                    motionJpegFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                } ?: return PosterSaveResult.Failed("Gagal membuka file tujuan Foto Live")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                PosterSaveResult.Success("Pictures/VIBELYS ($name.jpg • Foto Live / Motion Photo)")
            } else {
                val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                if (!granted) return PosterSaveResult.NeedsPermission
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "VIBELYS"
                ).apply { mkdirs() }
                val outFile = File(dir, "$name.jpg")
                motionJpegFile.copyTo(outFile, overwrite = true)
                android.media.MediaScannerConnection.scanFile(
                    context, arrayOf(outFile.absolutePath), arrayOf("image/jpeg"), null
                )
                PosterSaveResult.Success("Pictures/VIBELYS ($name.jpg • Foto Live / Motion Photo)")
            }
        } catch (e: Exception) {
            PosterSaveResult.Failed(e.message?.ifBlank { null } ?: "Gagal menyimpan Foto Live")
        }
    }

    override fun onCleared() {
        videoLyricsJob?.cancel()
        remover.close()
        super.onCleared()
    }
}
