package com.zann.music.feature.vsocial

import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.NameEffect
import com.zann.music.data.profile.ProfileCover
import com.zann.music.data.profile.ProfileFx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Hiasan profil: aura dan bingkai adalah layer terpisah, boleh aktif bersamaan. */
class VsLookTest {
    @Test
    fun auraAndFrameCanBeActiveTogether() {
        val look = VsLook().copy(fx = ProfileFx.LIQUIDGLASS).copy(frame = AvatarFrame.ROSEGOLD)
        assertEquals(ProfileFx.LIQUIDGLASS, look.fx)
        assertEquals(AvatarFrame.ROSEGOLD, look.frame)
    }

    @Test
    fun changingOneLayerLeavesTheOthersAlone() {
        val start = VsLook(NameEffect.GLOW, AvatarFrame.GOTHIC, ProfileFx.BATSWARM, ProfileCover.GOTHIC)
        assertEquals(NameEffect.GLOW, start.copy(fx = ProfileFx.NONE).effect)
        assertEquals(AvatarFrame.GOTHIC, start.copy(fx = ProfileFx.HELLFIRE).frame)
        assertEquals(ProfileFx.BATSWARM, start.copy(frame = AvatarFrame.NONE).fx)
        assertEquals(ProfileCover.GOTHIC, start.copy(fx = ProfileFx.NONE, frame = AvatarFrame.NONE).cover)
    }

    @Test
    fun aDraftIsDirtyOnlyWhenItDiffersFromWhatWasSaved() {
        val saved = VsLook(frame = AvatarFrame.STORM)
        assertEquals(saved, saved.copy())
        assertNotEquals(saved, saved.copy(fx = ProfileFx.NEONPULSE))
    }

    @Test
    fun noNameEffectIsSentAsEmptyKeyNotNone() {
        assertEquals("", VsLook().effectKey)
        assertEquals("glow", VsLook(effect = NameEffect.GLOW).effectKey)
    }

    @Test
    fun theLookOfAUserRoundTrips() {
        val user = VsUser("zann", effect = NameEffect.NEON, frame = AvatarFrame.CUTE, fx = ProfileFx.PINKHEARTS, cover = ProfileCover.SAKURA)
        val look = VsLook.of(user)
        assertEquals(user, VsUser("zann").withLook(look))
    }

    @Test
    fun everyKeyOfEveryLayerSurvivesTheKeyRoundTrip() {
        // yang disimpan di HP adalah key; dibaca lagi harus menghasilkan pilihan yang sama
        ProfileFx.entries.forEach { assertEquals(it, ProfileFx.fromKey(it.key)) }
        AvatarFrame.entries.forEach { assertEquals(it, AvatarFrame.fromKey(it.key)) }
        ProfileCover.entries.forEach { assertEquals(it, ProfileCover.fromKey(it.key)) }
        NameEffect.entries.forEach { assertEquals(it, NameEffect.fromKey(it.key)) }
    }
}
