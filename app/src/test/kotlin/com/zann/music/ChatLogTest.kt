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

    // ---- Foto di chat ----

    private fun srvImg(id: Long, user: String, caption: String, media: Long) =
        ChatMessage(id = id, user = user, text = caption, ts = 1_000L + id, kind = ChatLog.KIND_IMAGE, mediaId = media)

    @Test fun pendingImageShowsLocalFileWhileSending() {
        val p = ChatLog.pendingImage("rani", "lihat", "cidimg001", 5L, "/tmp/x.jpg")
        assertTrue(p.isImage)
        assertEquals(ChatStatus.SENDING, p.status)
        assertEquals("/tmp/x.jpg", p.localPath)
        assertEquals(0L, p.mediaId)
    }

    @Test fun confirmKeepsLocalFileAndKey() {
        val p = ChatLog.pendingImage("rani", "lihat", "cidimg001", 5L, "/tmp/x.jpg")
        val done = ChatLog.confirm(ChatLog.append(listOf(srv(1, "budi", "hai")), p), "cidimg001", srvImg(2, "rani", "lihat", 77L)).last()
        assertEquals(ChatStatus.SENT, done.status)
        assertEquals("/tmp/x.jpg", done.localPath)
        assertEquals(77L, done.mediaId)
        assertEquals("cidimg001", done.key)
    }

    @Test fun pollingAdoptsMyPendingImageWithoutDuplicate() {
        val p = ChatLog.pendingImage("rani", "lihat", "cidimg001", 5L, "/tmp/x.jpg")
        val list = ChatLog.mergeServer(ChatLog.append(emptyList(), p), listOf(srvImg(5, "rani", "lihat", 9L)), me = "rani")
        assertEquals(1, list.size)
        assertEquals("cidimg001", list[0].cid)
        assertEquals("/tmp/x.jpg", list[0].localPath)
        assertEquals(ChatStatus.SENT, list[0].status)
    }

    @Test fun textNeverAdoptsPendingImageWithSameCaption() {
        val p = ChatLog.pendingImage("rani", "lihat", "cidimg001", 5L, "/tmp/x.jpg")
        val list = ChatLog.mergeServer(ChatLog.append(emptyList(), p), listOf(srv(6, "rani", "lihat")), me = "rani")
        assertEquals(2, list.size)
        assertEquals(ChatLog.KIND_TEXT, list[0].kind)
        assertEquals(ChatStatus.SENDING, list[1].status)
        assertTrue(list[1].isImage)
    }

    @Test fun twoImagesWithSameCaptionAreAdoptedInSendOrder() {
        val a = ChatLog.pendingImage("rani", "", "cidimg00A", 1L, "/tmp/a.jpg")
        val b = ChatLog.pendingImage("rani", "", "cidimg00B", 2L, "/tmp/b.jpg")
        val list = ChatLog.mergeServer(
            ChatLog.append(ChatLog.append(emptyList(), a), b),
            listOf(srvImg(10, "rani", "", 1L), srvImg(11, "rani", "", 2L)), me = "rani",
        )
        assertEquals(listOf("/tmp/a.jpg", "/tmp/b.jpg"), list.map { it.localPath })
        assertEquals(listOf("cidimg00A", "cidimg00B"), list.map { it.cid })
    }

    @Test fun parseChatReadsImageAndTreatsOldServerAsText() {
        val img = RoomApi.parseChat(JSONObject("""{"id":3,"user":"Rani","text":"ini","ts":1,"kind":"image","media":41}"""))!!
        assertTrue(img.isImage)
        assertEquals(41L, img.mediaId)
        assertEquals("ini", img.text)
        // Server lama: tidak ada kind / media.
        val old = RoomApi.parseChat(JSONObject("""{"id":4,"user":"Rani","text":"halo","ts":1}"""))!!
        assertEquals(ChatLog.KIND_TEXT, old.kind)
        // Foto tanpa id media (rusak) tidak boleh jadi gelembung foto kosong.
        val broken = RoomApi.parseChat(JSONObject("""{"id":5,"user":"Rani","text":"x","ts":1,"kind":"image","media":0}"""))!!
        assertTrue(!broken.isImage)
    }
}
