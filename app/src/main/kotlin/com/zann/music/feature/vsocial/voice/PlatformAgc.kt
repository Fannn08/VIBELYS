package com.zann.music.feature.vsocial.voice

import android.content.Context
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.media.audiofx.AutomaticGainControl
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * AutomaticGainControl bawaan Android. WebRTC hanya memasang AEC dan NoiseSuppressor perangkat keras, dan tidak
 * membuka id sesi rekamannya, jadi sesinya dicari lewat daftar rekaman aktif (sumber VOICE_COMMUNICATION).
 * Ini pelengkap: AGC perangkat lunak WebRTC tetap aktif, sehingga HP tanpa efek ini tidak kehilangan apa-apa.
 */
internal class PlatformAgc(context: Context) {
    private val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val effects = HashMap<Int, AutomaticGainControl>()
    private var started = false

    private val callback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) = sync(configs)
    }

    fun start() {
        if (started || !AutomaticGainControl.isAvailable()) return
        started = true
        audio.registerAudioRecordingCallback(callback, Handler(Looper.getMainLooper()))
        sync(audio.activeRecordingConfigurations)
    }

    fun stop() {
        if (!started) return
        started = false
        audio.unregisterAudioRecordingCallback(callback)
        effects.values.forEach { runCatching { it.release() } }
        effects.clear()
    }

    private fun sync(configs: List<AudioRecordingConfiguration>) {
        if (!started) return
        val ids = configs
            .filter { it.clientAudioSource == MediaRecorder.AudioSource.VOICE_COMMUNICATION }
            .map { it.clientAudioSessionId }
            .toSet()
        (effects.keys - ids).toList().forEach { id -> effects.remove(id)?.let { runCatching { it.release() } } }
        (ids - effects.keys).forEach { id ->
            runCatching { AutomaticGainControl.create(id)?.also { it.enabled = true } }
                .onFailure { Log.w("PlatformAgc", "AGC tidak bisa dipasang", it) }
                .getOrNull()
                ?.let { effects[id] = it }
        }
    }
}
