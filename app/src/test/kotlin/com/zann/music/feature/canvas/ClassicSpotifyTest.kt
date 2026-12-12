package com.zann.music.feature.canvas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cara Canvas 2.1.19 yang dipindahkan: kode TOTP (vektor RFC 6238), base32 dan penilaian judul + artis. */
class ClassicSpotifyTest {
    // RFC 6238, rahasia ASCII "12345678901234567890", SHA-1; kode 6 digit = 6 digit terakhir kode 8 digit di RFC
    private val secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"

    @Test
    fun totpMatchesRfc6238Vectors() {
        assertEquals("287082", ClassicSpotify.totp(secret, 59L))
        assertEquals("081804", ClassicSpotify.totp(secret, 1_111_111_109L))
        assertEquals("005924", ClassicSpotify.totp(secret, 1_234_567_890L))
    }

    @Test
    fun base32DecodesWithAndWithoutPadding() {
        assertEquals("foo", String(ClassicSpotify.base32("MZXW6===")))
        assertEquals("foo", String(ClassicSpotify.base32("mzxw6")))
        assertEquals("foobar", String(ClassicSpotify.base32("MZXW6YTBOI======")))
    }

    @Test
    fun sameSongScoresHigh() {
        val s = ClassicMatch.score("Hati-Hati di Jalan", "Tulus", "Hati-Hati di Jalan", "Tulus", 200_000, 201_000)
        assertTrue("skor $s", s >= 90)
    }

    @Test
    fun youtubeNoiseInTitleIsIgnored() {
        val s = ClassicMatch.score("Tulus - Monokrom (Official Video)", "Tulus", "Monokrom", "Tulus", 0, 0)
        assertTrue("skor $s", s >= 50)
    }

    @Test
    fun otherArtistSameTitleIsRejected() {
        val s = ClassicMatch.score("Halo", "Beyoncé", "Halo", "Cover Band", 0, 0)
        assertTrue("skor $s", s < 50)
    }
}
