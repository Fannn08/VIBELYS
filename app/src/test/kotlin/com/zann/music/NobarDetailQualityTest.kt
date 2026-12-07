package com.zann.music

import com.zann.music.data.room.RoomApi
import com.zann.music.data.room.watch.VideoRung
import com.zann.music.data.room.watch.WatchKind
import com.zann.music.data.room.watch.WatchQuality
import com.zann.music.data.room.watch.WatchQualityPicker
import com.zann.music.data.room.watch.WatchSources
import com.zann.music.data.youtube.AudioCandidate
import com.zann.music.data.youtube.StreamSelector
import com.zann.music.data.youtube.TrackKind
import com.zann.music.data.youtube.VideoCandidate
import com.zann.music.data.youtube.YoutubeDashManifest
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Nobar Bagian 2: Detail Nonton (channel tersinkron), pilihan kualitas, dan manifes DASH adaptif YouTube. */
class NobarDetailQualityTest {
    // ---- Detail Nonton: channel ----

    @Test fun parseWatchReadsChannel() {
        val o = JSONObject(
            """{"seq":4,"kind":"youtube","url":"https://www.youtube.com/watch?v=dQw4w9WgXcQ","title":"Judul","channel":"Nama Channel","playing":true,"pos_ms":5000}""",
        )
        val w = RoomApi.parseWatch(o, 1_000L)!!
        assertEquals("Judul", w.title)
        assertEquals("Nama Channel", w.channel)
        assertEquals(WatchKind.YOUTUBE, w.kind)
    }

    @Test fun parseWatchWithoutChannelFromOldServerIsBlank() {
        val o = JSONObject("""{"seq":1,"kind":"youtube","url":"https://www.youtube.com/watch?v=dQw4w9WgXcQ","title":"T","playing":false,"pos_ms":0}""")
        assertEquals("", RoomApi.parseWatch(o, 0L)!!.channel)
    }

    @Test fun parsedSourceDefaultsToNoChannel() {
        val p = WatchSources.parse("dQw4w9WgXcQ")!!
        assertEquals("", p.suggestedChannel)
    }

    // ---- Pilihan kualitas ----

    private val ladder = listOf(
        VideoRung(0, 144, 100_000), VideoRung(1, 240, 250_000), VideoRung(2, 360, 600_000),
        VideoRung(3, 720, 2_000_000), VideoRung(4, 1080, 4_000_000),
    )

    @Test fun autoNeverLocksATrack() {
        assertNull(WatchQualityPicker.pick(ladder, WatchQuality.AUTO))
        assertNull(WatchQualityPicker.pick(emptyList(), WatchQuality.P720))
    }

    @Test fun fixedQualityPicksHighestTrackAtOrUnderTheCap() {
        assertEquals(2, WatchQualityPicker.pick(ladder, WatchQuality.P360)!!.index)
        assertEquals(3, WatchQualityPicker.pick(ladder, WatchQuality.P720)!!.index)
        assertEquals(4, WatchQualityPicker.pick(ladder, WatchQuality.P1080)!!.index)
        // Tanpa 1080p: 1080p memilih trek tertinggi yang ada.
        assertEquals(3, WatchQualityPicker.pick(ladder.take(4), WatchQuality.P1080)!!.index)
    }

    @Test fun sameHeightPrefersHigherBitrateAndAllAboveCapFallsBackToLowest() {
        val rungs = listOf(VideoRung(0, 720, 1_000_000), VideoRung(1, 720, 2_500_000), VideoRung(2, 1080, 4_000_000))
        assertEquals(1, WatchQualityPicker.pick(rungs, WatchQuality.P720)!!.index)
        // Semua trek di atas 360p: ambil yang terendah, bukan tidak ada gambar.
        assertEquals(1, WatchQualityPicker.pick(rungs, WatchQuality.P360)!!.index)
    }

    @Test fun availabilityFollowsTheSource() {
        assertTrue(WatchQualityPicker.isAvailable(emptyList(), WatchQuality.AUTO))
        assertTrue(WatchQuality.values().all { WatchQualityPicker.isAvailable(ladder, it) })
        // Sumber dengan satu kualitas (stream gabungan): hanya Auto.
        val single = listOf(VideoRung(0, 360, 500_000))
        assertTrue(WatchQualityPicker.isAvailable(single, WatchQuality.AUTO))
        assertFalse(WatchQualityPicker.isAvailable(single, WatchQuality.P360))
        assertFalse(WatchQualityPicker.isAvailable(single, WatchQuality.P1080))
        // 360p + 720p saja: 1080p tidak ada.
        val two = listOf(VideoRung(0, 360, 500_000), VideoRung(1, 720, 1_500_000))
        assertTrue(WatchQualityPicker.isAvailable(two, WatchQuality.P360))
        assertTrue(WatchQualityPicker.isAvailable(two, WatchQuality.P720))
        assertFalse(WatchQualityPicker.isAvailable(two, WatchQuality.P1080))
    }

    @Test fun badgeShowsPlayingHeightOnlyForAuto() {
        assertEquals("Auto", WatchQualityPicker.badge(WatchQuality.AUTO, 0))
        assertEquals("Auto · 720p", WatchQualityPicker.badge(WatchQuality.AUTO, 720))
        assertEquals("360p", WatchQualityPicker.badge(WatchQuality.P360, 720))
    }

    @Test fun portraitVideoIsLabelledByShortSide() {
        assertEquals(1080, WatchQualityPicker.heightOf(1080, 1920))
        assertEquals(720, WatchQualityPicker.heightOf(1280, 720))
        assertEquals(360, WatchQualityPicker.heightOf(0, 360))
    }

    @Test fun qualityKeysRoundTripAndUnknownIsAuto() {
        WatchQuality.values().forEach { assertEquals(it, WatchQuality.of(it.key)) }
        assertEquals(WatchQuality.AUTO, WatchQuality.of(null))
        assertEquals(WatchQuality.AUTO, WatchQuality.of("4k"))
    }

    // ---- Pemilihan trek adaptif ----

    private fun v(
        itag: Int, h: Int, codec: String = "avc1.640028", fps: Int = 30, bitrate: Int = h * 2000,
        ranges: Boolean = true, mime: String = "video/mp4", url: String = "https://v/$itag",
    ) = VideoCandidate(
        itag = itag, url = url, height = h, bitrate = bitrate, codec = codec, mimeType = mime, progressive = true,
        width = h * 16 / 9, fps = fps,
        initStart = if (ranges) 0 else -1, initEnd = if (ranges) 740 else -1,
        indexStart = if (ranges) 741 else -1, indexEnd = if (ranges) 1500 else -1,
    )

    private fun a(
        itag: Int, bitrate: Int, mime: String = "audio/mp4", codec: String = "mp4a.40.2", ranges: Boolean = true,
        drc: Boolean = false, kind: TrackKind = TrackKind.ORIGINAL,
    ) = AudioCandidate(
        itag = itag, url = "https://a/$itag", bitrate = bitrate, codec = codec, mimeType = mime, isDrc = drc,
        trackKind = kind, progressive = true, contentLength = -1,
        initStart = if (ranges) 0 else -1, initEnd = if (ranges) 600 else -1,
        indexStart = if (ranges) 601 else -1, indexEnd = if (ranges) 1200 else -1,
        sampleRate = 44_100, channels = 2,
    )

    @Test fun adaptivePicksH264LadderUpTo1080AndSkipsAv1AndTooTall() {
        val video = listOf(
            v(160, 144), v(133, 240), v(134, 360), v(135, 480), v(136, 720), v(137, 1080),
            v(264, 1440), v(399, 1080, codec = "av01.0.08M.08"), v(248, 1080, codec = "vp9", mime = "video/webm"),
        )
        val pick = StreamSelector.pickAdaptive(video, listOf(a(140, 128_000), a(139, 48_000)))!!
        assertEquals(listOf(144, 240, 360, 480, 720, 1080), pick.video.map { it.height })
        assertTrue(pick.video.all { it.codec.startsWith("avc") })
        assertEquals(140, pick.audio.itag)
    }

    @Test fun adaptivePrefersCalmFramerateThenBitrate() {
        val video = listOf(v(298, 720, fps = 60, bitrate = 3_000_000), v(136, 720, fps = 30, bitrate = 1_500_000), v(135, 480))
        val pick = StreamSelector.pickAdaptive(video, listOf(a(140, 128_000)))!!
        assertEquals(listOf(135, 136), pick.video.map { it.itag })
        // Hanya 60 fps di tinggi itu: tetap dipakai.
        val only60 = StreamSelector.pickAdaptive(listOf(v(298, 720, fps = 60), v(135, 480)), listOf(a(140, 128_000)))!!
        assertEquals(listOf(135, 298), only60.video.map { it.itag })
    }

    @Test fun adaptiveFallsBackToVp9WhenThereIsNoH264() {
        val video = listOf(v(243, 360, codec = "vp9", mime = "video/webm"), v(247, 720, codec = "vp9", mime = "video/webm"))
        val pick = StreamSelector.pickAdaptive(video, listOf(a(251, 160_000, mime = "audio/webm", codec = "opus")))!!
        assertEquals(listOf(360, 720), pick.video.map { it.height })
        assertEquals(251, pick.audio.itag)
    }

    @Test fun adaptivePrefersM4aAudioAndSkipsDrcAndSecondaryTracks() {
        val audio = listOf(
            a(251, 160_000, mime = "audio/webm", codec = "opus"),
            a(140, 128_000),
            a(141, 256_000, drc = true),
            a(142, 192_000, kind = TrackKind.SECONDARY),
        )
        val pick = StreamSelector.pickAdaptive(listOf(v(134, 360)), audio)!!
        assertEquals(140, pick.audio.itag)
    }

    @Test fun adaptiveIsNullWithoutRangesOrAudio() {
        assertNull(StreamSelector.pickAdaptive(listOf(v(134, 360, ranges = false)), listOf(a(140, 128_000))))
        assertNull(StreamSelector.pickAdaptive(listOf(v(134, 360)), listOf(a(140, 128_000, ranges = false))))
        assertNull(StreamSelector.pickAdaptive(listOf(v(134, 360)), emptyList()))
        assertNull(StreamSelector.pickAdaptive(emptyList(), listOf(a(140, 128_000))))
    }

    // ---- Manifes DASH ----

    private fun parse(xml: String): Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8))).documentElement

    private fun Element.children(tag: String): List<Element> {
        val out = ArrayList<Element>()
        val nodes = getElementsByTagName(tag)
        for (i in 0 until nodes.length) out.add(nodes.item(i) as Element)
        return out
    }

    @Test fun manifestIsWellFormedWithOneVideoSetAndOneAudioTrack() {
        val urlWithAmp = "https://rr1.googlevideo.com/videoplayback?expire=1&ei=abc&itag=136&sig=a<b>\"c\""
        val video = listOf(v(134, 360), v(136, 720, url = urlWithAmp), v(137, 1080))
        val xml = YoutubeDashManifest.build(123_456L, video, a(140, 128_000))
        val mpd = parse(xml) // gagal kalau bukan XML sah

        assertEquals("static", mpd.getAttribute("type"))
        assertEquals("PT123.456S", mpd.getAttribute("mediaPresentationDuration"))
        val sets = mpd.children("AdaptationSet")
        assertEquals(2, sets.size)
        assertEquals("video/mp4", sets[0].getAttribute("mimeType"))
        assertEquals("audio/mp4", sets[1].getAttribute("mimeType"))

        val reps = sets[0].children("Representation")
        assertEquals(listOf("360", "720", "1080"), reps.map { it.getAttribute("height") })
        assertEquals("v136", reps[1].getAttribute("id"))
        assertEquals("avc1.640028", reps[1].getAttribute("codecs"))
        // URL asli utuh setelah XML di-unescape (tanda & dan karakter khusus tidak rusak).
        assertEquals(urlWithAmp, reps[1].children("BaseURL").single().textContent)
        assertEquals("741-1500", reps[1].children("SegmentBase").single().getAttribute("indexRange"))
        assertEquals("0-740", reps[1].children("Initialization").single().getAttribute("range"))

        val audio = sets[1].children("Representation").single()
        assertEquals("a140", audio.getAttribute("id"))
        assertEquals("44100", audio.getAttribute("audioSamplingRate"))
        assertEquals("2", audio.children("AudioChannelConfiguration").single().getAttribute("value"))
    }

    @Test fun manifestDurationIsLocaleIndependent() {
        assertEquals("PT0.500S", YoutubeDashManifest.seconds(500))
        assertEquals("PT3600.000S", YoutubeDashManifest.seconds(3_600_000))
    }

    @Test fun manifestEscapesXml() {
        assertEquals("a&amp;b&lt;c&gt;&quot;d&quot;&apos;", YoutubeDashManifest.esc("a&b<c>\"d\"'"))
        assertNotNull(parse(YoutubeDashManifest.build(1_000L, listOf(v(134, 360)), a(140, 128_000))))
    }

    @Test fun manifestRejectsIncompleteInput() {
        fun fails(block: () -> Unit) {
            try { block(); throw AssertionError("seharusnya gagal") } catch (_: IllegalArgumentException) { }
        }
        fails { YoutubeDashManifest.build(1_000L, emptyList(), a(140, 128_000)) }
        fails { YoutubeDashManifest.build(0L, listOf(v(134, 360)), a(140, 128_000)) }
        fails { YoutubeDashManifest.build(1_000L, listOf(v(134, 360, ranges = false)), a(140, 128_000)) }
        fails { YoutubeDashManifest.build(1_000L, listOf(v(134, 360)), a(140, 128_000, ranges = false)) }
    }
}
