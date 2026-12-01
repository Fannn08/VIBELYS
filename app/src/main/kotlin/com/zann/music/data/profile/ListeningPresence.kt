package com.zann.music.data.profile

import com.zann.music.data.friends.FriendsApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Status "sedang mendengarkan" (gaya Rich Presence Discord).
 * - [now] dipakai profil sendiri untuk menampilkan lagu yang sedang diputar, langsung dari pemutar.
 * - Lagu yang sama dikirim ke server (teman bisa melihatnya di profil), dibatasi 1 kali per menit
 *   kecuali lagu atau status pemutaran berubah.
 */
object ListeningPresence {
    data class Now(val title: String, val artist: String, val artwork: String?, val playing: Boolean)

    private val _now = MutableStateFlow<Now?>(null)
    val now: StateFlow<Now?> = _now.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastKey: String? = null
    private var lastSentAt = 0L

    /** Dipanggil dari pemutar setiap kali item atau status pemutaran berubah. title kosong = berhenti. */
    fun update(title: String?, artist: String?, artwork: String?, playing: Boolean) {
        val t = title?.trim().orEmpty()
        // Hanya URL http(s) yang bisa dimuat teman; URI lokal (lagu unduhan) dilewati.
        val art = artwork?.takeIf { it.startsWith("http") }
        val n = if (t.isEmpty()) null else Now(t, artist?.trim().orEmpty(), art, playing)
        _now.value = n
        val key = n?.let { "${it.title}|${it.artist}|${it.playing}" }
        val nowMs = System.currentTimeMillis()
        if (key == lastKey && nowMs - lastSentAt < 60_000L) return
        lastKey = key
        lastSentAt = nowMs
        scope.launch {
            val share = ProfileExtras.data.value.showListening
            if (n == null || !share) FriendsApi.setListening(null) else FriendsApi.setListening(n)
        }
    }

    /** Dipanggil saat pengguna mematikan 'tampilkan lagu': status di server langsung dihapus. */
    fun clearRemote() {
        scope.launch { FriendsApi.setListening(null) }
    }
}
