/**
 * NanzBeatles Project (C) 2026
 *
 * Renderer off-screen native Android Canvas beresolusi penuh (720p HD / 1080p Full HD) untuk
 * ekspor Poster Video (.MP4) dan Foto Live (.JPG):
 * - Nol recomposition Compose per frame & nol tunggu VSync / GPU readback -> 5-10x lebih cepat
 * - Setiap kartu lagu di-pre-render sekali pada resolusi penuh tajam (supersampled), bukan hasil
 *   upscale dari kotak pratinjau editor yang kecil
 * - Mendukung penuh kedua tema kartu Mode 2 (Glassmorphism Card & Akrilik Klasik), perspektif 3D
 *   Camera, motion blur saat Flip, kilau shine khusus di kartu (tidak menutupi gambar asli),
 *   kilau bintang optik (StarFlare) berkedip, zoom halus background+karakter, stiker, & watermark.
 */

package com.nanzbeatles.nanas.poster

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.nanzbeatles.nanas.R
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class PosterNativeRenderer(
    context: Context,
    private val width: Int,
    private val height: Int,
    private val elements: List<PosterElement>,
    private val cards: List<PosterCardData>,
    private val cutouts: List<Bitmap?>,
    private val backgrounds: List<Bitmap>,
    private val bgMode: BackgroundMode,
    private val solidColor: Int,
    private val gradient: Pair<Int, Int>,
    private val baseSize: (PosterElement, Float, Float) -> Pair<Float, Float>,
    private val mode: PosterMode,
    private val mode2CardTheme: Mode2CardTheme,
    private val fotoLiveAnimMode: FotoLiveAnimMode,
    private val sparkle: Boolean,
    private val posterShine: Boolean,
    private val bgBreathZoom: Boolean = true,
    private val animDurationSec: Float,
    private val loopContinuous: Boolean,
    private val waveSpeed: Float,
    private val flipSpeed: Float,
) {
    private val cw = width.toFloat()
    private val ch = height.toFloat()
    private val hasUserRasterIcon: Boolean =
        com.nanzbeatles.nanas.ui.theme.BeatlesThemeRuntimeState.activeIconDrawableRes != null ||
            (com.nanzbeatles.nanas.ui.theme.BeatlesThemeRuntimeState.logoColorMode == com.nanzbeatles.nanas.constants.LogoColorMode.CUSTOM_IMAGE &&
                com.nanzbeatles.nanas.ui.theme.BeatlesThemeRuntimeState.customIconUri.isNotBlank())
    private val appLogoBitmap: Bitmap? = com.nanzbeatles.nanas.ui.component.loadTintedBeatlesLogoBitmap(
        context = context,
        sizePx = 128,
        backgroundForContrast = androidx.compose.ui.graphics.Color(0xFF0A1622),
        followThemeTint = false,
    )

    private val stickerBitmaps = HashMap<Int, Bitmap?>()
    private val preRenderedCards = HashMap<Int, Bitmap>()
    private val preparedBackgrounds = ArrayList<Bitmap>(backgrounds.size)
    private val preparedCutouts = ArrayList<Bitmap?>(cutouts.size)
    private val ownedBitmaps = ArrayList<Bitmap>()
    private var preRenderedShadowBmp: Bitmap? = null
    private var preRenderedBezelBmp: Bitmap? = null
    private var preRenderedStarFlareBmp: Bitmap? = null
    private var preRenderedWatermarkBmp: Bitmap? = null
    private var preRenderedGradientBg: Bitmap? = null
    private var watermarkDrawLeft = 0f
    private var watermarkDrawTop = 0f
    private val cardElementsOrder: List<String> = if (mode == PosterMode.PHOTO3D) {
        elements.filter { it.kind == ElementKind.CARD }.map { it.id }
    } else {
        emptyList()
    }

    private val camera3D = Camera()
    private val matrix3D = Matrix()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val additivePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val flareSrcRect = Rect(0, 0, 192, 192)
    private val tmpDstRectF = RectF()
    private val tmpBezelRectF = RectF()
    private val tmpCardRectF = RectF()
    private val tmpShadowRectF = RectF()
    private val tmpRimRectF = RectF()
    private val tmpStarRectF = RectF()
    private val tmpClipPath = Path()
    private val tmpCropDstRectF = RectF()
    private val tmpCropTargetRectF = RectF()

    // Skala jarak kamera 3D setara Compose cameraDistance = 11f * density (natural, tidak fish-eye)
    private val cameraZ = -32f * (max(cw, ch) / 1080f).coerceAtLeast(0.6f)

    init {
        // Pre-scale background & cutout ke ukuran maksimum yang dibutuhkan kanvas ini agar software drawBitmap 2-3x lebih cepat
        val maxRenderLong = max(width, height)
        val camMaxZoom = 1.12f
        backgrounds.forEachIndexed { idx, src ->
            if (src.isRecycled || src.width <= 0 || src.height <= 0) {
                preparedBackgrounds.add(src)
            } else {
                val maxElScale = elements.filter { it.kind == ElementKind.BACKGROUND && it.refIndex == idx }
                    .maxOfOrNull { it.scale } ?: 1f
                val targetMaxSide = (maxRenderLong * maxElScale * camMaxZoom).roundToInt().coerceAtLeast(maxRenderLong)
                preparedBackgrounds.add(downscaleIfOversized(src, targetMaxSide))
            }
        }
        cutouts.forEachIndexed { idx, src ->
            if (src == null || src.isRecycled || src.width <= 0 || src.height <= 0) {
                preparedCutouts.add(src)
            } else {
                val el = elements.firstOrNull { it.kind == ElementKind.CUTOUT && it.refIndex == idx }
                val bw = el?.let { baseSize(it, cw, ch).first } ?: cw
                val bh = el?.let { baseSize(it, cw, ch).second } ?: ch
                val sc = (el?.scale ?: 1f) * camMaxZoom
                val targetMaxSide = (max(bw, bh) * sc * 1.12f).roundToInt().coerceAtLeast(320)
                preparedCutouts.add(downscaleIfOversized(src, targetMaxSide))
            }
        }

        if (bgMode == BackgroundMode.GRADIENT) {
            preRenderedGradientBg = runCatching {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bmp ->
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(0f, 0f, 0f, ch, gradient.first, gradient.second, Shader.TileMode.CLAMP)
                    }
                    Canvas(bmp).drawRect(0f, 0f, cw, ch, p)
                }
            }.getOrNull()
        }

        // Pre-render stiker yang dipakai di kanvas
        elements.filter { it.kind == ElementKind.STICKER }.forEach { el ->
            val idx = el.refIndex.coerceIn(0, STAR_STICKER_RES.lastIndex)
            if (!stickerBitmaps.containsKey(idx)) {
                stickerBitmaps[idx] = runCatching {
                    BitmapFactory.decodeResource(context.resources, STAR_STICKER_RES[idx])
                }.getOrNull()
            }
        }

        // Pre-render setiap kartu Mode 2 pada resolusi penuh supersampled + cache bezel, shadow, star flare & watermark
        if (mode == PosterMode.PHOTO3D) {
            val sampleCardEl = elements.firstOrNull { it.kind == ElementKind.CARD }
            if (sampleCardEl != null) {
                val (bw, bh) = baseSize(sampleCardEl, cw, ch)
                val maxScale = elements.filter { it.kind == ElementKind.CARD }
                    .maxOfOrNull { it.scale } ?: 1f
                val targetW = (bw * maxScale * 1.18f).roundToInt().coerceIn(280, 960)
                val targetH = (bh * maxScale * 1.18f).roundToInt().coerceIn(420, 1460)
                cards.forEachIndexed { idx, cardData ->
                    preRenderedCards[idx] = renderStaticCardBitmap(
                        card = cardData,
                        w = targetW,
                        h = targetH,
                        theme = mode2CardTheme,
                        enableStaticShine = posterShine,
                    )
                }
                preRenderedBezelBmp = createPreRenderedBezelBitmap(targetW, targetH, mode2CardTheme)
            }
            preRenderedShadowBmp = createSoftCardShadowBitmap()
            preRenderedStarFlareBmp = createPreRenderedStarFlareBitmap()
            preRenderedWatermarkBmp = createMode2WatermarkBitmap()
        }
    }

    private fun downscaleIfOversized(src: Bitmap, maxAllowedSide: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= (maxAllowedSide * 1.25f).roundToInt() || maxAllowedSide <= 0) return src
        val s = maxAllowedSide.toFloat() / longest.toFloat()
        val dw = (src.width * s).roundToInt().coerceAtLeast(64)
        val dh = (src.height * s).roundToInt().coerceAtLeast(64)
        return Bitmap.createScaledBitmap(src, dw, dh, true).also { ownedBitmaps.add(it) }
    }

    /**
     * Merender 1 frame penuh ke [canvas] pada timestamp [timeSec] (`null` = posisi statis poster).
     * Menerapkan animasi zoom-in & zoom-out sangat pelan pada background foto + karakter saat [bgBreathZoom] aktif.
     */
    fun renderFrame(
        canvas: Canvas,
        timeSec: Float?,
    ) {
        when (bgMode) {
            BackgroundMode.SOLID -> canvas.drawColor(solidColor)
            BackgroundMode.GRADIENT -> {
                val gradBmp = preRenderedGradientBg
                if (gradBmp != null && !gradBmp.isRecycled) {
                    bitmapPaint.alpha = 255
                    canvas.drawBitmap(gradBmp, 0f, 0f, bitmapPaint)
                } else {
                    canvas.drawColor(Color.BLACK)
                }
            }
            BackgroundMode.PHOTO -> {
                if (elements.none { it.kind == ElementKind.BACKGROUND }) {
                    canvas.drawColor(Color.BLACK)
                }
            }
        }

        val totalCards = cardElementsOrder.size.coerceAtLeast(1)
        val cameraAnim = if (mode == PosterMode.PHOTO3D && bgBreathZoom && timeSec != null) {
            PosterLivePhotoSpec.computeCameraAnimState(
                timeSec = timeSec,
                totalDurationSec = animDurationSec,
                loopContinuous = loopContinuous,
                waveSpeed = waveSpeed,
            )
        } else {
            PosterCameraAnimState.IDENTITY
        }

        for (el in elements) {
            val (bw, bh) = baseSize(el, cw, ch)

            if (mode == PosterMode.PHOTO3D && el.kind == ElementKind.CARD && timeSec != null) {
                val cardOrderIdx = cardElementsOrder.indexOf(el.id).coerceAtLeast(0)
                val anim = PosterLivePhotoSpec.computeCardState(
                    el = el,
                    cardOrderIndex = cardOrderIdx,
                    timeSec = timeSec,
                    animMode = fotoLiveAnimMode,
                    totalDurationSec = animDurationSec,
                    loopContinuous = loopContinuous,
                    waveSpeed = waveSpeed,
                    flipSpeed = flipSpeed,
                    totalCardCount = totalCards,
                )
                if (!anim.visible) continue
                val cardBmp = preRenderedCards[el.refIndex] ?: continue

                // Motion blur 3 sub-sampel saat kartu melesat masuk (Flipped / Wave+Flip)
                if (anim.motionBlurStrength > 0.015f) {
                    for (step in 3 downTo 1) {
                        val frac = step / 3f
                        val trailAlpha = (0.16f * anim.motionBlurStrength * (1.12f - frac * 0.55f))
                            .coerceIn(0f, 0.24f)
                        drawTransformedCard(
                            canvas = canvas,
                            cardBmp = cardBmp,
                            bw = bw,
                            bh = bh,
                            cx = anim.cx - anim.motionBlurDxFrac * frac,
                            cy = anim.cy - anim.motionBlurDyFrac * frac,
                            scale = anim.scale,
                            flipX = el.flipX,
                            rotZ = anim.rotationZ,
                            rotX = anim.rotX,
                            rotY = anim.rotY - anim.motionBlurRotYDeg * frac,
                            alpha = trailAlpha,
                            sparkleStyle = el.sparkleStyle,
                            drawSparkle = false,
                            sparklePulse = 1f,
                            landingEdgeGlow = 0f,
                            shineProgress = -1f,
                        )
                    }
                }

                // Kartu utama
                drawTransformedCard(
                    canvas = canvas,
                    cardBmp = cardBmp,
                    bw = bw,
                    bh = bh,
                    cx = anim.cx,
                    cy = anim.cy,
                    scale = anim.scale,
                    flipX = el.flipX,
                    rotZ = anim.rotationZ,
                    rotX = anim.rotX,
                    rotY = anim.rotY,
                    alpha = 1f,
                    sparkleStyle = el.sparkleStyle,
                    drawSparkle = sparkle || anim.landingEdgeGlow > 0.01f,
                    sparklePulse = anim.sparklePulse,
                    landingEdgeGlow = anim.landingEdgeGlow,
                    shineProgress = if (posterShine) anim.shineProgress else -1f,
                )
            } else {
                when (el.kind) {
                    ElementKind.BACKGROUND -> {
                        val bgBmp = preparedBackgrounds.getOrNull(el.refIndex) ?: backgrounds.getOrNull(el.refIndex)
                        if (bgBmp != null && !bgBmp.isRecycled) {
                            val drawEl = if (!cameraAnim.isIdentity) {
                                PosterLivePhotoSpec.applyCameraToElement(el, cameraAnim, cw, ch)
                            } else el
                            drawElementBitmapCrop(canvas, bgBmp, drawEl, bw, bh)
                        }
                    }
                    ElementKind.CARD -> {
                        val cardBmp = preRenderedCards[el.refIndex]
                        if (cardBmp != null) {
                            drawTransformedCard(
                                canvas = canvas,
                                cardBmp = cardBmp,
                                bw = bw,
                                bh = bh,
                                cx = el.cx,
                                cy = el.cy,
                                scale = el.scale,
                                flipX = el.flipX,
                                rotZ = el.rotation,
                                rotX = el.rotX,
                                rotY = el.rotY,
                                alpha = 1f,
                                sparkleStyle = el.sparkleStyle,
                                drawSparkle = sparkle,
                                sparklePulse = 1f,
                                landingEdgeGlow = 0f,
                                shineProgress = -1f,
                            )
                        }
                    }
                    ElementKind.CUTOUT -> {
                        val cutBmp = preparedCutouts.getOrNull(el.refIndex) ?: cutouts.getOrNull(el.refIndex)
                        if (cutBmp != null && !cutBmp.isRecycled) {
                            val drawEl = if (!cameraAnim.isIdentity) {
                                PosterLivePhotoSpec.applyCameraToElement(el, cameraAnim, cw, ch)
                            } else el
                            if (drawEl.fill) {
                                drawElementBitmapCrop(canvas, cutBmp, drawEl, bw, bh)
                            } else {
                                drawElementBitmapFit(canvas, cutBmp, drawEl, bw, bh, fillBounds = true)
                            }
                        }
                    }
                    ElementKind.STICKER -> {
                        val idx = el.refIndex.coerceIn(0, STAR_STICKER_RES.lastIndex)
                        val stBmp = stickerBitmaps[idx]
                        if (stBmp != null && !stBmp.isRecycled) {
                            drawElementBitmapFit(canvas, stBmp, el, bw, bh, fillBounds = false)
                        }
                    }
                }
            }
        }

        if (mode == PosterMode.PHOTO3D) {
            drawWatermarkMode2(canvas)
        }
    }

    /** Merender poster statis beresolusi penuh (untuk Simpan/Bagikan Foto .PNG tanpa blur pratinjau). */
    fun renderStaticBitmap(): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        renderFrame(Canvas(out), timeSec = null)
        return out
    }

    private fun drawElementBitmapCrop(
        canvas: Canvas,
        bmp: Bitmap,
        el: PosterElement,
        bw: Float,
        bh: Float,
    ) {
        canvas.save()
        canvas.translate(el.cx * cw, el.cy * ch)
        canvas.rotate(el.rotation)
        canvas.scale(el.scale * (if (el.flipX) -1f else 1f), el.scale)

        tmpCropDstRectF.set(-bw / 2f, -bh / 2f, bw / 2f, bh / 2f)
        canvas.clipRect(tmpCropDstRectF)

        val bmpRatio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
        val boxRatio = bw / bh.coerceAtLeast(1f)
        val drawW: Float
        val drawH: Float
        if (bmpRatio > boxRatio) {
            drawH = bh
            drawW = bh * bmpRatio
        } else {
            drawW = bw
            drawH = bw / bmpRatio
        }
        tmpCropTargetRectF.set(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)
        bitmapPaint.alpha = 255
        canvas.drawBitmap(bmp, null, tmpCropTargetRectF, bitmapPaint)
        canvas.restore()
    }

    private fun drawElementBitmapFit(
        canvas: Canvas,
        bmp: Bitmap,
        el: PosterElement,
        bw: Float,
        bh: Float,
        fillBounds: Boolean,
    ) {
        canvas.save()
        canvas.translate(el.cx * cw, el.cy * ch)
        canvas.rotate(el.rotation)
        canvas.scale(el.scale * (if (el.flipX) -1f else 1f), el.scale)

        val target = if (fillBounds) {
            RectF(-bw / 2f, -bh / 2f, bw / 2f, bh / 2f)
        } else {
            val sc = min(bw / bmp.width.toFloat().coerceAtLeast(1f), bh / bmp.height.toFloat().coerceAtLeast(1f))
            val dw = bmp.width * sc
            val dh = bmp.height * sc
            RectF(-dw / 2f, -dh / 2f, dw / 2f, dh / 2f)
        }
        bitmapPaint.alpha = 255
        canvas.drawBitmap(bmp, null, target, bitmapPaint)
        canvas.restore()
    }

    private fun drawTransformedCard(
        canvas: Canvas,
        cardBmp: Bitmap,
        bw: Float,
        bh: Float,
        cx: Float,
        cy: Float,
        scale: Float,
        flipX: Boolean,
        rotZ: Float,
        rotX: Float,
        rotY: Float,
        alpha: Float,
        sparkleStyle: Int,
        drawSparkle: Boolean,
        sparklePulse: Float,
        landingEdgeGlow: Float,
        shineProgress: Float,
    ) {
        val px = cx * cw
        val py = cy * ch
        val cornerR = if (mode2CardTheme == Mode2CardTheme.GLASSMORPHISM) bw * 0.088f else bw * 0.095f
        val rect = tmpCardRectF.apply { set(-bw / 2f, -bh / 2f, bw / 2f, bh / 2f) }

        canvas.save()
        canvas.translate(px, py)

        // Transformasi perspektif 3D Camera (identik dengan Compose graphicsLayer rotX/rotY/rotZ)
        camera3D.save()
        camera3D.setLocation(0f, 0f, cameraZ)
        camera3D.rotateX(rotX)
        camera3D.rotateY(rotY)
        camera3D.getMatrix(matrix3D)
        camera3D.restore()
        matrix3D.postRotate(rotZ)
        matrix3D.preScale(scale * (if (flipX) -1f else 1f), scale)
        canvas.concat(matrix3D)

        val alphaInt = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()

        // 1. Bayangan lembut mengapung di belakang kartu (pre-rendered blurred bitmap)
        if (alpha > 0.6f) {
            val shBmp = preRenderedShadowBmp
            if (shBmp != null && !shBmp.isRecycled) {
                val padX = bw * 0.14f
                val padY = bw * 0.14f
                val offY = bw * 0.036f
                tmpShadowRectF.set(rect.left - padX, rect.top - padY + offY, rect.right + padX, rect.bottom + padY + offY)
                bitmapPaint.alpha = alphaInt
                canvas.drawBitmap(shBmp, null, tmpShadowRectF, bitmapPaint)
            }
        }

        // 2. Ketebalan bezel kaca/akrilik 3D pre-rendered mengikuti arah rotY
        val bezelShiftX = when {
            rotY > 2f -> -bw * (if (mode2CardTheme == Mode2CardTheme.GLASSMORPHISM) 0.012f else 0.018f)
            rotY < -2f -> bw * (if (mode2CardTheme == Mode2CardTheme.GLASSMORPHISM) 0.012f else 0.018f)
            else -> bw * (if (mode2CardTheme == Mode2CardTheme.GLASSMORPHISM) 0.008f else 0.012f)
        }
        val bezelShiftY = -bw * (if (mode2CardTheme == Mode2CardTheme.GLASSMORPHISM) 0.006f else 0.010f)
        tmpBezelRectF.set(rect.left + bezelShiftX, rect.top + bezelShiftY, rect.right + bezelShiftX, rect.bottom + bezelShiftY)
        val bezelBmp = preRenderedBezelBmp
        if (bezelBmp != null && !bezelBmp.isRecycled) {
            bitmapPaint.alpha = alphaInt
            canvas.drawBitmap(bezelBmp, null, tmpBezelRectF, bitmapPaint)
        }

        // 3. Badan kartu pre-rendered resolusi tajam
        bitmapPaint.alpha = alphaInt
        canvas.drawBitmap(cardBmp, null, rect, bitmapPaint)
        bitmapPaint.alpha = 255

        // 4. Sapuan shine diagonal aktif & kilau tepi pendaratan (strictly di-clip dalam kartu)
        if ((shineProgress in 0f..1f) || landingEdgeGlow > 0.001f) {
            canvas.save()
            tmpClipPath.rewind()
            tmpClipPath.addRoundRect(rect, cornerR, cornerR, Path.Direction.CW)
            canvas.clipPath(tmpClipPath)

            if (shineProgress in 0f..1f) {
                val env = sin(shineProgress * Math.PI).toFloat().coerceIn(0f, 1f) * alpha
                val sx = (-0.25f + 1.50f * shineProgress) * bw - bw / 2f
                val sy = (1.25f - 1.50f * shineProgress) * bh - bh / 2f
                val spanW = bw * 0.28f
                val spanH = bh * 0.28f
                additivePaint.alpha = 255
                additivePaint.style = Paint.Style.FILL
                additivePaint.shader = LinearGradient(
                    sx - spanW, sy + spanH,
                    sx + spanW, sy - spanH,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb((36 * env).roundToInt(), 230, 244, 255),
                        Color.argb((122 * env).roundToInt(), 255, 255, 255),
                        Color.argb((36 * env).roundToInt(), 230, 244, 255),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.30f, 0.50f, 0.70f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(rect, additivePaint)
            }

            if (landingEdgeGlow > 0.001f) {
                val g = landingEdgeGlow.coerceIn(0f, 1f) * alpha
                val rimInset = bw * 0.008f
                tmpRimRectF.set(rect.left + rimInset, rect.top + rimInset, rect.right - rimInset, rect.bottom - rimInset)
                additivePaint.alpha = 255
                additivePaint.style = Paint.Style.STROKE
                additivePaint.strokeWidth = bw * 0.016f
                additivePaint.shader = LinearGradient(
                    tmpRimRectF.left, tmpRimRectF.top, tmpRimRectF.right, tmpRimRectF.bottom,
                    intArrayOf(
                        Color.argb((184 * g).roundToInt(), 255, 255, 255),
                        Color.argb((74 * g).roundToInt(), 223, 244, 255),
                        Color.argb((174 * g).roundToInt(), 255, 255, 255),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(tmpRimRectF, cornerR * 0.94f, cornerR * 0.94f, additivePaint)
            }
            additivePaint.shader = null
            additivePaint.style = Paint.Style.FILL
            canvas.restore()
        }

        // 5. Kilau bintang optik berkedip (✦ StarFlare) khusus di tepi & sudut kartu kaca
        if (drawSparkle && alpha > 0.5f) {
            val flareSize = bw * 0.32f
            val flareBoost = (if (sparkle) (1.06f + 0.24f * landingEdgeGlow) else (0.85f * landingEdgeGlow)) * sparklePulse * alpha
            if (mode2CardTheme == Mode2CardTheme.GLASSMORPHISM) {
                when (sparkleStyle % 4) {
                    1 -> {
                        drawStarFlare(canvas, rect.left + bw * 0.055f, rect.top + bw * 0.24f, flareSize * 1.12f, 18f, flareBoost)
                        drawStarFlare(canvas, rect.left + bw * 0.06f, rect.top + bw * 0.055f, flareSize * 0.65f, -22f, flareBoost * 0.65f)
                    }
                    2 -> {
                        drawStarFlare(canvas, rect.right - bw * 0.14f, rect.bottom - bw * 0.04f, flareSize * 1.15f, -20f, flareBoost * 1.12f)
                        drawStarFlare(canvas, rect.left + bw * 0.07f, rect.top + bw * 0.06f, flareSize * 0.70f, 28f, flareBoost * 0.72f)
                    }
                    3 -> {
                        drawStarFlare(canvas, rect.left + bw * 0.06f, rect.top + bw * 0.05f, flareSize * 0.78f, 24f, flareBoost * 0.85f)
                    }
                    else -> {
                        drawStarFlare(canvas, rect.left + bw * 0.065f, rect.top + bw * 0.055f, flareSize * 0.82f, 20f, flareBoost * 0.88f)
                        drawStarFlare(canvas, rect.right - bw * 0.05f, rect.bottom - bw * 0.12f, flareSize * 0.68f, -25f, flareBoost * 0.70f)
                    }
                }
            } else {
                when (sparkleStyle % 3) {
                    1 -> drawStarFlare(canvas, rect.left + bw * 0.022f, rect.top + bw * 0.018f, flareSize * 0.90f, 38f, flareBoost)
                    2 -> {
                        drawStarFlare(canvas, rect.right - bw * 0.022f, rect.top + bw * 0.018f, flareSize * 0.90f, -38f, flareBoost)
                        drawStarFlare(canvas, rect.right - bw * 0.008f, rect.bottom - bw * 0.28f, flareSize * 0.78f, 90f, flareBoost * 0.82f)
                    }
                    else -> drawStarFlare(canvas, rect.right - bw * 0.022f, rect.top + bw * 0.018f, flareSize * 0.90f, -38f, flareBoost)
                }
            }
        }

        canvas.restore()
    }

    private fun drawStarFlare(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        rimAngleDeg: Float,
        intensity: Float,
    ) {
        val flareBmp = preRenderedStarFlareBmp ?: return
        if (flareBmp.isRecycled) return
        val k = intensity.coerceIn(0.25f, 1.35f)
        val half = size * 0.50f
        tmpStarRectF.set(cx - half, cy - half, cx + half, cy + half)
        canvas.save()
        canvas.rotate(rimAngleDeg * 0.55f, cx, cy)
        additivePaint.shader = null
        additivePaint.style = Paint.Style.FILL
        additivePaint.alpha = (k / 1.35f * 255f).roundToInt().coerceIn(32, 255)
        canvas.drawBitmap(flareBmp, flareSrcRect, tmpStarRectF, additivePaint)
        additivePaint.alpha = 255
        canvas.restore()
    }

    private fun createPreRenderedBezelBitmap(w: Int, h: Int, theme: Mode2CardTheme): Bitmap {
        val bw = w.toFloat()
        val bh = h.toFloat()
        val isGlass = theme == Mode2CardTheme.GLASSMORPHISM
        val cornerR = if (isGlass) bw * 0.088f else bw * 0.095f
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = if (isGlass) {
                LinearGradient(
                    0f, 0f, bw, bh,
                    intArrayOf(
                        Color.argb(62, 255, 255, 255),
                        Color.argb(36, 216, 238, 255),
                        Color.argb(56, 11, 16, 24),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
            } else {
                LinearGradient(
                    0f, 0f, bw, bh,
                    intArrayOf(
                        Color.argb(220, 196, 201, 210),
                        Color.argb(220, 107, 112, 121),
                        Color.argb(220, 52, 55, 61),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
        }
        c.drawRoundRect(RectF(0f, 0f, bw, bh), cornerR, cornerR, paint)
        return bmp
    }

    private fun createPreRenderedStarFlareBitmap(): Bitmap {
        val sz = 192
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sz * 0.5f
        val cy = sz * 0.5f
        val rMain = sz * 0.48f
        val rDiag = rMain * 0.44f
        val waist = rMain * 0.022f
        val waistGlow = rMain * 0.068f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        }

        // 1a. Outer bloom
        p.shader = RadialGradient(
            cx, cy, rMain * 0.96f,
            intArrayOf(
                Color.argb(135, 255, 255, 255),
                Color.argb(84, 234, 244, 255),
                Color.argb(36, 214, 234, 255),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.24f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, rMain * 0.96f, p)

        // 1b. Inner bloom
        p.shader = RadialGradient(
            cx, cy, rMain * 0.44f,
            intArrayOf(
                Color.argb(176, 255, 255, 255),
                Color.argb(92, 240, 248, 255),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.40f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, rMain * 0.44f, p)

        // 2. 4-point diffraction star rays
        val d = rDiag * 0.7071f
        val dWaist = waist * 0.65f
        val diagStar = Path().apply {
            moveTo(cx - d, cy - d)
            quadTo(cx, cy - dWaist, cx + d, cy - d)
            quadTo(cx + dWaist, cy, cx + d, cy + d)
            quadTo(cx, cy + dWaist, cx - d, cy + d)
            quadTo(cx - dWaist, cy, cx - d, cy - d)
            close()
        }
        p.shader = RadialGradient(
            cx, cy, rDiag,
            intArrayOf(
                Color.argb(174, 255, 255, 255),
                Color.argb(76, 230, 242, 255),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.35f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(diagStar, p)

        val glowStar = Path().apply {
            moveTo(cx, cy - rMain * 0.96f)
            quadTo(cx + waistGlow, cy - waistGlow, cx + rMain * 0.96f, cy)
            quadTo(cx + waistGlow, cy + waistGlow, cx, cy + rMain * 0.96f)
            quadTo(cx - waistGlow, cy + waistGlow, cx - rMain * 0.96f, cy)
            quadTo(cx - waistGlow, cy - waistGlow, cx, cy - rMain * 0.96f)
            close()
        }
        p.shader = RadialGradient(
            cx, cy, rMain * 0.96f,
            intArrayOf(
                Color.argb(144, 246, 250, 255),
                Color.argb(76, 234, 244, 255),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.30f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(glowStar, p)

        val mainStar = Path().apply {
            moveTo(cx, cy - rMain)
            quadTo(cx + waist, cy - waist, cx + rMain, cy)
            quadTo(cx + waist, cy + waist, cx, cy + rMain)
            quadTo(cx - waist, cy + waist, cx - rMain, cy)
            quadTo(cx - waist, cy - waist, cx, cy - rMain)
            close()
        }
        p.shader = RadialGradient(
            cx, cy, rMain,
            intArrayOf(
                Color.argb(255, 255, 255, 255),
                Color.argb(205, 255, 255, 255),
                Color.argb(92, 244, 250, 255),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.18f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(mainStar, p)

        p.shader = RadialGradient(
            cx, cy, rMain * 0.16f,
            intArrayOf(
                Color.argb(255, 255, 255, 255),
                Color.argb(180, 255, 255, 255),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, rMain * 0.16f, p)
        return bmp
    }

    /**
     * Pre-render 1 kartu Mode 2 pada resolusi penuh (tajam, anti-aliased, 1:1 dengan Compose).
     */
    private fun renderStaticCardBitmap(
        card: PosterCardData,
        w: Int,
        h: Int,
        theme: Mode2CardTheme,
        enableStaticShine: Boolean,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val isGlass = theme == Mode2CardTheme.GLASSMORPHISM
        val cornerR = if (isGlass) wf * 0.088f else wf * 0.095f
        val fullRect = RectF(0f, 0f, wf, hf)
        val accentColor = card.effectiveColor

        val clipPath = Path().apply { addRoundRect(fullRect, cornerR, cornerR, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clipPath)

        if (isGlass) {
            // 1. Dasar kaca buram transparan (latar foto/video tetap tampak menembus)
            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, hf,
                    intArrayOf(0x36FFFFFF, 0x30141A24, 0x4610151E),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(fullRect, basePaint)

            // Bias warna cover sangat tipis (14%)
            val blurred = card.blurredCover ?: card.cover
            if (blurred != null && !blurred.isRecycled) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 36 }
                drawBitmapCenterCrop(canvas, blurred, fullRect, p)
            }

            // Frost specular diagonal + top/bottom mist
            val frostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, wf, hf,
                    intArrayOf(
                        Color.argb(66, 255, 255, 255),
                        Color.argb(26, 234, 246, 255),
                        Color.argb(20, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                        Color.argb(40, 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.28f, 0.62f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(fullRect, frostPaint)

            val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, hf,
                    intArrayOf(
                        Color.argb(56, 255, 255, 255),
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                        Color.argb(36, 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.14f, 0.84f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(fullRect, mistPaint)
        } else {
            // Akrilik Klasik
            val customCol = card.color
            val acrylicBg = if (customCol != null) {
                Color.argb(224, Color.red(customCol), Color.green(customCol), Color.blue(customCol))
            } else {
                0xE0111216.toInt()
            }
            canvas.drawColor(acrylicBg)
        }

        // Kilau shine statis khusus di dalam permukaan kartu (bukan di gambar asli)
        if (enableStaticShine) {
            val baseIntensity = if (isGlass) 0.13f else 0.16f
            val beam = Path().apply {
                moveTo(0f, hf * 0.72f)
                lineTo(wf * 0.72f, 0f)
                lineTo(wf, 0f)
                lineTo(wf, hf * 0.16f)
                lineTo(wf * 0.24f, hf)
                lineTo(0f, hf)
                close()
            }
            val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, hf, wf, 0f,
                    intArrayOf(
                        Color.argb((baseIntensity * 1.15f * 255).roundToInt(), 255, 255, 255),
                        Color.argb((baseIntensity * 0.65f * 255).roundToInt(), 234, 246, 255),
                        Color.argb((baseIntensity * 0.95f * 255).roundToInt(), 255, 255, 255),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.45f, 0.85f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawPath(beam, beamPaint)
        }

        // Inner hairline rim
        val inset = wf * (if (isGlass) 0.014f else 0.016f)
        val innerRect = RectF(inset, inset, wf - inset, hf - inset)
        val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = wf * 0.0035f
            shader = LinearGradient(
                0f, 0f, wf, hf,
                intArrayOf(
                    Color.argb(if (isGlass) 142 else 90, 255, 255, 255),
                    Color.argb(if (isGlass) 25 else 0, 255, 255, 255),
                    Color.argb(if (isGlass) 112 else 64, 230, 244, 255),
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(innerRect, cornerR * 0.86f, cornerR * 0.86f, innerRimPaint)

        // Outer specular glass border
        val borderWidth = wf * (if (isGlass) 0.0085f else 0.011f)
        val borderRect = RectF(borderWidth / 2f, borderWidth / 2f, wf - borderWidth / 2f, hf - borderWidth / 2f)
        val outerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderWidth
            shader = LinearGradient(
                0f, 0f, wf, hf,
                intArrayOf(
                    Color.argb(if (isGlass) 224 else 250, 255, 255, 255),
                    Color.argb(if (isGlass) 56 else 128, 255, 255, 255),
                    Color.argb(if (isGlass) 199 else 245, 232, 246, 255),
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(borderRect, cornerR, cornerR, outerRimPaint)

        // Konten internal kartu (header, cover, judul/artis, progress bar, kontrol)
        val padH = wf * (if (isGlass) 0.072f else 0.058f)
        val padV = wf * (if (isGlass) 0.050f else 0.048f)
        val innerW = wf - padH * 2f

        var curY = padV

        // Header (khusus Glassmorphism: [Logo] Beatles + ··· di atas cover)
        if (isGlass) {
            val logoSz = wf * 0.064f
            val logoRect = RectF(padH, curY, padH + logoSz, curY + logoSz)
            val logoBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(51, 255, 255, 255) }
            val logoBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = wf * 0.003f
                color = Color.argb(140, 255, 255, 255)
            }
            canvas.drawRoundRect(logoRect, wf * 0.018f, wf * 0.018f, logoBg)
            canvas.drawRoundRect(logoRect, wf * 0.018f, wf * 0.018f, logoBorder)
            appLogoBitmap?.let { logo ->
                val pad = if (hasUserRasterIcon) 0f else logoSz * 0.14f
                canvas.drawBitmap(logo, null, RectF(logoRect.left + pad, logoRect.top + pad, logoRect.right - pad, logoRect.bottom - pad), bitmapPaint)
            }
            val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 255, 255, 255)
                textSize = wf * 0.042f
                typeface = com.nanzbeatles.nanas.font.CustomFontManager.resolveExporterTypeface(weight = 700)
                setShadowLayer(3f, 0f, 1.5f, Color.argb(90, 0, 0, 0))
            }
            val fm = brandPaint.fontMetrics
            val textBaseline = logoRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText("VIBELYS", logoRect.right + wf * 0.020f, textBaseline, brandPaint)

            // Tiga titik kanan atas
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(198, 255, 255, 255) }
            val dotR = wf * 0.0075f
            val dotsRight = wf - padH
            val dotCy = logoRect.centerY()
            canvas.drawCircle(dotsRight - dotR * 6f, dotCy, dotR, dotPaint)
            canvas.drawCircle(dotsRight - dotR * 3.2f, dotCy, dotR, dotPaint)
            canvas.drawCircle(dotsRight - dotR * 0.4f, dotCy, dotR, dotPaint)

            curY = logoRect.bottom + wf * 0.032f
        }

        // Hitung tinggi area kontrol bawah agar cover mendapat ruang proporsional (1:1 kotak/nyaris kotak)
        val bottomAreaH = if (isGlass) wf * 0.46f else wf * 0.56f
        val coverH = (hf - curY - padV - bottomAreaH).coerceAtLeast(innerW * 0.65f)
        val coverRect = RectF(padH, curY, padH + innerW, curY + coverH)
        val coverR = wf * (if (isGlass) 0.058f else 0.055f)

        // Bayangan lembut cover
        val covShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(40, 255, 255, 255)
            setShadowLayer(wf * 0.028f, 0f, wf * 0.012f, Color.argb(115, 0, 0, 0))
        }
        canvas.drawRoundRect(coverRect, coverR, coverR, covShadow)

        // Isi gambar cover album resolusi penuh
        canvas.save()
        val covClip = Path().apply { addRoundRect(coverRect, coverR, coverR, Path.Direction.CW) }
        canvas.clipPath(covClip)
        val coverBmp = card.cover
        if (coverBmp != null && !coverBmp.isRecycled) {
            drawBitmapCenterCrop(canvas, coverBmp, coverRect, bitmapPaint)
        } else {
            canvas.drawColor(Color.argb(46, 255, 255, 255))
        }
        canvas.restore()

        val covBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = wf * (if (isGlass) 0.004f else 0.008f)
            color = Color.argb(if (isGlass) 108 else 240, 255, 255, 255)
        }
        canvas.drawRoundRect(coverRect, coverR, coverR, covBorder)

        curY = coverRect.bottom + wf * (if (isGlass) 0.042f else 0.036f)

        // Judul & Artis + Ikon Hati
        val heartSize = wf * 0.064f
        val textMaxW = (innerW - heartSize - wf * 0.025f).coerceAtLeast(wf * 0.4f)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = wf * (if (isGlass) 0.068f else 0.065f)
            typeface = com.nanzbeatles.nanas.font.CustomFontManager.resolveExporterTypeface(weight = 700)
            setShadowLayer(5f, 0f, 2f, Color.argb(128, 0, 0, 0))
        }
        val titleText = TextUtils.ellipsize(card.song.title, titlePaint, textMaxW, TextUtils.TruncateAt.END).toString()
        val titleBaseline = curY - titlePaint.fontMetrics.ascent
        canvas.drawText(titleText, padH, titleBaseline, titlePaint)

        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(208, 255, 255, 255)
            textSize = wf * 0.044f
            typeface = com.nanzbeatles.nanas.font.CustomFontManager.resolveExporterTypeface(weight = 400)
            setShadowLayer(4f, 0f, 1.5f, Color.argb(102, 0, 0, 0))
        }
        val artistText = TextUtils.ellipsize(card.song.artist, artistPaint, textMaxW, TextUtils.TruncateAt.END).toString()
        val artistTop = titleBaseline + titlePaint.fontMetrics.descent + wf * 0.006f
        val artistBaseline = artistTop - artistPaint.fontMetrics.ascent
        canvas.drawText(artistText, padH, artistBaseline, artistPaint)

        // Outline Heart icon di kanan baris judul
        drawHeartOutline(
            canvas = canvas,
            cx = wf - padH - heartSize * 0.48f,
            cy = (curY + artistBaseline) * 0.5f,
            size = heartSize,
            color = Color.argb(230, 255, 255, 255),
        )

        curY = artistBaseline + artistPaint.fontMetrics.descent + wf * 0.036f

        // Progress bar + durasi
        val total = card.song.durationSec.coerceAtLeast(1)
        val elapsed = (total * card.progress).roundToInt().coerceIn(0, total)
        val remaining = (total - elapsed).coerceAtLeast(0)
        val barStroke = wf * 0.0072f
        val barTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(78, 255, 255, 255)
            strokeWidth = barStroke
            strokeCap = Paint.Cap.ROUND
        }
        val barActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(245, 255, 255, 255)
            strokeWidth = barStroke
            strokeCap = Paint.Cap.ROUND
        }
        val progressX = padH + innerW * card.progress.coerceIn(0f, 1f)
        canvas.drawLine(padH, curY, padH + innerW, curY, barTrackPaint)
        canvas.drawLine(padH, curY, progressX, curY, barActivePaint)
        val knobHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(88, 255, 255, 255) }
        val knobCore = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawCircle(progressX, curY, wf * 0.015f, knobHalo)
        canvas.drawCircle(progressX, curY, wf * 0.010f, knobCore)

        val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(188, 255, 255, 255)
            textSize = wf * 0.033f
        }
        val timeBaseline = curY + wf * 0.020f - timePaint.fontMetrics.ascent
        val elapsedStr = "%d:%02d".format(elapsed / 60, elapsed % 60)
        val rightStr = if (isGlass) "-%d:%02d".format(remaining / 60, remaining % 60) else "%d:%02d".format(total / 60, total % 60)
        canvas.drawText(elapsedStr, padH, timeBaseline, timePaint)
        val rightW = timePaint.measureText(rightStr)
        canvas.drawText(rightStr, padH + innerW - rightW, timeBaseline, timePaint)

        // Kontrol pemutar: <<   ||   >>
        val ctrlY = timeBaseline + timePaint.fontMetrics.descent + wf * 0.056f
        val ctrlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(242, 255, 255, 255)
            style = Paint.Style.FILL
        }
        val triW = wf * 0.092f
        val triH = wf * 0.056f
        val pauseW = wf * 0.056f
        val pauseH = wf * 0.072f
        val leftCtrlX = padH + innerW * 0.22f
        val midCtrlX = wf * 0.5f
        val rightCtrlX = padH + innerW * 0.78f

        drawDoubleTriangles(canvas, leftCtrlX - triW / 2f, ctrlY - triH / 2f, triW, triH, isForward = false, paint = ctrlPaint)
        drawPauseBars(canvas, midCtrlX - pauseW / 2f, ctrlY - pauseH / 2f, pauseW, pauseH, paint = ctrlPaint)
        drawDoubleTriangles(canvas, rightCtrlX - triW / 2f, ctrlY - triH / 2f, triW, triH, isForward = true, paint = ctrlPaint)

        // Garis bawah lembut aksen volume
        val volY = hf - padV * 0.85f
        val volPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = wf * 0.0045f
            strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(
                padH, volY, padH + innerW, volY,
                intArrayOf(
                    Color.argb(36, 255, 255, 255),
                    Color.argb(96, 255, 255, 255),
                    Color.argb(36, 255, 255, 255),
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawLine(padH + wf * 0.045f, volY, padH + innerW - wf * 0.045f, volY, volPaint)

        canvas.restore()
        return bmp
    }

    private fun drawBitmapCenterCrop(canvas: Canvas, bmp: Bitmap, dst: RectF, paint: Paint) {
        val bw = bmp.width.toFloat().coerceAtLeast(1f)
        val bh = bmp.height.toFloat().coerceAtLeast(1f)
        val bmpRatio = bw / bh
        val dstRatio = dst.width() / dst.height().coerceAtLeast(1f)
        val srcRect = if (bmpRatio > dstRatio) {
            val cropW = (bh * dstRatio).roundToInt().coerceIn(1, bmp.width)
            val left = (bmp.width - cropW) / 2
            Rect(left, 0, left + cropW, bmp.height)
        } else {
            val cropH = (bw / dstRatio).roundToInt().coerceIn(1, bmp.height)
            val top = (bmp.height - cropH) / 2
            Rect(0, top, bmp.width, top + cropH)
        }
        canvas.drawBitmap(bmp, srcRect, dst, paint)
    }

    private fun drawHeartOutline(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val s = size * 0.44f
        val p = Path().apply {
            moveTo(cx, cy + s * 0.82f)
            cubicTo(cx - s * 1.25f, cy + s * 0.12f, cx - s * 1.15f, cy - s * 0.88f, cx, cy - s * 0.30f)
            cubicTo(cx + s * 1.15f, cy - s * 0.88f, cx + s * 1.25f, cy + s * 0.12f, cx, cy + s * 0.82f)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = size * 0.095f
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawPath(p, paint)
    }

    private fun drawPauseBars(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, paint: Paint) {
        val barW = w * 0.34f
        val barH = h * 0.92f
        val topY = top + (h - barH) / 2f
        val r = barW * 0.32f
        canvas.drawRoundRect(RectF(left + w * 0.06f, topY, left + w * 0.06f + barW, topY + barH), r, r, paint)
        canvas.drawRoundRect(RectF(left + w - w * 0.06f - barW, topY, left + w - w * 0.06f, topY + barH), r, r, paint)
    }

    private fun drawDoubleTriangles(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, isForward: Boolean, paint: Paint) {
        val midY = top + h * 0.5f
        val topY = top + h * 0.08f
        val botY = top + h * 0.92f
        val strokePaint = Paint(paint).apply {
            style = Paint.Style.STROKE
            strokeWidth = h * 0.12f
            strokeJoin = Paint.Join.ROUND
        }
        fun tri(xTip: Float, xBase: Float) {
            val path = Path().apply {
                moveTo(left + xTip, midY)
                lineTo(left + xBase, topY)
                lineTo(left + xBase, botY)
                close()
            }
            canvas.drawPath(path, paint)
            canvas.drawPath(path, strokePaint)
        }
        if (isForward) {
            tri(w * 0.50f, w * 0.08f)
            tri(w * 0.92f, w * 0.50f)
        } else {
            tri(w * 0.08f, w * 0.50f)
            tri(w * 0.50f, w * 0.92f)
        }
    }

    private fun createSoftCardShadowBitmap(): Bitmap {
        val sw = 128
        val sh = 186
        val bmp = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val pad = 16f
        val r = 10f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(128, 0, 0, 0)
            maskFilter = android.graphics.BlurMaskFilter(11f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        c.drawRoundRect(RectF(pad, pad, sw - pad, sh - pad), r, r, p)
        return bmp
    }

    private fun createMode2WatermarkBitmap(): Bitmap? {
        return runCatching {
            val badgeSz = cw * 0.056f
            val padBottom = ch * 0.025f
            val gap = badgeSz * 0.28f
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = cw * 0.048f
                typeface = com.nanzbeatles.nanas.font.CustomFontManager.resolveExporterTypeface(weight = 700)
                setShadowLayer(8f, 0f, 3f, Color.argb(166, 0, 0, 0))
            }
            val textW = textPaint.measureText("VIBELYS")
            val totalW = badgeSz + gap + textW
            val pad = (cw * 0.024f).coerceAtLeast(16f)
            val bmpW = (totalW + pad * 2f).roundToInt().coerceAtLeast(32)
            val bmpH = (badgeSz + pad * 2f).roundToInt().coerceAtLeast(32)
            watermarkDrawLeft = (cw - totalW) / 2f - pad
            watermarkDrawTop = ch - padBottom - badgeSz - pad

            val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val badgeRect = RectF(pad, pad, pad + badgeSz, pad + badgeSz)
            val badgeR = cw * 0.015f

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    badgeRect.left, badgeRect.top, badgeRect.left, badgeRect.bottom,
                    0xFF0E2233.toInt(), 0xFF061018.toInt(),
                    Shader.TileMode.CLAMP,
                )
                setShadowLayer(cw * 0.012f, 0f, cw * 0.004f, Color.argb(135, 0, 0, 0))
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = cw * 0.0022f
                color = Color.argb(56, 255, 255, 255)
            }
            canvas.drawRoundRect(badgeRect, badgeR, badgeR, bgPaint)
            canvas.drawRoundRect(badgeRect, badgeR, badgeR, borderPaint)

            appLogoBitmap?.let { logo ->
                val lp = if (hasUserRasterIcon) 0f else badgeSz * 0.14f
                canvas.drawBitmap(logo, null, RectF(badgeRect.left + lp, badgeRect.top + lp, badgeRect.right - lp, badgeRect.bottom - lp), bitmapPaint)
            }

            val fm = textPaint.fontMetrics
            val baseline = badgeRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText("VIBELYS", badgeRect.right + gap, baseline, textPaint)
            bmp
        }.getOrNull()
    }

    private fun drawWatermarkMode2(canvas: Canvas) {
        val wm = preRenderedWatermarkBmp
        if (wm != null && !wm.isRecycled) {
            bitmapPaint.alpha = 255
            canvas.drawBitmap(wm, watermarkDrawLeft, watermarkDrawTop, bitmapPaint)
        }
    }

    fun release() {
        preRenderedCards.values.forEach { bmp ->
            if (!bmp.isRecycled) try { bmp.recycle() } catch (_: Exception) {}
        }
        preRenderedCards.clear()
        ownedBitmaps.forEach { bmp ->
            if (!bmp.isRecycled) try { bmp.recycle() } catch (_: Exception) {}
        }
        ownedBitmaps.clear()
        preparedBackgrounds.clear()
        preparedCutouts.clear()
        preRenderedShadowBmp?.let { if (!it.isRecycled) try { it.recycle() } catch (_: Exception) {} }
        preRenderedShadowBmp = null
        preRenderedBezelBmp?.let { if (!it.isRecycled) try { it.recycle() } catch (_: Exception) {} }
        preRenderedBezelBmp = null
        preRenderedStarFlareBmp?.let { if (!it.isRecycled) try { it.recycle() } catch (_: Exception) {} }
        preRenderedStarFlareBmp = null
        preRenderedGradientBg?.let { if (!it.isRecycled) try { it.recycle() } catch (_: Exception) {} }
        preRenderedGradientBg = null
        preRenderedWatermarkBmp?.let { if (!it.isRecycled) try { it.recycle() } catch (_: Exception) {} }
        preRenderedWatermarkBmp = null
        stickerBitmaps.values.forEach { bmp ->
            if (bmp != null && !bmp.isRecycled) try { bmp.recycle() } catch (_: Exception) {}
        }
        stickerBitmaps.clear()
        appLogoBitmap?.let {
            if (!it.isRecycled) try { it.recycle() } catch (_: Exception) {}
        }
    }
}
