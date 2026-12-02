// DeezerLyricsProvider.kt

package com.zann.zlys.lyrics

import android.content.Context
import com.music.directlyrics.Deezer
import com.zann.zlys.constants.EnableDeezerKey
import com.zann.zlys.utils.dataStore
import com.zann.zlys.utils.get

object DeezerLyricsProvider : LyricsProvider {
    override val name = "Deezer"
    override fun isEnabled(context: Context): Boolean = context.dataStore[EnableDeezerKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = Deezer.getLyrics(title, artist, duration)
}
