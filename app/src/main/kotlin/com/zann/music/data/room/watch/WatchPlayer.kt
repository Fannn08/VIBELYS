package com.zann.music.data.room.watch

import android.view.SurfaceView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class WatchPlayerError { RESOLVE_FAILED, PLAYBACK_FAILED }

data class WatchPlayerStatus(
    /** [WatchState.sourceKey] yang sedang dimuat / diputar; null = pemutar kosong. */
    val loadedKey: String? = null,
    /** Sedang mengambil alamat stream (YouTube). */
    val loading: Boolean = false,
    val buffering: Boolean = false,
    /** Niat memutar (playWhenReady). */
    val playWhenReady: Boolean = false,
    val ended: Boolean = false,
    /** 0 = belum diketahui, atau siaran langsung. */
    val durationMs: Long = 0L,
    /** Siaran langsung (HLS live): tidak punya durasi tetap, jadi tidak ada seekbar. */
    val isLive: Boolean = false,
    val error: WatchPlayerError? = null,
    /** Pilihan kualitas perangkat ini (tidak disinkronkan ke room). */
    val quality: WatchQuality = WatchQuality.AUTO,
    /** Trek video yang tersedia di sumber ini (kosong = belum diketahui / hanya satu kualitas tanpa trek). */
    val rungs: List<VideoRung> = emptyList(),
    /** Tinggi video yang sedang tampil (0 = belum diketahui). Berguna untuk label "Auto · 720p". */
    val videoHeight: Int = 0,
) {
    val busy: Boolean get() = loading || buffering
}

/** Pemutar nobar. Semua fungsi dipanggil dari thread utama. Implementasi nyata: [ExoWatchPlayer]. */
interface WatchPlayer {
    val status: StateFlow<WatchPlayerStatus>

    fun load(key: String, kind: WatchKind, url: String, startMs: Long, playWhenReady: Boolean)
    fun play()
    fun pause()
    fun seekTo(ms: Long)
    fun positionMs(): Long

    /** Sampai posisi mana video sudah terunduh (untuk garis penyangga di seekbar). 0 = tidak diketahui. */
    fun bufferedMs(): Long = 0L

    /** Ubah kualitas video (hanya di perangkat ini). Pilihan diingat untuk video berikutnya. */
    fun setQuality(quality: WatchQuality) = Unit

    fun stop()
    fun release()

    fun attachVideo(view: SurfaceView)
    fun detachVideo(view: SurfaceView)
}

/** Pemutar kosong untuk tes / pratinjau. */
class NoopWatchPlayer : WatchPlayer {
    override val status: StateFlow<WatchPlayerStatus> = MutableStateFlow(WatchPlayerStatus())
    override fun load(key: String, kind: WatchKind, url: String, startMs: Long, playWhenReady: Boolean) = Unit
    override fun play() = Unit
    override fun pause() = Unit
    override fun seekTo(ms: Long) = Unit
    override fun positionMs(): Long = 0L
    override fun stop() = Unit
    override fun release() = Unit
    override fun attachVideo(view: SurfaceView) = Unit
    override fun detachVideo(view: SurfaceView) = Unit
}
