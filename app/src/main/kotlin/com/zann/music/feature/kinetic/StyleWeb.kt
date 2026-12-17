package com.zann.music.feature.kinetic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlin.math.sin

@Composable
private fun Magnifier(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(16.dp)) {
        val sw = 1.8.dp.toPx()
        drawCircle(tint, size.width * 0.34f, Offset(size.width * 0.42f, size.height * 0.42f), style = Stroke(sw))
        drawLine(tint, Offset(size.width * 0.66f, size.height * 0.66f), Offset(size.width * 0.92f, size.height * 0.92f), sw, StrokeCap.Round)
    }
}

// ------------------------------------------------------------------ BROWSER

/** Jendela browser melayang di latar bergradasi; kolom cari mengetik lirik dengan saran otomatis. */
@Composable
internal fun BrowserStyle(f: Frame) {
    val sign = if (f.mood.rnd(f.scene.index, 8) < 0.5f) 1f else -1f
    val top = f.accent2.mix(Color(0xFF0B3B5A), 0.55f)
    val bottom = f.accent.mix(Color.Black, 0.62f)
    val ink = Color(0xFF202124)
    val key = keywordOf(f.cue.text)
    val letters = listOf(f.accent, f.accent2, Color(0xFFFFC857), f.accent, Color(0xFF3DDBB0), f.accent2, Color(0xFFFF6B6B))
    val suggestions = listOf(
        f.cue.text,
        f.next?.text ?: "$key arti",
        f.prev?.text ?: "$key lirik",
    )
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom)))) {
        Canvas(Modifier.fillMaxSize()) {
            // cahaya air yang bergeser pelan di belakang jendela
            for (n in 0 until 6) {
                val cx = size.width * (0.15f + 0.7f * ((n * 0.37f) % 1f)) + sin(f.ms / (2200f + n * 300f) + n) * 40.dp.toPx()
                val cy = size.height * (0.12f + 0.76f * ((n * 0.61f) % 1f)) + sin(f.ms / (2800f + n * 210f)) * 30.dp.toPx()
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent), Offset(cx, cy), size.minDimension * 0.28f),
                    size.minDimension * 0.28f, Offset(cx, cy),
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val fs = fitSp(f.cue.text.length.coerceAtMost(40), maxWidth.value * 0.92f - 90f, 0.56f, 21f, 15f)
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.92f)
                    .graphicsLayer {
                        rotationY = sign * (12f + 14f * swing(f.ms, 2600f)) * f.mood.tilt
                        rotationX = (6f + 3f * swing(f.ms, 3100f)) * f.mood.tilt
                        translationY = 6f * density * swing(f.ms, 1900f)
                        cameraDistance = 12f * density
                        shadowElevation = 26f * density
                        shape = RoundedCornerShape(14.dp)
                        clip = true
                    }
                    .background(Color(0xFFF8F9FB))
                    .padding(bottom = 22.dp),
            ) {
                // bilah jendela: tiga titik, tab, alamat yang ikut mengetik
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFFE6E8EC)).padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (c in listOf(Color(0xFFFF5F57), Color(0xFFFFBD2E), Color(0xFF28C840))) {
                        Box(Modifier.size(9.dp).background(c, CircleShape))
                        Spacer(Modifier.width(5.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Txt(
                        "vibelys.search/?q=" + f.shown.replace(' ', '+'), 10f, Color(0xFF5F6368),
                        Modifier.weight(1f).background(Color.White, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                        f.fonts.mono, maxLines = 1, softWrap = false,
                    )
                }
                Spacer(Modifier.height(26.dp))
                TxtA(
                    buildAnnotatedString {
                        "Vibelys".forEachIndexed { n, ch -> withStyle(SpanStyle(color = letters[n % letters.size])) { append(ch) } }
                    },
                    44f, ink, Modifier.align(Alignment.CenterHorizontally), f.fonts.display, FontWeight.Bold, spacing = -1f,
                )
                Spacer(Modifier.height(18.dp))
                // kolom cari
                Row(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFFD7DAE0), RoundedCornerShape(26.dp))
                        .background(Color.White, RoundedCornerShape(26.dp))
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt("+", 20f, Color(0xFF5F6368), family = f.fonts.sans)
                    Spacer(Modifier.width(10.dp))
                    TxtA(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = ink)) { append(f.shown) }
                            if (f.cursorOn) withStyle(SpanStyle(color = f.accent, fontWeight = FontWeight.Black)) { append("|") }
                        },
                        fs, ink, Modifier.weight(1f), f.fonts.sans, FontWeight.Medium,
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(10.dp, 16.dp).background(Color(0xFF8AB4F8), RoundedCornerShape(5.dp)))
                }
                // saran otomatis
                val appear = seg(f.typed, 0.18f, 0.4f)
                Column(
                    Modifier
                        .padding(horizontal = 24.dp)
                        .padding(top = 6.dp)
                        .graphicsLayer { alpha = appear; translationY = (1f - appear) * -12f },
                ) {
                    suggestions.forEachIndexed { n, s ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (n == 0) Color(0xFFEFF1F5) else Color.Transparent, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Magnifier(Color(0xFF80868B))
                            Spacer(Modifier.width(10.dp))
                            val matched = if (n == 0) f.shown.length.coerceAtMost(s.length) else 0
                            TxtA(
                                buildAnnotatedString {
                                    withStyle(SpanStyle(color = ink, fontWeight = FontWeight.Medium)) { append(s.substring(0, matched)) }
                                    withStyle(SpanStyle(color = Color(0xFF5F6368), fontWeight = FontWeight.Bold)) { append(s.substring(matched)) }
                                },
                                14f, ink, family = f.fonts.sans, maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ SEARCH

/** Kolom cari video mengetik separuh lirik; separuhnya muncul sebagai tulisan tangan di langit senja. */
@Composable
internal fun SearchStyle(f: Frame) {
    val sign = if (f.mood.rnd(f.scene.index, 10) < 0.5f) 1f else -1f
    val words = f.cue.words
    val split = if (words.size >= 3) (words.size + 1) / 2 else words.size
    val barText = words.take(split).joinToString(" ")
    val panelText = words.drop(split).joinToString(" ").ifBlank { keywordOf(f.cue.text) }
    val barCount = (barText.length * seg(f.typed, 0f, 0.5f)).toInt().coerceIn(0, barText.length)
    val reveal = easeOut(seg(f.typed, 0.45f, 1f))
    val sky1 = f.accent2.mix(Color(0xFF16305F), 0.6f)
    val sky2 = Color(0xFF3F74B8).mix(f.accent, 0.15f)
    val horizon = f.accent.mix(Color(0xFFFFA45E), 0.55f)

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0C111C), Color(0xFF151B2A))))) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val panelW = maxWidth.value * 0.9f - 40f
            val fs = fitSp(panelText.length.coerceAtMost(30), panelW, 0.34f, 44f, 26f)
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.92f)
                    .graphicsLayer {
                        rotationY = sign * (7f + 5f * swing(f.ms, 2800f)) * f.mood.tilt
                        rotationX = 3f * swing(f.ms, 3400f) * f.mood.tilt
                        cameraDistance = 12f * density
                    },
            ) {
                // bilah aplikasi
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(26.dp, 18.dp)) {
                        drawRoundRect(f.accent, cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()))
                        val p = Path().apply {
                            moveTo(size.width * 0.40f, size.height * 0.28f)
                            lineTo(size.width * 0.40f, size.height * 0.72f)
                            lineTo(size.width * 0.68f, size.height * 0.50f)
                            close()
                        }
                        drawPath(p, Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                    Txt("VIBELYS", 14f, Color.White, family = f.fonts.display, weight = FontWeight.Bold, spacing = 1f)
                    Spacer(Modifier.weight(1f))
                    for (n in 0 until 3) {
                        Box(Modifier.padding(start = 8.dp).size(16.dp).background(Color.White.copy(alpha = 0.16f), CircleShape))
                    }
                }
                // kolom cari
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF212938), RoundedCornerShape(22.dp))
                        .border(1.dp, f.accent.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Magnifier(Color(0xFFB8C0D0))
                    Spacer(Modifier.width(10.dp))
                    TxtA(
                        buildAnnotatedString {
                            append(barText.substring(0, barCount))
                            if (barCount < barText.length || f.cursorOn) withStyle(SpanStyle(color = f.accent, fontWeight = FontWeight.Black)) { append("|") }
                        },
                        17f, Color.White, Modifier.weight(1f), f.fonts.sans, FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(14.dp))
                // hasil: langit senja dengan tulisan tangan yang tersapu muncul
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.55f)
                        .background(Brush.verticalGradient(listOf(sky1, sky2, horizon)), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(
                        panelText, fs, Color.White,
                        Modifier
                            .padding(horizontal = 20.dp)
                            .drawWithContent {
                                clipRect(right = size.width * reveal) { this@drawWithContent.drawContent() }
                            },
                        f.fonts.hand, FontWeight.Bold, TextAlign.Center, lineHeight = fs * 1.1f, italic = true,
                        shadow = Shadow(Color(0x66000000), Offset(0f, 3f), 12f),
                    )
                    // bilah putar di dasar panel: ikut waktu baris
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(f.progress.coerceAtLeast(0.01f))
                            .height(3.dp)
                            .background(f.accent),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Txt(
                    f.prev?.text ?: keywordOf(f.cue.text), 13f, Color.White.copy(alpha = 0.45f),
                    family = f.fonts.sans, maxLines = 1,
                )
            }
        }
    }
}
