package com.zann.music

import com.zann.music.data.youtube.YtCategories
import com.zann.music.data.youtube.YtFormat
import com.zann.music.data.youtube.YtVideo
import com.zann.music.data.youtube.YtVideoFeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YtVideoFeedTest {
    private fun video(
        id: String,
        live: Boolean = false,
        channel: String = "Channel",
        views: Long = -1L,
        uploaded: String? = null,
    ) = YtVideo(
        id = id, title = "Judul $id", channel = channel, thumbnail = null,
        durationSec = if (live) 0L else 120L, isLive = live, viewCount = views, uploadedText = uploaded,
    )

    @Test fun durationFormatsMinutesAndHours() {
        assertEquals("0:00", YtFormat.duration(0))
        assertEquals("1:23", YtFormat.duration(83))
        assertEquals("10:05", YtFormat.duration(605))
        assertEquals("1:02:05", YtFormat.duration(3725))
        assertEquals("0:00", YtFormat.duration(-5))
    }

    @Test fun viewsAreShortenedInIndonesian() {
        assertNull(YtFormat.views(-1))
        assertEquals("950 x ditonton", YtFormat.views(950))
        assertEquals("1,5 rb x ditonton", YtFormat.views(1_500))
        assertEquals("2 jt x ditonton", YtFormat.views(2_000_000))
        assertEquals("1,3 jt x ditonton", YtFormat.views(1_250_000))
        assertEquals("3 M x ditonton", YtFormat.views(3_000_000_000L))
    }

    @Test fun metaJoinsChannelViewsAndDateAndSkipsBlanks() {
        assertEquals(
            "Tulus \u2022 1,3 jt x ditonton \u2022 2 minggu lalu",
            YtFormat.meta(video("a", channel = "Tulus", views = 1_250_000, uploaded = "2 minggu lalu")),
        )
        assertEquals("Tulus", YtFormat.meta(video("b", channel = "Tulus")))
        assertEquals("", YtFormat.meta(video("c", channel = "")))
    }

    @Test fun liveMetaShowsWatchersNotUploadDate() {
        assertEquals(
            "Radio \u2022 5 rb menonton",
            YtFormat.meta(video("d", live = true, channel = "Radio", views = 5_000, uploaded = "kemarin")),
        )
    }

    @Test fun initialIsFirstLetterOrDigitUppercased() {
        assertEquals("T", YtFormat.initial("  tulus"))
        assertEquals("7", YtFormat.initial("7 Hari"))
        assertEquals("?", YtFormat.initial(""))
        assertEquals("?", YtFormat.initial("***"))
    }

    @Test fun mergeAlternatesListsAndDropsDuplicates() {
        val a = listOf(video("a1"), video("a2"), video("dup"))
        val b = listOf(video("b1"), video("dup"), video("b3"), video("b4"))
        val ids = YtVideoFeed.mergeFeeds(listOf(a, b), liveOnly = false).map { it.id }
        assertEquals(listOf("a1", "b1", "a2", "dup", "b3", "b4"), ids)
    }

    @Test fun mergeKeepsOnlyLiveWhenAsked() {
        val a = listOf(video("a1"), video("a2", live = true))
        val b = listOf(video("b1", live = true), video("b2"))
        assertEquals(listOf("b1", "a2"), YtVideoFeed.mergeFeeds(listOf(a, b), liveOnly = true).map { it.id })
    }

    @Test fun mergeOfNothingIsEmpty() {
        assertTrue(YtVideoFeed.mergeFeeds(emptyList(), liveOnly = false).isEmpty())
    }

    @Test fun categoriesStartWithHomeAndHaveUniqueIds() {
        val all = YtCategories.ALL_LIST
        assertEquals(YtCategories.ALL, all.first())
        assertTrue(YtCategories.ALL.queries.isEmpty())
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.drop(1).all { it.queries.isNotEmpty() })
        assertTrue(all.first { it.id == "live" }.liveOnly)
        assertTrue(YtVideoFeed.HOME_QUERIES.isNotEmpty())
    }

    @Test fun watchUrlIsTheCanonicalYouTubeLink() {
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", video("dQw4w9WgXcQ").watchUrl)
    }
}
