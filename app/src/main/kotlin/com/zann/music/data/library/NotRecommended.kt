package com.zann.music.data.library

import android.content.Context
import android.content.SharedPreferences

/**
 * Lagu yang kamu minta untuk tidak direkomendasikan lagi. Autoplay, radio, dan stasiun melewatinya.
 * (Dipetakan dari NotRecommended di src-final.) Lagu yang kamu putar sendiri tetap bisa diputar.
 */
object NotRecommended {
    private const val PREFS = "not_recommended"
    private const val KEY = "songs"

    private var prefs: SharedPreferences? = null

    @Volatile
    private var cached: Set<String>? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        cached = null
    }

    val songs: Set<String>
        get() = cached ?: synchronized(this) {
            cached ?: prefs?.getStringSet(KEY, null).orEmpty().toSet().also { cached = it }
        }

    operator fun contains(songId: String): Boolean = songId in songs

    @Synchronized
    fun add(songId: String) = save(songs + songId)

    @Synchronized
    fun remove(songId: String) = save(songs - songId)

    private fun save(next: Set<String>) {
        cached = next
        prefs?.edit()?.putStringSet(KEY, next)?.apply()
    }
}
