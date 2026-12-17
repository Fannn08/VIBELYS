package com.zann.music.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/** Waktu canvas (detik); berhenti saat tidak aktif. */
@Composable
internal fun rememberAuraTime(running: Boolean): FloatState {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        var last = 0L
        while (running) {
            withFrameNanos { now ->
                if (last != 0L) time.floatValue += (now - last) / 1e9f
                last = now
            }
        }
    }
    return time
}

/** Cahaya emas dan gelombang di latar pemutar. */
@Composable
internal fun VibelysAura(time: FloatState) {
    val gold = Color(0xFFD4AF5A)
    Canvas(Modifier.fillMaxSize()) {
        val t = time.floatValue
        repeat(3) { n ->
            val c = Offset(size.width * (0.5f + 0.4f * sin(t / (5f + n) + n * 2f)), size.height * (0.25f + 0.22f * n))
            val r = size.width * 0.55f
            drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = 0.16f), Color.Transparent), c, r), r, c)
        }
        repeat(3) { n ->
            val path = Path()
            val base = size.height * 0.70f + n * 10.dp.toPx()
            for (i in 0..48) {
                val x = size.width * i / 48f
                val y = base + sin(i * 0.28f + t * (1.1f + n * 0.3f)) * 14.dp.toPx() * sin(Math.PI.toFloat() * i / 48f)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, gold.copy(alpha = 0.3f - n * 0.08f), style = Stroke(1.5.dp.toPx()))
        }
    }
}
