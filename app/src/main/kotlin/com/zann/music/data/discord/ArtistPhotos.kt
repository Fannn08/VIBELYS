package com.zann.music.data.discord

import android.content.Context
import android.util.Log
import com.zann.engine.model.pick
import com.zann.engine.model.sized
import com.zann.music.graph
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The artist's photo for the Discord status ("Foto artis", still or turning). The song only carries the artist's
 * YouTube Music id, so the photo is looked up from it: the artists the app already knows first (no network), then the
 * artist's page on YouTube Music. Each artist is looked up once and reused for all their songs.
 */
internal class ArtistPhotos(
    private val context: Context,
    private val scope: CoroutineScope,
    /** a photo was found: send the status again so it shows */
    private val onReady: () -> Unit,
) {
    private val found = ConcurrentHashMap<String, String>()
    private val failedAt = ConcurrentHashMap<String, Long>()
    private val working = ConcurrentHashMap.newKeySet<String>()

    /** The photo's web address once it is known; null meanwhile (it is looked up in the background) or if there is none. */
    fun urlFor(artistId: String?): String? {
        val id = artistId?.takeIf { it.isNotBlank() } ?: return null
        found[id]?.let { return it }
        val now = System.currentTimeMillis()
        if (failedAt[id]?.let { now - it < RetryAfterFailureMs } == true) return null
        if (working.add(id)) {
            scope.launch {
                try {
                    val url = lookup(id)
                    if (url != null) {
                        found[id] = url
                        onReady()
                    } else {
                        failedAt[id] = System.currentTimeMillis()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(LogTag, "couldn't find the artist's photo for discord", e)
                    failedAt[id] = System.currentTimeMillis()
                } finally {
                    working.remove(id)
                }
            }
        }
        return null
    }

    private suspend fun lookup(id: String): String? {
        val graph = context.graph
        val saved = runCatching { graph.db.artists().get(id)?.thumbnailUrl }.getOrNull()?.takeIf { it.isNotBlank() }
        if (saved != null) return saved
        val page = withTimeoutOrNull(LookupTimeoutMs) { graph.youtube.artist(id) } ?: return null
        return page.artist.thumbnails.pick(Size)?.sized(Size)?.takeIf { it.isNotBlank() }
    }

    private companion object {
        const val LogTag = "ArtistPhotos"
        // discord shows the big picture at up to 240px, so this stays sharp on dense screens
        const val Size = 512
        const val LookupTimeoutMs = 10_000L
        const val RetryAfterFailureMs = 10 * 60_000L
    }
}
