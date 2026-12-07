package com.zann.music

import com.zann.music.data.youtube.YtMusicRadio
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YtMusicRadioTest {
    private fun renderer(id: String, title: String, artist: String, length: String, type: String = "MUSIC_VIDEO_TYPE_ATV") = """
        {"playlistPanelVideoRenderer":{"videoId":"$id","title":{"runs":[{"text":"$title"}]},
          "longBylineText":{"runs":[
            {"text":"$artist","navigationEndpoint":{"browseEndpoint":{"browseId":"UC$id","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}}}}},
            {"text":" • "},{"text":"Album X"},{"text":" • "},{"text":"2024"}]},
          "lengthText":{"runs":[{"text":"$length"}]},
          "thumbnail":{"thumbnails":[{"url":"https://t/small"},{"url":"https://t/big"}]},
          "navigationEndpoint":{"watchEndpoint":{"watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"$type"}}}}}}
    """.trimIndent()

    private fun first(vararg items: String, tail: String = "") = JSONObject("""
        {"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{"watchNextTabbedResultsRenderer":{"tabs":[
          {"tabRenderer":{"content":{"musicQueueRenderer":{"content":{"playlistPanelRenderer":{
            "contents":[${items.joinToString(",")}$tail],
            "continuations":[{"nextRadioContinuationData":{"continuation":"TOKEN1"}}]}}}}}}]}}}}}
    """.trimIndent())

    @Test fun readsSongsArtistDurationAndToken() {
        val root = first(renderer("a1", "Die With A Smile", "Lady Gaga & Bruno Mars", "4:12"), renderer("b2", "Clip", "Someone", "3:00", "MUSIC_VIDEO_TYPE_OMV"))
        val panel = requireNotNull(YtMusicRadio.panelOf(root))
        val songs = YtMusicRadio.songsOf(panel)
        assertEquals(listOf("a1", "b2"), songs.map { it.id })
        assertEquals("Die With A Smile", songs[0].title)
        assertEquals("Lady Gaga & Bruno Mars", songs[0].artist)
        assertEquals("UCa1", songs[0].artistId)
        assertEquals(252L, songs[0].duration)
        assertEquals("https://t/big", songs[0].thumbnail)
        assertFalse(songs[0].isVideo)
        assertTrue(songs[1].isVideo)
        assertEquals("TOKEN1", YtMusicRadio.tokenOf(panel))
    }

    @Test fun prefersCatalogueSongOverItsVideoCounterpart() {
        val wrapper = """{"playlistPanelVideoWrapperRenderer":{
            "primaryRenderer":${renderer("song1", "Judul", "Penyanyi", "3:30")},
            "counterpart":[{"counterpartRenderer":${renderer("vid1", "Judul (Video)", "Penyanyi", "3:31", "MUSIC_VIDEO_TYPE_OMV")}}]}}"""
        val songs = YtMusicRadio.songsOf(requireNotNull(YtMusicRadio.panelOf(first(wrapper))))
        assertEquals(listOf("song1"), songs.map { it.id })
    }

    @Test fun skipsUnplayableAndFindsAutomixPreview() {
        val bad = """{"playlistPanelVideoRenderer":{"videoId":"x","unplayableText":{"runs":[{"text":"Unavailable"}]},"title":{"runs":[{"text":"T"}]}}}"""
        val preview = """,{"automixPreviewVideoRenderer":{"content":{"automixPlaylistVideoRenderer":{"navigationEndpoint":{"watchPlaylistEndpoint":{"playlistId":"RDAMPLxyz","params":"wAEB8gECeAE%3D"}}}}}}"""
        val panel = requireNotNull(YtMusicRadio.panelOf(first(bad, renderer("ok", "Ok", "A", "2:00"), tail = preview)))
        assertEquals(listOf("ok"), YtMusicRadio.songsOf(panel).map { it.id })
        assertEquals("RDAMPLxyz" to "wAEB8gECeAE%3D", YtMusicRadio.automixOf(panel))
    }

    @Test fun continuationResponseIsReadToo() {
        val cont = JSONObject("""{"continuationContents":{"playlistPanelContinuation":{
            "contents":[${renderer("c1", "Lanjut", "B", "3:10")}],
            "continuations":[{"nextContinuationData":{"continuation":"TOKEN2"}}]}}}""")
        val panel = requireNotNull(YtMusicRadio.panelOf(cont))
        assertEquals(listOf("c1"), YtMusicRadio.songsOf(panel).map { it.id })
        assertEquals("TOKEN2", YtMusicRadio.tokenOf(panel))
        assertNull(YtMusicRadio.automixOf(panel))
        assertNotNull(panel)
    }
}
