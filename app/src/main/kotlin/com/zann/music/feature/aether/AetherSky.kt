// The lyrics sky of the AETHER player style. Ported from AETHER 3.1.1 (GPL-3.0, ui/lyrics/Constellations.kt) and joined to
// VIBELYS's own lyrics ([LyricsDoc]: word pieces when a source times words, else an estimate inside each line).
package com.zann.music.feature.aether

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import com.zann.engine.lyrics.LyricLine
import com.zann.engine.lyrics.LyricsDoc
import com.zann.music.feature.aether.kit.FluidPoint
import com.zann.music.feature.aether.kit.FluidSpring
import com.zann.music.feature.aether.kit.FluidValue
import com.zann.music.feature.aether.kit.Ink
import com.zann.music.feature.aether.kit.LocalReduceMotion
import com.zann.music.feature.aether.kit.Sans
import com.zann.music.feature.aether.kit.Serif
import com.zann.music.feature.aether.kit.Type
import com.zann.music.feature.aether.kit.Txt
import com.zann.music.feature.aether.kit.drawLightCross
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** One star's word and when it is sung (a word, or one character of a script written without spaces). */
internal class SkyUnit(val text: String, val startMs: Long)

/** One sung line: when it begins, when its last word is through, and its words. */
internal class SkyLine(val startMs: Long, val endMs: Long, val units: List<SkyUnit>)

internal fun SkyLine.romanised(f: (String) -> String): SkyLine = SkyLine(startMs, endMs, units.map { SkyUnit(f(it.text), it.startMs) })

private class W(val text: String, val from: Int, val to: Int)

private fun wordsOf(text: String): List<W> {
    val out = ArrayList<W>()
    var i = 0
    while (i < text.length) {
        while (i < text.length && text[i].isWhitespace()) i++
        val s = i
        while (i < text.length && !text[i].isWhitespace()) i++
        if (i > s) out += W(text.substring(s, i), s, i)
    }
    return out
}

private fun unspaced(cp: Int): Boolean =
    when (Character.UnicodeScript.of(cp)) {
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER, Character.UnicodeScript.MYANMAR,
        -> true
        else -> false
    }

private fun isPunct(cp: Int): Boolean {
    val t = Character.getType(cp)
    return t == Character.CONNECTOR_PUNCTUATION.toInt() || t == Character.DASH_PUNCTUATION.toInt() || t == Character.START_PUNCTUATION.toInt() ||
        t == Character.END_PUNCTUATION.toInt() || t == Character.INITIAL_QUOTE_PUNCTUATION.toInt() || t == Character.FINAL_QUOTE_PUNCTUATION.toInt() ||
        t == Character.OTHER_PUNCTUATION.toInt()
}

/** A word cut into one piece per character when it is written without spaces; otherwise itself. */
private fun characters(word: String): List<String> {
    if (word.none { unspaced(it.code) }) return listOf(word)
    val out = ArrayList<String>()
    var i = 0
    while (i < word.length) {
        val cp = word.codePointAt(i)
        val n = Character.charCount(cp)
        val piece = word.substring(i, i + n)
        if (out.isNotEmpty() && (isPunct(cp) || Character.getType(cp) == Character.NON_SPACING_MARK.toInt())) out[out.lastIndex] = out.last() + piece else out += piece
        i += n
    }
    return out
}

private val VowelRun = Regex("[aeiouyAEIOUYàáâãäåèéêëìíîïòóôõöùúûüÀ-ÖØ-Ýà-ö]+")

/** About how many syllables a word has: the weight of its share of the line's time. */
private fun syllables(word: String): Double = max(1, VowelRun.findAll(word).count()).toDouble()

/** The sky's lines from a lyrics doc: the main sung lines that carry a time. Null-safe for an untimed doc (empty). */
internal fun skyLines(doc: LyricsDoc): List<SkyLine> {
    val main = doc.lines.filter { !it.background && it.text.isNotBlank() && it.startMs >= 0 }
    return main.mapIndexedNotNull { i, line ->
        val next = main.getOrNull(i + 1)?.startMs
        buildLine(line, next)
    }
}

/**
 * The sky's lines for lyrics that carry no times: the song's length shared out evenly among the lines (each sung over nine tenths of
 * its share, the words of a line spread over it as for any line that has a start and an end). [durationMs] unknown: 3.5 s a line.
 */
internal fun evenSkyLines(doc: LyricsDoc, durationMs: Long): List<SkyLine> {
    val main = doc.lines.filter { !it.background && it.text.isNotBlank() }
    if (main.isEmpty()) return emptyList()
    val total = if (durationMs > 0) durationMs else main.size * 3500L
    val slot = total.toDouble() / main.size
    val timed = main.mapIndexed { i, l -> l.copy(startMs = (i * slot).toLong(), endMs = ((i + 0.9) * slot).toLong(), pieces = emptyList()) }
    return timed.mapIndexedNotNull { i, l -> buildLine(l, timed.getOrNull(i + 1)?.startMs) }
}

private fun buildLine(line: LyricLine, next: Long?): SkyLine? {
    val words = wordsOf(line.text)
    if (words.isEmpty()) return null
    // when each word begins
    val starts = LongArray(words.size)
    if (line.hasPieces) {
        var last = line.startMs
        words.forEachIndexed { i, w ->
            val own = line.pieces.filter { it.charEnd > w.from && it.charStart < w.to }.minOfOrNull { it.startMs }
            last = max(last, own ?: last)
            starts[i] = last
        }
    } else {
        val weights = words.mapIndexed { i, w -> syllables(w.text) + if (i > 0 && words[i - 1].text.last() in ",.;:!?") 0.5 else 0.0 }
        val total = weights.sum()
        val window =
            when {
                line.endMs > line.startMs -> line.endMs - line.startMs
                next != null && next > line.startMs -> ((next - line.startMs) * 0.85).toLong()
                else -> (total * 300).toLong()
            }
        // singing rarely spends longer than this on a syllable: a line before a break does not trickle across it
        val span = min(window.toDouble(), total * 380.0)
        var before = 0.0
        weights.forEachIndexed { i, wt ->
            starts[i] = (line.startMs + span * (before / total)).toLong()
            before += wt
        }
    }
    val lastStart = starts.last()
    val end =
        when {
            line.endMs > lastStart -> line.endMs
            next != null && next > lastStart -> min(next, lastStart + 2000)
            else -> lastStart + 1500
        }
    val units = ArrayList<SkyUnit>(words.size)
    words.forEachIndexed { i, w ->
        val pieces = characters(w.text)
        if (pieces.size == 1) {
            units += SkyUnit(w.text, starts[i])
        } else {
            val until = starts.getOrNull(i + 1) ?: end
            pieces.forEachIndexed { j, p -> units += SkyUnit(p, starts[i] + (until - starts[i]).coerceAtLeast(0) * j / pieces.size) }
        }
    }
    return SkyLine(line.startMs, end, units)
}

/** The words are lit this long before the player's clock says so: what it takes a frame to reach the glass. */
internal const val LEAD_MS = 45L

private class Star(val at: Offset, val word: String, val start: Long)

private class Figure(val centre: Offset, val stars: List<Star>, val start: Long, val end: Long)

/**
 * Charts the sky: each sung line a figure, its words left to right with a wandering rise and fall, each figure a screen's
 * width from the last in a heading that wanders too. Deterministic: the same song always makes the same sky.
 */
private fun chart(lines: List<SkyLine>, w: Float, h: Float): List<Figure> {
    val figures = ArrayList<Figure>()
    var centre = Offset.Zero
    var heading = 0f
    var n = 0
    lines.forEachIndexed { i, line ->
        val rnd = Random(i * 7919 + 17)
        if (n > 0) {
            heading = (heading + (rnd.nextFloat() - 0.5f) * 2.1f).coerceIn(-1.25f, 1.25f)
            centre += Offset(cos(heading), sin(heading) * 0.85f) * (w * 0.95f)
        }
        val k = line.units.size
        val spread = min(w * 0.74f, k * w * 0.15f)
        var y = 0f
        val stars =
            line.units.mapIndexed { j, unit ->
                val x = if (k == 1) 0f else -spread / 2f + spread * j / (k - 1) + (rnd.nextFloat() - 0.5f) * w * 0.05f
                y = (y + (rnd.nextFloat() - 0.5f) * h * 0.16f).coerceIn(-h * 0.17f, h * 0.17f)
                Star(centre + Offset(x, y), unit.text, unit.startMs)
            }
        figures += Figure(centre, stars, line.startMs, line.endMs)
        n++
    }
    return figures
}

private class Dust(val x: Float, val y: Float, val r: Float, val a: Float, val phase: Float)

// the springs the sky moves on (Apple's response and damping, solved exactly at each frame's time)
private val CameraSpring = FluidSpring(1.15f, 0.78f)
private val ZoomSpring = FluidSpring(0.7f, 0.82f)
private val PopSpring = FluidSpring(0.52f, 0.62f)
private val BloomSpring = FluidSpring(0.38f, 0.82f)
private val FadeSpring = FluidSpring(0.34f, 1f)
private val DrawSpring = FluidSpring(0.5f, 1f)
private val DimSpring = FluidSpring(0.95f, 1f)

/** The sky's two lights, each drawn once into a small picture and then stamped wherever it is needed. */
private class Sprites(val cross: ImageBitmap, val glow: ImageBitmap)

private fun makeSprites(density: Density): Sprites {
    fun paint(px: Int, block: DrawScope.() -> Unit): ImageBitmap {
        val image = ImageBitmap(px, px)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), Size(px.toFloat(), px.toFloat()), block)
        return image
    }
    val cross = paint(176) { drawLightCross(intensity = 1f, centre = center, extent = size.minDimension) }
    val glow =
        paint(128) {
            drawCircle(
                Brush.radialGradient(0f to Color.White, 0.35f to Color.White.copy(alpha = 0.36f), 1f to Color.Transparent, center = center, radius = size.minDimension / 2f),
                radius = size.minDimension / 2f,
            )
        }
    return Sprites(cross, glow)
}

private fun DrawScope.stamp(image: ImageBitmap, at: Offset, extent: Float, alpha: Float, stretch: Float = 1f) {
    if (alpha <= 0.004f || extent <= 0.5f) return
    val sx = extent * stretch / image.width
    val sy = extent / image.height
    withTransform({
        translate(at.x - extent * stretch / 2f, at.y - extent / 2f)
        scale(sx, sy, pivot = Offset.Zero)
    }) {
        drawImage(image, alpha = alpha.coerceAtMost(1f), blendMode = BlendMode.Plus)
    }
}

private fun FluidSpring.progress(ms: Long): Float = if (ms <= 0) 0f else (1f + solve(-1f, 0f, ms / 1000f).first)

/** Each line a constellation in a night sky: as each word is sung its star blooms, its word rising large and glowing. */
@Composable
internal fun LyricsSky(lines: List<SkyLine>, position: State<Long>, playing: Boolean, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val reduce = LocalReduceMotion.current
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val figures = remember(lines, w, h) { chart(lines, w, h) }
        val dust =
            remember(w, h) {
                val rnd = Random(2026)
                List(150) { Dust(rnd.nextFloat() * w, rnd.nextFloat() * h, 0.6f + rnd.nextFloat() * 1.2f, 0.08f + rnd.nextFloat() * 0.32f, rnd.nextFloat() * 6.28f) }
            }
        val labels = remember(lines) { HashMap<String, TextLayoutResult>() }
        val density = LocalDensity.current
        val sprites = remember(density) { makeSprites(density) }
        var clock by remember { mutableLongStateOf(position.value) }
        val camera = remember(figures) { FluidPoint(figures.firstOrNull()?.centre ?: Offset.Zero, CameraSpring) }
        val zoom = remember(figures) { FluidValue(1f, ZoomSpring, unit = 1f / 400f) }
        var frame by remember { mutableLongStateOf(0L) }
        var seconds by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(figures, playing, reduce) {
            var measuredUpTo = -1
            val pending = ArrayDeque<Pair<String, Boolean>>()
            var reported = position.value
            var reportedAt = withFrameNanos { it }
            var estimate = reported.toDouble()
            var last = reportedAt
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - last) / 1e9f).coerceIn(0f, 0.1f)
                last = now
                // The song's time, smooth: the player's reports come a few times a second and jitter, so the sky keeps its own
                // clock that runs every frame and is drawn gently toward each report (snapped only when far off: a seek)
                val p = position.value
                if (p != reported) {
                    reported = p
                    reportedAt = now
                }
                val heard = if (playing) reported + (now - reportedAt) / 1e6 else reported.toDouble()
                if (playing) estimate += dt * 1000.0
                val diff = heard - estimate
                estimate = if (!playing || abs(diff) > 400.0) heard else estimate + diff * min(1.0, dt * 5.0)
                clock = estimate.toLong() + LEAD_MS
                seconds += dt
                val current = figures.indexOfLast { it.start <= clock }.coerceAtLeast(0)
                // the words around this line are measured a few per frame, so no frame pays for a whole line's layouts at once
                if (current != measuredUpTo) {
                    measuredUpTo = current
                    pending.clear()
                    if (figures.isNotEmpty()) {
                        for (fi in max(0, current - 1)..min(current + 3, figures.lastIndex)) figures[fi].stars.forEach { star ->
                            pending += star.word to true
                            pending += star.word to false
                        }
                    }
                }
                repeat(6) {
                    val item = pending.removeFirstOrNull() ?: return@repeat
                    label(measurer, labels, item.first, big = item.second, density = density)
                }
                val target = figures.getOrNull(current)?.centre ?: Offset.Zero
                if (reduce) {
                    camera.snap(target)
                } else {
                    camera.retarget(target)
                    camera.step(dt)
                    val speed = hypot(camera.velocity.x, camera.velocity.y)
                    zoom.retarget(1f - (speed / (w * 3.2f)).coerceIn(0f, 0.14f))
                    zoom.step(dt)
                }
                frame++
                if (!playing && pending.isEmpty() && (reduce || (hypot(camera.velocity.x, camera.velocity.y) < 1f && zoom.resting))) {
                    // at rest: nothing is drawn until the song is moved (a seek) or plays on
                    snapshotFlow { position.value }.first { it != reported }
                    last = withFrameNanos { it }
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            frame // read: one redraw per frame of the loop
            val t = clock
            val cam = camera.value
            val k = zoom.value
            val focus = Offset(size.width / 2f, size.height * 0.47f)
            val origin = focus - cam
            dust.forEach { d ->
                val px = ((d.x - cam.x * 0.25f) % size.width + size.width) % size.width
                val py = ((d.y - cam.y * 0.25f) % size.height + size.height) % size.height
                val twinkle = 0.62f + 0.38f * sin(seconds * 0.9f + d.phase)
                drawCircle(Color.White.copy(alpha = d.a * twinkle), radius = d.r, center = Offset(px, py))
            }
            if (figures.isEmpty()) return@Canvas
            scale(k, k, pivot = focus) {
                val current = figures.indexOfLast { it.start <= t }
                val from = max(0, current - 3)
                val to = min(figures.lastIndex, max(current, 0))
                for (fi in from..to) {
                    val f = figures[fi]
                    val alpha =
                        when {
                            fi == current -> 1f
                            fi == current - 1 -> 1f - 0.72f * DimSpring.progress(t - figures[current].start)
                            fi < current -> 0.28f / (current - fi)
                            else -> 0f
                        }
                    if (alpha <= 0.01f) continue
                    drawFigure(f, fi == current, t, alpha, origin, measurer, labels, sprites)
                }
            }
        }
    }
}

private fun DrawScope.drawFigure(f: Figure, live: Boolean, t: Long, alpha: Float, origin: Offset, measurer: TextMeasurer, labels: HashMap<String, TextLayoutResult>, sprites: Sprites) {
    val shown = if (live) f.stars.count { it.start <= t } else f.stars.size
    if (shown == 0) return
    val glowWidth = 6.dp.toPx()
    val lineWidth = 1.dp.toPx()
    for (j in 1 until shown) {
        val a = origin + f.stars[j - 1].at
        val b = origin + f.stars[j].at
        val reach = if (live) DrawSpring.progress(t - f.stars[j].start) else 1f
        val end = a + (b - a) * reach
        drawLine(Color.White.copy(alpha = 0.07f * alpha), a, end, strokeWidth = glowWidth, cap = StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.5f * alpha), a, end, strokeWidth = lineWidth, cap = StrokeCap.Round)
    }
    for (j in 0 until shown) {
        val s = f.stars[j]
        val at = origin + s.at
        val over = if (j + 1 < shown) f.stars[j + 1].start else if (live && t >= f.end) f.end else Long.MAX_VALUE
        val singing = live && t < over
        val small = label(measurer, labels, s.word, big = false, density = this)
        if (singing) {
            val since = t - s.start
            val pop = PopSpring.progress(since)
            val bloom = BloomSpring.progress(since)
            val seen = FadeSpring.progress(since)
            stamp(sprites.glow, at, 190.dp.toPx(), 0.075f * seen)
            stamp(sprites.cross, at, 42.dp.toPx() * (1.6f - 0.6f * bloom), 1f)
            val big = label(measurer, labels, s.word, big = true, density = this)
            val grow = 0.72f + 0.28f * pop
            val rise = (1f - pop) * 10.dp.toPx()
            scale(grow, grow, pivot = at) {
                val topLeft = at + Offset(-big.size.width / 2f, -big.size.height - 14.dp.toPx() + rise)
                stamp(sprites.glow, topLeft + Offset(big.size.width / 2f, big.size.height / 2f), big.size.height * 2.2f, 0.3f * seen, stretch = (big.size.width / big.size.height.toFloat() * 0.62f).coerceAtLeast(1f))
                drawText(big, color = Color.White, topLeft = topLeft, alpha = seen)
            }
        } else {
            val since = if (over == Long.MAX_VALUE) Long.MAX_VALUE else t - over
            val settled = if (since == Long.MAX_VALUE) 1f else FadeSpring.progress(since)
            stamp(sprites.cross, at, 17.dp.toPx() + 20.dp.toPx() * (1f - settled), 0.68f * alpha)
            if (settled < 0.999f && live) {
                val big = label(measurer, labels, s.word, big = true, density = this)
                val shrink = 1f - 0.45f * settled
                scale(shrink, shrink, pivot = at) {
                    drawText(big, color = Color.White, topLeft = at + Offset(-big.size.width / 2f, -big.size.height - 14.dp.toPx()), alpha = (1f - settled) * alpha)
                }
            }
            drawText(small, color = Ink.Grey, topLeft = at + Offset(5.dp.toPx(), 4.dp.toPx()), alpha = 0.9f * alpha * settled)
        }
    }
}

private val BigWord = TextStyle(fontFamily = Serif, fontWeight = FontWeight.W500, fontSize = 34.sp, lineHeight = 38.sp)
private val SmallWord = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W500, fontSize = 10.sp, lineHeight = 12.sp)

private fun label(measurer: TextMeasurer, cache: HashMap<String, TextLayoutResult>, word: String, big: Boolean, density: Density): TextLayoutResult =
    cache.getOrPut((if (big) "B" else "s") + word) { measurer.measure(word, if (big) BigWord else SmallWord, density = density) }

/** Words without times: as they are, centred, to be read. */
@Composable
internal fun UntimedLyrics(doc: LyricsDoc, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        doc.lines.filter { !it.background }.forEach { Txt(it.text, Type.Title.copy(fontSize = 21.sp, lineHeight = 30.sp), color = Ink.White.copy(alpha = 0.85f), align = TextAlign.Center) }
    }
}
