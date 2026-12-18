package com.zann.vibelys

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

/** A steady pseudo-random number in 0..1 for a given whole number (the same every time, so the picture does not flicker). */
fun hash01(n: Int): Float {
    var x = n * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65535f
}

/**
 * Kinetic: the line being sung is built from big words that pop in, each one a little too large and tilted at first and then settling
 * into place, the word being sung in [accent]; the line before is small above, the line after small below.
 *
 * Stage 2 version, written for the iPhone port: the Android style of the same idea could not be read from here, so this is its own take.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KineticLyrics(lines: List<LyricLine>, now: Long, accent: Color, modifier: Modifier = Modifier) {
    val cur = lines.indexOfLast { it.startMs <= now }
    Box(
        modifier.background(Brush.verticalGradient(listOf(Color(0xFF0B0B14), Color(0xFF1A1033)))),
        contentAlignment = Alignment.Center,
    ) {
        if (cur >= 0) {
            val line = lines[cur]
            val prev = lines.getOrNull(cur - 1)
            val next = lines.getOrNull(cur + 1)
            val last = line.units.indexOfLast { it.startMs <= now }
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (prev != null) {
                    BasicText(
                        fullText(prev),
                        style = TextStyle(color = Color.White.copy(alpha = 0.28f), fontFamily = FontFamily.SansSerif, fontSize = 15.sp, textAlign = TextAlign.Center),
                    )
                }
                Spacer(Modifier.height(22.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    line.units.forEachIndexed { i, u ->
                        val age = now - u.startMs
                        val e = if (age <= 0L) 0f else ease((age / 260f).coerceAtMost(1f))
                        val singing = i == last && now < line.endMs
                        val tilt = if (i % 2 == 0) -7f else 7f
                        BasicText(
                            u.text,
                            modifier = Modifier.graphicsLayer {
                                val s = 1f + 0.6f * (1f - e)
                                scaleX = s
                                scaleY = s
                                rotationZ = tilt * (1f - e)
                                alpha = e
                            },
                            style = TextStyle(
                                color = if (singing) accent else Color.White,
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 36.sp,
                                lineHeight = 44.sp,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
                if (next != null) {
                    BasicText(
                        fullText(next),
                        style = TextStyle(color = Color.White.copy(alpha = 0.22f), fontFamily = FontFamily.SansSerif, fontSize = 15.sp, textAlign = TextAlign.Center),
                    )
                }
            }
        }
    }
}

/** Where star number [k] of [n] sits in a line's constellation, as fractions of the screen. Even stars sit above the middle, odd below. */
private fun starAt(lineIndex: Int, k: Int, n: Int): Pair<Float, Float> {
    val fx = if (n <= 1) 0.5f else 0.14f + 0.72f * k / (n - 1)
    val sign = if (k % 2 == 0) -1f else 1f
    val fy = 0.5f + sign * (0.09f + 0.11f * hash01(lineIndex * 31 + k))
    return fx to fy
}

/**
 * Stars: each word of the line being sung lights a star, joined to the one before by a thread that draws itself, the word written
 * beside its star; the sky behind twinkles. A new line is a new constellation.
 */
@Composable
fun StarLyrics(lines: List<LyricLine>, now: Long, accent: Color, modifier: Modifier = Modifier) {
    val cur = lines.indexOfLast { it.startMs <= now }
    BoxWithConstraints(modifier.background(Brush.verticalGradient(listOf(Color(0xFF05060F), Color(0xFF0C1230))))) {
        val w = maxWidth
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            for (k in 0 until 70) {
                val x = hash01(k * 3 + 1) * size.width
                val y = hash01(k * 3 + 2) * size.height
                val twinkle = 0.3f + 0.3f * sin(now / 1000f * (0.6f + hash01(k * 3 + 3)) * 2f + k)
                drawCircle(Color.White.copy(alpha = twinkle.coerceIn(0.05f, 0.9f)), radius = 0.8f + 1.6f * hash01(k + 500), center = Offset(x, y))
            }
        }
        if (cur >= 0) {
            val line = lines[cur]
            val n = line.units.size
            val last = line.units.indexOfLast { it.startMs <= now }
            val nextLine = lines.getOrNull(cur + 1)
            val fade = if (nextLine == null) 1f else 1f - ease(((now - (nextLine.startMs - 350L)) / 350f).coerceIn(0f, 1f))
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = fade }) {
                for (k in 0..last) {
                    val (fx, fy) = starAt(cur, k, n)
                    val here = Offset(fx * size.width, fy * size.height)
                    val grow = ease(((now - line.units[k].startMs) / 260f).coerceIn(0f, 1f))
                    if (k > 0) {
                        val (px, py) = starAt(cur, k - 1, n)
                        val from = Offset(px * size.width, py * size.height)
                        val to = Offset(from.x + (here.x - from.x) * grow, from.y + (here.y - from.y) * grow)
                        drawLine(accent.copy(alpha = 0.55f), from, to, strokeWidth = 2f)
                    }
                    val singing = k == last && now < line.endMs
                    val pulse = if (singing) 1f + 0.25f * sin(now / 120f) else 1f
                    drawCircle(accent.copy(alpha = 0.22f * grow), radius = 16f * grow * pulse, center = here)
                    drawCircle(Color.White.copy(alpha = grow), radius = 4.5f * pulse, center = here)
                }
            }
            for (k in 0..last) {
                val (fx, fy) = starAt(cur, k, n)
                val age = now - line.units[k].startMs
                val e = ease((age / 300f).coerceIn(0f, 1f))
                val above = k % 2 == 0
                Box(
                    Modifier
                        .offset(x = w * fx - 45.dp, y = h * fy + (if (above) (-38).dp else 14.dp))
                        .width(90.dp)
                        .graphicsLayer { alpha = e * fade },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        line.units[k].text,
                        maxLines = 1,
                        softWrap = false,
                        style = TextStyle(
                            color = if (k == last && now < line.endMs) accent else Color.White.copy(alpha = 0.92f),
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            }
        }
    }
}

/** Classic: a serif line in the middle between two small ornaments, sliding up into place as it begins, its words warming from dim to cream as they are sung. */
@Composable
fun ClassicLyrics(lines: List<LyricLine>, now: Long, accent: Color, modifier: Modifier = Modifier) {
    val cur = lines.indexOfLast { it.startMs <= now }
    Box(
        modifier.background(Brush.verticalGradient(listOf(Color(0xFF16120D), Color(0xFF080706)))),
        contentAlignment = Alignment.Center,
    ) {
        if (cur >= 0) {
            val line = lines[cur]
            val prev = lines.getOrNull(cur - 1)
            val next = lines.getOrNull(cur + 1)
            val p = ease(((now - line.startMs) / 500f).coerceIn(0f, 1f))
            val cream = Color(0xFFF3E9D2)
            val gold = Color(0xFFC9A85C)
            Column(Modifier.fillMaxWidth().padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (prev != null) {
                    BasicText(
                        fullText(prev),
                        style = TextStyle(color = cream.copy(alpha = 0.3f * (1f - p)), fontFamily = FontFamily.Serif, fontSize = 16.sp, textAlign = TextAlign.Center),
                    )
                }
                Spacer(Modifier.height(26.dp))
                BasicText("◆", style = TextStyle(color = gold.copy(alpha = p), fontSize = 12.sp))
                Spacer(Modifier.height(18.dp))
                BasicText(
                    sungText(line, now, cream, ahead = cream.copy(alpha = 0.16f), current = accent),
                    modifier = Modifier.fillMaxWidth().graphicsLayer {
                        translationY = (1f - p) * 24.dp.toPx()
                        alpha = p
                    },
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontSize = 32.sp,
                        lineHeight = 42.sp,
                        letterSpacing = 0.5.sp,
                        textAlign = TextAlign.Center,
                    ),
                )
                Spacer(Modifier.height(18.dp))
                BasicText("◆", style = TextStyle(color = gold.copy(alpha = p), fontSize = 12.sp))
                Spacer(Modifier.height(26.dp))
                if (next != null) {
                    BasicText(
                        fullText(next),
                        style = TextStyle(color = cream.copy(alpha = 0.22f), fontFamily = FontFamily.Serif, fontSize = 16.sp, textAlign = TextAlign.Center),
                    )
                }
            }
        }
    }
}
