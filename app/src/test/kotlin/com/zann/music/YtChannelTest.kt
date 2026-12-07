package com.zann.music

import com.zann.music.data.youtube.UploaderInfo
import com.zann.music.data.youtube.YtChannelFormat
import com.zann.music.data.youtube.YtChannelRef
import com.zann.music.data.youtube.YtChannelRefs
import com.zann.music.data.youtube.YtChannelSearch
import com.zann.music.data.youtube.YtFormat
import com.zann.music.data.youtube.YtVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tahap 2 (2.1.17): channel bisa diketuk + halaman video khusus channel (bagian murni, tanpa Android / jaringan). */
class YtChannelTest {
    private val goodId = "UCabcdefghijklmnopqrstuv" // "UC" + 22 karakter

    private fun video(
        id: String,
        title: String = "Judul $id",
        channel: String = "Tulus",
        channelId: String? = null,
        avatar: String? = null,
        live: Boolean = false,
        views: Long = -1L,
        uploaded: String? = null,
    ) = YtVideo(
        id = id, title = title, channel = channel, thumbnail = null, durationSec = if (live) 0L else 120L, isLive = live,
        viewCount = views, uploadedText = uploaded, channelId = channelId, channelAvatar = avatar,
    )

    // ---- YtChannelRefs ----

    @Test fun channelIdMustBeUcPlus22Chars() {
        assertTrue(YtChannelRefs.isValidId(goodId))
        assertTrue(YtChannelRefs.isValidId("UC_-AZaz09_-AZaz09_-AZaz"))
        assertFalse(YtChannelRefs.isValidId(null))
        assertFalse(YtChannelRefs.isValidId(""))
        assertFalse(YtChannelRefs.isValidId("UCshort"))
        assertFalse(YtChannelRefs.isValidId(goodId + "x"))
        assertFalse(YtChannelRefs.isValidId("XXabcdefghijklmnopqrstuv"))
        assertFalse(YtChannelRefs.isValidId("UCabcdefghijklmnopqrstu/"))
        assertFalse(YtChannelRefs.isValidId("UCabcdefghijklmnopqrstu\n"))
    }

    @Test fun channelUrlOnlyForValidIds() {
        assertEquals("https://www.youtube.com/channel/$goodId", YtChannelRefs.url(goodId))
        assertNull(YtChannelRefs.url("@tulus"))
        assertNull(YtChannelRefs.url("UCshort"))
        assertNull(YtChannelRefs.url(null))
    }

    // ---- YtChannelRef ----

    @Test fun refFromVideoCarriesChannelNameAvatarAndVideoId() {
        val v = video("vid00000001", channel = "Tulus", channelId = goodId, avatar = "https://yt3.ggpht.com/a=s176")
        val ref = YtChannelRef.of(v)
        assertEquals(goodId, ref.id)
        assertEquals("Tulus", ref.name)
        assertEquals("https://yt3.ggpht.com/a=s176", ref.avatar)
        assertEquals("vid00000001", ref.videoId)
        assertEquals(goodId, ref.validId)
    }

    @Test fun refKeyUsesIdWhenValidElseVideoId() {
        assertEquals("id:$goodId", YtChannelRef(id = goodId, videoId = "vid00000001").key)
        assertEquals("video:vid00000001", YtChannelRef(id = null, videoId = "vid00000001").key)
        // Id yang tidak sah diperlakukan seperti tidak ada.
        val bad = YtChannelRef(id = "@tulus", videoId = "vid00000001")
        assertNull(bad.validId)
        assertEquals("video:vid00000001", bad.key)
    }

    @Test fun refsOfTwoDifferentChannelsHaveDifferentKeys() {
        val a = YtChannelRef(id = goodId)
        val b = YtChannelRef(id = "UCzyxwvutsrqponmlkjihgfe")
        assertTrue(a.key != b.key)
        assertEquals(a.key, YtChannelRef(id = goodId, name = "lain").key)
    }

    // ---- YtChannelFormat ----

    @Test fun subscriberCountIsShortenedInIndonesian() {
        assertNull(YtChannelFormat.subscribers(-1))
        assertEquals("0 subscriber", YtChannelFormat.subscribers(0))
        assertEquals("950 subscriber", YtChannelFormat.subscribers(950))
        assertEquals("1,5 rb subscriber", YtChannelFormat.subscribers(1_500))
        assertEquals("12 rb subscriber", YtChannelFormat.subscribers(12_000))
        assertEquals("2 jt subscriber", YtChannelFormat.subscribers(2_000_000))
        assertEquals("1,3 jt subscriber", YtChannelFormat.subscribers(1_250_000))
        assertEquals("3 M subscriber", YtChannelFormat.subscribers(3_000_000_000L))
    }

    // ---- YtChannelSearch ----

    @Test fun normalizeLowercasesStripsAccentsAndCollapsesSpaces() {
        assertEquals("pembuka lagu", YtChannelSearch.normalize("  P\u00EBmbuka   LAGU  "))
        assertEquals("cafe", YtChannelSearch.normalize("Caf\u00E9"))
        assertEquals("", YtChannelSearch.normalize("   "))
    }

    @Test fun blankQueryIsNotActiveAndKeepsEverything() {
        val list = listOf(video("a"), video("b"))
        assertFalse(YtChannelSearch.isActive(""))
        assertFalse(YtChannelSearch.isActive("   "))
        assertTrue(YtChannelSearch.isActive("a"))
        assertEquals(list, YtChannelSearch.filter(list, ""))
        assertEquals(list, YtChannelSearch.filter(list, "  "))
    }

    @Test fun searchIgnoresCaseAndAccents() {
        assertTrue(YtChannelSearch.matches("Pamit (Official Video)", "pamit"))
        assertTrue(YtChannelSearch.matches("pamit", "PAMIT"))
        assertTrue(YtChannelSearch.matches("Caf\u00E9 Sore", "cafe"))
        assertFalse(YtChannelSearch.matches("Monokrom", "pamit"))
    }

    @Test fun searchNeedsEveryWordInAnyOrder() {
        assertTrue(YtChannelSearch.matches("Tulus - Hati-Hati di Jalan", "jalan hati"))
        assertTrue(YtChannelSearch.matches("Tulus - Hati-Hati di Jalan", "  hati   tulus "))
        assertFalse(YtChannelSearch.matches("Tulus - Hati-Hati di Jalan", "hati monokrom"))
    }

    @Test fun filterKeepsOrderAndOnlyMatches() {
        val list = listOf(
            video("a", title = "Lagu Baru"),
            video("b", title = "Podcast Santai"),
            video("c", title = "Lagu Lama Remix"),
        )
        assertEquals(listOf("a", "c"), YtChannelSearch.filter(list, "lagu").map { it.id })
        assertEquals(listOf("c"), YtChannelSearch.filter(list, "lagu remix").map { it.id })
        assertTrue(YtChannelSearch.filter(list, "tidak ada").isEmpty())
    }

    // ---- YtFormat.stats / meta ----

    @Test fun statsIsMetaWithoutTheChannelName() {
        val v = video("a", channel = "Tulus", views = 1_250_000, uploaded = "2 minggu lalu")
        assertEquals("1,3 jt x ditonton \u2022 2 minggu lalu", YtFormat.stats(v))
        assertEquals("Tulus \u2022 1,3 jt x ditonton \u2022 2 minggu lalu", YtFormat.meta(v))
        assertEquals("", YtFormat.stats(video("b")))
        assertEquals("Tulus", YtFormat.meta(video("b")))
    }

    @Test fun liveStatsUseWatchingCountAndSkipDate() {
        val v = video("a", channel = "Radio", live = true, views = 5_000, uploaded = "kemarin")
        assertEquals("5 rb menonton", YtFormat.stats(v))
        assertEquals("Radio \u2022 5 rb menonton", YtFormat.meta(v))
    }

    // ---- UploaderInfo ----

    @Test fun uploaderInfoChannelIdDefaultsToNullSoOldCallersStillWork() {
        val old = UploaderInfo("Tulus", "https://yt3.ggpht.com/a")
        assertNull(old.channelId)
        assertEquals(goodId, UploaderInfo("Tulus", null, goodId).channelId)
    }
}
