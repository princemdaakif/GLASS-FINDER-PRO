package com.glassfinderpro.aakif

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class BlurSubjectMode(val label: String, val model: OnDeviceAiModel, val usesBundledMlKit: Boolean) {
    PERSON("PERSON", OnDeviceAiModel.MODNET_PERSON, usesBundledMlKit = true),
    PRODUCT("PRODUCT", OnDeviceAiModel.U2NETP_PRODUCT, usesBundledMlKit = false)
}

enum class BlurBackgroundMode(val label: String) {
    NONE("NONE"),
    WHITE("WHITE"),
    COLOUR("COLOUR"),
    BLUR_PHOTO("BLUR")
}

enum class BlurShadowMode(val label: String) {
    NONE("NONE"),
    SOFT("SOFT"),
    STRONG("STRONG")
}

enum class RefineBrushTool(val label: String) {
    NONE("PAN/ZOOM"),
    ERASE("ERASE"),
    RESTORE("RESTORE")
}

enum class RefineBrushPrecision(val label: String) {
    SMART("SMART EDGE"),
    EXACT("EXACT")
}

data class BlurBackgroundConfig(
    val subjectMode: BlurSubjectMode = BlurSubjectMode.PERSON,
    val edgeDetail: Int = 60,                      // 0..100, default 60
    val backgroundMode: BlurBackgroundMode = BlurBackgroundMode.BLUR_PHOTO,
    val backgroundColorArgb: Int = Color.parseColor("#FF5E4D"),
    val blurStrength: Float = 0.55f,               // 0f..1f
    val shadowMode: BlurShadowMode = BlurShadowMode.NONE,
    val outputFormat: ExtenderOutputFormat = ExtenderOutputFormat.PNG,
    val jpgQuality: Int = 92
)

data class BlurSegmentProgress(
    val stageName: String,
    val backendLabel: String,
    val fraction: Float
)

/**
 * Holds the resized full-resolution base AI alpha matte (0..1) and user manual brush delta overrides.
 */
class PortraitMaskBuffer(
    val width: Int,
    val height: Int,
    val baseAlpha: FloatArray,
    val manualOverride: FloatArray = FloatArray(width * height) { Float.NaN }
) {
    fun copy(): PortraitMaskBuffer {
        return PortraitMaskBuffer(
            width = width,
            height = height,
            baseAlpha = baseAlpha,
            manualOverride = manualOverride.copyOf()
        )
    }
}

/**
 * On-device Portrait / Product segmentation (MODNet & U-2-Net small),
 * edge detail refinement, smart edge-snapping brush, fast StackBlur, shadow & compositor.
 *
 * Always segments on a max-1024px working copy on Dispatchers.IO, then resizes the mask up
 * to full photo resolution, with instant cancellation and live stage reporting.
 */
object BlurBackgroundEngine {

    private const val MAX_SEGMENT_COPY_DIM = 1024

    /**
     * Generates a full-resolution [PortraitMaskBuffer] (0..1 alpha matte) for [sourceBitmap]
     * using MODNet (Person) or U-2-Net small (Product/object).
     */
    suspend fun generateSubjectMask(
        context: Context,
        sourceBitmap: Bitmap,
        subjectMode: BlurSubjectMode,
        cancelFlag: AtomicBoolean,
        onProgress: (BlurSegmentProgress) -> Unit
    ): PortraitMaskBuffer = withContext(Dispatchers.IO) {
        fun checkCancelled() {
            if (cancelFlag.get()) throw CancellationException("Segmentation cancelled")
        }

        val defaultBackend = "CPU (${OnDeviceAiModelManager.optimalCpuThreads()}T)"
        onProgress(BlurSegmentProgress("PREPARING COPY (≤1024PX)", defaultBackend, 0.1f))
        checkCancelled()

        // Segment on a copy of max 1024px to keep inference fast and memory-light
        val longest = max(sourceBitmap.width, sourceBitmap.height)
        val segCopy: Bitmap = if (longest > MAX_SEGMENT_COPY_DIM) {
            val s = MAX_SEGMENT_COPY_DIM.toFloat() / longest.toFloat()
            val cw = max(32, (sourceBitmap.width * s).roundToInt())
            val ch = max(32, (sourceBitmap.height * s).roundToInt())
            Bitmap.createScaledBitmap(sourceBitmap, cw, ch, true)
        } else {
            sourceBitmap
        }

        try {
            checkCancelled()
            val rawMaskPair = when (subjectMode) {
                BlurSubjectMode.PERSON -> {
                    try {
                        runMlKitSelfieSegmentation(segCopy, cancelFlag, onProgress)
                    } catch (e: Throwable) {
                        if (e is CancellationException) throw e
                        if (OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.MODNET_PERSON)) {
                            runModNet(context, segCopy, cancelFlag, onProgress)
                        } else {
                            throw e
                        }
                    }
                }
                BlurSubjectMode.PRODUCT -> runU2NetSmall(context, segCopy, cancelFlag, onProgress)
            }
            checkCancelled()

            onProgress(BlurSegmentProgress("RESIZING MASK", defaultBackend, 0.88f))
            val (maskW, maskH, lowResMask) = rawMaskPair
            val resized = resizeMaskBilinear(
                src = lowResMask,
                srcW = maskW,
                srcH = maskH,
                dstW = sourceBitmap.width,
                dstH = sourceBitmap.height
            )
            checkCancelled()

            // Subtle 2-3px edge feathering on person cutouts for natural hair/shoulder blending
            val finalAlpha = if (subjectMode == BlurSubjectMode.PERSON) {
                fastBlurFloatMask(resized, sourceBitmap.width, sourceBitmap.height, radius = 2)
            } else {
                resized
            }

            onProgress(BlurSegmentProgress("MASK READY", defaultBackend, 1f))
            PortraitMaskBuffer(
                width = sourceBitmap.width,
                height = sourceBitmap.height,
                baseAlpha = finalAlpha
            )
        } finally {
            if (segCopy !== sourceBitmap) {
                segCopy.recycle()
            }
        }
    }

    /**
     * Bundled 100% offline ML Kit Selfie Segmentation (`16.0.0-beta6`):
     * zero extra model download, returns raw confidence matte in `0f..1f`.
     */
    private suspend fun runMlKitSelfieSegmentation(
        segBitmap: Bitmap,
        cancelFlag: AtomicBoolean,
        onProgress: (BlurSegmentProgress) -> Unit
    ): Triple<Int, Int, FloatArray> {
        if (cancelFlag.get()) throw CancellationException("Segmentation cancelled")
        onProgress(BlurSegmentProgress("ML KIT SELFIE SEGMENTATION", "ML KIT OFFLINE", 0.42f))

        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        val segmenter = Segmentation.getClient(options)
        val inputImage = InputImage.fromBitmap(segBitmap, 0)

        return try {
            val mask = suspendCancellableCoroutine { cont ->
                segmenter.process(inputImage)
                    .addOnSuccessListener { segmentationMask ->
                        if (cont.isActive) cont.resume(segmentationMask)
                    }
                    .addOnFailureListener { e ->
                        if (cont.isActive) cont.resumeWithException(e)
                    }
                    .addOnCanceledListener {
                        cont.cancel()
                    }
            }
            if (cancelFlag.get()) throw CancellationException("Segmentation cancelled")
            onProgress(BlurSegmentProgress("REFINING CONFIDENCE MASK", "ML KIT OFFLINE", 0.78f))

            val mw = mask.width.coerceAtLeast(1)
            val mh = mask.height.coerceAtLeast(1)
            val buf = mask.buffer
            buf.rewind()
            val expected = mw * mh
            val alpha = FloatArray(expected)
            for (i in 0 until expected) {
                alpha[i] = if (buf.hasRemaining()) buf.float.coerceIn(0f, 1f) else 0f
            }
            Triple(mw, mh, alpha)
        } finally {
            try {
                segmenter.close()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * MODNet: input "input" float32 [1, 3, H, W] normalized to -1..1, H & W multiples of 32 around 512.
     * Output "output" = alpha matte in 0..1.
     */
    private suspend fun runModNet(
        context: Context,
        segBitmap: Bitmap,
        cancelFlag: AtomicBoolean,
        onProgress: (BlurSegmentProgress) -> Unit
    ): Triple<Int, Int, FloatArray> {
        val srcW = segBitmap.width.coerceAtLeast(1)
        val srcH = segBitmap.height.coerceAtLeast(1)
        val refSize = 512f
        val scale = refSize / max(srcW, srcH).toFloat()
        val inW = (((srcW * scale) / 32f).roundToInt().coerceIn(4, 16)) * 32
        val inH = (((srcH * scale) / 32f).roundToInt().coerceIn(4, 16)) * 32

        val scaled = Bitmap.createScaledBitmap(segBitmap, inW, inH, true)
        val pixels = IntArray(inW * inH)
        scaled.getPixels(pixels, 0, inW, 0, 0, inW, inH)
        if (scaled !== segBitmap) scaled.recycle()

        val planeSize = inW * inH
        val inputFloats = FloatArray(3 * planeSize)
        val gOffset = planeSize
        val bOffset = 2 * planeSize

        for (i in 0 until planeSize) {
            val px = pixels[i]
            inputFloats[i] = ((px ushr 16) and 0xFF) / 127.5f - 1.0f
            inputFloats[gOffset + i] = ((px ushr 8) and 0xFF) / 127.5f - 1.0f
            inputFloats[bOffset + i] = (px and 0xFF) / 127.5f - 1.0f
        }

        val shape = longArrayOf(1L, 3L, inH.toLong(), inW.toLong())
        val rawOut = runFloatModelWithFallback(
            context = context,
            model = OnDeviceAiModel.MODNET_PERSON,
            preferredInputName = "input",
            preferredOutputName = "output",
            inputFloats = inputFloats,
            shape = shape,
            expectedPixels = planeSize,
            probeTileSize = 256,
            cancelFlag = cancelFlag,
            onProgress = onProgress
        )

        for (i in rawOut.indices) {
            rawOut[i] = rawOut[i].coerceIn(0f, 1f)
        }
        return Triple(inW, inH, rawOut)
    }

    /**
     * U-2-Net small (u2netp.onnx): 320x320 ImageNet normalization.
     * Takes the first output as saliency mask and normalizes it 0..1.
     */
    private suspend fun runU2NetSmall(
        context: Context,
        segBitmap: Bitmap,
        cancelFlag: AtomicBoolean,
        onProgress: (BlurSegmentProgress) -> Unit
    ): Triple<Int, Int, FloatArray> {
        val inW = 320
        val inH = 320
        val scaled = Bitmap.createScaledBitmap(segBitmap, inW, inH, true)
        val pixels = IntArray(inW * inH)
        scaled.getPixels(pixels, 0, inW, 0, 0, inW, inH)
        if (scaled !== segBitmap) scaled.recycle()

        val planeSize = inW * inH
        val inputFloats = FloatArray(3 * planeSize)
        val gOffset = planeSize
        val bOffset = 2 * planeSize

        val meanR = 0.485f
        val meanG = 0.456f
        val meanB = 0.406f
        val stdR = 0.229f
        val stdG = 0.224f
        val stdB = 0.225f

        for (i in 0 until planeSize) {
            val px = pixels[i]
            inputFloats[i] = (((px ushr 16) and 0xFF) / 255f - meanR) / stdR
            inputFloats[gOffset + i] = (((px ushr 8) and 0xFF) / 255f - meanG) / stdG
            inputFloats[bOffset + i] = ((px and 0xFF) / 255f - meanB) / stdB
        }

        val shape = longArrayOf(1L, 3L, inH.toLong(), inW.toLong())
        val rawOut = runFloatModelWithFallback(
            context = context,
            model = OnDeviceAiModel.U2NETP_PRODUCT,
            preferredInputName = null,
            preferredOutputName = null,
            inputFloats = inputFloats,
            shape = shape,
            expectedPixels = planeSize,
            probeTileSize = 320,
            cancelFlag = cancelFlag,
            onProgress = onProgress
        )

        var minVal = Float.POSITIVE_INFINITY
        var maxVal = Float.NEGATIVE_INFINITY
        for (v in rawOut) {
            if (v < minVal) minVal = v
            if (v > maxVal) maxVal = v
        }
        val range = maxVal - minVal
        if (range > 1e-6f) {
            for (i in rawOut.indices) {
                rawOut[i] = ((rawOut[i] - minVal) / range).coerceIn(0f, 1f)
            }
        } else {
            for (i in rawOut.indices) {
                rawOut[i] = rawOut[i].coerceIn(0f, 1f)
            }
        }

        return Triple(inW, inH, rawOut)
    }

    private suspend fun runFloatModelWithFallback(
        context: Context,
        model: OnDeviceAiModel,
        preferredInputName: String?,
        preferredOutputName: String?,
        inputFloats: FloatArray,
        shape: LongArray,
        expectedPixels: Int,
        probeTileSize: Int,
        cancelFlag: AtomicBoolean,
        onProgress: (BlurSegmentProgress) -> Unit
    ): FloatArray {
        if (cancelFlag.get()) throw CancellationException("Segmentation cancelled")

        val loaded = OnDeviceAiModelManager.getOrCreateSession(
            context = context,
            model = model,
            tryNnapiWithOneTileTest = true,
            probeTileSize = probeTileSize,
            onStage = { stage ->
                if (!cancelFlag.get()) {
                    onProgress(BlurSegmentProgress(stage, "CPU (${OnDeviceAiModelManager.optimalCpuThreads()}T)", 0.35f))
                }
            }
        )
        if (cancelFlag.get()) throw CancellationException("Segmentation cancelled")

        onProgress(
            BlurSegmentProgress(
                stageName = if (model == OnDeviceAiModel.MODNET_PERSON) "DETECTING PERSON" else "DETECTING OBJECT",
                backendLabel = loaded.backendLabel,
                fraction = 0.62f
            )
        )

        return try {
            executeSingleFloatOutput(
                env = loaded.env,
                session = loaded.session,
                preferredInputName = preferredInputName,
                preferredOutputName = preferredOutputName,
                inputFloats = inputFloats,
                shape = shape,
                expectedPixels = expectedPixels
            )
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            val cpuLoaded = OnDeviceAiModelManager.recreateCpuSession(context, model)
            if (cancelFlag.get()) throw CancellationException("Segmentation cancelled")
            onProgress(
                BlurSegmentProgress(
                    stageName = "RUNNING ON CPU",
                    backendLabel = cpuLoaded.backendLabel,
                    fraction = 0.72f
                )
            )
            executeSingleFloatOutput(
                env = cpuLoaded.env,
                session = cpuLoaded.session,
                preferredInputName = preferredInputName,
                preferredOutputName = preferredOutputName,
                inputFloats = inputFloats,
                shape = shape,
                expectedPixels = expectedPixels
            )
        }
    }

    private fun executeSingleFloatOutput(
        env: OrtEnvironment,
        session: OrtSession,
        preferredInputName: String?,
        preferredOutputName: String?,
        inputFloats: FloatArray,
        shape: LongArray,
        expectedPixels: Int
    ): FloatArray {
        val inputNames = session.inputNames.toList()
        val inputName = preferredInputName?.takeIf { it in inputNames } ?: inputNames.first()
        val outputNames = session.outputNames.toList()
        val targetOutName = preferredOutputName?.takeIf { it in outputNames } ?: outputNames.first()

        OnnxTensor.createTensor(env, FloatBuffer.wrap(inputFloats), shape).use { tensor ->
            session.run(mapOf(inputName to tensor), setOf(targetOutName)).use { results ->
                val outTensor = results[0] as OnnxTensor
                val fb = outTensor.floatBuffer
                val result = FloatArray(expectedPixels)
                if (fb != null && fb.remaining() >= expectedPixels) {
                    fb.get(result, 0, expectedPixels)
                    return result
                }
                val value = outTensor.value
                flattenFloatArray(value, result)
                return result
            }
        }
    }

    private fun flattenFloatArray(src: Any?, dst: FloatArray): Int {
        var idx = 0
        fun visit(obj: Any?) {
            if (idx >= dst.size || obj == null) return
            when (obj) {
                is FloatArray -> {
                    val toCopy = min(obj.size, dst.size - idx)
                    System.arraycopy(obj, 0, dst, idx, toCopy)
                    idx += toCopy
                }
                is Array<*> -> {
                    for (item in obj) {
                        if (idx >= dst.size) break
                        visit(item)
                    }
                }
            }
        }
        visit(src)
        return idx
    }

    private fun resizeMaskBilinear(
        src: FloatArray,
        srcW: Int,
        srcH: Int,
        dstW: Int,
        dstH: Int
    ): FloatArray {
        if (srcW == dstW && srcH == dstH) return src.copyOf()
        val dst = FloatArray(dstW * dstH)
        val scaleX = srcW.toFloat() / dstW.toFloat()
        val scaleY = srcH.toFloat() / dstH.toFloat()

        for (y in 0 until dstH) {
            val fy = ((y + 0.5f) * scaleY - 0.5f).coerceIn(0f, (srcH - 1).toFloat())
            val y0 = fy.toInt()
            val y1 = min(y0 + 1, srcH - 1)
            val wy = fy - y0
            val row0 = y0 * srcW
            val row1 = y1 * srcW
            val dstRow = y * dstW

            for (x in 0 until dstW) {
                val fx = ((x + 0.5f) * scaleX - 0.5f).coerceIn(0f, (srcW - 1).toFloat())
                val x0 = fx.toInt()
                val x1 = min(x0 + 1, srcW - 1)
                val wx = fx - x0

                val v00 = src[row0 + x0]
                val v10 = src[row0 + x1]
                val v01 = src[row1 + x0]
                val v11 = src[row1 + x1]

                val top = v00 + (v10 - v00) * wx
                val bottom = v01 + (v11 - v01) * wx
                dst[dstRow + x] = (top + (bottom - top) * wy).coerceIn(0f, 1f)
            }
        }
        return dst
    }

    /**
     * Applies an Erase or Restore brush stroke directly to [maskBuffer.manualOverride].
     */
    fun applyBrushStroke(
        sourcePixels: IntArray,
        width: Int,
        height: Int,
        maskBuffer: PortraitMaskBuffer,
        centerX: Float,
        centerY: Float,
        radiusPx: Float,
        isRestore: Boolean,
        precision: RefineBrushPrecision,
        edgeDetail: Int
    ) {
        val rInt = radiusPx.roundToInt().coerceAtLeast(2)
        val cx = centerX.roundToInt().coerceIn(0, width - 1)
        val cy = centerY.roundToInt().coerceIn(0, height - 1)
        val targetAlpha = if (isRestore) 1f else 0f

        val centerPx = sourcePixels[cy * width + cx]
        val cR = (centerPx ushr 16) and 0xFF
        val cG = (centerPx ushr 8) and 0xFF
        val cB = centerPx and 0xFF

        val sigma = (62f - (edgeDetail.coerceIn(0, 100) * 0.36f)).coerceIn(22f, 65f)
        val twoSigmaSq = 2f * sigma * sigma

        val minX = max(0, cx - rInt)
        val maxX = min(width - 1, cx + rInt)
        val minY = max(0, cy - rInt)
        val maxY = min(height - 1, cy + rInt)
        val rSq = (rInt * rInt).toFloat().coerceAtLeast(1f)

        for (y in minY..maxY) {
            val dy = (y - cy).toFloat()
            val rowBase = y * width
            for (x in minX..maxX) {
                val dx = (x - cx).toFloat()
                val distSq = dx * dx + dy * dy
                if (distSq > rSq) continue

                val distNorm = sqrt(distSq / rSq)
                val idx = rowBase + x
                val current = if (!maskBuffer.manualOverride[idx].isNaN()) {
                    maskBuffer.manualOverride[idx]
                } else {
                    maskBuffer.baseAlpha[idx]
                }

                val strength = if (precision == RefineBrushPrecision.EXACT) {
                    if (distNorm < 0.8f) 1f else ((1f - distNorm) / 0.2f).coerceIn(0f, 1f)
                } else {
                    val px = sourcePixels[idx]
                    val dr = ((px ushr 16) and 0xFF) - cR
                    val dg = ((px ushr 8) and 0xFF) - cG
                    val db = (px and 0xFF) - cB
                    val colorDistSq = (dr * dr + dg * dg + db * db).toFloat()
                    val colorWeight = exp(-colorDistSq / twoSigmaSq)
                    val spatialWeight = (1f - distNorm * distNorm).coerceIn(0f, 1f)
                    (colorWeight * spatialWeight * 1.15f).coerceIn(0f, 1f)
                }

                if (strength > 0.02f) {
                    val blended = current + (targetAlpha - current) * strength
                    maskBuffer.manualOverride[idx] = blended.coerceIn(0f, 1f)
                }
            }
        }
    }

    /**
     * Post-processes the cached [maskBuffer] on Dispatchers.Default (never re-runs AI).
     */
    suspend fun renderComposite(
        sourceBitmap: Bitmap,
        sourcePixels: IntArray,
        maskBuffer: PortraitMaskBuffer,
        config: BlurBackgroundConfig,
        reusableOutput: Bitmap? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        currentCoroutineContext().ensureActive()
        val w = sourceBitmap.width
        val h = sourceBitmap.height
        val size = w * h

        val effectiveAlpha = buildRefinedAlpha(maskBuffer, config.edgeDetail)
        currentCoroutineContext().ensureActive()

        val bgPixels: IntArray? = when (config.backgroundMode) {
            BlurBackgroundMode.BLUR_PHOTO -> {
                val maxDim = max(w, h)
                val radius = (2 + (config.blurStrength.coerceIn(0f, 1f) * (maxDim * 0.032f)).roundToInt())
                    .coerceIn(2, 60)
                createBlurredBackgroundPixels(sourcePixels, effectiveAlpha, w, h, radius)
            }
            else -> null
        }
        currentCoroutineContext().ensureActive()

        val shadowAlpha: FloatArray? = when (config.shadowMode) {
            BlurShadowMode.NONE -> null
            BlurShadowMode.SOFT -> createShadowMask(
                alpha = effectiveAlpha,
                w = w,
                h = h,
                offsetY = max(4, (h * 0.016f).roundToInt()),
                blurRadius = max(8, (max(w, h) * 0.026f).roundToInt()),
                opacity = 0.38f
            )
            BlurShadowMode.STRONG -> createShadowMask(
                alpha = effectiveAlpha,
                w = w,
                h = h,
                offsetY = max(6, (h * 0.022f).roundToInt()),
                blurRadius = max(4, (max(w, h) * 0.012f).roundToInt()),
                opacity = 0.68f
            )
        }
        currentCoroutineContext().ensureActive()

        val outPixels = IntArray(size)
        val solidBgArgb = when (config.backgroundMode) {
            BlurBackgroundMode.WHITE -> Color.WHITE
            BlurBackgroundMode.COLOUR -> config.backgroundColorArgb or (0xFF shl 24)
            else -> 0
        }
        val solidBgR = (solidBgArgb ushr 16) and 0xFF
        val solidBgG = (solidBgArgb ushr 8) and 0xFF
        val solidBgB = solidBgArgb and 0xFF

        for (i in 0 until size) {
            val fgA = effectiveAlpha[i]
            val fgPx = sourcePixels[i]
            val fgR = (fgPx ushr 16) and 0xFF
            val fgG = (fgPx ushr 8) and 0xFF
            val fgB = fgPx and 0xFF
            val shA = shadowAlpha?.get(i) ?: 0f

            if (config.backgroundMode == BlurBackgroundMode.NONE) {
                val outA = (fgA + shA * (1f - fgA)).coerceIn(0f, 1f)
                if (outA <= 0.002f) {
                    outPixels[i] = 0x00000000
                } else {
                    val r = ((fgR * fgA) / outA).roundToInt().coerceIn(0, 255)
                    val g = ((fgG * fgA) / outA).roundToInt().coerceIn(0, 255)
                    val b = ((fgB * fgA) / outA).roundToInt().coerceIn(0, 255)
                    val a = (outA * 255f).roundToInt().coerceIn(0, 255)
                    outPixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            } else {
                var bgR: Float
                var bgG: Float
                var bgB: Float
                if (bgPixels != null) {
                    val bpx = bgPixels[i]
                    bgR = ((bpx ushr 16) and 0xFF).toFloat()
                    bgG = ((bpx ushr 8) and 0xFF).toFloat()
                    bgB = (bpx and 0xFF).toFloat()
                } else {
                    bgR = solidBgR.toFloat()
                    bgG = solidBgG.toFloat()
                    bgB = solidBgB.toFloat()
                }

                if (shA > 0.001f) {
                    val darken = 1f - shA
                    bgR *= darken
                    bgG *= darken
                    bgB *= darken
                }

                val invA = 1f - fgA
                val outR = (fgR * fgA + bgR * invA).roundToInt().coerceIn(0, 255)
                val outG = (fgG * fgA + bgG * invA).roundToInt().coerceIn(0, 255)
                val outB = (fgB * fgA + bgB * invA).roundToInt().coerceIn(0, 255)
                outPixels[i] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }

        val outBitmap = if (
            reusableOutput != null &&
            !reusableOutput.isRecycled &&
            reusableOutput.isMutable &&
            reusableOutput.width == w &&
            reusableOutput.height == h &&
            reusableOutput.config == Bitmap.Config.ARGB_8888
        ) {
            reusableOutput
        } else {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }
        outBitmap.setPixels(outPixels, 0, w, 0, 0, w, h)
        outBitmap
    }

    /**
     * Scales a preview-resolution [PortraitMaskBuffer] (including any manual erase/restore edits)
     * up to the full-resolution photo size on Dispatchers.Default for crisp final export.
     */
    suspend fun scaleMaskBuffer(
        mask: PortraitMaskBuffer,
        targetW: Int,
        targetH: Int
    ): PortraitMaskBuffer = withContext(Dispatchers.Default) {
        if (mask.width == targetW && mask.height == targetH) return@withContext mask
        val scaledBase = resizeMaskBilinear(mask.baseAlpha, mask.width, mask.height, targetW, targetH)
        val scaledManual = FloatArray(targetW * targetH) { Float.NaN }
        val sx = mask.width.toFloat() / targetW.toFloat()
        val sy = mask.height.toFloat() / targetH.toFloat()
        for (y in 0 until targetH) {
            val srcY = (y * sy).toInt().coerceIn(0, mask.height - 1)
            val srcRow = srcY * mask.width
            val dstRow = y * targetW
            for (x in 0 until targetW) {
                val srcX = (x * sx).toInt().coerceIn(0, mask.width - 1)
                val v = mask.manualOverride[srcRow + srcX]
                if (!v.isNaN()) {
                    scaledManual[dstRow + x] = v
                }
            }
        }
        PortraitMaskBuffer(targetW, targetH, scaledBase, scaledManual)
    }

    private fun buildRefinedAlpha(maskBuffer: PortraitMaskBuffer, edgeDetail: Int): FloatArray {
        val w = maskBuffer.width
        val h = maskBuffer.height
        val size = w * h
        val detail = edgeDetail.coerceIn(0, 100) / 100f

        val lowCut = (0.04f + detail * 0.24f).coerceIn(0.02f, 0.34f)
        val highCut = (0.96f - detail * 0.24f).coerceIn(0.66f, 0.98f)
        val span = (highCut - lowCut).coerceAtLeast(0.05f)
        val gamma = (1.22f - detail * 0.36f).coerceIn(0.82f, 1.25f)

        val out = FloatArray(size)
        for (i in 0 until size) {
            val manual = maskBuffer.manualOverride[i]
            if (!manual.isNaN()) {
                out[i] = manual.coerceIn(0f, 1f)
            } else {
                val raw = maskBuffer.baseAlpha[i].coerceIn(0f, 1f)
                val t = ((raw - lowCut) / span).coerceIn(0f, 1f)
                val smooth = t * t * (3f - 2f * t)
                out[i] = smooth.pow(gamma).coerceIn(0f, 1f)
            }
        }

        if (edgeDetail < 45) {
            val featherR = ((45 - edgeDetail) / 12).coerceIn(1, 4)
            return fastBlurFloatMask(out, w, h, featherR)
        }
        return out
    }

    private fun createBlurredBackgroundPixels(
        sourcePixels: IntArray,
        alpha: FloatArray,
        w: Int,
        h: Int,
        radius: Int
    ): IntArray {
        val scale = if (max(w, h) > 720) 2 else 1
        val sw = max(1, w / scale)
        val sh = max(1, h / scale)
        val sSize = sw * sh

        val rArr = FloatArray(sSize)
        val gArr = FloatArray(sSize)
        val bArr = FloatArray(sSize)
        val wArr = FloatArray(sSize)

        for (y in 0 until sh) {
            val sy = min(y * scale, h - 1)
            val srcRow = sy * w
            val dstRow = y * sw
            for (x in 0 until sw) {
                val sx = min(x * scale, w - 1)
                val srcIdx = srcRow + sx
                val px = sourcePixels[srcIdx]
                val bgWeight = (1f - alpha[srcIdx]).coerceAtLeast(0.08f)
                val di = dstRow + x
                rArr[di] = ((px ushr 16) and 0xFF) * bgWeight
                gArr[di] = ((px ushr 8) and 0xFF) * bgWeight
                bArr[di] = (px and 0xFF) * bgWeight
                wArr[di] = bgWeight
            }
        }

        val scaledRadius = max(1, radius / scale)
        repeat(2) {
            boxBlurFloatInPlace(rArr, sw, sh, scaledRadius)
            boxBlurFloatInPlace(gArr, sw, sh, scaledRadius)
            boxBlurFloatInPlace(bArr, sw, sh, scaledRadius)
            boxBlurFloatInPlace(wArr, sw, sh, scaledRadius)
        }

        val smallOut = IntArray(sSize)
        for (i in 0 until sSize) {
            val wt = wArr[i].coerceAtLeast(1e-4f)
            val r = (rArr[i] / wt).roundToInt().coerceIn(0, 255)
            val g = (gArr[i] / wt).roundToInt().coerceIn(0, 255)
            val b = (bArr[i] / wt).roundToInt().coerceIn(0, 255)
            smallOut[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        if (scale == 1) return smallOut

        val smallBmp = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        smallBmp.setPixels(smallOut, 0, sw, 0, 0, sw, sh)
        val fullBmp = Bitmap.createScaledBitmap(smallBmp, w, h, true)
        smallBmp.recycle()
        val fullPixels = IntArray(w * h)
        fullBmp.getPixels(fullPixels, 0, w, 0, 0, w, h)
        fullBmp.recycle()
        return fullPixels
    }

    private fun createShadowMask(
        alpha: FloatArray,
        w: Int,
        h: Int,
        offsetY: Int,
        blurRadius: Int,
        opacity: Float
    ): FloatArray {
        val scale = if (max(w, h) > 720) 2 else 1
        val sw = max(1, w / scale)
        val sh = max(1, h / scale)
        val shifted = FloatArray(sw * sh)
        val sOffY = offsetY / scale

        for (y in 0 until sh) {
            val srcY = y - sOffY
            if (srcY < 0 || srcY >= sh) continue
            val fullY = min(srcY * scale, h - 1)
            val dstRow = y * sw
            val srcRow = fullY * w
            for (x in 0 until sw) {
                val fullX = min(x * scale, w - 1)
                shifted[dstRow + x] = alpha[srcRow + fullX]
            }
        }

        val sr = max(1, blurRadius / scale)
        repeat(2) {
            boxBlurFloatInPlace(shifted, sw, sh, sr)
        }

        val full = if (scale == 1) shifted else resizeMaskBilinear(shifted, sw, sh, w, h)
        for (i in full.indices) {
            full[i] = (full[i] * opacity).coerceIn(0f, 1f)
        }
        return full
    }

    private fun fastBlurFloatMask(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val copy = src.copyOf()
        boxBlurFloatInPlace(copy, w, h, radius)
        return copy
    }

    private fun boxBlurFloatInPlace(data: FloatArray, w: Int, h: Int, radius: Int) {
        if (radius <= 0 || w <= 1 || h <= 1) return
        val temp = FloatArray(w * h)
        val window = (2 * radius + 1).toFloat()

        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (k in -radius..radius) {
                sum += data[row + k.coerceIn(0, w - 1)]
            }
            for (x in 0 until w) {
                temp[row + x] = sum / window
                val addIdx = (x + radius + 1).coerceIn(0, w - 1)
                val subIdx = (x - radius).coerceIn(0, w - 1)
                sum += data[row + addIdx] - data[row + subIdx]
            }
        }

        for (x in 0 until w) {
            var sum = 0f
            for (k in -radius..radius) {
                sum += temp[k.coerceIn(0, h - 1) * w + x]
            }
            for (y in 0 until h) {
                data[y * w + x] = sum / window
                val addY = (y + radius + 1).coerceIn(0, h - 1)
                val subY = (y - radius).coerceIn(0, h - 1)
                sum += temp[addY * w + x] - temp[subY * w + x]
            }
        }
    }
}
