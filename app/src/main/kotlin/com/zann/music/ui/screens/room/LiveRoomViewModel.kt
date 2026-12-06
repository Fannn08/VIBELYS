package com.zann.music.ui.screens.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zann.music.data.profile.ProfileStore
import com.zann.music.data.room.LiveRoom
import com.zann.music.data.room.RoomApi
import com.zann.music.data.room.RoomError
import com.zann.music.data.room.RoomMember
import com.zann.music.data.room.RoomRepository
import com.zann.music.data.room.RoomResult
import com.zann.music.data.room.RoomRules
import com.zann.music.data.room.voice.MemoryPeerAudioStore
import com.zann.music.data.room.voice.PeerAudio
import com.zann.music.data.room.voice.PeerAudioStore
import com.zann.music.data.room.voice.SilentVoiceEngine
import com.zann.music.data.room.voice.VoiceConnection
import com.zann.music.data.room.voice.VoiceEngine
import com.zann.music.data.room.voice.VoiceSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Pesan sekali tampil; UI menampilkannya lalu memanggil [LiveRoomViewModel.messageShown]. */
enum class RoomMessage { NOT_ALLOWED, NETWORK, MIC_LOCKED_BY_HOST, VOICE_NOT_READY, MIC_FAILED, RATE_LIMITED, UNKNOWN }

/** Kenapa suara belum tersambung. */
enum class VoiceIssue { NOT_CONFIGURED, FAILED }

enum class RoomClosedReason { KICKED, ROOM_GONE, LEFT }

/** Aksi Host yang butuh konfirmasi sebelum dijalankan. */
sealed interface PendingHostAction {
    val target: String

    data class Kick(override val target: String) : PendingHostAction
    data class TransferControl(override val target: String) : PendingHostAction
}

data class LiveRoomUiState(
    val room: LiveRoom? = null,
    /** Username akun yang sedang aktif di HP ini. */
    val me: String? = null,
    /** Beberapa polling berturut-turut gagal: tampilkan banner "menyambungkan ulang". */
    val offline: Boolean = false,
    /** Peserta yang sedang diproses (tombolnya dikunci supaya tidak terkirim dua kali). */
    val busyTarget: String? = null,
    val pending: PendingHostAction? = null,
    val message: RoomMessage? = null,
    val closed: RoomClosedReason? = null,
    val voice: VoiceSnapshot = VoiceSnapshot(),
    val voiceIssue: VoiceIssue? = null,
    /** Pengguna ingin mic-nya menyala. Selalu mulai dari mati setiap kali sesi suara dimulai. */
    val micWanted: Boolean = false,
    /** Pengaturan suara per peserta (kunci: username huruf kecil), hanya berlaku di HP ini. */
    val peerAudio: Map<String, PeerAudio> = emptyMap(),
) {
    val myMember: RoomMember? get() = room?.member(me)
    val isHost: Boolean get() = myMember?.isHost == true
    val voiceConnected: Boolean get() = voice.connection == VoiceConnection.CONNECTED
    val micOn: Boolean get() = micWanted && myMember?.mutedByHost != true

    /** Mic boleh benar-benar dibuka sekarang. */
    val shouldTransmit: Boolean get() = micOn && voiceConnected && voice.canPublish

    fun audioOf(username: String): PeerAudio = peerAudio[username.lowercase()] ?: PeerAudio()

    fun isSpeaking(m: RoomMember): Boolean {
        if (m.username.lowercase() !in voice.speaking) return false
        return if (m.username.equals(me, ignoreCase = true)) micOn && voice.micLive else !m.mutedByHost
    }
}

/**
 * MVVM untuk ruang Live Room. Memegang state room (di-polling dari server) dan semua aksi Host.
 * Server tetap sumber kebenaran: setiap aksi dikirim ke server, dan hasilnya (room terbaru) yang ditampilkan.
 * Pengecualian: mic milik sendiri. HP ini yang menentukan mic terbuka atau tidak, lalu memberi tahu server.
 */
class LiveRoomViewModel(
    private val repo: RoomRepository = RoomApi,
    private val pollMs: Long = 2_500L,
    private val myUsername: () -> String? = { ProfileStore.active?.username },
    private val voice: VoiceEngine = SilentVoiceEngine(),
    private val audioStore: PeerAudioStore = MemoryPeerAudioStore(),
) : ViewModel() {
    private val _state = MutableStateFlow(LiveRoomUiState())
    val state: StateFlow<LiveRoomUiState> = _state.asStateFlow()

    private var roomId: String? = null

    /** Room yang sedang dipegang sesi ini (null sebelum [start]). */
    val currentRoomId: String? get() = roomId

    private val micPush = Mutex()
    private val retryRequests = MutableStateFlow(0)

    /** Aman dipanggil berulang untuk room yang sama. Room yang sudah ditutup (keluar lalu masuk lagi) dimulai bersih. */
    fun start(id: String) {
        if (roomId == id && _state.value.closed == null) return
        voice.disconnect()
        roomId = id
        _state.value = LiveRoomUiState(me = myUsername())
    }

    /**
     * Satu sesi room: polling dan voice chat. Dijalankan oleh [RoomSession] (level aplikasi) dan berjalan terus
     * sampai room ditutup (keluar / dikeluarkan Host / room hilang), TIDAK terikat pada layar yang sedang terbuka.
     * Saat berakhir, suara diputus dan mic dilepas.
     */
    suspend fun runSession() {
        try {
            coroutineScope {
                val audio = launch { voiceLoop() }
                pollLoop()
                audio.cancel()
            }
        } finally {
            voice.disconnect()
            _state.update { it.copy(micWanted = false, voice = VoiceSnapshot(), voiceIssue = null) }
        }
    }

    /** Menyambung suara, menyambung ulang dengan jeda yang makin panjang, dan menyamakan mic dengan state. */
    private suspend fun voiceLoop() = coroutineScope {
        val id = roomId ?: return@coroutineScope
        launch { voice.snapshot.collect { snap -> _state.update { it.copy(voice = snap) } } }
        launch {
            _state.map { it.shouldTransmit }.distinctUntilChanged().collect { transmit ->
                if (!voice.setMicEnabled(transmit) && transmit) {
                    _state.update { it.copy(micWanted = false, message = RoomMessage.MIC_FAILED) }
                    pushMicFlag()
                }
            }
        }
        var wait = RETRY_FIRST_MS
        var seenRetry = retryRequests.value
        while (_state.value.closed == null) {
            val snap = voice.snapshot.value
            when {
                snap.connection == VoiceConnection.CONNECTED -> wait = RETRY_FIRST_MS
                snap.connection == VoiceConnection.IDLE || (snap.connection == VoiceConnection.FAILED && snap.retryable) -> {
                    connectVoice(id)
                    if (voice.snapshot.value.connection != VoiceConnection.CONNECTED) wait = (wait * 2).coerceAtMost(RETRY_MAX_MS)
                }
            }
            // Bangun lebih awal kalau pengguna menekan "Coba lagi".
            val asked = withTimeoutOrNull(wait) { retryRequests.first { it != seenRetry } }
            if (asked != null) {
                seenRetry = asked
                wait = RETRY_FIRST_MS
                if (voice.snapshot.value.connection != VoiceConnection.CONNECTED) voice.disconnect()
            }
        }
    }

    private suspend fun connectVoice(id: String) {
        // Sambungan baru selalu sebagai pendengar: mic tidak pernah hidup sendiri.
        if (_state.value.micWanted) {
            _state.update { it.copy(micWanted = false) }
            pushMicFlag()
        }
        when (val r = repo.voiceTicket(id)) {
            is RoomResult.Ok -> try {
                voice.connect(r.value.url, r.value.token)
                _state.update { it.copy(voiceIssue = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(voiceIssue = VoiceIssue.FAILED) }
            }
            is RoomResult.Fail -> _state.update {
                it.copy(voiceIssue = if (r.error == RoomError.VOICE_UNAVAILABLE) VoiceIssue.NOT_CONFIGURED else VoiceIssue.FAILED)
            }
        }
    }

    fun retryVoice() {
        retryRequests.value += 1
    }

    /**
     * Polling sampai room ditutup. Jalankan di dalam `repeatOnLifecycle(STARTED)` supaya berhenti saat app di latar belakang
     * dan lanjut (dengan rev terakhir) saat kembali.
     */
    suspend fun pollLoop() {
        val id = roomId ?: return
        var fails = 0
        while (_state.value.closed == null) {
            when (val r = repo.state(id, _state.value.room?.rev ?: 0L)) {
                is RoomResult.Ok -> {
                    fails = 0
                    r.value?.let(::applyRoom)
                    _state.update { it.copy(offline = false) }
                    // Tambal kalau status mic di server tertinggal (mis. permintaan sebelumnya gagal).
                    val s = _state.value
                    val mine = s.myMember
                    if (mine != null && !mine.mutedByHost && mine.micMuted == s.micWanted) pushMicFlag()
                }
                is RoomResult.Fail -> when (r.error) {
                    RoomError.KICKED -> close(RoomClosedReason.KICKED)
                    RoomError.NOT_FOUND, RoomError.FORBIDDEN -> close(RoomClosedReason.ROOM_GONE)
                    else -> {
                        fails++
                        if (fails >= 2) _state.update { it.copy(offline = true) }
                    }
                }
            }
            delay(pollMs)
        }
    }

    // ---- Aksi Host ----

    /** Minta konfirmasi sebelum mengeluarkan peserta. */
    fun askKick(target: String) = ask(target, RoomRules::canKick) { PendingHostAction.Kick(it) }

    /** Minta konfirmasi sebelum menyerahkan kontrol. */
    fun askTransferControl(target: String) = ask(target, RoomRules::canTransferControl) { PendingHostAction.TransferControl(it) }

    fun cancelPending() = _state.update { it.copy(pending = null) }

    fun confirmPending() {
        when (val p = _state.value.pending) {
            is PendingHostAction.Kick -> hostAction(p.target, RoomRules::canKick) { id -> repo.kick(id, p.target) }
            is PendingHostAction.TransferControl -> hostAction(p.target, RoomRules::canTransferControl) { id -> repo.transferControl(id, p.target) }
            null -> Unit
        }
    }

    /** Host membisukan ([muted] = true) atau mengizinkan lagi ([muted] = false) mic peserta. Tanpa konfirmasi karena bisa dibatalkan. */
    fun hostMute(target: String, muted: Boolean) =
        hostAction(target, RoomRules::canHostMute) { id -> repo.hostMute(id, target, muted) }

    // ---- Aksi peserta ----

    fun toggleMyMic() {
        val s = _state.value
        val me = s.myMember ?: return
        when {
            // Mematikan mic selalu boleh dan langsung berlaku, tanpa menunggu server.
            s.micOn -> _state.update { it.copy(micWanted = false) }
            me.mutedByHost -> {
                _state.update { it.copy(message = RoomMessage.MIC_LOCKED_BY_HOST) }
                return
            }
            !s.voiceConnected -> {
                _state.update { it.copy(message = RoomMessage.VOICE_NOT_READY) }
                return
            }
            else -> _state.update { it.copy(micWanted = true) }
        }
        pushMicFlag()
    }

    /** Beri tahu server status mic terbaru. Berurutan, dan selalu mengirim keinginan paling akhir. */
    private fun pushMicFlag() {
        val id = roomId ?: return
        viewModelScope.launch {
            micPush.withLock {
                val s = _state.value
                val mine = s.myMember ?: return@withLock
                val muted = !s.micWanted
                if (s.closed != null || mine.mutedByHost || mine.micMuted == muted) return@withLock
                when (val r = repo.setMyMic(id, muted)) {
                    is RoomResult.Ok -> applyRoom(r.value)
                    is RoomResult.Fail -> _state.update {
                        it.copy(micWanted = if (muted) it.micWanted else false, message = r.error.toMessage())
                    }
                }
            }
        }
    }

    // ---- Suara peserta lain (hanya di HP ini) ----

    fun setPeerVolume(target: String, volume: Float) = changePeerAudio(target) { it.copy(volume = volume.coerceIn(0f, 1f)) }

    fun toggleLocalMute(target: String) = changePeerAudio(target) { it.copy(mutedForMe = !it.mutedForMe) }

    private fun changePeerAudio(target: String, change: (PeerAudio) -> PeerAudio) {
        val s = _state.value
        val owner = s.me ?: return
        if (target.equals(owner, ignoreCase = true)) return
        val next = change(s.audioOf(target))
        voice.setPeerGain(target, next.gain)
        audioStore.save(owner, target, next)
        _state.update { it.copy(peerAudio = it.peerAudio + (target.lowercase() to next)) }
    }

    /** Matikan mic sendiri (mis. saat aplikasi tidak lagi terlihat). Selalu boleh. */
    fun muteMyMic() {
        if (!_state.value.micWanted) return
        _state.update { it.copy(micWanted = false) }
        pushMicFlag()
    }

    fun leave() {
        val id = roomId ?: return
        // Tutup layar dulu supaya tidak menunggu jaringan; permintaan keluar tetap diselesaikan di latar belakang.
        close(RoomClosedReason.LEFT)
        voice.disconnect()
        viewModelScope.launch { withContext(NonCancellable) { repo.leave(id) } }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    override fun onCleared() {
        voice.disconnect()
    }

    // ---- Internal ----

    private fun ask(target: String, allowed: (RoomMember?, RoomMember) -> Boolean, make: (String) -> PendingHostAction) {
        val s = _state.value
        val tm = s.room?.member(target) ?: return
        if (!allowed(s.myMember, tm)) {
            _state.update { it.copy(message = RoomMessage.NOT_ALLOWED) }
            return
        }
        _state.update { it.copy(pending = make(tm.username)) }
    }

    private fun hostAction(
        target: String,
        allowed: (RoomMember?, RoomMember) -> Boolean,
        call: suspend (roomId: String) -> RoomResult<LiveRoom>,
    ) {
        val id = roomId ?: return
        val s = _state.value
        val tm = s.room?.member(target) ?: return
        if (!allowed(s.myMember, tm)) {
            _state.update { it.copy(pending = null, message = RoomMessage.NOT_ALLOWED) }
            return
        }
        if (s.busyTarget != null) return
        _state.update { it.copy(busyTarget = tm.username, pending = null) }
        viewModelScope.launch {
            when (val r = call(id)) {
                is RoomResult.Ok -> {
                    applyRoom(r.value)
                    _state.update { it.copy(busyTarget = null) }
                }
                is RoomResult.Fail -> _state.update { it.copy(busyTarget = null, message = r.error.toMessage()) }
            }
        }
    }

    /** Jangan pernah mundur ke versi yang lebih lama (polling dan hasil aksi bisa saling menyalip). */
    private fun applyRoom(room: LiveRoom) {
        loadPeerAudio(room)
        _state.update { s ->
            val current = s.room
            if (current != null && room.rev < current.rev) return@update s
            // Dibisukan Host: keinginan membuka mic dibatalkan, jadi tidak hidup sendiri saat kunci dilepas.
            val locked = room.member(s.me)?.mutedByHost == true
            s.copy(room = room, micWanted = s.micWanted && !locked)
        }
    }

    /** Terapkan volume tersimpan untuk peserta yang baru terlihat. */
    private fun loadPeerAudio(room: LiveRoom) {
        val s = _state.value
        val owner = s.me ?: return
        val fresh = room.members
            .map { it.username.lowercase() }
            .filter { it != owner.lowercase() && it !in s.peerAudio }
            .associateWith { audioStore.load(owner, it) }
        if (fresh.isEmpty()) return
        fresh.forEach { (name, audio) -> voice.setPeerGain(name, audio.gain) }
        _state.update { it.copy(peerAudio = it.peerAudio + fresh) }
    }

    private fun close(reason: RoomClosedReason) = _state.update { if (it.closed == null) it.copy(closed = reason) else it }

    private fun RoomError.toMessage(): RoomMessage = when (this) {
        RoomError.NETWORK -> RoomMessage.NETWORK
        RoomError.FORBIDDEN -> RoomMessage.NOT_ALLOWED
        RoomError.RATE_LIMITED -> RoomMessage.RATE_LIMITED
        else -> RoomMessage.UNKNOWN
    }

    private companion object {
        const val RETRY_FIRST_MS = 2_000L
        const val RETRY_MAX_MS = 30_000L
    }
}
