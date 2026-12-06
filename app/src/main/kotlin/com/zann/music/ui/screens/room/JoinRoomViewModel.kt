package com.zann.music.ui.screens.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zann.music.data.room.LiveRoom
import com.zann.music.data.room.RoomApi
import com.zann.music.data.room.RoomError
import com.zann.music.data.room.RoomRepository
import com.zann.music.data.room.RoomResult
import com.zann.music.data.room.RoomRules
import com.zann.music.data.room.RoomSummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Pesan sekali tampil; UI menampilkannya lalu memanggil [JoinRoomViewModel.messageShown]. */
enum class JoinMessage { NETWORK, KICKED, ROOM_FULL_OR_BUSY, ROOM_GONE, RATE_LIMITED, UNKNOWN }

/** Galat yang tampil di dalam dialog password (dialog tetap terbuka). */
enum class JoinPasswordError { WRONG, TOO_MANY }

data class JoinRoomUiState(
    val rooms: List<RoomSummary> = emptyList(),
    /** Hanya true sebelum daftar pertama berhasil / gagal dimuat. */
    val loading: Boolean = true,
    /** Muat ulang terakhir gagal; daftar lama tetap ditampilkan. */
    val refreshFailed: Boolean = false,
    val query: String = "",
    /** Room Private yang sedang diminta passwordnya; null = dialog tertutup. */
    val passwordTarget: RoomSummary? = null,
    val password: String = "",
    val passwordError: JoinPasswordError? = null,
    /** Id room yang sedang dimasuki (tombol dikunci supaya tidak terkirim dua kali). */
    val joiningId: String? = null,
    /** Room yang berhasil dimasuki; UI berpindah layar lalu memanggil [JoinRoomViewModel.joinedHandled]. */
    val joined: LiveRoom? = null,
    val message: JoinMessage? = null,
) {
    val visibleRooms: List<RoomSummary> get() = RoomRules.filterRooms(rooms, query)
}

/** MVVM untuk layar "Gabung Room". */
class JoinRoomViewModel(
    private val repo: RoomRepository = RoomApi,
    private val refreshMs: Long = 10_000L,
) : ViewModel() {
    private val _state = MutableStateFlow(JoinRoomUiState())
    val state: StateFlow<JoinRoomUiState> = _state.asStateFlow()

    /** Muat ulang berkala selama layar terlihat. Jalankan di dalam `repeatOnLifecycle(STARTED)`. */
    suspend fun refreshLoop() {
        while (true) {
            load()
            delay(refreshMs)
        }
    }

    fun refreshNow() {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        when (val r = repo.list()) {
            is RoomResult.Ok -> _state.update { it.copy(rooms = r.value, loading = false, refreshFailed = false) }
            is RoomResult.Fail -> _state.update { it.copy(loading = false, refreshFailed = true) }
        }
    }

    fun onQuery(value: String) = _state.update { it.copy(query = value.take(RoomRules.NAME_MAX)) }

    /** Ketuk satu room: Public / sudah anggota langsung masuk, Private meminta password dulu. */
    fun onRoomTap(room: RoomSummary) {
        val s = _state.value
        if (s.joiningId != null) return
        if (room.isFull && !room.joined) {
            _state.update { it.copy(message = JoinMessage.ROOM_FULL_OR_BUSY) }
            return
        }
        if (room.isPrivate && !room.joined) {
            _state.update { it.copy(passwordTarget = room, password = "", passwordError = null) }
        } else {
            join(room, null)
        }
    }

    fun onPassword(value: String) = _state.update { it.copy(password = value.take(RoomRules.PASSWORD_MAX), passwordError = null) }

    fun dismissPassword() {
        if (_state.value.joiningId != null) return
        _state.update { it.copy(passwordTarget = null, password = "", passwordError = null) }
    }

    fun submitPassword() {
        val s = _state.value
        val target = s.passwordTarget ?: return
        if (s.password.isEmpty() || s.joiningId != null) return
        join(target, s.password)
    }

    private fun join(room: RoomSummary, password: String?) {
        _state.update { it.copy(joiningId = room.id, passwordError = null) }
        viewModelScope.launch {
            when (val r = repo.join(room.id, password)) {
                is RoomResult.Ok -> _state.update {
                    // Password tidak disimpan setelah dipakai.
                    it.copy(joiningId = null, joined = r.value, passwordTarget = null, password = "")
                }
                is RoomResult.Fail -> {
                    val inDialog = _state.value.passwordTarget != null
                    _state.update { it.copy(joiningId = null) }
                    when {
                        r.error == RoomError.WRONG_PASSWORD -> _state.update { it.copy(passwordError = JoinPasswordError.WRONG) }
                        r.error == RoomError.RATE_LIMITED && inDialog -> _state.update { it.copy(passwordError = JoinPasswordError.TOO_MANY) }
                        else -> {
                            _state.update { it.copy(message = r.error.toMessage(), passwordTarget = null, password = "") }
                            if (r.error == RoomError.NOT_FOUND || r.error == RoomError.ROOM_LIMIT) load()
                        }
                    }
                }
            }
        }
    }

    fun joinedHandled() = _state.update { it.copy(joined = null) }

    fun messageShown() = _state.update { it.copy(message = null) }

    /** Dipanggil saat layar ditutup supaya pembukaan berikutnya bersih (pencarian dan password tidak tertinggal). */
    fun reset() {
        if (_state.value.joiningId != null) return
        _state.value = JoinRoomUiState()
    }

    private fun RoomError.toMessage(): JoinMessage = when (this) {
        RoomError.NETWORK -> JoinMessage.NETWORK
        RoomError.KICKED -> JoinMessage.KICKED
        RoomError.ROOM_LIMIT -> JoinMessage.ROOM_FULL_OR_BUSY
        RoomError.NOT_FOUND -> JoinMessage.ROOM_GONE
        RoomError.RATE_LIMITED -> JoinMessage.RATE_LIMITED
        else -> JoinMessage.UNKNOWN
    }
}
