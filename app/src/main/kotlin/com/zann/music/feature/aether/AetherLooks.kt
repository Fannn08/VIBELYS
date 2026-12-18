// Other looks for the lyrics page of the AETHER player style: the words of the song set in the things a phone shows words in
// (a chat, a note, a lock screen, a code editor), each word appearing as it is sung. The sky (AetherSky.kt) is the first look.
package com.zann.music.feature.aether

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.zann.music.feature.aether.kit.Ink
import com.zann.music.feature.aether.kit.Sans
import com.zann.music.feature.aether.kit.Serif
import com.zann.music.feature.aether.kit.Txt
import com.zann.music.feature.aether.kit.Type
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Who the song is, for the looks that show it (the lock screen's player card). */
internal class SongTag(val title: String, val artist: String, val art: android.net.Uri?)

/** The song's time, one frame at a time: the player's reports are drawn gently into a clock that runs on its own (see the sky). */
@Composable
internal fun rememberSongClock(position: State<Long>, playing: Boolean): State<Long> {
    val clock = remember { mutableStateOf(position.value) }
    LaunchedEffect(playing) {
        var reported = position.value
        var reportedAt = withFrameNanos { it }
        var estimate = reported.toDouble()
        var last = reportedAt
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1e9).coerceIn(0.0, 0.1)
            last = now
            val p = position.value
            if (p != reported) {
                reported = p
                reportedAt = now
            }
            val heard = if (playing) reported + (now - reportedAt) / 1e6 else reported.toDouble()
            if (playing) estimate += dt * 1000.0
            val diff = heard - estimate
            estimate = if (!playing || abs(diff) > 400.0) heard else estimate + diff * min(1.0, dt * 5.0)
            clock.value = estimate.toLong() + LEAD_MS
            if (!playing) {
                snapshotFlow { position.value }.first { it != reported }
                last = withFrameNanos { it }
            }
        }
    }
    return clock
}

internal fun spaced(prev: String, next: String): Boolean {
    val a = prev.lastOrNull()?.code ?: return false
    val b = next.firstOrNull()?.code ?: return false
    fun cjk(c: Int) = Character.UnicodeScript.of(c).let { it == Character.UnicodeScript.HAN || it == Character.UnicodeScript.HIRAGANA || it == Character.UnicodeScript.KATAKANA || it == Character.UnicodeScript.THAI }
    return !(cjk(a) && cjk(b))
}

/** The letters of a word, lower-cased: how a word is matched against the words a scene is about. */
internal fun wordKey(s: String): String = s.lowercase().filter { it.isLetter() || it == '\'' }

/**
 * A line as a string whose words come in as they are sung: those not yet reached are clear, so the line keeps its size.
 * The word [emphasis] (where it occurs) is set apart in [emColor]: serif, italic and underlined, as the key word of a scene.
 */
internal fun sung(line: SkyLine, now: Long, color: Color, current: Color? = null, ahead: Color? = null, emphasis: String? = null, emColor: Color? = null): AnnotatedString =
    buildAnnotatedString {
        val last = line.units.indexOfLast { it.startMs <= now }
        line.units.forEachIndexed { i, u ->
            if (i > 0 && spaced(line.units[i - 1].text, u.text)) append(" ")
            val a = ((now - u.startMs) / 220f).coerceIn(0f, 1f)
            val target = if (current != null && i == last && now < line.endMs) current else color
            val c = if (ahead != null) androidx.compose.ui.graphics.lerp(ahead, target, a) else target.copy(alpha = a)
            if (emphasis != null && emphasis.isNotEmpty() && wordKey(u.text) == emphasis) {
                val ec = emColor ?: target
                val ce = if (ahead != null) androidx.compose.ui.graphics.lerp(ahead, ec, a) else ec.copy(alpha = a)
                withStyle(SpanStyle(color = ce, fontFamily = Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.W500, textDecoration = TextDecoration.Underline)) { append(u.text) }
            } else {
                withStyle(SpanStyle(color = c)) { append(u.text) }
            }
        }
    }

private fun doneLine(line: SkyLine, color: Color): AnnotatedString = buildAnnotatedString {
    line.units.forEachIndexed { i, u ->
        if (i > 0 && spaced(line.units[i - 1].text, u.text)) append(" ")
        withStyle(SpanStyle(color = color)) { append(u.text) }
    }
}

/** Messages: the lines go back and forth as bubbles, grey and blue, the words of the newest coming into it. */
@Composable
internal fun ChatLyrics(lines: List<SkyLine>, clock: State<Long>, modifier: Modifier = Modifier, accent: Color = Color(0xFF0A84FF)) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    Column(modifier.padding(horizontal = 16.dp).padding(top = 96.dp, bottom = 64.dp), verticalArrangement = Arrangement.Bottom) {
        if (cur >= 0) {
            for (i in max(0, cur - 4)..cur) {
                val mine = i % 2 == 1
                val age = cur - i
                val born = ((now - lines[i].startMs) / 260f).coerceIn(0f, 1f)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).graphicsLayer {
                        alpha = (1f - age * 0.2f).coerceAtLeast(0.22f) * born
                        translationY = (1f - born) * 24f
                    },
                    horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                ) {
                    Box(Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(22.dp)).background(if (mine) accent else Color(0xFF2C2C2E)).padding(horizontal = 16.dp, vertical = 10.dp)) {
                        BasicText(sung(lines[i], now, Color.White), style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W500, fontSize = 19.sp, lineHeight = 25.sp))
                    }
                }
            }
        }
    }
}

/** Notes: the song written out in a note, a page of lines at a time, with the caret at the word being sung. */
@Composable
internal fun NotesLyrics(lines: List<SkyLine>, clock: State<Long>, modifier: Modifier = Modifier) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val yellow = Color(0xFFFFD60A)
    Column(modifier.background(Color(0xFF1C1C1E)).padding(horizontal = 22.dp).padding(top = 64.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText("‹ Notes", style = TextStyle(color = yellow, fontSize = 17.sp, fontFamily = Sans))
            BasicText("Done", style = TextStyle(color = yellow, fontSize = 15.sp, fontFamily = Sans))
        }
        Spacer(Modifier.height(26.dp))
        if (cur >= 0) {
            val page = 6
            val from = cur / page * page
            for (i in from..min(cur, from + page - 1)) {
                val text = sung(lines[i], now, Color.White)
                val shown =
                    if (i == cur && now < lines[i].endMs + 600) buildAnnotatedString {
                        append(text)
                        withStyle(SpanStyle(color = yellow)) { append("▏") }
                    } else text
                BasicText(shown, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 27.sp, lineHeight = 36.sp), modifier = Modifier.padding(bottom = 6.dp))
            }
        }
    }
}

/** Lock screen: the day, the time, the line sung so far in blue and the word being sung in white, the song's card below. */
@Composable
internal fun LockLyrics(lines: List<SkyLine>, clock: State<Long>, song: SongTag, modifier: Modifier = Modifier, accent: Color = Color(0xFF0A84FF)) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val date = remember { SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()) }
    val time = remember { SimpleDateFormat("h:mm", Locale.getDefault()).format(Date()) }
    Column(modifier.background(Color(0xFF0B0D17)).padding(horizontal = 26.dp).padding(top = 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText(date, style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 17.sp, fontFamily = Sans, fontWeight = FontWeight.W500))
        BasicText(time, style = TextStyle(color = Color.White, fontSize = 84.sp, lineHeight = 90.sp, fontFamily = Sans, fontWeight = FontWeight.W700))
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.TopStart) {
            if (cur >= 0) {
                BasicText(
                    sung(lines[cur], now, androidx.compose.ui.graphics.lerp(accent, Color.White, 0.35f), current = Color.White),
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.W700, fontSize = 23.sp, lineHeight = 30.sp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.1f)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(song.art, null, contentScale = ContentScale.Crop, modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                BasicText(song.title, maxLines = 1, style = TextStyle(color = Color.White, fontSize = 15.sp, fontFamily = Sans, fontWeight = FontWeight.W600))
                BasicText(song.artist, maxLines = 1, style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, fontFamily = Sans))
            }
            Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                BasicText("▶", style = TextStyle(color = Color.Black, fontSize = 12.sp))
            }
        }
    }
}

/** Code: each line of the song a statement in an editor, its words typed into the string as they are sung. */
@Composable
internal fun CodeLyrics(lines: List<SkyLine>, clock: State<Long>, song: SongTag, modifier: Modifier = Modifier) {
    val now = clock.value
    val cur = lines.indexOfLast { it.startMs <= now }
    val mono = FontFamily.Monospace
    val keyword = Color(0xFFFF7B72)
    val fn = Color(0xFFD2A8FF)
    val string = Color(0xFFA5D6FF)
    val dim = Color(0xFF6E7681)
    val name = remember(song.title) { song.title.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "song" }.take(18) }
    Column(modifier.background(Color(0xFF0D1117)).padding(horizontal = 18.dp).padding(top = 90.dp)) {
        Row {
            BasicText(" 1", style = TextStyle(color = dim, fontFamily = mono, fontSize = 14.sp, lineHeight = 24.sp))
            Spacer(Modifier.size(14.dp))
            BasicText(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = keyword)) { append("function ") }
                    withStyle(SpanStyle(color = fn)) { append("$name()") }
                    withStyle(SpanStyle(color = Color.White)) { append(" {") }
                },
                style = TextStyle(fontFamily = mono, fontSize = 14.sp, lineHeight = 24.sp),
            )
        }
        if (cur >= 0) {
            val page = 8
            val from = cur / page * page
            for (i in from..min(cur, from + page - 1)) {
                Row {
                    BasicText("%2d".format(i - from + 2), style = TextStyle(color = dim, fontFamily = mono, fontSize = 14.sp, lineHeight = 24.sp))
                    Spacer(Modifier.size(14.dp))
                    val typed = sung(lines[i], now, string)
                    BasicText(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = Color.White)) { append("  sing(") }
                            withStyle(SpanStyle(color = string)) { append("\"") }
                            append(typed)
                            if (i == cur && now < lines[i].endMs + 600) withStyle(SpanStyle(color = Color.White)) { append("▍") }
                            withStyle(SpanStyle(color = string)) { append("\"") }
                            withStyle(SpanStyle(color = Color.White)) { append(");") }
                        },
                        style = TextStyle(fontFamily = mono, fontSize = 14.sp, lineHeight = 24.sp),
                    )
                }
            }
        }
    }
}
