package com.zann.music.data.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.zann.music.data.youtube.SimpleItem
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The person's own edits of a song: a different title, artist name and cover photo. They are kept apart from the
 * song itself (keyed by the song id), so a song fetched again from YouTube or SoundCloud keeps the edits, and
 * "reset" brings back the original. Every list that reads songs from the library, and the player, run a song
 * through [apply].
 */
object SongOverrides {
    /** [title], [artist] and [cover] are what the person set; the `orig*` fields are what the song had before. */
    data class Edit(
        val title: String?,
        val artist: String?,
        val cover: String?,
        val origTitle: String? = null,
        val origArtist: String? = null,
        val origCover: String? = null,
    ) {
        val isEmpty: Boolean get() = title == null && artist == null && cover == null
    }

    private const val PREFS = "song_overrides"
    private const val KEY = "all"
    private const val COVER_DIR = "song_covers"
    private const val COVER_SIZE = 800

    private val edits = ConcurrentHashMap<String, Edit>()
    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        val raw = p.getString(KEY, null) ?: return
        runCatching {
            val o = JSONObject(raw)
            o.keys().forEach { id ->
                val e = o.optJSONObject(id) ?: return@forEach
                val edit = Edit(
                    title = e.optString("t").takeIf { it.isNotBlank() },
                    artist = e.optString("a").takeIf { it.isNotBlank() },
                    cover = e.optString("c").takeIf { it.isNotBlank() },
                    origTitle = e.optString("ot").takeIf { it.isNotBlank() },
                    origArtist = e.optString("oa").takeIf { it.isNotBlank() },
                    origCover = e.optString("oc").takeIf { it.isNotBlank() },
                )
                if (!edit.isEmpty) edits[id] = edit
            }
        }
    }

    fun get(id: String): Edit? = edits[id]

    /** [item] as the person wants to see it: their title, artist and cover where they set one. */
    fun apply(item: SimpleItem): SimpleItem {
        val e = edits[item.id] ?: return item
        return item.copy(
            title = e.title ?: item.title,
            artist = e.artist ?: item.artist,
            thumbnail = e.cover ?: item.thumbnail,
        )
    }

    /** [item] as it was before any edit (what the library or the web has), whatever it shows now. */
    fun raw(item: SimpleItem): SimpleItem {
        val e = edits[item.id] ?: return item
        return item.copy(
            title = e.origTitle ?: item.title,
            artist = e.origArtist ?: item.artist,
            thumbnail = e.origCover ?: item.thumbnail,
        )
    }

    /** Saves [edit] for [id]; an empty edit removes it. A cover the edit no longer uses is deleted. */
    fun set(context: Context, id: String, edit: Edit) {
        val old = edits[id]
        if (edit.isEmpty) edits.remove(id) else edits[id] = edit
        if (old?.cover != null && old.cover != edit.cover) deleteCover(context, old.cover)
        persist()
    }

    fun clear(context: Context, id: String) {
        edits.remove(id)?.cover?.let { deleteCover(context, it) }
        persist()
    }

    /** Deletes a cover that was picked but not saved (the dialog was closed). */
    fun discardCover(context: Context, cover: String) {
        if (edits.values.none { it.cover == cover }) deleteCover(context, cover)
    }

    private fun persist() {
        val o = JSONObject()
        edits.forEach { (id, e) ->
            o.put(id, JSONObject().apply {
                e.title?.let { put("t", it) }
                e.artist?.let { put("a", it) }
                e.cover?.let { put("c", it) }
                e.origTitle?.let { put("ot", it) }
                e.origArtist?.let { put("oa", it) }
                e.origCover?.let { put("oc", it) }
            })
        }
        prefs?.edit()?.putString(KEY, o.toString())?.apply()
    }

    /**
     * Copies a picked photo into the app's own folder (the picker's link stops working later), scaled down and
     * saved as JPEG. Returns its file URI, or null when the picture cannot be read.
     */
    suspend fun saveCover(context: Context, id: String, picked: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(picked)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= COVER_SIZE && bounds.outHeight / (sample * 2) >= COVER_SIZE) sample *= 2
            val bitmap = resolver.openInputStream(picked)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
            val side = minOf(bitmap.width, bitmap.height)
            val square = Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
            val scaled = if (side > COVER_SIZE) Bitmap.createScaledBitmap(square, COVER_SIZE, COVER_SIZE, true) else square
            val dir = File(context.filesDir, COVER_DIR).apply { mkdirs() }
            val safe = id.replace(Regex("[^A-Za-z0-9]"), "_").take(60)
            val file = File(dir, "${safe}_${System.currentTimeMillis()}.jpg")
            file.outputStream().buffered().use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            Uri.fromFile(file).toString()
        }.getOrNull()
    }

    private fun deleteCover(context: Context, cover: String) {
        runCatching {
            val path = Uri.parse(cover).path ?: return
            val file = File(path)
            if (file.parentFile?.name == COVER_DIR) file.delete()
        }
    }
}
