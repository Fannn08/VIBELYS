package com.zann.music.data.chat

import com.zann.music.data.friends.FriendUser
import com.zann.music.data.friends.FriendsApi
import org.json.JSONArray
import org.json.JSONObject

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
)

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
)

data class ChatSendResult(val message: ChatMessage, val streak: ChatStreak)

/** Chat antar teman lewat server VIBELYS (admin-server/src/chat.js). Hanya teman yang saling menerima yang bisa chat. */
object ChatApi {
    private fun msg(o: JSONObject) = ChatMessage(
        id = o.optLong("id"), mine = o.optBoolean("mine"), text = o.optString("text"), ts = o.optLong("ts"),
        delivered = o.optBoolean("delivered"), read = o.optBoolean("read"),
    )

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
            )
        }

    /** null = gagal (offline, bukan teman, terlalu cepat). */
    suspend fun send(to: String, text: String): ChatSendResult? =
        FriendsApi.call("chat/send") { put("to", to); put("text", text) }?.let { r ->
            ChatSendResult(msg(r.optJSONObject("message") ?: return@let null), streak(r.optJSONObject("streak")))
        }
}
