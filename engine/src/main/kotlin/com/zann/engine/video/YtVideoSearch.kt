package com.zann.engine.video

import com.zann.engine.json.at
import com.zann.engine.json.asObject
import com.zann.engine.json.findAll
import com.zann.engine.json.findFirst
import com.zann.engine.json.items
import com.zann.engine.json.str
import com.zann.engine.json.text
import com.zann.engine.net.Clients
import com.zann.engine.net.InnerTube
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put

/** One video of the YouTube website, as shown in the Nobar picker. */
data class YtVideoCard(
    val id: String,
    val title: String,
    val channel: String,
    val channelAvatar: String?,
    val thumbnail: String,
    /** "12:34", or null for a live stream. */
    val duration: String?,
    /** "1,3 jt x ditonton" (YouTube's own wording). */
    val views: String?,
    /** "2 hari yang lalu". */
    val published: String?,
    val live: Boolean,
)

data class YtVideoPage(
    val videos: List<YtVideoCard>,
    /** Token for the next page, null when YouTube has no more. */
    val continuation: String?,
)

/**
 * Searches videos on the YouTube website (not YouTube Music), so every kind of video can be picked for Nobar: gaming, news,
 * sport, films... Shorts and not-yet-started premieres are left out because they cannot be played together.
 */
class YtVideoSearch(private val tube: InnerTube) {
    suspend fun search(query: String, liveOnly: Boolean = false): YtVideoPage =
        parse(
            tube.call(Clients.WEB, "search", withLogin = false) {
                put("query", query)
                put("params", if (liveOnly) LIVE_ONLY else VIDEOS_ONLY)
            },
        )

    suspend fun more(continuation: String): YtVideoPage =
        parse(tube.call(Clients.WEB, "search", withLogin = false) { put("continuation", continuation) })

    private fun parse(root: JsonObject): YtVideoPage {
        val videos = ArrayList<YtVideoCard>()
        val seen = HashSet<String>()
        for (node in root.findAll("videoRenderer")) {
            val card = card(node) ?: continue
            if (seen.add(card.id)) videos += card
        }
        val token = root.findFirst("continuationCommand").at("token").str()
        return YtVideoPage(videos, token)
    }

    private fun card(v: JsonElement): YtVideoCard? {
        val o = v.asObject() ?: return null
        val id = o["videoId"].str() ?: return null
        val title = o["title"].text()?.takeIf { it.isNotBlank() } ?: return null
        val length = o["lengthText"].text()
        val live = o["badges"].items().any { it.at("metadataBadgeRenderer", "style").str()?.contains("LIVE") == true } ||
            o["thumbnailOverlays"].items().any { it.at("thumbnailOverlayTimeStatusRenderer", "style").str() == "LIVE" }
        // A premiere that has not started has neither a length nor a live badge.
        if (length == null && !live) return null
        val channel = (o["ownerText"].text() ?: o["longBylineText"].text()).orEmpty()
        val avatar =
            o.at("channelThumbnailSupportedRenderers", "channelThumbnailWithLinkRenderer", "thumbnail", "thumbnails", 0, "url").str()
                ?.let { if (it.startsWith("//")) "https:$it" else it }
        return YtVideoCard(
            id = id,
            title = title,
            channel = channel,
            channelAvatar = avatar,
            thumbnail = "https://i.ytimg.com/vi/$id/mqdefault.jpg",
            duration = if (live) null else length,
            views = o["viewCountText"].text(),
            published = o["publishedTimeText"].text(),
            live = live,
        )
    }

    private companion object {
        /** Search filter "Type: Video" / "Live", as the website sends them. */
        const val VIDEOS_ONLY = "EgIQAQ=="
        const val LIVE_ONLY = "EgJAAQ=="
    }
}
