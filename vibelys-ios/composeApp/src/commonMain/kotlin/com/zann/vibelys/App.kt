package com.zann.vibelys

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Styles = listOf("Kode", "Fokus", "Flip", "Kinetik", "Bintang", "Klasik")

/**
 * Stage 2 of VIBELYS on iPhone: the same test page, now with sound (AVPlayer plays the song that is inside the app) and with the words
 * following the real position of the music. Six lyric styles: the three of stage 1 and three new ones.
 */
@Composable
fun App(player: SongPlayer) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        val clock = rememberSongClock(player, DemoDurationMs)
        val lines = remember { demoLines() }
        var style by remember { mutableStateOf(0) }
        var dragging by remember { mutableStateOf(false) }
        var dragValue by remember { mutableStateOf(0f) }

        LaunchedEffect(player) { player.load("demo.wav") }
        DisposableEffect(player) { onDispose { player.release() } }

        val now = if (dragging) dragValue.toLong() else clock.positionMs
        val total = maxOf(1L, clock.durationMs)

        Column(Modifier.fillMaxSize().background(Color.Black).safeContentPadding()) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                BasicText("VIBELYS", style = TextStyle(color = Color.White, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 20.sp))
                BasicText("iPhone · tahap 2: suara dan enam gaya lirik", style = TextStyle(color = Color(0xFF8E8E93), fontFamily = FontFamily.SansSerif, fontSize = 13.sp))
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Styles.forEachIndexed { i, name ->
                    Box(
                        Modifier.clip(RoundedCornerShape(16.dp)).background(if (i == style) Color.White else Color(0xFF1C1C1E)).clickable { style = i }.padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        BasicText(name, style = TextStyle(color = if (i == style) Color.Black else Color.White, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
                when (style) {
                    0 -> CodeTypingLyrics(lines, now, Color(0xFF61AFEF), Modifier.fillMaxSize())
                    1 -> FocusLyrics(lines, now, Color(0xFFFF4D6D), Modifier.fillMaxSize())
                    2 -> FlipLyrics(lines, now, Color(0xFFFFD60A), Modifier.fillMaxSize())
                    3 -> KineticLyrics(lines, now, Color(0xFF7CFFB2), Modifier.fillMaxSize())
                    4 -> StarLyrics(lines, now, Color(0xFF8AB4FF), Modifier.fillMaxSize())
                    else -> ClassicLyrics(lines, now, Color(0xFFE8B84A), Modifier.fillMaxSize())
                }
            }
            Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Slider(
                    value = now.toFloat().coerceIn(0f, total.toFloat()),
                    onValueChange = {
                        dragging = true
                        dragValue = it
                    },
                    onValueChangeFinished = {
                        clock.seekTo(dragValue.toLong())
                        dragging = false
                    },
                    valueRange = 0f..total.toFloat(),
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    BasicText(timeText(now), style = TextStyle(color = Color(0xFF8E8E93), fontSize = 14.sp))
                    Box(
                        Modifier.clip(RoundedCornerShape(26.dp)).background(Color.White).clickable { clock.toggle() }.padding(horizontal = 30.dp, vertical = 12.dp),
                    ) {
                        BasicText(if (clock.playing) "Jeda" else "Putar", style = TextStyle(color = Color.Black, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 16.sp))
                    }
                    BasicText(timeText(total), style = TextStyle(color = Color(0xFF8E8E93), fontSize = 14.sp))
                }
            }
        }
    }
}

private fun timeText(ms: Long): String {
    val s = ms / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
