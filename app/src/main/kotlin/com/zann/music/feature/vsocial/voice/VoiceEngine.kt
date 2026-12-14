package com.zann.music.feature.vsocial.voice

import kotlinx.coroutines.flow.StateFlow

enum class VoiceConnection { IDLE, CONNECTING, CONNECTED, RECONNECTING, FAILED }

data class VoiceSnapshot(
    val connection: VoiceConnection = VoiceConnection.IDLE,
    /** Username (huruf kecil) yang sedang terdengar berbicara, hasil deteksi server suara. */
    val speaking: Set<String> = emptySet(),
    /** Mic HP ini benar-benar sedang mengirim suara. */
    val micLive: Boolean = false,
    /** false = server suara mencabut hak bicara (mis. dibisukan Host). */
    val canPublish: Boolean = false,
    /** false = jangan sambung ulang otomatis (mis. akun yang sama masuk dari HP lain). */
    val retryable: Boolean = true,
)

/** Kontrak mesin suara. ViewModel hanya bergantung pada ini, jadi bisa diganti fake saat tes atau SDK lain. */
interface VoiceEngine {
    val snapshot: StateFlow<VoiceSnapshot>

    /** Sambung sebagai pendengar (mic mati). Melempar exception kalau gagal. */
    suspend fun connect(url: String, token: String)

    /** @return true kalau mic sekarang sesuai permintaan. */
    suspend fun setMicEnabled(enabled: Boolean): Boolean

    /** Volume satu peserta di HP ini saja, 0f..1f. Diingat dan diterapkan lagi saat peserta menyambung ulang. */
    fun setPeerGain(username: String, gain: Float)

    /** Putus dan lepaskan mic serta perangkat audio. Aman dipanggil berulang. */
    fun disconnect()
}

/** Tanpa suara; dipakai sebagai default aman (tes, preview). */
class SilentVoiceEngine : VoiceEngine {
    override val snapshot = kotlinx.coroutines.flow.MutableStateFlow(VoiceSnapshot())
    override suspend fun connect(url: String, token: String) = throw UnsupportedOperationException("tanpa suara")
    override suspend fun setMicEnabled(enabled: Boolean) = !enabled
    override fun setPeerGain(username: String, gain: Float) = Unit
    override fun disconnect() = Unit
}
