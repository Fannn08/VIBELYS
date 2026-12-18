package com.zann.vibelys

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zann.engine.YouTubeMusic
import com.zann.engine.model.SearchFilter
import com.zann.engine.model.SearchPage
import com.zann.engine.model.Track
import com.zann.engine.stream.choose
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Everything the screens show and do: search, the queue that is playing, its lyrics and the user's playlists. */
@Stable
class Controller(
    private val player: SongPlayer,
    private val music: YouTubeMusic,
    private val lyricsApi: LyricsApi,
    private val playlistStore: PlaylistStore,
    private val scope: CoroutineScope,
) {
    // ---- search
    var query by mutableStateOf("")
    var results by mutableStateOf<List<Song>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var searchMessage by mutableStateOf<String?>(null)
        private set

    // ---- what is playing
    var queue by mutableStateOf<List<Song>>(emptyList())
        private set
    var index by mutableIntStateOf(-1)
        private set
    var lyrics by mutableStateOf<List<LyricLine>>(emptyList())
        private set
    var lyricsMessage by mutableStateOf("")
        private set

    /** Not empty while a song is being loaded or when it failed. */
    var playStatus by mutableStateOf("")
        private set

    // ---- playlists
    var playlists by mutableStateOf(playlistStore.load())
        private set

    val current: Song? get() = queue.getOrNull(index)

    private var job: Job? = null
    private var searchJob: Job? = null
    private var endHandledFor = -2

    init {
        // moves on to the next song when one has played to its end (read from the player itself, so a stale clock cannot fool it)
        scope.launch {
            while (true) {
                delay(400)
                val d = player.durationMs
                if (playStatus.isEmpty() && current != null && d > 1_000L && !player.playing && player.positionMs >= d - 500L && endHandledFor != index) {
                    endHandledFor = index
                    next()
                }
            }
        }
    }

    // ---- search

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searching = true
        searchMessage = null
        searchJob =
            scope.launch {
                try {
                    var songs = songsOf(music.search(q, SearchFilter.SONGS))
                    if (songs.isEmpty()) songs = songsOf(music.search(q))
                    results = songs
                    if (songs.isEmpty()) searchMessage = "Tidak ada hasil."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    searchMessage = "Pencarian gagal: ${e.message}"
                } finally {
                    searching = false
                }
            }
    }

    private fun songsOf(page: SearchPage): List<Song> {
        val items = ArrayList<com.zann.engine.model.MusicItem>()
        page.top?.let { items += it }
        for (shelf in page.shelves) items += shelf.items
        return items.filterIsInstance<Track>()
            .filter { !it.isEpisode }
            .distinctBy { it.videoId }
            .map { Song(it.videoId, it.title, it.artistNames, it.durationSec ?: 0) }
    }

    // ---- playing

    fun playQueue(songs: List<Song>, start: Int) {
        if (songs.isEmpty()) return
        queue = songs
        startAt(start.coerceIn(0, songs.lastIndex))
    }

    fun next() {
        if (index + 1 < queue.size) startAt(index + 1)
    }

    fun previous() {
        // after a few seconds into a song, "previous" restarts it, as in every player
        if (player.positionMs > 3_000L || index <= 0) {
            player.seekTo(0L)
        } else {
            startAt(index - 1)
        }
    }

    private fun startAt(i: Int) {
        if (i !in queue.indices) return
        val song = queue[i]
        index = i
        endHandledFor = -2
        lyrics = emptyList()
        lyricsMessage = "Mencari lirik..."
        playStatus = "Memuat lagu..."
        job?.cancel()
        job =
            scope.launch {
                launch { loadLyrics(song) }
                try {
                    val set = music.stream(song.videoId)
                    val format = set.choose(preferOpus = false) ?: throw IllegalStateException("tidak ada audio")
                    player.pause()
                    player.load(format.url, set.userAgent)
                    player.play()
                    playStatus = ""
                    // AVPlayer reports a refused address only after it tried: look once more shortly after
                    delay(2_500)
                    if (player.failed) playStatus = "Lagu ditolak server. Coba lagu lain."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    playStatus = "Gagal memutar: ${e.message}"
                }
            }
    }

    private suspend fun loadLyrics(song: Song) {
        val found = lyricsApi.find(song)
        if (found != null) {
            lyrics = found
            lyricsMessage = ""
        } else {
            lyrics = emptyList()
            lyricsMessage = "Lirik berwaktu tidak ditemukan untuk lagu ini."
        }
    }

    // ---- playlists

    fun createPlaylist(name: String, first: Song? = null) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val id = (playlists.maxOfOrNull { it.id } ?: 0) + 1
        setLists(playlists + SavedList(id, clean, listOfNotNull(first)))
    }

    fun deletePlaylist(id: Int) = setLists(playlists.filter { it.id != id })

    fun addToPlaylist(id: Int, song: Song) =
        setLists(playlists.map { l -> if (l.id == id && l.songs.none { it.videoId == song.videoId }) l.copy(songs = l.songs + song) else l })

    fun removeFromPlaylist(id: Int, videoId: String) =
        setLists(playlists.map { l -> if (l.id == id) l.copy(songs = l.songs.filter { it.videoId != videoId }) else l })

    private fun setLists(lists: List<SavedList>) {
        playlists = lists
        playlistStore.save(lists)
    }
}
