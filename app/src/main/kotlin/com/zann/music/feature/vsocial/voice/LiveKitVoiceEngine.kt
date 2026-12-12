package com.zann.music.feature.vsocial.voice

import android.content.Context
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import io.livekit.android.AudioOptions
import io.livekit.android.LiveKit
import io.livekit.android.LiveKitOverrides
import io.livekit.android.RoomOptions
import io.livekit.android.events.DisconnectReason
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.track.LocalAudioTrackOptions
import io.livekit.android.room.track.RemoteAudioTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Voice chat lewat LiveKit (WebRTC). Dipakai hanya dari main thread.
 *
 * Kejernihan suara:
 *  - AcousticEchoCanceler dan NoiseSuppressor perangkat keras Android dipakai kalau HP mendukung,
 *    dengan pemrosesan WebRTC (echo, noise, gain, high-pass) sebagai dasar.
 *  - AutomaticGainControl Android dipasang lewat [PlatformAgc].
 *  - Rute audio (Bluetooth, headset, speaker) diurus AudioSwitch bawaan LiveKit dalam mode panggilan.
 */
class LiveKitVoiceEngine(context: Context) : VoiceEngine {
    private val app = context.applicationContext
    private val _snapshot = MutableStateFlow(VoiceSnapshot())
    override val snapshot: StateFlow<VoiceSnapshot> = _snapshot.asStateFlow()

    private val gains = HashMap<String, Float>()
    private val agc = PlatformAgc(app)
    private var room: Room? = null
    private var scope: CoroutineScope? = null

    override suspend fun connect(url: String, token: String) {
        disconnect()
        _snapshot.value = VoiceSnapshot(connection = VoiceConnection.CONNECTING)
        var created: Room? = null
        try {
            val r = createRoom().also { created = it; room = it }
            val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope = it }
            // UNDISPATCHED: pendengar event sudah terpasang sebelum connect() mulai.
            s.launch(start = CoroutineStart.UNDISPATCHED) { r.events.collect { onEvent(r, it) } }
            r.connect(url, token)
            if (room !== r) throw CancellationException("sambungan suara dibatalkan")
            agc.start()
            applyAllGains(r)
            _snapshot.update {
                it.copy(connection = VoiceConnection.CONNECTED, canPublish = r.localParticipant.permissions?.canPublish == true)
            }
        } catch (e: Throwable) {
            // Hanya bersihkan kalau sambungan ini masih yang aktif (bisa saja sudah digantikan).
            if (created != null && room === created) {
                release()
                _snapshot.value = VoiceSnapshot(connection = if (e is CancellationException) VoiceConnection.IDLE else VoiceConnection.FAILED)
            } else if (created == null) {
                _snapshot.value = VoiceSnapshot(connection = VoiceConnection.FAILED)
            }
            throw e
        }
    }

    private fun createRoom(): Room = LiveKit.create(
        appContext = app,
        options = RoomOptions(
            audioTrackCaptureDefaults = LocalAudioTrackOptions(
                noiseSuppression = true,
                echoCancellation = true,
                autoGainControl = true,
                highPassFilter = true,
                typingNoiseDetection = true,
            ),
        ),
        overrides = LiveKitOverrides(
            audioOptions = AudioOptions(
                javaAudioDeviceModuleCustomizer = { builder ->
                    builder.setUseHardwareAcousticEchoCanceler(AcousticEchoCanceler.isAvailable())
                    builder.setUseHardwareNoiseSuppressor(NoiseSuppressor.isAvailable())
                },
            ),
        ),
    )

    override suspend fun setMicEnabled(enabled: Boolean): Boolean {
        val r = room ?: return !enabled
        return try {
            val ok = r.localParticipant.setMicrophoneEnabled(enabled)
            if (room === r) _snapshot.update { it.copy(micLive = enabled && ok, speaking = if (enabled) it.speaking else it.speaking - r.myName()) }
            ok || !enabled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "gagal mengubah mic", e)
            // Privasi: kalau mic tidak bisa dimatikan, putus sambungan daripada tetap mengirim suara.
            if (!enabled && room === r) {
                release()
                _snapshot.value = VoiceSnapshot(connection = VoiceConnection.FAILED)
            }
            false
        }
    }

    override fun setPeerGain(username: String, gain: Float) {
        gains[username.lowercase()] = gain.coerceIn(0f, 1f)
        room?.let(::applyAllGains)
    }

    override fun disconnect() {
        release()
        _snapshot.value = VoiceSnapshot()
    }

    private fun release() {
        val r = room
        room = null
        scope?.cancel()
        scope = null
        agc.stop()
        if (r != null) runCatching { r.disconnect(); r.release() }.onFailure { Log.w(TAG, "gagal menutup suara", it) }
    }

    private fun onEvent(r: Room, event: RoomEvent) {
        if (room !== r) return
        when (event) {
            is RoomEvent.ActiveSpeakersChanged -> {
                val names = event.speakers.mapNotNull { it.identity?.value?.lowercase() }.toSet()
                _snapshot.update { it.copy(speaking = names) }
            }
            is RoomEvent.TrackSubscribed -> applyAllGains(r)
            is RoomEvent.Reconnecting -> _snapshot.update { it.copy(connection = VoiceConnection.RECONNECTING, speaking = emptySet()) }
            is RoomEvent.Reconnected -> {
                applyAllGains(r)
                _snapshot.update { it.copy(connection = VoiceConnection.CONNECTED) }
            }
            is RoomEvent.ParticipantPermissionsChanged -> if (event.participant === r.localParticipant) {
                val can = event.newPermissions?.canPublish == true
                _snapshot.update { it.copy(canPublish = can, micLive = it.micLive && can) }
            }
            is RoomEvent.Disconnected -> {
                val retry = event.reason != DisconnectReason.DUPLICATE_IDENTITY
                release()
                _snapshot.value = VoiceSnapshot(connection = VoiceConnection.FAILED, retryable = retry)
            }
            else -> Unit
        }
    }

    private fun Room.myName(): String = localParticipant.identity?.value?.lowercase().orEmpty()

    private fun applyAllGains(r: Room) {
        r.remoteParticipants.values.forEach { p ->
            val gain = gains[p.identity?.value?.lowercase() ?: return@forEach] ?: 1f
            p.trackPublications.values.forEach { pub ->
                (pub.track as? RemoteAudioTrack)?.setVolume(gain.toDouble())
            }
        }
    }

    private companion object {
        const val TAG = "LiveKitVoice"
    }
}
