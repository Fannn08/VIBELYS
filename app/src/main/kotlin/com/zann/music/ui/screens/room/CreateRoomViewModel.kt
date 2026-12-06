package com.zann.music.ui.screens.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zann.music.data.profile.ProfileStore
import com.zann.music.data.room.LiveRoom
import com.zann.music.data.room.NameError
import com.zann.music.data.room.PasswordError
import com.zann.music.data.room.RoomApi
import com.zann.music.data.room.RoomError
import com.zann.music.data.room.RoomRepository
import com.zann.music.data.room.RoomResult
import com.zann.music.data.room.RoomRules
import com.zann.music.data.room.RoomVisibility
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreateRoomUiState(
    val name: String = "",
    /** false = Public (tanpa password), true = Private (pakai password). */
    val isPrivate: Boolean = false,
    val password: String = "",
    /** Pesan validasi baru tampil setelah pengguna menekan "Buat Room" sekali, supaya tidak menegur saat baru mengetik. */
    val showErrors: Boolean = false,
    val submitting: Boolean = false,
    val serverError: RoomError? = null,
    /** Room yang berhasil dibuat; UI memakainya untuk berpindah layar lalu memanggil [CreateRoomViewModel.createdHandled]. */
    val created: LiveRoom? = null,
) {
    /** Nama room boleh kosong: server (dan aplikasi) memakai username pembuat sebagai nama room. */
    val nameError: NameError? get() = null
    val passwordError: PasswordError? get() = if (showErrors && isPrivate) RoomRules.passwordError(password) else null
}

/** MVVM untuk dialog "Buat Room". */
class CreateRoomViewModel(
    private val repo: RoomRepository = RoomApi,
    private val myUsername: () -> String? = { ProfileStore.active?.username },
) : ViewModel() {
    private val _state = MutableStateFlow(CreateRoomUiState())
    val state: StateFlow<CreateRoomUiState> = _state.asStateFlow()

    fun onName(value: String) = _state.update { it.copy(name = value.take(RoomRules.NAME_MAX), serverError = null) }

    fun onPrivate(value: Boolean) = _state.update {
        // Mematikan Private membuang password yang sempat diketik, supaya tidak tertinggal tanpa sengaja.
        it.copy(isPrivate = value, password = if (value) it.password else "", serverError = null)
    }

    fun onPassword(value: String) = _state.update { it.copy(password = value.take(RoomRules.PASSWORD_MAX), serverError = null) }

    fun submit() {
        val s = _state.value
        if (s.submitting) return
        val invalid = s.isPrivate && RoomRules.passwordError(s.password) != null
        if (invalid) {
            _state.update { it.copy(showErrors = true) }
            return
        }
        _state.update { it.copy(submitting = true, serverError = null) }
        viewModelScope.launch {
            val visibility = if (s.isPrivate) RoomVisibility.PRIVATE else RoomVisibility.PUBLIC
            // Kosong = nama room sesuai username. Server juga punya cadangan yang sama kalau yang terkirim tetap kosong.
            val name = RoomRules.cleanName(s.name).ifEmpty { RoomRules.cleanName(myUsername().orEmpty()) }
            val result = repo.create(name, visibility, s.password.takeIf { s.isPrivate })
            _state.update {
                when (result) {
                    is RoomResult.Ok -> it.copy(submitting = false, created = result.value)
                    is RoomResult.Fail -> it.copy(submitting = false, serverError = result.error)
                }
            }
        }
    }

    fun createdHandled() = _state.update { it.copy(created = null) }

    /** Dipanggil saat dialog ditutup supaya pembukaan berikutnya mulai dari form kosong. */
    fun reset() {
        if (_state.value.submitting) return
        _state.value = CreateRoomUiState()
    }
}
