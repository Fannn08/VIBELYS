/**
 * NanzBeatles Project (C) 2026
 *
 * Reusable vector/custom-image logo component for Beatles supporting:
 * 1. Dynamic theme tinting (FOLLOW_THEME)
 * 2. Custom user logo color (CUSTOM)
 * 3. Custom user-uploaded image from gallery (CUSTOM_IMAGE)
 * 4. Automatic WCAG 3:1 contrast fallback against any background (UI, poster watermarks, and lyric video watermarks).
 */

package com.nanzbeatles.nanas.ui.component

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.graphics.drawable.toBitmap
import coil3.compose.AsyncImage
import com.nanzbeatles.nanas.R
import com.nanzbeatles.nanas.constants.LogoColorMode
import com.nanzbeatles.nanas.ui.theme.BeatlesThemeRuntimeState
import com.nanzbeatles.nanas.ui.theme.LocalExtendedThemeColors
import com.nanzbeatles.nanas.ui.theme.WCAG_MIN_CONTRAST_LARGE_OR_ICON
import com.nanzbeatles.nanas.ui.theme.ensureContrast
import java.io.File

/**
 * Resolves the effective logo color ensuring at least 3.0:1 WCAG contrast against [background].
 */
fun resolveReadableLogoColor(
    desiredLogoColor: Color,
    background: Color,
    minContrast: Float = WCAG_MIN_CONTRAST_LARGE_OR_ICON,
): Color = ensureContrast(
    foreground = desiredLogoColor,
    background = background,
    minContrast = minContrast,
)

/**
 * Tintable Beatles vector logo (`R.drawable.app_logo`) OR user-selected custom icon image.
 * Automatically follows `LocalExtendedThemeColors.current.logoColor` & `customIconUri`
 * and adjusts contrast if [backgroundForContrast] is provided.
 */
@Composable
fun BeatlesLogo(
    modifier: Modifier = Modifier,
    tint: Color = LocalExtendedThemeColors.current.logoColor,
    backgroundForContrast: Color? = null,
    customIconUri: String = LocalExtendedThemeColors.current.customIconUri,
    iconStyleDrawableRes: Int? = LocalExtendedThemeColors.current.iconStyleDrawableRes,
    followThemeTint: Boolean = true,
    shape: Shape = CircleShape,
    contentDescription: String? = "VIBELYS Logo",
) {
    if (true) {
        Image(
            painter = painterResource(R.drawable.vibelys_logo),
            contentDescription = contentDescription,
            modifier = modifier.clip(shape),
        )
        return
    }
    if (iconStyleDrawableRes != null) {
        Image(
            painter = painterResource(id = iconStyleDrawableRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .clip(shape)
                .scale(1.22f),
        )
        return
    }

    if (customIconUri.isNotBlank()) {
        AsyncImage(
            model = customIconUri,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
        return
    }

    val desiredVectorTint = if (followThemeTint) {
        tint
    } else if (BeatlesThemeRuntimeState.logoColorMode == LogoColorMode.CUSTOM) {
        BeatlesThemeRuntimeState.customLogoColor
    } else {
        // Default / Static launcher icon emblem is crisp white (#FFFFFF), never tinted pink by app theme.
        Color.White
    }

    val effectiveTint = remember(desiredVectorTint, backgroundForContrast) {
        if (backgroundForContrast != null) {
            resolveReadableLogoColor(desiredVectorTint, backgroundForContrast)
        } else {
            desiredVectorTint
        }
    }

    Icon(
        painter = painterResource(id = R.drawable.app_logo),
        contentDescription = contentDescription,
        tint = effectiveTint,
        modifier = modifier,
    )
}

/**
 * Circular or rounded badge containing the tinted [BeatlesLogo], the selected HD icon style,
 * or custom icon image, with automatic contrast protection against [containerColor].
 */
@Composable
fun BeatlesLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    logoSizeFraction: Float = 0.68f,
    shape: Shape = CircleShape,
    containerColor: Color = Color(0xFF0E131B),
    logoTint: Color = LocalExtendedThemeColors.current.logoColor,
    customIconUri: String = LocalExtendedThemeColors.current.customIconUri,
    iconStyleDrawableRes: Int? = LocalExtendedThemeColors.current.iconStyleDrawableRes,
    followThemeTint: Boolean = true,
    borderWidth: Dp = 1.dp,
    borderColor: Color? = null,
    contentDescription: String? = "VIBELYS Logo",
) {
    if (true) {
        Image(
            painter = painterResource(R.drawable.vibelys_logo),
            contentDescription = contentDescription,
            modifier = modifier.size(size).clip(shape),
        )
        return
    }
    val effectiveVectorTint = if (followThemeTint) {
        logoTint
    } else if (BeatlesThemeRuntimeState.logoColorMode == LogoColorMode.CUSTOM) {
        BeatlesThemeRuntimeState.customLogoColor
    } else {
        Color.White
    }
    val readableTint = remember(effectiveVectorTint, containerColor) {
        resolveReadableLogoColor(effectiveVectorTint, containerColor)
    }
    val resolvedBorder = borderColor ?: readableTint.copy(alpha = 0.32f)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(containerColor)
            .then(
                if (borderWidth > 0.dp && iconStyleDrawableRes == null) {
                    Modifier.border(borderWidth, resolvedBorder, shape)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (iconStyleDrawableRes != null) {
            Image(
                painter = painterResource(id = iconStyleDrawableRes),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .scale(1.22f),
            )
        } else if (customIconUri.isNotBlank()) {
            AsyncImage(
                model = customIconUri,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape),
            )
        } else {
            BeatlesLogo(
                tint = readableTint,
                backgroundForContrast = containerColor,
                customIconUri = "",
                iconStyleDrawableRes = null,
                followThemeTint = followThemeTint,
                contentDescription = contentDescription,
                modifier = Modifier.size(size * logoSizeFraction),
            )
        }
    }
}

/**
 * Loads an off-screen [Bitmap] of the user's selected HD icon style, custom image, or the
 * Beatles vector logo for native Canvas renderers. When [followThemeTint] is false (watermarks),
 * it follows ONLY the user's selected app icon and never takes pink/theme accent tinting.
 */
fun loadTintedBeatlesLogoBitmap(
    context: Context,
    sizePx: Int = 128,
    backgroundForContrast: Color = Color(0xFF0A1622),
    explicitTint: Color? = null,
    followThemeTint: Boolean = true,
): Bitmap? {
    return runCatching {
        val activeStyleRes = BeatlesThemeRuntimeState.activeIconDrawableRes
        if (explicitTint == null && activeStyleRes != null) {
            val styleDrawable = ContextCompat.getDrawable(context, activeStyleRes)
            if (styleDrawable != null) {
                val rawBmp = styleDrawable.toBitmap(432, 432, Bitmap.Config.ARGB_8888)
                val inset = (rawBmp.width * 0.10f).toInt()
                val cropped = Bitmap.createBitmap(
                    rawBmp,
                    inset,
                    inset,
                    (rawBmp.width - inset * 2).coerceAtLeast(1),
                    (rawBmp.height - inset * 2).coerceAtLeast(1),
                )
                return@runCatching createCircularScaledBitmap(cropped, sizePx)
            }
        }

        val activeCustomUri = BeatlesThemeRuntimeState.customIconUri
        if (explicitTint == null &&
            BeatlesThemeRuntimeState.logoColorMode == LogoColorMode.CUSTOM_IMAGE &&
            activeCustomUri.isNotBlank()
        ) {
            val customFile = File(context.filesDir, "custom_app_icon.png")
            val rawBmp = if (customFile.exists()) {
                BitmapFactory.decodeFile(customFile.absolutePath)
            } else {
                val parsedUri = Uri.parse(activeCustomUri.substringBefore("?"))
                parsedUri.path?.let { BitmapFactory.decodeFile(it) }
            }
            if (rawBmp != null) {
                return@runCatching createCircularScaledBitmap(rawBmp, sizePx)
            }
        }

        val rawDrawable = ContextCompat.getDrawable(context, R.drawable.app_logo) ?: return null
        val drawable = DrawableCompat.wrap(rawDrawable.mutate())
        val baseTint = when {
            explicitTint != null -> explicitTint
            followThemeTint -> BeatlesThemeRuntimeState.resolvedLogoColor
            BeatlesThemeRuntimeState.logoColorMode == LogoColorMode.CUSTOM -> BeatlesThemeRuntimeState.customLogoColor
            else -> Color.White
        }
        val readableTint = resolveReadableLogoColor(baseTint, backgroundForContrast)
        DrawableCompat.setTint(drawable, readableTint.toArgb())
        drawable.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }.getOrNull()
}

private fun createCircularScaledBitmap(source: Bitmap, sizePx: Int): Bitmap {
    val scaled = Bitmap.createScaledBitmap(source, sizePx, sizePx, true)
    val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val radius = sizePx / 2f
    canvas.drawCircle(radius, radius, radius, paint)
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    canvas.drawBitmap(scaled, 0f, 0f, paint)
    return output
}
