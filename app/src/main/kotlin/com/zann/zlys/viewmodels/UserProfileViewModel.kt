// UserProfileViewModel.kt
//
// What the profile page shows: listening totals, what you've been playing, your playlists and the
// artists you play most. All of it comes from the local library and play history.

package com.zann.zlys.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zann.zlys.db.MusicDatabase
import com.zann.zlys.db.entities.Artist
import com.zann.zlys.db.entities.Playlist
import com.zann.zlys.db.entities.Song
import com.zann.zlys.ui.screens.recap.toStoredMillis
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

/** One "Total listens" card: how many different songs, and for how long, over [label]'s span. */
@Immutable
data class ListenTotal(val label: String, val songs: Int, val playTimeMs: Long) {
    companion object {
        /** Shown until the first count arrives, so the numbers roll up from zero instead of popping in. */
        val Placeholder = listOf(ListenTotal("ALL TIME", 0, 0L), ListenTotal("THIS MONTH", 0, 0L), ListenTotal("THIS WEEK", 0, 0L))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UserProfileViewModel @Inject constructor(
    private val database: MusicDatabase,
) : ViewModel() {

    val recentSongs: StateFlow<List<Song>?> = database.recentlyPlayedSongs(limit = 20)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Lagu favorit (disukai), yang terbaru di atas. */
    val favorites: StateFlow<List<Song>?> = database.likedSongsByCreateDateAsc()
        .map { it.asReversed().take(10) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Semua lagu yang disukai (terbaru di atas): sumber pilihan untuk edit lagu favorit di profil. */
    val likedAll: StateFlow<List<Song>?> = database.likedSongsByCreateDateAsc()
        .map { it.asReversed() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Bookmarked playlists, the most recently changed first. */
    val playlists: StateFlow<List<Playlist>?> = database.playlistsByUpdatedDateAsc()
        .map { it.asReversed() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val likedCount: StateFlow<Int> = database.likedSongsCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val topArtists: StateFlow<List<Artist>?> = database.mostPlayedArtists(fromTimeStamp = 0L, limit = 12)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // the total play time changes with every logged play, which is exactly when these go stale
    val listens: StateFlow<List<ListenTotal>?> = database.totalListeningTimeMs()
        .distinctUntilChanged()
        .mapLatest { countListens() }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** (streak sekarang, streak terbaik) dalam hari; hari dihitung aktif kalau ada dengar >= 1 menit. */
    val streak: StateFlow<Pair<Int, Int>> = database.totalListeningTimeMs()
        .distinctUntilChanged()
        .mapLatest { countStreak() }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0 to 0)

    private suspend fun countStreak(): Pair<Int, Int> {
        val today = LocalDate.now()
        val zone = java.time.ZoneId.systemDefault()
        val perDay = HashMap<LocalDate, Long>()
        for (e in database.recapEvents(0L, today.plusDays(1).toStoredMillis())) {
            val d = java.time.Instant.ofEpochMilli(e.timestamp).atZone(zone).toLocalDate()
            perDay[d] = (perDay[d] ?: 0L) + e.playTime.coerceAtLeast(0L)
        }
        val days = perDay.filterValues { it >= 60_000L }.keys.sorted()
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in days) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            if (run > best) best = run
            prev = d
        }
        var cur = 0
        var d = if ((perDay[today] ?: 0L) >= 60_000L) today else today.minusDays(1)
        while ((perDay[d] ?: 0L) >= 60_000L) { cur++; d = d.minusDays(1) }
        return cur to best
    }

    /**
     * Keeps every list above loaded for as long as the caller stays collecting, so the profile page
     * has them the moment it opens instead of filling in while it animates.
     */
    suspend fun keepWarm() {
        merge(recentSongs, favorites, likedAll, playlists, likedCount, topArtists, listens, streak).collect { }
    }

    private suspend fun countListens(): List<ListenTotal> {
        val today = LocalDate.now()
        val monthStart = today.withDayOfMonth(1).toStoredMillis()
        val weekStart = today.with(DayOfWeek.MONDAY).toStoredMillis()
        // one read of the whole history; the month and the week are slices of it
        val events = database.recapEvents(0L, today.plusDays(1).toStoredMillis())

        fun total(label: String, from: Long): ListenTotal {
            val songs = HashSet<String>()
            var ms = 0L
            for (e in events) {
                if (e.timestamp < from) continue
                songs += e.songId
                ms += e.playTime.coerceAtLeast(0L)
            }
            return ListenTotal(label, songs.size, ms)
        }

        return listOf(total("ALL TIME", 0L), total("THIS MONTH", monthStart), total("THIS WEEK", weekStart))
    }
}
