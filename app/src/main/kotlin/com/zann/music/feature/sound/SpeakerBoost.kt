package com.zann.music.feature.sound

import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import com.zann.music.AppGraph
import com.zann.music.R
import com.zann.music.playback.OutputRoute
import com.zann.music.playback.PlaybackHub
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * "Penguat speaker": raises the level only while the phone's own speaker plays. Headphones, DACs and Bluetooth never
 * get it. It uses the platform's LoudnessEnhancer on the main player's audio session, which lifts the whole mix
 * and limits it, so a raised level stays clean up to the chosen step.
 */
enum class SpeakerBoostLevel(val millibel: Int, val label: Int) {
    OFF(0, R.string.speaker_boost_off),
    LOW(400, R.string.speaker_boost_low),
    MEDIUM(800, R.string.speaker_boost_medium),
    HIGH(1200, R.string.speaker_boost_high),
}

object SpeakerBoost {
    private const val TAG = "SpeakerBoost"
    private var started = false
    private var effect: LoudnessEnhancer? = null
    private var session = 0

    fun start(graph: AppGraph) {
        if (started) return
        started = true
        var level = SpeakerBoostLevel.OFF
        graph.scope.launch {
            combine(graph.prefs.flow(SoundPrefs.SpeakerBoost), PlaybackHub.audioSessionId) { l, s -> l to s }
                .collect { (l, s) ->
                    level = l
                    apply(s, l)
                }
        }
        // the output can change while the same session plays (headphones in or out): look again every second
        graph.scope.launch {
            while (true) {
                delay(1000)
                if (level != SpeakerBoostLevel.OFF || effect != null) apply(PlaybackHub.audioSessionId.value, level)
            }
        }
    }

    private fun apply(sessionId: Int, level: SpeakerBoostLevel) {
        val want = if (level != SpeakerBoostLevel.OFF && OutputRoute.speaker && sessionId != 0) level.millibel else 0
        try {
            if (sessionId != session) {
                effect?.release()
                effect = null
                session = sessionId
            }
            if (want == 0) {
                effect?.let { it.setTargetGain(0); it.enabled = false }
                return
            }
            val e = effect ?: LoudnessEnhancer(sessionId).also { effect = it }
            e.setTargetGain(want)
            e.enabled = true
        } catch (t: Throwable) {
            Log.w(TAG, "speaker boost unavailable", t)
            runCatching { effect?.release() }
            effect = null
        }
    }
}
