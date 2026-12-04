package com.zann.zlys.eq

import android.content.Context
import androidx.media3.common.util.UnstableApi
import com.zann.zlys.eq.audio.CustomEqualizerAudioProcessor
import com.zann.zlys.eq.audio.EightDAudioProcessor
import com.zann.zlys.eq.audio.LoudnessAudioProcessor
import com.zann.zlys.eq.audio.ReverbAudioProcessor
import com.zann.zlys.eq.audio.SpatialAudioProcessor
import com.zann.zlys.eq.audio.StageAudioProcessor
import com.zann.zlys.eq.audio.TrackLevel
import com.zann.zlys.eq.autoeq.AutoEqRepository
import com.zann.zlys.eq.data.EQProfileRepository
import com.zann.zlys.eq.mixer.MixerAudioProcessor
import com.zann.zlys.eq.mixer.MixerStore
import com.zann.zlys.eq.mixer.ModuleProcessors
import com.zann.zlys.playback.audio.AudioFxChainProcessor

/**
 * Pengganti Hilt di 2.1.13: satu set objek Audio Lab untuk seluruh proses (dipakai layar dan service pemutar).
 * Urutan pembuatan sama dengan graf Hilt di src-final.
 */
object AudioLabGraph {
    class Graph(context: Context) {
        val equalizerService = EqualizerService()
        val audioFx = AudioFxService()
        val legacyProfiles = EQProfileRepository(context)
        val modules = ModuleProcessors()
        val mixer = MixerStore(context, modules)
        val store = AudioLabStore(context, equalizerService, audioFx, legacyProfiles, mixer)
        val autoEq = AutoEqRepository(context)
    }

    @Volatile private var instance: Graph? = null

    fun get(context: Context): Graph = instance ?: synchronized(this) {
        instance ?: Graph(context.applicationContext).also { instance = it }
    }
}

/** rantai Audio Lab milik satu ExoPlayer (pemain utama dan ekor crossfade masing-masing punya sendiri) */
@UnstableApi
class AudioLabPipeline(context: Context) {
    private val graph = AudioLabGraph.get(context)
    private val eq = CustomEqualizerAudioProcessor()
    val trackLevel = TrackLevel()

    val chain = AudioFxChainProcessor(
        eq = eq,
        mixer = MixerAudioProcessor(graph.mixer),
        stage = StageAudioProcessor(graph.audioFx),
        spatial = SpatialAudioProcessor(graph.audioFx),
        reverb = ReverbAudioProcessor(graph.audioFx),
        loudness = LoudnessAudioProcessor(graph.audioFx, trackLevel),
        eightD = EightDAudioProcessor(graph.audioFx),
    )

    init {
        graph.equalizerService.addAudioProcessor(eq)
    }

    fun release() {
        graph.equalizerService.removeAudioProcessor(eq)
    }
}
