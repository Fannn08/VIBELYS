package com.zann.music

import com.zann.music.data.room.watch.WatchKind
import com.zann.music.data.room.watch.WatchSources
import com.zann.music.data.room.watch.WatchState
import com.zann.music.data.room.watch.WatchSync
import com.zann.music.data.room.watch.WatchSync.PlayerSnapshot
import com.zann.music.data.room.watch.WatchSync.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchSyncTest {
    private val yt = WatchState(seq = 3, kind = WatchKind.YOUTUBE, url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ", title = "", playing = true, posMs = 10_000, receivedAt = 1_000)
    private val key = yt.sourceKey
    private fun snap(pos: Long, playing: Boolean = true, busy: Boolean = false, loaded: String? = key) = PlayerSnapshot(loaded, pos, playing, busy)

    @Test fun expectedPositionAdvancesOnlyWhilePlaying() {
        assertEquals(15_000, yt.expectedPosMs(6_000))
        assertEquals(10_000, yt.copy(playing = false).expectedPosMs(6_000))
    }

    @Test fun noWatchStopsLoadedPlayer() {
        assertEquals(listOf(Step.Stop), WatchSync.reconcile(null, 0, snap(0), 0, 3))
        assertTrue(WatchSync.reconcile(null, 0, snap(0, loaded = null), 0, 3).isEmpty())
    }

    @Test fun emptyOrOtherSourceLoadsAtExpectedPosition() {
        val steps = WatchSync.reconcile(yt, 6_000, snap(0, loaded = null), 0, -1)
        assertEquals(listOf<Step>(Step.Load(yt, 15_000)), steps)
    }

    @Test fun smallDriftIsLeftAlone() {
        assertTrue(WatchSync.reconcile(yt, 6_000, snap(14_000), 0, 3).isEmpty()) // selisih 1000 < 1500
    }

    @Test fun bigDriftSeeksWhenStable() {
        assertEquals(listOf<Step>(Step.SeekTo(15_000)), WatchSync.reconcile(yt, 6_000, snap(12_000), 0, 3))
    }

    @Test fun noDriftSeekWhileBufferingOrInCooldown() {
        assertTrue(WatchSync.reconcile(yt, 6_000, snap(12_000, busy = true), 0, 3).isEmpty())
        assertTrue(WatchSync.reconcile(yt, 6_000, snap(12_000), lastSeekAt = 5_000, lastSeq = 3).isEmpty())
    }

    @Test fun hostCommandSeeksEvenWhileBusy() {
        val steps = WatchSync.reconcile(yt, 6_000, snap(0, busy = true), lastSeekAt = 5_000, lastSeq = 2)
        assertEquals(listOf<Step>(Step.SeekTo(15_000)), steps)
    }

    @Test fun followsPlayAndPause() {
        assertEquals(listOf<Step>(Step.Pause), WatchSync.reconcile(yt.copy(playing = false), 6_000, snap(10_000, playing = true), 0, 3))
        assertEquals(listOf<Step>(Step.Play), WatchSync.reconcile(yt, 6_000, snap(15_000, playing = false), 0, 3))
    }

    @Test fun pausedUsesTightTolerance() {
        val paused = yt.copy(playing = false)
        assertEquals(listOf<Step>(Step.SeekTo(10_000)), WatchSync.reconcile(paused, 6_000, snap(10_600, playing = false), 0, 3))
    }

    @Test fun parsesYoutubeLinks() {
        val id = "dQw4w9WgXcQ"
        val expected = "https://www.youtube.com/watch?v=$id"
        listOf(id, expected, "https://youtu.be/$id?t=5", "https://m.youtube.com/watch?v=$id&list=x", "https://www.youtube.com/shorts/$id")
            .forEach { assertEquals(it, WatchKind.YOUTUBE, WatchSources.parse(it)?.kind) ; assertEquals(expected, WatchSources.parse(it)?.url) }
    }

    @Test fun parsesDirectLinksAndRejectsBadOnes() {
        assertEquals(WatchKind.DIRECT, WatchSources.parse("https://cdn.example.com/a/film.mp4")?.kind)
        assertEquals(WatchKind.DIRECT, WatchSources.parse("https://cdn.example.com/live/index.m3u8")?.kind)
        assertNull(WatchSources.parse("http://cdn.example.com/film.mp4"))
        assertNull(WatchSources.parse("https://cdn.example.com/film.exe"))
        assertNull(WatchSources.parse("https://user:pw@cdn.example.com/film.mp4"))
        assertNull(WatchSources.parse("https://cdn.example.com:8443/film.mp4"))
        assertNull(WatchSources.parse("https://youtube.com/watch?v=short"))
        assertNull(WatchSources.parse(""))
    }
}
