// NetEaseLyricsProvider.kt

package com.zann.zlys.lyrics

import android.content.Context
import com.music.directlyrics.NetEase
import com.zann.zlys.constants.EnableNetEaseKey
import com.zann.zlys.utils.dataStore
import com.zann.zlys.utils.get

object NetEaseLyricsProvider : LyricsProvider {
    override val name = "NetEase"
    override fun isEnabled(context: Context): Boolean = context.dataStore[EnableNetEaseKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = NetEase.getLyrics(title, artist, duration)
}
