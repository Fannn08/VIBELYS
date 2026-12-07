package com.zann.music

import com.zann.music.data.room.RoomApi
import com.zann.music.data.room.watch.WatchCommand
import com.zann.music.data.room.watch.WatchSources
import com.zann.music.data.youtube.YtAvatars
import com.zann.music.data.youtube.YtAvatars.Candidate
import com.zann.music.data.youtube.YtVideo
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tahap 1 (2.1.17): foto profil channel YouTube asli di Beranda YouTube dan Detail Nonton. */
class ChannelAvatarTest {
    private val av68 = "https://yt3.ggpht.com/ytc/AIdro_kAbC=s68-c-k-c0x00ffffff-no-rj"

    private fun video(id: String, channel: String = "Channel", channelId: String? = null, avatar: String? = null) = YtVideo(
        id = id, title = "Judul $id", channel = channel, thumbnail = null, durationSec = 120L, isLive = false,
        channelId = channelId, channelAvatar = avatar,
    )

    // ---- clean / isTrusted ----

    @Test fun cleanAcceptsGoogleAndYouTubeImageHosts() {
        assertEquals(av68, YtAvatars.clean(av68))
        assertEquals("https://lh3.googleusercontent.com/a=s88", YtAvatars.clean("https://lh3.googleusercontent.com/a=s88"))
        assertEquals("https://yt3.googleusercontent.com/a", YtAvatars.clean("  https://yt3.googleusercontent.com/a  "))
        assertEquals("https://i.ytimg.com/vi/x/a.jpg", YtAvatars.clean("https://i.ytimg.com/vi/x/a.jpg"))
    }

    @Test fun cleanUpgradesProtocolRelativeAndHttp() {
        assertEquals("https://yt3.ggpht.com/a=s68", YtAvatars.clean("//yt3.ggpht.com/a=s68"))
        assertEquals("https://yt3.ggpht.com/a", YtAvatars.clean("http://yt3.ggpht.com/a"))
    }

    @Test fun cleanRejectsUntrustedOrMalformedAddresses() {
        val bad = listOf(
            null, "", "   ",
            "https://evil.example.com/pixel.png",
            "https://ggpht.com.evil.com/a",
            "https://evilggpht.com/a",
            "https://yt3.ggpht.com@evil.com/a",
            "https://user:pw@yt3.ggpht.com/a",
            "https://yt3.ggpht.com:8443/a",
            "ftp://yt3.ggpht.com/a",
            "javascript:alert(1)",
            "https://yt3.ggpht.com/a b",
            "https://yt3.ggpht.com/a\nb",
            "https://yt3.ggpht.com/" + "a".repeat(YtAvatars.MAX_URL),
            "yt3.ggpht.com/a",
        )
        for (b in bad) {
            assertNull("harus ditolak: $b", YtAvatars.clean(b))
            assertFalse(YtAvatars.isTrusted(b))
        }
        assertTrue(YtAvatars.isTrusted(av68))
    }

    // ---- pick / sharpen ----

    @Test fun pickPrefersSmallestAtLeastTargetSize() {
        val picked = YtAvatars.pick(
            listOf(
                Candidate("https://yt3.ggpht.com/a=s48", 48, 48),
                Candidate("https://yt3.ggpht.com/a=s176", 176, 176),
                Candidate("https://yt3.ggpht.com/a=s100", 100, 100),
            ),
        )
        assertEquals("https://yt3.ggpht.com/a=s176", picked) // 100 px dipilih, lalu ditajamkan menjadi 176
    }

    @Test fun pickFallsBackToLargestWhenAllAreSmaller() {
        val picked = YtAvatars.pick(
            listOf(
                Candidate("https://yt3.ggpht.com/x/small.jpg", 32, 32),
                Candidate("https://yt3.ggpht.com/x/medium.jpg", 64, 64),
            ),
        )
        assertEquals("https://yt3.ggpht.com/x/medium.jpg", picked)
    }

    @Test fun pickWithoutSizesTakesLastAndIgnoresUntrusted() {
        assertEquals(
            "https://yt3.ggpht.com/b",
            YtAvatars.pick(listOf(Candidate("https://yt3.ggpht.com/a"), Candidate("https://yt3.ggpht.com/b"), Candidate("https://evil.example.com/c"))),
        )
        assertNull(YtAvatars.pick(emptyList()))
        assertNull(YtAvatars.pick(listOf(Candidate("https://evil.example.com/c", 200, 200), Candidate(""))))
    }

    @Test fun sharpenOnlyRaisesTheSizeParameter() {
        assertEquals("https://yt3.ggpht.com/ytc/AIdro_kAbC=s176-c-k-c0x00ffffff-no-rj", YtAvatars.sharpen(av68))
        assertEquals("https://yt3.ggpht.com/a=s176-c-k", YtAvatars.sharpen("https://yt3.ggpht.com/a=s176-c-k"))
        assertEquals("https://yt3.ggpht.com/a=s400-c-k", YtAvatars.sharpen("https://yt3.ggpht.com/a=s400-c-k"))
        assertEquals("https://yt3.ggpht.com/a=s176", YtAvatars.sharpen("https://yt3.ggpht.com/a=s88"))
        assertEquals("https://yt3.ggpht.com/plain.jpg", YtAvatars.sharpen("https://yt3.ggpht.com/plain.jpg"))
    }

    // ---- Memory (pinjam avatar channel yang sama) ----

    @Test fun memoryLendsAvatarToSameChannelWithinAndAcrossPages() {
        val mem = YtAvatars.Memory()
        val page1 = mem.fill(listOf(video("a", "Tulus", "UC1", avatar = av68), video("b", "Tulus", "UC1"), video("c", "Lain", "UC2")))
        assertEquals(av68, page1[0].channelAvatar)
        assertEquals(av68, page1[1].channelAvatar) // dipinjam dari video "a"
        assertNull(page1[2].channelAvatar) // channel lain tidak ikut
        // halaman berikutnya: channel yang sama tanpa avatar tetap dapat
        val page2 = mem.fill(listOf(video("d", "Tulus", "UC1")))
        assertEquals(av68, page2[0].channelAvatar)
    }

    @Test fun memoryUsesNameOnlyWhenThereIsNoChannelIdAndNeverOverwrites() {
        val mem = YtAvatars.Memory()
        val other = "https://yt3.ggpht.com/other=s176"
        val out = mem.fill(listOf(video("a", "Tulus", null, avatar = av68), video("b", " tulus ", null), video("c", "Tulus", "UC9", avatar = other)))
        assertEquals(av68, out[1].channelAvatar)
        assertEquals(other, out[2].channelAvatar) // avatar sendiri tidak ditimpa
        assertNull(mem.fill(listOf(video("x", "", null)))[0].channelAvatar) // tanpa id dan tanpa nama: tidak ada kunci
    }

    @Test fun memoryIsBoundedAndDoesNotCrash() {
        val mem = YtAvatars.Memory(max = 3)
        for (i in 0 until 10) mem.fill(listOf(video("v$i", "Ch$i", "UC$i", avatar = "https://yt3.ggpht.com/$i")))
        assertNull(mem.fill(listOf(video("old", "Ch0", "UC0")))[0].channelAvatar) // yang paling lama sudah terbuang
        assertEquals("https://yt3.ggpht.com/9", mem.fill(listOf(video("new", "Ch9", "UC9")))[0].channelAvatar)
    }

    @Test fun videoWithoutAvatarDefaultsToNull() {
        assertNull(YtVideo(id = "x", title = "t", channel = "c", thumbnail = null, durationSec = 1, isLive = false).channelAvatar)
    }

    // ---- RoomApi: kirim / baca channel_avatar ----

    @Test fun parseWatchReadsChannelAvatar() {
        val o = JSONObject(
            """{"seq":4,"kind":"youtube","url":"https://www.youtube.com/watch?v=dQw4w9WgXcQ","title":"J","channel":"Nama","channel_avatar":"$av68","playing":true,"pos_ms":5000}""",
        )
        assertEquals(av68, RoomApi.parseWatch(o, 1_000L)!!.channelAvatar)
    }

    @Test fun parseWatchDropsUntrustedAvatarFromServer() {
        val o = JSONObject(
            """{"seq":4,"kind":"youtube","url":"https://www.youtube.com/watch?v=dQw4w9WgXcQ","title":"J","channel":"Nama","channel_avatar":"https://evil.example.com/pixel.png","playing":true,"pos_ms":5000}""",
        )
        val w = RoomApi.parseWatch(o, 1_000L)!!
        assertEquals("", w.channelAvatar)
        assertEquals("Nama", w.channel) // channel tetap terbaca
    }

    @Test fun parseWatchWithoutAvatarFromOldServerIsBlank() {
        val o = JSONObject("""{"seq":1,"kind":"youtube","url":"https://www.youtube.com/watch?v=dQw4w9WgXcQ","title":"T","channel":"C","playing":false,"pos_ms":0}""")
        assertEquals("", RoomApi.parseWatch(o, 0L)!!.channelAvatar)
    }

    @Test fun loadCommandAndParsedSourceDefaultToNoAvatar() {
        assertEquals("", WatchSources.parse("dQw4w9WgXcQ")!!.suggestedChannelAvatar)
        val load = WatchCommand.Load(com.zann.music.data.room.watch.WatchKind.YOUTUBE, "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertEquals("", load.channelAvatar)
    }
}
