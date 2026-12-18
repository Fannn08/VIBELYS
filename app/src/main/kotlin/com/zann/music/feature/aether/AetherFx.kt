// The motion of BERKELAS, after the video it follows: a camera that drifts, tilts and pushes in on every scene and gives a small
// punch at each new line, a streak of light across the screen when a scene changes, and two more scenes (word tiles, a stick figure).
// All of it is a function of the song's clock, so it stays with the song (and a recording of it comes out the same).
package com.zann.music.feature.aether

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.feature.aether.kit.Sans
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The camera: a slow drift and tilt (a little perspective), a push in over the length of the scene ([sceneMs] since it began),
 * and a small punch whenever a line begins ([kick] is 1 at that moment and fades out in a fraction of a second).
 */
internal fun Modifier.cameraRig(now: Long, sceneMs: Long, kick: Float, pace: Float = 1f, energy: Float = 1f): Modifier =
    graphicsLayer {
        // [pace] (how fast the song is) quickens or slows the drift and the push; [energy] (how hard it hits) sets how far it tilts and punches
        val t = now / 1000f * pace
        val push = (sceneMs * pace / 9000f).coerceIn(0f, 1f)
        val s = 1f + 0.045f * energy * push + 0.014f * energy * kick
        scaleX = s
        scaleY = s
        rotationY = 3.4f * energy * sin(t * 0.45f)
        rotationX = 2.4f * energy * sin(t * 0.33f + 1f)
        rotationZ = 0.7f * energy * sin(t * 0.21f)
        translationY = -8f * energy * kick
        cameraDistance = 18f * density
    }

/** How strongly a line has just begun: 1 at its first moment, fading to nothing in about half a second. */
internal fun lineKick(lines: List<SkyLine>, now: Long): Float {
    val i = lines.indexOfLast { it.startMs <= now }
    if (i < 0) return 0f
    return exp(-(now - lines[i].startMs) / 260f)
}

/** A streak of light across the screen as a scene begins ([sinceMs] since it did), with a brief flash. */
@Composable
internal fun StreakOverlay(sinceMs: Long, color: Color, modifier: Modifier = Modifier) {
    if (sinceMs < 0 || sinceMs > STREAK_MS) return
    val p = sinceMs / STREAK_MS.toFloat()
    Canvas(modifier) {
        val fade = (1f - p) * (1f - p)
        drawRect(Color.White.copy(alpha = 0.10f * fade))
        val bandW = size.width * 0.34f
        val x = (-0.35f + 1.7f * p) * size.width
        rotate(degrees = -24f, pivot = Offset(size.width / 2f, size.height / 2f)) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.55f * (1f - p)), color.copy(alpha = 0.35f * (1f - p)), Color.Transparent),
                    startX = x - bandW,
                    endX = x + bandW,
                ),
                topLeft = Offset(-size.width, -size.height),
                size = Size(size.width * 3f, size.height * 3f),
            )
        }
    }
}

private const val STREAK_MS = 800L

/** Word tiles: the line cut into small tiles (dark, one in white, one in the part's colour), each filling as its words are sung. */
@Composable
internal fun WidgetLyrics(lines: List<SkyLine>, clock: State<Long>, song: SongTag, modifier: Modifier = Modifier, accent: Color = Color(0xFF0A84FF), keyword: String? = null) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    Column(modifier.padding(horizontal = 18.dp).padding(top = 110.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // the song's own tile, as a widget would show it
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF1C1C1E)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                BasicText("♪", style = TextStyle(color = Color.White, fontSize = 16.sp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                BasicText(song.title, maxLines = 1, style = TextStyle(color = Color.White, fontSize = 15.sp, fontFamily = Sans, fontWeight = FontWeight.W600))
                BasicText(song.artist, maxLines = 1, style = TextStyle(color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, fontFamily = Sans))
            }
        }
        if (cur >= 0) {
            val line = lines[cur]
            val chunks = line.units.chunked(max(1, (line.units.size + 3) / 4))
            chunks.chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEachIndexed { col, units ->
                        val n = row * 2 + col
                        val born = ((now - units.first().startMs) / 320f).coerceIn(0f, 1f)
                        val piece = SkyLine(units.first().startMs, line.endMs, units)
                        val hot = keyword != null && units.any { wordKey(it.text) == keyword }
                        val fill = if (hot) accent else if (n % 3 == 1) Color.White else Color(0xFF1C1C1E)
                        val ink = if (n % 3 == 1 && !hot) Color(0xFF111111) else Color.White
                        Box(
                            Modifier.weight(1f).height(112.dp).graphicsLayer {
                                alpha = born
                                scaleX = 0.88f + 0.12f * born
                                scaleY = 0.88f + 0.12f * born
                            }.clip(RoundedCornerShape(24.dp)).background(fill).padding(16.dp),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            BasicText(
                                sung(piece, now, ink),
                                style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 22.sp, lineHeight = 27.sp),
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** A stick figure who stands, sways and falls to the floor as the part goes on, the word of the part large and faint behind it. */
@Composable
internal fun FigureLyrics(lines: List<SkyLine>, clock: State<Long>, modifier: Modifier = Modifier, accent: Color = Color(0xFF6C8CFF), keyword: String? = null) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val start = lines.first().startMs
    val word = (keyword ?: "").uppercase()
    Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFF070B18), Color(0xFF111A33))))) {
        if (word.isNotEmpty()) {
            BasicText(
                word,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.align(Alignment.Center).graphicsLayer { alpha = ((now - start) / 600f).coerceIn(0f, 1f) },
                style = TextStyle(color = accent.copy(alpha = 0.14f), fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = (330f / max(6, word.length)).coerceIn(30f, 56f).sp, letterSpacing = 5.sp),
            )
        }
        Canvas(Modifier.align(Alignment.Center).fillMaxWidth().height(260.dp)) { drawFigure(Color.White, accent, now, start) }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 130.dp, start = 28.dp, end = 28.dp)) {
            if (cur >= 0) {
                BasicText(
                    sung(lines[cur], now, Color.White, emphasis = keyword, emColor = accent),
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 28.sp, lineHeight = 36.sp, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun smooth(x: Float): Float = x * x * (3f - 2f * x)

/** The figure: standing for the first moments (swaying), then tipping over about its feet until it lies on the ground. */
internal fun DrawScope.drawFigure(color: Color, glow: Color, now: Long, start: Long, canFall: Boolean = true) {
    val t = (now - start) / 1000f
    val fall = if (canFall) smooth(((t - 1.1f) / 1.3f).coerceIn(0f, 1f)) else 0f
    val h = size.height * 0.72f
    val feet = Offset(size.width / 2f - h * 0.1f * fall, size.height * 0.88f)
    val w = h * 0.045f
    // the floor
    drawLine(color.copy(alpha = 0.22f), Offset(size.width * 0.12f, feet.y + w), Offset(size.width * 0.88f, feet.y + w), strokeWidth = w * 0.5f, cap = StrokeCap.Round)
    val sway = (1f - fall) * 3f * sin(t * 2.2f)
    rotate(degrees = sway + 86f * fall, pivot = feet) {
        val hip = Offset(feet.x, feet.y - h * 0.42f)
        val neck = Offset(feet.x, feet.y - h * 0.80f)
        val headC = Offset(feet.x, feet.y - h * 0.90f)
        val stroke = Stroke(width = w, cap = StrokeCap.Round)
        // body
        drawLine(color, hip, neck, strokeWidth = w, cap = StrokeCap.Round)
        drawCircle(glow.copy(alpha = 0.18f), radius = h * 0.12f, center = headC)
        drawCircle(color, radius = h * 0.075f, center = headC, style = stroke)
        // arms: hang and swing, then fling up as it falls
        val armSwing = (1f - fall) * 0.25f * sin(t * 2.2f) + fall * 1.2f
        for (side in listOf(-1f, 1f)) {
            val a = (PI.toFloat() * (0.5f + 0.22f * side)) + side * armSwing
            val hand = Offset(neck.x + h * 0.30f * cos(a), neck.y + h * 0.05f + h * 0.30f * sin(a))
            drawLine(color, Offset(neck.x, neck.y + h * 0.04f), hand, strokeWidth = w, cap = StrokeCap.Round)
        }
        // legs: straight, then one bends once it is down
        for (side in listOf(-1f, 1f)) {
            val knee = Offset(hip.x + side * h * (0.06f + 0.10f * fall * (if (side > 0) 1f else 0.2f)), hip.y + h * 0.21f)
            val foot = Offset(hip.x + side * h * (0.09f + 0.07f * fall), feet.y)
            drawLine(color, hip, knee, strokeWidth = w, cap = StrokeCap.Round)
            drawLine(color, knee, foot, strokeWidth = w, cap = StrokeCap.Round)
        }
    }
}
