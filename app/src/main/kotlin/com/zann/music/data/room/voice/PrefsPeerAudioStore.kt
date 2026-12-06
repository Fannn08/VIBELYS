package com.zann.music.data.room.voice

import android.content.Context

/** Volume dan local mute diingat antar sesi, seperti di Discord. */
class PrefsPeerAudioStore(context: Context) : PeerAudioStore {
    private val prefs = context.applicationContext.getSharedPreferences("live_room_audio", Context.MODE_PRIVATE)

    private fun key(owner: String, peer: String) = owner.lowercase() + "/" + peer.lowercase()

    override fun load(owner: String, peer: String): PeerAudio {
        val k = key(owner, peer)
        return PeerAudio(prefs.getFloat("$k/v", 1f), prefs.getBoolean("$k/m", false))
    }

    override fun save(owner: String, peer: String, audio: PeerAudio) {
        val k = key(owner, peer)
        prefs.edit().apply {
            if (audio.isDefault) remove("$k/v").remove("$k/m")
            else putFloat("$k/v", audio.volume).putBoolean("$k/m", audio.mutedForMe)
        }.apply()
    }
}
