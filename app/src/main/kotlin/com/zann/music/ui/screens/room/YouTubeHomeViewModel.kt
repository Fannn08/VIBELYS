package com.zann.music.ui.screens.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zann.music.data.youtube.YtCategories
import com.zann.music.data.youtube.YtCategory
import com.zann.music.data.youtube.YtFeedPage
import com.zann.music.data.youtube.YtVideo
import com.zann.music.data.youtube.YtVideoFeed
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class YouTubeHomeUiState(
    /** Teks yang sedang diketik di kolom cari. */
    val query: String = "",
    /** Pencarian yang sedang ditampilkan; null = menelusuri [category]. */
    val searching: String? = null,
    val category: YtCategory = YtCategories.ALL,
    val videos: List<YtVideo> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
    /** Gagal memuat halaman pertama (tampilkan "Coba lagi"). */
    val error: Boolean = false,
    val suggestions: List<String> = emptyList(),
)

/**
 * Beranda YouTube untuk Nobar: kategori, pencarian, saran ketikan, dan muat-lagi saat daftar mentok.
 * Tidak tahu apa-apa soal room; memilih video ditangani layar lewat callback ke [LiveRoomViewModel.hostLoadYouTube].
 */
class YouTubeHomeViewModel : ViewModel() {
    private val _state = MutableStateFlow(YouTubeHomeUiState())
    val state: StateFlow<YouTubeHomeUiState> = _state.asStateFlow()

    private var page: YtFeedPage? = null
    private var loadJob: Job? = null
    private var moreJob: Job? = null
    private var suggestJob: Job? = null

    /** Naik tiap permintaan halaman pertama baru; hasil basi dari permintaan lama dibuang. */
    private var generation = 0
    private var started = false

    /** Dipanggil saat layar dibuka; hanya memuat sekali (state bertahan selama ViewModel hidup). */
    fun start() {
        if (started) return
        started = true
        loadFirst(refresh = false)
    }

    fun onQueryChange(text: String) {
        _state.update { it.copy(query = text) }
        suggestJob?.cancel()
        val q = text.trim()
        if (q.length < 2) {
            _state.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestJob = viewModelScope.launch {
            delay(SUGGEST_DEBOUNCE_MS)
            val list = YtVideoFeed.suggestions(q)
            // Abaikan kalau pengguna sudah mengetik hal lain atau sudah menekan Cari.
            if (_state.value.query.trim() == q) _state.update { it.copy(suggestions = list) }
        }
    }

    /** Jalankan pencarian [raw] (dari tombol Cari atau mengetuk saran). */
    fun submit(raw: String) {
        val q = raw.trim()
        if (q.isEmpty()) return
        suggestJob?.cancel()
        _state.update { it.copy(query = q, searching = q, suggestions = emptyList()) }
        loadFirst(refresh = false)
    }

    /** Hapus pencarian dan kembali ke kategori yang terpilih. */
    fun clearSearch() {
        suggestJob?.cancel()
        val wasSearching = _state.value.searching != null
        _state.update { it.copy(query = "", searching = null, suggestions = emptyList()) }
        if (wasSearching) loadFirst(refresh = false)
    }

    fun selectCategory(cat: YtCategory) {
        val s = _state.value
        if (s.category.id == cat.id && s.searching == null) return
        suggestJob?.cancel()
        _state.update { it.copy(category = cat, query = "", searching = null, suggestions = emptyList()) }
        loadFirst(refresh = false)
    }

    fun refresh() = loadFirst(refresh = true)

    fun retry() = loadFirst(refresh = true)

    fun loadMore() {
        val s = _state.value
        val current = page ?: return
        if (s.loading || s.loadingMore || !s.canLoadMore || current.next == null) return
        val gen = generation
        _state.update { it.copy(loadingMore = true) }
        moreJob?.cancel()
        moreJob = viewModelScope.launch {
            val r = YtVideoFeed.more(current)
            if (gen != generation) return@launch
            val next = r.getOrNull()
            if (next == null) {
                // Gagal muat-lagi: berhenti mencoba otomatis; pengguna bisa menggulir ulang lewat refresh.
                _state.update { it.copy(loadingMore = false, canLoadMore = false) }
                return@launch
            }
            val known = _state.value.videos.mapTo(HashSet()) { it.id }
            val fresh = next.videos.filter { known.add(it.id) }
            page = next
            _state.update { it.copy(videos = it.videos + fresh, loadingMore = false, canLoadMore = next.next != null) }
        }
    }

    private fun loadFirst(refresh: Boolean) {
        val gen = ++generation
        loadJob?.cancel()
        moreJob?.cancel()
        page = null
        _state.update { it.copy(videos = if (refresh) it.videos else emptyList(), loading = true, loadingMore = false, canLoadMore = false, error = false) }
        val s = _state.value
        val q = s.searching
        val cat = s.category
        loadJob = viewModelScope.launch {
            val r = if (q != null) YtVideoFeed.search(q, refresh) else YtVideoFeed.category(cat, refresh)
            if (gen != generation) return@launch
            val loaded = r.getOrNull()
            if (loaded == null) {
                // Daftar lama (kalau ada saat refresh) dipertahankan; "Coba lagi" hanya muncul bila daftar kosong.
                _state.update { it.copy(loading = false, error = it.videos.isEmpty()) }
                return@launch
            }
            page = loaded
            _state.update { it.copy(videos = loaded.videos, loading = false, error = false, canLoadMore = loaded.next != null) }
        }
    }

    private companion object {
        const val SUGGEST_DEBOUNCE_MS = 250L
    }
}
