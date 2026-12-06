package com.zann.music.ui.screens.room

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import com.zann.music.data.room.voice.LiveKitVoiceEngine
import com.zann.music.data.room.voice.PrefsPeerAudioStore
import com.zann.music.data.room.watch.ExoWatchPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Sesi Live Room di level APLIKASI: suara LiveKit dan polling status room hidup di sini, bukan di layar.
 * Menutup layar (tombol Back, pindah ke beranda / chat / profil) hanya menciutkan tampilan menjadi mini-bar;
 * sesi baru berakhir saat pengguna menekan "Keluar", dikeluarkan Host, atau room ditutup.
 *
 * Satu room dalam satu waktu: membuka room lain lebih dulu keluar dari room yang sedang diikuti.
 * Semua fungsi dipanggil dari thread utama.
 */
object RoomSession {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _active = MutableStateFlow<LiveRoomViewModel?>(null)

    /** Sesi yang sedang berjalan, atau null kalau pengguna tidak sedang di room. */
    val active: StateFlow<LiveRoomViewModel?> = _active.asStateFlow()

    private val _expanded = MutableStateFlow(false)

    /** true = layar penuh terbuka; false = hanya mini-bar. */
    val expanded: StateFlow<Boolean> = _expanded.asStateFlow()

    private var job: Job? = null

    /** Pemutar nobar milik sesi yang sedang berjalan. Hidup selama sesi, jadi mini-bar tidak memutus video. */
    private var watchPlayer: ExoWatchPlayer? = null

    /**
     * Dipanggil setiap nobar mulai dimuat. Diisi dari MainActivity / VyoraAppRoot untuk menjeda musik aplikasi,
     * mis. `RoomSession.pauseMusic = { PlayerManager.pause() }`.
     */
    @Volatile
    var pauseMusic: () -> Unit = {}
    private var callbacksRegistered = false

    /** Masuk ke [roomId] (atau kembali ke sesi yang sama) dan buka layar penuh. */
    fun open(context: Context, roomId: String) {
        val app = context.applicationContext
        registerCallbacks(app)
        val current = _active.value
        if (current != null && current.currentRoomId == roomId && current.state.value.closed == null) {
            _expanded.value = true
            return
        }
        // Keluar dari room lama dulu supaya tidak ada dua sambungan suara sekaligus.
        current?.leave()
        job?.cancel()
        watchPlayer?.release()

        val player = ExoWatchPlayer(app, beforePlay = { pauseMusic() })
        watchPlayer = player
        val vm = LiveRoomViewModel(voice = LiveKitVoiceEngine(app), audioStore = PrefsPeerAudioStore(app), watchPlayer = player)
        vm.start(roomId)
        _active.value = vm
        _expanded.value = true
        job = scope.launch {
            launch { vm.runSession() }
            // Berakhir (keluar / dikeluarkan / room tutup): beri tahu pengguna sekali, lalu bersihkan.
            val reason = vm.state.map { it.closed }.filterNotNull().first()
            closedText(reason)?.let { Toast.makeText(app, it, Toast.LENGTH_LONG).show() }
            if (_active.value === vm) {
                _active.value = null
                _expanded.value = false
            }
            // Sesi ini sudah selesai: lepaskan pemutarnya (aman dipanggil dua kali).
            player.release()
            if (watchPlayer === player) watchPlayer = null
        }
    }

    /** Tutup layar penuh, sesi tetap jalan (mini-bar muncul). */
    fun collapse() {
        _expanded.value = false
    }

    /** Buka lagi layar penuh dari mini-bar. */
    fun expand() {
        if (_active.value != null) _expanded.value = true
    }

    /** Keluar dari room secara eksplisit. Satu-satunya jalan (selain dikeluarkan Host) yang mengakhiri sesi. */
    fun leave() {
        _active.value?.leave()
    }

    /**
     * Saat seluruh UI aplikasi tersembunyi (HP dikunci / pindah ke aplikasi lain) mic dimatikan: tanpa layanan latar,
     * Android tidak menjamin mic aplikasi tetap boleh dipakai, dan mic tidak boleh menyala tanpa sepengetahuan pengguna.
     * Mendengarkan tetap berjalan selama sistem mengizinkan.
     */
    private fun registerCallbacks(app: Context) {
        if (callbacksRegistered) return
        callbacksRegistered = true
        app.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) _active.value?.muteMyMic()
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Diganti onTrimMemory", ReplaceWith("Unit"))
            override fun onLowMemory() = Unit
        })
    }
}

internal fun closedText(r: RoomClosedReason): String? = when (r) {
    RoomClosedReason.KICKED -> "Kamu dikeluarkan dari room oleh Host"
    RoomClosedReason.ROOM_GONE -> "Room sudah ditutup"
    RoomClosedReason.LEFT -> null
}
