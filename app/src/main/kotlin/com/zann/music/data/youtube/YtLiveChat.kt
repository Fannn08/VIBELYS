package com.zann.music.data.youtube

import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper

/** Satu pesan live chat. [amount] terisi untuk Super Chat. */
data class LiveChatLine(val id: String, val author: String, val text: String, val amount: String? = null)

/** Satu halaman live chat: pesan baru, token berikutnya (null = chat selesai), dan jeda sebelum meminta lagi. */
data class LiveChatPage(val lines: List<LiveChatLine>, val continuation: String?, val waitMs: Long)

/**
 * Live chat YouTube (hanya baca) lewat API internal yang dipakai situs YouTube. Tanpa login.
 * NewPipe tidak menyediakan live chat, jadi jawabannya diurai di sini. Semua fungsi jaringan memblokir (pakai IO).
 */
object YtLiveChat {
    private const val API = "https://www.youtube.com/youtubei/v1/"
    private const val FALLBACK_VERSION = "2.20250101.00.00"

    private val client by lazy { com.zann.music.core.Http.with(10L, 15L) }

    /** Token awal live chat untuk [videoId]; null kalau video ini tidak punya live chat. */
    @Throws(IOException::class)
    fun open(videoId: String): String? = parseOpen(post("next", "videoId", videoId))

    @Throws(IOException::class)
    fun next(continuation: String): LiveChatPage = parsePage(post("live_chat/get_live_chat", "continuation", continuation))

    private fun post(endpoint: String, key: String, value: String): String {
        val version = runCatching { YoutubeParsingHelper.getClientVersion() }.getOrDefault(FALLBACK_VERSION)
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", version)
                    put("hl", "id")
                    put("gl", "ID")
                }
            }
            put(key, value)
        }.toString()
        val request = Request.Builder()
            .url("$API$endpoint?prettyPrint=false")
            .header("User-Agent", YouTubeConfig.BROWSER_USER_AGENT)
            .header("Origin", YouTubeConfig.WEB_ORIGIN)
            .header("Cookie", "SOCS=CAI")
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", version)
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Live chat HTTP ${response.code}")
            return response.body?.string().orEmpty()
        }
    }

    internal fun parseOpen(json: String): String? {
        val continuations = parse(json)
            .get("contents").get("twoColumnWatchNextResults").get("conversationBar")
            .get("liveChatRenderer").get("continuations")
        return continuations.items().firstNotNullOfOrNull { it.get("reloadContinuationData").get("continuation").text() }
    }

    internal fun parsePage(json: String): LiveChatPage {
        val chat = parse(json).get("continuationContents").get("liveChatContinuation")
        var token: String? = null
        var wait = 5_000L
        for (c in chat.get("continuations").items()) {
            val data = c.get("invalidationContinuationData") ?: c.get("timedContinuationData") ?: c.get("reloadContinuationData")
            token = data.get("continuation").text() ?: continue
            wait = data.get("timeoutMs").text()?.toLongOrNull() ?: wait
            break
        }
        val lines = chat.get("actions").items().mapNotNull { action ->
            val item = action.get("addChatItemAction").get("item")
            val r = item.get("liveChatTextMessageRenderer") ?: item.get("liveChatPaidMessageRenderer")
                ?: return@mapNotNull null
            val id = r.get("id").text() ?: return@mapNotNull null
            val text = r.get("message").get("runs").items().joinToString("") { run ->
                run.get("text").text() ?: emojiText(run.get("emoji"))
            }
            val amount = r.get("purchaseAmountText").get("simpleText").text()
            if (text.isBlank() && amount == null) return@mapNotNull null
            LiveChatLine(id, r.get("authorName").get("simpleText").text().orEmpty(), text, amount)
        }
        // Jeda dibatasi supaya tidak membanjiri server dan chat tidak terasa macet.
        return LiveChatPage(lines, token, wait.coerceIn(1_500L, 8_000L))
    }

    /** Emoji biasa memakai karakter aslinya; emoji khusus channel memakai kode pendeknya (":nama:"). */
    private fun emojiText(emoji: JsonElement?): String {
        if (emoji == null) return ""
        val custom = emoji.get("isCustomEmoji").text() == "true"
        return if (custom) emoji.get("shortcuts").items().firstOrNull().text().orEmpty()
        else emoji.get("emojiId").text().orEmpty()
    }

    private fun parse(json: String): JsonElement =
        runCatching { Json.parseToJsonElement(json) }.getOrElse { throw IOException("Jawaban live chat tidak terbaca", it) }

    private fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
    private fun JsonElement?.items(): List<JsonElement> = (this as? JsonArray) ?: emptyList()
    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.content
}
