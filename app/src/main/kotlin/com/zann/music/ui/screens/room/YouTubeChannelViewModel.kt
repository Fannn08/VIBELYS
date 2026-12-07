package com.zann.music.ui.screens.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zann.music.data.youtube.YtChannelFeed
import com.zann.music.data.youtube.YtChannelHeader
import com.zann.music.data.youtube.YtChannelPage
import com.zann.music.data.youtube.YtChannelRef
import com.zann.music.data.youtube.YtChannelSearch
import com.zann.music.data.youtube.YtVideo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class YouTubeChannelUiState(
    /** Channel yang sedang dibuka; null = belum ada. */
    val ref: YtChannelRef? = null,
    /** Header asli dari YouTube; null selama belum selesai dimuat (layar memakai nama / foto dari [ref]). */
    val header: YtChannelHeader? = null,
    /** Teks di kolom cari dalam channel. */
    val query: String = "",
    /** Semua video channel yang sudah dimuat (belum disaring [query]). */
    val videos: List<YtVideo> = emptyList(),
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
    /** Gagal memuat halaman pertama (tampilkan "Coba lagi"). */
    val error: Boolean = false,
) {
    /** Video yang tampil: [videos] disaring [query] (kosong = semuanya). */
    val visible: List<YtVideo> get() = YtChannelSearch.filter(videos, query)
}

/**
 * Halaman channel untuk Nobar: header, pencarian judul di dalam channel, dan daftar video channel (halaman berikutnya
 * dimuat saat daftar mentok). Tidak tahu apa-apa soal room; memilih video ditangani layar lewat callback ke
 * [LiveRoomViewModel.hostLoadYouTube].
 *
 * Pencarian menyaring video yang sudah dimuat. Selagi ada kata kunci dan hasilnya masih sedikit, halaman berikutnya
 * dimuat otomatis (paling banyak [AUTO_PAGES_MAX] halaman per pencarian) supaya judul yang ada di video lama tetap ketemu.
 */
class YouTubeChannelViewModel : ViewModel() {
    private val _state = MutableStateFlow(YouTubeChannelUiState())
    val state: StateFlow<YouTubeChannelUiState> = _state.asStateFlow()

    private var page: YtChannelPage? = null
    private var loadJob: Job? = null
    private var moreJob: Job? = null

    /** Naik tiap permintaan halaman pertama baru; hasil basi dari permintaan lama dibuang. */
    private var generation = 0
    private var openedKey: String? = null

    /** Id channel yang sudah berhasil dicari dari video (supaya "Muat ulang" tidak mengekstrak lagi). */
    private var resolvedId: String? = null

    /** Jumlah halaman yang sudah dimuat otomatis oleh pencarian yang sedang berjalan. */
    private var autoPages = 0

    /**
     * Dipanggil layar tiap [ref] berubah. Channel yang sama dengan yang terakhir dibuka dibiarkan (state bertahan, kecuali
     * kemarin gagal); channel lain mengosongkan state lalu memuat dari awal.
     */
    fun open(ref: YtChannelRef) {
        if (ref.key == openedKey && !_state.value.error) return
        openedKey = ref.key
        resolvedId = null
        _state.value = YouTubeChannelUiState(ref = ref, loading = true)
        loadFirst(refresh = false)
    }

    fun onQueryChange(text: String) {
        _state.update { it.copy(query = text) }
        autoPages = 0
        autoFill()
    }

    fun clearQuery() {
        _state.update { it.copy(query = "") }
        autoPages = 0
    }

    fun refresh() = loadFirst(refresh = true)

    fun retry() = loadFirst(refresh = true)

    /** Muat halaman berikutnya (gulir mentok, atau tombol "Muat video lebih banyak"). */
    fun loadMore() {
        val s = _state.value
        val current = page ?: return
        if (s.loading || s.loadingMore || !s.canLoadMore || current.next == null) return
        val gen = generation
        _state.update { it.copy(loadingMore = true) }
        moreJob?.cancel()
        moreJob = viewModelScope.launch {
            val r = YtChannelFeed.more(current)
            if (gen != generation) return@launch
            val next = r.getOrNull()
            if (next == null) {
                // Gagal muat-lagi: berhenti mencoba otomatis; pengguna bisa mencoba lagi lewat tombol / menggulir ulang.
                _state.update { it.copy(loadingMore = false, canLoadMore = false) }
                return@launch
            }
            val known = _state.value.videos.mapTo(HashSet()) { it.id }
            val fresh = next.videos.filter { known.add(it.id) }
            page = next
            _state.update { it.copy(videos = it.videos + fresh, loadingMore = false, canLoadMore = next.next != null) }
            autoFill()
        }
    }

    /** Tombol "Muat video lebih banyak" saat pencarian belum ketemu: beri jatah halaman otomatis baru. */
    fun searchDeeper() {
        autoPages = 0
        autoFill()
        if (!_state.value.loadingMore) loadMore()
    }

    /** Pencarian aktif + hasil masih sedikit + masih ada halaman: muat halaman berikutnya (dengan batas). */
    private fun autoFill() {
        val s = _state.value
        if (!YtChannelSearch.isActive(s.query)) return
        if (autoPages >= AUTO_PAGES_MAX) return
        if (!s.canLoadMore || s.loading || s.loadingMore) return
        if (s.visible.size >= AUTO_ENOUGH) return
        autoPages++
        loadMore()
    }

    private fun loadFirst(refresh: Boolean) {
        val gen = ++generation
        loadJob?.cancel()
        moreJob?.cancel()
        page = null
        autoPages = 0
        _state.update {
            it.copy(videos = if (refresh) it.videos else emptyList(), loading = true, loadingMore = false, canLoadMore = false, error = false)
        }
        val ref = _state.value.ref ?: return
        loadJob = viewModelScope.launch {
            val id = ref.validId ?: resolvedId ?: YtChannelFeed.resolveId(ref.videoId)
            if (gen != generation) return@launch
            if (id == null) {
                _state.update { it.copy(loading = false, error = it.videos.isEmpty()) }
                return@launch
            }
            resolvedId = id
            val loaded = YtChannelFeed.open(id, refresh).getOrNull()
            if (gen != generation) return@launch
            if (loaded == null) {
                // Daftar lama (kalau ada saat refresh) dipertahankan; "Coba lagi" hanya muncul bila daftar kosong.
                _state.update { it.copy(loading = false, error = it.videos.isEmpty()) }
                return@launch
            }
            page = loaded
            _state.update {
                it.copy(
                    header = loaded.header, videos = loaded.videos, loading = false, error = false,
                    canLoadMore = loaded.next != null,
                )
            }
            autoFill()
        }
    }

    private companion object {
        /** Pencarian berhenti memuat otomatis kalau sudah segini hasil yang cocok. */
        const val AUTO_ENOUGH = 8

        /** Paling banyak halaman yang dimuat otomatis untuk satu pencarian (tombol "Muat video lebih banyak" memberi jatah baru). */
        const val AUTO_PAGES_MAX = 6
    }
}
