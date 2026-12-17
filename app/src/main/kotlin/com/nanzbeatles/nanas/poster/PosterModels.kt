/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.poster

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.palette.graphics.Palette
import com.nanzbeatles.innertube.models.SongItem
import com.nanzbeatles.nanas.db.entities.Song
import kotlin.math.max
import kotlin.math.min

enum class PosterStep { MODE, SONGS, PHOTOS, CUTOUT, BACKGROUND, EDITOR }

enum class PosterMode { COLLAGE, PHOTO3D }

/** Format output untuk Mode 2 Poster: Foto statis (.PNG), Foto Live (.JPG Motion Photo), atau Video (.MP4 + lagu). */
enum class PosterOutputFormat(val label: String, val subtitle: String) {
    PHOTO(
        label = "Foto",
        subtitle = "Poster gambar statis (.PNG)",
    ),
    FOTO_LIVE(
        label = "Foto Live",
        subtitle = "Motion Photo (.JPG • 3,2 detik • 30fps)",
    ),
    VIDEO(
        label = "Video",
        subtitle = "Video animasi (.MP4 • 30fps + lagu & zoom halus foto)",
    ),
}

/** Sumber audio ketika merender poster sebagai Video (.MP4). */
enum class VideoAudioSource(val label: String) {
    SONG("Lagu Pilihan"),
    MUTE("Tanpa Audio"),
}

/** Kualitas resolusi & bitrate ekspor Poster Video (.MP4). */
enum class PosterVideoQuality(
    val label: String,
    val shortSideTarget: Int,
    val maxLongSide: Int,
    val bitrate: Int,
) {
    FHD_1080(
        label = "1080p Full HD (Tajam)",
        shortSideTarget = 1080,
        maxLongSide = 1920,
        bitrate = 14_000_000,
    ),
    HD_720(
        label = "720p HD (Cepat)",
        shortSideTarget = 720,
        maxLongSide = 1280,
        bitrate = 9_000_000,
    ),
}

enum class PosterAspect(val label: String, val ratio: Float) {
    ORIGINAL("Asli Foto", 9f / 16f),
    STORY("9:16", 9f / 16f),
    RATIO_3_4("3:4", 3f / 4f),
    PORTRAIT("4:5", 4f / 5f),
    COLLAGE("Poster", 1080f / 1526f),
    SQUARE("1:1", 1f),
    LANDSCAPE_4_3("4:3", 4f / 3f),
    WIDE_16_9("16:9", 16f / 9f),
}

enum class BackgroundMode { PHOTO, SOLID, GRADIENT }

enum class Mode2BackgroundChoice {
    ORIGINAL_PHOTO,
    BLACK_DEFAULT,
    CUSTOM_PHOTO,
    SOLID_COLOR,
    GRADIENT,
}

enum class ElementKind { BACKGROUND, CARD, CUTOUT, STICKER }

val STAR_STICKER_RES = listOf(
    com.nanzbeatles.nanas.R.drawable.sticker_star_01,
    com.nanzbeatles.nanas.R.drawable.sticker_star_02,
    com.nanzbeatles.nanas.R.drawable.sticker_star_03,
    com.nanzbeatles.nanas.R.drawable.sticker_star_04,
    com.nanzbeatles.nanas.R.drawable.sticker_star_05,
    com.nanzbeatles.nanas.R.drawable.sticker_star_06,
    com.nanzbeatles.nanas.R.drawable.sticker_star_07,
    com.nanzbeatles.nanas.R.drawable.sticker_star_08,
    com.nanzbeatles.nanas.R.drawable.sticker_star_09,
    com.nanzbeatles.nanas.R.drawable.sticker_star_10,
    com.nanzbeatles.nanas.R.drawable.sticker_star_11,
    com.nanzbeatles.nanas.R.drawable.sticker_star_12,
    com.nanzbeatles.nanas.R.drawable.sticker_star_13,
    com.nanzbeatles.nanas.R.drawable.sticker_star_14,
)

enum class SlotStatus { LOADING, DONE, ERROR }

@Immutable
data class PosterSong(
    val id: String,
    val title: String,
    val artist: String,
    val durationSec: Int,
    val thumbnailUrl: String?,
)

fun Song.toPosterSong() = PosterSong(
    id = song.id,
    title = song.title,
    artist = artists.joinToString(", ") { it.name }.ifBlank { "Artis tidak diketahui" },
    durationSec = song.duration.takeIf { it > 0 } ?: 200,
    thumbnailUrl = song.thumbnailUrl,
)

fun SongItem.toPosterSong() = PosterSong(
    id = id,
    title = title,
    artist = artists.joinToString(", ") { it.name }.ifBlank { "Artis tidak diketahui" },
    durationSec = duration?.takeIf { it > 0 } ?: 200,
    thumbnailUrl = thumbnail,
)

/**
 * Menyimpan konteks daftar putar (playlist) yang dipilih user saat menekan titik 3 -> "Buat Poster".
 */
object PosterSession {
    var playlistName: String = ""
        private set
    var playlistId: String? = null
        private set
    var browseId: String? = null
        private set
    var songs: List<PosterSong> = emptyList()
        private set
    var sessionVersion: Int = 0
        private set

    var navigateCallback: (() -> Unit)? = null

    fun openFromPlaylist(
        name: String,
        songs: List<PosterSong>,
        playlistId: String? = null,
        browseId: String? = null,
    ) {
        this.playlistName = name
        this.songs = songs
        this.playlistId = playlistId
        this.browseId = browseId
        this.sessionVersion++
        navigateCallback?.invoke()
    }
}

/**
 * Tema kartu khusus Mode 2 (Poster Foto 3D) dan Mode 2 (FotoLive):
 * - [DEFAULT_ACRYLIC]: Kartu kaca akrilik gelap 3D klasik Beatles
 * - [GLASSMORPHISM]: Kartu Glassmorphism kristal buram (frosted glass blur + iridescent specular rim + floating glass pill controls)
 */
enum class Mode2CardTheme(val label: String, val subtitle: String) {
    DEFAULT_ACRYLIC(
        label = "Akrilik Klasik",
        subtitle = "Kaca akrilik gelap 3D dengan bezel metalik",
    ),
    GLASSMORPHISM(
        label = "Glassmorphism Card",
        subtitle = "Kaca kristal buram (frosted glass) transparan berlapis cahaya",
    ),
}

/**
 * Mode animasi khusus **Mode 2 (FotoLive)**:
 * - [WAVE_AND_FLIP]: Gabungan (kartu terbang masuk dari luar layar sambil berputar flip 3D, lalu mengayun gelombang naik-turun sebelum berhenti)
 * - [FLIPPED]: Flipped saja (kartu terbang masuk dari luar layar sambil berputar flip 3D 1,5 putaran, lalu langsung berhenti tepat di posisinya)
 * - [WAVE]: Wave saja (kartu sudah berada di posisinya sejak awal, lalu mengayun naik-turun seperti gelombang yang mengalir lembut sebelum berhenti)
 */
enum class FotoLiveAnimMode(val label: String, val subtitle: String) {
    WAVE_AND_FLIP(
        label = "Wave + Flip",
        subtitle = "Gabungan terbang masuk + flip 3D lalu mengayun gelombang naik-turun",
    ),
    FLIPPED(
        label = "Flipped",
        subtitle = "Kartu terbang masuk dari luar layar sambil berputar 3D lalu berhenti",
    ),
    WAVE(
        label = "Wave",
        subtitle = "Kartu mengayun naik-turun seperti gelombang lalu berhenti",
    ),
}

/** Data satu kartu lagu di poster. [color] null = ikut warna dominan cover. */
@Immutable
data class PosterCardData(
    val song: PosterSong,
    val cover: Bitmap?,
    val autoColor: Int,
    val color: Int? = null,
    val progress: Float = 0.1f,
    val blurredCover: Bitmap? = null,
) {
    val effectiveColor: Int get() = color ?: autoColor
}

/**
 * Satu elemen yang bisa digeser/diputar/di-zoom. Posisi [cx]/[cy] adalah pecahan lebar/tinggi poster.
 * Urutan di list = urutan layer (indeks 0 paling belakang).
 */
@Immutable
data class PosterElement(
    val id: String,
    val kind: ElementKind,
    val refIndex: Int,
    val cx: Float,
    val cy: Float,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val flipX: Boolean = false,
    /** Hanya dipakai kind BACKGROUND: jumlah pita background (tinggi pita = tinggi poster / bgCount). */
    val bgCount: Int = 1,
    /** Kemiringan 3D: rotX = atas/bawah, rotY = kiri/kanan (derajat). Dipakai kartu Mode 2. */
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    /** Posisi kilau kartu Mode 2: 0 = kanan-atas, 1 = kiri-atas, 2 = kanan-atas + kanan-bawah. */
    val sparkleStyle: Int = 0,
    /** Elemen dengan group sama bergerak bersama (null = bergerak terpisah secara independen). */
    val group: String? = null,
    /** true = elemen menutupi seluruh poster (crop). */
    val fill: Boolean = false,
)

object PosterMetrics {
    const val CARD_W = 0.63f          // Mode 1: lebar kartu = 63% lebar poster (sesuai referensi 680/1080)
    const val CARD_ASPECT = 0.66f     // Mode 1: tinggi kartu = 66% lebar kartu (sesuai referensi 460/680)
    const val CUTOUT_H = 0.45f        // Mode 1: tinggi dasar cutout
    const val V_CARD_W = 0.44f        // Mode 2: kartu vertikal, lebar 44% lebar poster (sesuai referensi)
    const val V_CARD_ASPECT = 1.52f   // Mode 2: tinggi kartu = 1.52 x lebar kartu agar kontrol pause/prev/next & volume utuh
    const val MAX_V_SONGS = Int.MAX_VALUE
    const val MAX_PHOTOS = 3
    const val MAX_BACKGROUNDS = 3
    const val SONG_COUNT = 3
}

class PhotoSlot(val id: String, val uri: android.net.Uri) {
    var status by mutableStateOf(SlotStatus.LOADING)
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var engineLabel by mutableStateOf<String?>(null)
    var isCloudCutout by mutableStateOf(false)
    var statusMessage by mutableStateOf<String?>(null)
    var hdEnhanced by mutableStateOf(false)
    var hdEngineLabel by mutableStateOf<String?>(null)
    var original: Bitmap? = null
    var editor by mutableStateOf<CutoutEditor?>(null)
    var keepOriginal by mutableStateOf(false)
    /** Hasil akhir cutout karakter yang sudah dipangkas rapat ke batas karakter. */
    var finalBitmap: Bitmap? = null
    /** Background bersih yang sudah dihapus karakternya (inpainted) agar background & karakter benar-benar terpisah. */
    var cleanBackground: Bitmap? = null
    /** Bounds karakter relatif terhadap foto asli: [cxFrac, cyFrac, wFrac, hFrac]. */
    var cutoutBoundsInOriginal: FloatArray? = null
}

val CARD_COLOR_PRESETS: List<Int> = listOf(
    0xFF3E3E3E.toInt(), 0xFF5A2023.toInt(), 0xFF4E5329.toInt(), 0xFF1F3B5C.toInt(),
    0xFF3D2B56.toInt(), 0xFF1E4D3B.toInt(), 0xFF23252A.toInt(), 0xFFEDEDED.toInt(),
)

val SOLID_BG_PRESETS: List<Int> = listOf(
    0xFF000000.toInt(), 0xFF101217.toInt(), 0xFF1F3B5C.toInt(), 0xFF5E2227.toInt(),
    0xFF2B2B2B.toInt(), 0xFFE8DCC8.toInt(), 0xFF3D2B56.toInt(),
)

val GRADIENT_BG_PRESETS: List<Pair<Int, Int>> = listOf(
    0xFF2B1055.toInt() to 0xFF7597DE.toInt(),
    0xFF0F2027.toInt() to 0xFF2C5364.toInt(),
    0xFF8E2DE2.toInt() to 0xFF4A00E0.toInt(),
    0xFFFF512F.toInt() to 0xFFDD2476.toInt(),
    0xFF134E5E.toInt() to 0xFF71B280.toInt(),
)

object PosterColors {
    private const val FALLBACK = 0xFF3E3E3E.toInt()

    /** Warna kartu otomatis dari cover: diambil dari Palette lalu digelapkan agar teks putih terbaca seperti referensi. */
    fun autoCardColor(cover: Bitmap?): Int {
        if (cover == null) return FALLBACK
        return try {
            val p = Palette.from(cover).maximumColorCount(24).generate()
            val rgb = p.darkVibrantSwatch?.rgb
                ?: p.darkMutedSwatch?.rgb
                ?: p.vibrantSwatch?.rgb
                ?: p.mutedSwatch?.rgb
                ?: p.dominantSwatch?.rgb
                ?: return FALLBACK
            val hsv = FloatArray(3)
            Color.colorToHSV(rgb, hsv)
            hsv[1] = min(hsv[1], 0.72f)
            hsv[2] = max(0.22f, min(hsv[2], 0.36f))
            Color.HSVToColor(hsv)
        } catch (_: Exception) {
            FALLBACK
        }
    }
}

object PosterBlur {
    /**
     * Blur foto background. [level] 0..1. Hasil berukuran maks 480px sisi terpanjang
     * (cukup, karena tampil buram) kecuali level ~0 (mengikuti ukuran asli, maks 1280px).
     */
    fun blur(src: Bitmap, level: Float): Bitmap {
        val maxSide = if (level < 0.02f) 1280 else 480
        val s = min(1f, maxSide.toFloat() / max(src.width, src.height))
        val w = max(1, (src.width * s).toInt())
        val h = max(1, (src.height * s).toInt())
        val small = if (w == src.width && h == src.height) src else Bitmap.createScaledBitmap(src, w, h, true)
        if (level < 0.02f) return small

        val n = w * h
        val px = IntArray(n)
        small.getPixels(px, 0, w, 0, 0, w, h)
        val radius = (1 + level * 26f).toInt().coerceAtLeast(1)
        fun channel(shift: Int): FloatArray {
            var arr = FloatArray(n) { ((px[it] shr shift) and 255).toFloat() }
            repeat(3) { arr = MaskRefiner.boxFilter(arr, w, h, radius) }
            return arr
        }
        val r = channel(16)
        val g = channel(8)
        val b = channel(0)
        val out = IntArray(n) {
            (0xFF shl 24) or
                (r[it].toInt().coerceIn(0, 255) shl 16) or
                (g[it].toInt().coerceIn(0, 255) shl 8) or
                b[it].toInt().coerceIn(0, 255)
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, w, 0, 0, w, h)
        if (small !== src) small.recycle()
        return result
    }
}

/**
 * Status transformasi animasi kamera (zoom-in/out sangat pelan + gelombang tipis ~0,5x dari kartu)
 * yang diterapkan serempak ke layer BACKGROUND dan CUTOUT pada Mode 2 Foto Live & Video.
 */
@Immutable
data class PosterCameraAnimState(
    val zoom: Float = 1f,
    val dxFrac: Float = 0f,
    val dyFrac: Float = 0f,
    val rotZDeg: Float = 0f,
) {
    val isIdentity: Boolean
        get() = zoom == 1f && dxFrac == 0f && dyFrac == 0f && rotZDeg == 0f

    companion object {
        val IDENTITY = PosterCameraAnimState()
    }
}

/**
 * Status transformasi animasi per kartu untuk fitur "Foto Live" Mode 2 (1,5 detik • 4:5 • 60fps).
 */
@Immutable
data class PosterLiveCardAnimState(
    val visible: Boolean,
    val cx: Float,
    val cy: Float,
    val scale: Float,
    val rotationZ: Float,
    val rotX: Float,
    val rotY: Float,
    val motionBlurDxFrac: Float,
    val motionBlurDyFrac: Float,
    val motionBlurRotYDeg: Float,
    val motionBlurStrength: Float,
    val landingEdgeGlow: Float,
    /**
     * Posisi sapuan kilau cahaya (shine sweep) dari kiri-bawah (`0f`) menuju kanan-atas (`1f`),
     * atau `-1f` saat tidak sedang menyapu.
     */
    val shineProgress: Float = -1f,
    /** Intensitas kedipan kilau bintang optik (sparkle twinkle) di tepi & sudut kartu kaca. */
    val sparklePulse: Float = 1f,
)

/**
 * Perhitungan animasi Mode 2 (FotoLive & Video):
 * - Foto Live: 3,2 detik @ 30fps (96 frame), berakhir diam 100% identik dengan poster statis.
 * - Video (.MP4): durasi bebas (5–30 detik @ 30fps, default 10 detik), gelombang melayang kontinu
 *   halus bergaya floating elliptical wave (vertikal + drift horizontal lembut + tilt 3D kaca +
 *   kilau bintang optik berkedip) yang mengalir tenang seperti referensi TikTok.
 */
object PosterLivePhotoSpec {
    const val DURATION_SEC = 3.2f
    const val DURATION_MS = 3200L
    const val FPS = 30
    const val TOTAL_FRAMES = 96
    const val STAGGER_SEC = 0.14f
    const val FIRST_CARD_DELAY_SEC = 0.03f
    const val FLIGHT_DURATION_SEC = 1.02f
    const val WAVE_END_SEC = 2.92f
    const val SETTLED_STATIC_SEC = 2.92f

    // Periode & fase organik antar kartu mengikuti gerakan mengapung halus pada video referensi (3.3s–5.0s)
    private val CARD_BASE_PERIODS = floatArrayOf(5.0f, 3.33f, 5.0f, 5.0f, 3.33f, 4.17f)
    private val CARD_PHASE_OFFSETS = floatArrayOf(0.0f, 1.55f, 3.14f, 4.55f, 2.25f, 0.85f)
    private val CARD_AMP_SCALES = floatArrayOf(0.95f, 1.12f, 0.92f, 1.05f, 0.88f, 1.0f)

    private fun smoothStep01(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun computeContinuousShine(timeSec: Float, cardOrderIndex: Int): Float {
        val cycleSec = 4.8f
        val offset = (cardOrderIndex * 0.85f) % cycleSec
        val local = ((timeSec + offset) % cycleSec)
        val sweepDur = 1.15f
        return if (local in 0f..sweepDur) smoothStep01(local / sweepDur) else -1f
    }

    private fun computeSparklePulse(timeSec: Float, cardOrderIndex: Int, totalDurationSec: Float, loopContinuous: Boolean): Float {
        val period = if (loopContinuous) {
            val base = 2.5f + (cardOrderIndex % 3) * 0.45f
            val cycles = kotlin.math.max(1f, kotlin.math.round(totalDurationSec / base))
            totalDurationSec / cycles
        } else {
            1.6f
        }
        val phase = cardOrderIndex * 1.35f
        val s = kotlin.math.sin((timeSec / period) * 2.0 * Math.PI + phase).toFloat()
        return (0.76f + 0.36f * ((s + 1f) * 0.5f)).coerceIn(0.55f, 1.25f)
    }

    /**
     * Menghitung animasi kamera halus untuk background foto & karakter pada Mode 2 (Foto Live & Video):
     * 1. **Breathing zoom sangat pelan** (zoom masuk tipis lalu mundur lagi secara hampir tak terasa).
     * 2. **Gelombang kamera tipis ~0,5x dari gelombang kartu** (mengikuti ritme & `waveSpeed` kartu agar
     *    terasa menyatu dengan efek 3D parallax alami, dilengkapi overscan otomatis agar tidak pernah
     *    memunculkan pinggiran hitam di sudut kanvas).
     */
    fun computeCameraAnimState(
        timeSec: Float?,
        totalDurationSec: Float = DURATION_SEC,
        loopContinuous: Boolean = false,
        waveSpeed: Float = 1.0f,
    ): PosterCameraAnimState {
        if (timeSec == null) return PosterCameraAnimState.IDENTITY
        val safeWaveSpeed = waveSpeed.coerceIn(0.3f, 2.5f)
        return if (loopContinuous) {
            val durSec = totalDurationSec.coerceAtLeast(3f)
            // Breathing zoom sangat pelan (~14 detik 1 siklus penuh maju-mundur, loop mulus)
            val breathCycles = kotlin.math.max(1f, kotlin.math.round(durSec / 14f))
            val breathPeriod = durSec / breathCycles
            val breathPhase = (timeSec / breathPeriod) * 2.0 * Math.PI
            val breath01 = (0.5 * (1.0 - kotlin.math.cos(breathPhase))).toFloat().coerceIn(0f, 1f)

            // Gelombang kamera tipis ~0,5x dari gelombang kartu (card: dy=0.0155, dx=0.0056, period=5.0s)
            val camAngle = (timeSec * safeWaveSpeed / 5.0f) * (2.0 * Math.PI)
            val camSin = kotlin.math.sin(camAngle).toFloat()
            val camCos = kotlin.math.cos(camAngle).toFloat()
            val camDrift = kotlin.math.sin(camAngle + 0.55).toFloat()

            val dx = 0.0028f * camCos
            val dy = -0.0078f * camSin
            val rotZ = 0.52f * camDrift

            // Overscan tipis konstan (1.042x) + breathing zoom (+0.030x -> 1.042x..1.072x) agar 0% tepi hitam
            val rotRad = Math.toRadians(kotlin.math.abs(rotZ).toDouble())
            val minSafeZoom = 1f + 2f * kotlin.math.abs(dx) + 2f * kotlin.math.abs(dy) +
                kotlin.math.sin(rotRad).toFloat() * 1.95f
            val zoom = max(1.042f + 0.030f * breath01, minSafeZoom)

            PosterCameraAnimState(
                zoom = zoom,
                dxFrac = dx,
                dyFrac = dy,
                rotZDeg = rotZ,
            )
        } else {
            if (timeSec >= SETTLED_STATIC_SEC) return PosterCameraAnimState.IDENTITY
            val u = (timeSec / SETTLED_STATIC_SEC).coerceIn(0f, 1f)
            val sinEnv = kotlin.math.sin(u * Math.PI).toFloat()
            val env = sinEnv * sinEnv // mulai 0 -> puncak halus -> kembali 0 tepat di akhir Foto Live

            // Gelombang kamera tipis ~0,5x dari gelombang kartu Foto Live (card: dy=0.022, dx=0.0068)
            val camAngle = (u * 1.35f * safeWaveSpeed * 2.0 * Math.PI)
            val camSin = kotlin.math.sin(camAngle).toFloat()
            val camCos = kotlin.math.cos(camAngle).toFloat()

            val dx = 0.0034f * env * camCos
            val dy = -0.0100f * env * camSin
            val rotZ = 0.55f * env * camCos

            val rotRad = Math.toRadians(kotlin.math.abs(rotZ).toDouble())
            val minSafeZoom = 1f + 2f * kotlin.math.abs(dx) + 2f * kotlin.math.abs(dy) +
                kotlin.math.sin(rotRad).toFloat() * 1.95f
            val zoom = max(1f + 0.040f * env, minSafeZoom)

            PosterCameraAnimState(
                zoom = zoom,
                dxFrac = dx,
                dyFrac = dy,
                rotZDeg = rotZ,
            )
        }
    }

    /**
     * Menerapkan transformasi kamera (zoom + geser gelombang + rotasi mikro) dalam koordinat piksel kanvas
     * terpusat di `(0.5*cw, 0.5*ch)` sehingga layer BACKGROUND dan CUTOUT bergerak 100% menyatu tanpa geser.
     */
    fun applyCameraToElement(
        el: PosterElement,
        cam: PosterCameraAnimState,
        cw: Float,
        ch: Float,
    ): PosterElement {
        if (cam.isIdentity) return el
        val safeCw = cw.coerceAtLeast(1f)
        val safeCh = ch.coerceAtLeast(1f)
        val ox = (el.cx - 0.5f) * safeCw * cam.zoom
        val oy = (el.cy - 0.5f) * safeCh * cam.zoom
        val rad = Math.toRadians(cam.rotZDeg.toDouble())
        val c = kotlin.math.cos(rad).toFloat()
        val s = kotlin.math.sin(rad).toFloat()
        val rx = ox * c - oy * s
        val ry = ox * s + oy * c
        return el.copy(
            cx = 0.5f + (rx / safeCw) + cam.dxFrac,
            cy = 0.5f + (ry / safeCh) + cam.dyFrac,
            scale = el.scale * cam.zoom,
            rotation = el.rotation + cam.rotZDeg,
        )
    }

    fun computeCardState(
        el: PosterElement,
        cardOrderIndex: Int,
        timeSec: Float?,
        animMode: FotoLiveAnimMode = FotoLiveAnimMode.WAVE_AND_FLIP,
        totalDurationSec: Float = DURATION_SEC,
        loopContinuous: Boolean = false,
        waveSpeed: Float = 1.0f,
        flipSpeed: Float = 1.0f,
        totalCardCount: Int = 4,
    ): PosterLiveCardAnimState {
        // Jika tidak sedang animasi atau (khusus FotoLive non-loop) sudah melewati fase akhir,
        // kembalikan nilai statis 100% identik dengan poster asli tanpa perubahan apa pun.
        if (timeSec == null || (!loopContinuous && timeSec >= SETTLED_STATIC_SEC)) {
            return PosterLiveCardAnimState(
                visible = true,
                cx = el.cx,
                cy = el.cy,
                scale = el.scale,
                rotationZ = el.rotation,
                rotX = el.rotX,
                rotY = el.rotY,
                motionBlurDxFrac = 0f,
                motionBlurDyFrac = 0f,
                motionBlurRotYDeg = 0f,
                motionBlurStrength = 0f,
                landingEdgeGlow = 0f,
                shineProgress = -1f,
                sparklePulse = 1f,
            )
        }

        val isLeft = el.cx < 0.5f
        val durSec = totalDurationSec.coerceAtLeast(1.5f)
        val safeWaveSpeed = waveSpeed.coerceIn(0.3f, 2.5f)
        val safeFlipSpeed = flipSpeed.coerceIn(0.4f, 2.5f)
        val basePeriod = CARD_BASE_PERIODS[cardOrderIndex % CARD_BASE_PERIODS.size]
        val phaseOffset = CARD_PHASE_OFFSETS[cardOrderIndex % CARD_PHASE_OFFSETS.size]
        val ampScale = CARD_AMP_SCALES[cardOrderIndex % CARD_AMP_SCALES.size]
        val sparkleSpeedFactor = 0.7f + 0.3f * safeWaveSpeed
        val sparklePulse = computeSparklePulse(timeSec * sparkleSpeedFactor, cardOrderIndex, durSec, loopContinuous)

        // =========================================================================================
        // MODE 1: WAVE SAJA (Gelombang mengapung tenang bergaya elips + tilt kaca 3D + kilau kartu)
        // =========================================================================================
        if (animMode == FotoLiveAnimMode.WAVE) {
            if (loopContinuous) {
                // Kecepatan gelombang langsung mengikuti safeWaveSpeed (pada 1.0x & 10s, periode 5.0s / 3.33s loop mulus)
                val angle = (timeSec * safeWaveSpeed / basePeriod) * (2f * Math.PI.toFloat()) + phaseOffset
                val waveSin = kotlin.math.sin(angle.toDouble()).toFloat()
                val waveCos = kotlin.math.cos(angle.toDouble()).toFloat()
                val driftSin = kotlin.math.sin((angle + 0.55f).toDouble()).toFloat()

                val waveDy = -0.0155f * ampScale * waveSin
                val waveDx = 0.0056f * ampScale * waveCos * (if (isLeft) -1f else 1f)
                val waveRotZ = (if (isLeft) -1.9f else 1.9f) * ampScale * driftSin
                val waveRotX = 3.2f * ampScale * waveSin
                val waveRotY = (if (isLeft) 2.6f else -2.6f) * ampScale * waveCos
                val edgeShimmer = (0.28f * ((waveSin + 1f) * 0.5f)).coerceIn(0f, 0.36f)
                val shineProg = computeContinuousShine(timeSec * safeWaveSpeed, cardOrderIndex)

                return PosterLiveCardAnimState(
                    visible = true,
                    cx = el.cx + waveDx,
                    cy = el.cy + waveDy,
                    scale = el.scale,
                    rotationZ = el.rotation + waveRotZ,
                    rotX = el.rotX + waveRotX,
                    rotY = el.rotY + waveRotY,
                    motionBlurDxFrac = 0f,
                    motionBlurDyFrac = 0f,
                    motionBlurRotYDeg = 0f,
                    motionBlurStrength = 0f,
                    landingEdgeGlow = edgeShimmer,
                    shineProgress = shineProg,
                    sparklePulse = sparklePulse,
                )
            } else {
                // Foto Live (3,2 detik): amplop sin^2(pi * w) agar mulai & berakhir tepat di posisi statis
                val waveDur = WAVE_END_SEC.coerceAtLeast(1.5f)
                val w = (timeSec / waveDur).coerceIn(0f, 1f)
                val sinEnv = kotlin.math.sin(w * Math.PI).toFloat()
                val env = sinEnv * sinEnv
                val waveAngle = (w * 1.35f * safeWaveSpeed * 2f * Math.PI.toFloat()) + phaseOffset
                val waveSin = kotlin.math.sin(waveAngle.toDouble()).toFloat()
                val waveCos = kotlin.math.cos(waveAngle.toDouble()).toFloat()
                val waveDy = -0.022f * ampScale * env * waveSin
                val waveDx = 0.0068f * ampScale * env * waveCos * (if (isLeft) -1f else 1f)
                val waveRotX = 4.2f * ampScale * env * waveSin
                val waveRotY = (if (isLeft) 3.0f else -3.0f) * ampScale * env * waveCos
                val waveRotZ = (if (isLeft) -2.2f else 2.2f) * ampScale * env * waveCos
                val edgeShimmer = (0.32f * env * ((waveSin + 1f) * 0.5f)).coerceIn(0f, 0.40f)

                val shineStart1 = 0.16f + (cardOrderIndex % 4) * 0.14f
                val shineDur1 = (1.05f / safeWaveSpeed).coerceIn(0.45f, 1.45f)
                val shineStart2 = 1.58f + (cardOrderIndex % 4) * 0.14f
                val shineDur2 = (1.02f / safeWaveSpeed).coerceIn(0.45f, 1.45f)
                val shineProg = when {
                    timeSec in shineStart1..(shineStart1 + shineDur1) ->
                        smoothStep01((timeSec - shineStart1) / shineDur1)
                    timeSec in shineStart2..(shineStart2 + shineDur2) ->
                        smoothStep01((timeSec - shineStart2) / shineDur2)
                    else -> -1f
                }

                return PosterLiveCardAnimState(
                    visible = true,
                    cx = el.cx + waveDx,
                    cy = el.cy + waveDy,
                    scale = el.scale,
                    rotationZ = el.rotation + waveRotZ,
                    rotX = el.rotX + waveRotX,
                    rotY = el.rotY + waveRotY,
                    motionBlurDxFrac = 0f,
                    motionBlurDyFrac = 0f,
                    motionBlurRotYDeg = 0f,
                    motionBlurStrength = 0f,
                    landingEdgeGlow = edgeShimmer,
                    shineProgress = shineProg,
                    sparklePulse = 1f + (sparklePulse - 1f) * env,
                )
            }
        }

        // =========================================================================================
        // MODE 2 (FLIPPED SAJA) & MODE 3 (WAVE + FLIP GABUNGAN)
        // =========================================================================================
        val isFlippedOnly = (animMode == FotoLiveAnimMode.FLIPPED)
        val baseStagger = if (isFlippedOnly) 0.24f else STAGGER_SEC
        val baseFlightDur = if (isFlippedOnly) 1.75f else FLIGHT_DURATION_SEC
        var stagger = (baseStagger / safeFlipSpeed).coerceIn(0.04f, 0.55f)
        var flightDur = (baseFlightDur / safeFlipSpeed).coerceIn(0.32f, 3.60f)

        // Jaga agar seluruh kartu selesai mendarat halus sebelum batas akhir klip (tanpa lompat mendadak)
        val maxCardIdx = (totalCardCount.coerceAtLeast(1) - 1).coerceAtLeast(0)
        val maxAllowedFinish = if (loopContinuous) {
            (durSec * 0.86f).coerceAtLeast(1.2f)
        } else {
            if (isFlippedOnly) SETTLED_STATIC_SEC - 0.08f else WAVE_END_SEC - 0.50f
        }
        val rawFinish = FIRST_CARD_DELAY_SEC + maxCardIdx * stagger + flightDur
        if (rawFinish > maxAllowedFinish) {
            val avail = (maxAllowedFinish - FIRST_CARD_DELAY_SEC).coerceAtLeast(0.40f)
            val span = (maxCardIdx * stagger + flightDur).coerceAtLeast(0.40f)
            val ratio = (avail / span).coerceIn(0.20f, 1f)
            stagger *= ratio
            flightDur *= ratio
        }

        val tStart = FIRST_CARD_DELAY_SEC + cardOrderIndex * stagger

        if (timeSec <= tStart) {
            return PosterLiveCardAnimState(
                visible = false,
                cx = el.cx,
                cy = el.cy,
                scale = el.scale,
                rotationZ = el.rotation,
                rotX = el.rotX,
                rotY = el.rotY,
                motionBlurDxFrac = 0f,
                motionBlurDyFrac = 0f,
                motionBlurRotYDeg = 0f,
                motionBlurStrength = 0f,
                landingEdgeGlow = 0f,
                shineProgress = -1f,
                sparklePulse = 1f,
            )
        }

        val u = ((timeSec - tStart) / flightDur).coerceIn(0f, 1f)

        val offscreenMargin = 0.52f * el.scale.coerceAtLeast(0.75f)
        val startCx = if (isLeft) -offscreenMargin else 1f + offscreenMargin
        val startCy = el.cy + (if (el.cy < 0.5f) -0.035f else 0.035f)

        val posFactor = if (u >= 1f) {
            1f
        } else {
            val inv = u - 1f
            val overshootTension = 1.08f
            1f + inv * inv * ((overshootTension + 1f) * inv + overshootTension)
        }

        val baseCx = if (u >= 1f) el.cx else startCx + (el.cx - startCx) * posFactor
        val baseCy = if (u >= 1f) el.cy else startCy + (el.cy - startCy) * posFactor

        val rotYOffset = if (u >= 1f) {
            0f
        } else {
            val oneMinusU = 1f - u
            val spinRem = oneMinusU * oneMinusU * kotlin.math.sqrt(kotlin.math.sqrt(oneMinusU.toDouble())).toFloat()
            val fullOneAndHalfTurn = if (isLeft) -540f else 540f
            spinRem * fullOneAndHalfTurn
        }
        val baseRotY = el.rotY + rotYOffset

        val rotZOffset = if (u >= 1f) {
            0f
        } else {
            (1f - posFactor) * (if (isLeft) -16f else 16f)
        }
        val baseRotZ = el.rotation + rotZOffset

        val rotXOffset = if (u >= 1f) {
            0f
        } else {
            kotlin.math.sin(u * Math.PI).toFloat() * (1f - u) * 4.5f
        }
        val baseRotX = el.rotX + rotXOffset

        // Fase 2 (WAVE_AND_FLIP): setelah kartu mendarat (u >= 1f), lanjut gelombang elips halus
        val tLand = tStart + flightDur
        var waveDx = 0f
        var waveDy = 0f
        var waveRotX = 0f
        var waveRotY = 0f
        var waveRotZ = 0f
        if (!isFlippedOnly && timeSec > tLand) {
            if (loopContinuous) {
                val sinceLand = timeSec - tLand
                val blendIn = smoothStep01(sinceLand / 0.55f)
                val angle = (sinceLand * safeWaveSpeed / basePeriod) * (2f * Math.PI.toFloat()) + phaseOffset
                val waveSin = kotlin.math.sin(angle.toDouble()).toFloat()
                val waveCos = kotlin.math.cos(angle.toDouble()).toFloat()
                waveDy = -0.0155f * ampScale * blendIn * waveSin
                waveDx = 0.0054f * ampScale * blendIn * waveCos * (if (isLeft) -1f else 1f)
                waveRotX = 3.2f * ampScale * blendIn * waveSin
                waveRotY = (if (isLeft) 2.5f else -2.5f) * ampScale * blendIn * waveCos
                waveRotZ = (if (isLeft) -1.9f else 1.9f) * ampScale * blendIn * waveCos
            } else if (timeSec < WAVE_END_SEC) {
                val waveDur = (WAVE_END_SEC - tLand).coerceAtLeast(0.45f)
                val w = ((timeSec - tLand) / waveDur).coerceIn(0f, 1f)
                val sinEnv = kotlin.math.sin(w * Math.PI).toFloat()
                val env = sinEnv * sinEnv
                val waveAngle = (w * 1.25f * safeWaveSpeed * 2f * Math.PI.toFloat()) + phaseOffset
                val waveSin = kotlin.math.sin(waveAngle.toDouble()).toFloat()
                val waveCos = kotlin.math.cos(waveAngle.toDouble()).toFloat()
                waveDy = -0.020f * ampScale * env * waveSin
                waveDx = 0.006f * ampScale * env * waveCos * (if (isLeft) -1f else 1f)
                waveRotX = 3.8f * ampScale * env * waveSin
                waveRotY = (if (isLeft) 2.6f else -2.6f) * ampScale * env * waveCos
                waveRotZ = (if (isLeft) -2.0f else 2.0f) * ampScale * env * waveCos
            }
        }

        val blurWindow = 0.86f
        val motionBlurStrength = if (u >= blurWindow) {
            0f
        } else {
            val rem = (blurWindow - u) / blurWindow
            rem * kotlin.math.sqrt(rem.toDouble()).toFloat()
        }
        val motionBlurDxFrac = (el.cx - startCx) * 0.082f * motionBlurStrength
        val motionBlurDyFrac = (el.cy - startCy) * 0.082f * motionBlurStrength
        val motionBlurRotYDeg = (if (isLeft) -22f else 22f) * motionBlurStrength

        val landingPeakSec = tStart + flightDur * 0.95f
        val landingHalfWidthSec = if (isFlippedOnly) 0.34f else 0.24f
        val distFromLanding = kotlin.math.abs(timeSec - landingPeakSec) / landingHalfWidthSec
        val landingEdgeGlow = if (distFromLanding >= 1f) {
            0f
        } else {
            val x = 1f - distFromLanding
            x * x * (3f - 2f * x)
        }

        val shineStartSec = tStart + flightDur * 0.72f
        val shineDurSec = ((if (isFlippedOnly) 0.76f else 1.05f) / safeFlipSpeed).coerceIn(0.42f, 1.55f)
        val shineProg = if (timeSec in shineStartSec..(shineStartSec + shineDurSec)) {
            smoothStep01((timeSec - shineStartSec) / shineDurSec)
        } else if (loopContinuous && timeSec > tLand + 0.8f) {
            computeContinuousShine((timeSec - tLand) * safeWaveSpeed, cardOrderIndex)
        } else {
            -1f
        }

        return PosterLiveCardAnimState(
            visible = true,
            cx = baseCx + waveDx,
            cy = baseCy + waveDy,
            scale = el.scale,
            rotationZ = baseRotZ + waveRotZ,
            rotX = baseRotX + waveRotX,
            rotY = baseRotY + waveRotY,
            motionBlurDxFrac = motionBlurDxFrac,
            motionBlurDyFrac = motionBlurDyFrac,
            motionBlurRotYDeg = motionBlurRotYDeg,
            motionBlurStrength = motionBlurStrength,
            landingEdgeGlow = landingEdgeGlow,
            shineProgress = shineProg,
            sparklePulse = if (u >= 1f) sparklePulse else 1f,
        )
    }
}

