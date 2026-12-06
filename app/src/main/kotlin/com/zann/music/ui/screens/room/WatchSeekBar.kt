package com.zann.music.ui.screens.room

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.data.room.watch.WatchTime
import com.zann.music.ui.theme.VyoraAccent
import com.zann.music.ui.theme.VyoraText
import com.zann.music.ui.theme.VyoraTextMuted

/**
 * Seekbar nobar ala YouTube: garis dasar, garis penyangga (bagian yang sudah terunduh), garis putar berwarna aksen,
 * dan kenop yang membesar saat digeser. Di bawahnya: waktu berjalan di kiri dan durasi total di kanan (`mm:ss`).
 *
 * - [interactive] = true (Host): ketuk atau geser untuk pindah posisi; [onSeek] dipanggil SEKALI saat jari diangkat.
 *   Selama digeser, waktu di kiri menampilkan posisi tujuan (berwarna aksen) dan posisi pemutar tidak ikut melompat.
 * - [interactive] = false (penonton): hanya menampilkan posisi dan durasi secara real-time; tanpa kenop dan tidak
 *   bisa disentuh, karena posisi penonton selalu mengikuti Host.
 * - [durationMs] <= 0 (belum diketahui): garis kosong dan durasi tampil `--:--`.
 */
@Composable
fun WatchSeekBar(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    interactive: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val known = durationMs > 0L
    val canSeek = interactive && known
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val dragging = dragFraction != null
    val latestOnSeek by rememberUpdatedState(onSeek)

    val played = dragFraction ?: WatchTime.fraction(positionMs, durationMs)
    val buffered = maxOf(WatchTime.fraction(bufferedMs, durationMs), played)
    val shownMs = dragFraction?.let { WatchTime.positionAt(it, durationMs) } ?: positionMs

    val accent = VyoraAccent
    val muted = VyoraTextMuted
    val textColor = VyoraText
    val trackColor = muted.copy(alpha = 0.28f)
    val bufferColor = muted.copy(alpha = 0.55f)

    val trackHeight by animateDpAsState(if (dragging) 6.dp else 3.dp, tween(120), label = "seekTrack")
    val thumbRadius by animateDpAsState(if (dragging) 9.dp else 6.dp, tween(120), label = "seekThumb")

    val clock = WatchTime.format(shownMs)
    val total = if (known) WatchTime.format(durationMs) else "--:--"

    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .semantics {
                    stateDescription = "$clock dari $total"
                    progressBarRangeInfo = ProgressBarRangeInfo(played, 0f..1f)
                    if (canSeek) {
                        setProgress { target ->
                            latestOnSeek(WatchTime.positionAt(target, durationMs))
                            true
                        }
                    }
                }
                .pointerInput(canSeek) {
                    if (!canSeek) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        var last = (down.position.x / width).coerceIn(0f, 1f)
                        dragFraction = last
                        val finished = drag(down.id) { change ->
                            last = (change.position.x / width).coerceIn(0f, 1f)
                            dragFraction = last
                            change.consume()
                        }
                        dragFraction = null
                        if (finished) latestOnSeek(WatchTime.positionAt(last, durationMs))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxWidth().height(28.dp)) {
                val w = size.width
                val cy = size.height / 2f
                val h = trackHeight.toPx()
                val top = cy - h / 2f
                val corner = CornerRadius(h / 2f, h / 2f)
                drawRoundRect(trackColor, Offset(0f, top), Size(w, h), corner)
                if (known) {
                    drawRoundRect(bufferColor, Offset(0f, top), Size(w * buffered, h), corner)
                    drawRoundRect(accent, Offset(0f, top), Size((w * played).coerceAtLeast(h), h), corner)
                    if (interactive) drawCircle(accent, thumbRadius.toPx(), Offset((w * played).coerceIn(0f, w), cy))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                clock,
                color = if (dragging) accent else textColor,
                fontSize = 12.sp,
                fontWeight = if (dragging) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(total, color = muted, fontSize = 12.sp)
        }
    }
}

/**
 * Seekbar tipis di garis tepi bawah video (di dalam overlay pemutar, ala YouTube).
 *
 * - [showThumb] = false (kontrol tersembunyi): hanya garis progres 2dp menempel di tepi bawah, tidak bisa disentuh
 *   (ketukan diteruskan ke pemutar untuk memunculkan kontrol).
 * - [showThumb] = true (kontrol tampil): garis 3dp + kenop; Host ([interactive]) bisa ketuk / geser. Selama digeser garis
 *   menebal, [onDrag] dipanggil dengan posisi 0..1 (null saat jari diangkat) supaya penunjuk waktu menampilkan posisi
 *   tujuan dan kontrol tidak menghilang sendiri. [onSeek] dipanggil SEKALI saat jari diangkat.
 * - Penonton: hanya tampilan; posisinya selalu mengikuti Host.
 */
@Composable
fun WatchEdgeSeekBar(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    interactive: Boolean,
    showThumb: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onDrag: (Float?) -> Unit = {},
) {
    val known = durationMs > 0L
    val canSeek = interactive && known && showThumb
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val dragging = dragFraction != null
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestOnDrag by rememberUpdatedState(onDrag)

    val played = dragFraction ?: WatchTime.fraction(positionMs, durationMs)
    val buffered = maxOf(WatchTime.fraction(bufferedMs, durationMs), played)

    val accent = VyoraAccent
    val trackColor = Color.White.copy(alpha = 0.28f)
    val bufferColor = Color.White.copy(alpha = 0.5f)
    val trackHeight by animateDpAsState(if (!showThumb) 2.dp else if (dragging) 5.dp else 3.dp, tween(120), label = "edgeTrack")
    val thumbRadius by animateDpAsState(if (dragging) 9.dp else 6.dp, tween(120), label = "edgeThumb")

    Box(
        modifier
            .fillMaxWidth()
            .height(if (showThumb) 28.dp else 4.dp)
            .semantics {
                stateDescription = WatchTime.formatCompact(positionMs) + " dari " + if (known) WatchTime.formatCompact(durationMs) else "--:--"
                progressBarRangeInfo = ProgressBarRangeInfo(played, 0f..1f)
                if (canSeek) {
                    setProgress { target ->
                        latestOnSeek(WatchTime.positionAt(target, durationMs))
                        true
                    }
                }
            }
            .pointerInput(canSeek) {
                if (!canSeek) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    var last = (down.position.x / width).coerceIn(0f, 1f)
                    dragFraction = last
                    latestOnDrag(last)
                    val finished = drag(down.id) { change ->
                        last = (change.position.x / width).coerceIn(0f, 1f)
                        dragFraction = last
                        latestOnDrag(last)
                        change.consume()
                    }
                    dragFraction = null
                    latestOnDrag(null)
                    if (finished) latestOnSeek(WatchTime.positionAt(last, durationMs))
                }
            },
    ) {
        Canvas(Modifier.fillMaxWidth().height(if (showThumb) 28.dp else 4.dp)) {
            val w = size.width
            val h = trackHeight.toPx()
            // Menempel di tepi bawah; saat kontrol tampil naik 10dp supaya kenop tidak terpotong.
            val cy = if (showThumb) size.height - 10.dp.toPx() else size.height - h / 2f
            val top = cy - h / 2f
            val corner = CornerRadius(h / 2f, h / 2f)
            drawRoundRect(trackColor, Offset(0f, top), Size(w, h), corner)
            if (known) {
                drawRoundRect(bufferColor, Offset(0f, top), Size(w * buffered, h), corner)
                drawRoundRect(accent, Offset(0f, top), Size((w * played).coerceAtLeast(h), h), corner)
                if (showThumb && interactive) drawCircle(accent, thumbRadius.toPx(), Offset((w * played).coerceIn(0f, w), cy))
            }
        }
    }
}
