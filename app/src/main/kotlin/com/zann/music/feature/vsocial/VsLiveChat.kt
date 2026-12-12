package com.zann.music.feature.vsocial

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zann.music.R
import com.zann.music.graph
import com.zann.music.ui.theme.LocalPalette
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Satu pesan live chat YouTube. [amount] terisi untuk Super Chat. */
internal data class LiveChatLine(val id: String, val author: String, val text: String, val amount: String? = null)

internal class LiveChatPage(val lines: List<LiveChatLine>, val continuation: String?, val waitMs: Long)

/** Live chat YouTube (hanya baca) lewat API internal situs YouTube, tanpa login. Fungsi jaringan memblokir (pakai IO). */
internal object YtLiveChat {
    private const val API = "https://www.youtube.com/youtubei/v1/"
    private const val VERSION = "2.20250101.00.00"
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    @Throws(IOException::class)
    fun open(http: OkHttpClient, videoId: String): String? {
        val conts = parse(post(http, "next", "videoId", videoId))
            .optJSONObject("contents")?.optJSONObject("twoColumnWatchNextResults")?.optJSONObject("conversationBar")
            ?.optJSONObject("liveChatRenderer")?.optJSONArray("continuations") ?: return null
        for (i in 0 until conts.length()) {
            conts.optJSONObject(i)?.optJSONObject("reloadContinuationData")?.optString("continuation")?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return null
    }

    @Throws(IOException::class)
    fun next(http: OkHttpClient, continuation: String): LiveChatPage {
        val chat = parse(post(http, "live_chat/get_live_chat", "continuation", continuation))
            .optJSONObject("continuationContents")?.optJSONObject("liveChatContinuation") ?: return LiveChatPage(emptyList(), null, 5_000L)
        var token: String? = null
        var wait = 5_000L
        val conts = chat.optJSONArray("continuations") ?: JSONArray()
        for (i in 0 until conts.length()) {
            val c = conts.optJSONObject(i) ?: continue
            val d = c.optJSONObject("invalidationContinuationData") ?: c.optJSONObject("timedContinuationData") ?: c.optJSONObject("reloadContinuationData") ?: continue
            token = d.optString("continuation").takeIf { it.isNotEmpty() } ?: continue
            wait = d.optLong("timeoutMs", wait)
            break
        }
        val actions = chat.optJSONArray("actions") ?: JSONArray()
        val lines = (0 until actions.length()).mapNotNull { i ->
            val item = actions.optJSONObject(i)?.optJSONObject("addChatItemAction")?.optJSONObject("item") ?: return@mapNotNull null
            val r = item.optJSONObject("liveChatTextMessageRenderer") ?: item.optJSONObject("liveChatPaidMessageRenderer") ?: return@mapNotNull null
            val id = r.optString("id").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val runs = r.optJSONObject("message")?.optJSONArray("runs") ?: JSONArray()
            val text = (0 until runs.length()).joinToString("") { k ->
                val run = runs.optJSONObject(k)
                run?.optString("text")?.takeIf { it.isNotEmpty() } ?: emoji(run?.optJSONObject("emoji"))
            }
            val amount = r.optJSONObject("purchaseAmountText")?.optString("simpleText")?.takeIf { it.isNotEmpty() }
            if (text.isBlank() && amount == null) return@mapNotNull null
            LiveChatLine(id, r.optJSONObject("authorName")?.optString("simpleText").orEmpty(), text, amount)
        }
        return LiveChatPage(lines, token, wait.coerceIn(1_500L, 8_000L))
    }

    private fun emoji(e: JSONObject?): String {
        if (e == null) return ""
        return if (e.optBoolean("isCustomEmoji")) e.optJSONArray("shortcuts")?.optString(0).orEmpty() else e.optString("emojiId")
    }

    private fun parse(json: String): JSONObject = try { JSONObject(json) } catch (e: Exception) { throw IOException("Jawaban live chat tidak terbaca", e) }

    private fun post(http: OkHttpClient, endpoint: String, key: String, value: String): String {
        val body = JSONObject()
            .put("context", JSONObject().put("client", JSONObject().put("clientName", "WEB").put("clientVersion", VERSION).put("hl", "id").put("gl", "ID")))
            .put(key, value).toString()
        val request = Request.Builder()
            .url("$API$endpoint?prettyPrint=false")
            .header("User-Agent", UA).header("Origin", "https://www.youtube.com").header("Cookie", "SOCS=CAI")
            .header("X-YouTube-Client-Name", "1").header("X-YouTube-Client-Version", VERSION)
            .post(body.toRequestBody("application/json".toMediaType())).build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Live chat HTTP ${r.code}")
            return r.body?.string().orEmpty()
        }
    }
}

/** Keadaan live chat yang dibaca UI. [note] berisi id string kalau chat tidak tersedia, berakhir, atau gagal. */
internal class LiveChat {
    var lines by mutableStateOf<List<LiveChatLine>>(emptyList())
    var note by mutableStateOf<Int?>(null)
    var attempt by mutableIntStateOf(0)
}

/** Mengambil live chat [videoId] selama [enabled]; berhenti meminta saat tidak dipakai lagi. */
@Composable
internal fun rememberLiveChat(videoId: String?, enabled: Boolean): LiveChat {
    val http = LocalContext.current.graph.http
    val chat = remember(videoId) { LiveChat() }
    LaunchedEffect(videoId, enabled, chat.attempt) {
        if (videoId == null || !enabled) return@LaunchedEffect
        chat.note = null
        var failures = 0
        var token: String? = null
        var opened = false
        while (true) {
            try {
                if (!opened) {
                    token = withContext(Dispatchers.IO) { YtLiveChat.open(http, videoId) }
                    opened = true
                    if (token == null) { chat.note = R.string.vs_lc_none; break }
                }
                val current = token ?: break
                val page = withContext(Dispatchers.IO) { YtLiveChat.next(http, current) }
                failures = 0
                if (page.lines.isNotEmpty()) chat.lines = (chat.lines + page.lines).distinctBy { it.id }.takeLast(200)
                token = page.continuation
                if (token == null) { chat.note = R.string.vs_lc_ended; break }
                delay(page.waitMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures++
                if (failures >= 3) { chat.note = R.string.vs_lc_failed; break }
                delay(3_000L)
            }
        }
    }
    return chat
}

/** Tab live chat YouTube di room: pesan terbaru di bawah. */
@Composable
internal fun VsLiveChatPanel(videoId: String?, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val chat = rememberLiveChat(videoId, enabled = true)
    val lines = chat.lines
    if (lines.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val note = chat.note
            if (note == null) CircularProgressIndicator(Modifier.size(28.dp), color = p.accent)
            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(note), color = p.muted, fontSize = 14.sp)
                Pill(stringResource(R.string.nb_retry)) { chat.attempt++ }
            }
        }
        return
    }
    LazyColumn(
        modifier.fillMaxSize(), reverseLayout = true,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(lines.asReversed(), key = { it.id }) { line ->
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = p.muted, fontWeight = FontWeight.Bold)) { append(line.author) }
                    append("  ")
                    if (line.amount != null) withStyle(SpanStyle(color = p.accent, fontWeight = FontWeight.Bold)) { append("[${line.amount}] ") }
                    append(line.text)
                },
                color = p.text, fontSize = 13.sp, lineHeight = 18.sp,
            )
        }
    }
}
