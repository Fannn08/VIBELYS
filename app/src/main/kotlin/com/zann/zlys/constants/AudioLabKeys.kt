package com.zann.zlys.constants

import androidx.datastore.preferences.core.booleanPreferencesKey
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

