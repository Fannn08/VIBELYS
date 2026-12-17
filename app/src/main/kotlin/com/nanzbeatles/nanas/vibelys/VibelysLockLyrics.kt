package com.nanzbeatles.nanas.vibelys

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nanzbeatles.nanas.lyrics.LyricsEntry
import com.nanzbeatles.nanas.utils.rememberPreference
import kotlin.math.sin

val VibelysLockStyleKey = stringPreferencesKey("vibelysLockLyricStyle")
const val STYLE_KARAOKE = "karaoke"
private val Styles = listOf(STYLE_KARAOKE to "Karaoke", "sinema" to "Sinema", "serif" to "Serif", "kode" to "Kode")

@Composable
fun VibelysStylePicker() {
    var style by rememberPreference(VibelysLockStyleKey, STYLE_KARAOKE)
    Column {
        Text("Gaya lirik layar kunci", fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Styles.forEach { (id, name) ->
                FilterChip(selected = style == id, onClick = { style = id }, label = { Text(name, fontSize = 12.sp) })
            }
        }
    }
}

/** Semua progres dihitung dari posisi lagu, jadi ikut pause dan seek. */
@Composable
fun VibelysLockLyrics(
    style: String,
    entries: List<LyricsEntry>,
    index: Int,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = index,
        modifier = modifier,
        transitionSpec = {
            val dir = if (targetState >= initialState) 1 else -1
            (slideInVertically(spring(0.85f, Spring.StiffnessLow)) { dir * it / 5 } + fadeIn(tween(420))) togetherWith
                (slideOutVertically(tween(360)) { -dir * it / 6 } + fadeOut(tween(260)))
        },
        label = "lirik",
    ) { i ->
        val line = entries.getOrNull(i)
        val start = line?.time ?: 0L
        val end = entries.getOrNull(i + 1)?.time ?: (start + 5000L)
        val span = (end - start).coerceIn(400L, 9000L)
        val p = ((positionMs - start) / (span * 0.85f)).coerceIn(0f, 1f)
        val text = line?.text ?: "♪"
        Box(
            Modifier
                .fillMaxSize()
                .clickable { if (line != null) onSeek(line.time) }
                .graphicsLayer {
                    scaleX = 1f + 0.04f * p
                    scaleY = scaleX
                    rotationY = 2f * sin(positionMs / 2600f)
                }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (style) {
                "serif" -> Text(
                    lit(text, p, Color.White),
                    fontFamily = FontFamily.Serif, fontSize = 32.sp, lineHeight = 42.sp, textAlign = TextAlign.Center,
                )
                "kode" -> Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(Color(0xFF7FB4FF))) { append("lirik(\n  ") }
                        append(text.take((text.length * p).toInt()))
                        withStyle(SpanStyle(Color(0xFFFF4D6D))) { append("▍") }
                        withStyle(SpanStyle(Color(0xFF7FB4FF))) { append("\n)") }
                    },
                    color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 24.sp, lineHeight = 34.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(entries.getOrNull(i - 1)?.text.orEmpty(), color = Color.White.copy(alpha = 0.25f), fontSize = 17.sp)
                    Text(lit(text, p, Color.White), fontSize = 36.sp, lineHeight = 43.sp, fontWeight = FontWeight.ExtraBold)
                    Text(entries.getOrNull(i + 1)?.text.orEmpty(), color = Color.White.copy(alpha = 0.25f), fontSize = 17.sp)
                }
            }
        }
    }
}

/** Huruf menyala bertahap dengan tepi lembut. */
private fun lit(text: String, p: Float, color: Color) = buildAnnotatedString {
    val head = p * (text.length + 4)
    text.forEachIndexed { n, c ->
        val a = ((head - n) / 4f).coerceIn(0f, 1f)
        withStyle(SpanStyle(color.copy(alpha = 0.22f + 0.78f * a))) { append(c) }
    }
}
