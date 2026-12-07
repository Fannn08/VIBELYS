package com.zann.music.ui.screens.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zann.music.data.profile.ProfileStore
import com.zann.music.data.room.ChatLog
import com.zann.music.data.room.ChatMessage
import com.zann.music.data.room.ChatStatus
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
import com.zann.music.data.room.watch.NoopWatchPlayer
import com.zann.music.data.room.watch.WatchClock
import com.zann.music.data.room.watch.WatchCommand
import com.zann.music.data.room.watch.WatchKind
import com.zann.music.data.room.watch.WatchPlayer
import com.zann.music.data.room.watch.WatchPlayerStatus
import com.zann.music.data.room.watch.WatchSources
import com.zann.music.data.room.watch.WatchState
import com.zann.music.data.room.watch.WatchSync
import com.zann.music.data.youtube.YtAvatars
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
import java.util.UUID

/** Pesan sekali tampil; UI menampilkannya lalu memanggil [LiveRoomViewModel.messageShown]. */
enum class RoomMessage {
    NOT_ALLOWED, NETWORK, MIC_LOCKED_BY_HOST, VOICE_NOT_READY, MIC_FAILED, RATE_LIMITED, UNKNOWN,
    INVALID_SOURCE, WATCH_FAILED, INVALID_MESSAGE, INVALID_IMAGE,
}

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
    /** Status nobar terakhir dari server (null = tidak ada nobar). */
    val watch: WatchState? = null,
    /** Keadaan pemutar nobar di HP ini (memuat, buffering, error, durasi). */
    val watchPlayer: WatchPlayerStatus = WatchPlayerStatus(),
    /** Host sedang mengirim perintah memuat video baru. */
    val watchBusy: Boolean = false,
    /** Pesan chat: terkonfirmasi (urut id server) lalu pesan lokal yang masih dikirim / gagal. */
    val chat: List<ChatMessage> = emptyList(),
    /** Id pesan terkonfirmasi terbaru yang sudah dilihat pengguna (tab Chat terbuka). */
    val chatReadId: Long = 0L,
) {
    val myMember: RoomMember? get() = room?.member(me)
    val isHost: Boolean get() = myMember?.isHost == true
    val voiceConnected: Boolean get() = voice.connection == VoiceConnection.CONNECTED
    val micOn: Boolean get() = micWanted && myMember?.mutedByHost != true

    /** Id pesan terkonfirmasi terbaru di daftar (0 = belum ada). */
    val chatNewestId: Long get() = chat.maxOfOrNull { if (it.status == ChatStatus.SENT) it.id else 0L } ?: 0L

    /** Jumlah pesan orang lain yang belum dilihat (untuk lencana di tab Chat). */
    val chatUnread: Int
        get() = chat.count { it.status == ChatStatus.SENT && it.id > chatReadId && !it.user.equals(me, ignoreCase = true) }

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
    private val watchPlayer: WatchPlayer = NoopWatchPlayer(),
    private val clock: () -> Long = WatchClock::now,
    /** Pembuat `cid` chat: 8-36 karakter huruf/angka/_/-. Bawaan 32 karakter hex acak. */
    private val newCid: () -> String = { UUID.randomUUID().toString().replace("-", "") },
) : ViewModel() {
    /** Pemutar nobar milik sesi ini; layar menempelkan SurfaceView ke sini. */
    val player: WatchPlayer get() = watchPlayer

    private val _state = MutableStateFlow(LiveRoomUiState())
    val state: StateFlow<LiveRoomUiState> = _state.asStateFlow()

    private var roomId: String? = null

    /** Room yang sedang dipegang sesi ini (null sebelum [start]). */
    val currentRoomId: String? get() = roomId

    private val micPush = Mutex()
    private val watchPush = Mutex()

    // Sinkron nobar
    private var lastWatchSeq = -1L
    private var lastSeekAt = -WatchSync.SEEK_COOLDOWN_MS
    private var hostQuietUntil = 0L
    private val retryRequests = MutableStateFlow(0)

    // Chat
    private val chatPush = Mutex()
    private val chatFetch = Mutex()

    /** Id pesan terbesar yang sudah diambil lewat `chat/list`. Hanya dimajukan oleh `chat/list`, TIDAK oleh `chat/send`. */
    private var chatLastId = 0L

    /**
     * Isi JPEG foto yang sedang dikirim / gagal terkirim, per `cid`, supaya "Coba lagi" tidak perlu membaca ulang dari galeri.
     * Dibuang saat terkirim, dibuang pengguna, atau room dimulai ulang.
     */
    private val imageBytes = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()

    /** Aman dipanggil berulang untuk room yang sama. Room yang sudah ditutup (keluar lalu masuk lagi) dimulai bersih. */
    fun start(id: String) {
        if (roomId == id && _state.value.closed == null) return
        voice.disconnect()
        watchPlayer.stop()
        lastWatchSeq = -1L
        hostQuietUntil = 0L
        chatLastId = 0L
        imageBytes.clear()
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
                val watching = launch { watchLoops() }
                pollLoop()
                audio.cancel()
                watching.cancel()
            }
        } finally {
            voice.disconnect()
            watchPlayer.stop()
            _state.update {
                it.copy(micWanted = false, voice = VoiceSnapshot(), voiceIssue = null, watch = null, watchPlayer = WatchPlayerStatus())
            }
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
            when (val r = repo.poll(id, _state.value.room?.rev ?: 0L)) {
                is RoomResult.Ok -> {
                    fails = 0
                    r.value.room?.let(::applyRoom)
                    if (r.value.hasWatch) applyWatch(r.value.watch)
                    // Chat tidak di-polling sendiri: ambil hanya kalau id terbaru di server naik.
                    r.value.chat?.let { head -> if (head > chatLastId) fetchChat(id) }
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

    // ---- Nobar (Watch Party) ----

    /** Sinkron penonton dan detak Host. Berjalan di dalam [runSession]. */
    private suspend fun watchLoops() = coroutineScope {
        launch {
            var wasEnded = false
            watchPlayer.status.collect { st ->
                _state.update { it.copy(watchPlayer = st) }
                // Video selesai di HP Host: jedakan nobar di akhir supaya penonton tidak mengulang.
                if (st.ended && !wasEnded && _state.value.isHost && _state.value.watch != null) {
                    val end = if (st.durationMs > 0) st.durationMs else watchPlayer.positionMs()
                    sendWatch(WatchCommand.Pause(end))
                }
                wasEnded = st.ended
            }
        }
        launch { hostBeat() }
    }

    /** Tiap [WatchSync.HOST_SYNC_MS] Host mengirim posisi aslinya; kalau status play/pause berbeda dari server, ditegaskan ulang. */
    private suspend fun hostBeat() {
        while (_state.value.closed == null) {
            delay(WatchSync.HOST_SYNC_MS)
            val s = _state.value
            val server = s.watch ?: continue
            val st = watchPlayer.status.value
            if (!s.isHost || st.loadedKey != server.sourceKey || st.busy || st.error != null) continue
            val pos = watchPlayer.positionMs()
            when {
                st.playWhenReady != server.playing ->
                    sendWatch(if (st.playWhenReady) WatchCommand.Play(pos) else WatchCommand.Pause(pos))
                st.playWhenReady -> sendWatch(WatchCommand.Sync(pos), quiet = false)
            }
        }
    }

    private fun applyWatch(w: WatchState?) {
        _state.update { it.copy(watch = w) }
        val now = clock()
        if (_state.value.isHost) {
            // Host yang menggerakkan nobar; abaikan status server selama perintahnya masih "terbang".
            if (now < hostQuietUntil) return
            // Kecuali pemutarnya kosong (Host baru, atau aplikasi dibuka ulang): ikuti server sekali.
            if (watchPlayer.status.value.loadedKey != null || w == null) return
        }
        reconcileViewer(w, now)
    }

    private fun reconcileViewer(w: WatchState?, now: Long) {
        val st = watchPlayer.status.value
        val snap = WatchSync.PlayerSnapshot(st.loadedKey, watchPlayer.positionMs(), st.playWhenReady, st.busy)
        val steps = WatchSync.reconcile(w, now, snap, lastSeekAt, lastWatchSeq)
        if (w != null) lastWatchSeq = w.seq
        for (step in steps) when (step) {
            WatchSync.Step.Stop -> watchPlayer.stop()
            is WatchSync.Step.Load -> watchPlayer.load(step.state.sourceKey, step.state.kind, step.state.url, step.startMs, step.state.playing)
            WatchSync.Step.Play -> watchPlayer.play()
            WatchSync.Step.Pause -> watchPlayer.pause()
            is WatchSync.Step.SeekTo -> {
                watchPlayer.seekTo(step.ms)
                lastSeekAt = now
            }
        }
    }

    /** Host memuat video dari teks tautan. Server dulu: kalau ditolak, pemutar Host tidak berubah. */
    fun hostLoadSource(raw: String) = loadParsedSource(WatchSources.parse(raw))

    /**
     * Host memutar video YouTube yang dipilih dari Beranda YouTube Nobar. [title] = judul asli video
     * (disimpan di server, maks 120 karakter, dan dilihat semua anggota room); [channel] = nama channel pemilik
     * video (maks 80 karakter) dan [channelAvatar] = alamat foto profil channel (hanya host Google / YouTube yang
     * diterima) untuk panel Detail Nonton semua anggota.
     */
    fun hostLoadYouTube(videoId: String, title: String, channel: String = "", channelAvatar: String = "") {
        val clean = WatchSources.youtubeId(videoId)
        val src = if (clean == null) null else WatchSources.Parsed(
            kind = WatchKind.YOUTUBE,
            url = "https://www.youtube.com/watch?v=$clean",
            suggestedTitle = title.trim().ifBlank { "YouTube" }.take(YOUTUBE_TITLE_MAX),
            suggestedChannel = channel.trim().take(YOUTUBE_CHANNEL_MAX),
            suggestedChannelAvatar = YtAvatars.clean(channelAvatar).orEmpty(),
        )
        loadParsedSource(src)
    }

    private fun loadParsedSource(src: WatchSources.Parsed?) {
        val id = roomId ?: return
        val s = _state.value
        if (!s.isHost) {
            _state.update { it.copy(message = RoomMessage.NOT_ALLOWED) }
            return
        }
        if (s.watchBusy) return
        if (src == null) {
            _state.update { it.copy(message = RoomMessage.INVALID_SOURCE) }
            return
        }
        _state.update { it.copy(watchBusy = true) }
        hostQuietUntil = clock() + WatchSync.HOST_QUIET_MS
        viewModelScope.launch {
            watchPush.withLock {
                when (val r = repo.watch(id, WatchCommand.Load(src.kind, src.url, src.suggestedTitle, posMs = 0L, playing = true, channel = src.suggestedChannel, channelAvatar = src.suggestedChannelAvatar))) {
                    is RoomResult.Ok -> {
                        val w = r.value
                        if (w != null) {
                            lastWatchSeq = w.seq
                            watchPlayer.load(w.sourceKey, w.kind, w.url, w.expectedPosMs(clock()), w.playing)
                        }
                        hostQuietUntil = clock() + HOST_QUIET_AFTER_OK_MS
                        _state.update { it.copy(watch = w, watchBusy = false) }
                    }
                    is RoomResult.Fail -> _state.update { it.copy(watchBusy = false, message = r.error.toMessage()) }
                }
            }
        }
    }

    /** Host memutar / menjeda. Pemutar Host berubah langsung; server mengikuti. */
    fun hostTogglePlay() {
        val st = watchPlayer.status.value
        if (!_state.value.isHost || st.loadedKey == null || st.loading) return
        if (st.ended) {
            watchPlayer.seekTo(0L)
            watchPlayer.play()
            sendWatch(WatchCommand.Seek(0L))
            sendWatch(WatchCommand.Play(0L))
            return
        }
        val pos = watchPlayer.positionMs()
        if (st.playWhenReady) {
            watchPlayer.pause()
            sendWatch(WatchCommand.Pause(pos))
        } else {
            watchPlayer.play()
            sendWatch(WatchCommand.Play(pos))
        }
    }

    fun hostSeekTo(ms: Long) {
        val st = watchPlayer.status.value
        if (!_state.value.isHost || st.loadedKey == null || st.loading) return
        val max = if (st.durationMs > 0) st.durationMs else Long.MAX_VALUE
        val target = ms.coerceIn(0L, max)
        watchPlayer.seekTo(target)
        sendWatch(WatchCommand.Seek(target))
    }

    fun hostSeekBy(deltaMs: Long) = hostSeekTo(watchPlayer.positionMs() + deltaMs)

    /** Host menghentikan nobar untuk semua orang. */
    fun hostStopWatch() {
        val id = roomId ?: return
        if (!_state.value.isHost) return
        hostQuietUntil = clock() + WatchSync.HOST_QUIET_MS
        viewModelScope.launch {
            watchPush.withLock {
                when (val r = repo.watch(id, WatchCommand.Clear)) {
                    is RoomResult.Ok -> {
                        watchPlayer.stop()
                        hostQuietUntil = clock() + HOST_QUIET_AFTER_OK_MS
                        _state.update { it.copy(watch = null) }
                    }
                    is RoomResult.Fail -> _state.update { it.copy(message = r.error.toMessage()) }
                }
            }
        }
    }

    /** Muat ulang video yang gagal (stream kedaluwarsa / jaringan), dari status server terakhir. */
    fun retryWatch() {
        val w = _state.value.watch ?: return
        watchPlayer.stop()
        lastSeekAt = -WatchSync.SEEK_COOLDOWN_MS
        reconcileViewer(w, clock())
    }

    /** Kirim perintah ke server secara berurutan. [quiet] = abaikan polling lama sebentar supaya tidak menimpa perintah ini. */
    private fun sendWatch(cmd: WatchCommand, quiet: Boolean = true) {
        val id = roomId ?: return
        if (quiet) hostQuietUntil = clock() + WatchSync.HOST_QUIET_MS
        viewModelScope.launch {
            watchPush.withLock {
                when (val r = repo.watch(id, cmd)) {
                    is RoomResult.Ok -> {
                        if (quiet) hostQuietUntil = clock() + HOST_QUIET_AFTER_OK_MS
                        _state.update { it.copy(watch = r.value) }
                    }
                    is RoomResult.Fail -> _state.update { it.copy(message = r.error.toMessage()) }
                }
            }
        }
    }

    // ---- Chat ----

    /**
     * Ambil pesan baru dari server sampai kosong. Satu pengambilan pada satu waktu; kalau gagal diam saja,
     * polling berikutnya (2,5 dtk) mencoba lagi karena id terbaru di server masih lebih besar dari [chatLastId].
     * Berjalan terpisah dari [pollLoop] supaya jaringan lambat tidak menunda polling room dan nobar.
     */
    private fun fetchChat(id: String) {
        viewModelScope.launch {
            if (!chatFetch.tryLock()) return@launch
            try {
                repeat(CHAT_MAX_ROUNDS) {
                    val page = when (val r = repo.chatList(id, chatLastId)) {
                        is RoomResult.Ok -> r.value
                        is RoomResult.Fail -> {
                            if (r.error == RoomError.KICKED) close(RoomClosedReason.KICKED)
                            return@launch
                        }
                    }
                    val before = chatLastId
                    if (page.last > chatLastId) chatLastId = page.last
                    _state.update { it.copy(chat = ChatLog.mergeServer(it.chat, page.messages, it.me)) }
                    // Muat pertama (after = 0) sudah memberi `last` = id terbaru. Selain itu, lanjut hanya kalau halaman penuh.
                    if (before == 0L || page.messages.size < ChatLog.PAGE_SIZE || chatLastId == before) return@launch
                }
            } finally {
                chatFetch.unlock()
            }
        }
    }

    /**
     * Kirim pesan secara optimis: baris langsung muncul (status mengirim) dengan `cid` acak, lalu dikonfirmasi
     * server. Mengembalikan false kalau pesan tidak diterima (kosong / sesi tertutup) supaya UI tidak mengosongkan kolom ketik.
     */
    fun sendChat(raw: String): Boolean {
        val id = roomId ?: return false
        val s = _state.value
        val me = s.me ?: return false
        if (s.closed != null || s.myMember == null) return false
        val text = raw.trim().take(ChatLog.MAX_LENGTH)
        if (text.isEmpty()) return false
        val cid = newCid()
        _state.update { it.copy(chat = ChatLog.append(it.chat, ChatLog.pending(me, text, cid, System.currentTimeMillis()))) }
        pushChat(id, cid)
        return true
    }

    /**
     * Kirim foto ke chat secara optimis, seperti [sendChat]: gelembung foto langsung muncul (dari [localPath]) dengan status
     * mengirim, lalu dikonfirmasi server. [bytes] = JPEG yang sudah dikecilkan, [caption] = keterangan (boleh kosong).
     * false = tidak diterima (sesi tertutup / bukan anggota / terlalu banyak foto yang masih mengantre).
     */
    fun sendChatImage(bytes: ByteArray, localPath: String, caption: String): Boolean {
        val id = roomId ?: return false
        val s = _state.value
        val me = s.me ?: return false
        if (s.closed != null || s.myMember == null || bytes.isEmpty()) return false
        if (s.chat.count { it.isImage && it.status != ChatStatus.SENT } >= MAX_PENDING_IMAGES) {
            _state.update { it.copy(message = RoomMessage.RATE_LIMITED) }
            return false
        }
        val cid = newCid()
        imageBytes[cid] = bytes
        val note = caption.trim().take(ChatLog.MAX_LENGTH)
        _state.update { it.copy(chat = ChatLog.append(it.chat, ChatLog.pendingImage(me, note, cid, System.currentTimeMillis(), localPath))) }
        pushChat(id, cid)
        return true
    }

    /** Unduh isi foto chat [mediaId]. Fail(NOT_FOUND) = sudah kedaluwarsa di server; null = belum ada sesi room. */
    suspend fun chatImageBytes(mediaId: Long): RoomResult<ByteArray>? {
        val id = roomId ?: return null
        return repo.chatMedia(id, mediaId)
    }

    /** Kirim ulang pesan yang gagal. `cid` sama, jadi kalau ternyata dulu sampai ke server tidak jadi ganda. */
    fun retryChat(cid: String) {
        val id = roomId ?: return
        _state.value.chat.firstOrNull { it.cid == cid && it.status == ChatStatus.FAILED } ?: return
        _state.update { it.copy(chat = ChatLog.setStatus(it.chat, cid, ChatStatus.SENDING)) }
        pushChat(id, cid)
    }

    /** Buang pesan yang gagal terkirim. */
    fun discardChat(cid: String) {
        _state.update { s ->
            val failed = s.chat.any { it.cid == cid && it.status == ChatStatus.FAILED }
            if (failed) {
                imageBytes.remove(cid)
                s.copy(chat = ChatLog.remove(s.chat, cid))
            } else s
        }
    }

    /** Tab Chat sedang dilihat: semua pesan sampai yang terbaru dianggap terbaca. */
    fun markChatRead() {
        _state.update { s ->
            val newest = s.chatNewestId
            if (newest > s.chatReadId) s.copy(chatReadId = newest) else s
        }
    }

    /** Berurutan lewat [chatPush] supaya urutan pesan di server sama dengan urutan kirim (teks maupun foto). */
    private fun pushChat(id: String, cid: String) {
        viewModelScope.launch {
            chatPush.withLock {
                // Sudah dibuang pengguna, atau sudah diambil alih pesan dari polling: tidak perlu dikirim lagi.
                val p = _state.value.chat.firstOrNull { it.cid == cid && it.status != ChatStatus.SENT }
                    ?: run { imageBytes.remove(cid); return@withLock }
                _state.update { it.copy(chat = ChatLog.setStatus(it.chat, cid, ChatStatus.SENDING)) }
                val result: RoomResult<ChatMessage> = if (p.isImage) {
                    val bytes = imageBytes[cid]
                    if (bytes == null) RoomResult.Fail(RoomError.UNKNOWN) else repo.chatSendImage(id, bytes, p.text, cid)
                } else {
                    repo.chatSend(id, p.text, cid)
                }
                when (val r = result) {
                    is RoomResult.Ok -> {
                        imageBytes.remove(cid)
                        _state.update { it.copy(chat = ChatLog.confirm(it.chat, cid, r.value)) }
                    }
                    is RoomResult.Fail -> when (r.error) {
                        RoomError.KICKED -> close(RoomClosedReason.KICKED)
                        RoomError.INVALID_MESSAGE, RoomError.INVALID_IMAGE -> {
                            imageBytes.remove(cid)
                            _state.update {
                                it.copy(
                                    chat = ChatLog.remove(it.chat, cid),
                                    message = if (r.error == RoomError.INVALID_IMAGE) RoomMessage.INVALID_IMAGE else RoomMessage.INVALID_MESSAGE,
                                )
                            }
                        }
                        // Sengaja tidak menutup room di NOT_FOUND / FORBIDDEN: server lama bisa menjawab 404 untuk rute chat.
                        // Room yang benar-benar hilang ditangani pollLoop.
                        else -> _state.update {
                            it.copy(chat = ChatLog.setStatus(it.chat, cid, ChatStatus.FAILED), message = r.error.toMessage())
                        }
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
        watchPlayer.stop()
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
        RoomError.INVALID_SOURCE -> RoomMessage.INVALID_SOURCE
        RoomError.NO_SOURCE -> RoomMessage.WATCH_FAILED
        RoomError.INVALID_MESSAGE -> RoomMessage.INVALID_MESSAGE
        RoomError.INVALID_IMAGE -> RoomMessage.INVALID_IMAGE
        else -> RoomMessage.UNKNOWN
    }

    private companion object {
        const val RETRY_FIRST_MS = 2_000L
        const val RETRY_MAX_MS = 30_000L
        const val HOST_QUIET_AFTER_OK_MS = 1_500L
        const val CHAT_MAX_ROUNDS = 5
        const val MAX_PENDING_IMAGES = 3

        /** Sama dengan WATCH_TITLE_MAX di admin-server/src/room.js. */
        const val YOUTUBE_TITLE_MAX = 120
        const val YOUTUBE_CHANNEL_MAX = 80
    }
}
