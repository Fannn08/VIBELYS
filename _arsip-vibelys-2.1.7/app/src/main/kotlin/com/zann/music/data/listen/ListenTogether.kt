package com.zann.music.data.listen

import com.zann.music.data.profile.AccountSync
import com.zann.music.data.youtube.SimpleItem
import com.zann.music.playback.PlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Dengar bersama: host mengundang teman, teman menerima, lalu host mengirim lagu dan posisinya.
 * Tamu menyamakan lagu dan posisi lewat polling server. Berjalan selama aplikasi terbuka.
 */
object ListenTogether {
    data class HostState(
        val id: String, val title: String, val artist: String, val artwork: String?,
        val position: Long, val playing: Boolean, val sentAt: Long,
    )

    /** role: none, host, atau guest. host/guest berarti sedang ada ruang. */
    data class Status(
        val role: String = "none", val host: String? = null, val guest: String? = null,
        val accepted: Boolean = false, val state: HostState? = null,
    )

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build() }

    /** Mulai polling. Aman dipanggil berkali-kali. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            while (isActive) {
                runCatching { tick() }
                // Lebih sering kalau sedang ada ruang atau undangan; jarang kalau tidak ada.
                delay(if (_status.value.role == "none") 15_000L else 3_000L)
            }
        }
    }

    private suspend fun call(path: String, extra: JSONObject.() -> Unit = {}): JSONObject? = withContext(Dispatchers.IO) {
        val cred = AccountSync.credentials() ?: return@withContext null
        val body = JSONObject().put("u", cred.username).put("s", cred.secret).apply(extra)
        runCatching {
            val req = Request.Builder()
                .url(cred.baseUrl.trimEnd('/') + "/v1/listen/" + path)
                .header("x-zann-key", cred.key)
                .post(body.toString().toRequestBody(JSON))
                .build()
            client.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) null else JSONObject(text)
            }
        }.getOrNull()
    }

    private suspend fun tick() {
        val r = call("status") ?: return
        val st = parseStatus(r)
        _status.value = st
        when (st.role) {
            "host" -> if (st.accepted) pushHostState()
            "guest" -> if (st.accepted) st.state?.let { applyGuestState(it) }
        }
    }

    private fun parseStatus(r: JSONObject): Status {
        val role = r.optString("role", "none")
        if (role == "none") return Status()
        val s = r.optJSONObject("state")
        val state = s?.let {
            HostState(
                id = it.optString("id"), title = it.optString("title"), artist = it.optString("artist"),
                artwork = it.optString("artwork").takeIf { a -> a.isNotBlank() },
                position = it.optLong("position"), playing = it.optBoolean("playing"), sentAt = it.optLong("sentAt"),
            )
        }?.takeIf { it.id.isNotBlank() }
        return Status(
            role = role,
            host = r.optString("host").takeIf { it.isNotBlank() },
            guest = r.optString("guest").takeIf { it.isNotBlank() && it != "null" },
            accepted = r.optBoolean("accepted"),
            state = state,
        )
    }

    /** Host: kirim lagu dan posisi yang sedang diputar. Membaca pemutar harus di main thread. */
    private suspend fun pushHostState() {
        val snap = withContext(Dispatchers.Main) {
            val item = PlayerManager.currentItem.value ?: return@withContext null
            Triple(item, PlayerManager.isPlaying.value, PlayerManager.currentPositionMs())
        } ?: return
        val (item, playing, pos) = snap
        call("state") {
            put("id", item.id)
            put("title", item.title)
            put("artist", item.artist)
            put("artwork", item.thumbnail ?: "")
            put("position", pos)
            put("playing", playing)
        }
    }

    /** Tamu: samakan lagu, status putar, dan posisi dengan host. Posisi dikoreksi dengan selisih waktu kirim. */
    private suspend fun applyGuestState(hs: HostState) {
        val elapsed = if (hs.playing && hs.sentAt > 0L) (System.currentTimeMillis() - hs.sentAt).coerceAtLeast(0L) else 0L
        val expected = hs.position + elapsed
        withContext(Dispatchers.Main) {
            val current = PlayerManager.currentItem.value
            if (current?.id != hs.id) {
                val item = SimpleItem(
                    id = hs.id, title = hs.title, artist = hs.artist, thumbnail = hs.artwork,
                    url = SimpleItem.watchUrl(hs.id),
                )
                PlayerManager.setQueue(listOf(item), 0)
                PlayerManager.seekTo(expected)
                return@withContext
            }
            if (hs.playing != PlayerManager.isPlaying.value) PlayerManager.togglePlayPause()
            if (hs.playing && abs(PlayerManager.currentPositionMs() - expected) > 4_000L) PlayerManager.seekTo(expected)
        }
    }

    /** Undang teman. True kalau server menerima. */
    suspend fun invite(username: String): Boolean {
        val ok = call("invite") { put("to", username) } != null
        if (ok) tick()
        return ok
    }

    /** Terima undangan dari host. */
    suspend fun join(host: String) {
        call("join") { put("host", host) }
        tick()
    }

    /** Host menutup ruang, atau tamu keluar. */
    suspend fun leave() {
        call("leave")
        _status.value = Status()
    }
}
