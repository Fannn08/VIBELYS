package com.zann.engine

import com.zann.engine.model.SearchFilter
import com.zann.engine.model.SearchPage
import com.zann.engine.model.Shelf
import com.zann.engine.model.StreamSet
import com.zann.engine.net.Clients
import com.zann.engine.net.InnerTube
import com.zann.engine.parse.parseSearch
import com.zann.engine.parse.parseSearchMore
import com.zann.engine.stream.StreamResolver
import kotlinx.serialization.json.put

/**
 * YouTube Music on the iPhone: the part of the Android engine's class of the same name that tahap 3 needs (search and the
 * audio of a song). Album, artist and playlist pages, the queue and the account come in later stages.
 */
class YouTubeMusic(
    val innerTube: InnerTube,
    private val streams: StreamResolver = StreamResolver(innerTube),
) {
    private val web = Clients.WEB_MUSIC

    suspend fun search(query: String, filter: SearchFilter = SearchFilter.ALL): SearchPage =
        parseSearch(
            innerTube.call(web, "search", withLogin = false) {
                put("query", query)
                filter.params?.let { put("params", it) }
            },
        )

    /** Next page of one shelf of a filtered search. */
    suspend fun searchMore(continuation: String): Shelf =
        parseSearchMore(
            innerTube.call(web, "search", query = mapOf("continuation" to continuation, "ctoken" to continuation, "type" to "next"), withLogin = false),
        )

    suspend fun stream(videoId: String): StreamSet = streams.resolve(videoId)
}
