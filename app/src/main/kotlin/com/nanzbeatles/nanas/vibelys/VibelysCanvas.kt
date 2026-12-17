package com.nanzbeatles.nanas.vibelys

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlin.math.sin

/** Canvas pemutar: sampul bergerak pelan, cahaya emas, dan gelombang. Berhenti saat lagu dijeda. */
@Composable
fun VibelysCanvas(artUrl: String?, playing: Boolean) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        var last = 0L
        while (playing) {
            withFrameNanos { now ->
                if (last != 0L) time += (now - last) / 1e9f
                last = now
            }
        }
    }
    val gold = Color(0xFFD4AF5A)
    Box(Modifier.fillMaxSize().clipToBounds()) {
        AsyncImage(
            model = artUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.18f + 0.08f * sin(time / 7f)
                scaleY = scaleX
                translationX = size.width * 0.04f * sin(time / 9f)
                translationY = size.height * 0.025f * sin(time / 11f)
                alpha = 0.55f
            },
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0x99000000), Color(0x22000000), Color(0xF2080705))),
            ),
        )
        Canvas(Modifier.fillMaxSize()) {
            repeat(3) { n ->
                val c = Offset(
                    size.width * (0.5f + 0.4f * sin(time / (5f + n) + n * 2f)),
                    size.height * (0.25f + 0.22f * n + 0.05f * sin(time / 4f + n)),
                )
                val r = size.width * 0.5f
                drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = 0.16f), Color.Transparent), c, r), r, c)
            }
            repeat(3) { n ->
                val path = Path()
                val base = size.height * 0.72f + n * 10.dp.toPx()
                for (i in 0..48) {
                    val x = size.width * i / 48f
                    val y = base + sin(i * 0.28f + time * (1.1f + n * 0.3f)) * 14.dp.toPx() * sin(Math.PI.toFloat() * i / 48f)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, gold.copy(alpha = 0.3f - n * 0.08f), style = Stroke(1.5.dp.toPx()))
            }
        }
    }
}
