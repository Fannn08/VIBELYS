package com.zann.vibelys

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** A song as the app keeps it: enough to show it, find its audio again and look up its lyrics. */
@Serializable
data class Song(
    val videoId: String,
    val title: String,
    val artist: String,
    val durationSec: Int = 0,
)

/** A playlist of the user's own, kept on the phone. */
@Serializable
data class SavedList(
    val id: Int,
    val name: String,
    val songs: List<Song> = emptyList(),
)

/** Small key-value storage; on the iPhone it is UserDefaults. */
interface KeyValueStore {
    fun get(key: String): String?

    fun put(key: String, value: String)
}

/** The user's playlists, read and written as JSON text in a [KeyValueStore]. */
class PlaylistStore(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(SavedList.serializer())

    fun load(): List<SavedList> =
        try {
            store.get(KEY)?.let { json.decodeFromString(serializer, it) } ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }

    fun save(lists: List<SavedList>) {
        store.put(KEY, json.encodeToString(serializer, lists))
    }

    private companion object {
        const val KEY = "playlists.v1"
    }
}
