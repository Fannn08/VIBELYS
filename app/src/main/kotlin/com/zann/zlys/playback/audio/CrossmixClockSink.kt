package com.zann.zlys.playback.audio

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer

/**
 * Memberi tahu prosesor Crossmix di posisi mana dalam lagunya setiap buffer berada. Media3 tidak memberi
 * prosesor audio cap waktu, tetapi setiap buffer lewat di sini bersama capnya, begitu juga offset aliran
 * yang mengubahnya menjadi posisi dalam lagu. (Versi ringkas dari src-final: tanpa kurva volume, ReplayGain,
 * dan spektrum, karena 2.1.15 mengurusnya sendiri.)
 */
@UnstableApi
class CrossmixClockSink(
    delegate: AudioSink,
    private val processor: CrossmixTransitionAudioProcessor,
) : ForwardingAudioSink(delegate) {

    private var lastTimestampUs = Long.MIN_VALUE

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        // buffer yang belum bisa diterima kembali dengan cap yang sama, sebagian terpakai;
        // mencapnya lagi akan menarik jam mundur sebesar yang sudah diproses
        if (presentationTimeUs != lastTimestampUs) {
            lastTimestampUs = presentationTimeUs
            processor.onInputTimestamp(presentationTimeUs)
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun flush() {
        lastTimestampUs = Long.MIN_VALUE
        super.flush()
    }

    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
        processor.onStreamOffset(outputStreamOffsetUs)
        super.setOutputStreamOffsetUs(outputStreamOffsetUs)
    }
}
