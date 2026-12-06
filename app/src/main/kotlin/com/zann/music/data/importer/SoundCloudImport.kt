package com.zann.music.data.importer

import com.zann.music.core.Http
import com.zann.music.data.library.LibraryManager
import com.zann.music.data.youtube.SimpleItem
import com.zann.music.data.youtube.YouTubeClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException

/**
 * Imports a public SoundCloud playlist, album ("set") or single track.
 *
 * Two steps, like the Spotify import but with a preview in between:
 *  1. [load] reads the link with NewPipe's SoundCloud extractor (it finds SoundCloud's own client id) and builds a
 *     [Listing]: the original cover, name, owner and every track in its original order, each with its own cover,
 *     title and artist. The screen shows this before anything is saved.
 *  2. [startImport] saves every track as a SoundCloud song ("sc:" id) in a new playlist named like the original, in
 *     the original order. These songs are played straight from SoundCloud (see StreamResolver.resolveSoundCloud);
 *     nothing is searched on YouTube Music. Tracks without a usable link are reported, not silently dropped.
 *
 * Work runs on the object's own scope, so leaving the screen does not cancel an import half way.
 */
object SoundCloudImport {
    data class Track(val title: String, val artist: String, val durationSec: Long, val cover: String?, val url: String)

    /** [single] = the link was one track, not a playlist or album. */
    data class Listing(val name: String, val owner: String, val cover: String?, val tracks: List<Track>, val single: Boolean) {
        val totalSec: Long get() = tracks.sumOf { it.durationSec }
    }

    enum class Reason { BAD_LINK, PROFILE, NOT_FOUND, EMPTY, NETWORK, NO_MATCH }

    sealed interface State {
        data object Idle : State
        data object Reading : State
        data class Preview(val listing: Listing) : State
        data class Matching(val listing: Listing, val done: Int) : State
        data class Done(val playlistId: String, val name: String, val matched: Int, val total: Int, val missing: List<Track>) : State
        data class Failed(val reason: Reason) : State
    }

    enum class Kind { SET, TRACK, SHORT, PROFILE }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private const val MAX_PAGES = 40
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36"

    private val linkRe = Regex("""(?<![\w./@-])(?:https?://)?(?:(?:www|m)\.)?(?:on\.soundcloud\.com|soundcloud\.com|snd\.sc)/\S+""", RegexOption.IGNORE_CASE)
    private val profileTabs = setOf("tracks", "albums", "sets", "popular-tracks", "likes", "reposts", "following", "followers", "comments", "spotlight")

    // ---- Pure helpers (unit tested) -------------------------------------------------------------------------

    /** Finds a SoundCloud link inside [text] (a share message works too) and cleans it: https, no www/m, no query. */
    fun parse(text: String): String? {
        val raw = linkRe.find(text.trim())?.value ?: return null
        var u = raw.trimEnd('.', ',', ')', ']', '"', '\'')
        if (!u.startsWith("http", ignoreCase = true)) u = "https://$u"
        u = u.replace(Regex("^https?://(?:www\\.|m\\.)?", RegexOption.IGNORE_CASE), "https://")
        return u.substringBefore('#').substringBefore('?').trimEnd('/')
    }

    fun kindOf(url: String): Kind {
        val rest = url.substringAfter("://")
        val host = rest.substringBefore('/').lowercase()
        if (host == "on.soundcloud.com" || host == "snd.sc") return Kind.SHORT
        val parts = rest.substringAfter('/', "").split('/').filter { it.isNotEmpty() }
        return when {
            parts.size >= 3 && parts[1] == "sets" -> Kind.SET
            parts.size <= 1 -> Kind.PROFILE
            parts[1] in profileTabs -> Kind.PROFILE
            else -> Kind.TRACK
        }
    }

    /**
     * SoundCloud uploads are often named "Artist - Song" under a label or a fan account. Returns (artist, title):
     * the part before " - " becomes the artist; otherwise the uploader is the artist.
     */
    fun splitTitle(rawTitle: String, uploader: String): Pair<String, String> {
        val t = rawTitle.trim()
        val i = t.indexOf(" - ")
        if (i > 0 && i < t.length - 3) {
            val artist = t.substring(0, i).trim()
            val title = t.substring(i + 3).trim()
            if (artist.isNotEmpty() && title.isNotEmpty()) return artist to title
        }
        return uploader.trim() to t
    }

    /** The biggest picture up to 500 px, with SoundCloud's small "-large" art swapped for the 500 px version. */
    fun bestCover(images: List<Image>): String? {
        val known = images.filter { it.height > 0 }
        val pick = known.filter { it.height <= 500 }.maxByOrNull { it.height }
            ?: known.minByOrNull { it.height }
            ?: images.firstOrNull()
        return pick?.url?.replace("-large.", "-t500x500.")
    }

    // ---- Steps -----------------------------------------------------------------------------------------------

    /** Back to the empty form. Does nothing while something is running. */
    fun reset() {
        val s = _state.value
        if (s is State.Reading || s is State.Matching) return
        _state.value = State.Idle
    }

    /** Back from the preview to the form (keeps the link the person typed). */
    fun discardPreview() {
        if (_state.value is State.Preview) _state.value = State.Idle
    }

    private fun fail(reason: Reason) { _state.value = State.Failed(reason) }

    private fun showPreview(listing: Listing) { _state.value = State.Preview(listing) }

    private fun showProgress(listing: Listing, done: Int) { _state.value = State.Matching(listing, done) }

    /** Step 1: read [text] (a link) and show what is inside. */
    fun load(text: String) {
        if (job?.isActive == true) return
        val clean = parse(text) ?: return fail(Reason.BAD_LINK)
        _state.value = State.Reading
        job = scope.launch {
            val url = if (kindOf(clean) == Kind.SHORT) {
                withContext(Dispatchers.IO) { runCatching { expand(clean) } }
                    .getOrElse { return@launch fail(Reason.NETWORK) }
                    .substringBefore('?').trimEnd('/')
            } else clean
            val kind = kindOf(url)
            when (kind) {
                Kind.PROFILE -> fail(Reason.PROFILE)
                Kind.SHORT -> fail(Reason.BAD_LINK)
                Kind.SET, Kind.TRACK -> {
                    val result = withContext(Dispatchers.IO) { runCatching { if (kind == Kind.SET) fetchSet(url) else fetchTrack(url) } }
                    val listing = result.getOrElse { e ->
                        return@launch fail(if (e is IOException) Reason.NETWORK else Reason.NOT_FOUND)
                    }
                    if (listing.tracks.isEmpty()) fail(Reason.EMPTY) else showPreview(listing)
                }
            }
        }
    }

    /**
     * Step 2: save the tracks as a playlist. Every song is kept as a SoundCloud track ("sc:" id) and is played
     * straight from SoundCloud, so nothing is looked up on YouTube Music. Only from the preview.
     */
    fun startImport() {
        if (job?.isActive == true) return
        val listing = (_state.value as? State.Preview)?.listing ?: return
        _state.value = State.Matching(listing, 0)
        job = scope.launch {
            val songs = ArrayList<SimpleItem>()
            val missing = ArrayList<Track>()
            listing.tracks.forEachIndexed { i, t ->
                val id = SimpleItem.soundCloudId(t.url)
                if (id == null) {
                    missing.add(t)
                } else {
                    songs.add(
                        SimpleItem(
                            id = id,
                            title = t.title,
                            artist = t.artist,
                            thumbnail = t.cover,
                            url = SimpleItem.playbackUrl(id),
                            duration = t.durationSec,
                        )
                    )
                }
                showProgress(listing, i + 1)
            }
            val unique = songs.distinctBy { it.id }
            if (unique.isEmpty()) return@launch fail(Reason.NO_MATCH)
            val name = listing.name.ifBlank { "SoundCloud" }
            val id = LibraryManager.createPlaylistWith(name, unique) ?: return@launch fail(Reason.NETWORK)
            _state.value = State.Done(id, name, unique.size, listing.tracks.size, missing)
        }
    }

    // ---- SoundCloud access -----------------------------------------------------------------------------------

    /** on.soundcloud.com / snd.sc short links redirect to the real page. */
    private fun expand(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        return Http.base.newCall(req).execute().use { it.request.url.toString() }
    }

    private fun toTrack(item: StreamInfoItem, fallbackCover: String?): Track {
        val (artist, title) = splitTitle(item.name.orEmpty(), item.uploaderName.orEmpty())
        return Track(title, artist, item.duration.coerceAtLeast(0L), bestCover(item.thumbnails) ?: fallbackCover, item.url.orEmpty())
    }

    private fun fetchSet(url: String): Listing {
        YouTubeClient.isAlbumId("") // touches the object: NewPipe.init() lives in its init block
        val service = ServiceList.SoundCloud
        val info = PlaylistInfo.getInfo(service, url)
        val cover = bestCover(info.thumbnails)
        val items = ArrayList<StreamInfoItem>(info.relatedItems.filterIsInstance<StreamInfoItem>())
        var page: Page? = info.nextPage
        var pages = 0
        while (page != null && pages++ < MAX_PAGES) {
            val more = PlaylistInfo.getMoreItems(service, url, page)
            items += more.items.filterIsInstance<StreamInfoItem>()
            page = more.nextPage
        }
        val tracks = items.distinctBy { it.url }.map { toTrack(it, cover) }
        return Listing(info.name.orEmpty(), info.uploaderName.orEmpty(), cover, tracks, single = false)
    }

    private fun fetchTrack(url: String): Listing {
        YouTubeClient.isAlbumId("")
        val info = StreamInfo.getInfo(ServiceList.SoundCloud, url)
        val cover = bestCover(info.thumbnails)
        val (artist, title) = splitTitle(info.name.orEmpty(), info.uploaderName.orEmpty())
        val track = Track(title, artist, info.duration.coerceAtLeast(0L), cover, url)
        return Listing(title, artist, cover, listOf(track), single = true)
    }
}
