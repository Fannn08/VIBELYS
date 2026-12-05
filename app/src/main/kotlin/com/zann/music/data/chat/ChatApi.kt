package com.zann.music.data.chat

import android.util.Base64
import com.zann.music.data.friends.FriendUser
import com.zann.music.data.friends.FriendsApi
import com.zann.music.data.profile.AccountSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Satu pesan. [id] <= 0 berarti pesan lokal yang belum/gagal terkirim. */
data class ChatMessage(
    val id: Long,
    val mine: Boolean,
    val text: String,
    val ts: Long,
    val delivered: Boolean = false,
    val read: Boolean = false,
    val localId: Long = 0L,
    val pending: Boolean = false,
    val failed: Boolean = false,
    /** text | image | voice. Untuk image, [text] adalah keterangan foto (boleh kosong). */
    val kind: String = "text",
    /** id berkas di server (foto / suara). 0 = belum ada (pesan lokal). */
    val mediaId: Long = 0L,
    /** Lama pesan suara, detik. */
    val dur: Int = 0,
    /** Berkas lokal untuk pesan milik kita yang sedang/gagal dikirim (supaya langsung tampil dan bisa dicoba lagi). */
    val localPath: String? = null,
    /** Dihapus untuk semua: isinya sudah dibuang di server, yang tampil hanya penanda "Pesan ini telah dihapus". */
    val deleted: Boolean = false,
)

/** Wallpaper ruang chat yang dipakai bersama kedua pihak. [ver] = 0 berarti polos. */
data class ChatWall(val ver: Long = 0L, val preset: String = "", val image: Boolean = false)

/** Streak chat ala TikTok: naik 1 tiap hari kalau kedua pihak sama-sama mengirim pesan. */
data class ChatStreak(
    val count: Int = 0,
    val best: Int = 0,
    /** Streak masih hidup tapi hari ini belum selesai (tampil jam pasir). */
    val atRisk: Boolean = false,
    val doneToday: Boolean = false,
    val meToday: Boolean = false,
    val themToday: Boolean = false,
)

data class ChatRoomItem(val user: FriendUser, val last: ChatMessage, val unread: Int, val streak: ChatStreak)

data class ChatThread(
    val peer: FriendUser,
    val messages: List<ChatMessage>,
    /** id pesan milik kita -> (sampai, dibaca). */
    val receipts: Map<Long, Pair<Boolean, Boolean>>,
    val streak: ChatStreak,
    val wall: ChatWall = ChatWall(),
    /** id pesan lama yang kini sudah dihapus untuk semua. */
    val gone: Set<Long> = emptySet(),
    /** id pesan yang kita sembunyikan sendiri ("Hapus untuk Saya"), dari HP ini maupun HP lain. */
    val hidden: Set<Long> = emptySet(),
)

data class ChatSendResult(val message: ChatMessage, val streak: ChatStreak)

/** Chat antar teman lewat server VIBELYS (admin-server/src/chat.js). Hanya teman yang saling menerima yang bisa chat. */
object ChatApi {
    private fun msg(o: JSONObject) = ChatMessage(
        id = o.optLong("id"), mine = o.optBoolean("mine"), text = o.optString("text"), ts = o.optLong("ts"),
        delivered = o.optBoolean("delivered"), read = o.optBoolean("read"),
        kind = o.optString("kind", "text").ifBlank { "text" }, mediaId = o.optLong("media"), dur = o.optInt("dur"),
        deleted = o.optBoolean("deleted"),
    )

    private fun ids(a: JSONArray?): Set<Long> =
        if (a == null) emptySet() else (0 until a.length()).map { a.optLong(it) }.filter { it > 0 }.toSet()

    private fun wall(o: JSONObject?) = if (o == null) ChatWall() else ChatWall(o.optLong("ver"), o.optString("preset"), o.optBoolean("image"))

    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

    /** Klien khusus unggah/unduh foto & suara: batas waktu lebih longgar daripada FriendsApi (15 detik). */
    private val bigClient by lazy { OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build() }

    private suspend fun callBig(path: String, extra: JSONObject.() -> Unit): JSONObject? = withContext(Dispatchers.IO) {
        val cred = AccountSync.credentials() ?: return@withContext null
        val body = JSONObject().put("u", cred.username).put("s", cred.secret).apply(extra)
        runCatching {
            val req = Request.Builder()
                .url(cred.baseUrl.trimEnd('/') + "/v1/" + path)
                .header("x-zann-key", cred.key)
                .post(body.toString().toRequestBody(JSON_TYPE))
                .build()
            bigClient.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) null else JSONObject(text)
            }
        }.getOrNull()
    }

    private fun streak(o: JSONObject?) = if (o == null) ChatStreak() else ChatStreak(
        count = o.optInt("count"), best = o.optInt("best"), atRisk = o.optBoolean("at_risk"),
        doneToday = o.optBoolean("done_today"), meToday = o.optBoolean("me_today"), themToday = o.optBoolean("them_today"),
    )

    private fun user(o: JSONObject): FriendUser? = FriendsApi.parse(JSONArray().put(o), "friends").firstOrNull()

    /** null = gagal tersambung. */
    suspend fun rooms(): List<ChatRoomItem>? = FriendsApi.call("chat/rooms")?.let { r ->
        val a = r.optJSONArray("rooms") ?: JSONArray()
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val u = user(o.optJSONObject("user") ?: return@mapNotNull null) ?: return@mapNotNull null
            ChatRoomItem(u, msg(o.optJSONObject("last") ?: return@mapNotNull null), o.optInt("unread"), streak(o.optJSONObject("streak")))
        }
    }

    /**
     * Ambil pesan baru milik [with] (id > [after]). [markRead] = true selama layar chat terbuka, supaya pengirim
     * melihat centang biru. null = gagal tersambung / bukan teman.
     */
    suspend fun messages(with: String, after: Long, markRead: Boolean): ChatThread? =
        FriendsApi.call("chat/messages") { put("with", with); put("after", after); put("read", markRead) }?.let { r ->
            val ma = r.optJSONArray("messages") ?: JSONArray()
            val ra = r.optJSONArray("receipts") ?: JSONArray()
            val peer = user(r.optJSONObject("peer") ?: return@let null) ?: return@let null
            ChatThread(
                peer = peer,
                messages = (0 until ma.length()).mapNotNull { ma.optJSONObject(it)?.let(::msg) },
                receipts = (0 until ra.length()).mapNotNull { ra.optJSONObject(it) }
                    .associate { it.optLong("id") to (it.optBoolean("delivered") to it.optBoolean("read")) },
                streak = streak(r.optJSONObject("streak")),
                wall = wall(r.optJSONObject("wall")),
                gone = ids(r.optJSONArray("gone")),
                hidden = ids(r.optJSONArray("hidden")),
            )
        }

    /**
     * Hapus satu pesan di server. [forEveryone] = false: sembunyikan dari layar kita saja ("Hapus untuk Saya").
     * [forEveryone] = true: hanya pesan milik kita; isinya dibuang dan kedua pihak melihat "Pesan ini telah dihapus".
     * true = berhasil, false = gagal (offline, bukan pesan kita, pesan tidak ada).
     */
    suspend fun deleteMessage(with: String, id: Long, forEveryone: Boolean): Boolean =
        FriendsApi.call("chat/delete") { put("with", with); put("id", id); put("scope", if (forEveryone) "all" else "me") }
            ?.optBoolean("ok") == true

    /** null = gagal (offline, bukan teman, terlalu cepat). */
    suspend fun send(to: String, text: String): ChatSendResult? =
        FriendsApi.call("chat/send") { put("to", to); put("text", text) }?.let { r ->
            ChatSendResult(msg(r.optJSONObject("message") ?: return@let null), streak(r.optJSONObject("streak")))
        }

    /**
     * Kirim foto ([kind] = "image", [caption] = keterangan) atau pesan suara ([kind] = "voice", [dur] = detik).
     * [bytes] = JPEG (foto) atau AAC/M4A (suara) yang sudah dikecilkan. null = gagal (offline, terlalu besar, terlalu cepat).
     */
    suspend fun sendMedia(to: String, kind: String, bytes: ByteArray, mime: String, dur: Int, caption: String): ChatSendResult? =
        callBig("chat/send") {
            put("to", to); put("kind", kind); put("mime", mime); put("dur", dur); put("text", caption)
            put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
        }?.let { r -> ChatSendResult(msg(r.optJSONObject("message") ?: return@let null), streak(r.optJSONObject("streak"))) }

    /** Unduh foto / suara [id] dari ruang chat dengan [with]. Mengembalikan isi berkas, null = gagal. */
    suspend fun media(with: String, id: Long): ByteArray? =
        callBig("chat/media") { put("with", with); put("id", id) }
            ?.optString("data")?.takeIf { it.isNotEmpty() }
            ?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }

    /**
     * Ganti wallpaper ruang chat (terlihat di kedua pihak). Isi salah satu: [preset] (nama tema), [image] (JPEG),
     * atau [reset] = true untuk polos. null = gagal.
     */
    suspend fun setWall(with: String, preset: String? = null, image: ByteArray? = null, reset: Boolean = false): ChatWall? =
        callBig("chat/wall/set") {
            put("with", with)
            when {
                reset -> put("reset", true)
                preset != null -> put("preset", preset)
                image != null -> put("data", Base64.encodeToString(image, Base64.NO_WRAP))
                else -> Unit
            }
        }?.let { wall(it.optJSONObject("wall")) }

    /** Foto wallpaper saat ini (kalau wallpaper berupa foto). null = tidak ada / gagal. */
    suspend fun wallImage(with: String): ByteArray? =
        callBig("chat/wall/get") { put("with", with) }
            ?.optString("data")?.takeIf { it.isNotEmpty() }
            ?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
}
