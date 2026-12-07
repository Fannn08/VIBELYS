package com.zann.music.data.youtube

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

enum class SearchFilter(val ytFilter: String) {
    SONGS("music_songs"),
    ARTISTS("music_artists"),
    ALBUMS("music_albums"),
    PLAYLISTS("music_playlists"),
    VIDEOS("music_videos")
}

data class ResultPage(
    val items: List<SimpleItem>,
    val nextPage: Page? = null,
    val suggestion: String? = null,
    val corrected: Boolean = false,
)

data class PlaylistDetail(
    val title: String,
    val owner: String,
    val thumbnail: String?,
    val totalSongs: Long,
    val page: ResultPage
)

object YouTubeClient {

    private const val TAG = "VYORA-YouTube"

    init {
        try {
            NewPipe.init(OkHttpDownloader())
            Log.d(TAG, "NewPipe initialized")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to init NewPipe", e)
        }
    }

    /** Search-as-you-type suggestions, as YouTube offers them; empty on any failure. */
    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        runCatching {
            org.schabi.newpipe.extractor.ServiceList.YouTube.suggestionExtractor.suggestionList(q)
                .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(8)
        }.getOrElse {
            Log.w(TAG, "Suggestions failed", it)
            emptyList()
        }
    }

    suspend fun search(query: String, filter: SearchFilter, page: Page? = null): Result<ResultPage> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(searchBlocking(query, filter, page))
            } catch (e: Exception) {
                Log.e(TAG, "Search failed ($filter, page=${page != null})", e)
                Result.failure(e)
            }
        }

    private fun searchBlocking(query: String, filter: SearchFilter, page: Page?): ResultPage {
        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(query, listOf(filter.ytFilter), "")
        val rawItems: List<InfoItem>
        val next: Page?
        var suggestion: String? = null
        var corrected = false
        if (page == null) {
            val info = SearchInfo.getInfo(service, handler)
            rawItems = info.relatedItems
            next = info.nextPage
            suggestion = info.searchSuggestion?.trim()?.takeIf { it.isNotBlank() && !it.equals(query.trim(), ignoreCase = true) }
            corrected = suggestion != null && info.isCorrectedSearch
        } else {
            val more = SearchInfo.getMoreItems(service, handler, page)
            rawItems = more.items
            next = more.nextPage
        }
        val items = rawItems.mapNotNull { toSimpleItem(it, filter) }.distinctBy { it.id }
        Log.d(TAG, "Search '$query' [$filter]: ${items.size} items, more=${next != null}")
        return ResultPage(items, next, suggestion, corrected)
    }

    private fun toSimpleItem(item: InfoItem, filter: SearchFilter): SimpleItem? = when (item) {
        is StreamInfoItem -> streamToSong(item, isVideo = videoFlag(item, filter))
        is ChannelInfoItem -> SimpleItem(
            id = item.url.substringAfterLast("/"),
            title = item.name,
            artist = "",
            thumbnail = artUrl(bestThumb(item.thumbnails), 544),
            url = item.url,
            type = ItemType.ARTIST,
            count = item.subscriberCount,
        )
        is PlaylistInfoItem -> {
            val id = item.url.substringAfter("list=", "").substringBefore("&")
            if (id.isBlank()) null else SimpleItem(
                id = id,
                title = item.name,
                artist = item.uploaderName?.takeIf { it.isNotBlank() }.orEmpty(),
                thumbnail = artUrl(bestThumb(item.thumbnails), 544),
                url = item.url,
                type = if (filter == SearchFilter.ALBUMS || isAlbumId(id)) ItemType.ALBUM else ItemType.PLAYLIST,
                count = item.streamCount,
                artistId = channelIdOf(item.uploaderUrl),
            )
        }
        else -> null
    }

    private fun streamToSong(
        item: StreamInfoItem,
        fallbackThumb: String? = null,
        forceThumb: String? = null,
        isVideo: Boolean = false,
    ): SimpleItem? {
        val id = extractVideoId(item.url)
        if (id.isBlank()) return null
        return SimpleItem(
            id = id,
            title = item.name,
            artist = item.uploaderName?.removeSuffix(YouTubeConfig.TOPIC_SUFFIX)?.takeIf { it.isNotBlank() }.orEmpty(),
            thumbnail = forceThumb ?: artUrl(bestThumb(item.thumbnails), 544) ?: fallbackThumb,
            url = item.url,
            duration = item.duration.coerceAtLeast(0L),
            type = ItemType.SONG,
            artistId = channelIdOf(item.uploaderUrl),
            isVideo = isVideo,
        )
    }

    private fun videoFlag(item: StreamInfoItem, filter: SearchFilter?): Boolean = when (filter) {
        SearchFilter.VIDEOS -> true
        SearchFilter.SONGS -> false
        else -> looksLikeVideo(item)
    }

    private fun looksLikeVideo(item: StreamInfoItem): Boolean {
        val uploader = item.uploaderName.orEmpty()
        if (uploader.endsWith(YouTubeConfig.TOPIC_SUFFIX)) return false
        return item.thumbnails.any { it.url.contains(YouTubeConfig.VIDEO_THUMB_HOST) }
    }

    private fun bestThumb(list: List<org.schabi.newpipe.extractor.Image>): String? =
        list.filter { it.height > 0 }.let { known ->
            if (known.isEmpty()) list.firstOrNull()?.url
            else (known.filter { it.height <= MAX_THUMB_PX }.maxByOrNull { it.height } ?: known.minByOrNull { it.height })?.url
        }

    private const val MAX_THUMB_PX = 480

    private val sizedArt = Regex("=w\\d+-h\\d+")
    private val squareArt = Regex("=s\\d+(?=[-?]|$)")

    fun artUrl(url: String?, px: Int): String? {
        if (url.isNullOrBlank()) return url
        if (!url.contains("googleusercontent.com") && !url.contains("ggpht.com")) return url
        return when {
            sizedArt.containsMatchIn(url) -> url.replace(sizedArt, "=w$px-h$px")
            squareArt.containsMatchIn(url) -> url.replace(squareArt, "=s$px")
            !url.contains('=') -> "$url=w$px-h$px"
            else -> url
        }
    }

    private fun cleanAlbumTitle(name: String): String =
        name.replace(Regex("^(Album|EP|Single)\\s+[–-]\\s+"), "")

    fun playlistUrl(id: String) = "${YouTubeConfig.WEB_ORIGIN}/playlist?list=$id"

    fun isAlbumId(id: String) = id.startsWith(YouTubeConfig.ALBUM_ID_PREFIX)

    suspend fun getPlaylist(id: String): Result<PlaylistDetail> = withContext(Dispatchers.IO) {
        try {
            val info = PlaylistInfo.getInfo(ServiceList.YouTube, playlistUrl(id))
            val cover = artUrl(bestThumb(info.thumbnails), 1080)
            val isAlbum = isAlbumId(id)
            val streams = info.relatedItems.filterIsInstance<StreamInfoItem>()
            val songs = streams
                .mapNotNull { streamToSong(it, cover, forceThumb = if (isAlbum) cover else null, isVideo = !isAlbum && looksLikeVideo(it)) }
                .distinctBy { it.id }
            val owner = info.uploaderName?.takeIf { it.isNotBlank() }
                ?: songs.groupingBy { it.artist }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
            Result.success(
                PlaylistDetail(
                    title = if (isAlbum) cleanAlbumTitle(info.name) else info.name,
                    owner = owner,
                    thumbnail = cover,
                    totalSongs = info.streamCount,
                    page = ResultPage(songs, info.nextPage)
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Get playlist failed for $id", e)
            Result.failure(e)
        }
    }

    suspend fun getPlaylistMore(id: String, page: Page, fallbackThumb: String?): Result<ResultPage> =
        withContext(Dispatchers.IO) {
            try {
                val more = PlaylistInfo.getMoreItems(ServiceList.YouTube, playlistUrl(id), page)
                val songs = more.items.filterIsInstance<StreamInfoItem>()
                    .mapNotNull {
                        val album = isAlbumId(id)
                        streamToSong(it, fallbackThumb, forceThumb = if (album) fallbackThumb else null, isVideo = !album && looksLikeVideo(it))
                    }
                    .distinctBy { it.id }
                Result.success(ResultPage(songs, more.nextPage))
            } catch (e: Exception) {
                Log.e(TAG, "Get more playlist items failed for $id", e)
                Result.failure(e)
            }
        }

    fun channelIdOf(url: String?): String? =
        url?.substringAfter("/channel/", "")?.substringBefore('/')?.substringBefore('?')?.takeIf { it.startsWith("UC") }

    /**
     * Petunjuk halaman radio berikutnya. [token] dari YouTube Music (InnerTube), atau [newPipe] kalau radionya datang
     * dari cadangan NewPipe.
     */
    data class RadioCursor(
        val videoId: String,
        val playlistId: String? = null,
        val params: String? = null,
        val token: String? = null,
        val newPipe: Page? = null,
    )

    /** Satu halaman radio dan petunjuk halaman berikutnya; null kalau sudah habis. */
    data class RadioPage(
        val songs: List<SimpleItem>,
        val next: RadioCursor?,
        /** true = antrean asli YouTube Music: urutannya dipakai apa adanya. */
        val curated: Boolean = false,
    )

    private fun radioUrl(videoId: String) =
        SimpleItem.watchUrl(videoId) + "&list=" + YouTubeConfig.RADIO_LIST_PREFIX + videoId

    private fun radioSongs(items: List<Any?>, videoId: String): List<SimpleItem> =
        items.filterIsInstance<StreamInfoItem>()
            .mapNotNull { streamToSong(it, isVideo = looksLikeVideo(it)) }
            .filter { it.id != videoId && it.duration in 1..MAX_RADIO_SONG_SEC }
            .distinctBy { it.id }

    /**
     * Halaman pertama radio lagu [videoId]. Utama: YouTube Music (`next`, mix RDAMVM) seperti src-final;
     * kalau gagal atau kosong, cadangan: mix YouTube biasa lewat NewPipe.
     */
    suspend fun radioPage(videoId: String): Result<RadioPage> {
        YtMusicRadio.first(videoId)
            .onFailure { Log.w(TAG, "YouTube Music radio failed for $videoId", it) }
            .getOrNull()
            ?.takeIf { it.songs.isNotEmpty() }
            ?.let { return Result.success(it) }
        return withContext(Dispatchers.IO) {
            try {
                val info = PlaylistInfo.getInfo(ServiceList.YouTube, radioUrl(videoId))
                Result.success(
                    RadioPage(
                        radioSongs(info.relatedItems, videoId),
                        info.nextPage?.let { RadioCursor(videoId, newPipe = it) },
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Radio failed for $videoId", e)
                Result.failure(e)
            }
        }
    }

    /** Halaman radio berikutnya, supaya antrean tidak berputar-putar di 25 lagu yang sama. */
    suspend fun radioMore(cursor: RadioCursor): Result<RadioPage> {
        if (cursor.token != null) return YtMusicRadio.more(cursor)
        val page = cursor.newPipe ?: return Result.failure(IllegalStateException("Tidak ada halaman berikutnya"))
        return withContext(Dispatchers.IO) {
            try {
                val more = PlaylistInfo.getMoreItems(ServiceList.YouTube, radioUrl(cursor.videoId), page)
                Result.success(
                    RadioPage(
                        radioSongs(more.items, cursor.videoId),
                        more.nextPage?.let { cursor.copy(newPipe = it) },
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Radio page failed for ${cursor.videoId}", e)
                Result.failure(e)
            }
        }
    }

    suspend fun radio(videoId: String): Result<List<SimpleItem>> =
        radioPage(videoId).map { it.songs }

    /** Lagu "terkait" milik video [videoId] (tab Related). Cadangan kalau radio kosong. */
    suspend fun related(videoId: String): Result<List<SimpleItem>> = withContext(Dispatchers.IO) {
        try {
            val info = StreamInfo.getInfo(ServiceList.YouTube, SimpleItem.watchUrl(videoId))
            Result.success(radioSongs(info.relatedItems, videoId))
        } catch (e: Exception) {
            Log.e(TAG, "Related failed for $videoId", e)
            Result.failure(e)
        }
    }

    /** Lagu-lagu artis [artist], cadangan terakhir kalau radio dan related sama-sama kosong. */
    suspend fun artistSongs(artist: String): List<SimpleItem> {
        val name = artist.trim()
        if (name.isEmpty()) return emptyList()
        val page = search(name, SearchFilter.SONGS).getOrNull() ?: return emptyList()
        return page.items.filter { it.isSong && it.duration in 1..MAX_RADIO_SONG_SEC }
    }

    private const val MAX_RADIO_SONG_SEC = 15L * 60

    // Video counterpart of a song: YouTube Music's "song" id is an audio-only upload whose picture is just the
    // cover, so the music video is a different id. "" in the map means "looked, none found".
    private val videoCounterparts = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** The id of [item]'s official music video, or null when there isn't one (the caller then keeps the song's own id). */
    suspend fun musicVideoFor(item: SimpleItem): String? = withContext(Dispatchers.IO) {
        videoCounterparts[item.id]?.let { return@withContext it.ifEmpty { null } }
        val found = try {
            findMusicVideo(item) ?: ""
        } catch (e: Exception) {
            Log.w(TAG, "Music video lookup failed for ${item.id}", e)
            return@withContext null // not cached: try again next time
        }
        videoCounterparts[item.id] = found
        found.ifEmpty { null }
    }

    private fun findMusicVideo(item: SimpleItem): String? {
        val title = item.title.trim()
        if (title.isEmpty()) return null
        val query = "${item.artist} $title".trim()
        val results = searchBlocking(query, SearchFilter.VIDEOS, null).items.take(8)
        val wanted = normalize(title)
        val seconds = if (item.duration > 100_000L) item.duration / 1000 else item.duration
        val tolerance = maxOf(12L, seconds * 15 / 100)
        return results
            .filter { it.id != item.id && normalize(it.title).contains(wanted) }
            .filter { seconds <= 0 || kotlin.math.abs(it.duration - seconds) <= tolerance }
            .sortedWith(
                compareBy<SimpleItem> { if (it.title.contains("official", ignoreCase = true) || it.title.contains("video", ignoreCase = true)) 0 else 1 }
                    .thenBy { if (seconds > 0) kotlin.math.abs(it.duration - seconds) else 0L }
            )
            .firstOrNull()?.id
    }

    private fun normalize(text: String): String =
        text.lowercase().replace(Regex("\\(.*?\\)|\\[.*?\\]"), "").filter { it.isLetterOrDigit() }

    private fun extractVideoId(url: String): String {
        return when {
            url.contains("v=") -> url.substringAfter("v=").substringBefore("&")
            url.contains("/shorts/") -> url.substringAfterLast("/")
            url.contains("youtu.be/") -> url.substringAfterLast("/")
            else -> url.substringAfterLast("/")
        }.takeIf { it.length >= 11 } ?: ""
    }
}
