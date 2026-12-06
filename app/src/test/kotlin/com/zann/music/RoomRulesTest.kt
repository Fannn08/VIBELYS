package com.zann.music

import com.zann.music.data.room.NameError
import com.zann.music.data.room.PasswordError
import com.zann.music.data.room.RoomMember
import com.zann.music.data.room.RoomRole
import com.zann.music.data.room.RoomRules
import com.zann.music.data.room.RoomSummary
import com.zann.music.data.room.RoomVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomRulesTest {
    private val host = RoomMember("Dimas", RoomRole.HOST)
    private val guest = RoomMember("rani", RoomRole.PARTICIPANT)
    private val other = RoomMember("budi", RoomRole.PARTICIPANT)

    @Test fun nameIsTidiedUp() {
        assertEquals("Santai malam minggu", RoomRules.cleanName("  Santai \n  malam\tminggu  "))
    }

    @Test fun nameKeepsEmojiAndFreeText() {
        assertEquals("🎧 Nugas bareng!", RoomRules.cleanName("🎧 Nugas bareng!"))
    }

    @Test fun blankNameIsRejected() {
        assertEquals(NameError.EMPTY, RoomRules.nameError("   \n "))
        assertNull(RoomRules.nameError("a"))
    }

    @Test fun nameIsCappedAtMax() {
        assertEquals(RoomRules.NAME_MAX, RoomRules.cleanName("a".repeat(200)).length)
    }

    @Test fun passwordNeedsMinimumLength() {
        assertEquals(PasswordError.TOO_SHORT, RoomRules.passwordError("abc"))
        assertNull(RoomRules.passwordError("abcd"))
    }

    @Test fun hostCanManageOthers() {
        assertTrue(RoomRules.canKick(host, guest))
        assertTrue(RoomRules.canHostMute(host, guest))
        assertTrue(RoomRules.canTransferControl(host, guest))
    }

    @Test fun participantCannotManageAnyone() {
        assertFalse(RoomRules.canKick(guest, other))
        assertFalse(RoomRules.canHostMute(guest, other))
        assertFalse(RoomRules.canTransferControl(guest, host))
    }

    @Test fun hostCannotTargetSelfEvenWithDifferentCase() {
        assertFalse(RoomRules.canKick(host, host.copy(username = "dimas")))
        assertFalse(RoomRules.canHostMute(host, host))
        assertFalse(RoomRules.canTransferControl(host, host))
    }

    @Test fun noMembershipMeansNoPower() {
        assertFalse(RoomRules.canKick(null, guest))
    }

    private fun room(id: String, name: String, host: String, priv: Boolean = false, count: Int = 1, max: Int = 20) =
        RoomSummary(id, name, if (priv) RoomVisibility.PRIVATE else RoomVisibility.PUBLIC, host, count, max)

    @Test fun searchMatchesRoomNameOrHostIgnoringCase() {
        val rooms = listOf(room("1", "Santai malam", "Dimas"), room("2", "Nugas bareng", "rani"))
        assertEquals(listOf("1"), RoomRules.filterRooms(rooms, "SANTAI").map { it.id })
        assertEquals(listOf("2"), RoomRules.filterRooms(rooms, "@Rani").map { it.id })
        assertEquals(listOf("1"), RoomRules.filterRooms(rooms, "dimas").map { it.id })
    }

    @Test fun blankSearchKeepsEverythingAndBareAtSignDoesNotMatchHosts() {
        val rooms = listOf(room("1", "A", "x"), room("2", "B", "y"))
        assertEquals(2, RoomRules.filterRooms(rooms, "   ").size)
        assertEquals(0, RoomRules.filterRooms(rooms, "@").size)
    }

    @Test fun fullAndPrivateFlags() {
        assertTrue(room("1", "A", "x", count = 20).isFull)
        assertFalse(room("1", "A", "x", count = 19).isFull)
        assertTrue(room("1", "A", "x", priv = true).isPrivate)
    }
}
