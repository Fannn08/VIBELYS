package com.zann.music.data.room.voice

/** Pengaturan suara satu peserta, hanya berlaku di HP ini. */
data class PeerAudio(
    /** 0f..1f (0%..100%). */
    val volume: Float = 1f,
    /** "Bisukan untuk saya". Volume tetap diingat supaya kembali seperti semula saat dilepas. */
    val mutedForMe: Boolean = false,
) {
    val gain: Float get() = if (mutedForMe) 0f else volume.coerceIn(0f, 1f)
    val percent: Int get() = Math.round(volume.coerceIn(0f, 1f) * 100)
    val isDefault: Boolean get() = !mutedForMe && percent == 100
}

/** Penyimpanan pengaturan per pasangan (akun saya, peserta). */
interface PeerAudioStore {
    fun load(owner: String, peer: String): PeerAudio
    fun save(owner: String, peer: String, audio: PeerAudio)
}

class MemoryPeerAudioStore : PeerAudioStore {
    private val map = HashMap<String, PeerAudio>()
    private fun key(owner: String, peer: String) = owner.lowercase() + "/" + peer.lowercase()
    override fun load(owner: String, peer: String) = map[key(owner, peer)] ?: PeerAudio()
    override fun save(owner: String, peer: String, audio: PeerAudio) { map[key(owner, peer)] = audio }
}
