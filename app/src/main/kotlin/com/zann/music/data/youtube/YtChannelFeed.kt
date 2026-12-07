package com.zann.music.data.youtube

import android.util.Log
import com.zann.music.data.room.watch.WatchSources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/**
 * Satu halaman video channel. [videos] = video halaman ini saja. [next] null = sudah habis. [tab] = tab "Video" milik
 * channel, dibutuhkan [YtChannelFeed.more] untuk halaman berikutnya; null kalau channel tidak punya tab Video.
 */
data class YtChannelPage(
    val header: YtChannelHeader,
    val videos: List<YtVideo>,
    val next: Page? = null,
    val tab: ListLinkHandler? = null,
)

/**
 * Video milik satu channel YouTube lewat ekstraktor channel NewPipe ([ChannelInfo] untuk header + daftar tab,
 * [ChannelTabInfo] untuk isi tab "Video"). Tanpa akun. Halaman pertama di-cache [CACHE_MS] supaya membuka ulang channel
 * yang sama terasa instan.
 *
 * Item di tab channel tidak selalu membawa nama / foto pemilik, jadi nama, id, dan foto channel dari header-lah yang
 * dipakai untuk semua videonya. Dengan begitu video yang dipilih dari halaman channel membawa judul, nama channel, dan foto
 * channel yang lengkap ke seluruh anggota room.
 */
object YtChannelFeed {
    private const val TAG = "VYORA-YtChannel"
    private const val CACHE_MS = 5 * 60 * 1000L
    private const val MAX_CACHE = 12

    private class Cached(val at: Long, val page: YtChannelPage)

    private val cache = LinkedHashMap<String, Cached>()

    /**
     * Header + halaman pertama video channel [channelId]. Channel tanpa tab Video (mis. channel "- Topic") menghasilkan
     * daftar kosong, bukan galat.
     */
    suspend fun open(channelId: String, forceRefresh: Boolean = false): Result<YtChannelPage> = withContext(Dispatchers.IO) {
        val url = YtChannelRefs.url(channelId)
            ?: return@withContext Result.failure(IllegalArgumentException("Id channel tidak valid"))
        if (!forceRefresh) cached(channelId)?.let { return@withContext Result.success(it) }
        try {
            YtVideoFeed.ensureInit()
            val service = ServiceList.YouTube
            val info = ChannelInfo.getInfo(service, url)
            val header = YtChannelHeader(
                id = channelId,
                name = info.name.orEmpty().removeSuffix(YouTubeConfig.TOPIC_SUFFIX).trim(),
                avatar = runCatching {
                    YtAvatars.pick(info.avatars.map { YtAvatars.Candidate(it.url, it.height, it.width) })
                }.getOrNull(),
                subscribers = runCatching { info.subscriberCount }.getOrDefault(-1L),
            )
            val tab = info.tabs.firstOrNull { it.contentFilters.contains(ChannelTabs.VIDEOS) }
            val page = if (tab == null) {
                YtChannelPage(header, emptyList())
            } else {
                val first = ChannelTabInfo.getInfo(service, tab)
                YtChannelPage(
                    header = header,
                    videos = toVideos(first.relatedItems.filterIsInstance<StreamInfoItem>(), header),
                    next = first.nextPage,
                    tab = tab,
                )
            }
            store(channelId, page)
            Result.success(page)
        } catch (e: Exception) {
            Log.w(TAG, "Open channel failed for $channelId", e)
            Result.failure(e)
        }
    }

    /** Halaman berikutnya dari [page]; [YtChannelPage.videos] hanya berisi video baru. */
    suspend fun more(page: YtChannelPage): Result<YtChannelPage> = withContext(Dispatchers.IO) {
        val tab = page.tab
        val token = page.next
        if (tab == null || token == null) return@withContext Result.success(page.copy(videos = emptyList(), next = null))
        try {
            YtVideoFeed.ensureInit()
            val more = ChannelTabInfo.getMoreItems(ServiceList.YouTube, tab, token)
            val items = more.items.filterIsInstance<StreamInfoItem>()
            Result.success(YtChannelPage(page.header, toVideos(items, page.header), more.nextPage, tab))
        } catch (e: Exception) {
            Log.w(TAG, "More channel videos failed for ${page.header.id}", e)
            Result.failure(e)
        }
    }

    /**
     * Id channel pemilik [videoId], dari ekstraksi yang sama dengan pemutar (biasanya sudah ada di cache, jadi tanpa
     * permintaan jaringan baru untuk video yang sedang diputar nobar). Null kalau tidak diketahui / gagal.
     */
    suspend fun resolveId(videoId: String?): String? {
        val id = videoId?.let { WatchSources.youtubeId(it) } ?: return null
        return withContext(Dispatchers.IO) {
            runCatching { StreamResolver.uploaderOf(id)?.channelId }.getOrNull()?.takeIf { YtChannelRefs.isValidId(it) }
        }
    }

    fun clearCache() = synchronized(cache) { cache.clear() }

    private fun toVideos(items: List<StreamInfoItem>, header: YtChannelHeader): List<YtVideo> {
        val seen = HashSet<String>()
        return items.mapNotNull { YtVideoFeed.channelVideo(it, header.name, header.id, header.avatar) }.filter { seen.add(it.id) }
    }

    private fun cached(id: String): YtChannelPage? = synchronized(cache) {
        val hit = cache[id] ?: return null
        if (System.currentTimeMillis() - hit.at > CACHE_MS) {
            cache.remove(id)
            null
        } else hit.page
    }

    private fun store(id: String, page: YtChannelPage) = synchronized(cache) {
        cache.remove(id)
        cache[id] = Cached(System.currentTimeMillis(), page)
        while (cache.size > MAX_CACHE) cache.remove(cache.keys.first())
    }
}
