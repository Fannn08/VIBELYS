package com.zann.music.feature.vsocial

import java.io.IOException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

internal data class YtItem(
    val videoId: String, val title: String, val thumb: String, val meta: String, val length: String,
    val channel: String, val channelId: String?, val avatar: String?,
)

internal class YtPage(val items: List<YtItem>, val next: String?, val title: String? = null, val avatar: String? = null)

/** Data langsung dari youtube.com (API WEB situsnya), tanpa login dan tanpa library tambahan. Panggil di IO. */
internal object YtWeb {
    private const val VERSION = "2.20250101.00.00"
    private const val VIDEOS_TAB = "EgZ2aWRlb3PyBgQKAjoA"
    private const val ONLY_VIDEOS = "EgIQAQ%3D%3D"
    private const val ONLY_LIVE = "EgJAAQ%3D%3D"

    fun search(http: OkHttpClient, query: String, live: Boolean): YtPage =
        parse(post(http, "search") { put("query", query); put("params", if (live) ONLY_LIVE else ONLY_VIDEOS) })

    /** Tab "Video" channel: seluruh unggahan, halaman demi halaman. */
    fun channel(http: OkHttpClient, id: String, name: String): YtPage {
        val json = post(http, "browse") { put("browseId", id); put("params", VIDEOS_TAB) }
        val meta = json.optJSONObject("metadata")?.optJSONObject("channelMetadataRenderer")
        val title = meta?.optString("title")?.takeIf { it.isNotEmpty() } ?: name
        val avatar = meta?.optJSONObject("avatar")?.let(::image)
        val page = parse(json)
        return YtPage(page.items.map { it.copy(channel = title, channelId = id, avatar = avatar) }, page.next, title, avatar)
    }

    fun more(http: OkHttpClient, endpoint: String, token: String): YtPage =
        parse(post(http, endpoint) { put("continuation", token) })

    private fun post(http: OkHttpClient, endpoint: String, extra: JSONObject.() -> Unit): JSONObject {
        val client = JSONObject().put("clientName", "WEB").put("clientVersion", VERSION).put("hl", "id").put("gl", "ID")
        val body = JSONObject().put("context", JSONObject().put("client", client)).apply(extra).toString()
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
            .header("Origin", "https://www.youtube.com").header("Cookie", "SOCS=CAI")
            .header("X-YouTube-Client-Name", "1").header("X-YouTube-Client-Version", VERSION)
            .post(body.toRequestBody("application/json".toMediaType())).build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("YouTube HTTP ${r.code}")
            return JSONObject(r.body?.string().orEmpty())
        }
    }

    /** Jalan ke seluruh pohon JSON: tata letak YouTube sering berubah, jadi yang dicari hanya jenis rendernya. */
    private fun parse(root: JSONObject): YtPage {
        val items = mutableListOf<YtItem>()
        var next: String? = null
        fun walk(node: Any?) {
            if (node is JSONArray) for (i in 0 until node.length()) walk(node.opt(i))
            if (node !is JSONObject) return
            for (key in node.keys()) {
                val child = node.opt(key)
                val o = child as? JSONObject
                when {
                    o != null && (key == "videoRenderer" || key == "gridVideoRenderer") -> video(o)?.let(items::add)
                    o != null && key == "lockupViewModel" -> lockup(o)?.let(items::add)
                    o != null && key == "continuationItemRenderer" ->
                        o.optJSONObject("continuationEndpoint")?.optJSONObject("continuationCommand")?.optString("token")
                            ?.takeIf { it.isNotEmpty() }?.let { next = it }
                    else -> walk(child)
                }
            }
        }
        walk(root)
        return YtPage(items.distinctBy { it.videoId }, next)
    }

    private fun text(o: JSONObject?): String {
        if (o == null) return ""
        o.optString("simpleText").takeIf { it.isNotEmpty() }?.let { return it }
        o.optString("content").takeIf { it.isNotEmpty() }?.let { return it }
        val runs = o.optJSONArray("runs") ?: return ""
        return (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() }
    }

    /** Gambar terbesar dari daftar "thumbnails" atau "sources" di mana pun di dalam [o]. */
    private fun image(o: JSONObject): String? {
        for (key in listOf("thumbnails", "sources")) {
            val list = o.optJSONArray(key) ?: continue
            val url = list.optJSONObject(list.length() - 1)?.optString("url").orEmpty()
            if (url.isNotEmpty()) return if (url.startsWith("//")) "https:$url" else url
        }
        for (key in o.keys()) (o.opt(key) as? JSONObject)?.let { child -> image(child)?.let { return it } }
        return null
    }

    private fun thumbOf(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    private fun video(o: JSONObject): YtItem? {
        val id = o.optString("videoId").takeIf { it.isNotEmpty() } ?: return null
        val owner = o.optJSONObject("ownerText") ?: o.optJSONObject("shortBylineText")
        val channelId = owner?.optJSONArray("runs")?.optJSONObject(0)?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")?.optString("browseId")?.takeIf { it.startsWith("UC") }
        val meta = listOf(text(o.optJSONObject("shortViewCountText")), text(o.optJSONObject("publishedTimeText")))
            .filter { it.isNotEmpty() }.joinToString(" \u00B7 ")
        return YtItem(
            id, text(o.optJSONObject("title")), thumbOf(id), meta, text(o.optJSONObject("lengthText")),
            text(owner), channelId, o.optJSONObject("channelThumbnailSupportedRenderers")?.let(::image),
        )
    }

    private fun lockup(o: JSONObject): YtItem? {
        if (o.optString("contentType") != "LOCKUP_CONTENT_TYPE_VIDEO") return null
        val id = o.optString("contentId").takeIf { it.isNotEmpty() } ?: return null
        val meta = o.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel") ?: return null
        val rows = meta.optJSONObject("metadata")?.optJSONObject("contentMetadataViewModel")?.optJSONArray("metadataRows")
        val parts = (0 until (rows?.length() ?: 0)).flatMap { i ->
            val list = rows?.optJSONObject(i)?.optJSONArray("metadataParts") ?: JSONArray()
            (0 until list.length()).map { text(list.optJSONObject(it)?.optJSONObject("text")) }
        }.filter { it.isNotEmpty() }
        return YtItem(id, text(meta.optJSONObject("title")), thumbOf(id), parts.joinToString(" \u00B7 "), "", "", null, null)
    }
}
