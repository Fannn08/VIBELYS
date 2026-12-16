package com.zann.music.feature.lyrics.story

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.sin

internal class Frame(
    val mood: LyricMood, val index: Int, val line: String, val typed: String,
    val prev: String, val next: String, val cover: Any?, val time: () -> Long,
)

private val Blue = Color(0xFF007AFF)
private val Panel = Color(0xFF1C1C1E)

@Composable
private fun T(s: String, size: Int, color: Color = Color.White, weight: FontWeight = FontWeight.Normal,
    font: FontFamily = FontFamily.Default, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(s, modifier, color = color, fontSize = size.sp, lineHeight = (size * 1.3f).sp, fontWeight = weight, fontFamily = font, textAlign = align)

private fun Modifier.card(color: Color, r: Int = 18) = clip(RoundedCornerShape(r.dp)).background(color).padding(16.dp)

private fun cursor(f: Frame) = if (f.time() / 450 % 2 == 0L) "|" else " "

@Composable
internal fun CodeScene(f: Frame) = Column(Modifier.fillMaxWidth().card(Color(0xFF1E1E1E))) {
    val gray = Color(0xFF6A737D)
    T("● ● ●  lyrics.kt", 12, gray)
    Spacer(Modifier.height(12.dp))
    val code = buildAnnotatedString {
        fun add(s: String, c: Long) = withStyle(SpanStyle(Color(c))) { append(s) }
        add("fun ", 0xFF569CD6); add("feel", 0xFFDCDCAA); add("() {\n", 0xFFD4D4D4)
        add("  val ", 0xFF569CD6); add("line", 0xFF9CDCFE); add(" =\n  \"", 0xFFD4D4D4)
        add(f.typed + cursor(f), 0xFFCE9178); add("\"\n  ", 0xFFD4D4D4)
        add("heart", 0xFF9CDCFE); add(".hold(line)\n}", 0xFFD4D4D4)
    }
    Row {
        T((1..code.text.count { it == '\n' } + 1).joinToString("\n"), 17, gray, font = FontFamily.Monospace)
        Spacer(Modifier.width(12.dp))
        Text(code, fontFamily = FontFamily.Monospace, fontSize = 17.sp, lineHeight = 22.1.sp)
    }
}

@Composable
internal fun ChatScene(f: Frame) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val ms = f.time().coerceAtLeast(0)
    T("Hari ini %d:%02d".format(ms / 60000, ms / 1000 % 60), 11, Color.Gray, modifier = Modifier.align(Alignment.CenterHorizontally))
    @Composable
    fun bubble(s: String, mine: Boolean, pop: Boolean) {
        val scale = remember(f.index) { Animatable(if (pop) 0.6f else 1f) }
        LaunchedEffect(f.index) { scale.animateTo(1f, spring(0.55f, 380f)) }
        T(s, 20, modifier = Modifier.align(if (mine) Alignment.End else Alignment.Start).widthIn(max = 280.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }.card(if (mine) Blue else Color(0xFF2C2C2E), 22))
    }
    if (f.prev.isNotEmpty()) bubble(f.prev, f.index % 2 == 0, false)
    bubble(f.typed.ifEmpty { "…" }, f.index % 2 != 0, true)
}

@Composable
internal fun DocScene(f: Frame) = Box(Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(8.dp)).background(Color.White)) {
    Column {
        T("‹  Dokumen      B   I   U   ≡   ⋯", 13, Color(0xFF2B579A), modifier = Modifier.fillMaxWidth().background(Color(0xFFF1F3F4)).padding(12.dp))
        T(f.typed + cursor(f), 26, Color.Black, font = FontFamily.Serif, modifier = Modifier.padding(24.dp))
    }
    Canvas(Modifier.matchParentSize()) {
        val t = f.time() / 1000f
        repeat(16) { i ->
            val y = (i * 71f + t * (18 + i % 5 * 7)) % size.height
            val x = (i * 137f + sin(t + i) * 30f) % size.width
            rotate(t * 30 + i * 40, Offset(x, y)) { drawOval(Color(0x55E89AAE), Offset(x, y), Size(16f, 9f)) }
        }
    }
}

@Composable
internal fun VinylScene(f: Frame) = Row(Modifier.fillMaxWidth().card(Panel, 24), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(112.dp).graphicsLayer { rotationZ = f.time() % 6000 * 0.06f }.clip(CircleShape).background(Color.Black), Alignment.Center) {
            Canvas(Modifier.matchParentSize()) { repeat(5) { drawCircle(Color(0xFF333333), size.width / 2 - it * 7.dp.toPx(), style = Stroke(1f)) } }
            AsyncImage(f.cover, null, Modifier.size(50.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        }
        Canvas(Modifier.padding(top = 12.dp).size(100.dp, 32.dp)) {
            val t = f.time() / 160f
            repeat(12) { i ->
                val h = size.height * (0.15f + 0.85f * abs(sin(t * f.mood.calm + i * 1.7f)))
                drawRect(f.mood.accent, Offset(i * size.width / 12, size.height - h), Size(size.width / 18, h))
            }
        }
    }
    Column(Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T(f.prev, 13, Color.Gray)
        T(f.typed, 20, f.mood.accent, FontWeight.Bold)
        T(f.next, 13, Color.Gray)
    }
}

@Composable
internal fun CalendarScene(f: Frame) = Box(Modifier.fillMaxWidth().card(Color.White, 20), Alignment.Center) {
    Column {
        T("Desember", 22, Color.Black, FontWeight.Bold)
        repeat(5) { w ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { d -> T("${(w * 7 + d) % 31 + 1}", 13, Color.LightGray, modifier = Modifier.weight(1f).height(48.dp), align = TextAlign.Center) }
            }
        }
    }
    Column(Modifier.fillMaxWidth(0.85f).card(Blue, 14)) {
        T(f.typed, 21, weight = FontWeight.Bold)
        T("Sepanjang hari · lagu ini", 12, Color(0xCCFFFFFF))
    }
}

@Composable
internal fun ControlScene(f: Frame) {
    val words = f.typed.split(" ")
    val cut = (f.line.split(" ").size + 1) / 2
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().card(Panel, 28), Arrangement.SpaceEvenly) {
                listOf("✈", "ᯤ").forEach { T(it, 24, modifier = Modifier.size(52.dp).clip(CircleShape).background(Blue).wrapContentSize()) }
            }
            Column(Modifier.fillMaxWidth().heightIn(min = 140.dp).card(Panel, 28)) {
                T("☾ Focus", 13, Color.Gray)
                T(words.take(cut).joinToString(" "), 22, weight = FontWeight.Bold)
            }
        }
        repeat(2) { n ->
            Box(Modifier.width(62.dp).height(230.dp).clip(RoundedCornerShape(26.dp)).background(Panel), Alignment.BottomCenter) {
                Canvas(Modifier.matchParentSize()) {
                    val v = 0.5f + 0.35f * sin(f.time() / 300f * f.mood.calm + n * 2.4f)
                    drawRect(if (n == 0) Color.White else Blue, Offset(0f, size.height * (1 - v)), size)
                }
                T(words.drop(cut).filterIndexed { i, _ -> i % 2 == n }.joinToString("\n"), 12, Color.Black, FontWeight.Bold, modifier = Modifier.padding(6.dp))
            }
        }
    }
}

/** Siluet orang duduk memeluk lutut di dekat jendela berhujan; di mood lain sosoknya berjalan. */
private fun DrawScope.person(mood: LyricMood, t: Float) {
    val w = size.width
    val h = size.height
    fun p(x: Float, y: Float) = Offset(x * w, y * h)
    fun limb(width: Float, pts: List<Offset>) {
        for (i in 1 until pts.size) drawLine(Color(0xFF020305), pts[i - 1], pts[i], width * w, StrokeCap.Round)
    }
    drawRect(mood.accent.copy(alpha = 0.14f), p(0.12f, 0.08f), Size(w * 0.76f, h * 0.58f))
    drawLine(Color(0xFF05070A), p(0.5f, 0.08f), p(0.5f, 0.66f), 10f)
    drawLine(Color(0xFF05070A), p(0.12f, 0.37f), p(0.88f, 0.37f), 10f)
    drawRect(Color(0xFF030406), p(0f, 0.66f), Size(w, h * 0.34f))
    if (mood == LyricMood.SAD || mood == LyricMood.ROMANTIC) {
        val breath = sin(t * 1.4f) * 0.004f
        limb(0.13f, listOf(p(0.30f, 0.64f), p(0.35f, 0.49f + breath)))
        limb(0.04f, listOf(p(0.36f, 0.47f), p(0.39f, 0.44f)))
        drawCircle(Color(0xFF020305), w * 0.055f, p(0.41f, 0.415f + breath))
        limb(0.075f, listOf(p(0.32f, 0.645f), p(0.53f, 0.52f), p(0.59f, 0.65f), p(0.65f, 0.655f)))
        limb(0.04f, listOf(p(0.37f, 0.50f), p(0.45f, 0.58f), p(0.55f, 0.545f)))
    } else {
        val x = (t * 0.04f) % 1.2f - 0.1f
        val s = sin(t * 3f) * 0.06f
        drawCircle(Color(0xFF020305), w * 0.045f, p(x, 0.47f))
        limb(0.085f, listOf(p(x, 0.53f), p(x, 0.65f)))
        limb(0.04f, listOf(p(x, 0.65f), p(x + s, 0.78f)))
        limb(0.04f, listOf(p(x, 0.65f), p(x - s, 0.78f)))
    }
    repeat(90) { i ->
        val y = (i * 0.137f + t * (0.45f + i % 4 * 0.1f)) % 1f
        val x = (i * 0.618f) % 1f
        drawLine(Color.White.copy(alpha = 0.16f), p(x, y), p(x - 0.008f, y + 0.03f), 2f)
    }
}

@Composable
internal fun SilhouetteScene(f: Frame) = Box(Modifier.fillMaxWidth().height(430.dp).clip(RoundedCornerShape(20.dp))
    .background(Brush.verticalGradient(listOf(f.mood.top, f.mood.bottom)))) {
    AsyncImage(f.cover, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alpha = 0.18f,
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }))
    Canvas(Modifier.matchParentSize()) { person(f.mood, f.time() / 1000f) }
    if (f.mood == LyricMood.SAD) T("💔", 30, modifier = Modifier.align(Alignment.TopEnd).padding(18.dp).graphicsLayer {
        val beat = 1f + 0.15f * abs(sin(f.time() / 400f)); scaleX = beat; scaleY = beat
    })
    val words = f.typed.split(" ")
    Column(Modifier.align(Alignment.BottomCenter).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        T(words.take(words.size / 2).joinToString(" ").uppercase(), 17, weight = FontWeight.Light, align = TextAlign.Center)
        T(words.drop(words.size / 2).joinToString(" ").lowercase(), 28, weight = FontWeight.Black, align = TextAlign.Center)
    }
}

@Composable
internal fun NotesScene(f: Frame) = Column(Modifier.fillMaxWidth().height(340.dp).card(Color.Black)) {
    T("‹ Notes", 15, Color(0xFFFF9F0A))
    T(buildString { append(f.typed) }, 27, Color(0xFFFFD60A), FontWeight.Bold, modifier = Modifier.padding(top = 20.dp))
    T(cursor(f), 27, Color(0xFFFF9F0A))
}

@Composable
internal fun LockScene(f: Frame) = Column(Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(28.dp))
    .background(Brush.verticalGradient(listOf(f.mood.top, f.mood.bottom))).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    T("12:00", 76, weight = FontWeight.Bold)
    Spacer(Modifier.weight(1f))
    T(f.typed, 24, Color(0xFFBFE0FF), FontWeight.SemiBold, align = TextAlign.Center)
    Spacer(Modifier.weight(1f))
    Row(Modifier.fillMaxWidth().card(Color(0x33FFFFFF)), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(f.cover, null, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
        T("⏮     ⏯     ⏭", 22, modifier = Modifier.weight(1f), align = TextAlign.Center)
    }
}
