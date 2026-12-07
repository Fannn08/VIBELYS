package com.zann.music.data.youtube

import android.util.Log
import com.zann.music.data.room.watch.WatchSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * Satu video YouTube biasa (bukan lagu YouTube Music) untuk Beranda Nobar.
 * [durationSec] = 0 untuk siaran langsung. [viewCount] = -1 kalau YouTube tidak memberi angkanya.
 * [channelAvatar] = alamat foto profil channel (sudah dibersihkan [YtAvatars.clean]); null kalau YouTube tidak
 * memberinya, dan UI memakai huruf inisial sebagai gantinya.
 */
data class YtVideo(
    val id: String,
    val title: String,
    val channel: String,
    val thumbnail: String?,
    val durationSec: Long,
    val isLive: Boolean,
    val viewCount: Long = -1L,
    val uploadedText: String? = null,
    val channelId: String? = null,
    val channelAvatar: String? = null,
) {
    val watchUrl: String get() = SimpleItem.watchUrl(id)
}

/** Satu halaman hasil. [next] null = sudah habis. [query] = kueri yang dipakai [YtVideoFeed.more] untuk halaman berikutnya. */
data class YtFeedPage(
    val videos: List<YtVideo>,
    val next: Page? = null,
    val query: String? = null,
    val liveOnly: Boolean = false,
)

/**
 * Chip kategori di atas daftar. [queries] kosong = Beranda (memakai [YtVideoFeed.HOME_QUERIES]).
 * [liveOnly] = hanya siaran langsung yang ditampilkan.
 */
data class YtCategory(
    val id: String,
    val label: String,
    val queries: List<String> = emptyList(),
    val liveOnly: Boolean = false,
)

object YtCategories {
    val ALL = YtCategory("all", "Semua")
    val ALL_LIST: List<YtCategory> = listOf(
        ALL,
        YtCategory("live", "Langsung", listOf("live streaming sekarang", "siaran langsung"), liveOnly = true),
        YtCategory("music", "Musik", listOf("musik terbaru official video", "lagu populer")),
        YtCategory("gaming", "Gaming", listOf("gameplay gaming indonesia", "game terbaru")),
        YtCategory("news", "Berita", listOf("berita terkini hari ini", "berita terbaru")),
        YtCategory("sport", "Olahraga", listOf("highlight pertandingan olahraga", "sepak bola highlights")),
        YtCategory("film", "Film & TV", listOf("film pendek terbaru", "trailer film terbaru")),
        YtCategory("comedy", "Komedi", listOf("komedi lucu indonesia", "stand up comedy")),
        YtCategory("tech", "Teknologi", listOf("review teknologi gadget", "teknologi terbaru")),
        YtCategory("food", "Masak", listOf("resep masakan mudah", "kuliner indonesia")),
        YtCategory("learn", "Belajar", listOf("tutorial belajar", "edukasi pelajaran")),
    )
}

/** Pemformat teks untuk kartu video. Murni (tanpa Android) supaya mudah dites. */
object YtFormat {
    /** 83 -> "1:23", 3725 -> "1:02:05". */
    fun duration(sec: Long): String {
        val s = sec.coerceAtLeast(0L)
        val h = s / 3600
        val m = (s % 3600) / 60
        val r = s % 60
        return if (h > 0) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, r)
        else String.format(java.util.Locale.ROOT, "%d:%02d", m, r)
    }

    /** 1_250_000 -> "1,3 jt x ditonton". Negatif = tidak diketahui (null). */
    fun views(n: Long): String? {
        if (n < 0L) return null
        val text = when {
            n >= 1_000_000_000L -> short(n / 1_000_000_000.0) + " M"
            n >= 1_000_000L -> short(n / 1_000_000.0) + " jt"
            n >= 1_000L -> short(n / 1_000.0) + " rb"
            else -> n.toString()
        }
        return "$text x ditonton"
    }

    /** Siaran langsung: jumlah penonton. Disingkat dengan cara yang sama. */
    fun watching(n: Long): String? = views(n)?.removeSuffix(" x ditonton")?.let { "$it menonton" }

    private fun short(v: Double): String {
        val rounded = Math.round(v * 10.0) / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString().replace('.', ',')
    }

    /** "Channel • 1,3 jt x ditonton • 2 minggu lalu"; bagian yang kosong dilewati. */
    fun meta(video: YtVideo): String {
        val parts = buildList {
            if (video.channel.isNotBlank()) add(video.channel)
            addAll(statParts(video))
        }
        return parts.joinToString(META_SEPARATOR)
    }

    /**
     * Seperti [meta] tanpa nama channel: "1,3 jt x ditonton • 2 minggu lalu". Dipakai kartu yang menampilkan nama channel
     * sebagai teks tersendiri yang bisa diketuk, dan halaman channel (semua videonya milik channel itu).
     */
    fun stats(video: YtVideo): String = statParts(video).joinToString(META_SEPARATOR)

    private const val META_SEPARATOR = " \u2022 "

    private fun statParts(video: YtVideo): List<String> = buildList {
        val count = if (video.isLive) watching(video.viewCount) else views(video.viewCount)
        if (count != null) add(count)
        video.uploadedText?.takeIf { it.isNotBlank() && !video.isLive }?.let { add(it) }
    }

    /** Huruf pertama nama channel untuk avatar bulat. */
    fun initial(channel: String): String =
        channel.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
}

/**
 * Sumber video untuk Beranda YouTube di Nobar. Memakai NewPipe (pencarian video YouTube biasa), tanpa akun.
 *
 * YouTube tidak memberi "beranda" tanpa login, jadi [home] dan tiap kategori dibuat dari beberapa pencarian paralel
 * yang digabung selang-seling. Halaman pertama di-cache [CACHE_MS] supaya membuka ulang Beranda terasa instan.
 */
object YtVideoFeed {
    private const val TAG = "VYORA-YtFeed"
    private const val CACHE_MS = 5 * 60 * 1000L
    private const val MAX_CACHE = 24
    private const val VIDEOS_FILTER = "videos"

    /** Kueri Beranda "Semua": campuran populer, musik, dan siaran langsung. */
    val HOME_QUERIES = listOf("trending indonesia hari ini", "video viral terbaru", "musik terbaru official video", "live streaming sekarang")

    private class Cached(val at: Long, val page: YtFeedPage)

    private val cache = LinkedHashMap<String, Cached>()
    private val initLock = Any()

    /** Avatar channel yang pernah terlihat, dipinjamkan ke video channel yang sama yang hasil pencariannya tanpa avatar. */
    private val avatarMemory = YtAvatars.Memory()

    /** Beranda "Semua". */
    suspend fun home(forceRefresh: Boolean = false): Result<YtFeedPage> = category(YtCategories.ALL, forceRefresh)

    /** Halaman pertama sebuah kategori ([YtCategories.ALL] = Beranda). */
    suspend fun category(cat: YtCategory, forceRefresh: Boolean = false): Result<YtFeedPage> {
        val queries = cat.queries.ifEmpty { HOME_QUERIES }
        return firstPage("cat:${cat.id}", queries, cat.liveOnly, forceRefresh)
    }

    /** Pencarian bebas oleh Host. */
    suspend fun search(query: String, forceRefresh: Boolean = false): Result<YtFeedPage> {
        val q = query.trim()
        if (q.isEmpty()) return Result.success(YtFeedPage(emptyList()))
        return firstPage("q:" + q.lowercase(), listOf(q), liveOnly = false, forceRefresh = forceRefresh)
    }

    /** Halaman berikutnya dari [page] (gabungan kueri pertama saja, supaya paginasi tetap sederhana). */
    suspend fun more(page: YtFeedPage): Result<YtFeedPage> = withContext(Dispatchers.IO) {
        val token = page.next
        val query = page.query
        if (token == null || query == null) return@withContext Result.success(YtFeedPage(emptyList()))
        try {
            ensureInit()
            val raw = searchBlocking(query, token)
            Result.success(raw.toPage(query, page.liveOnly))
        } catch (e: Exception) {
            Log.w(TAG, "More failed for '$query'", e)
            Result.failure(e)
        }
    }

    /** Saran pencarian saat mengetik; kosong kalau gagal. */
    suspend fun suggestions(query: String): List<String> = YouTubeClient.suggestions(query)

    fun clearCache() = synchronized(cache) { cache.clear() }

    private suspend fun firstPage(key: String, queries: List<String>, liveOnly: Boolean, forceRefresh: Boolean): Result<YtFeedPage> {
        if (!forceRefresh) cached(key)?.let { return Result.success(it) }
        return try {
            val page = coroutineScope {
                val jobs = queries.map { q -> q to async(Dispatchers.IO) { runCatching { ensureInit(); searchBlocking(q, null) } } }
                val results = jobs.map { (q, job) -> q to job.await() }
                val ok = results.mapNotNull { (q, r) -> r.getOrNull()?.let { q to it } }
                if (ok.isEmpty()) throw (results.firstOrNull()?.second?.exceptionOrNull() ?: IllegalStateException("Tidak ada hasil"))
                val lists = ok.map { (_, raw) -> raw.items.mapNotNull { toVideo(it) } }
                val merged = avatarMemory.fill(mergeFeeds(lists, liveOnly))
                // Paginasi mengikuti kueri pertama yang berhasil (kueri utama kategori).
                val primary = ok.first()
                YtFeedPage(merged, primary.second.next, primary.first, liveOnly)
            }
            store(key, page)
            Result.success(page)
        } catch (e: Exception) {
            Log.w(TAG, "First page failed for $key", e)
            Result.failure(e)
        }
    }

    private class RawResult(val items: List<StreamInfoItem>, val next: Page?)

    private fun searchBlocking(query: String, page: Page?): RawResult {
        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(query, listOf(VIDEOS_FILTER), "")
        return if (page == null) {
            val info = SearchInfo.getInfo(service, handler)
            RawResult(info.relatedItems.filterIsInstance<StreamInfoItem>(), info.nextPage)
        } else {
            val more = SearchInfo.getMoreItems(service, handler, page)
            RawResult(more.items.filterIsInstance<StreamInfoItem>(), more.nextPage)
        }
    }

    private fun RawResult.toPage(query: String, liveOnly: Boolean): YtFeedPage =
        YtFeedPage(avatarMemory.fill(mergeFeeds(listOf(items.mapNotNull { toVideo(it) }), liveOnly)), next, query, liveOnly)

    /** NewPipe baru diinisialisasi oleh [YouTubeClient]; ini jaga-jaga kalau Beranda / halaman channel dibuka lebih dulu. */
    internal fun ensureInit() {
        if (NewPipe.getDownloader() != null) return
        synchronized(initLock) {
            if (NewPipe.getDownloader() == null) NewPipe.init(OkHttpDownloader())
        }
    }

    /**
     * Video dari tab channel ([YtChannelFeed]). Item di tab channel tidak selalu membawa nama / foto pemiliknya, jadi
     * [channel], [channelId], dan [avatar] dari header channel menggantikan isi item (kalau [channel] kosong, nama dari
     * item tetap dipakai). Aturan buang (Shorts, jadwal tayang) sama dengan [toVideo].
     */
    internal fun channelVideo(item: StreamInfoItem, channel: String, channelId: String?, avatar: String?): YtVideo? =
        toVideo(item)?.let { v ->
            v.copy(
                channel = channel.ifBlank { v.channel },
                channelId = channelId ?: v.channelId,
                channelAvatar = avatar ?: v.channelAvatar,
            )
        }

    private fun toVideo(item: StreamInfoItem): YtVideo? {
        val url = item.url.orEmpty()
        if (url.contains("/shorts/")) return null
        val id = WatchSources.youtubeId(url) ?: return null
        val live = item.streamType == StreamType.LIVE_STREAM || item.streamType == StreamType.AUDIO_LIVE_STREAM
        val duration = if (live) 0L else item.duration.coerceAtLeast(0L)
        if (!live && duration == 0L) return null // pratinjau / jadwal tayang: belum bisa diputar
        return YtVideo(
            id = id,
            title = item.name.orEmpty().trim(),
            channel = item.uploaderName.orEmpty().removeSuffix(YouTubeConfig.TOPIC_SUFFIX).trim(),
            thumbnail = bestThumbnail(item) ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            durationSec = duration,
            isLive = live,
            viewCount = item.viewCount,
            uploadedText = item.textualUploadDate?.trim()?.takeIf { it.isNotEmpty() },
            channelId = YouTubeClient.channelIdOf(item.uploaderUrl),
            channelAvatar = bestAvatar(item),
        ).takeIf { it.title.isNotEmpty() }
    }

    /**
     * Foto profil channel dari hasil pencarian ([StreamInfoItem.getUploaderAvatars]). Dibungkus runCatching karena
     * ekstraktor bisa gagal membaca satu item; avatar yang hilang tidak boleh membuang videonya.
     */
    private fun bestAvatar(item: StreamInfoItem): String? = runCatching {
        YtAvatars.pick(item.uploaderAvatars.map { YtAvatars.Candidate(it.url, it.height, it.width) })
    }.getOrNull()

    private fun bestThumbnail(item: StreamInfoItem): String? =
        item.thumbnails.filter { it.url.isNotBlank() }.let { all ->
            all.filter { it.height > 0 }.maxByOrNull { it.height }?.url ?: all.firstOrNull()?.url
        }

    /**
     * Gabungkan beberapa daftar selang-seling (satu dari tiap daftar, bergiliran), buang duplikat id,
     * lalu kalau [liveOnly] sisakan siaran langsung saja. Pada kategori biasa siaran langsung tetap ikut di urutannya.
     */
    internal fun mergeFeeds(lists: List<List<YtVideo>>, liveOnly: Boolean): List<YtVideo> {
        val out = ArrayList<YtVideo>()
        val seen = HashSet<String>()
        val longest = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) {
            for (list in lists) {
                val v = list.getOrNull(i) ?: continue
                if (liveOnly && !v.isLive) continue
                if (seen.add(v.id)) out += v
            }
        }
        return out
    }

    private fun cached(key: String): YtFeedPage? = synchronized(cache) {
        val hit = cache[key] ?: return null
        if (System.currentTimeMillis() - hit.at > CACHE_MS) {
            cache.remove(key)
            null
        } else hit.page
    }

    private fun store(key: String, page: YtFeedPage) = synchronized(cache) {
        cache.remove(key)
        cache[key] = Cached(System.currentTimeMillis(), page)
        while (cache.size > MAX_CACHE) cache.remove(cache.keys.first())
    }
}
