package com.zann.zlys.playback

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

// yang dipakai sesi media (notifikasi, layar kunci, headset, mobil): jeda, putar, dan lewatinya mendapat fade yang sama dengan tombol di aplikasi
@UnstableApi
class TransportFadingPlayer(
    val exoPlayer: ExoPlayer,
    private val transport: TransportTransitions,
) : ForwardingPlayer(exoPlayer) {

    override fun play() = transport.play()

    override fun pause() = transport.pause()

    override fun setPlayWhenReady(playWhenReady: Boolean) = if (playWhenReady) transport.play() else transport.pause()

    override fun seekToNext() = transport.skipNext()

    override fun seekToNextMediaItem() = transport.skipNext()

    override fun seekToPrevious() = transport.skipPrevious()

    override fun seekToPreviousMediaItem() = transport.skipPrevious()

    override fun seekTo(positionMs: Long) {
        transport.cancel()
        super.seekTo(positionMs)
    }

    // lompat ke lagu atau posisi lain: fade yang sedang jalan dibatalkan dan volume dikembalikan
    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        transport.cancel()
        super.seekTo(mediaItemIndex, positionMs)
    }

    // lagu yang dipilih dari antrean di layar kunci atau mobil memudar masuk seperti yang dipilih di aplikasi
    override fun seekToDefaultPosition(mediaItemIndex: Int) {
        if (mediaItemIndex == exoPlayer.currentMediaItemIndex) {
            transport.cancel()
            super.seekToDefaultPosition(mediaItemIndex)
        } else {
            transport.pickFromQueue { mediaItemIndex }
        }
    }

    override fun stop() {
        transport.cancel()
        super.stop()
    }
}
