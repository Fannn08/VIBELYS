package com.zann.music.feature.island

import android.os.SystemClock

/**
 * The three faces of the pill (Tahap 3). The order is the order of swiping: COVER -> LYRIC -> EQ -> COVER.
 * The name of each value is stored in settings ("island_view_mode"), so never rename one.
 */
enum class PillMode {
    /** The cover of the playing song, with its title. */
    COVER,

    /** The sung lyric line (the title while there is no line). */
    LYRIC,

    /** The equaliser animation. */
    EQ,
    ;

    companion object {
        val count: Int get() = entries.size
    }
}

/**
 * The state of the mode switch: one spring weight per mode (1 = fully shown), so any mode can fade straight into
 * any other (COVER -> EQ never flashes LYRIC on the way). It is solved in closed form from the clock it is given,
 * so a frame that comes late still lands on the right picture and nothing here depends on how many frames ran.
 *
 * Playback is never touched: the weights only decide what the renderer draws; the play state, the position and the
 * lyric line keep coming from the player exactly as before, so the pill stays in step with the music in every mode.
 */
class PillModeState(initial: PillMode = PillMode.COVER, now: Long = SystemClock.uptimeMillis()) {
    private val springs = Array(PillMode.count) { Spring.mode() }

    /** The mode being shown (or fading in). */
    var target: PillMode = initial
        private set

    /** +1 when the last change went forward (the new face slides in from the right), -1 backward. */
    var direction: Int = 1
        private set

    private var hintStart = NEVER

    init {
        for (i in springs.indices) springs[i].snap(if (i == initial.ordinal) 1f else 0f, now)
    }

    /**
     * Shows [mode], fading the old face out and the new one in. [dir] is the swipe direction (+1 forward, -1
     * backward); 0 picks it from the order of the modes. Returns false (and does nothing) when it is already shown.
     */
    fun select(mode: PillMode, now: Long = SystemClock.uptimeMillis(), dir: Int = 0): Boolean {
        if (mode == target) return false
        direction = if (dir != 0) (if (dir > 0) 1 else -1) else if (mode.ordinal > target.ordinal) 1 else -1
        target = mode
        for (i in springs.indices) springs[i].animateTo(if (i == mode.ordinal) 1f else 0f, now)
        hintStart = now
        return true
    }

    /** Shows [mode] at once, without a transition and without the indicator (a setting changed, or the first frame). */
    fun jump(mode: PillMode, now: Long = SystemClock.uptimeMillis()) {
        target = mode
        for (i in springs.indices) springs[i].snap(if (i == mode.ordinal) 1f else 0f, now)
    }

    /**
     * The mode [dir] steps away from the shown one that [available] allows, wrapping around; null when no other
     * mode is allowed.
     */
    fun neighbour(dir: Int, available: (PillMode) -> Boolean = { true }): PillMode? {
        val n = PillMode.count
        val step = if (dir >= 0) 1 else n - 1
        var i = target.ordinal
        repeat(n - 1) {
            i = (i + step) % n
            val m = PillMode.entries[i]
            if (available(m)) return m
        }
        return null
    }

    /** Writes the weight of every mode (0..1) into [out], which holds [PillMode.count] values. */
    fun sample(now: Long, out: FloatArray) {
        for (i in springs.indices) out[i] = springs[i].value(now).coerceIn(0f, 1f)
    }

    /** True while [mode] is the shown one or still visible while fading, so it must keep being drawn and timed. */
    fun shows(mode: PillMode, now: Long = SystemClock.uptimeMillis()): Boolean = mode == target || springs[mode.ordinal].value(now) > VISIBLE

    /** True while anything about the switch still moves: a spring, or the small indicator that follows a change. */
    fun running(now: Long = SystemClock.uptimeMillis()): Boolean = springs.any { it.running(now) } || hint(now) > 0f

    /**
     * How visible the three little dots are (0..1): they fade in over [HINT_IN_MS] after a change, stay for
     * [HINT_HOLD_MS] and fade out over [HINT_OUT_MS].
     */
    fun hint(now: Long = SystemClock.uptimeMillis()): Float {
        if (hintStart == NEVER) return 0f
        val t = now - hintStart
        if (t < 0) return 0f
        if (t < HINT_IN_MS) return t / HINT_IN_MS.toFloat()
        val out = t - HINT_IN_MS - HINT_HOLD_MS
        if (out <= 0) return 1f
        return (1f - out / HINT_OUT_MS.toFloat()).coerceAtLeast(0f)
    }

    companion object {
        private const val NEVER = Long.MIN_VALUE
        const val HINT_IN_MS = 140L
        const val HINT_HOLD_MS = 1_300L
        const val HINT_OUT_MS = 350L

        /** A face weighing less than this is not drawn at all. */
        const val VISIBLE = 0.01f

        /**
         * How far a face is shifted sideways while it slides (in the unit of [slide]). The face coming in starts on
         * the side the swipe goes to and settles at 0; the face going out leaves the other way.
         */
        fun slideOffset(weight: Float, incoming: Boolean, dir: Int, slide: Float): Float =
            (if (incoming) dir else -dir) * (1f - weight.coerceIn(0f, 1f)) * slide
    }
}
