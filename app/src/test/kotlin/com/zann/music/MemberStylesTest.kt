package com.zann.music

import com.zann.music.data.friends.FriendProfile
import com.zann.music.data.friends.FriendUser
import com.zann.music.data.profile.AvatarFrame
import com.zann.music.data.profile.ProfileFx
import com.zann.music.data.room.MemberStyle
import com.zann.music.data.room.MemberStyles
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Foto + bingkai + aura pengirim chat: aturan "aktif" dan cache pengambilan profil. */
class MemberStylesTest {
    private fun profile(
        name: String, av: Long = 3L, fx: String = "", frm: String = "",
        effects: List<String> = emptyList(), hidden: Boolean = false,
    ) = FriendProfile(
        user = FriendUser(username = name, verified = false, official = false, badges = emptyList(), effects = effects, av = av),
        friends = emptyList(), fx = fx, frm = frm, hidden = hidden,
    )

    private var now = 1_000_000L
    private val calls = mutableListOf<String>()
    private val originalFetcher = MemberStyles.fetcher
    private val originalClock = MemberStyles.clock

    @Before fun setUp() {
        MemberStyles.reset()
        now = 1_000_000L
        calls.clear()
        MemberStyles.clock = { now }
    }

    @After fun tearDown() {
        MemberStyles.fetcher = originalFetcher
        MemberStyles.clock = originalClock
        MemberStyles.reset()
    }

    @Test fun auraAndFrameNeedAdminGrant() {
        val granted = MemberStyles.resolve(profile("Ani", fx = "neonpulse", frm = "rosegold", effects = listOf("pfx_neonpulse", "frm_rosegold")))
        assertEquals(MemberStyle(av = 3L, fx = ProfileFx.NEONPULSE, frame = AvatarFrame.ROSEGOLD), granted)
        val notGranted = MemberStyles.resolve(profile("Ani", fx = "neonpulse", frm = "rosegold", effects = listOf("pfx_starfield")))
        assertEquals(MemberStyle(av = 3L), notGranted)
    }

    @Test fun grantedButNotSelectedShowsNothing() {
        val s = MemberStyles.resolve(profile("Ani", effects = listOf("pfx_neonpulse", "frm_rosegold")))
        assertEquals(ProfileFx.NONE, s.fx)
        assertEquals(AvatarFrame.NONE, s.frame)
    }

    @Test fun privateProfileShowsNothing() {
        val s = MemberStyles.resolve(profile("Ani", fx = "neonpulse", frm = "rosegold", effects = listOf("pfx_neonpulse", "frm_rosegold"), hidden = true))
        assertEquals(MemberStyle.NONE, s)
    }

    @Test fun fetchesOncePerUserCaseInsensitiveAndKeepsLowercaseKeys() = runBlocking {
        MemberStyles.fetcher = { u -> calls += u; profile(u, fx = "neonpulse", effects = listOf("pfx_neonpulse")) }
        MemberStyles.ensure(listOf("Ani", "ani", "BUDI", " "))
        MemberStyles.ensure(listOf("ANI", "budi"))
        assertEquals(listOf("ani", "budi"), calls.sorted())
        assertEquals(setOf("ani", "budi"), MemberStyles.styles.value.keys)
        assertEquals(ProfileFx.NEONPULSE, MemberStyles.styles.value["ani"]?.fx)
    }

    @Test fun refreshesAfterTtl() = runBlocking {
        MemberStyles.fetcher = { u -> calls += u; profile(u) }
        MemberStyles.ensure(listOf("ani"))
        now += MemberStyles.TTL_MS - 1
        MemberStyles.ensure(listOf("ani"))
        assertEquals(1, calls.size)
        now += 1
        MemberStyles.ensure(listOf("ani"))
        assertEquals(2, calls.size)
    }

    @Test fun failureRetriesLaterAndKeepsPreviousStyle() = runBlocking {
        var fail = false
        MemberStyles.fetcher = { u -> calls += u; if (fail) null else profile(u, fx = "neonpulse", effects = listOf("pfx_neonpulse")) }
        MemberStyles.ensure(listOf("ani"))
        fail = true
        now += MemberStyles.TTL_MS
        MemberStyles.ensure(listOf("ani"))
        assertEquals(2, calls.size)
        assertEquals(ProfileFx.NEONPULSE, MemberStyles.styles.value["ani"]?.fx) // gaya lama bertahan saat gagal
        now += MemberStyles.RETRY_MS - 1
        MemberStyles.ensure(listOf("ani"))
        assertEquals(2, calls.size)
        now += 1
        MemberStyles.ensure(listOf("ani"))
        assertEquals(3, calls.size)
    }

    @Test fun exceptionFromFetcherIsTreatedAsFailure() = runBlocking {
        MemberStyles.fetcher = { throw java.io.IOException("putus") }
        MemberStyles.ensure(listOf("ani"))
        assertEquals(MemberStyle.NONE, MemberStyles.styles.value["ani"])
    }

    @Test fun cacheIsBounded() = runBlocking {
        MemberStyles.fetcher = { u -> profile(u) }
        MemberStyles.ensure((1..MemberStyles.MAX_ENTRIES + 20).map { "user$it" })
        assertEquals(MemberStyles.MAX_ENTRIES, MemberStyles.styles.value.size)
    }
}
