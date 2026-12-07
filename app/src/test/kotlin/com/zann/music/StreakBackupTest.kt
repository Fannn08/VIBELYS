package com.zann.music

import com.zann.music.data.backup.Backup
import com.zann.music.data.profile.FlameGrant
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StreakBackupTest {
    private fun contents(streak: Backup.StreakBackup?) = Backup.Contents(
        settings = emptyMap(), liked = emptyList(), saved = emptyList(), playlists = emptyList(), events = emptyList(), streak = streak,
    )

    @Test fun streakHistoryAndFlameSurviveRoundTrip() {
        val history = JSONObject()
            .put("days", JSONObject().put("2026-12-05", JSONObject().put("ms", 120_000L).put("s", JSONObject())))
            .put("meta", JSONObject())
            .toString()
        val streak = Backup.StreakBackup(
            history = history, flame = FlameGrant(120, "gold", "LEGEND", 3),
            current = 7, longest = 30, todayActive = true, activeDays = 40, lastActive = "2026-12-05",
        )
        val back = requireNotNull(Backup.decode(Backup.encode(contents(streak))).streak)
        assertEquals(FlameGrant(120, "gold", "LEGEND", 3), back.flame)
        assertEquals(7, back.current)
        assertEquals(30, back.longest)
        assertEquals(true, back.todayActive)
        assertEquals(40, back.activeDays)
        assertEquals("2026-12-05", back.lastActive)
        val day = JSONObject(requireNotNull(back.history)).getJSONObject("days").getJSONObject("2026-12-05")
        assertEquals(120_000L, day.getLong("ms"))
    }

    @Test fun backupWithoutFlameKeepsFlameNull() {
        val back = requireNotNull(Backup.decode(Backup.encode(contents(Backup.StreakBackup(history = null, current = 3)))).streak)
        assertNull(back.flame)
        assertEquals(3, back.current)
    }

    @Test fun oldBackupWithoutStreakSectionStillDecodes() {
        val old = """{"app":"VYORA","format":1,"version":"2.1.16","created_at":1,"settings":[],"liked":[],"saved":[],"playlists":[],"events":[]}"""
        val back = Backup.decode(old)
        assertNull(back.streak)
        assertNotNull(back.settings)
    }

    @Test fun flameGrantParsing() {
        assertNull(FlameGrant.fromJson(null))
        assertNull(FlameGrant.fromJson(JSONObject().put("v", 0)))
        assertEquals("auto", FlameGrant.fromJson(JSONObject().put("v", 5).put("s", "neon"))?.style)
        assertEquals(16, FlameGrant.fromJson(JSONObject().put("v", 5).put("l", "x".repeat(40)))?.label?.length)
        val g = FlameGrant(99, "rainbow", "KING", 2)
        assertEquals(g, FlameGrant.fromJson(g.toJson()))
    }
}
