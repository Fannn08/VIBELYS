package com.zann.music.feature.vsocial

import android.content.Context
import com.zann.music.BuildConfig
import com.zann.music.data.room.watch.WatchClock
import com.zann.music.data.room.watch.WatchCommand
import com.zann.music.data.room.watch.WatchKind
import com.zann.music.data.room.watch.WatchState
import com.zann.music.feature.social.SocialIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class VsMember(val username: String, val host: Boolean, val micMuted: Boolean, val mutedByHost: Boolean, val av: Long)

data class VsRoomState(val id: String, val name: String, val isPrivate: Boolean, val host: String, val members: List<VsMember>, val rev: Long) {
    /** Cari anggota berdasarkan username (tanpa peduli huruf besar/kecil). */
    fun member(username: String?): VsMember? =
        if (username == null) null else members.firstOrNull { it.username.equals(username, ignoreCase = true) }
}

data class VsRoomSummary(val id: String, val name: String, val isPrivate: Boolean, val host: String, val count: Int, val max: Int, val joined: Boolean) {
    val full: Boolean get() = count >= max
}

data class VsRoomMsg(val id: Long, val user: String, val text: String, val ts: Long, val cid: String? = null, val pending: Boolean = false, val failed: Boolean = false) {
    val key: String get() = cid ?: "s$id"
}

/** Hasil panggilan: [value] terisi kalau berhasil, kalau tidak [error] berisi kode dari server ("network" = gagal tersambung). */
class VsResult<out T>(val value: T?, val error: String? = null) {
    val ok: Boolean get() = value != null
}

/** Live Room lewat server VIBELYS (admin-server/src/room.js). Tahap 3b: room, anggota, aksi host, chat teks. */
object VsRoomApi {
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build() }

    private suspend fun call(context: Context, path: String, extra: JSONObject.() -> Unit = {}): VsResult<JSONObject> =
        withContext(Dispatchers.IO) {
            val base = BuildConfig.ANALYTICS_URL
            val user = SocialIdentity.current(context.applicationContext)
            val name = user?.username
            if (base.isBlank() || user == null || name == null) return@withContext VsResult(null, "network")
            val body = JSONObject().put("u", name).put("s", user.token).apply(extra)
            try {
                val req = Request.Builder()
                    .url(base.trimEnd('/') + "/v1/room/" + path)
                    .header("x-zann-key", BuildConfig.ANALYTICS_KEY)
                    .post(body.toString().toRequestBody(JSON))
                    .build()
                client.newCall(req).execute().use { r ->
                    val text = r.body?.string().orEmpty()
                    if (r.isSuccessful) VsResult(JSONObject(text.ifBlank { "{}" }))
                    else VsResult(null, runCatching { JSONObject(text).optString("error") }.getOrDefault("").ifBlank { "http_" + r.code })
                }
            } catch (e: Exception) {
                VsResult(null, "network")
            }
        }

    private fun parseRoom(o: JSONObject): VsRoomState {
        val arr = o.optJSONArray("members") ?: JSONArray()
        val members = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { m ->
            VsMember(m.optString("username"), m.optString("role") == "host", m.optBoolean("mic_muted"), m.optBoolean("muted_by_host"), m.optLong("av"))
        }
        return VsRoomState(o.optString("id"), o.optString("name"), o.optString("visibility") == "private", o.optString("host"), members, o.optLong("rev"))
    }

    private fun roomOf(r: VsResult<JSONObject>): VsResult<VsRoomState> {
        val room = r.value?.optJSONObject("room") ?: return VsResult(null, r.error ?: "unknown")
        return VsResult(parseRoom(room))
    }

    suspend fun list(context: Context): VsResult<List<VsRoomSummary>> {
        val r = call(context, "list")
        val o = r.value ?: return VsResult(null, r.error)
        val arr = o.optJSONArray("rooms") ?: JSONArray()
        return VsResult(
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map {
                VsRoomSummary(it.optString("id"), it.optString("name"), it.optString("visibility") == "private", it.optString("host"), it.optInt("count"), it.optInt("max", 20), it.optBoolean("joined"))
            }.filter { it.id.isNotEmpty() },
        )
    }

    suspend fun create(context: Context, name: String, isPrivate: Boolean, password: String?): VsResult<VsRoomState> =
        roomOf(call(context, "create") {
            put("name", name)
            put("visibility", if (isPrivate) "private" else "public")
            if (isPrivate && password != null) put("password", password)
        })

    suspend fun join(context: Context, id: String, password: String?): VsResult<VsRoomState> =
        roomOf(call(context, "join") { put("room", id); if (password != null) put("password", password) })

    suspend fun leave(context: Context, id: String): Boolean = call(context, "leave") { put("room", id) }.ok

    /** [VsResult.value] null dengan error null tidak terjadi; "unchanged" dikembalikan sebagai value = null lewat [PollResult]. */
    class Poll(val room: VsRoomState?, val lastChat: Long?, val hasWatch: Boolean = false, val watch: WatchState? = null)

    suspend fun poll(context: Context, id: String, rev: Long): VsResult<Poll> {
        val r = call(context, "state") { put("room", id); put("rev", rev) }
        val o = r.value ?: return VsResult(null, r.error)
        val room = o.optJSONObject("room")
        if (!o.optBoolean("unchanged") && room == null) return VsResult(null, "unknown")
        return VsResult(Poll(if (o.optBoolean("unchanged")) null else room?.let(::parseRoom), if (o.has("chat")) o.optLong("chat") else null, o.has("watch"), o.optJSONObject("watch")?.let(::parseWatch)))
    }

    suspend fun setMyMic(context: Context, id: String, muted: Boolean) = roomOf(call(context, "mic") { put("room", id); put("muted", muted) })

    /** (url, token) LiveKit berumur pendek. */
    suspend fun voiceTicket(context: Context, id: String): VsResult<Pair<String, String>> {
        val r = call(context, "voice") { put("room", id) }
        val o = r.value ?: return VsResult(null, r.error)
        val url = o.optString("url"); val token = o.optString("token")
        return if (url.isEmpty() || token.isEmpty()) VsResult(null, "voice_unavailable") else VsResult(url to token)
    }

    suspend fun kick(context: Context, id: String, target: String) = roomOf(call(context, "kick") { put("room", id); put("target", target) })

    suspend fun hostMute(context: Context, id: String, target: String, muted: Boolean) =
        roomOf(call(context, "mute") { put("room", id); put("target", target); put("muted", muted) })

    suspend fun transfer(context: Context, id: String, target: String) = roomOf(call(context, "transfer") { put("room", id); put("target", target) })

    private fun parseWatch(o: JSONObject): WatchState? {
        val kind = WatchKind.of(o.optString("kind")) ?: return null
        val url = o.optString("url")
        if (url.isEmpty()) return null
        return WatchState(
            seq = o.optLong("seq"), kind = kind, url = url, title = o.optString("title"), playing = o.optBoolean("playing"),
            posMs = o.optLong("pos_ms").coerceAtLeast(0L), receivedAt = WatchClock.now(),
        )
    }

    /** Perintah nobar dari host. value null + error null tidak terjadi; "Clear" mengembalikan [WatchResult] kosong. */
    class WatchResult(val watch: WatchState?)

    suspend fun watch(context: Context, id: String, c: WatchCommand): VsResult<WatchResult> {
        val r = call(context, "watch") {
            put("room", id)
            when (c) {
                is WatchCommand.Load -> {
                    put("action", "load"); put("kind", c.kind.wire); put("url", c.url)
                    if (c.title.isNotBlank()) put("title", c.title)
                    put("pos_ms", c.posMs); put("playing", c.playing)
                }
                is WatchCommand.Play -> { put("action", "play"); put("pos_ms", c.posMs) }
                is WatchCommand.Pause -> { put("action", "pause"); put("pos_ms", c.posMs) }
                is WatchCommand.Seek -> { put("action", "seek"); put("pos_ms", c.posMs) }
                is WatchCommand.Sync -> { put("action", "sync"); put("pos_ms", c.posMs) }
                WatchCommand.Clear -> put("action", "clear")
            }
        }
        val o = r.value ?: return VsResult(null, r.error)
        return VsResult(WatchResult(o.optJSONObject("watch")?.let(::parseWatch)))
    }

    private fun parseChat(o: JSONObject): VsRoomMsg? {
        val id = o.optLong("id")
        val user = o.optString("user")
        if (id <= 0L || user.isEmpty()) return null
        // foto belum didukung di klien ini: pesan foto tampil sebagai teks keterangannya saja
        val text = if (o.optString("kind") == "image") "🖼 " + o.optString("text") else o.optString("text")
        return VsRoomMsg(id, user, text.trim(), o.optLong("ts"))
    }

    suspend fun chatSend(context: Context, id: String, text: String, cid: String): VsResult<VsRoomMsg> {
        val r = call(context, "chat/send") { put("room", id); put("text", text); put("cid", cid) }
        val m = r.value?.optJSONObject("msg")?.let(::parseChat) ?: return VsResult(null, r.error ?: "unknown")
        return VsResult(m.copy(cid = cid))
    }

    /** Pesan baru (id > [after]); [Page.last] = nilai `after` berikutnya. */
    class Page(val messages: List<VsRoomMsg>, val last: Long)

    suspend fun chatList(context: Context, id: String, after: Long): VsResult<Page> {
        val r = call(context, "chat/list") { put("room", id); put("after", after) }
        val o = r.value ?: return VsResult(null, r.error)
        val arr = o.optJSONArray("messages") ?: JSONArray()
        return VsResult(Page((0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.mapNotNull(::parseChat), o.optLong("last")))
    }
}
