package com.zann.music.data.room

import android.util.Base64
import com.zann.music.data.profile.AccountSync
import com.zann.music.data.room.watch.RoomPoll
import com.zann.music.data.room.watch.WatchClock
import com.zann.music.data.room.watch.WatchCommand
import com.zann.music.data.room.watch.WatchKind
import com.zann.music.data.room.watch.WatchState
import com.zann.music.data.youtube.YtAvatars
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Kontrak data Live Room. ViewModel hanya bergantung pada ini, jadi gampang diganti fake saat tes. */
interface RoomRepository {
    suspend fun create(name: String, visibility: RoomVisibility, password: String?): RoomResult<LiveRoom>
    suspend fun join(roomId: String, password: String?): RoomResult<LiveRoom>
    suspend fun leave(roomId: String): RoomResult<Unit>

    /** Daftar room aktif (Public dan Private) untuk layar Gabung Room. */
    suspend fun list(): RoomResult<List<RoomSummary>>

    /** Ok(null) = tidak ada perubahan sejak [sinceRev]. */
    suspend fun state(roomId: String, sinceRev: Long): RoomResult<LiveRoom?>

    // Aksi Host (server memastikan pemanggil memang Host)
    suspend fun kick(roomId: String, target: String): RoomResult<LiveRoom>
    suspend fun hostMute(roomId: String, target: String, muted: Boolean): RoomResult<LiveRoom>
    suspend fun transferControl(roomId: String, target: String): RoomResult<LiveRoom>

    /** Peserta mematikan / menyalakan mic sendiri (ditolak server kalau sedang dibisukan Host). */
    suspend fun setMyMic(roomId: String, muted: Boolean): RoomResult<LiveRoom>

    /** Tiket untuk menyambung ke voice chat room ini. Hanya untuk anggota. */
    suspend fun voiceTicket(roomId: String): RoomResult<VoiceTicket>

    /**
     * Polling gabungan: perubahan room (null = tidak berubah) + status nobar.
     * Bawaan membungkus [state] tanpa info nobar, jadi tiruan lama tetap jalan.
     */
    suspend fun poll(roomId: String, sinceRev: Long): RoomResult<RoomPoll> =
        when (val r = state(roomId, sinceRev)) {
            is RoomResult.Ok -> RoomResult.Ok(RoomPoll(room = r.value))
            is RoomResult.Fail -> r
        }

    /** Perintah nobar. HANYA Host (server menolak yang lain dengan FORBIDDEN). Ok(null) = nobar sudah dihentikan. */
    suspend fun watch(roomId: String, command: WatchCommand): RoomResult<WatchState?> =
        RoomResult.Fail(RoomError.UNKNOWN)

    /**
     * Kirim pesan chat. [cid] dibuat klien per pesan: kirim ulang dengan cid yang sama (jaringan putus)
     * mengembalikan pesan yang sama, tidak membuat ganda. Semua anggota boleh.
     */
    suspend fun chatSend(roomId: String, text: String, cid: String): RoomResult<ChatMessage> =
        RoomResult.Fail(RoomError.UNKNOWN)

    /**
     * Kirim foto ke chat ([bytes] = JPEG hasil [com.zann.music.ui.screens.chat.prepareJpeg]; [caption] boleh kosong).
     * [cid] berlaku sama seperti [chatSend]: kirim ulang dengan cid yang sama tidak membuat foto ganda.
     */
    suspend fun chatSendImage(roomId: String, bytes: ByteArray, caption: String, cid: String): RoomResult<ChatMessage> =
        RoomResult.Fail(RoomError.UNKNOWN)

    /** Unduh isi foto chat. Fail(NOT_FOUND) = fotonya sudah kedaluwarsa di server. */
    suspend fun chatMedia(roomId: String, mediaId: Long): RoomResult<ByteArray> =
        RoomResult.Fail(RoomError.UNKNOWN)

    /** [after] = 0: 50 pesan terbaru. [after] > 0: pesan sesudah id itu (maks 50), terlama dulu. */
    suspend fun chatList(roomId: String, after: Long): RoomResult<ChatPage> =
        RoomResult.Fail(RoomError.UNKNOWN)
}

/**
 * Live Room lewat server VIBELYS, pola yang sama dengan ChatApi: POST JSON ke `/v1/room/...`
 * dengan kredensial akun aktif (`u`, `s`) dan header `x-zann-key`.
 *
 * Password room dikirim apa adanya lewat HTTPS dan HARUS di-hash (PBKDF2/bcrypt + salt) di server.
 * Jangan pernah menyimpannya polos, dan jangan kirim balik ke klien.
 */
object RoomApi : RoomRepository {
    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
    private val client by lazy { OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build() }

    /** Kirim / unduh foto lebih besar dari JSON biasa, jadi diberi waktu lebih lama. */
    private val bigClient by lazy { client.newBuilder().callTimeout(45, TimeUnit.SECONDS).build() }

    private suspend fun call(path: String, http: OkHttpClient = client, extra: JSONObject.() -> Unit = {}): RoomResult<JSONObject> =
        withContext(Dispatchers.IO) {
            val cred = AccountSync.credentials() ?: return@withContext RoomResult.Fail(RoomError.NETWORK)
            val body = JSONObject().put("u", cred.username).put("s", cred.secret).apply(extra)
            try {
                val req = Request.Builder()
                    .url(cred.baseUrl.trimEnd('/') + "/v1/room/" + path)
                    .header("x-zann-key", cred.key)
                    .post(body.toString().toRequestBody(JSON_TYPE))
                    .build()
                http.newCall(req).execute().use { r ->
                    val text = r.body?.string().orEmpty()
                    if (r.isSuccessful) RoomResult.Ok(JSONObject(text.ifBlank { "{}" }))
                    else RoomResult.Fail(errorOf(r.code, text))
                }
            } catch (e: IOException) {
                RoomResult.Fail(RoomError.NETWORK)
            } catch (e: JSONException) {
                RoomResult.Fail(RoomError.UNKNOWN)
            }
        }

    private fun errorOf(code: Int, body: String): RoomError {
        val key = runCatching { JSONObject(body).optString("error") }.getOrDefault("")
        return when (key) {
            "invalid_name" -> RoomError.INVALID_NAME
            "invalid_password" -> RoomError.INVALID_PASSWORD
            "wrong_password" -> RoomError.WRONG_PASSWORD
            "not_host", "forbidden" -> RoomError.FORBIDDEN
            "not_found" -> RoomError.NOT_FOUND
            "kicked" -> RoomError.KICKED
            "rate_limited" -> RoomError.RATE_LIMITED
            "room_limit" -> RoomError.ROOM_LIMIT
            "voice_unavailable" -> RoomError.VOICE_UNAVAILABLE
            "invalid_source" -> RoomError.INVALID_SOURCE
            "no_source" -> RoomError.NO_SOURCE
            "invalid_message" -> RoomError.INVALID_MESSAGE
            "bad_media" -> RoomError.INVALID_IMAGE
            else -> when (code) {
                403 -> RoomError.FORBIDDEN
                404 -> RoomError.NOT_FOUND
                429 -> RoomError.RATE_LIMITED
                else -> RoomError.UNKNOWN
            }
        }
    }

    private fun parseRoom(o: JSONObject): LiveRoom {
        val arr = o.optJSONArray("members") ?: JSONArray()
        val members = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { m ->
            RoomMember(
                username = m.optString("username"),
                role = if (m.optString("role") == "host") RoomRole.HOST else RoomRole.PARTICIPANT,
                micMuted = m.optBoolean("mic_muted"),
                mutedByHost = m.optBoolean("muted_by_host"),
                av = m.optLong("av"),
            )
        }
        return LiveRoom(
            id = o.optString("id"),
            name = o.optString("name"),
            visibility = if (o.optString("visibility") == "private") RoomVisibility.PRIVATE else RoomVisibility.PUBLIC,
            host = o.optString("host"),
            members = members,
            rev = o.optLong("rev"),
        )
    }

    /** Endpoint yang membalas `{"room": {...}}`. */
    private suspend fun roomCall(path: String, extra: JSONObject.() -> Unit = {}): RoomResult<LiveRoom> =
        when (val r = call(path, extra = extra)) {
            is RoomResult.Ok -> {
                val room = r.value.optJSONObject("room")
                if (room == null) RoomResult.Fail(RoomError.UNKNOWN) else RoomResult.Ok(parseRoom(room))
            }
            is RoomResult.Fail -> r
        }

    override suspend fun create(name: String, visibility: RoomVisibility, password: String?): RoomResult<LiveRoom> =
        roomCall("create") {
            put("name", name)
            put("visibility", if (visibility == RoomVisibility.PRIVATE) "private" else "public")
            if (visibility == RoomVisibility.PRIVATE && password != null) put("password", password)
        }

    override suspend fun join(roomId: String, password: String?): RoomResult<LiveRoom> =
        roomCall("join") {
            put("room", roomId)
            if (password != null) put("password", password)
        }

    override suspend fun list(): RoomResult<List<RoomSummary>> =
        when (val r = call("list")) {
            is RoomResult.Ok -> {
                val arr = r.value.optJSONArray("rooms") ?: JSONArray()
                RoomResult.Ok(
                    (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { o ->
                        RoomSummary(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            visibility = if (o.optString("visibility") == "private") RoomVisibility.PRIVATE else RoomVisibility.PUBLIC,
                            host = o.optString("host"),
                            count = o.optInt("count"),
                            max = o.optInt("max", 20),
                            joined = o.optBoolean("joined"),
                        )
                    }.filter { it.id.isNotEmpty() }
                )
            }
            is RoomResult.Fail -> r
        }

    override suspend fun leave(roomId: String): RoomResult<Unit> =
        when (val r = call("leave") { put("room", roomId) }) {
            is RoomResult.Ok -> RoomResult.Ok(Unit)
            is RoomResult.Fail -> r
        }

    override suspend fun poll(roomId: String, sinceRev: Long): RoomResult<RoomPoll> =
        when (val r = call("state") { put("room", roomId); put("rev", sinceRev) }) {
            is RoomResult.Ok -> {
                val o = r.value
                val room = o.optJSONObject("room")
                if (!o.optBoolean("unchanged") && room == null) {
                    RoomResult.Fail(RoomError.UNKNOWN)
                } else {
                    RoomResult.Ok(
                        RoomPoll(
                            room = if (o.optBoolean("unchanged")) null else room?.let(::parseRoom),
                            // Server membalas "watch": null saat tidak ada nobar; kunci yang tidak ada = server lama.
                            hasWatch = o.has("watch"),
                            watch = o.optJSONObject("watch")?.let { parseWatch(it, WatchClock.now()) },
                            // Id pesan terbaru; kunci yang tidak ada = server lama tanpa chat.
                            chat = if (o.has("chat")) o.optLong("chat") else null,
                        )
                    )
                }
            }
            is RoomResult.Fail -> r
        }

    override suspend fun state(roomId: String, sinceRev: Long): RoomResult<LiveRoom?> =
        when (val r = poll(roomId, sinceRev)) {
            is RoomResult.Ok -> RoomResult.Ok(r.value.room)
            is RoomResult.Fail -> r
        }

    override suspend fun watch(roomId: String, command: WatchCommand): RoomResult<WatchState?> =
        when (val r = call("watch") { put("room", roomId); putCommand(command) }) {
            is RoomResult.Ok -> RoomResult.Ok(r.value.optJSONObject("watch")?.let { parseWatch(it, WatchClock.now()) })
            is RoomResult.Fail -> r
        }

    private fun JSONObject.putCommand(c: WatchCommand) {
        when (c) {
            is WatchCommand.Load -> {
                put("action", "load"); put("kind", c.kind.wire); put("url", c.url)
                if (c.title.isNotBlank()) put("title", c.title)
                if (c.channel.isNotBlank()) put("channel", c.channel)
                YtAvatars.clean(c.channelAvatar)?.let { put("channel_avatar", it) }
                put("pos_ms", c.posMs); put("playing", c.playing)
            }
            is WatchCommand.Play -> { put("action", "play"); put("pos_ms", c.posMs) }
            is WatchCommand.Pause -> { put("action", "pause"); put("pos_ms", c.posMs) }
            is WatchCommand.Seek -> { put("action", "seek"); put("pos_ms", c.posMs) }
            is WatchCommand.Sync -> { put("action", "sync"); put("pos_ms", c.posMs) }
            WatchCommand.Clear -> put("action", "clear")
        }
    }

    internal fun parseWatch(o: JSONObject, receivedAt: Long): WatchState? {
        val kind = WatchKind.of(o.optString("kind")) ?: return null
        val url = o.optString("url")
        if (url.isEmpty()) return null
        return WatchState(
            seq = o.optLong("seq"),
            kind = kind,
            url = url,
            title = o.optString("title"),
            playing = o.optBoolean("playing"),
            posMs = o.optLong("pos_ms").coerceAtLeast(0L),
            receivedAt = receivedAt,
            channel = o.optString("channel"),
            // Server tidak dipercaya penuh: alamat di luar host Google / YouTube dibuang, UI jatuh ke huruf inisial.
            channelAvatar = YtAvatars.clean(o.optString("channel_avatar")).orEmpty(),
        )
    }

    override suspend fun chatSend(roomId: String, text: String, cid: String): RoomResult<ChatMessage> =
        when (val r = call("chat/send") { put("room", roomId); put("text", text); put("cid", cid) }) {
            is RoomResult.Ok -> {
                val msg = r.value.optJSONObject("msg")?.let(::parseChat)
                if (msg == null) RoomResult.Fail(RoomError.UNKNOWN) else RoomResult.Ok(msg)
            }
            is RoomResult.Fail -> r
        }

    override suspend fun chatSendImage(roomId: String, bytes: ByteArray, caption: String, cid: String): RoomResult<ChatMessage> =
        when (val r = call("chat/image", bigClient) {
            put("room", roomId); put("text", caption); put("cid", cid)
            put("mime", "image/jpeg"); put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
        }) {
            is RoomResult.Ok -> {
                val msg = r.value.optJSONObject("msg")?.let(::parseChat)
                if (msg == null) RoomResult.Fail(RoomError.UNKNOWN) else RoomResult.Ok(msg)
            }
            is RoomResult.Fail -> r
        }

    override suspend fun chatMedia(roomId: String, mediaId: Long): RoomResult<ByteArray> =
        when (val r = call("chat/media", bigClient) { put("room", roomId); put("id", mediaId) }) {
            is RoomResult.Ok -> {
                val bytes = runCatching { Base64.decode(r.value.optString("data"), Base64.DEFAULT) }.getOrNull()
                if (bytes == null || bytes.isEmpty()) RoomResult.Fail(RoomError.UNKNOWN) else RoomResult.Ok(bytes)
            }
            is RoomResult.Fail -> r
        }

    override suspend fun chatList(roomId: String, after: Long): RoomResult<ChatPage> =
        when (val r = call("chat/list") { put("room", roomId); put("after", after) }) {
            is RoomResult.Ok -> {
                val arr = r.value.optJSONArray("messages") ?: JSONArray()
                val messages = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.mapNotNull(::parseChat)
                RoomResult.Ok(ChatPage(messages, r.value.optLong("last")))
            }
            is RoomResult.Fail -> r
        }

    internal fun parseChat(o: JSONObject): ChatMessage? {
        val id = o.optLong("id")
        val user = o.optString("user")
        if (id <= 0L || user.isEmpty()) return null
        // Server lama tidak punya `kind` / `media`: dianggap pesan teks. Foto tanpa id media (rusak) juga jadi teks kosong yang dibuang.
        val image = o.optString("kind") == ChatLog.KIND_IMAGE && o.optLong("media") > 0L
        return ChatMessage(
            id = id, user = user, text = o.optString("text"), ts = o.optLong("ts"),
            kind = if (image) ChatLog.KIND_IMAGE else ChatLog.KIND_TEXT, mediaId = if (image) o.optLong("media") else 0L,
        )
    }

    override suspend fun kick(roomId: String, target: String): RoomResult<LiveRoom> =
        roomCall("kick") { put("room", roomId); put("target", target) }

    override suspend fun hostMute(roomId: String, target: String, muted: Boolean): RoomResult<LiveRoom> =
        roomCall("mute") { put("room", roomId); put("target", target); put("muted", muted) }

    override suspend fun transferControl(roomId: String, target: String): RoomResult<LiveRoom> =
        roomCall("transfer") { put("room", roomId); put("target", target) }

    override suspend fun setMyMic(roomId: String, muted: Boolean): RoomResult<LiveRoom> =
        roomCall("mic") { put("room", roomId); put("muted", muted) }

    override suspend fun voiceTicket(roomId: String): RoomResult<VoiceTicket> =
        when (val r = call("voice") { put("room", roomId) }) {
            is RoomResult.Ok -> {
                val url = r.value.optString("url")
                val token = r.value.optString("token")
                if (url.isEmpty() || token.isEmpty()) RoomResult.Fail(RoomError.UNKNOWN) else RoomResult.Ok(VoiceTicket(url, token))
            }
            is RoomResult.Fail -> r
        }
}
