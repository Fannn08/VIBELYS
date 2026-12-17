/**
 * NanzBeatles Project (C) 2026
 */

package com.nanzbeatles.nanas.ui.screens.wrapped

object WrappedConstants {
    const val YEAR = 2025
    const val MONTH = 10 // October (1-based)
    val PLAYLIST_NAME: String
        get() = com.nanzbeatles.nanas.utils.AppLocaleManager.localized("October Recap", "Ringkasan Oktober")
    const val BG_START_SEC = 71L // 1:11

    val displayMonthYear: String
        get() = com.nanzbeatles.nanas.utils.AppLocaleManager.localized("October", "Oktober")
}
