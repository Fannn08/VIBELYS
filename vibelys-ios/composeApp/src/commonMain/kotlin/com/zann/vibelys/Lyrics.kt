package com.zann.vibelys

import com.zann.engine.json.at
import com.zann.engine.json.items
import com.zann.engine.json.str
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs

private val StampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
private val WordStampRegex = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
private val BracketRegex = Regex("""\s*[(\[][^)\]]*[)\]]""")

/** Reads LRC text ("[01:23.45] words") into (start in ms, text) pairs in time order; lines without words are left out. */
fun parseLrc(text: String): List<Pair<Long, String>> {
    val out = ArrayList<Pair<Long, String>>()
    for (raw in text.lines()) {
        val stamps = StampRegex.findAll(raw).toList()
        if (stamps.isEmpty()) continue
        val body = raw.substring(stamps.last().range.last + 1).replace(WordStampRegex, "").replace(Regex("""\s+"""), " ").trim()
        if (body.isEmpty()) continue
        for (m in stamps) {
            val minutes = m.groupValues[1].toLong()
            val seconds = m.groupValues[2].toLong()
            val frac = m.groupValues[3]
            val millis =
                when (frac.length) {
                    0 -> 0L
                    1 -> frac.toLong() * 100L
                    2 -> frac.toLong() * 10L
                    else -> frac.take(3).toLong()
                }
            out += (minutes * 60_000L + seconds * 1_000L + millis) to body
        }
    }
    return out.sortedBy { it.first }
}

/**
 * Time-synced lyrics from LRCLIB (lrclib.net, the public API the Android app also uses as one of its sources): first an exact lookup by
 * title, artist and length, then a search, taking the hit whose length is closest to the song's.
 */
class LyricsApi(private val client: HttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun find(song: Song): List<LyricLine>? {
        val title = song.title.replace(BracketRegex, "").trim().ifEmpty { song.title }
        val artist = song.artist.substringBefore(',').removeSuffix(" - Topic").trim()
        val endMs = if (song.durationSec > 0) song.durationSec * 1000L else 0L

        val exactParams = buildList {
            add("track_name" to title)
            if (artist.isNotEmpty()) add("artist_name" to artist)
            if (song.durationSec > 0) add("duration" to song.durationSec.toString())
        }
        fetch("get", exactParams)?.let { body ->
            val synced = json.parseToJsonElement(body).at("syncedLyrics").str()
            if (!synced.isNullOrBlank()) toLines(synced, endMs)?.let { return it }
        }

        val searches =
            listOf(
                buildList {
                    add("track_name" to title)
                    if (artist.isNotEmpty()) add("artist_name" to artist)
                },
                listOf("q" to "$artist $title".trim()),
            )
        for (params in searches) {
            val body = fetch("search", params) ?: continue
            val hits = json.parseToJsonElement(body).items().filter { !it.at("syncedLyrics").str().isNullOrBlank() }
            if (hits.isEmpty()) continue
            val best: JsonElement? =
                if (song.durationSec > 0) {
                    val closest = hits.minByOrNull { abs((seconds(it) ?: 9999.0) - song.durationSec) }
                    if (closest != null && abs((seconds(closest) ?: 9999.0) - song.durationSec) <= 10.0) closest else null
                } else {
                    hits.first()
                }
            if (best == null) continue
            toLines(best.at("syncedLyrics").str().orEmpty(), endMs)?.let { return it }
        }
        return null
    }

    private fun seconds(hit: JsonElement): Double? = (hit.at("duration") as? JsonPrimitive)?.doubleOrNull

    private fun toLines(lrc: String, durationMs: Long): List<LyricLine>? {
        val pairs = parseLrc(lrc)
        if (pairs.size < 2) return null
        val end = maxOf(durationMs, pairs.last().first + 5_000L)
        return timedLines(pairs, end)
    }

    private suspend fun fetch(path: String, params: List<Pair<String, String>>): String? =
        try {
            val resp =
                client.get("https://lrclib.net/api/$path") {
                    url { for ((k, v) in params) parameters.append(k, v) }
                    header("User-Agent", "VIBELYS-iOS/0.3 (https://github.com/Fannn08/VIBELYS)")
                }
            if (resp.status.isSuccess()) resp.bodyAsText() else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
}
