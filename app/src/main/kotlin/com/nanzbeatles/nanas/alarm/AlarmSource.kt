/**
 * NanzBeatles Project (C) 2026
 */
package com.nanzbeatles.nanas.alarm

import com.nanzbeatles.nanas.utils.AppLocaleManager.localized

/** Source pool the alarm picks songs from. */
enum class AlarmSource(private val enName: String, private val idName: String) {
    DOWNLOADS("Downloads", "Unduhan"),
    CACHED("Cache", "Cache"),
    PLAYLIST("Playlist", "Daftar Putar"),
    ;

    val displayName: String
        get() = localized(enName, idName)

    companion object {
        fun fromName(name: String?): AlarmSource =
            values().firstOrNull { it.name == name } ?: DOWNLOADS
    }
}
