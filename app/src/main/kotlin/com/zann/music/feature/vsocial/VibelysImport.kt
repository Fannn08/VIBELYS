package com.zann.music.feature.vsocial

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.zann.music.core.db.VibelysDatabase
import com.zann.music.core.db.PlayEventEntity
import com.zann.music.core.db.PlaylistEntity
import com.zann.music.core.db.PlaylistSongEntity
import com.zann.music.core.db.SearchQueryEntity
import com.zann.music.core.db.SongEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Update langsung dari VIBELYS 2.1.17: aplikasi lama menyimpan data di `databases/vyora.db`, aplikasi baru di
 * `vibelys.db` (nama lain, jadi berkas lama tetap utuh). Sekali jalan, berkas lama dibaca (hanya baca) dan lagu,
 * lagu yang disukai, playlist, riwayat putar serta riwayat cari disalin ke database baru. Berkas lama tidak diubah.
 */
object VibelysImport {
    private const val PREFS = "vibelys_import"
    private const val DONE = "done_v1"
    private const val TAG = "VibelysImport"

    class Result(val songs: Int, val liked: Int, val playlists: Int, val events: Int)

    fun pending(context: Context): Boolean =
        !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(DONE, false) && source(context).exists()

    private fun source(context: Context): File = context.getDatabasePath("vyora.db")

    /** null = tidak ada yang diimpor (sudah pernah, atau tidak ada data lama). Gagal tidak menandai selesai. */
    suspend fun run(context: Context, db: VibelysDatabase): Result? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (!pending(app)) return@withContext null
        var src: SQLiteDatabase? = null
        try {
            src = SQLiteDatabase.openDatabase(source(app).path, null, SQLiteDatabase.OPEN_READONLY)
            val result = copy(src, db)
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(DONE, true).apply()
            result
        } catch (e: Exception) {
            Log.w(TAG, "impor gagal: ${e.javaClass.simpleName}")
            null
        } finally {
            runCatching { src?.close() }
        }
    }

    private fun tableExists(src: SQLiteDatabase, name: String): Boolean =
        src.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", arrayOf(name)).use { it.moveToFirst() }

    private suspend fun copy(src: SQLiteDatabase, db: VibelysDatabase): Result {
        val likedAt = HashMap<String, Long>()
        if (tableExists(src, "liked")) src.rawQuery("SELECT item_id, liked_at FROM liked", null).use { c -> while (c.moveToNext()) likedAt[c.getString(0)] = c.getLong(1) }
        val lastPlayed = HashMap<String, Long>()
        if (tableExists(src, "history")) src.rawQuery("SELECT item_id, played_at FROM history", null).use { c -> while (c.moveToNext()) lastPlayed[c.getString(0)] = c.getLong(1) }

        val songs = ArrayList<SongEntity>()
        if (tableExists(src, "items")) src.rawQuery("SELECT id, title, artist, thumbnail, duration, artist_id, is_video, type FROM items", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                // hanya lagu / video; album, artis dan playlist yang tersimpan di tabel ini bukan lagu
                val type = c.getString(7).orEmpty()
                if (type.isNotEmpty() && !type.equals("song", true) && !type.equals("video", true)) continue
                val d = c.getLong(4)
                val sec = if (d > 100_000L) d / 1000 else d
                songs += SongEntity(
                    id = id, title = c.getString(1).orEmpty(), artistNames = c.getString(2).orEmpty(), artistIds = c.getString(5).orEmpty(),
                    durationSec = sec.takeIf { it > 0 }?.toInt(), thumbnailUrl = c.getString(3), isVideo = c.getInt(6) != 0,
                    likedAt = likedAt[id], addedAt = likedAt[id], lastPlayedAt = lastPlayed[id],
                )
            }
        }
        val songIds = songs.map { it.id }.toSet()
        // lagu yang sudah ada di database baru tidak ditimpa
        val fresh = songs.filter { db.songs().get(it.id) == null }
        for (chunk in fresh.chunked(200)) db.songs().upsertAll(chunk)
        for (s in songs) {
            val liked = likedAt[s.id] ?: continue
            if (db.songs().get(s.id)?.likedAt == null) db.songs().setLiked(s.id, liked)
        }

        var playlists = 0
        if (tableExists(src, "playlists") && tableExists(src, "playlist_songs")) {
            val lists = ArrayList<Triple<String, String, Long>>()
            src.rawQuery("SELECT id, name, created_at FROM playlists", null).use { c -> while (c.moveToNext()) lists += Triple(c.getString(0), c.getString(1).orEmpty(), c.getLong(2)) }
            for ((oldId, name, created) in lists) {
                val id = "local:vibelys-$oldId"
                if (db.playlists().get(id) != null) continue
                val entries = ArrayList<PlaylistSongEntity>()
                src.rawQuery("SELECT item_id, position FROM playlist_songs WHERE playlist_id=? ORDER BY position", arrayOf(oldId)).use { c ->
                    var n = 0
                    while (c.moveToNext()) {
                        val item = c.getString(0) ?: continue
                        if (item !in songIds) continue
                        entries += PlaylistSongEntity(id, n++, item, null, created)
                    }
                }
                db.playlists().upsert(PlaylistEntity(id = id, title = name.ifBlank { "Playlist" }, createdAt = created, updatedAt = created, importedFrom = "vibelys"))
                db.playlists().insertEntries(entries)
                playlists++
            }
        }

        var events = 0
        if (tableExists(src, "play_events")) src.rawQuery("SELECT item_id, played_at, listened_ms FROM play_events ORDER BY played_at", null).use { c ->
            val batch = ArrayList<PlayEventEntity>()
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                if (id !in songIds) continue
                batch += PlayEventEntity(songId = id, startedAt = c.getLong(1), playedMs = c.getLong(2))
            }
            // satu per satu: HistoryDao hanya punya insert tunggal
            for (e in batch) { db.history().insert(e); events++ }
        }

        if (tableExists(src, "search_history")) src.rawQuery("SELECT query, searched_at FROM search_history", null).use { c ->
            val qs = ArrayList<SearchQueryEntity>()
            while (c.moveToNext()) qs += SearchQueryEntity(c.getString(0).orEmpty(), c.getLong(1))
            for (q in qs) runCatching { db.searches().remember(q) }
        }
        return Result(fresh.size, likedAt.size, playlists, events)
    }
}
