package com.zann.music

import com.zann.music.data.profile.ProfileCover
import com.zann.music.data.profile.ProfileData
import com.zann.music.data.profile.ProfileFx
import com.zann.music.ui.screens.profile.checkColorOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fase 3: 15 animasi baru, 10 sampul baru, warna centang bebas. */
class Fase3Test {
    private val newFx = listOf(
        "aurorawave", "firefly", "snowfall", "matrixrain", "confetti", "bobapop", "lavalamp", "musicnotes",
        "meteor", "toxicgas", "rosepetals", "stardrop", "synthwave", "jellyfish", "emeraldfire",
    )
    private val newCovers = listOf(
        "aurora", "ocean", "galaxy", "snowmoon", "neoncity", "fireflyforest", "volcano", "matrix", "deepsea", "royalgold",
    )

    @Test fun fifteenNewAnimationsExistWithUniqueKeys() {
        for (k in newFx) assertEquals("pfx_$k", ProfileFx.fromKey(k).grantKey)
        val keys = ProfileFx.entries.filter { it != ProfileFx.NONE }.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun tenNewCoversExistWithUniqueKeys() {
        for (k in newCovers) assertEquals("cvr_$k", ProfileCover.fromKey(k).grantKey)
        val keys = ProfileCover.entries.filter { it != ProfileCover.NONE }.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun newCoverAndAnimationOnlyActiveWhenOwnerGrantedThem() {
        val cv = ProfileCover.fromKey("aurora")
        assertEquals(ProfileCover.NONE, ProfileData(cover = cv).activeCover)
        assertEquals(cv, ProfileData(cover = cv, grantedEffects = setOf(cv.grantKey)).activeCover)
        val fx = ProfileFx.fromKey("meteor")
        assertEquals(ProfileFx.NONE, ProfileData(fx = fx).activeFx)
        assertEquals(fx, ProfileData(fx = fx, grantedEffects = setOf(fx.grantKey)).activeFx)
    }

    @Test fun everyAnimationHasColors() {
        for (fx in ProfileFx.entries.filter { it != ProfileFx.NONE }) {
            assertTrue(fx.key, com.zann.music.ui.screens.profile.fxColors(fx).size >= 3)
        }
    }

    @Test fun checkColorFallsBackToBlueWhenEmptyOrInvalid() {
        val blue = checkColorOf("")
        assertEquals(blue, checkColorOf(null))
        assertEquals(blue, checkColorOf("bukan-warna"))
        assertTrue(checkColorOf("#FF4081") != blue)
    }
}
