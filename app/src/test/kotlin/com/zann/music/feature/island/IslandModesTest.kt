package com.zann.music.feature.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The mode switch of the Dynamic Island (Tahap 3). Every call passes its own clock, so no Android class is needed. */
class IslandModesTest {
    private val t0 = 10_000L
    private val w = FloatArray(PillMode.count)

    private fun weights(s: PillModeState, now: Long): FloatArray {
        s.sample(now, w)
        return w.copyOf()
    }

    @Test
    fun startsOnTheGivenMode() {
        val s = PillModeState(PillMode.LYRIC, t0)
        assertEquals(PillMode.LYRIC, s.target)
        assertEquals(listOf(0f, 1f, 0f), weights(s, t0 + 500).toList())
        assertEquals(0f, s.hint(t0 + 10), 0f)
    }

    @Test
    fun coverToEqNeverShowsLyricOnTheWay() {
        val s = PillModeState(PillMode.COVER, t0)
        assertTrue(s.select(PillMode.EQ, t0))
        var now = t0
        while (now <= t0 + 900) {
            val a = weights(s, now)
            assertEquals("lyric stays hidden at $now", 0f, a[PillMode.LYRIC.ordinal], 0.0001f)
            assertEquals("weights add up to 1 at $now", 1f, a.sum(), 0.02f)
            now += 16
        }
        assertEquals(listOf(0f, 0f, 1f), weights(s, t0 + 1_500).map { Math.round(it * 100) / 100f })
    }

    @Test
    fun theChangeIsGradualNotACut() {
        val s = PillModeState(PillMode.COVER, t0)
        s.select(PillMode.LYRIC, t0)
        val early = weights(s, t0 + 16)[PillMode.LYRIC.ordinal]
        val mid = weights(s, t0 + 150)[PillMode.LYRIC.ordinal]
        val late = weights(s, t0 + 500)[PillMode.LYRIC.ordinal]
        assertTrue("starts slowly ($early)", early in 0f..0.2f)
        assertTrue("passes the middle ($mid)", mid in 0.3f..0.95f)
        assertTrue("arrives ($late)", late > 0.98f)
    }

    @Test
    fun weightsNeverLeaveZeroToOneEvenWhenSwipedFast() {
        val s = PillModeState(PillMode.COVER, t0)
        s.select(PillMode.LYRIC, t0)
        s.select(PillMode.EQ, t0 + 70)
        s.select(PillMode.COVER, t0 + 140)
        s.select(PillMode.LYRIC, t0 + 200)
        var now = t0
        while (now <= t0 + 1_500) {
            for (v in weights(s, now)) assertTrue("weight $v at $now", v in 0f..1f)
            now += 8
        }
        assertEquals(listOf(0f, 1f, 0f), weights(s, t0 + 2_000).map { Math.round(it * 100) / 100f })
    }

    @Test
    fun selectingTheShownModeDoesNothing() {
        val s = PillModeState(PillMode.COVER, t0)
        assertFalse(s.select(PillMode.COVER, t0 + 5))
        assertEquals(0f, s.hint(t0 + 50), 0f)
        assertFalse(s.running(t0 + 500))
    }

    @Test
    fun directionFollowsTheOrderOrTheGivenSwipe() {
        val s = PillModeState(PillMode.LYRIC, t0)
        s.select(PillMode.EQ, t0)
        assertEquals(1, s.direction)
        s.select(PillMode.COVER, t0 + 1_000)
        assertEquals(-1, s.direction)
        // wrapping around by a forward swipe still slides forward
        val e = PillModeState(PillMode.EQ, t0)
        e.select(PillMode.COVER, t0, dir = 1)
        assertEquals(1, e.direction)
    }

    @Test
    fun neighbourWrapsAndSkipsModesThatAreNotAllowed() {
        val s = PillModeState(PillMode.COVER, t0)
        assertEquals(PillMode.LYRIC, s.neighbour(1))
        assertEquals(PillMode.EQ, s.neighbour(-1))
        assertEquals(PillMode.EQ, s.neighbour(1) { it != PillMode.LYRIC })
        assertEquals(PillMode.EQ, s.neighbour(-1) { it != PillMode.LYRIC })
        assertNull(s.neighbour(1) { false })
    }

    @Test
    fun jumpChangesAtOnceAndQuietly() {
        val s = PillModeState(PillMode.COVER, t0)
        s.jump(PillMode.EQ, t0)
        assertEquals(PillMode.EQ, s.target)
        assertEquals(listOf(0f, 0f, 1f), weights(s, t0).toList())
        assertEquals(0f, s.hint(t0 + 100), 0f)
    }

    @Test
    fun showsKeepsAFadingFaceUntilItIsGone() {
        val s = PillModeState(PillMode.COVER, t0)
        s.select(PillMode.EQ, t0)
        assertTrue(s.shows(PillMode.COVER, t0 + 100))
        assertTrue(s.shows(PillMode.EQ, t0))
        assertFalse(s.shows(PillMode.LYRIC, t0 + 100))
        assertFalse(s.shows(PillMode.COVER, t0 + 2_000))
    }

    @Test
    fun indicatorFadesInHoldsAndFadesOut() {
        val s = PillModeState(PillMode.COVER, t0)
        s.select(PillMode.LYRIC, t0)
        assertEquals(0f, s.hint(t0 - 1), 0f)
        assertTrue(s.hint(t0 + 70) in 0.3f..0.7f)
        assertEquals(1f, s.hint(t0 + 600), 0f)
        val fading = s.hint(t0 + PillModeState.HINT_IN_MS + PillModeState.HINT_HOLD_MS + 100)
        assertTrue("fading ($fading)", fading in 0.2f..0.9f)
        val end = t0 + PillModeState.HINT_IN_MS + PillModeState.HINT_HOLD_MS + PillModeState.HINT_OUT_MS + 1
        assertEquals(0f, s.hint(end), 0f)
        assertFalse(s.running(end + 1_000))
        assertTrue(s.running(t0 + 600))
    }

    @Test
    fun slideGoesTheWayOfTheSwipe() {
        assertEquals(10f, PillModeState.slideOffset(0f, incoming = true, dir = 1, slide = 10f), 0.0001f)
        assertEquals(-10f, PillModeState.slideOffset(0f, incoming = true, dir = -1, slide = 10f), 0.0001f)
        assertEquals(0f, PillModeState.slideOffset(1f, incoming = true, dir = 1, slide = 10f), 0.0001f)
        assertEquals(-5f, PillModeState.slideOffset(0.5f, incoming = false, dir = 1, slide = 10f), 0.0001f)
    }
}
