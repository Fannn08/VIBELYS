package com.zann.music.feature.beatvideo

import android.graphics.Typeface
import android.os.Build

/** Pemilih font untuk renderer video lirik (menggantikan paket lama nanzbeatles). */
object CustomFontManager {
    fun resolveExporterTypeface(weight: Int): Typeface =
        if (Build.VERSION.SDK_INT >= 28) {
            Typeface.create(Typeface.DEFAULT, weight.coerceIn(100, 900), false)
        } else {
            if (weight >= 600) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
}
