package com.zann.music.playback.service

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Crossfade dari VIBELYS src-final (menggantikan Crossfader "ekor" yang lama).
 *
 * Cara kerja: sekitar [durationMs] sebelum lagu habis, lagu berikutnya dimulai di pemutar kedua
 * (lewat [Host.createIncoming]), pemutar itu langsung diserahkan ke sesi ([Host.promote]), lalu dua
 * rampa volume daya-sama berjalan tiap frame. Waktu rampa diukur dari posisi lagu baru yang sungguh
 * terdengar, bukan jam dinding, supaya lagu baru tidak masuk di tengah rampa saat audio masih mengisi
 * buffer. Jeda/lanjut menahan kedua lagu bersama; setelah selesai pemutar lama dilepas.
 */
@UnstableApi
class Crossfader(
    private val scope: CoroutineScope,
    private val host: Host,
) {
    interface Host {
        val currentPlayer: ExoPlayer
        fun createIncoming(index: Int, positionMs: Long, parameters: PlaybackParameters): ExoPlayer
        fun promote(incoming: ExoPlayer, outgoing: ExoPlayer)
        fun release(outgoing: ExoPlayer)
        /** volume yang seharusnya dimiliki lagu yang sedang masuk (sleep timer dll.) */
        fun targetVolume(): Float
        /** album tanpa jeda: dua lagu satu album mengalir sendiri, tidak di-crossfade */
        fun isGaplessNext(player: Player): Boolean
    }

    private var job: Job? = null
    private var armedFor: String? = null

    @Volatile var isActive: Boolean = false
        private set

    /** dipanggil dari ticker; memulai crossfade saat sisa lagu tinggal [seconds] */
    fun tick(enabled: Boolean, seconds: Float, gaplessAlbums: Boolean) {
        if (!enabled || isActive) return
        val player = host.currentPlayer
        if (player.repeatMode == Player.REPEAT_MODE_ONE || !player.hasNextMediaItem()) return
        if (!player.isPlaying || player.playbackState != Player.STATE_READY) return
        val duration = player.duration
        if (duration == C.TIME_UNSET || duration <= 0L) return
        val windowMs = (seconds * 1000f).toLong().coerceIn(1000L, 30_000L)
        // lagu yang lebih pendek dari jendela fade tidak punya tempat untuk crossfade
        if (duration <= windowMs * 2) return
        val remaining = duration - player.currentPosition
        // di luar jendela: lagu bisa dicari ulang ke belakang, jadi pemicu dipersenjatai lagi
        if (remaining > windowMs) armedFor = null
        if (remaining > windowMs || remaining <= 0L) return
        val id = player.currentMediaItem?.mediaId ?: return
        if (armedFor == id) return
        if (gaplessAlbums && host.isGaplessNext(player)) {
            armedFor = id
            return
        }
        armedFor = id
        start(windowMs)
    }

    private fun start(durationMs: Long) {
        val outgoing = host.currentPlayer
        val target = outgoing.nextMediaItemIndex
        if (target == C.INDEX_UNSET) return
        isActive = true
        val incoming = try {
            host.createIncoming(target, 0L, outgoing.playbackParameters)
        } catch (e: Exception) {
            isActive = false
            return
        }
        incoming.volume = 0f
        incoming.prepare()
        incoming.playWhenReady = true
        // pemutar baru langsung milik sesi; lagu lama memudar di pemutar sendiri
        host.promote(incoming, outgoing)
        incoming.volume = 0f
        job?.cancel()
        job = scope.launch {
            try {
                ramp(incoming, outgoing, durationMs)
            } finally {
                runCatching {
                    outgoing.volume = 0f
                    incoming.volume = host.targetVolume()
                }
                runCatching { host.release(outgoing) }
                this@Crossfader.isActive = false
            }
        }
    }

    private suspend fun ramp(incoming: ExoPlayer, outgoing: ExoPlayer, durationMs: Long) {
        val startVolume = runCatching { outgoing.volume.takeIf { it > 0f } ?: 1f }.getOrDefault(1f)
        // lagu lama jalan terus sampai lagu baru benar-benar terdengar; yang tak pernah mulai hanya diberi waktu terbatas
        withTimeoutOrNull(START_WAIT_MS) {
            while (currentCoroutineContext().isActive && !incoming.isPlaying) delay(FRAME_MS)
            true
        } ?: return
        var heardMs = 0L
        var lastClock = SystemClock.elapsedRealtime()
        var lastPosition = incoming.currentPosition
        while (currentCoroutineContext().isActive && heardMs < durationMs) {
            delay(FRAME_MS)
            val now = SystemClock.elapsedRealtime()
            val position = incoming.currentPosition
            val wallMs = now - lastClock
            val movedMs = position - lastPosition
            val speed = incoming.playbackParameters.speed.takeIf { it > 0f } ?: 1f
            heardMs += when {
                movedMs in 0..(wallMs * 4 + 250) -> (movedMs / speed).toLong()
                incoming.isPlaying -> wallMs
                else -> 0L
            }
            lastClock = now
            lastPosition = position
            val progress = (heardMs.toFloat() / durationMs).coerceIn(0f, 1f)
            val angle = progress * PI / 2.0
            try {
                incoming.volume = host.targetVolume() * sin(angle).toFloat()
                outgoing.volume = startVolume * cos(angle).toFloat()
            } catch (e: Exception) {
                break
            }
        }
    }

    /** menghentikan crossfade yang sedang jalan; pemutar lama dilepas oleh blok finally */
    fun cancel() {
        job?.cancel()
    }

    fun release() {
        cancel()
        job = null
    }

    private companion object {
        const val FRAME_MS = 16L
        const val START_WAIT_MS = 12_000L
    }
}
