package com.zann.music.data.youtube

import com.zann.music.data.account.AccountStore
import com.zann.music.data.account.InnerTubeAuth
import com.zann.music.data.account.InnerTubeParser
import com.zann.music.data.youtube.YouTubeClient.RadioCursor
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Radio lewat YouTube Music sendiri (endpoint `youtubei/v1/next`, klien WEB_REMIX), cara yang sama dengan src-final
 * (YouTube.next dengan playlistId "RDAMVM<id>"). Kalau kamu sudah masuk akun YouTube, permintaan membawa sesi itu
 * sehingga radionya dipersonalisasi; kalau belum atau sesinya habis, dipakai permintaan anonim.
 */
object YtMusicRadio {
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private const val RADIO_PREFIX = "RDAMVM"
    private const val AUDIO_ONLY_TYPE = "MUSIC_VIDEO_TYPE_ATV"
    private const val ARTIST_PAGE = "MUSIC_PAGE_TYPE_ARTIST"
    private const val SEPARATOR = " • "
    private const val MAX_SONG_SEC = 15L * 60

    private val client = com.zann.music.core.Http.with(
        YouTubeConfig.CONNECT_TIMEOUT_SEC, YouTubeConfig.READ_TIMEOUT_SEC,
    )

    /** Halaman pertama radio lagu [videoId], dengan petunjuk untuk halaman berikutnya. */
    suspend fun first(videoId: String): Result<YouTubeClient.RadioPage> = runCatching {
        val radioId = RADIO_PREFIX + videoId
        var used = RadioCursor(videoId, radioId)
        var panel = panelOf(call(used)) ?: throw IOException("Tidak ada playlistPanel")
        var songs = songsOf(panel)

        // "Automix": YouTube sering hanya memberi pratinjau di ujung daftar; ikuti ke daftar sebenarnya.
        automixOf(panel)?.let { (playlistId, params) ->
            val follow = RadioCursor(videoId, playlistId, params)
            val followPanel = runCatching { panelOf(call(follow)) }.getOrNull()
            if (followPanel != null) {
                val extra = songsOf(followPanel)
                if (extra.isNotEmpty()) {
                    songs = songs + extra.filter { e -> songs.none { it.id == e.id } }
                    panel = followPanel
                    used = follow
                }
            }
        }
        // Sesi anonim kadang hanya mengembalikan lagu itu sendiri: coba videoId polos.
        if (songs.count { it.id != videoId } == 0) {
            val bare = RadioCursor(videoId, null)
            val barePanel = runCatching { panelOf(call(bare)) }.getOrNull()
            if (barePanel != null) {
                val bareSongs = songsOf(barePanel)
                if (bareSongs.count { it.id != videoId } > 0) {
                    songs = bareSongs
                    panel = barePanel
                    used = bare
                }
            }
        }
        finish(videoId, songs, panel, used)
    }

    /** Halaman radio berikutnya dari petunjuk [cursor] (harus punya token). */
    suspend fun more(cursor: RadioCursor): Result<YouTubeClient.RadioPage> = runCatching {
        val token = cursor.token ?: throw IOException("Tidak ada token lanjutan")
        val panel = panelOf(call(cursor, token)) ?: throw IOException("Tidak ada playlistPanel")
        finish(cursor.videoId, songsOf(panel), panel, cursor)
    }

    private fun finish(videoId: String, songs: List<SimpleItem>, panel: JSONObject, used: RadioCursor): YouTubeClient.RadioPage {
        val token = tokenOf(panel)
        val clean = songs
            .filter { it.id != videoId && it.duration in 1..MAX_SONG_SEC }
            .distinctBy { it.id }
        return YouTubeClient.RadioPage(clean, token?.let { used.copy(token = it) }, curated = true)
    }

    // ---- permintaan --------------------------------------------------------------------------------------------

    private suspend fun call(cursor: RadioCursor, continuation: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject().put("context", context())
        cursor.videoId.takeIf { it.isNotBlank() }?.let { body.put("videoId", it) }
        cursor.playlistId?.let { body.put("playlistId", it) }
        cursor.params?.let { body.put("params", it) }
        continuation?.let { body.put("continuation", it) }

        val cookie = AccountStore.cookie()?.takeIf { InnerTubeAuth.hasSession(it) }
        if (cookie != null) {
            try {
                return@withContext send(body, cookie)
            } catch (e: ExpiredSession) {
                // sesi habis: lanjut anonim, radio tetap jalan
            }
        }
        send(body, null)
    }

    private class ExpiredSession : IOException("session expired")

    private fun send(body: JSONObject, cookie: String?): JSONObject {
        val request = Request.Builder()
            .url(YouTubeConfig.INNERTUBE_BASE + "next?prettyPrint=false")
            .post(body.toString().toRequestBody(JSON))
            .header("User-Agent", YouTubeConfig.BROWSER_USER_AGENT)
            .header("Origin", YouTubeConfig.MUSIC_ORIGIN)
            .header("X-Origin", YouTubeConfig.MUSIC_ORIGIN)
            .header("Referer", YouTubeConfig.MUSIC_ORIGIN + "/")
            .header("X-YouTube-Client-Name", YouTubeConfig.MUSIC_CLIENT_ID)
            .header("X-YouTube-Client-Version", YouTubeConfig.MUSIC_CLIENT_VERSION)
            .apply {
                if (cookie != null) {
                    header("Cookie", cookie)
                    header("X-Goog-AuthUser", (AccountStore.account.value?.authUser ?: 0).toString())
                    InnerTubeAuth.authorization(cookie)?.let { header("Authorization", it) }
                }
            }
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (cookie != null && (response.code == 401 || response.code == 403)) throw ExpiredSession()
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} on next")
            return runCatching { JSONObject(text) }.getOrElse { throw IOException("Bad JSON from next") }
        }
    }

    private fun context(): JSONObject {
        val locale = Locale.getDefault()
        return JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", YouTubeConfig.MUSIC_CLIENT_NAME)
                .put("clientVersion", YouTubeConfig.MUSIC_CLIENT_VERSION)
                .put("hl", locale.language.ifBlank { "en" })
                .put("gl", locale.country.ifBlank { "US" }),
        )
    }

    // ---- membaca jawaban -----------------------------------------------------------------------------------------

    internal fun panelOf(root: JSONObject): JSONObject? =
        InnerTubeParser.findAll(root, "playlistPanelContinuation").firstOrNull()
            ?: InnerTubeParser.findAll(root, "playlistPanelRenderer").firstOrNull()

    internal fun tokenOf(panel: JSONObject): String? {
        val list = panel.optJSONArray("continuations") ?: return null
        for (i in 0 until list.length()) {
            val c = list.optJSONObject(i) ?: continue
            for (key in listOf("nextRadioContinuationData", "nextContinuationData")) {
                c.optJSONObject(key)?.optString("continuation")?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return null
    }

    internal fun automixOf(panel: JSONObject): Pair<String, String?>? {
        val contents = panel.optJSONArray("contents") ?: return null
        val last = contents.optJSONObject(contents.length() - 1) ?: return null
        val endpoint = last.optJSONObject("automixPreviewVideoRenderer")
            ?.optJSONObject("content")?.optJSONObject("automixPlaylistVideoRenderer")
            ?.optJSONObject("navigationEndpoint")?.optJSONObject("watchPlaylistEndpoint") ?: return null
        val playlistId = endpoint.optString("playlistId").takeIf { it.isNotBlank() } ?: return null
        return playlistId to endpoint.optString("params").takeIf { it.isNotBlank() }
    }

    internal fun songsOf(panel: JSONObject): List<SimpleItem> {
        val contents = panel.optJSONArray("contents") ?: return emptyList()
        val out = ArrayList<SimpleItem>()
        for (i in 0 until contents.length()) {
            val entry = contents.optJSONObject(i) ?: continue
            // Lagu katalog ("primaryRenderer") diutamakan atas versi video-nya ("counterpart").
            val renderer = entry.optJSONObject("playlistPanelVideoRenderer")
                ?: entry.optJSONObject("playlistPanelVideoWrapperRenderer")
                    ?.optJSONObject("primaryRenderer")?.optJSONObject("playlistPanelVideoRenderer")
                ?: continue
            songOf(renderer)?.let { out += it }
        }
        return out
    }

    private fun songOf(r: JSONObject): SimpleItem? {
        if (r.has("unplayableText")) return null
        val videoId = r.optString("videoId").takeIf { it.isNotBlank() } ?: return null
        val title = InnerTubeParser.text(r.optJSONObject("title"))?.takeIf { it.isNotBlank() } ?: return null

        val runs = r.optJSONObject("longBylineText")?.optJSONArray("runs") ?: JSONArray()
        val artistParts = ArrayList<String>()
        var artistId: String? = null
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text")
            if (text == SEPARATOR) break
            artistParts += text
            val browse = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            val id = browse?.optString("browseId").orEmpty()
            val page = InnerTubeParser.findString(browse, "pageType")
            if (artistId == null && id.startsWith("UC") && (page == null || page == ARTIST_PAGE)) artistId = id
        }
        val artist = artistParts.joinToString("").trim()

        val durationMs = InnerTubeParser.text(r.optJSONObject("lengthText"))?.let(InnerTubeParser::parseDuration) ?: 0L
        val thumbs = r.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumb = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }
        } else null
        val videoType = InnerTubeParser.findString(r.optJSONObject("navigationEndpoint"), "musicVideoType")

        return SimpleItem(
            id = videoId,
            title = title,
            artist = artist,
            thumbnail = thumb,
            url = SimpleItem.watchUrl(videoId),
            // detik, seperti lagu hasil NewPipe lainnya di antrean
            duration = durationMs / 1000L,
            type = ItemType.SONG,
            artistId = artistId,
            isVideo = videoType != null && videoType != AUDIO_ONLY_TYPE,
        )
    }
}
