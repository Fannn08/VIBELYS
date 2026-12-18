package com.zann.engine.stream

import com.zann.engine.json.at
import com.zann.engine.json.items
import com.zann.engine.json.num
import com.zann.engine.json.str
import com.zann.engine.model.AudioFormat
import com.zann.engine.model.StreamSet
import com.zann.engine.model.Unplayable
import com.zann.engine.model.VideoFormat
import com.zann.engine.net.ClientProfile
import com.zann.engine.net.Clients
import com.zann.engine.net.InnerTube
import io.ktor.client.request.get
import io.ktor.client.request.header
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Finds playable audio for a song: asks each client in [order] until one gives audio URLs that really answer (the iPhone
 * version of the Android class: same steps, Ktor instead of OkHttp).
 */
class StreamResolver(
    private val innerTube: InnerTube,
    private val order: List<ClientProfile> = Clients.PLAYBACK_ORDER,
    private val verify: Boolean = true,
) {
    suspend fun resolve(videoId: String): StreamSet {
        val reasons = ArrayList<String>()
        for (profile in order) {
            val set =
                try {
                    request(profile, videoId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Unplayable) {
                    reasons += "${profile.clientName}: ${e.reason}"
                    continue
                } catch (e: Exception) {
                    reasons += "${profile.clientName}: ${e.message}"
                    continue
                }
            if (set.formats.isEmpty()) {
                reasons += "${profile.clientName}: no audio"
                continue
            }
            if (!verify) return set
            val ok = set.formats.filter { answers(it.url, profile.userAgent) }
            if (ok.isNotEmpty()) return set.copy(formats = ok)
            reasons += "${profile.clientName}: URLs refused"
        }
        throw Unplayable(videoId, reasons.joinToString("; "))
    }

    private suspend fun request(profile: ClientProfile, videoId: String): StreamSet {
        val root =
            innerTube.call(profile, "player", withLogin = profile.acceptsLogin) {
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                putJsonObject("playbackContext") {
                    putJsonObject("contentPlaybackContext") { put("html5Preference", "HTML5_PREF_WANTS") }
                }
            }
        return parsePlayer(root, videoId, profile.clientName, profile.userAgent)
    }

    private suspend fun answers(url: String, userAgent: String): Boolean =
        try {
            val code = innerTube.http.get("$url&range=0-1023") { header("User-Agent", userAgent) }.status.value
            code == 200 || code == 206
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
}

private val ExpireParam = Regex("""[?&]expire=(\d+)""")

/** Reads the streams of a "player" answer: audio formats by bitrate and the H.264 video-only formats by height. */
internal fun parsePlayer(root: JsonElement, videoId: String, clientName: String, userAgent: String): StreamSet {
    val status = root.at("playabilityStatus", "status").str()
    if (status != "OK") {
        throw Unplayable(videoId, root.at("playabilityStatus", "reason").str() ?: status ?: "unknown")
    }
    val videos =
        root.at("streamingData", "adaptiveFormats").items().mapNotNull { f ->
            val mime = f.at("mimeType").str() ?: return@mapNotNull null
            if (!mime.startsWith("video/mp4") || !mime.contains("avc1")) return@mapNotNull null
            val url = f.at("url").str() ?: return@mapNotNull null
            VideoFormat(
                itag = f.at("itag").num()?.toInt() ?: return@mapNotNull null,
                mimeType = mime,
                width = f.at("width").num()?.toInt() ?: 0,
                height = f.at("height").num()?.toInt() ?: 0,
                url = url,
            )
        }.sortedByDescending { it.height }
    val formats =
        root.at("streamingData", "adaptiveFormats").items().mapNotNull { f ->
            val mime = f.at("mimeType").str() ?: return@mapNotNull null
            if (!mime.startsWith("audio/")) return@mapNotNull null
            val url = f.at("url").str() ?: return@mapNotNull null
            AudioFormat(
                itag = f.at("itag").num()?.toInt() ?: return@mapNotNull null,
                mimeType = mime,
                bitrate = f.at("bitrate").num()?.toInt() ?: 0,
                url = url,
                contentLength = f.at("contentLength").num(),
                sampleRate = f.at("audioSampleRate").num()?.toInt(),
                channels = f.at("audioChannels").num()?.toInt(),
                quality = f.at("audioQuality").str(),
            )
        }.sortedByDescending { it.bitrate }
    val expire = formats.firstOrNull()?.url?.let { ExpireParam.find(it)?.groupValues?.get(1)?.toLongOrNull() }
    return StreamSet(
        videoId = videoId,
        formats = formats,
        expiresAt = expire,
        loudnessDb = (root.at("playerConfig", "audioConfig", "loudnessDb") as? JsonPrimitive)?.doubleOrNull,
        durationSec = root.at("videoDetails", "lengthSeconds").num()?.toInt(),
        title = root.at("videoDetails", "title").str(),
        author = root.at("videoDetails", "author").str(),
        clientName = clientName,
        userAgent = userAgent,
        perceptualLoudnessDb = (root.at("playerConfig", "audioConfig", "perceptualLoudnessDb") as? JsonPrimitive)?.doubleOrNull,
        videos = videos,
    )
}

/** Picks the format to play. On the iPhone AVPlayer cannot play Opus, so the screen asks with preferOpus = false (AAC). */
fun StreamSet.choose(preferOpus: Boolean = true, highQuality: Boolean = true): AudioFormat? {
    val pool = if (preferOpus) formats.filter { it.isOpus }.ifEmpty { formats } else formats.filter { !it.isOpus }.ifEmpty { formats }
    return if (highQuality) pool.maxByOrNull { it.bitrate } else pool.minByOrNull { it.bitrate }
}
