package com.zann.zlys.constants

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

// Kunci pengaturan Audio Lab. Disimpan di DataStore sendiri ("audiolab_prefs"), bukan di pengaturan 2.1.13.
// Tahap 5/6 menyambungkan yang memengaruhi pemutaran (kualitas, USB, transisi) ke pemutar.

val AudioQualityKey = stringPreferencesKey("audioQuality")


enum class AudioQuality {
    /** Best available from whichever backend is active. */
    AUTO,

    // YouTube tiers
    LOW,
    MEDIUM,
    HIGH,

    // Monochrome (TIDAL-backed) tiers
    LOSSLESS,
    HI_RES_LOSSLESS,
    DOLBY_ATMOS;

    /** Tiers only the Monochrome backend can serve; YouTube has no equivalent. */
    val usesMonochrome: Boolean
        get() = this == LOSSLESS || this == HI_RES_LOSSLESS || this == DOLBY_ATMOS
}


// where the sound goes: a plugged-in usb dac first, its own rate (or bit-perfect) on android 14+, 24-bit kept as float
val PreferUsbDacKey = booleanPreferencesKey("preferUsbDac")
val UsbPassthroughKey = booleanPreferencesKey("usbDacPassthrough")
val HiResOutputKey = booleanPreferencesKey("hiResFloatOutput")
val HiFiResamplerKey = booleanPreferencesKey("hiFiResampler")
val AudioPassModeKey = stringPreferencesKey("audioPassMode")
// lets the direct usb driver play a dac that has no volume of its own, at full scale
val AudioPassFixedVolumeKey = booleanPreferencesKey("audioPassFixedVolume")
// the direct usb driver's way to the dac: ZLYS (its own usbdevfs calls) or LIBUSB
val UsbDriverKey = stringPreferencesKey("usbDriver")
// what "turn these off" on dac's stuff switched off, as json, until "turn these back on" puts it back
val AudioPassRestoreKey = stringPreferencesKey("audioPassRestore")

/** how the passthrough switch reaches the dac; minSdk is the android each one needs */
enum class AudioPassMode(val minSdk: Int) {
    SONG_RATE(34),
    BIT_PERFECT(34),
    DIRECT_USB(24),
    EXCLUSIVE_USB(27),
    EXCLUSIVE_DAC(27),
    ;

    /** whether songs go to an output only zlys plays to, instead of through android's mixer */
    val exclusive: Boolean get() = this != SONG_RATE

    companion object {
        /** android 14 brought the dac's own mixer; before it only zlys's own driver reaches the dac */
        val Default: AudioPassMode
            get() = if (android.os.Build.VERSION.SDK_INT >= 34) SONG_RATE else DIRECT_USB
    }
}


val AudioNormalizationKey = booleanPreferencesKey("audioNormalization")

val CrossmixModeKey = stringPreferencesKey("crossmixMode")

/** The selected transition experience. Legacy crossfade keys remain the playback contract. */
enum class CrossmixMode {
    AUTO_CROSSFADE,
    OFF,
    MANUAL_CROSSFADE,
    CROSSMIX,
}

// crossmix unless someone picked otherwise: the old default was a plain 5 s crossfade that never mixed anything
val DefaultTransitionMode = CrossmixMode.CROSSMIX


// ---- Crossmix penuh (dari src-final) ----
val CrossfadeEnabledKey = booleanPreferencesKey("crossfadeEnabled")
val CrossfadeDurationKey = floatPreferencesKey("crossfadeDuration")
val CrossfadeGaplessKey = booleanPreferencesKey("crossfadeGapless")

// cara crossmix mencampur: panjang tumpang tindih, seberapa jauh tempo boleh disamakan, satu gaya atau pilihan planner, dan apakah stunt ikut
val CrossmixLengthKey = stringPreferencesKey("crossmixLength")
val CrossmixTempoMatchKey = stringPreferencesKey("crossmixTempoMatch")
/** nama CrossmixStyle, atau CrossmixStyleAuto agar planner yang memilih */
val CrossmixStyleKey = stringPreferencesKey("crossmixStyle")
const val CrossmixStyleAuto = "AUTO"
val CrossmixStuntsKey = booleanPreferencesKey("crossmixStunts")
// setiap pergantian lagu selalu campuran dua lagu, bukan potongan di akhir dan bukan fade biasa
val CrossmixAlwaysMixKey = booleanPreferencesKey("crossmixAlwaysMix")
/** berapa lama play() baru terdengar di ponsel ini, dipelajari dari pembacaan beat-lock pertama */
val CrossmixStartLatencyKey = floatPreferencesKey("crossmixStartLatencyMs")

/** panjang maksimal tumpang tindih crossmix: mengalikan batas planner */
enum class CrossmixLength(val scale: Float) {
    SHORT(0.6f),
    MEDIUM(1f),
    LONG(1.5f),
}

/** seberapa cepat lagu yang lebih lambat boleh dipercepat agar sama dengan yang lain; OFF tetap mengunci dua lagu yang sudah satu tempo */
enum class CrossmixTempoMatch(val maxSpeedUp: Float) {
    OFF(0.006f),
    GENTLE(0.04f),
    FULL(0.10f),
}

// efek crossmix yang dilapiskan pada fade jeda, putar, dan lewati
enum class TransportEffect(val label: String) {
    OFF("None"),
    ECHO("Echo"),
    REWIND("Rewind"),
    TAPE_STOP("Tape stop"),
    FAR_AWAY("Fade to far"),
    REVERB("Reverb wash"),
    FILTER("Filter sweep"),
}

// fade jeda, putar, dan lewati (dari src-final): saklar, durasi, dan efek crossmix yang dilapiskan
val TransportFadeEnabledKey = booleanPreferencesKey("transportFadeEnabled")
val TransportFadeSecondsKey = floatPreferencesKey("transportFadeSeconds")
val TransportEffectKey = stringPreferencesKey("transportEffect")
const val TransportFadeDefaultSeconds = 2f
const val TransportFadeMinSeconds = 0.5f
const val TransportFadeMaxSeconds = 10f
