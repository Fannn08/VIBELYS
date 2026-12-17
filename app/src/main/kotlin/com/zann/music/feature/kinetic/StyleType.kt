package com.zann.music.feature.kinetic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlin.math.floor

// ------------------------------------------------------------------ ACTIVE

/** Baris aktif menonjol; tetangga memudar dan kabur; kata menyala mengikuti waktu; satu kata kunci beraksen. */
@Composable
internal fun ActiveStyle(f: Frame) {
    val key = keywordOf(f.cue.text)
    val words = f.cue.words
    val upto = f.typed * words.size
    val whole = floor(upto).toInt()
    val partial = upto - whole
    val keyColor = f.accent.mix(Color.White, 0.2f)
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(f.mood.dark, f.mood.dark.mix(f.accent, 0.20f), f.mood.dark))),
    ) {
        Txt(
            key.uppercase(), 150f, f.accent.copy(alpha = 0.07f),
            Modifier.align(Alignment.BottomEnd).graphicsLayer { rotationZ = -8f; translationX = 30f * density },
            f.fonts.display, FontWeight.Black, scaleX = 0.8f, maxLines = 1, softWrap = false,
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth.value - 60f
            val fs = fitSp(f.cue.text.length, w * 1.6f, 0.5f, 40f, 25f)
            Column(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .padding(horizontal = 30.dp)
                    .graphicsLayer { translationY = 64f * density * (1f - easeOut(f.since / 380f)) },
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                for (d in -2..-1) {
                    val c = f.cueAt(f.i + d)
                    Txt(
                        c?.text.orEmpty(), if (d == -1) 19f else 16f, Color.White,
                        Modifier.graphicsLayer { alpha = if (d == -1) 0.32f else 0.14f; blurFx(if (d == -1) 1.5f else 3.5f) },
                        f.fonts.sans, FontWeight.Medium, maxLines = 2,
                    )
                }
                TxtA(
                    buildAnnotatedString {
                        words.forEachIndexed { n, word ->
                            val lit = when {
                                n < whole -> 1f
                                n == whole -> 0.3f + 0.7f * partial
                                else -> 0.3f
                            }
                            val isKey = word == key
                            val color = if (isKey) keyColor else Color.White
                            withStyle(
                                SpanStyle(
                                    color = color.copy(alpha = if (isKey) 1f else lit),
                                    shadow = if (isKey && lit > 0.9f) Shadow(f.accent.copy(alpha = 0.8f), Offset.Zero, 28f) else null,
                                ),
                            ) { append(word) }
                            if (n < words.lastIndex) append(" ")
                        }
                    },
                    fs, Color.White, family = f.fonts.sans, weight = FontWeight.ExtraBold, lineHeight = fs * 1.18f,
                    spacing = -0.5f,
                )
                Box(Modifier.fillMaxWidth(f.progress.coerceAtLeast(0.02f)).height(3.dp).background(f.accent))
                for (d in 1..2) {
                    val c = f.cueAt(f.i + d)
                    Txt(
                        c?.text.orEmpty(), if (d == 1) 19f else 16f, Color.White,
                        Modifier.graphicsLayer { alpha = if (d == 1) 0.32f else 0.14f; blurFx(if (d == 1) 1.5f else 3.5f) },
                        f.fonts.sans, FontWeight.Medium, maxLines = 2,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ STACK

/** Satu baris dipecah jadi blok bertingkat: ukuran, ketebalan (tipis vs tebal), dan posisi berbeda. */
@Composable
internal fun StackStyle(f: Frame) {
    val words = f.cue.words
    val blocksN = (words.size / 2).coerceIn(1, 4)
    val per = ((words.size + blocksN - 1) / blocksN).coerceAtLeast(1)
    val blocks = words.chunked(per).map { it.joinToString(" ") }
    val key = keywordOf(f.cue.text)
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(f.mood.dark, f.mood.dark.mix(f.accent2, 0.12f)))),
    ) {
        Txt(
            "%02d / %02d".format(f.inScene + 1, f.sceneSize), 11f, Color.White.copy(alpha = 0.35f),
            Modifier.align(Alignment.TopStart).padding(26.dp), f.fonts.mono, spacing = 2f,
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth.value - 52f
            Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 26.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                blocks.forEachIndexed { n, b ->
                    val at = 0.7f * n / blocks.size
                    val pop = easeOut(((f.typed - at) * f.typeMs / 420f).coerceIn(0f, 1f))
                    val bold = (n + f.scene.variant) % 2 == 1 || blocks.size == 1
                    val isKey = b.contains(key, ignoreCase = true) && key.isNotEmpty()
                    val txt = if (bold) b.uppercase() else b.lowercase()
                    val fs = if (bold) fitSp(txt.length, w, 0.5f, 56f, 26f) else fitSp(txt.length, w, 0.5f, 34f, 20f)
                    val side = when ((n + f.scene.variant / 3) % 3) {
                        0 -> Alignment.Start
                        1 -> Alignment.End
                        else -> Alignment.CenterHorizontally
                    }
                    Txt(
                        txt, fs, if (bold && (isKey || n == 1)) f.accent else Color.White,
                        Modifier
                            .align(side)
                            .graphicsLayer {
                                alpha = pop
                                translationY = (1f - pop) * 60f * density
                                translationX = 7f * density * swing(f.ms, 2400f, n * 1.3f)
                                rotationZ = if (bold) -2.2f * (1f - 0.5f * f.mood.calm) else 0f
                                val sc = 0.9f + 0.1f * backOut(pop)
                                scaleX = sc
                                scaleY = sc
                                blurFx(0f, 18f * (1f - pop))
                            },
                        f.fonts.display, if (bold) FontWeight.Black else FontWeight.Light,
                        lineHeight = fs * 1.05f, scaleX = if (bold) 0.9f else 1f, spacing = if (bold) -1f else 3f,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ BOLD

private fun boldChunks(words: List<String>): List<String> {
    val out = ArrayList<String>()
    var cur = ArrayList<String>()
    var len = 0
    for (w in words) {
        cur.add(w)
        len += w.length + 1
        val stop = w.endsWith(",") || w.endsWith(".") || w.endsWith("?") || w.endsWith("!")
        if (cur.size >= 3 || len >= 15 || stop) {
            out.add(cur.joinToString(" ").trimEnd(',', ';'))
            cur = ArrayList()
            len = 0
        }
    }
    if (cur.isNotEmpty()) out.add(cur.joinToString(" ").trimEnd(',', ';'))
    return out
}

/** Huruf putih raksasa, satu frasa sekali tampil: flip 3D masuk, bayangan cermin keluar, blur gerak. */
@Composable
internal fun BoldStyle(f: Frame) {
    val chunks = boldChunks(f.cue.words)
    val total = chunks.sumOf { it.length }.coerceAtLeast(1)
    val starts = FloatArray(chunks.size)
    var acc = 0
    for (n in chunks.indices) { starts[n] = acc.toFloat() / total; acc += chunks[n].length }
    var k = 0
    for (n in chunks.indices) if (starts[n] <= f.typed) k = n
    val kSince = (f.typed - starts[k]) * f.typeMs
    val key = keywordOf(f.cue.text)
    val chunk = chunks[k].uppercase()
    val hot = key.isNotEmpty() && chunks[k].contains(key, ignoreCase = true)
    val p = seg(kSince, 0f, 300f)
    val top = f.accent.mix(Color.Black, 0.80f)
    val bottom = f.accent.mix(Color.Black, 0.92f)

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom)))) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.radialGradient(
                    listOf(f.accent.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width / 2f, size.height * 0.46f),
                    radius = size.minDimension * 0.85f,
                ),
            )
            // garis cahaya tipis yang mengalir
            for (n in 0 until 5) {
                val y = size.height * (((f.ms / (5200f + n * 700f)) + n * 0.21f) % 1f)
                drawLine(Color.White.copy(alpha = 0.04f), Offset(0f, y), Offset(size.width, y), 1.5f * density)
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth.value - 48f
            val longest = chunk.split(' ').maxOf { it.length }
            val fs = fitSp(maxOf(longest, (chunk.length + 1) / 2), w, 0.47f, 112f, 38f)
            val color = if (hot) f.accent.mix(Color.White, 0.25f) else Color.White
            if (k > 0) {
                Txt(
                    chunks[k - 1].uppercase(), fs, Color.White,
                    Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                        .graphicsLayer {
                            scaleY = -1f
                            translationY = fs * 1.25f * density
                            alpha = 0.22f * (1f - seg(kSince, 0f, 360f))
                            blurFx(0f, 7f)
                        },
                    f.fonts.display, FontWeight.Black, TextAlign.Center, lineHeight = fs * 0.95f, scaleX = 0.78f,
                )
            }
            Txt(
                chunk, fs, color,
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .graphicsLayer {
                        val e = easeOut(p)
                        rotationX = -75f * (1f - e) * (1f - 0.4f * f.mood.calm)
                        val sc = 1.35f - 0.35f * backOut(p)
                        scaleX = sc
                        scaleY = sc
                        alpha = easeOut(seg(kSince, 0f, 120f))
                        translationX = (1f - p) * 10f * density * swing(f.ms, 40f)
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        cameraDistance = 14f * density
                        blurFx(0f, 26f * (1f - p))
                    },
                f.fonts.display, FontWeight.Black, TextAlign.Center, lineHeight = fs * 0.95f, scaleX = 0.78f,
                shadow = Shadow(f.accent.copy(alpha = if (hot) 0.7f else 0.25f), Offset.Zero, if (hot) 40f else 18f),
            )
            Txt(
                f.cue.text, 12f, Color.White.copy(alpha = 0.38f),
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 30.dp, vertical = 34.dp),
                f.fonts.sans, align = TextAlign.Center, maxLines = 2,
            )
        }
    }
}
