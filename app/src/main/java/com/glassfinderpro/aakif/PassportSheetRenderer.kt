package com.glassfinderpro.aakif

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class AutoAlignFaceResult(
    val transform: PassportCropTransform,
    val faceFound: Boolean,
    val statusMessage: String
)

data class PrintSheetConfig(
    val paperPreset: PrintPaperPreset = PrintPaperPreset.PAPER_4X6,
    val customCols: Int = 3,
    val customRows: Int = 4,
    val marginMm: Float = 3.0f,
    val gapMm: Float = 2.0f,
    val drawCutGuides: Boolean = true,
    val backgroundArgb: Int = Color.WHITE
)

data class PrintSheetRenderResult(
    val bitmap: Bitmap,
    val placedCount: Int,
    val requestedCount: Int,
    val capacityNote: String
)

/**
 * Pure offline Passport Photo & Print Sheet Renderer:
 * - ML Kit Face Detection (`16.1.7`) auto-align (straightens roll angle + frames head/shoulders inside oval)
 * - ML Kit Selfie Segmentation (`16.0.0-beta6`) background swap with edge softness
 * - Formal Suit & Collar vector overlay (`Canvas`/`Path`)
 * - Retouching (brightness/contrast/warmth/sharpness + B&W signature mode)
 * - Name + Date bottom strip + cut border
 * - Single-photo JFIF/PNG DPI + Target KB binary-search compressor
 * - Multi-customer 300 DPI Print Sheet (`4×6`, `5×7`, `A4`, `Custom Grid`) + `PdfDocument` + `PrintManager`
 */
object PassportSheetRenderer {

    /**
     * Detects primary face using bundled ML Kit Face Detection (`16.1.7`) and computes zoom/pan/roll
     * transform to center face horizontally and place eyes ~42% from top inside the target frame.
     */
    suspend fun autoAlignFace(
        bitmap: Bitmap,
        targetAspectRatio: Float
    ): AutoAlignFaceResult = withContext(Dispatchers.Default) {
        var detector: com.google.mlkit.vision.face.FaceDetector? = null
        try {
            val options = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .build()
            val client = FaceDetection.getClient(options)
            detector = client
            val inputImage = InputImage.fromBitmap(bitmap, 0)

            val faces = suspendCancellableCoroutine { cont ->
                client.process(inputImage)
                    .addOnSuccessListener { result -> if (cont.isActive) cont.resume(result) }
                    .addOnFailureListener { err -> if (cont.isActive) cont.resumeWithException(err) }
                    .addOnCanceledListener { cont.cancel() }
            }

            if (faces.isEmpty()) {
                return@withContext AutoAlignFaceResult(
                    transform = PassportCropTransform(zoom = 1.0f),
                    faceFound = false,
                    statusMessage = "No face detected; adjust manually with pinch & drag"
                )
            }

            // Pick largest detected face
            val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }!!
            val box = face.boundingBox
            val w = bitmap.width.toFloat().coerceAtLeast(1f)
            val h = bitmap.height.toFloat().coerceAtLeast(1f)

            // Straighten slight head tilt (clamp to +/- 20 deg)
            val rollDeg = (-face.headEulerAngleZ).coerceIn(-20f, 20f)
            val boxWFrac = (box.width() / w).coerceIn(0.08f, 0.95f)
            val boxHFrac = (box.height() / h).coerceIn(0.08f, 0.95f)

            // Passport/ID rule: face box height ~ 46%..56% of final photo height (crown-to-chin ~70%)
            val desiredFaceHeightFrac = 0.50f
            val baseCoverScale = max(1f, (w / h) / targetAspectRatio.coerceIn(0.3f, 3f))
            val currentBoxFracInFit = boxHFrac * baseCoverScale
            val targetZoom = (desiredFaceHeightFrac / currentBoxFracInFit).coerceIn(0.85f, 3.2f)

            val faceCenterX = box.exactCenterX() / w
            // Chin-to-crown center sits slightly higher than face bbox center when forehead/hair included
            val faceCenterY = (box.exactCenterY() - box.height() * 0.06f) / h

            val panX = (0.5f - faceCenterX).coerceIn(-0.45f, 0.45f)
            // Keep eyes at ~41% height from top (slightly above vertical center 0.45)
            val panY = (0.44f - faceCenterY).coerceIn(-0.45f, 0.45f)

            AutoAlignFaceResult(
                transform = PassportCropTransform(
                    zoom = targetZoom,
                    panXNorm = panX,
                    panYNorm = panY,
                    rotationDeg = rollDeg
                ),
                faceFound = true,
                statusMessage = "Auto-aligned face & straightened tilt"
            )
        } catch (_: Throwable) {
            AutoAlignFaceResult(
                transform = PassportCropTransform(zoom = 1.0f),
                faceFound = false,
                statusMessage = "Adjust crop manually with pinch & drag"
            )
        } finally {
            try {
                detector?.close()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Generates a person alpha mask using BlurBackgroundEngine's bundled ML Kit Selfie Segmentation.
     */
    suspend fun generatePersonCutoutMask(
        context: Context,
        sourceBitmap: Bitmap,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (BlurSegmentProgress) -> Unit = {}
    ): PortraitMaskBuffer {
        return BlurBackgroundEngine.generateSubjectMask(
            context = context,
            sourceBitmap = sourceBitmap,
            subjectMode = BlurSubjectMode.PERSON,
            cancelFlag = cancelFlag,
            onProgress = onProgress
        )
    }

    /**
     * Fast interactive preview builder for `PassportPhotoStudioScreen`:
     * Applies ONLY background cutout/fill + retouch adjustments on the small (<=700px) preview bitmap.
     * Crop/zoom/tilt and suit drag/scale are rendered strictly on GPU via `Modifier.graphicsLayer`.
     */
    suspend fun renderPreviewSourceWithBgAndRetouch(
        previewSource: Bitmap,
        maskBuffer: PortraitMaskBuffer?,
        bgSwatch: PassportBgSwatch,
        customBgArgb: Int,
        bgEdgeSoftness: Float,
        brightness: Float,
        contrast: Float,
        warmth: Float,
        sharpness: Float,
        bwSignatureInk: Boolean
    ): Bitmap = withContext(Dispatchers.Default) {
        val matchingMask = maskBuffer?.takeIf {
            it.width == previewSource.width && it.height == previewSource.height
        }
        val baseBmp = if (bgSwatch != PassportBgSwatch.ORIGINAL && matchingMask != null && !bwSignatureInk) {
            val targetBgColor = when (bgSwatch) {
                PassportBgSwatch.CUSTOM -> customBgArgb or (0xFF shl 24)
                else -> (bgSwatch.argb ?: Color.WHITE) or (0xFF shl 24)
            }
            val blurCfg = BlurBackgroundConfig(
                subjectMode = BlurSubjectMode.PERSON,
                edgeDetail = ((1f - bgEdgeSoftness.coerceIn(0f, 1f)) * 75f + 18f).roundToInt().coerceIn(10, 95),
                backgroundMode = BlurBackgroundMode.COLOUR,
                backgroundColorArgb = targetBgColor,
                shadowMode = BlurShadowMode.NONE
            )
            val srcPx = IntArray(previewSource.width * previewSource.height)
            previewSource.getPixels(srcPx, 0, previewSource.width, 0, 0, previewSource.width, previewSource.height)
            BlurBackgroundEngine.renderComposite(
                sourceBitmap = previewSource,
                sourcePixels = srcPx,
                maskBuffer = matchingMask,
                config = blurCfg
            )
        } else {
            previewSource.copy(Bitmap.Config.ARGB_8888, true)
        }

        val needsRetouch = bwSignatureInk ||
            abs(brightness) > 0.01f ||
            abs(contrast - 1f) > 0.01f ||
            abs(warmth) > 0.01f ||
            sharpness > 0.02f

        if (needsRetouch) {
            val w = baseBmp.width
            val h = baseBmp.height
            val px = IntArray(w * h)
            baseBmp.getPixels(px, 0, w, 0, 0, w, h)
            PhotoProcessingUtils.applyRetouchInPlace(
                pixels = px,
                w = w,
                h = h,
                brightness = brightness,
                contrast = contrast,
                warmth = warmth,
                sharpness = sharpness,
                bwSignatureMode = bwSignatureInk
            )
            baseBmp.setPixels(px, 0, w, 0, 0, w, h)
        }
        baseBmp
    }

    /**
     * Estimates maximum photos that fit cleanly on the selected paper size at 300 DPI.
     */
    fun estimateSheetCapacity(
        sheetConfig: PrintSheetConfig,
        photoWidthMm: Float,
        photoHeightMm: Float
    ): Int {
        if (sheetConfig.paperPreset == PrintPaperPreset.CUSTOM_GRID) {
            return sheetConfig.customCols.coerceIn(1, 10) * sheetConfig.customRows.coerceIn(1, 12)
        }
        val dpi = sheetConfig.paperPreset.dpi
        val sheetW = sheetConfig.paperPreset.widthPx
        val sheetH = sheetConfig.paperPreset.heightPx
        val marginPx = ((sheetConfig.marginMm / 25.4f) * dpi).roundToInt().coerceAtLeast(12)
        val gapPx = ((sheetConfig.gapMm.coerceIn(0f, 10f) / 25.4f) * dpi).roundToInt().coerceAtLeast(0)
        val usableW = max(100, sheetW - marginPx * 2)
        val usableH = max(100, sheetH - marginPx * 2)
        val pw = ((photoWidthMm.coerceAtLeast(5f) / 25.4f) * dpi).roundToInt().coerceIn(48, usableW)
        val ph = ((photoHeightMm.coerceAtLeast(5f) / 25.4f) * dpi).roundToInt().coerceIn(48, usableH)
        val normalCap = ((usableW + gapPx) / (pw + gapPx)) * ((usableH + gapPx) / (ph + gapPx))
        val rotCap = if (ph <= usableW && pw <= usableH) {
            ((usableW + gapPx) / (ph + gapPx)) * ((usableH + gapPx) / (pw + gapPx))
        } else {
            0
        }
        return max(normalCap, rotCap).coerceAtLeast(1)
    }

    /**
     * Renders the complete single passport/ID/signature photo at exact target pixel dimensions.
     */
    suspend fun renderSinglePassportPhoto(
        sourceBitmap: Bitmap,
        maskBuffer: PortraitMaskBuffer?,
        config: PassportEditConfig
    ): Bitmap = withContext(Dispatchers.Default) {
        val (outW, outH) = config.targetPixelSize()

        // 1. Prepare foreground/composited source if BG swap is active
        val compositedSource = if (config.bgSwatch != PassportBgSwatch.ORIGINAL && maskBuffer != null && !config.bwSignatureInk) {
            val targetBgColor = when (config.bgSwatch) {
                PassportBgSwatch.CUSTOM -> config.customBgArgb
                else -> config.bgSwatch.argb ?: Color.WHITE
            }
            val blurCfg = BlurBackgroundConfig(
                subjectMode = BlurSubjectMode.PERSON,
                edgeDetail = ((1f - config.bgEdgeSoftness.coerceIn(0f, 1f)) * 75f + 18f).roundToInt().coerceIn(10, 95),
                backgroundMode = BlurBackgroundMode.COLOUR,
                backgroundColorArgb = targetBgColor,
                shadowMode = BlurShadowMode.NONE
            )
            val srcPx = IntArray(sourceBitmap.width * sourceBitmap.height)
            sourceBitmap.getPixels(srcPx, 0, sourceBitmap.width, 0, 0, sourceBitmap.width, sourceBitmap.height)
            BlurBackgroundEngine.renderComposite(
                sourceBitmap = sourceBitmap,
                sourcePixels = srcPx,
                maskBuffer = maskBuffer,
                config = blurCfg
            )
        } else {
            sourceBitmap
        }

        // 2. Render aligned/zoomed/rotated crop into exact target (outW x outH)
        val outBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        val bgFillColor = when {
            config.bwSignatureInk -> Color.WHITE
            config.bgSwatch == PassportBgSwatch.ORIGINAL -> Color.WHITE
            config.bgSwatch == PassportBgSwatch.CUSTOM -> config.customBgArgb or (0xFF shl 24)
            else -> (config.bgSwatch.argb ?: Color.WHITE) or (0xFF shl 24)
        }
        canvas.drawColor(bgFillColor)

        val stripHeightPx = if (config.includeNameDateStrip &&
            (config.personNameText.isNotBlank() || config.photoDateText.isNotBlank()) &&
            !config.bwSignatureInk
        ) {
            max(28, (outH * 0.135f).roundToInt())
        } else {
            0
        }

        val photoAreaH = max(16, outH - stripHeightPx).toFloat()
        val photoAreaW = outW.toFloat()

        val srcW = compositedSource.width.toFloat().coerceAtLeast(1f)
        val srcH = compositedSource.height.toFloat().coerceAtLeast(1f)
        val coverScale = if (config.bwSignatureInk) {
            min(photoAreaW / srcW, photoAreaH / srcH)
        } else {
            max(photoAreaW / srcW, photoAreaH / srcH)
        }
        val effectiveScale = coverScale * config.cropTransform.zoom.coerceIn(0.4f, 4.0f)

        val matrix = Matrix().apply {
            postTranslate(-srcW * 0.5f, -srcH * 0.5f)
            postRotate(config.cropTransform.rotationDeg)
            postScale(effectiveScale, effectiveScale)
            postTranslate(
                photoAreaW * 0.5f + config.cropTransform.panXNorm * photoAreaW,
                photoAreaH * 0.5f + config.cropTransform.panYNorm * photoAreaH
            )
        }

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.save()
        canvas.clipRect(0f, 0f, photoAreaW, photoAreaH)
        canvas.drawBitmap(compositedSource, matrix, imgPaint)
        canvas.restore()

        if (compositedSource !== sourceBitmap && !compositedSource.isRecycled) {
            compositedSource.recycle()
        }

        // 3. Apply retouch adjustments (Brightness, Contrast, Warmth, Sharpness, B&W Signature mode)
        val needsRetouch = config.bwSignatureInk ||
            abs(config.brightness) > 0.01f ||
            abs(config.contrast - 1f) > 0.01f ||
            abs(config.warmth) > 0.01f ||
            config.sharpness > 0.02f

        if (needsRetouch) {
            val px = IntArray(outW * outH)
            outBmp.getPixels(px, 0, outW, 0, 0, outW, outH)
            PhotoProcessingUtils.applyRetouchInPlace(
                pixels = px,
                w = outW,
                h = outH,
                brightness = config.brightness,
                contrast = config.contrast,
                warmth = config.warmth,
                sharpness = config.sharpness,
                bwSignatureMode = config.bwSignatureInk
            )
            outBmp.setPixels(px, 0, outW, 0, 0, outW, outH)
        }

        // 4. Formal Suit / Collar vector overlay (Canvas + Path)
        if (config.suitStyle != FormalSuitStyle.NONE && !config.bwSignatureInk) {
            drawFormalSuitOverlay(
                canvas = canvas,
                areaW = photoAreaW,
                areaH = photoAreaH,
                style = config.suitStyle,
                offsetXNorm = config.suitOffsetXNorm,
                offsetYNorm = config.suitOffsetYNorm,
                suitScale = config.suitScale
            )
        }

        // 5. Name + Date strip at bottom (Indian Govt exam & PSC format)
        if (stripHeightPx > 0) {
            drawNameAndDateStrip(
                canvas = canvas,
                w = outW,
                h = outH,
                stripH = stripHeightPx,
                name = config.personNameText.trim(),
                dateText = config.photoDateText.trim()
            )
        }

        // 6. Optional thin cut border
        if (config.drawCutBorder) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = 0xFF9CA3AF.toInt()
                strokeWidth = max(1f, min(outW, outH) * 0.0045f)
            }
            val half = borderPaint.strokeWidth * 0.5f
            canvas.drawRect(half, half, outW - half, outH - half, borderPaint)
        }

        outBmp
    }

    /**
     * Draws clean studio-grade formal coat, shirt collar, and optional tie over shoulders using vector Paths.
     */
    fun drawFormalSuitOverlay(
        canvas: Canvas,
        areaW: Float,
        areaH: Float,
        style: FormalSuitStyle,
        offsetXNorm: Float,
        offsetYNorm: Float,
        suitScale: Float
    ) {
        if (style == FormalSuitStyle.NONE) return

        val jacketColor: Int
        val lapelColor: Int
        val tieColor: Int?
        val isWomens: Boolean

        when (style) {
            FormalSuitStyle.NONE -> return
            FormalSuitStyle.DARK_BLAZER_TIE -> {
                jacketColor = 0xFF18181B.toInt()
                lapelColor = 0xFF27272A.toInt()
                tieColor = 0xFF991B1B.toInt()
                isWomens = false
            }
            FormalSuitStyle.NAVY_SUIT_SHIRT -> {
                jacketColor = 0xFF1E3A5F.toInt()
                lapelColor = 0xFF274C77.toInt()
                tieColor = 0xFF0F172A.toInt()
                isWomens = false
            }
            FormalSuitStyle.WHITE_COLLAR -> {
                jacketColor = 0xFF1F2937.toInt()
                lapelColor = 0xFF374151.toInt()
                tieColor = null
                isWomens = false
            }
            FormalSuitStyle.WOMENS_FORMAL -> {
                jacketColor = 0xFF1E293B.toInt()
                lapelColor = 0xFF334155.toInt()
                tieColor = null
                isWomens = true
            }
        }

        val cx = areaW * (0.5f + offsetXNorm.coerceIn(-0.35f, 0.35f))
        val topNeckY = areaH * (0.68f + (offsetYNorm - 0.24f).coerceIn(-0.25f, 0.22f))
        val sc = suitScale.coerceIn(0.6f, 1.5f)
        val halfSpan = areaW * 0.56f * sc
        val neckHalfW = areaW * (if (isWomens) 0.16f else 0.15f) * sc
        val bottomY = areaH + areaH * 0.15f
        val vBottomY = topNeckY + areaH * (if (isWomens) 0.22f else 0.24f) * sc

        // White inner shirt V-panel
        val shirtPath = Path().apply {
            moveTo(cx - neckHalfW * 1.15f, topNeckY)
            lineTo(cx + neckHalfW * 1.15f, topNeckY)
            lineTo(cx, vBottomY + areaH * 0.08f)
            close()
        }
        canvas.drawPath(
            shirtPath,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; this.style = Paint.Style.FILL }
        )

        // Left & right folded shirt collars
        val collarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF3F4F6.toInt()
            this.style = Paint.Style.FILL
        }
        val collarShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD1D5DB.toInt()
            this.style = Paint.Style.STROKE
            strokeWidth = max(1f, areaW * 0.005f)
        }
        val collarTipY = topNeckY + areaH * 0.095f * sc
        val leftCollar = Path().apply {
            moveTo(cx - neckHalfW * 1.05f, topNeckY - areaH * 0.01f)
            lineTo(cx - neckHalfW * 0.14f, collarTipY)
            lineTo(cx - neckHalfW * 0.65f, collarTipY + areaH * 0.03f * sc)
            close()
        }
        val rightCollar = Path().apply {
            moveTo(cx + neckHalfW * 1.05f, topNeckY - areaH * 0.01f)
            lineTo(cx + neckHalfW * 0.14f, collarTipY)
            lineTo(cx + neckHalfW * 0.65f, collarTipY + areaH * 0.03f * sc)
            close()
        }
        canvas.drawPath(leftCollar, collarPaint)
        canvas.drawPath(rightCollar, collarPaint)
        canvas.drawPath(leftCollar, collarShadowPaint)
        canvas.drawPath(rightCollar, collarShadowPaint)

        // Optional crisp tie
        if (tieColor != null) {
            val tieKnotW = neckHalfW * 0.28f
            val tieY0 = topNeckY + areaH * 0.045f * sc
            val tieY1 = tieY0 + areaH * 0.055f * sc
            val tiePath = Path().apply {
                moveTo(cx - tieKnotW, tieY0)
                lineTo(cx + tieKnotW, tieY0)
                lineTo(cx + tieKnotW * 0.7f, tieY1)
                lineTo(cx + tieKnotW * 1.25f, bottomY)
                lineTo(cx - tieKnotW * 1.25f, bottomY)
                lineTo(cx - tieKnotW * 0.7f, tieY1)
                close()
            }
            canvas.drawPath(
                tiePath,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tieColor; this.style = Paint.Style.FILL }
            )
        }

        // Main suit shoulders & torso path (curved shoulders sloping outward)
        val coatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = jacketColor
            this.style = Paint.Style.FILL
        }
        val shoulderDropY = topNeckY + areaH * 0.11f * sc

        val leftCoat = Path().apply {
            moveTo(cx - neckHalfW, topNeckY)
            quadTo(cx - halfSpan * 0.62f, topNeckY + areaH * 0.035f * sc, cx - halfSpan, shoulderDropY)
            lineTo(cx - halfSpan, bottomY)
            lineTo(cx, bottomY)
            lineTo(cx, vBottomY)
            close()
        }
        val rightCoat = Path().apply {
            moveTo(cx + neckHalfW, topNeckY)
            quadTo(cx + halfSpan * 0.62f, topNeckY + areaH * 0.035f * sc, cx + halfSpan, shoulderDropY)
            lineTo(cx + halfSpan, bottomY)
            lineTo(cx, bottomY)
            lineTo(cx, vBottomY)
            close()
        }
        canvas.drawPath(leftCoat, coatPaint)
        canvas.drawPath(rightCoat, coatPaint)

        // Subtle lapel highlights
        val lapelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lapelColor
            this.style = Paint.Style.FILL
        }
        val lapelOut = neckHalfW * 1.55f
        val leftLapel = Path().apply {
            moveTo(cx - neckHalfW, topNeckY)
            lineTo(cx - lapelOut, topNeckY + areaH * 0.12f * sc)
            lineTo(cx - neckHalfW * 0.85f, topNeckY + areaH * 0.145f * sc)
            lineTo(cx, vBottomY)
            close()
        }
        val rightLapel = Path().apply {
            moveTo(cx + neckHalfW, topNeckY)
            lineTo(cx + lapelOut, topNeckY + areaH * 0.12f * sc)
            lineTo(cx + neckHalfW * 0.85f, topNeckY + areaH * 0.145f * sc)
            lineTo(cx, vBottomY)
            close()
        }
        canvas.drawPath(leftLapel, lapelPaint)
        canvas.drawPath(rightLapel, lapelPaint)
    }

    private fun drawNameAndDateStrip(
        canvas: Canvas,
        w: Int,
        h: Int,
        stripH: Int,
        name: String,
        dateText: String
    ) {
        val topY = (h - stripH).toFloat()
        canvas.drawRect(
            0f,
            topY,
            w.toFloat(),
            h.toFloat(),
            Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
        )
        canvas.drawLine(
            0f,
            topY,
            w.toFloat(),
            topY,
            Paint().apply { color = 0xFFD1D5DB.toInt(); strokeWidth = max(1f, w * 0.004f) }
        )

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val cx = w * 0.5f
        if (name.isNotEmpty() && dateText.isNotEmpty()) {
            val line1Size = (stripH * 0.34f).coerceIn(10f, 38f)
            val line2Size = (stripH * 0.29f).coerceIn(9f, 34f)
            textPaint.textSize = line1Size
            canvas.drawText(name.uppercase(), cx, topY + stripH * 0.44f, textPaint)
            textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textPaint.textSize = line2Size
            canvas.drawText("DOP: ${dateText.uppercase()}", cx, topY + stripH * 0.82f, textPaint)
        } else {
            val single = (name.ifEmpty { "DOP: $dateText" }).uppercase()
            textPaint.textSize = (stripH * 0.38f).coerceIn(10f, 40f)
            canvas.drawText(single, cx, topY + stripH * 0.64f, textPaint)
        }
    }

    /**
     * Encodes the final single photo according to format, DPI metadata (JFIF / PNG pHYs),
     * and optional strict Target KB ceiling (binary search).
     */
    suspend fun encodeSinglePhoto(
        bitmap: Bitmap,
        config: PassportEditConfig
    ): PhotoProcessingUtils.EncodedPhotoResult = withContext(Dispatchers.IO) {
        val dpi = config.effectiveDpi()
        val kbLimit = config.targetKbLimit
        if (config.outputFormat == ExtenderOutputFormat.JPG || kbLimit != null) {
            if (kbLimit != null && kbLimit > 0) {
                PhotoProcessingUtils.compressJpegToTargetKb(
                    bitmap = bitmap,
                    targetKb = kbLimit,
                    dpi = dpi
                )
            } else {
                val bytes = PhotoProcessingUtils.encodeJpegWithDpi(bitmap, config.jpgQuality, dpi)
                PhotoProcessingUtils.EncodedPhotoResult(
                    bytes = bytes,
                    qualityUsed = config.jpgQuality,
                    width = bitmap.width,
                    height = bitmap.height
                )
            }
        } else {
            val bytes = PhotoProcessingUtils.encodePngWithDpi(bitmap, dpi)
            PhotoProcessingUtils.EncodedPhotoResult(
                bytes = bytes,
                qualityUsed = 100,
                width = bitmap.width,
                height = bitmap.height
            )
        }
    }

    /**
     * Renders a crisp 300 DPI multi-customer print sheet (`4×6 in`, `5×7 in`, `A4`, or `Custom Grid`)
     * placing all requested copies of each customer photo cleanly in physical mm dimensions with cut guides.
     * Passing [scaleFactor] < 1f creates a fast low-memory live UI preview without changing layout math.
     */
    suspend fun renderPrintSheet(
        customers: List<PassportCustomerSlot>,
        sheetConfig: PrintSheetConfig,
        scaleFactor: Float = 1.0f
    ): PrintSheetRenderResult = withContext(Dispatchers.Default) {
        val effScale = scaleFactor.coerceIn(0.25f, 1.0f)
        val dpi = sheetConfig.paperPreset.dpi * effScale
        val sheetW = (sheetConfig.paperPreset.widthPx * effScale).roundToInt().coerceAtLeast(200)
        val sheetH = (sheetConfig.paperPreset.heightPx * effScale).roundToInt().coerceAtLeast(200)
        val outBmp = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)
        canvas.drawColor(sheetConfig.backgroundArgb or (0xFF shl 24))

        val marginPx = ((sheetConfig.marginMm / 25.4f) * dpi).roundToInt().coerceAtLeast((12 * effScale).roundToInt())
        val gapPx = ((sheetConfig.gapMm.coerceIn(0f, 10f) / 25.4f) * dpi).roundToInt().coerceAtLeast(0)

        val usableW = max(64, sheetW - marginPx * 2)
        val usableH = max(64, sheetH - marginPx * 2)

        data class SheetItem(val bmp: Bitmap, val w: Int, val h: Int, val rotated90: Boolean, val slotX: Int = -1, val slotY: Int = -1)
        val expandedQueue = mutableListOf<SheetItem>()
        var requestedTotal = 0

        if (sheetConfig.paperPreset == PrintPaperPreset.CUSTOM_GRID) {
            val cols = sheetConfig.customCols.coerceIn(1, 10)
            val rows = sheetConfig.customRows.coerceIn(1, 12)
            val cellW = max(24, (usableW - gapPx * (cols - 1)) / cols)
            val cellH = max(24, (usableH - gapPx * (rows - 1)) / rows)
            for (slot in customers) {
                val c = slot.copies.coerceAtLeast(1)
                requestedTotal += c
                val aspect = (slot.widthMm.coerceAtLeast(1f) / slot.heightMm.coerceAtLeast(1f))
                    .let {
                        val b = slot.photoBitmap
                        if (!b.isRecycled && b.height > 0) b.width.toFloat() / b.height.toFloat() else it
                    }
                val fitScale = min(cellW.toFloat() / max(0.2f, aspect), cellH.toFloat())
                val drawW = (aspect * fitScale).roundToInt().coerceIn(16, cellW)
                val drawH = fitScale.roundToInt().coerceIn(16, cellH)
                repeat(c) {
                    expandedQueue.add(SheetItem(slot.photoBitmap, drawW, drawH, rotated90 = false, slotX = cellW, slotY = cellH))
                }
            }
        } else {
            val primarySlot = customers.firstOrNull()
            val shouldRotateAll90 = if (primarySlot != null) {
                val pw = ((primarySlot.widthMm / 25.4f) * dpi).roundToInt().coerceIn(24, usableW)
                val ph = ((primarySlot.heightMm / 25.4f) * dpi).roundToInt().coerceIn(24, usableH)
                val normalCap = ((usableW + gapPx) / (pw + gapPx)) * ((usableH + gapPx) / (ph + gapPx))
                val rotCap = if (ph <= usableW && pw <= usableH) {
                    ((usableW + gapPx) / (ph + gapPx)) * ((usableH + gapPx) / (pw + gapPx))
                } else {
                    0
                }
                rotCap > normalCap
            } else {
                false
            }
            for (slot in customers) {
                val rawW = ((slot.widthMm / 25.4f) * dpi).roundToInt().coerceIn(24, usableW)
                val rawH = ((slot.heightMm / 25.4f) * dpi).roundToInt().coerceIn(24, usableH)
                val itemW = if (shouldRotateAll90) rawH.coerceIn(24, usableW) else rawW
                val itemH = if (shouldRotateAll90) rawW.coerceIn(24, usableH) else rawH
                val c = slot.copies.coerceAtLeast(1)
                requestedTotal += c
                repeat(c) {
                    expandedQueue.add(SheetItem(slot.photoBitmap, itemW, itemH, rotated90 = shouldRotateAll90))
                }
            }
        }

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val cutGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0xFFCBD5E1.toInt()
            strokeWidth = max(1f, 1.5f * effScale)
        }

        var cursorX = marginPx
        var cursorY = marginPx
        var currentRowMaxH = 0
        var placedCount = 0

        if (sheetConfig.paperPreset == PrintPaperPreset.CUSTOM_GRID) {
            val cols = sheetConfig.customCols.coerceIn(1, 10)
            val rows = sheetConfig.customRows.coerceIn(1, 12)
            val cellW = max(24, (usableW - gapPx * (cols - 1)) / cols)
            val cellH = max(24, (usableH - gapPx * (rows - 1)) / rows)
            val maxCells = cols * rows
            for (item in expandedQueue) {
                if (item.bmp.isRecycled) continue
                if (placedCount >= maxCells) break
                val colIdx = placedCount % cols
                val rowIdx = placedCount / cols
                val cellLeft = marginPx + colIdx * (cellW + gapPx)
                val cellTop = marginPx + rowIdx * (cellH + gapPx)
                val left = cellLeft + (cellW - item.w) / 2
                val top = cellTop + (cellH - item.h) / 2
                val dst = Rect(left, top, left + item.w, top + item.h)
                canvas.drawBitmap(item.bmp, null, dst, imgPaint)
                if (sheetConfig.drawCutGuides) {
                    canvas.drawRect(RectF(dst), cutGuidePaint)
                    drawCornerTicks(canvas, dst, cutGuidePaint.apply { color = 0xFF64748B.toInt() })
                    cutGuidePaint.color = 0xFFCBD5E1.toInt()
                }
                placedCount++
            }
        } else {
            for ((bmp, itemW, itemH, rotated90) in expandedQueue) {
                if (bmp.isRecycled) continue
                if (cursorX + itemW > sheetW - marginPx) {
                    cursorX = marginPx
                    cursorY += currentRowMaxH + gapPx
                    currentRowMaxH = 0
                }
                if (cursorY + itemH > sheetH - marginPx) {
                    break
                }
                val dst = Rect(cursorX, cursorY, cursorX + itemW, cursorY + itemH)
                if (rotated90) {
                    canvas.save()
                    canvas.translate(dst.right.toFloat(), dst.top.toFloat())
                    canvas.rotate(90f)
                    canvas.drawBitmap(bmp, null, Rect(0, 0, itemH, itemW), imgPaint)
                    canvas.restore()
                } else {
                    canvas.drawBitmap(bmp, null, dst, imgPaint)
                }
                if (sheetConfig.drawCutGuides) {
                    canvas.drawRect(RectF(dst), cutGuidePaint)
                    drawCornerTicks(canvas, dst, cutGuidePaint.apply { color = 0xFF64748B.toInt() })
                    cutGuidePaint.color = 0xFFCBD5E1.toInt()
                }
                cursorX += itemW + gapPx
                currentRowMaxH = max(currentRowMaxH, itemH)
                placedCount++
            }
        }

        val note = if (placedCount < requestedTotal) {
            "Placed $placedCount of $requestedTotal photos (${sheetConfig.paperPreset.label} full)"
        } else {
            "$placedCount photos fitted cleanly on ${sheetConfig.paperPreset.label} @ 300 DPI"
        }

        PrintSheetRenderResult(
            bitmap = outBmp,
            placedCount = placedCount,
            requestedCount = requestedTotal,
            capacityNote = note
        )
    }

    private fun drawCornerTicks(canvas: Canvas, r: Rect, paint: Paint) {
        val t = min(14f, min(r.width(), r.height()) * 0.1f)
        val x0 = r.left.toFloat()
        val y0 = r.top.toFloat()
        val x1 = r.right.toFloat()
        val y1 = r.bottom.toFloat()
        // Top-left
        canvas.drawLine(x0, y0, x0 + t, y0, paint)
        canvas.drawLine(x0, y0, x0, y0 + t, paint)
        // Top-right
        canvas.drawLine(x1 - t, y0, x1, y0, paint)
        canvas.drawLine(x1, y0, x1, y0 + t, paint)
        // Bottom-left
        canvas.drawLine(x0, y1, x0 + t, y1, paint)
        canvas.drawLine(x0, y1 - t, x0, y1, paint)
        // Bottom-right
        canvas.drawLine(x1 - t, y1, x1, y1, paint)
        canvas.drawLine(x1, y1 - t, x1, y1, paint)
    }

    /**
     * Converts a 300 DPI sheet bitmap into an exact-scale multi-inch PDF byte array via `PdfDocument`,
     * with a standards-compliant PDF 1.4 JPEG (`/DCTDecode`) fallback if native PDFium is unavailable.
     */
    suspend fun exportPrintSheetPdfBytes(
        sheetBitmap: Bitmap,
        paperWidthIn: Float,
        paperHeightIn: Float
    ): ByteArray = withContext(Dispatchers.IO) {
        val pageWidthPt = (paperWidthIn * 72f).roundToInt().coerceAtLeast(100)
        val pageHeightPt = (paperHeightIn * 72f).roundToInt().coerceAtLeast(100)

        val nativePdf = runCatching {
            val document = PdfDocument()
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, 1).create()
                val page = document.startPage(pageInfo)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                page.canvas.drawBitmap(
                    sheetBitmap,
                    null,
                    Rect(0, 0, pageWidthPt, pageHeightPt),
                    paint
                )
                document.finishPage(page)

                val baos = ByteArrayOutputStream()
                document.writeTo(baos)
                baos.toByteArray()
            } finally {
                runCatching { document.close() }
            }
        }.getOrNull()

        if (nativePdf != null && nativePdf.size >= 5) {
            return@withContext nativePdf
        }

        buildSinglePageJpegPdf14(
            sheetBitmap = sheetBitmap,
            pageWidthPt = pageWidthPt,
            pageHeightPt = pageHeightPt
        )
    }

    private fun buildSinglePageJpegPdf14(
        sheetBitmap: Bitmap,
        pageWidthPt: Int,
        pageHeightPt: Int
    ): ByteArray {
        val jpegBytes = PhotoProcessingUtils.encodeJpegWithDpi(sheetBitmap, quality = 94, dpi = 300)
        val contentStream = "q\n$pageWidthPt 0 0 $pageHeightPt 0 0 cm\n/Im0 Do\nQ\n"
            .toByteArray(Charsets.US_ASCII)

        val out = ByteArrayOutputStream(jpegBytes.size + 1024)
        val offsets = IntArray(6) // 1-based objects 1..5

        fun writeAscii(s: String) {
            out.write(s.toByteArray(Charsets.US_ASCII))
        }

        writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")

        // 1: Catalog
        offsets[1] = out.size()
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        // 2: Pages
        offsets[2] = out.size()
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")

        // 3: Page
        offsets[3] = out.size()
        writeAscii(
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageWidthPt $pageHeightPt] " +
                "/Resources << /XObject << /Im0 4 0 R >> >> /Contents 5 0 R >>\nendobj\n"
        )

        // 4: Image XObject (DCTDecode JPEG)
        offsets[4] = out.size()
        writeAscii(
            "4 0 obj\n<< /Type /XObject /Subtype /Image /Width ${sheetBitmap.width} " +
                "/Height ${sheetBitmap.height} /ColorSpace /DeviceRGB /BitsPerComponent 8 " +
                "/Filter /DCTDecode /Length ${jpegBytes.size} >>\nstream\n"
        )
        out.write(jpegBytes)
        writeAscii("\nendstream\nendobj\n")

        // 5: Page Content Stream
        offsets[5] = out.size()
        writeAscii("5 0 obj\n<< /Length ${contentStream.size} >>\nstream\n")
        out.write(contentStream)
        writeAscii("endstream\nendobj\n")

        val xrefOffset = out.size()
        writeAscii("xref\n0 6\n0000000000 65535 f \n")
        for (i in 1..5) {
            writeAscii(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets[i]))
        }
        writeAscii("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        return out.toByteArray()
    }

    /**
     * Sends the 300 DPI print sheet directly to Android's system print spooler (`PrintManager`).
     */
    fun printSheetViaSystemSpooler(
        context: Context,
        sheetBitmap: Bitmap,
        paperPreset: PrintPaperPreset,
        jobName: String = "Glass Finder Passport Print Sheet"
    ): Result<Unit> {
        return try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return Result.failure(IllegalStateException("Print service unavailable on this device."))

            val mediaSize = when (paperPreset) {
                PrintPaperPreset.PAPER_4X6 -> PrintAttributes.MediaSize.NA_INDEX_4X6
                PrintPaperPreset.PAPER_5X7 -> PrintAttributes.MediaSize("NA_INDEX_5X7", "5x7 in", 5000, 7000)
                PrintPaperPreset.PAPER_A4 -> PrintAttributes.MediaSize.ISO_A4
                PrintPaperPreset.CUSTOM_GRID -> PrintAttributes.MediaSize.NA_INDEX_4X6
            }

            val attributes = PrintAttributes.Builder()
                .setMediaSize(mediaSize)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()

            val copyForPrint = sheetBitmap.copy(Bitmap.Config.ARGB_8888, false)
            val adapter = object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback?,
                    extras: android.os.Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("glass_finder_passport_sheet.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_PHOTO)
                        .setPageCount(1)
                        .build()
                    callback?.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback?
                ) {
                    if (destination == null) {
                        callback?.onWriteFailed("Missing print destination")
                        return
                    }
                    val pdf = PdfDocument()
                    try {
                        val ptW = (paperPreset.widthIn * 72f).roundToInt().coerceAtLeast(100)
                        val ptH = (paperPreset.heightIn * 72f).roundToInt().coerceAtLeast(100)
                        val page = pdf.startPage(PdfDocument.PageInfo.Builder(ptW, ptH, 1).create())
                        page.canvas.drawBitmap(
                            copyForPrint,
                            null,
                            Rect(0, 0, ptW, ptH),
                            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                        )
                        pdf.finishPage(page)

                        if (cancellationSignal?.isCanceled == true) {
                            callback?.onWriteCancelled()
                            return
                        }
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            pdf.writeTo(out)
                        }
                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback?.onWriteFailed(e.localizedMessage ?: "Print write error")
                    } finally {
                        pdf.close()
                    }
                }

                override fun onFinish() {
                    if (!copyForPrint.isRecycled) {
                        copyForPrint.recycle()
                    }
                }
            }

            printManager.print(jobName, adapter, attributes)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
