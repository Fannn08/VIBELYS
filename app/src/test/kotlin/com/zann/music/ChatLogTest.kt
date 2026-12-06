package com.zann.music

import com.zann.music.data.room.ChatLog
import com.zann.music.data.room.ChatMessage
import com.zann.music.data.room.ChatStatus
import com.zann.music.data.room.RoomApi
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Logika daftar pesan chat Live Room (murni, tanpa Android) dan pembacaan JSON dari server. */
class ChatLogTest {
    private fun srv(id: Long, user: String, text: String) = ChatMessage(id = id, user = user, text = text, ts = 1_000L + id)

    @Test fun pendingMessageIsLocalAndSending() {
        val p = ChatLog.pending("rani", "halo", "cid00001", now = 5L)
        assertEquals(0L, p.id)
        assertEquals(ChatStatus.SENDING, p.status)
        assertEquals("cid00001", p.key)
    }

    @Test fun confirmReplacesLocalAndKeepsKey() {
        val p = ChatLog.pending("rani", "halo", "cid00001", 5L)
        val list = ChatLog.append(listOf(srv(1, "budi", "hai")), p)
        val done = ChatLog.confirm(list, "cid00001", srv(2, "rani", "halo"))
        assertEquals(listOf(1L, 2L), done.map { it.id })
        assertTrue(done.all { it.status == ChatStatus.SENT })
        assertEquals("cid00001", done.last().key)
    }

    @Test fun confirmDoesNotDuplicateWhenPollingAlreadyDeliveredIt() {
        val p = ChatLog.pending("rani", "halo", "cid00001", 5L)
        var list = ChatLog.append(emptyList(), p)
        list = ChatLog.mergeServer(list, listOf(srv(7, "Rani", "halo")), me = "rani")
        assertEquals(1, list.size)
        assertEquals(ChatStatus.SENT, list[0].status)
        assertEquals("cid00001", list[0].key)
        list = ChatLog.confirm(list, "cid00001", srv(7, "Rani", "halo"))
        assertEquals(1, list.size)
    }

    @Test fun mergeIsIdempotentAndOrdersByServerId() {
        val a = listOf(srv(3, "budi", "c"), srv(1, "budi", "a"), srv(2, "budi", "b"))
        val once = ChatLog.mergeServer(emptyList(), a, me = "rani")
        assertEquals(listOf(1L, 2L, 3L), once.map { it.id })
        val twice = ChatLog.mergeServer(once, a, me = "rani")
        assertEquals(once, twice)
    }

    @Test fun otherUsersMessageNeverStealsMyPendingRow() {
        val p = ChatLog.pending("rani", "halo", "cid00001", 5L)
        val list = ChatLog.mergeServer(ChatLog.append(emptyList(), p), listOf(srv(4, "budi", "halo")), me = "rani")
        assertEquals(2, list.size)
        assertEquals(ChatStatus.SENT, list[0].status)
        assertEquals(ChatStatus.SENDING, list[1].status)
    }

    @Test fun localMessagesStayBelowConfirmedOnes() {
        val p = ChatLog.pending("rani", "tunggu", "cid00009", 5L)
        var list = ChatLog.append(emptyList(), p)
        list = ChatLog.mergeServer(list, listOf(srv(1, "budi", "a"), srv(2, "budi", "b")), me = "rani")
        assertEquals(listOf(1L, 2L, 0L), list.map { it.id })
        assertEquals(ChatStatus.SENDING, list.last().status)
    }

    @Test fun failedCanBeRetriedAndDiscardedButConfirmedIsKept() {
        val p = ChatLog.pending("rani", "halo", "cid00001", 5L)
        var list = ChatLog.append(listOf(srv(1, "budi", "hai")), p)
        list = ChatLog.setStatus(list, "cid00001", ChatStatus.FAILED)
        assertEquals(ChatStatus.FAILED, list.last().status)
        list = ChatLog.setStatus(list, "cid00001", ChatStatus.SENDING)
        assertEquals(ChatStatus.SENDING, list.last().status)
        list = ChatLog.setStatus(list, "cid00001", ChatStatus.FAILED)
        val removed = ChatLog.remove(list, "cid00001")
        assertEquals(listOf(1L), removed.map { it.id })
        // Pesan terkonfirmasi tidak pernah dibuang lewat remove().
        assertEquals(1, ChatLog.remove(removed, "cid00001").size)
    }

    @Test fun historyIsTrimmedToLocalLimit() {
        val many = (1L..(ChatLog.MAX_LOCAL + 30L)).map { srv(it, "budi", "p$it") }
        val list = ChatLog.mergeServer(emptyList(), many, me = null)
        assertEquals(ChatLog.MAX_LOCAL, list.size)
        assertEquals(ChatLog.MAX_LOCAL + 30L, list.last().id)
    }

    @Test fun parseChatReadsServerShapeAndRejectsBrokenRows() {
        val ok = RoomApi.parseChat(JSONObject("""{"id":12,"user":"Rani","text":"halo","ts":1700000000000}"""))
        assertNotNull(ok)
        assertEquals(12L, ok!!.id)
        assertEquals("Rani", ok.user)
        assertEquals("halo", ok.text)
        assertNull(RoomApi.parseChat(JSONObject("""{"id":0,"user":"Rani","text":"x","ts":1}""")))
        assertNull(RoomApi.parseChat(JSONObject("""{"id":5,"text":"x","ts":1}""")))
    }
}
