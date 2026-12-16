// More places for BERKELAS to put the words in, after the video it follows: a title card before the first line, a page set in a
// serif with the key word picked out in red and petals falling, and a big drawn sign (a heart, a broken heart, a flame, the moon,
// a drop) with the key word behind it. Everything here is drawn from the song's clock alone, so the same time is always the same picture.
package com.zann.music.feature.aether

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.zann.music.feature.aether.kit.Sans
import com.zann.music.feature.aether.kit.Serif
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The signs the big-word scene can draw. */
internal enum class Glyph { HEART, BROKEN, FLAME, MOON, DROP }

/** The title card, shown while the song is still before its first line: the cover, a spark, the song's name spreading out in capitals. */
@Composable
internal fun TitleLyrics(song: SongTag, clock: State<Long>, modifier: Modifier = Modifier) {
    val now = clock.value
    val p = (now / 1600f).coerceIn(0f, 1f)
    Column(modifier.graphicsLayer { alpha = (now / 500f).coerceIn(0f, 1f) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(song.art, null, contentScale = ContentScale.Crop, modifier = Modifier.size(82.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1C1C1E)))
            Box(Modifier.size(82.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF16161A)), contentAlignment = Alignment.Center) {
                BasicText("✦", style = TextStyle(color = Color.White, fontSize = 30.sp))
            }
        }
        Spacer(Modifier.height(34.dp))
        BasicText(
            song.title.uppercase(),
            maxLines = 2,
            style = TextStyle(color = Color.White, fontFamily = Serif, fontWeight = FontWeight.W600, fontSize = 30.sp, lineHeight = 38.sp, letterSpacing = (3f + 7f * p).sp, textAlign = TextAlign.Center),
            modifier = Modifier.padding(horizontal = 28.dp),
        )
        Spacer(Modifier.height(14.dp))
        BasicText(
            song.artist.uppercase(),
            maxLines = 1,
            style = TextStyle(color = Color.White.copy(alpha = 0.5f), fontFamily = Sans, fontWeight = FontWeight.W500, fontSize = 11.sp, letterSpacing = 3.sp, textAlign = TextAlign.Center),
        )
    }
}

/** A page: the lines set in a serif on warm paper, the key word of the part in colour (italic, underlined), petals falling over it. */
@Composable
internal fun DocLyrics(lines: List<SkyLine>, clock: State<Long>, modifier: Modifier = Modifier, accent: Color = Color(0xFFE0245E), keyword: String? = null) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val ink = Color(0xFF1B1B1F)
    Box(modifier.background(Color(0xFFF7F4EF))) {
        Petals(now, accent, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp).padding(top = 124.dp)) {
            BasicText("— " + (keyword ?: "").uppercase(), maxLines = 1, style = TextStyle(color = ink.copy(alpha = 0.32f), fontFamily = Sans, fontWeight = FontWeight.W500, fontSize = 11.sp, letterSpacing = 3.sp))
            Spacer(Modifier.height(26.dp))
            if (cur >= 0) {
                for (i in max(0, cur - 3)..cur) {
                    val age = cur - i
                    BasicText(
                        sung(lines[i], now, ink, emphasis = keyword, emColor = accent),
                        style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.W500, fontSize = 31.sp, lineHeight = 40.sp),
                        modifier = Modifier.padding(bottom = 10.dp).graphicsLayer { alpha = (1f - age * 0.28f).coerceAtLeast(0.2f) },
                    )
                }
            }
        }
    }
}

private const val PETALS = 26

@Composable
private fun Petals(now: Long, color: Color, modifier: Modifier) {
    val xs = remember { FloatArray(PETALS) { Random(it + 11).nextFloat() } }
    val speed = remember { FloatArray(PETALS) { 0.06f + Random(it + 99).nextFloat() * 0.1f } }
    val sizes = remember { FloatArray(PETALS) { 5f + Random(it + 7).nextFloat() * 8f } }
    val phase = remember { FloatArray(PETALS) { Random(it + 31).nextFloat() } }
    Canvas(modifier) {
        val t = now / 1000f
        for (i in 0 until PETALS) {
            val y = ((phase[i] + t * speed[i]) % 1f) * (size.height + 60f) - 30f
            val x = (xs[i] + 0.03f * sin(t * 0.9f + i)) * size.width
            val w = sizes[i] * density
            val h = w * 1.5f
            rotate(degrees = (t * 40f * (if (i % 2 == 0) 1f else -1f) + i * 37f) % 360f, pivot = Offset(x, y)) {
                drawOval(color.copy(alpha = 0.5f + 0.4f * phase[i]), topLeft = Offset(x - w / 2f, y - h / 2f), size = Size(w, h))
            }
        }
    }
}

/** A big sign and the word of the part: the sign pulses with the song, the word sits large and faint behind it, the line is below. */
@Composable
internal fun IconLyrics(lines: List<SkyLine>, clock: State<Long>, modifier: Modifier = Modifier, accent: Color = Color(0xFF0A84FF), keyword: String? = null, glyph: Glyph = Glyph.HEART) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val start = lines.first().startMs
    val word = (keyword ?: "").uppercase()
    Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFF0B1020), Color(0xFF1A1030))))) {
        if (word.isNotEmpty()) {
            BasicText(
                word,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.align(Alignment.Center).graphicsLayer { alpha = ((now - start) / 600f).coerceIn(0f, 1f) },
                style = TextStyle(color = accent.copy(alpha = 0.16f), fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = (330f / max(6, word.length)).coerceIn(30f, 56f).sp, letterSpacing = 5.sp),
            )
        }
        Canvas(Modifier.align(Alignment.TopCenter).padding(top = 150.dp).size(160.dp)) { drawGlyph(glyph, accent, now, start) }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 150.dp, start = 28.dp, end = 28.dp)) {
            if (cur >= 0) {
                BasicText(
                    sung(lines[cur], now, Color.White, emphasis = keyword, emColor = accent),
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 29.sp, lineHeight = 38.sp, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun heartPath(s: Float): Path =
    Path().apply {
        moveTo(s * 0.5f, s * 0.92f)
        cubicTo(s * 0.05f, s * 0.58f, s * 0.02f, s * 0.18f, s * 0.28f, s * 0.15f)
        cubicTo(s * 0.42f, s * 0.14f, s * 0.5f, s * 0.26f, s * 0.5f, s * 0.3f)
        cubicTo(s * 0.5f, s * 0.26f, s * 0.58f, s * 0.14f, s * 0.72f, s * 0.15f)
        cubicTo(s * 0.98f, s * 0.18f, s * 0.95f, s * 0.58f, s * 0.5f, s * 0.92f)
        close()
    }

private fun flamePath(s: Float): Path =
    Path().apply {
        moveTo(s * 0.5f, s * 0.04f)
        cubicTo(s * 0.62f, s * 0.28f, s * 0.88f, s * 0.4f, s * 0.82f, s * 0.68f)
        cubicTo(s * 0.78f, s * 0.88f, s * 0.62f, s * 0.96f, s * 0.5f, s * 0.96f)
        cubicTo(s * 0.38f, s * 0.96f, s * 0.22f, s * 0.88f, s * 0.18f, s * 0.68f)
        cubicTo(s * 0.15f, s * 0.5f, s * 0.3f, s * 0.42f, s * 0.36f, s * 0.26f)
        cubicTo(s * 0.4f, s * 0.36f, s * 0.44f, s * 0.3f, s * 0.5f, s * 0.04f)
        close()
    }

private fun dropPath(s: Float): Path =
    Path().apply {
        moveTo(s * 0.5f, s * 0.04f)
        cubicTo(s * 0.62f, s * 0.3f, s * 0.86f, s * 0.46f, s * 0.86f, s * 0.66f)
        cubicTo(s * 0.86f, s * 0.86f, s * 0.7f, s * 0.96f, s * 0.5f, s * 0.96f)
        cubicTo(s * 0.3f, s * 0.96f, s * 0.14f, s * 0.86f, s * 0.14f, s * 0.66f)
        cubicTo(s * 0.14f, s * 0.46f, s * 0.38f, s * 0.3f, s * 0.5f, s * 0.04f)
        close()
    }

/** The crack down a broken heart, as the points (in 0..1 of the sign) it runs through from top to bottom. */
private val Crack = listOf(0.52f to 0f, 0.44f to 0.22f, 0.56f to 0.42f, 0.45f to 0.62f, 0.54f to 0.8f, 0.5f to 1f)

private fun halfPath(s: Float, left: Boolean): Path =
    Path().apply {
        val edge = if (left) 0f else s
        moveTo(edge, 0f)
        for ((x, y) in Crack) lineTo(x * s, y * s)
        lineTo(edge, s)
        close()
    }

private fun DrawScope.drawGlyph(glyph: Glyph, color: Color, now: Long, start: Long) {
    val s = min(size.width, size.height)
    val t = now / 1000f
    val center = Offset(s / 2f, s / 2f)
    when (glyph) {
        Glyph.HEART -> {
            val k = 1f + 0.06f * sin(now / 240f)
            scale(k * 1.28f, pivot = center) { drawPath(heartPath(s), color.copy(alpha = 0.16f)) }
            scale(k, pivot = center) { drawPath(heartPath(s), color) }
        }
        Glyph.BROKEN -> {
            val ease = ((now - start) / 900f).coerceIn(0f, 1f)
            val gap = s * 0.05f * ease
            val heart = heartPath(s)
            scale(1.28f, pivot = center) { drawPath(heart, color.copy(alpha = 0.12f)) }
            translate(-gap, gap * 0.5f) {
                rotate(-5f * ease, pivot = center) { clipPath(halfPath(s, true)) { drawPath(heart, color) } }
            }
            translate(gap, gap * 1.2f) {
                rotate(6f * ease, pivot = center) { clipPath(halfPath(s, false)) { drawPath(heart, color) } }
            }
        }
        Glyph.FLAME -> {
            val flick = 1f + 0.05f * sin(now / 130f) + 0.03f * sin(now / 71f)
            scale(1f, flick, pivot = Offset(s / 2f, s * 0.96f)) {
                scale(1.25f, pivot = center) { drawPath(flamePath(s), color.copy(alpha = 0.14f)) }
                drawPath(flamePath(s), color)
                scale(0.5f, pivot = Offset(s / 2f, s * 0.9f)) { drawPath(flamePath(s), androidx.compose.ui.graphics.lerp(color, Color.White, 0.65f)) }
            }
        }
        Glyph.MOON -> {
            val a = Path().apply { addOval(Rect(s * 0.1f, s * 0.1f, s * 0.9f, s * 0.9f)) }
            val b = Path().apply { addOval(Rect(s * 0.34f, s * 0.04f, s * 0.98f, s * 0.68f)) }
            val moon = Path.combine(PathOperation.Difference, a, b)
            translate(0f, 5f * sin(t * 1.3f)) {
                scale(1.22f, pivot = center) { drawPath(moon, color.copy(alpha = 0.14f)) }
                drawPath(moon, color)
            }
            for (i in 0 until 3) {
                val tw = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 2.2f + i * 2.1f))
                drawCircle(Color.White.copy(alpha = tw), radius = s * (0.018f + 0.006f * i), center = Offset(s * (0.74f + 0.1f * i), s * (0.3f + 0.2f * i)))
            }
        }
        Glyph.DROP -> {
            translate(0f, s * 0.04f * sin(t * 2f)) {
                scale(1.22f, pivot = center) { drawPath(dropPath(s), color.copy(alpha = 0.14f)) }
                drawPath(dropPath(s), color)
            }
        }
    }
}
