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
        assertEquals(AvatarFrame.INK_HORROR, AvatarFrame.fromKey("inkhorror"))
        assertEquals(AvatarFrame.SAKURA_BLOOM, AvatarFrame.fromKey("sakurabloom"))
    }
}

class ProfileCoverTest {
    @Test fun coverOnlyActiveWhenGranted() {
        val c = ProfileCover.INK_GRIN
        assertEquals(ProfileCover.NONE, ProfileData(cover = c).activeCover)
        assertEquals(c, ProfileData(cover = c, grantedEffects = setOf("cvr_inkgrin")).activeCover)
        assertEquals(ProfileCover.NONE, ProfileCover.fromKey("tidak-ada"))
    }
}
