package com.zann.music

import com.zann.music.data.room.watch.DirectStreamProbe
import com.zann.music.data.room.watch.DirectStreamProbe.Kind
import com.zann.music.data.room.watch.WatchKind
import com.zann.music.data.room.watch.WatchSources
import com.zann.music.data.room.watch.WatchTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Tautan video universal (WatchSources + DirectStreamProbe) dan format waktu seekbar (WatchTime). */
class WatchUniversalLinkTest {
    @Test fun acceptsManyVideoFormatsAndExtensionlessStreams() {
        listOf(
            "https://cdn.example.com/a/film.mov", "https://cdn.example.com/a/FILM.MKV", "https://cdn.example.com/a.webm",
            "https://cdn.example.com/live/seg.ts", "https://cdn.example.com/a.3gp", "https://cdn.example.com/a.flv",
            "https://cdn.example.com/a.mp3", "https://cdn.example.com/hls/index.m3u8?token=1",
            "https://cdn.example.com/stream?id=7", "https://cdn.example.com/stream/7", "https://cdn.example.com/get_video.php?id=7",
        ).forEach { link ->
            val p = WatchSources.parse(link)
            assertNotNull(link, p)
            assertEquals(link, WatchKind.DIRECT, p!!.kind)
        }
    }

    @Test fun acceptsAnyPublicHttpsWebPage() {
        listOf(
            "https://anime.example.com/watch/episode-1", "https://film.example.com/movie/123.html", "https://film.example.com/page.htm",
            "https://player.example.org/embed?id=9", "https://example.com/index.shtml",
        ).forEach { link ->
            val p = WatchSources.parse(link)
            assertNotNull(link, p)
            assertEquals(link, WatchKind.DIRECT, p!!.kind)
        }
    }

    @Test fun rejectsNonVideoAndUnsafeLinks() {
        listOf(
            "https://example.com/a.PNG", "https://example.com/a.zip", "https://example.com/app.js",
            "https://example.com/setup.exe", "https://example.com/doc.pdf", "https://example.com/app.apk",
            "http://example.com/stream?id=7", "https://example.com:8443/stream?id=7", "https://user:pw@example.com/a.mp4",
            "https://youtube.com/watch?v=short", "https://youtu.be/xyz", "https://localhost-tanpa-titik/a.mp4", "file:///sdcard/a.mp4", "",
        ).forEach { assertNull(it, WatchSources.parse(it)) }
    }

    @Test fun youtubeLinksStayYoutube() {
        val p = WatchSources.parse("https://youtu.be/dQw4w9WgXcQ")
        assertEquals(WatchKind.YOUTUBE, p?.kind)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", p?.url)
    }

    @Test fun suggestedTitleIsFileNameOrHost() {
        assertEquals("film.mp4", WatchSources.parse("https://cdn.example.com/a/film.mp4")?.suggestedTitle)
        assertEquals("cdn.example.com", WatchSources.parse("https://cdn.example.com/")?.suggestedTitle)
    }

    @Test fun extensionHintsNeedNoNetwork() {
        assertEquals(Kind.HLS, DirectStreamProbe.fromExtension("https://a.example.com/x/index.m3u8?t=1"))
        assertEquals(Kind.PROGRESSIVE, DirectStreamProbe.fromExtension("https://a.example.com/x/film.MOV"))
        assertEquals(Kind.PROGRESSIVE, DirectStreamProbe.fromExtension("https://a.example.com/x/film.mkv"))
        assertEquals(Kind.UNSUPPORTED, DirectStreamProbe.fromExtension("https://a.example.com/x/manifest.mpd"))
        assertNull(DirectStreamProbe.fromExtension("https://a.example.com/stream?id=7"))
        assertNull(DirectStreamProbe.fromExtension("https://a.example.com/get_video.php?id=7"))
    }

    @Test fun classifiesByContentTypeAndBody() {
        val none = ByteArray(0)
        assertEquals(Kind.HLS, DirectStreamProbe.classify("application/vnd.apple.mpegurl", none))
        assertEquals(Kind.HLS, DirectStreamProbe.classify("application/x-mpegURL; charset=utf-8", none))
        assertEquals(Kind.HLS, DirectStreamProbe.classify("text/plain", "#EXTM3U\n#EXT-X-VERSION:3".toByteArray()))
        assertEquals(Kind.HLS, DirectStreamProbe.classify("application/octet-stream", "\uFEFF#EXTM3U\n".toByteArray(Charsets.UTF_8)))
        assertEquals(Kind.PROGRESSIVE, DirectStreamProbe.classify("video/mp4", none))
        assertEquals(Kind.PROGRESSIVE, DirectStreamProbe.classify("application/octet-stream", byteArrayOf(0, 0, 0, 24, 0x66, 0x74, 0x79, 0x70)))
        assertEquals(Kind.PROGRESSIVE, DirectStreamProbe.classify(null, none))
        assertEquals(Kind.NOT_MEDIA, DirectStreamProbe.classify("text/html; charset=utf-8", none))
        assertEquals(Kind.NOT_MEDIA, DirectStreamProbe.classify("application/octet-stream", "  <!DOCTYPE html><html>".toByteArray()))
        assertEquals(Kind.UNSUPPORTED, DirectStreamProbe.classify("application/dash+xml", none))
        assertEquals(Kind.UNSUPPORTED, DirectStreamProbe.classify("text/xml", "<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\">".toByteArray()))
    }

    @Test fun probeUsesExtensionFirstAndNetworkOnlyWhenNeeded() = runBlocking {
        var calls = 0
        val html: suspend (String) -> Pair<String?, ByteArray>? = { calls++; "text/html" to "<html>".toByteArray() }
        assertEquals(Kind.PROGRESSIVE, DirectStreamProbe.probe("https://a.example.com/film.mp4", html))
        assertEquals(0, calls)
        assertEquals(Kind.NOT_MEDIA, DirectStreamProbe.probe("https://a.example.com/stream?id=7", html))
        assertEquals(1, calls)
    }

    @Test fun probeNetworkFailureFallsBackToProgressive() = runBlocking {
        assertEquals(Kind.PROGRESSIVE, DirectStreamProbe.probe("https://a.example.com/stream?id=7") { null })
        assertEquals(Kind.PROGRESSIVE, DirectStreamProbe.probe("https://a.example.com/stream?id=7") { throw java.io.IOException("putus") })
    }

    @Test fun compactClockLikeYoutube() {
        assertEquals("0:00", WatchTime.formatCompact(0))
        assertEquals("0:06", WatchTime.formatCompact(6_400))
        assertEquals("5:25", WatchTime.formatCompact(325_000))
        assertEquals("59:59", WatchTime.formatCompact(3_599_999))
        assertEquals("1:05:09", WatchTime.formatCompact(3_909_000))
        assertEquals("0:00", WatchTime.formatCompact(-5_000))
    }

    @Test fun formatsClockAsMinutesSeconds() {
        assertEquals("00:00", WatchTime.format(0))
        assertEquals("00:09", WatchTime.format(9_999))
        assertEquals("03:07", WatchTime.format(187_000))
        assertEquals("59:59", WatchTime.format(3_599_999))
        assertEquals("1:00:00", WatchTime.format(3_600_000))
        assertEquals("1:05:09", WatchTime.format(3_909_000))
        assertEquals("00:00", WatchTime.format(-5_000))
    }

    @Test fun fractionAndPositionRoundTrip() {
        assertEquals(0f, WatchTime.fraction(5_000, 0), 0f)
        assertEquals(0.25f, WatchTime.fraction(25_000, 100_000), 0.0001f)
        assertEquals(1f, WatchTime.fraction(200_000, 100_000), 0f)
        assertEquals(50_000L, WatchTime.positionAt(0.5f, 100_000))
        assertEquals(100_000L, WatchTime.positionAt(1.7f, 100_000))
        assertEquals(0L, WatchTime.positionAt(-1f, 100_000))
        assertEquals(0L, WatchTime.positionAt(0.5f, 0))
    }
}
