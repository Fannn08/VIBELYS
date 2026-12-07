package com.zann.music

import com.zann.music.data.library.AutoplayEngine
import com.zann.music.data.library.Recommend
import com.zann.music.data.youtube.SimpleItem
import com.zann.music.data.youtube.YouTubeClient.RadioCursor
import com.zann.music.data.youtube.YouTubeClient.RadioPage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoplayEngineTest {
    private fun song(id: String, title: String = "Lagu $id", artist: String = "Artis $id") =
        SimpleItem(id = id, title = title, artist = artist, thumbnail = null, url = "https://youtu.be/$id", duration = 200)

    private fun engine(
        pages: Map<String, List<RadioPage>> = emptyMap(),
        related: Map<String, List<SimpleItem>> = emptyMap(),
        artist: List<SimpleItem> = emptyList(),
        hidden: Set<String> = emptySet(),
        calls: MutableList<String> = mutableListOf(),
    ) = AutoplayEngine(
        radioPage = { id ->
            calls += "radio:$id"
            pages[id]?.firstOrNull()?.let { Result.success(it) } ?: Result.failure(Exception("none"))
        },
        radioMore = { cursor ->
            calls += "more:${cursor.videoId}"
            val idx = cursor.token!!.toInt()
            pages[cursor.videoId]?.getOrNull(idx)?.let { Result.success(it) } ?: Result.failure(Exception("none"))
        },
        related = { id -> calls += "related:$id"; Result.success(related[id].orEmpty()) },
        artistSongs = { calls += "artist"; artist },
        hidden = { hidden },
    )

    private fun page(vararg ids: String, next: Int? = null) =
        RadioPage(ids.map { song(it) }, next?.let { RadioCursor("seed", token = it.toString()) })

    @Test fun newSongsFromRadioAreAllowedNotOnlyKnownOnes() = runBlocking {
        val seed = song("seed")
        val e = engine(pages = mapOf("seed" to listOf(page("a", "b", "c"))))
        val out = e.next(listOf(seed), listOf(seed), limit = 10, songsOnly = true, exclude = setOf("seed"))
        assertEquals(listOf("a", "b", "c"), out.map { it.id })
    }

    @Test fun continuesTheSameRadioBeforeStartingANewOne() = runBlocking {
        val seed = song("seed")
        val calls = mutableListOf<String>()
        val e = engine(pages = mapOf("seed" to listOf(page("a", "b", next = 1), page("c", "d"))), calls = calls)
        val first = e.next(listOf(seed), listOf(seed), 10, true, setOf("seed"))
        assertEquals(listOf("a", "b"), first.map { it.id })
        val second = e.next(listOf(seed) + first, listOf(song("b")), 10, true, setOf("seed", "a", "b"))
        assertEquals(listOf("c", "d"), second.map { it.id })
        assertEquals(listOf("radio:seed", "more:seed"), calls)
    }

    @Test fun skipsHiddenAndAlreadyQueuedSongs() = runBlocking {
        val seed = song("seed")
        val e = engine(pages = mapOf("seed" to listOf(page("a", "b", "c"))), hidden = setOf("b"))
        val out = e.next(listOf(seed, song("a")), listOf(seed), 10, true, setOf("seed", "a"))
        assertEquals(listOf("c"), out.map { it.id })
    }

    @Test fun fallsBackToRelatedThenArtist() = runBlocking {
        val seed = song("seed")
        val viaRelated = engine(related = mapOf("seed" to listOf(song("r1"), song("r2"))))
        assertEquals(listOf("r1", "r2"), viaRelated.next(listOf(seed), listOf(seed), 10, true, setOf("seed")).map { it.id })
        val viaArtist = engine(artist = listOf(song("x1"), song("x2")))
        assertEquals(listOf("x1", "x2"), viaArtist.next(listOf(seed), listOf(seed), 10, true, setOf("seed")).map { it.id })
    }

    @Test fun emptyEverywhereReturnsNothingAndLetsASeedBeRetried() = runBlocking {
        val seed = song("seed")
        val calls = mutableListOf<String>()
        val e = engine(calls = calls)
        assertTrue(e.next(listOf(seed), listOf(seed), 10, true, setOf("seed")).isEmpty())
        assertTrue(e.next(listOf(seed), listOf(seed), 10, true, setOf("seed")).isEmpty())
        // Seed yang gagal dicoba lagi pada putaran berikutnya (jaringan bisa pulih)
        assertEquals(2, calls.count { it == "radio:seed" })
    }

    @Test fun resetsWhenTheQueueIsReplaced() = runBlocking {
        val seed = song("seed")
        val calls = mutableListOf<String>()
        val e = engine(pages = mapOf("seed" to listOf(page("a", "b", next = 1), page("c"))), calls = calls)
        e.next(listOf(seed), listOf(seed), 10, true, setOf("seed"))
        // Antrean baru tanpa lagu "a"/"b": radio lama dibuang, seed yang sama boleh dipakai lagi
        val out = e.next(listOf(seed), listOf(seed), 10, true, setOf("seed"))
        assertEquals(listOf("a", "b"), out.map { it.id })
        assertEquals(2, calls.count { it == "radio:seed" })
        assertFalse(calls.contains("more:seed"))
    }

    @Test fun relaxedExtendIgnoresPerArtistCap() {
        val seed = song("s", artist = "Solo")
        val pool = (1..5).map { song("p$it", artist = "Solo") }
        assertTrue(Recommend.extend(listOf(seed), pool, 10).size <= Recommend.SEED_ARTIST_LIMIT)
        assertEquals(5, Recommend.extend(listOf(seed), pool, 10, relaxed = true).size)
    }

    @Test fun youTubeMusicRadioKeepsOrderAndNeverSkipsTheRestOfAPage() = runBlocking {
        val seed = song("seed", artist = "Solo")
        val songs = (1..7).map { song("m$it", artist = "Solo").copy(isVideo = it == 2) }
        val calls = mutableListOf<String>()
        val e = engine(pages = mapOf("seed" to listOf(RadioPage(songs, null, curated = true))), calls = calls)
        val first = e.next(listOf(seed), listOf(seed), 5, true, setOf("seed"))
        assertEquals(listOf("m1", "m2", "m3", "m4", "m5"), first.map { it.id })
        val rest = e.next(listOf(seed) + first, listOf(first.last()), 5, true, setOf("seed") + first.map { it.id })
        assertEquals(listOf("m6", "m7"), rest.map { it.id })
        assertEquals(listOf("radio:seed"), calls)
    }

    @Test fun aSupersededStartReturnsNothing() = runBlocking {
        val seed = song("seed")
        val e = engine(pages = mapOf("seed" to listOf(page("a", "b"))))
        val old = e.beginStart("seed")
        val latest = e.beginStart("seed")
        assertTrue(e.start(seed, old, 2, true).isEmpty())
        assertEquals(listOf("a", "b"), e.start(seed, latest, 2, true).map { it.id })
        e.endStart(old)
        assertTrue(e.isStarting("seed"))
        e.endStart(latest)
        assertFalse(e.isStarting("seed"))
    }
}
