package com.zann.music

import com.zann.music.data.room.watch.WebStreamSniffer
import com.zann.music.data.room.watch.WebStreamSniffer.Hint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bagian murni (tanpa WebView) dari Universal Web Stream Sniffer: tebakan jenis permintaan, pemblokir iklan, Content-Type. */
class WebStreamSnifferTest {
    private val none = emptyMap<String, String>()
    private val range = mapOf("Range" to "bytes=0-")

    @Test fun recognizesStreamExtensions() {
        assertEquals(Hint.HLS, WebStreamSniffer.hintOf("https://cdn.example.com/hls/index.m3u8?token=1", none))
        assertEquals(Hint.HLS, WebStreamSniffer.hintOf("https://cdn.example.com/proxy?u=https://y.example.com/a.m3u8", none))
        assertEquals(Hint.FILE, WebStreamSniffer.hintOf("https://cdn.example.com/a/video.MP4", none))
        assertEquals(Hint.FILE, WebStreamSniffer.hintOf("https://cdn.example.com/a.webm", none))
        assertEquals(Hint.FILE, WebStreamSniffer.hintOf("https://cdn.example.com/a.mkv#t=5", none))
    }

    @Test fun ignoresPageAssetsAndSegments() {
        listOf(
            "https://cdn.example.com/seg-1.ts", "https://cdn.example.com/chunk.m4s", "https://cdn.example.com/app.js",
            "https://cdn.example.com/style.css", "https://cdn.example.com/poster.jpg", "https://cdn.example.com/font.woff2",
            "https://cdn.example.com/sub.vtt", "https://cdn.example.com/a.mp4x", "ftp://cdn.example.com/a.mp4",
        ).forEach { assertEquals(it, Hint.NONE, WebStreamSniffer.hintOf(it, none)) }
    }

    @Test fun rangeRequestWithoutExtensionNeedsContentTypeCheck() {
        assertEquals(Hint.AMBIGUOUS, WebStreamSniffer.hintOf("https://cdn.example.com/stream?id=7", range))
        assertEquals(Hint.AMBIGUOUS, WebStreamSniffer.hintOf("https://cdn.example.com/get_video.php?id=7", mapOf("range" to "bytes=0-")))
        assertEquals(Hint.NONE, WebStreamSniffer.hintOf("https://cdn.example.com/stream?id=7", none))
        assertEquals(Hint.NONE, WebStreamSniffer.hintOf("https://cdn.example.com/seg-1.ts", range))
    }

    @Test fun videoContentTypes() {
        assertTrue(WebStreamSniffer.isVideoContentType("video/mp4"))
        assertTrue(WebStreamSniffer.isVideoContentType("video/webm; codecs=vp9"))
        assertTrue(WebStreamSniffer.isVideoContentType("application/vnd.apple.mpegurl"))
        assertTrue(WebStreamSniffer.isVideoContentType("Application/X-MPEGURL; charset=utf-8"))
        assertFalse(WebStreamSniffer.isVideoContentType("text/html"))
        assertFalse(WebStreamSniffer.isVideoContentType("application/octet-stream"))
        assertFalse(WebStreamSniffer.isVideoContentType(null))
        assertTrue(WebStreamSniffer.isHlsContentType("application/x-mpegURL"))
        assertFalse(WebStreamSniffer.isHlsContentType("video/mp4"))
    }

    @Test fun adHostsAreBlocked() {
        assertTrue(WebStreamSniffer.isAdHost("pagead2.googlesyndication.com"))
        assertTrue(WebStreamSniffer.isAdHost("doubleclick.net"))
        assertTrue(WebStreamSniffer.isAdHost("ads.example.com"))
        assertTrue(WebStreamSniffer.isAdHost("ADSERVER.example.com"))
        assertFalse(WebStreamSniffer.isAdHost("notdoubleclick.net"))
        assertFalse(WebStreamSniffer.isAdHost("cdn.example.com"))
        assertFalse(WebStreamSniffer.isAdHost(null))
    }

    @Test fun sameSiteComparesRegistrableTail() {
        assertTrue(WebStreamSniffer.sameSite("www.example.com", "cdn.example.com"))
        assertFalse(WebStreamSniffer.sameSite("a.example.com", "b.other.com"))
        assertFalse(WebStreamSniffer.sameSite(null, "a.com"))
    }

    @Test fun pathExtensionIgnoresQueryAndCase() {
        assertEquals("mkv", WebStreamSniffer.pathExtension("https://a.example.com/x/FILM.Mkv?x=1"))
        assertEquals("", WebStreamSniffer.pathExtension("https://a.example.com/stream?id=7"))
    }

    @Test fun adLikeUrls() {
        listOf(
            "https://cdn.example.com/ads/clip.mp4",
            "https://cdn.example.com/preroll.m3u8",
            "https://cdn.example.com/vast/123.mp4",
            "https://cdn.example.com/iklan_30s.mp4",
            "https://ad.example.com/v.mp4",
            "https://cdn.example.com/v.mp4?type=promo",
        ).forEach { assertTrue(it, WebStreamSniffer.isAdLikeUrl(it)) }
        listOf(
            "https://cdn.example.com/movies/i-am-legend/index.m3u8",
            "https://cdn.example.com/upload/road.mp4",
            "https://cdn.example.com/download/film.mp4",
            "https://cdn.example.com/shadow/video.mp4",
        ).forEach { assertFalse(it, WebStreamSniffer.isAdLikeUrl(it)) }
    }

    @Test fun hlsDurationAndVerdict() {
        val ad = "#EXTM3U\n#EXTINF:10.0,\na.ts\n#EXTINF:10.0,\nb.ts\n#EXTINF:10.0,\nc.ts\n#EXT-X-ENDLIST\n"
        val movie = "#EXTM3U\n" + "#EXTINF:10.0,\ns.ts\n".repeat(600) + "#EXT-X-ENDLIST\n"
        val live = "#EXTM3U\n#EXTINF:6.0,\ns1.ts\n#EXTINF:6.0,\ns2.ts\n"
        assertEquals(30.0, WebStreamSniffer.hlsVodSeconds(ad)!!, 0.01)
        assertEquals(6000.0, WebStreamSniffer.hlsVodSeconds(movie)!!, 0.01)
        assertEquals(null, WebStreamSniffer.hlsVodSeconds(live))
        assertEquals(WebStreamSniffer.Verdict.AD, WebStreamSniffer.verdictForHls(ad, WebStreamSniffer.hlsVodSeconds(ad)))
        assertEquals(WebStreamSniffer.Verdict.MAIN, WebStreamSniffer.verdictForHls(movie, WebStreamSniffer.hlsVodSeconds(movie)))
        assertEquals(WebStreamSniffer.Verdict.MAIN, WebStreamSniffer.verdictForHls(live, null))
        assertEquals(WebStreamSniffer.Verdict.UNKNOWN, WebStreamSniffer.verdictForHls(null, null))
    }

    @Test fun masterPlaylistVariant() {
        val master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=800000\n720/index.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=400000\n360/index.m3u8\n"
        assertTrue(WebStreamSniffer.isHlsMaster(master))
        assertEquals("https://cdn.example.com/v/720/index.m3u8", WebStreamSniffer.firstVariantUrl(master, "https://cdn.example.com/v/master.m3u8"))
        assertFalse(WebStreamSniffer.isHlsMaster("#EXTM3U\n#EXTINF:5,\na.ts\n"))
    }

    @Test fun fileSizeVerdict() {
        assertEquals(WebStreamSniffer.Verdict.AD, WebStreamSniffer.verdictForSize(6L * 1024 * 1024))
        assertEquals(WebStreamSniffer.Verdict.MAIN, WebStreamSniffer.verdictForSize(900L * 1024 * 1024))
        assertEquals(WebStreamSniffer.Verdict.UNKNOWN, WebStreamSniffer.verdictForSize(null))
    }
}
