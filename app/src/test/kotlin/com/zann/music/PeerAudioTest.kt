package com.zann.music

import com.zann.music.data.room.voice.MemoryPeerAudioStore
import com.zann.music.data.room.voice.PeerAudio
import org.junit.Assert.assertEquals
import org.junit.Test

class PeerAudioTest {
    @Test fun localMuteSilencesButRemembersVolume() {
        val a = PeerAudio(volume = 0.4f)
        val muted = a.copy(mutedForMe = true)
        assertEquals(0f, muted.gain, 0f)
        assertEquals(40, muted.percent)
        assertEquals(0.4f, muted.copy(mutedForMe = false).gain, 0f)
    }

    @Test fun volumeIsClamped() {
        assertEquals(1f, PeerAudio(volume = 3f).gain, 0f)
        assertEquals(0f, PeerAudio(volume = -1f).gain, 0f)
    }

    @Test fun settingsAreSeparatePerAccountAndIgnoreCase() {
        val store = MemoryPeerAudioStore()
        store.save("Me", "Rani", PeerAudio(0.2f))
        assertEquals(PeerAudio(0.2f), store.load("me", "rani"))
        assertEquals(PeerAudio(), store.load("lain", "rani"))
    }
}
