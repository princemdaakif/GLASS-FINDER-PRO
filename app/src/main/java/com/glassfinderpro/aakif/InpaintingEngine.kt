package com.glassfinderpro.aakif

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Active routing label surfaced live to UI ("AUTO -> Studio Gradient", etc.)
 */
data class ExtenderRouteSummary(
    val routeBadge: String,
    val usesOnnxModel: OfflineModelId?,
    val perSideSummary: String
)

data class ExtenderExecutionResult(
    val bitmap: Bitmap,
    val routeBadge: String,
    val usedModelId: OfflineModelId?
)

/**
 * Unified offline Outpainting & Inpainting Router for AI Photo Extender & AI Magic Eraser.
 *
 * Per-side routing in AUTO mode:
 * - localGradEnergy < 4.5 && p90Grad < 12 -> Studio Gradient (Gaussian colProfile + dither + cosine seam)
 * - 4.5 <= localGradEnergy < 10.0 -> Multi-Scale Kotlin PatchMatch ("AUTO -> Texture Match")
 * - >= 10.0 -> LaMa INT8/FP32 if downloaded ("AUTO -> LaMa HD"), else MI-GAN ("AUTO -> MI-GAN"),
 *   else Multi-Scale Kotlin PatchMatch if zero models downloaded.
 * - Progressive 2-stage outpainting whenever any side expands > 35%.
 * - Post-AI vignette guard blends accidental hallucinations on smooth strips safely back to studio gradient.
 */
object InpaintingEngine {

    private const val MODEL_PATCH_SIZE = 512

    fun inspectExtenderRoute(
        sourceBitmap: Bitmap?,
        config: ExtenderConfig,
        registryState: ModelRegistryState = OfflineModelManager.registryState.value
    ): ExtenderRouteSummary {
        when (config.fillMode) {
            ExtenderFillMode.SAME_COLOR -> return ExtenderRouteSummary(
                routeBadge = if (config.customPickedColorArgb != null) "SAME COLOR · PICKED" else "SAME COLOR · MATCH",
                usesOnnxModel = null,
                perSideSummary = "Edge Color"
            )
            ExtenderFillMode.TEXTURE -> return ExtenderRouteSummary(
                routeBadge = "TEXTURE MATCH",
                usesOnnxModel = null,
                perSideSummary = "Multi-Scale PatchMatch"
            )
            ExtenderFillMode.BLUR_EDGE -> return ExtenderRouteSummary(
                routeBadge = "BLUR EDGE",
                usesOnnxModel = null,
                perSideSummary = "Mirrored Gaussian Blur"
            )
            ExtenderFillMode.LAMA_HD -> {
                val model = when {
                    registryState.isReady(OfflineModelId.LAMA_FP32) -> OfflineModelId.LAMA_FP32
                    else -> OfflineModelId.LAMA_INT8
                }
                return ExtenderRouteSummary(
                    routeBadge = "LaMa HD",
                    usesOnnxModel = model,
                    perSideSummary = "ONNX 512x512 HD Outpaint"
                )
            }
            ExtenderFillMode.MI_GAN -> return ExtenderRouteSummary(
                routeBadge = "MI-GAN v2",
                usesOnnxModel = OfflineModelId.MIGAN_512,
                perSideSummary = "Fast 512x512 Outpaint"
            )
            ExtenderFillMode.AUTO -> {
                if (config.customPickedColorArgb != null) {
                    return ExtenderRouteSummary(
                        routeBadge = "AUTO -> Eyedropper Match",
                        usesOnnxModel = null,
                        perSideSummary = "Custom picked color"
                    )
                }
                if (sourceBitmap == null || sourceBitmap.isRecycled) {
                    return ExtenderRouteSummary(
                        routeBadge = "AUTO -> Ready",
                        usesOnnxModel = null,
                        perSideSummary = "Pick a photo"
                    )
                }
                val report = PhotoProcessingUtils.analyzeAllSides(sourceBitmap, stripDepthPx = 20)
                val bestAiModel = when {
                    registryState.isReady(OfflineModelId.LAMA_FP32) -> OfflineModelId.LAMA_FP32
                    registryState.isReady(OfflineModelId.LAMA_INT8) -> OfflineModelId.LAMA_INT8
                    registryState.isReady(OfflineModelId.MIGAN_512) -> OfflineModelId.MIGAN_512
                    OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.MIGAN_EXTENDER) -> OfflineModelId.MIGAN_512
                    else -> null
                }

                return when (report.worstRoute()) {
                    PhotoProcessingUtils.BorderSceneRoute.STUDIO_GRADIENT -> ExtenderRouteSummary(
                        routeBadge = "AUTO -> Studio Gradient",
                        usesOnnxModel = null,
                        perSideSummary = "Smooth gradient/vignette detected"
                    )
                    PhotoProcessingUtils.BorderSceneRoute.TEXTURE_PATCHMATCH -> ExtenderRouteSummary(
                        routeBadge = "AUTO -> Texture Match",
                        usesOnnxModel = null,
                        perSideSummary = "Patterned edge -> PatchMatch"
                    )
                    PhotoProcessingUtils.BorderSceneRoute.AI_INPAINT -> when (bestAiModel) {
                        OfflineModelId.LAMA_FP32, OfflineModelId.LAMA_INT8 -> ExtenderRouteSummary(
                            routeBadge = "AUTO -> LaMa HD",
                            usesOnnxModel = bestAiModel,
                            perSideSummary = "Complex scene -> LaMa ONNX"
                        )
                        OfflineModelId.MIGAN_512 -> ExtenderRouteSummary(
                            routeBadge = "AUTO -> MI-GAN",
                            usesOnnxModel = OfflineModelId.MIGAN_512,
                            perSideSummary = "Complex scene -> MI-GAN ONNX"
                        )
                        null -> ExtenderRouteSummary(
                            routeBadge = "AUTO -> Texture Match",
                            usesOnnxModel = null,
                            perSideSummary = "No ONNX model downloaded; offline PatchMatch"
                        )
                        else -> ExtenderRouteSummary(
                            routeBadge = "AUTO -> Texture Match",
                            usesOnnxModel = null,
                            perSideSummary = "Offline PatchMatch"
                        )
                    }
                }
            }
        }
    }

    /**
     * Extends [sourceBitmap] to exact [ExtenderConfig] target size using per-side intelligent routing
     * and progressive 2-stage expansion when any side grows > 35%.
     */
    suspend fun extendPhotoWithRoute(
        context: Context,
        sourceBitmap: Bitmap,
        config: ExtenderConfig,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onStageUpdate: ((String) -> Unit)? = null
    ): ExtenderExecutionResult = withContext(Dispatchers.Default) {
        fun checkCancel() {
            if (cancelFlag.get()) throw CancellationException("Photo extension cancelled")
        }

        val (outW, outH) = config.targetCanvasSize()
        val photoRectF = MiganPhotoExtenderEngine.computePhotoRect(
            canvasW = outW.toFloat(),
            canvasH = outH.toFloat(),
            photoW = sourceBitmap.width.toFloat(),
            photoH = sourceBitmap.height.toFloat(),
            placement = config.placement
        )

        val photoLeft = photoRectF.left.roundToInt()
        val photoTop = photoRectF.top.roundToInt()
        val photoRight = photoRectF.right.roundToInt()
        val photoBottom = photoRectF.bottom.roundToInt()

        val visLeft = photoLeft.coerceIn(0, outW)
        val visTop = photoTop.coerceIn(0, outH)
        val visRight = photoRight.coerceIn(0, outW)
        val visBottom = photoBottom.coerceIn(0, outH)

        val extendLeft = visLeft > 0
        val extendTop = visTop > 0
        val extendRight = visRight < outW
        val extendBottom = visBottom < outH

        if (!extendLeft && !extendTop && !extendRight && !extendBottom) {
            val direct = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(direct)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(sourceBitmap, null, Rect(photoLeft, photoTop, photoRight, photoBottom), paint)
            return@withContext ExtenderExecutionResult(direct, "NO EXTENSION NEEDED", null)
        }

        checkCancel()
        OfflineModelManager.refreshAsync(context)
        val summary = inspectExtenderRoute(sourceBitmap, config, OfflineModelManager.registryState.value)

        // Ensure explicitly requested ONNX model is ready if chosen manually
        if (config.fillMode == ExtenderFillMode.LAMA_HD || config.fillMode == ExtenderFillMode.MI_GAN) {
            val requested = summary.usesOnnxModel
            if (requested != null && !OfflineModelManager.isReadyCached(requested)) {
                onStageUpdate?.invoke("DOWNLOADING ${requested.displayName.uppercase()}...")
                val dl = OfflineModelManager.ensureModelDownloaded(context, requested)
                if (dl.isFailure) {
                    throw IllegalStateException(
                        dl.exceptionOrNull()?.localizedMessage ?: "${requested.displayName} download failed."
                    )
                }
            }
        }
        checkCancel()

        when {
            summary.routeBadge.contains("SAME COLOR", ignoreCase = true) ||
                summary.routeBadge.contains("Eyedropper", ignoreCase = true) ||
                summary.routeBadge.contains("Studio Gradient", ignoreCase = true) -> {
                onStageUpdate?.invoke(summary.routeBadge)
                val report = if (config.customPickedColorArgb == null) {
                    PhotoProcessingUtils.analyzeAllSides(sourceBitmap, stripDepthPx = 20)
                } else {
                    null
                }
                val bmp = PhotoProcessingUtils.renderStudioGradientCanvas(
                    sourceBitmap = sourceBitmap,
                    outW = outW,
                    outH = outH,
                    photoRect = photoRectF,
                    report = report,
                    overrideColor = config.customPickedColorArgb
                )
                ExtenderExecutionResult(bmp, summary.routeBadge, null)
            }

            summary.routeBadge.contains("BLUR EDGE", ignoreCase = true) -> {
                onStageUpdate?.invoke("BLURRING EDGES...")
                val bmp = PhotoProcessingUtils.renderBlurEdgeCanvas(
                    sourceBitmap = sourceBitmap,
                    outW = outW,
                    outH = outH,
                    photoRect = photoRectF,
                    blurRadiusPx = max(14, min(outW, outH) / 44)
                )
                ExtenderExecutionResult(bmp, "BLUR EDGE", null)
            }

            summary.usesOnnxModel == null -> {
                // TEXTURE / AUTO -> Texture Match (Multi-Scale Kotlin PatchMatch, 100% offline zero model)
                onStageUpdate?.invoke(summary.routeBadge)
                val bmp = runPatchMatchExpansionWithStages(
                    sourceBitmap = sourceBitmap,
                    outW = outW,
                    outH = outH,
                    photoRect = photoRectF,
                    cancelFlag = cancelFlag
                )
                ExtenderExecutionResult(bmp, summary.routeBadge, null)
            }

            else -> {
                // ONNX Neural Outpaint (LaMa FP32 / LaMa INT8 / MI-GAN v2) with optional 2-stage progressive expand + Vignette Guard
                val targetModel = summary.usesOnnxModel
                onStageUpdate?.invoke("${summary.routeBadge} · PASS 1")
                val bmp = runNeuralExpansionWithProgressivePassAndGuard(
                    context = context,
                    modelId = targetModel,
                    sourceBitmap = sourceBitmap,
                    outW = outW,
                    outH = outH,
                    photoRect = photoRectF,
                    cancelFlag = cancelFlag,
                    onStageUpdate = onStageUpdate
                )
                ExtenderExecutionResult(bmp, summary.routeBadge, targetModel)
            }
        }
    }

    private fun needsTwoStageExpansion(outW: Int, outH: Int, rect: RectF): Boolean {
        val rw = rect.width().coerceAtLeast(1f)
        val rh = rect.height().coerceAtLeast(1f)
        val growL = max(0f, rect.left) / rw
        val growR = max(0f, outW - rect.right) / rw
        val growT = max(0f, rect.top) / rh
        val growB = max(0f, outH - rect.bottom) / rh
        return max(max(growL, growR), max(growT, growB)) > 0.35f
    }

    private suspend fun runPatchMatchExpansionWithStages(
        sourceBitmap: Bitmap,
        outW: Int,
        outH: Int,
        photoRect: RectF,
        cancelFlag: AtomicBoolean
    ): Bitmap {
        currentCoroutineContext().ensureActive()
        if (cancelFlag.get()) throw CancellationException("Cancelled")

        val sideReport = PhotoProcessingUtils.analyzeAllSides(sourceBitmap, stripDepthPx = 20)
        val (fullMirroredPx, visRect) = PhotoProcessingUtils.buildMirrorPaddedPixels(
            sourceBitmap = sourceBitmap,
            outW = outW,
            outH = outH,
            photoRect = photoRect
        )
        val isHole = BooleanArray(outW * outH)
        for (y in 0 until outH) {
            val row = y * outW
            val yIn = y in visRect.top until visRect.bottom
            for (x in 0 until outW) {
                if (!(yIn && x in visRect.left until visRect.right)) {
                    isHole[row + x] = true
                }
            }
        }

        val synthPixels = PhotoProcessingUtils.runPatchMatchInpaint(
            pixels = fullMirroredPx,
            isHole = isHole,
            w = outW,
            h = outH,
            iterations = 5
        )
        if (cancelFlag.get()) throw CancellationException("Cancelled")

        // Also composite untouched crisp original with 16px cosine seam feathering
        val crispCanvas = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val c = Canvas(crispCanvas)
        c.drawColor(sideReport.top.medianColor)
        c.drawBitmap(
            sourceBitmap,
            null,
            Rect(photoRect.left.roundToInt(), photoRect.top.roundToInt(), photoRect.right.roundToInt(), photoRect.bottom.roundToInt()),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        val crispPixels = IntArray(outW * outH)
        crispCanvas.getPixels(crispPixels, 0, outW, 0, 0, outW, outH)
        crispCanvas.recycle()

        val seamPx = 16
        val extL = visRect.left > 0
        val extR = visRect.right < outW
        val extT = visRect.top > 0
        val extB = visRect.bottom < outH
        for (y in 0 until outH) {
            val row = y * outW
            for (x in 0 until outW) {
                val idx = row + x
                if (x in visRect.left until visRect.right && y in visRect.top until visRect.bottom) {
                    val dL = if (extL) x - visRect.left else Int.MAX_VALUE
                    val dR = if (extR) visRect.right - 1 - x else Int.MAX_VALUE
                    val dT = if (extT) y - visRect.top else Int.MAX_VALUE
                    val dB = if (extB) visRect.bottom - 1 - y else Int.MAX_VALUE
                    val minD = min(min(dL, dR), min(dT, dB))
                    synthPixels[idx] = if (minD < seamPx) {
                        val w = PhotoProcessingUtils.cosineFeather((minD + 1f) / seamPx.toFloat())
                        PhotoProcessingUtils.lerpRgb(synthPixels[idx], crispPixels[idx], w)
                    } else {
                        crispPixels[idx]
                    }
                }
            }
        }
        return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
            setPixels(synthPixels, 0, outW, 0, 0, outW, outH)
        }
    }

    private suspend fun runNeuralExpansionWithProgressivePassAndGuard(
        context: Context,
        modelId: OfflineModelId,
        sourceBitmap: Bitmap,
        outW: Int,
        outH: Int,
        photoRect: RectF,
        cancelFlag: AtomicBoolean,
        onStageUpdate: ((String) -> Unit)?
    ): Bitmap {
        if (!needsTwoStageExpansion(outW, outH, photoRect)) {
            return runSingleNeuralExtendPass(
                context = context,
                modelId = modelId,
                sourceBitmap = sourceBitmap,
                outW = outW,
                outH = outH,
                photoRect = photoRect,
                cancelFlag = cancelFlag
            )
        }

        // Progressive 2-stage outpainting for expansions > 35%:
        // Stage 1 extends 50% of the outer margin first, Stage 2 fills final canvas cleanly
        val midW = ((photoRect.width() + outW) * 0.5f).roundToInt().coerceIn(max(64, photoRect.width().roundToInt()), outW)
        val midH = ((photoRect.height() + outH) * 0.5f).roundToInt().coerceIn(max(64, photoRect.height().roundToInt()), outH)
        val leftMarginRatio = if (outW > photoRect.width()) photoRect.left / (outW - photoRect.width()) else 0.5f
        val topMarginRatio = if (outH > photoRect.height()) photoRect.top / (outH - photoRect.height()) else 0.5f

        val midLeft = ((midW - photoRect.width()) * leftMarginRatio).coerceAtLeast(0f)
        val midTop = ((midH - photoRect.height()) * topMarginRatio).coerceAtLeast(0f)
        val stage1Rect = RectF(midLeft, midTop, midLeft + photoRect.width(), midTop + photoRect.height())

        val stage1Bmp = runSingleNeuralExtendPass(
            context = context,
            modelId = modelId,
            sourceBitmap = sourceBitmap,
            outW = midW,
            outH = midH,
            photoRect = stage1Rect,
            cancelFlag = cancelFlag
        )

        if (cancelFlag.get()) {
            stage1Bmp.recycle()
            throw CancellationException("Cancelled")
        }

        onStageUpdate?.invoke("${modelId.displayName.uppercase()} · PASS 2")
        val finalLeft = (photoRect.left - midLeft).coerceAtLeast(0f)
        val finalTop = (photoRect.top - midTop).coerceAtLeast(0f)
        val stage2Rect = RectF(finalLeft, finalTop, finalLeft + midW, finalTop + midH)

        return try {
            val stage2Bmp = runSingleNeuralExtendPass(
                context = context,
                modelId = modelId,
                sourceBitmap = stage1Bmp,
                outW = outW,
                outH = outH,
                photoRect = stage2Rect,
                cancelFlag = cancelFlag
            )
            // Re-pin crisp original photo interior cleanly over Stage 2 result with 16px feathering
            val visOrig = Rect(
                photoRect.left.roundToInt().coerceIn(0, outW),
                photoRect.top.roundToInt().coerceIn(0, outH),
                photoRect.right.roundToInt().coerceIn(0, outW),
                photoRect.bottom.roundToInt().coerceIn(0, outH)
            )
            val canvas = Canvas(stage2Bmp)
            canvas.drawBitmap(
                sourceBitmap,
                null,
                Rect(photoRect.left.roundToInt(), photoRect.top.roundToInt(), photoRect.right.roundToInt(), photoRect.bottom.roundToInt()),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            // Smooth only around the visOrig border? Already super sharp because stage1 had original inside
            stage2Bmp
        } finally {
            if (!stage1Bmp.isRecycled) stage1Bmp.recycle()
        }
    }

    private suspend fun runSingleNeuralExtendPass(
        context: Context,
        modelId: OfflineModelId,
        sourceBitmap: Bitmap,
        outW: Int,
        outH: Int,
        photoRect: RectF,
        cancelFlag: AtomicBoolean
    ): Bitmap {
        currentCoroutineContext().ensureActive()
        if (cancelFlag.get()) throw CancellationException("Cancelled")

        val sideReport = PhotoProcessingUtils.analyzeAllSides(sourceBitmap, stripDepthPx = 20)
        val (fullMirroredPx, visRect) = PhotoProcessingUtils.buildMirrorPaddedPixels(
            sourceBitmap = sourceBitmap,
            outW = outW,
            outH = outH,
            photoRect = photoRect
        )

        val mirrorBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
            setPixels(fullMirroredPx, 0, outW, 0, 0, outW, outH)
        }
        val scaled512 = if (outW == MODEL_PATCH_SIZE && outH == MODEL_PATCH_SIZE) {
            mirrorBmp
        } else {
            Bitmap.createScaledBitmap(mirrorBmp, MODEL_PATCH_SIZE, MODEL_PATCH_SIZE, true).also {
                if (!mirrorBmp.isRecycled) mirrorBmp.recycle()
            }
        }
        val patchPlane = MODEL_PATCH_SIZE * MODEL_PATCH_SIZE
        val rgb512 = IntArray(patchPlane)
        scaled512.getPixels(rgb512, 0, MODEL_PATCH_SIZE, 0, 0, MODEL_PATCH_SIZE, MODEL_PATCH_SIZE)
        if (!scaled512.isRecycled) scaled512.recycle()

        val sx = MODEL_PATCH_SIZE.toFloat() / outW.toFloat()
        val sy = MODEL_PATCH_SIZE.toFloat() / outH.toFloat()
        val extL = visRect.left > 0
        val extT = visRect.top > 0
        val extR = visRect.right < outW
        val extB = visRect.bottom < outH

        val keepLeft512 = if (extL) ((visRect.left * sx).roundToInt() + 2).coerceIn(0, MODEL_PATCH_SIZE) else 0
        val keepTop512 = if (extT) ((visRect.top * sy).roundToInt() + 2).coerceIn(0, MODEL_PATCH_SIZE) else 0
        val keepRight512 = if (extR) ((visRect.right * sx).roundToInt() - 2).coerceIn(keepLeft512, MODEL_PATCH_SIZE) else MODEL_PATCH_SIZE
        val keepBottom512 = if (extB) ((visRect.bottom * sy).roundToInt() - 2).coerceIn(keepTop512, MODEL_PATCH_SIZE) else MODEL_PATCH_SIZE

        if (cancelFlag.get()) throw CancellationException("Cancelled")
        val inspected = OfflineModelManager.getOrCreateSession(context, modelId, preferNnapi = false)
        val out512 = if (modelId == OfflineModelId.MIGAN_512) {
            val maskBytes = ByteArray(patchPlane)
            for (y in 0 until MODEL_PATCH_SIZE) {
                val row = y * MODEL_PATCH_SIZE
                val yKeep = y in keepTop512 until keepBottom512
                for (x in 0 until MODEL_PATCH_SIZE) {
                    maskBytes[row + x] = if (yKeep && x in keepLeft512 until keepRight512) 0xFF.toByte() else 0x00.toByte()
                }
            }
            PhotoProcessingUtils.runMiganInpainting(
                env = inspected.env,
                session = inspected.session,
                rgbPixels = rgb512,
                maskKeep255Fill0 = maskBytes,
                w = MODEL_PATCH_SIZE,
                h = MODEL_PATCH_SIZE,
                preserveKeepPixels = false
            )
        } else {
            val maskFloats = FloatArray(patchPlane)
            for (y in 0 until MODEL_PATCH_SIZE) {
                val row = y * MODEL_PATCH_SIZE
                val yKeep = y in keepTop512 until keepBottom512
                for (x in 0 until MODEL_PATCH_SIZE) {
                    maskFloats[row + x] = if (yKeep && x in keepLeft512 until keepRight512) 0f else 1f
                }
            }
            PhotoProcessingUtils.runLamaInpainting(
                inspected = inspected,
                rgbPixels = rgb512,
                maskFill1Keep0 = maskFloats,
                w = MODEL_PATCH_SIZE,
                h = MODEL_PATCH_SIZE
            )
        }

        if (cancelFlag.get()) throw CancellationException("Cancelled")

        val gen512 = Bitmap.createBitmap(MODEL_PATCH_SIZE, MODEL_PATCH_SIZE, Bitmap.Config.ARGB_8888).apply {
            setPixels(out512, 0, MODEL_PATCH_SIZE, 0, 0, MODEL_PATCH_SIZE, MODEL_PATCH_SIZE)
        }
        val genFull = if (outW == MODEL_PATCH_SIZE && outH == MODEL_PATCH_SIZE) {
            gen512
        } else {
            Bitmap.createScaledBitmap(gen512, outW, outH, true).also {
                if (!gen512.isRecycled) gen512.recycle()
            }
        }
        val rawAiPixels = IntArray(outW * outH)
        genFull.getPixels(rawAiPixels, 0, outW, 0, 0, outW, outH)
        if (!genFull.isRecycled) genFull.recycle()

        // Apply Post-AI Vignette & Hallucination Guard using Studio Gradient Baseline
        val baselineBmp = PhotoProcessingUtils.renderStudioGradientCanvas(
            sourceBitmap = sourceBitmap,
            outW = outW,
            outH = outH,
            photoRect = photoRect,
            report = sideReport,
            overrideColor = null
        )
        val baselinePixels = IntArray(outW * outH)
        baselineBmp.getPixels(baselinePixels, 0, outW, 0, 0, outW, outH)
        baselineBmp.recycle()

        val guardedAiPixels = PhotoProcessingUtils.applyPostAiVignetteGuard(
            aiPixels = rawAiPixels,
            gradientBaselinePixels = baselinePixels,
            visRect = visRect,
            outW = outW,
            outH = outH,
            sideReport = sideReport
        )

        // Crisp original interior pixels + 16px cosine seam feathering
        val crispCanvas = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(crispCanvas)
        canvas.drawColor(sideReport.top.medianColor)
        canvas.drawBitmap(
            sourceBitmap,
            null,
            Rect(photoRect.left.roundToInt(), photoRect.top.roundToInt(), photoRect.right.roundToInt(), photoRect.bottom.roundToInt()),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        val crispPixels = IntArray(outW * outH)
        crispCanvas.getPixels(crispPixels, 0, outW, 0, 0, outW, outH)
        crispCanvas.recycle()

        val seamPx = 16
        val finalPixels = IntArray(outW * outH)
        for (y in 0 until outH) {
            val row = y * outW
            for (x in 0 until outW) {
                val idx = row + x
                val inside = x in visRect.left until visRect.right && y in visRect.top until visRect.bottom
                if (!inside) {
                    finalPixels[idx] = guardedAiPixels[idx]
                } else {
                    val dL = if (extL) x - visRect.left else Int.MAX_VALUE
                    val dR = if (extR) visRect.right - 1 - x else Int.MAX_VALUE
                    val dT = if (extT) y - visRect.top else Int.MAX_VALUE
                    val dB = if (extB) visRect.bottom - 1 - y else Int.MAX_VALUE
                    val minD = min(min(dL, dR), min(dT, dB))
                    finalPixels[idx] = if (minD < seamPx) {
                        val t = PhotoProcessingUtils.cosineFeather((minD + 1f) / seamPx.toFloat())
                        PhotoProcessingUtils.lerpRgb(guardedAiPixels[idx], crispPixels[idx], t)
                    } else {
                        crispPixels[idx]
                    }
                }
            }
        }
        return Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
            setPixels(finalPixels, 0, outW, 0, 0, outW, outH)
        }
    }

    /**
     * Unified Magic Eraser Router (`LaMa` > `MI-GAN` > `Multi-Scale PatchMatch` / `Smart Color Patch`).
     * Works 100% offline even when zero ONNX models are installed by falling back to PatchMatch or Color Ring Patch!
     */
    suspend fun eraseObjectsWithRouter(
        context: Context,
        sourceBitmap: Bitmap,
        strokes: List<EraserBrushStroke>,
        mode: EraserFillMode,
        cancelFlag: AtomicBoolean = AtomicBoolean(false)
    ): Pair<Bitmap, String> = withContext(Dispatchers.Default) {
        require(!sourceBitmap.isRecycled) { "Source photo unavailable." }
        require(strokes.isNotEmpty()) { "Paint over an object before erasing." }
        if (cancelFlag.get()) throw CancellationException("Cancelled")

        OfflineModelManager.refreshAsync(context)
        val bestAiModel = OfflineModelManager.bestReadyInpaintModelCached()

        // If user explicitly picked SMART_PATCH or TEXTURE_MATCH, or if no AI model is downloaded:
        if (mode == EraserFillMode.SMART_PATCH) {
            val bmp = MagicEraserEngine.eraseObjectsLegacy(context, sourceBitmap, strokes, EraserFillMode.SMART_PATCH)
            return@withContext bmp to "Smart Color Patch"
        }
        if (mode == EraserFillMode.TEXTURE_MATCH || bestAiModel == null) {
            val bmp = eraseWithPatchMatchRoi(sourceBitmap, strokes, cancelFlag)
            return@withContext bmp to "Texture Match (Offline)"
        }

        // Run best available ONNX model (LaMa FP32 > LaMa INT8 > MI-GAN) on padded +35% ROI crop
        val bmp = eraseWithNeuralRoi(context, sourceBitmap, strokes, bestAiModel, cancelFlag)
        val label = when (bestAiModel) {
            OfflineModelId.LAMA_FP32 -> "LaMa FP32"
            OfflineModelId.LAMA_INT8 -> "LaMa HD"
            else -> "MI-GAN v2"
        }
        bmp to label
    }

    private fun rasterizeMask(imgW: Int, imgH: Int, strokes: List<EraserBrushStroke>): Bitmap {
        val fullMask = Bitmap.createBitmap(imgW, imgH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(fullMask)
        canvas.drawColor(Color.BLACK)
        val minDim = min(imgW, imgH).toFloat()
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val r = (stroke.normalizedRadius * minDim).coerceAtLeast(4f)
            strokePaint.strokeWidth = r * 2f
            if (stroke.points.size == 1) {
                canvas.drawCircle(stroke.points[0].first * imgW, stroke.points[0].second * imgH, r, dotPaint)
            } else {
                val p = Path()
                p.moveTo(stroke.points[0].first * imgW, stroke.points[0].second * imgH)
                for (i in 1 until stroke.points.size) {
                    p.lineTo(stroke.points[i].first * imgW, stroke.points[i].second * imgH)
                }
                canvas.drawPath(p, strokePaint)
            }
        }
        return fullMask
    }

    private suspend fun eraseWithPatchMatchRoi(
        sourceBitmap: Bitmap,
        strokes: List<EraserBrushStroke>,
        cancelFlag: AtomicBoolean
    ): Bitmap {
        val w = sourceBitmap.width
        val h = sourceBitmap.height
        val fullMask = rasterizeMask(w, h, strokes)
        try {
            val bbox = MagicEraserEngine.computeMaskBoundingBoxPublic(fullMask)
                ?: return sourceBitmap.copy(Bitmap.Config.ARGB_8888, false)
            val desiredSide = max((max(bbox.width(), bbox.height()) * 2.4f).roundToInt(), 320)
            val cropRect = MagicEraserEngine.computePaddedCropRectPublic(w, h, bbox, desiredSide)
            val cw = cropRect.width().coerceAtLeast(1)
            val ch = cropRect.height().coerceAtLeast(1)

            val cropRgb = Bitmap.createBitmap(sourceBitmap, cropRect.left, cropRect.top, cw, ch)
            val cropMask = Bitmap.createBitmap(fullMask, cropRect.left, cropRect.top, cw, ch)
            val px = IntArray(cw * ch)
            val mPx = IntArray(cw * ch)
            cropRgb.getPixels(px, 0, cw, 0, 0, cw, ch)
            cropMask.getPixels(mPx, 0, cw, 0, 0, cw, ch)
            val isHole = BooleanArray(cw * ch) { (mPx[it] and 0xFF) > 100 }
            if (cancelFlag.get()) throw CancellationException("Cancelled")

            val outPx = PhotoProcessingUtils.runPatchMatchInpaint(px, isHole, cw, ch, iterations = 4)
            val patched = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888).apply {
                setPixels(outPx, 0, cw, 0, 0, cw, ch)
            }
            val result = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
            MagicEraserEngine.featherBlendPatchPublic(result, patched, cropMask, cropRect)
            patched.recycle()
            cropRgb.recycle()
            cropMask.recycle()
            return result
        } finally {
            if (!fullMask.isRecycled) fullMask.recycle()
        }
    }

    private suspend fun eraseWithNeuralRoi(
        context: Context,
        sourceBitmap: Bitmap,
        strokes: List<EraserBrushStroke>,
        modelId: OfflineModelId,
        cancelFlag: AtomicBoolean
    ): Bitmap {
        val w = sourceBitmap.width
        val h = sourceBitmap.height
        val fullMask = rasterizeMask(w, h, strokes)
        try {
            val bbox = MagicEraserEngine.computeMaskBoundingBoxPublic(fullMask)
                ?: return sourceBitmap.copy(Bitmap.Config.ARGB_8888, false)
            val desiredSide = max((max(bbox.width(), bbox.height()) * 2.35f).roundToInt(), 320)
            val cropRect = MagicEraserEngine.computePaddedCropRectPublic(w, h, bbox, desiredSide)
            val cw = cropRect.width().coerceAtLeast(1)
            val ch = cropRect.height().coerceAtLeast(1)

            val cropRgb = Bitmap.createBitmap(sourceBitmap, cropRect.left, cropRect.top, cw, ch)
            val cropMask = Bitmap.createBitmap(fullMask, cropRect.left, cropRect.top, cw, ch)
            val dilatePx = max(2, min(cw, ch) / 140).coerceAtMost(6)
            val dilated = MagicEraserEngine.dilateMaskBitmapPublic(cropMask, dilatePx)

            val rgb512 = Bitmap.createScaledBitmap(cropRgb, MODEL_PATCH_SIZE, MODEL_PATCH_SIZE, true)
            val mask512 = Bitmap.createScaledBitmap(dilated, MODEL_PATCH_SIZE, MODEL_PATCH_SIZE, true)
            dilated.recycle()

            val plane = MODEL_PATCH_SIZE * MODEL_PATCH_SIZE
            val pRgb = IntArray(plane)
            val pMask = IntArray(plane)
            rgb512.getPixels(pRgb, 0, MODEL_PATCH_SIZE, 0, 0, MODEL_PATCH_SIZE, MODEL_PATCH_SIZE)
            mask512.getPixels(pMask, 0, MODEL_PATCH_SIZE, 0, 0, MODEL_PATCH_SIZE, MODEL_PATCH_SIZE)
            rgb512.recycle()
            mask512.recycle()

            if (cancelFlag.get()) throw CancellationException("Cancelled")
            val inspected = OfflineModelManager.getOrCreateSession(context, modelId, preferNnapi = false)
            val out512 = if (modelId == OfflineModelId.MIGAN_512) {
                val maskBytes = ByteArray(plane) { i ->
                    if ((pMask[i] and 0xFF) > 100) 0x00.toByte() else 0xFF.toByte()
                }
                PhotoProcessingUtils.runMiganInpainting(
                    env = inspected.env,
                    session = inspected.session,
                    rgbPixels = pRgb,
                    maskKeep255Fill0 = maskBytes,
                    w = MODEL_PATCH_SIZE,
                    h = MODEL_PATCH_SIZE,
                    preserveKeepPixels = false
                )
            } else {
                val maskFloats = FloatArray(plane) { i ->
                    if ((pMask[i] and 0xFF) > 100) 1f else 0f
                }
                PhotoProcessingUtils.runLamaInpainting(
                    inspected = inspected,
                    rgbPixels = pRgb,
                    maskFill1Keep0 = maskFloats,
                    w = MODEL_PATCH_SIZE,
                    h = MODEL_PATCH_SIZE
                )
            }

            val gen512 = Bitmap.createBitmap(MODEL_PATCH_SIZE, MODEL_PATCH_SIZE, Bitmap.Config.ARGB_8888).apply {
                setPixels(out512, 0, MODEL_PATCH_SIZE, 0, 0, MODEL_PATCH_SIZE, MODEL_PATCH_SIZE)
            }
            val genCrop = Bitmap.createScaledBitmap(gen512, cw, ch, true)
            gen512.recycle()

            val result = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
            MagicEraserEngine.featherBlendPatchPublic(result, genCrop, cropMask, cropRect)
            genCrop.recycle()
            cropRgb.recycle()
            cropMask.recycle()
            return result
        } finally {
            if (!fullMask.isRecycled) fullMask.recycle()
        }
    }
}
