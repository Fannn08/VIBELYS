package com.zann.music.feature.kinetic

import android.os.Build
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.zann.music.feature.lyrics.LyricsFonts

// ---------------------------------------------------------------- angka deterministik

/** Acak yang selalu sama untuk masukan yang sama (0..1). Tidak menyimpan state, jadi aman untuk seek. */
internal fun hash01(seed: Long, a: Int, b: Int = 0): Float {
    var x = seed xor (a.toLong() * -7046029254386353131L) xor (b.toLong() * -4658895280553007687L)
    x = (x xor (x ushr 30)) * -4658895280553007687L
    x = (x xor (x ushr 27)) * -7723592293110705685L
    x = x xor (x ushr 31)
    return ((x ushr 40) and 0xFFFFFFL).toFloat() / 16777216f
}

/** Pengacak berurutan untuk perencanaan (dipakai sekali saat menyusun adegan). */
internal class Rng(seed: Long) {
    private var n = 0
    private val s = seed
    fun float(): Float = hash01(s, n++, 17)
    fun int(bound: Int): Int = (float() * bound).toInt().coerceIn(0, (bound - 1).coerceAtLeast(0))
}

// ---------------------------------------------------------------- easing

internal fun easeOut(x: Float): Float { val k = 1f - x.coerceIn(0f, 1f); return 1f - k * k * k }
internal fun easeInOut(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
internal fun easeIn(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * t }

/** Melewati 1 sedikit lalu kembali (efek pegas). */
internal fun backOut(x: Float): Float {
    val t = x.coerceIn(0f, 1f) - 1f
    val s = 1.70158f
    return 1f + t * t * ((s + 1f) * t + s)
}

/** Bagian x di antara a dan b, dipotong 0..1. */
internal fun seg(x: Float, a: Float, b: Float): Float = if (b == a) (if (x >= b) 1f else 0f) else ((x - a) / (b - a)).coerceIn(0f, 1f)

internal fun mixF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun Color.mix(other: Color, t: Float): Color = lerp(this, other, t.coerceIn(0f, 1f))

// ---------------------------------------------------------------- blur gerak

private val CAN_BLUR = Build.VERSION.SDK_INT >= 31

/** Blur arah (rx horizontal, ry vertikal) untuk kesan blur gerak. Di bawah Android 12 diabaikan. */
internal fun GraphicsLayerScope.blurFx(rx: Float, ry: Float = rx) {
    if (CAN_BLUR && (rx > 0.5f || ry > 0.5f)) {
        renderEffect = BlurEffect(rx.coerceAtLeast(0.01f), ry.coerceAtLeast(0.01f), TileMode.Decal)
    }
}

// ---------------------------------------------------------------- font dan teks

internal class Fonts(
    val mono: FontFamily,
    val serif: FontFamily,
    val hand: FontFamily,
    val display: FontFamily,
    val sans: FontFamily,
)

/** Font bawaan aplikasi; bila tidak ada, jatuh ke font sistem. */
@Composable
internal fun rememberFonts(): Fonts {
    val context = LocalContext.current
    return remember(context) {
        Fonts(
            mono = LyricsFonts.byName(context, "jetbrains_mono") ?: FontFamily.Monospace,
            serif = LyricsFonts.byName(context, "playfair_display") ?: LyricsFonts.byName(context, "newsreader") ?: FontFamily.Serif,
            hand = LyricsFonts.byName(context, "caveat") ?: FontFamily.Cursive,
            display = LyricsFonts.byName(context, "recap_bricolage") ?: LyricsFonts.byName(context, "space_grotesk") ?: FontFamily.SansSerif,
            sans = LyricsFonts.byName(context, "inter") ?: FontFamily.SansSerif,
        )
    }
}

private fun styleOf(
    size: Float, color: Color, family: FontFamily, weight: FontWeight, align: TextAlign,
    lineHeight: Float, spacing: Float, scaleX: Float, italic: Boolean, shadow: Shadow?,
) = TextStyle(
    color = color,
    fontSize = size.sp,
    fontWeight = weight,
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    fontFamily = family,
    letterSpacing = spacing.sp,
    lineHeight = if (lineHeight > 0f) lineHeight.sp else TextUnit.Unspecified,
    textAlign = align,
    textGeometricTransform = if (scaleX != 1f) TextGeometricTransform(scaleX, 0f) else null,
    shadow = shadow,
)

@Composable
internal fun Txt(
    text: String, size: Float, color: Color, modifier: Modifier = Modifier,
    family: FontFamily = FontFamily.SansSerif, weight: FontWeight = FontWeight.Normal, align: TextAlign = TextAlign.Start,
    lineHeight: Float = 0f, spacing: Float = 0f, scaleX: Float = 1f, italic: Boolean = false, shadow: Shadow? = null,
    maxLines: Int = Int.MAX_VALUE, softWrap: Boolean = true,
) = BasicText(
    text, modifier, styleOf(size, color, family, weight, align, lineHeight, spacing, scaleX, italic, shadow),
    softWrap = softWrap, maxLines = maxLines,
)

@Composable
internal fun TxtA(
    text: AnnotatedString, size: Float, color: Color, modifier: Modifier = Modifier,
    family: FontFamily = FontFamily.SansSerif, weight: FontWeight = FontWeight.Normal, align: TextAlign = TextAlign.Start,
    lineHeight: Float = 0f, spacing: Float = 0f, scaleX: Float = 1f, italic: Boolean = false, shadow: Shadow? = null,
    maxLines: Int = Int.MAX_VALUE, softWrap: Boolean = true,
) = BasicText(
    text, modifier, styleOf(size, color, family, weight, align, lineHeight, spacing, scaleX, italic, shadow),
    softWrap = softWrap, maxLines = maxLines,
)

/** Ukuran font (sp) supaya [chars] huruf muat selebar [widthDp]; [factor] = lebar huruf rata-rata per sp. */
internal fun fitSp(chars: Int, widthDp: Float, factor: Float, maxSp: Float, minSp: Float): Float =
    (widthDp / (chars.coerceAtLeast(1) * factor)).coerceIn(minSp, maxSp)

/** camelCase dari beberapa kata (huruf dan angka saja). */
internal fun camel(words: List<String>): String {
    val parts = words.map { w -> w.filter { it.isLetterOrDigit() } }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "lyric"
    val head = parts.first().lowercase()
    val tail = parts.drop(1).joinToString("") { it.lowercase().replaceFirstChar { c -> c.uppercase() } }
    val name = head + tail
    return if (name.first().isDigit()) "_$name" else name
}

// ---------------------------------------------------------------- kamera dan transisi

/** Pose transisi: [away] 0 = tampil penuh, 1 = hilang. [incoming] menentukan arah gerak. */
internal fun GraphicsLayerScope.transitionPose(move: Move, away: Float, incoming: Boolean, dir: Float, calm: Float) {
    if (away <= 0f) return
    val s = if (incoming) dir else -dir
    val soft = 1f - 0.45f * calm
    when (move) {
        Move.FLIP_Y -> {
            rotationY = 88f * away * s * soft
            alpha = 1f - away * away * 0.9f
            blurFx(26f * away, 0f)
        }
        Move.FLIP_X -> {
            rotationX = -82f * away * s * soft
            alpha = 1f - away * away * 0.9f
            blurFx(0f, 22f * away)
        }
        Move.SLIDE -> {
            translationX = size.width * 0.42f * away * s
            alpha = 1f - away * 0.8f
            blurFx(36f * away, 0f)
        }
        Move.ZOOM -> {
            val z = if (incoming) 1f - 0.22f * away else 1f + 0.7f * away
            scaleX = z
            scaleY = z
            alpha = 1f - away
            blurFx(20f * away)
        }
        Move.WHIP -> {
            rotationZ = 7f * away * s * soft
            translationX = size.width * 0.22f * away * s
            translationY = size.height * 0.04f * away
            alpha = 1f - away * 0.85f
            blurFx(30f * away, 4f * away)
        }
    }
}

/** Ayunan halus -1..1 dari posisi lagu. */
internal fun swing(ms: Long, periodMs: Float, phase: Float = 0f): Float = kotlin.math.sin(ms / periodMs + phase)

// ---------------------------------------------------------------- keadaan satu frame

/** Keadaan satu frame; semuanya turunan dari posisi lagu, tidak ada animasi yang berjalan sendiri. */
internal class Frame(val t: Timeline, val i: Int, val ms: Long, val fonts: Fonts) {
    val cue: Cue = t.cues[i]
    val mood: Mood = t.mood
    val accent: Color = mood.accent
    val accent2: Color = mood.accent2
    val scene: Scene = t.scene(i)

    /** Posisi baris di dalam adegan (0 = baris pertama adegan). */
    val inScene: Int = i - scene.first
    val sceneSize: Int = scene.last - scene.first + 1

    val since: Long = (ms - cue.start).coerceAtLeast(0)
    val dur: Long = (cue.end - cue.start).coerceAtLeast(200)

    /** Kemajuan baris menurut jadwal lirik (0..1). */
    val progress: Float = (since.toFloat() / dur).coerceIn(0f, 1f)

    /**
     * Lama mengetik: tidak ikut memanjang kalau jeda sampai baris berikut panjang; sebanding dengan panjang teks
     * dan tidak melebihi 78% durasi baris.
     */
    val typeMs: Float = minOf(dur * 0.78f, maxOf(650f, cue.text.length * 62f / mood.pace)).coerceAtLeast(120f)

    /** Kemajuan ketik 0..1. */
    val typed: Float = (since / typeMs).coerceIn(0f, 1f)
    val typingNow: Boolean = typed < 1f
    val typedCount: Int = cue.typedCount(typed)
    val shown: String = cue.text.substring(0, typedCount)

    /** Kursor menyala terus saat mengetik, lalu berkedip. */
    val cursorOn: Boolean = typingNow || (ms / 480) % 2 == 0L

    /** Waktu sejak adegan mulai. */
    val sceneMs: Long = (ms - t.cues[scene.first].start).coerceAtLeast(0)
    val sceneProgress: Float = run {
        val a = t.cues[scene.first].start
        val b = t.cues[scene.last].end
        ((ms - a).toFloat() / (b - a).coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    val prev: Cue? get() = t.cues.getOrNull(i - 1)
    val next: Cue? get() = t.cues.getOrNull(i + 1)
    fun cueAt(k: Int): Cue? = t.cues.getOrNull(k)

    /** Acak deterministik per baris. */
    fun rnd(k: Int = 0): Float = hash01(mood.seed, i * 131 + 7, k)
    fun rndAt(cueIndex: Int, k: Int = 0): Float = hash01(mood.seed, cueIndex * 131 + 7, k)

    /** Pecah kata jadi frasa pendek berisi paling banyak [size] kata. */
    fun phrases(size: Int, cue: Cue = this.cue): List<String> =
        cue.words.chunked(size.coerceAtLeast(1)).map { it.joinToString(" ") }
}
