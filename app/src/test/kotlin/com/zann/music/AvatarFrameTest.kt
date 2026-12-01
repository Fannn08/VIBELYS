package com.zann.music

import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.ProfileCover
import com.zann.music.data.profile.ProfileData
import org.junit.Assert.assertEquals
import org.junit.Test

class AvatarFrameTest {
    @Test fun frameOnlyActiveWhenGranted() {
        val f = AvatarFrame.ROSEGOLD
        assertEquals(AvatarFrame.NONE, ProfileData(frame = f).activeFrame)
        assertEquals(f, ProfileData(frame = f, grantedEffects = setOf(f.grantKey)).activeFrame)
    }

    @Test fun keyRoundTrip() {
        assertEquals(AvatarFrame.ROSEGOLD, AvatarFrame.fromKey("rosegold"))
        assertEquals(AvatarFrame.NONE, AvatarFrame.fromKey("tidak-ada"))
        assertEquals("frm_rosegold", AvatarFrame.ROSEGOLD.grantKey)
    }
}

class AvatarFrameKindsTest {
    @Test fun allExclusiveFramesHaveUniqueGrantKeys() {
        val keys = AvatarFrame.entries.filter { it != AvatarFrame.NONE }.map { it.grantKey }
        assertEquals(keys.size, keys.toSet().size)
        assertEquals(AvatarFrame.NONE, AvatarFrame.fromKey("inkhorror"))
        assertEquals(AvatarFrame.SAKURA_BLOOM, AvatarFrame.fromKey("sakurabloom"))
        // Horor dihapus: kuncinya kini tidak dikenali lagi.
        assertEquals(AvatarFrame.NONE, AvatarFrame.fromKey("inkghoul"))
        assertEquals(ProfileCover.NONE, ProfileCover.fromKey("inkmaw"))
        assertEquals(ProfileCover.NONE, ProfileCover.fromKey("crows"))
        // Efek eksklusif baru terdaftar dengan kunci yang dipakai panel admin.
        assertEquals(AvatarFrame.GHOST, AvatarFrame.fromKey("ghostwisp"))
        assertEquals(ProfileCover.THUNDER, ProfileCover.fromKey("thunder"))
    }
}

class ProfileCoverTest {
    @Test fun coverOnlyActiveWhenGranted() {
        val c = ProfileCover.THUNDER
        assertEquals(ProfileCover.NONE, ProfileData(cover = c).activeCover)
        assertEquals(c, ProfileData(cover = c, grantedEffects = setOf("cvr_thunder")).activeCover)
        assertEquals(ProfileCover.NONE, ProfileCover.fromKey("tidak-ada"))
        assertEquals(ProfileCover.NONE, ProfileCover.fromKey("inkgrin"))
    }

    @Test fun sakuraCoverNeedsGrant() {
        val c = ProfileCover.SAKURA
        assertEquals(ProfileCover.NONE, ProfileData(cover = c).activeCover)
        assertEquals(c, ProfileData(cover = c, grantedEffects = setOf("cvr_sakura")).activeCover)
        assertEquals(c, ProfileCover.fromKey("sakura"))
    }
}
