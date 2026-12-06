package com.zann.music.data.room

import com.zann.music.data.profile.AccountSync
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

    private suspend fun call(path: String, extra: JSONObject.() -> Unit = {}): RoomResult<JSONObject> =
        withContext(Dispatchers.IO) {
            val cred = AccountSync.credentials() ?: return@withContext RoomResult.Fail(RoomError.NETWORK)
            val body = JSONObject().put("u", cred.username).put("s", cred.secret).apply(extra)
            try {
                val req = Request.Builder()
                    .url(cred.baseUrl.trimEnd('/') + "/v1/room/" + path)
                    .header("x-zann-key", cred.key)
                    .post(body.toString().toRequestBody(JSON_TYPE))
                    .build()
                client.newCall(req).execute().use { r ->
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
        when (val r = call(path, extra)) {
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

    override suspend fun state(roomId: String, sinceRev: Long): RoomResult<LiveRoom?> =
        when (val r = call("state") { put("room", roomId); put("rev", sinceRev) }) {
            is RoomResult.Ok -> {
                val room = r.value.optJSONObject("room")
                when {
                    r.value.optBoolean("unchanged") -> RoomResult.Ok<LiveRoom?>(null)
                    room != null -> RoomResult.Ok<LiveRoom?>(parseRoom(room))
                    else -> RoomResult.Fail(RoomError.UNKNOWN)
                }
            }
            is RoomResult.Fail -> r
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
