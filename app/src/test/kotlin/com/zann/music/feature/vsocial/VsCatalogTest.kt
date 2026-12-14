package com.zann.music.feature.vsocial

import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.NameEffect
import com.zann.music.data.profile.ProfileCatalog
import com.zann.music.data.profile.ProfileCover
import com.zann.music.data.profile.ProfileFx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tahap 2: katalog 10 bingkai + 10 sampul baru terdaftar rapi, aman dikirim ke server, dan bisa dipakai bersamaan. */
class VsCatalogTest {
    private val serverKey = Regex("[a-z]{1,20}")

    @Test
    fun tenNewFramesAndTenNewCoversAreRegistered() {
        assertEquals(10, ProfileCatalog.newFrames.size)
        assertEquals(10, ProfileCatalog.newCovers.size)
        assertEquals(10, ProfileCatalog.newFrames.toSet().size)
        assertEquals(10, ProfileCatalog.newCovers.toSet().size)
    }

    @Test
    fun classicAndNewTogetherAreExactlyTheWholeCatalog() {
        val frames = AvatarFrame.entries.filter { it != AvatarFrame.NONE }.toSet()
        val covers = ProfileCover.entries.filter { it != ProfileCover.NONE }.toSet()
        assertEquals(frames, (ProfileCatalog.classicFrames + ProfileCatalog.newFrames).toSet())
        assertEquals(covers, (ProfileCatalog.classicCovers + ProfileCatalog.newCovers).toSet())
        assertTrue(ProfileCatalog.classicFrames.none { it in ProfileCatalog.newFrames })
        assertTrue(ProfileCatalog.classicCovers.none { it in ProfileCatalog.newCovers })
        // yang lama tidak hilang
        assertTrue(AvatarFrame.ROSEGOLD in ProfileCatalog.classicFrames)
        assertTrue(ProfileCover.ROYALGOLD in ProfileCatalog.classicCovers)
    }

    @Test
    fun keysAreUniqueAndAcceptedByTheServer() {
        // server (accounts.js lookMap) hanya meneruskan kunci ^[a-z]{1,20}$ ke teman; selain itu tampil kosong
        val frameKeys = AvatarFrame.entries.filter { it != AvatarFrame.NONE }.map { it.key }
        val coverKeys = ProfileCover.entries.filter { it != ProfileCover.NONE }.map { it.key }
        assertEquals(frameKeys.size, frameKeys.toSet().size)
        assertEquals(coverKeys.size, coverKeys.toSet().size)
        (frameKeys + coverKeys).forEach { assertTrue("kunci ditolak server: $it", serverKey.matches(it)) }
        (ProfileCatalog.newFrames.map { it.key } + ProfileCatalog.newCovers.map { it.key }).forEach {
            assertTrue("kunci ditolak server: $it", serverKey.matches(it))
        }
    }

    @Test
    fun everyNewItemHasALabel() {
        ProfileCatalog.newFrames.forEach { assertTrue(it.label.isNotBlank()) }
        ProfileCatalog.newCovers.forEach { assertTrue(it.label.isNotBlank()) }
    }

    @Test
    fun newFramesAreDecorationsNotTheRoseGoldRing() {
        // ring = true akan digambar sebagai cincin rose gold; bingkai baru harus lewat DiscordFrames.kt
        assertTrue(ProfileCatalog.newFrames.none { it.ring })
    }

    @Test
    fun newItemsComeBackFromTheirKey() {
        ProfileCatalog.newFrames.forEach { assertEquals(it, AvatarFrame.fromKey(it.key)) }
        ProfileCatalog.newCovers.forEach { assertEquals(it, ProfileCover.fromKey(it.key)) }
    }

    @Test
    fun aNewFrameAndANewCoverCanBeUsedWithAnAuraAndANameEffect() {
        val look = VsLook(NameEffect.GLOW, AvatarFrame.NEON_HALO, ProfileFx.LIQUIDGLASS, ProfileCover.BLACKHOLE)
        assertEquals(AvatarFrame.NEON_HALO, look.frame)
        assertEquals(ProfileFx.LIQUIDGLASS, look.fx)
        // memilih bingkai lain tidak melepas aura/sampul/efek nama, dan sebaliknya
        val next = look.copy(frame = AvatarFrame.EMBER_RING)
        assertEquals(ProfileFx.LIQUIDGLASS, next.fx)
        assertEquals(ProfileCover.BLACKHOLE, next.cover)
        assertEquals(NameEffect.GLOW, next.effect)
        assertEquals(AvatarFrame.EMBER_RING, look.copy(cover = ProfileCover.HOLOPRISM, fx = ProfileFx.NONE).copy(frame = AvatarFrame.EMBER_RING).frame)
    }

    @Test
    fun aNewLookSurvivesSaveAndLoad() {
        // Simpan memakai key; dibaca lagi lewat fromKey harus menghasilkan pilihan yang sama
        val look = VsLook(NameEffect.NEON, AvatarFrame.STAR_HALO, ProfileFx.SIGNATURE, ProfileCover.STARGAZER)
        val back = VsLook(
            NameEffect.fromKey(look.effectKey.ifEmpty { null }), AvatarFrame.fromKey(look.frame.key),
            ProfileFx.fromKey(look.fx.key), ProfileCover.fromKey(look.cover.key),
        )
        assertEquals(look, back)
        val user = VsUser("zann", effect = look.effect, frame = look.frame, fx = look.fx, cover = look.cover)
        assertEquals(look, VsLook.of(user))
        assertEquals(user, VsUser("zann").withLook(look))
    }

    @Test
    fun aDraftWithANewItemIsDirty() {
        val saved = VsLook()
        assertFalse(saved == saved.copy(frame = AvatarFrame.PRISM_RING))
        assertFalse(saved == saved.copy(cover = ProfileCover.LAVENDERMIST))
    }
}
