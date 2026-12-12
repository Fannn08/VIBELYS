package com.zann.music.data.room.watch

import kotlin.math.abs

/**
 * Logika sinkron penonton, murni (tanpa Android) supaya mudah dites.
 * Sumber kebenaran = status server; penonton menyamakan pemutarnya ke situ setiap polling.
 */
object WatchSync {
    /** Selisih yang dibiarkan saat video berjalan. Lebih dari ini = lompat ke posisi yang seharusnya. */
    const val TOLERANCE_MS = 1_500L

    /** Saat dijeda tidak ada drift, jadi toleransinya ketat. */
    const val PAUSED_TOLERANCE_MS = 400L

    /** Jeda minimal antar lompatan otomatis, supaya tidak "loncat-loncat" saat jaringan lambat. */
    const val SEEK_COOLDOWN_MS = 4_000L

    /** Seberapa sering Host mengirim posisi aslinya. */
    const val HOST_SYNC_MS = 5_000L

    /** Setelah Host mengirim perintah, hasil polling lama diabaikan selama ini. */
    const val HOST_QUIET_MS = 4_000L

    sealed interface Step {
        object Stop : Step
        data class Load(val state: WatchState, val startMs: Long) : Step
        object Play : Step
        object Pause : Step
        data class SeekTo(val ms: Long) : Step
    }

    /** Keadaan pemutar lokal. [playing] = niat memutar (playWhenReady), bukan "sedang bersuara". */
    data class PlayerSnapshot(
        val loadedKey: String?,
        val positionMs: Long,
        val playing: Boolean,
        /** Sedang mengambil stream atau buffering: posisi belum bisa dipercaya. */
        val busy: Boolean,
    )

    fun reconcile(
        watch: WatchState?,
        now: Long,
        player: PlayerSnapshot,
        lastSeekAt: Long,
        lastSeq: Long,
    ): List<Step> {
        if (watch == null) return if (player.loadedKey != null) listOf(Step.Stop) else emptyList()
        val expected = watch.expectedPosMs(now)
        if (player.loadedKey != watch.sourceKey) return listOf(Step.Load(watch, expected))

        val steps = mutableListOf<Step>()
        if (watch.playing != player.playing) steps += if (watch.playing) Step.Play else Step.Pause

        val commandChanged = watch.seq != lastSeq
        val tolerance = if (watch.playing) TOLERANCE_MS else PAUSED_TOLERANCE_MS
        val drifted = abs(expected - player.positionMs) > tolerance
        val driftAllowed = !player.busy && now - lastSeekAt >= SEEK_COOLDOWN_MS
        // Perintah Host (seek/play/pause) selalu dituruti; drift hanya dikoreksi saat pemutar stabil.
        if (drifted && (commandChanged || driftAllowed)) steps += Step.SeekTo(expected.coerceAtLeast(0L))
        return steps
    }
}
