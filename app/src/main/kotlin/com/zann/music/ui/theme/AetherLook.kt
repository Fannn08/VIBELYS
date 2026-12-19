package com.zann.music.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.zann.music.R

/** "Gaya aplikasi" (Pengaturan > Tampilan): the VIBELYS look as it always was, or the AETHER look. */
enum class AppLook { KLASIK, AETHER }

/** True while the AETHER look is chosen; screens read it to pick their type and background. */
val LocalAetherLook = compositionLocalOf { false }

/**
 * The three faces of the AETHER look: Pinyon Script for names of pages and the wordmark, EB Garamond for section
 * headings and reading, Montserrat capitals for the names of things (fonts of AETHER, SIL OFL 1.1).
 */
object AetherFonts {
    val script: FontFamily by lazy { FontFamily(Font(R.font.pinyon_script, FontWeight.Normal)) }
    val serif: FontFamily by lazy { FontFamily(Font(R.font.eb_garamond, FontWeight.Normal)) }
    val sans: FontFamily by lazy { FontFamily(Font(R.font.montserrat, FontWeight.Medium)) }
}
