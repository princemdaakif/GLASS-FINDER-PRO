package com.glassfinderpro.aakif

import ai.onnxruntime.OnnxTensor
import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 3-Way Offline Subject Cutout Engine:
 * - Portrait (ML Kit Selfie Segmentation `16.0.0-beta6`, zero extra model)
 * - HD Hair (MODNet ONNX `[-1..1]` normalization)
 * - Object / Product (U²-Netp ONNX `320x320` ImageNet normalization + min-max)
 *
 * Applies smooth 2–4px edge alpha feathering and runs strictly on Dispatchers.IO / Default.
 */
object CutoutEngine {

    private const val MAX_SEGMENT_COPY_DIM = 1024

    suspend fun generateSubjectMask(
        context: Context,
        sourceBitmap: Bitmap,
        subjectMode: BlurSubjectMode,
        cancelFlag: AtomicBoolean,
        onProgress: (BlurSegmentProgress) -> Unit
    ): PortraitMaskBuffer = withContext(Dispatchers.IO) {
        fun checkCancel() {
            if (cancelFlag.get()) throw CancellationException("Segmentation cancelled")
        }

        val cpuLabel = "CPU (${OnDeviceAiModelManager.optimalCpuThreads()}T)"
        onProgress(BlurSegmentProgress("PREPARING CUTOUT...", cpuLabel, 0.12f))
        checkCancel()

        val longest = max(sourceBitmap.width, sourceBitmap.height)
        val segCopy: Bitmap = if (longest > MAX_SEGMENT_COPY_DIM) {
            val s = MAX_SEGMENT_COPY_DIM.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                sourceBitmap,
                max(32, (sourceBitmap.width * s).roundToInt()),
                max(32, (sourceBitmap.height * s).roundToInt()),
                true
            )
        } else {
            sourceBitmap
        }

        try {
            checkCancel()
            val rawTriple = when (subjectMode) {
                BlurSubjectMode.PERSON -> {
                    try {
                        runMlKitPortrait(segCopy, cancelFlag, onProgress)
                    } catch (e: Throwable) {
                        if (e is CancellationException) throw e
                        if (OfflineModelManager.isReadyCached(OfflineModelId.MODNET_CUTOUT) ||
                            OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.MODNET_PERSON)
                        ) {
                            runModNetHair(context, segCopy, cancelFlag, onProgress)
                        } else {
                            throw e
                        }
                    }
                }
                BlurSubjectMode.HD_HAIR -> runModNetHair(context, segCopy, cancelFlag, onProgress)
                BlurSubjectMode.PRODUCT -> runU2NetObject(context, segCopy, cancelFlag, onProgress)
            }
            checkCancel()

            onProgress(BlurSegmentProgress("REFINING ALPHA EDGE", cpuLabel, 0.88f))
            val (mw, mh, rawAlpha) = rawTriple
            val resized = resizeMaskBilinear(
                src = rawAlpha,
                srcW = mw,
                srcH = mh,
                dstW = sourceBitmap.width,
                dstH = sourceBitmap.height
            )
            checkCancel()

            // Smooth 2-4px edge alpha feathering for crisp natural blends
            val featherRadius = if (subjectMode == BlurSubjectMode.PRODUCT) 2 else 3
            val feathered = BlurBackgroundEngine.fastBlurFloatMaskPublic(
                src = resized,
                w = sourceBitmap.width,
                h = sourceBitmap.height,
                radius = featherRadius
            )

            onProgress(BlurSegmentProgress("CUTOUT READY", cpuLabel, 1.0f))
            PortraitMaskBuffer(
                width = sourceBitmap.width,
                height = sourceBitmap.height,
                baseAlpha = feathered
            )
        } finally {
            if (segCopy !== sourceBitmap && !segCopy.isRecycled) {
                segCopy.recycle()
            }
        }
    }

    private suspend fun runMlKitPortrait(
        segBitmap: Bitmap,
        cancelFlag: AtomicBoolean,
        onProgress: (BlurSegmentProgress) -> Unit
    ): Triple<Int, Int, FloatArray> {
        if (cancelFlag.get()) throw CancellationException("Cancelled")
        onProgress(BlurSegmentProgress("ML KIT PORTRAIT", "ML KIT OFFLINE", 0.45f))

        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .enableRawSizeMask()
            .build()
        val segmenter = Segmentation.getClient(options)
        val inputImage = InputImage.fromBitmap(segBitmap, 0)

        return try {
            val mask = suspendCancellableCoroutine { cont ->
                segmenter.process(inputImage)
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                    .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
                    .addOnCanceledListener { cont.cancel() }
            }
            if (cancelFlag.get()) throw CancellationException("Cancelled")
            onProgress(BlurSegmentProgress("REFINING PORTRAIT", "ML KIT OFFLINE", 0.78f))

            val mw = mask.width.coerceAtLeast(1)
            val mh = mask.height.coerceAtLeast(1)
            val buf = mask.buffer
            buf.rewind()
            val expected = mw * mh
            val alpha = FloatArray(expected) {
                if (buf.hasRemaining()) buf.float.coerceIn(0f, 1f) else 0f
            }
            Triple(mw, mh, alpha)
        } finally {
            try {
                segmenter.close()
            } catch (_: Throwable) {
            }
        }
    }

    private suspend fun runModNetHair(
        context: Context,
        segBitmap: Bitmap,
        cancelFlag: AtomicBoolean,
        onProgress: (BlurSegmentProgress) -> Unit
    ): Triple<Int, Int, FloatArray> {
        if (cancelFlag.get()) throw CancellationException("Cancelled")
        onProgress(BlurSegmentProgress("LOADING MODNET HAIR", "ONNX OFFLINE", 0.35f))

        if (!OfflineModelManager.isReadyCached(OfflineModelId.MODNET_CUTOUT) &&
            !OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.MODNET_PERSON)
        ) {
            val dl = OfflineModelManager.ensureModelDownloaded(context, OfflineModelId.MODNET_CUTOUT)
            if (dl.isFailure) throw IllegalStateException(dl.exceptionOrNull()?.message ?: "MODNet download failed")
        }

        val inW = 512
        val inH = 512
        val scaled = Bitmap.createScaledBitmap(segBitmap, inW, inH, true)
        val pixels = IntArray(inW * inH)
        scaled.getPixels(pixels, 0, inW, 0, 0, inW, inH)
        if (scaled !== segBitmap && !scaled.isRecycled) scaled.recycle()

        val plane = inW * inH
        val floats = FloatArray(3 * plane)
        for (i in 0 until plane) {
            val px = pixels[i]
            floats[i] = ((px ushr 16) and 0xFF) / 127.5f - 1.0f
            floats[plane + i] = ((px ushr 8) and 0xFF) / 127.5f - 1.0f
            floats[2 * plane + i] = (px and 0xFF) / 127.5f - 1.0f
        }

        val inspected = OfflineModelManager.getOrCreateSession(context, OfflineModelId.MODNET_CUTOUT, preferNnapi = false)
        onProgress(BlurSegmentProgress("CUTTING FINE HAIR", inspected.backendLabel, 0.65f))
        if (cancelFlag.get()) throw CancellationException("Cancelled")

        val inputName = inspected.session.inputNames.first()
        val outputName = inspected.session.outputNames.first()
        val shape = longArrayOf(1L, 3L, inH.toLong(), inW.toLong())

        val rawOut = OnnxTensor.createTensor(inspected.env, FloatBuffer.wrap(floats), shape).use { tensor ->
            inspected.session.run(mapOf(inputName to tensor), setOf(outputName)).use { res ->
                val outT = res[0] as OnnxTensor
                val outArr = FloatArray(plane)
                val fb = outT.floatBuffer
                if (fb != null && fb.remaining() >= plane) {
                    fb.get(outArr, 0, plane)
                } else {
                    BlurBackgroundEngine.flattenFloatArrayPublic(outT.value, outArr)
                }
                for (i in outArr.indices) outArr[i] = outArr[i].coerceIn(0f, 1f)
                outArr
            }
        }
        return Triple(inW, inH, rawOut)
    }

    private suspend fun runU2NetObject(
        context: Context,
        segBitmap: Bitmap,
        cancelFlag: AtomicBoolean,
        onProgress: (BlurSegmentProgress) -> Unit
    ): Triple<Int, Int, FloatArray> {
        if (cancelFlag.get()) throw CancellationException("Cancelled")
        onProgress(BlurSegmentProgress("LOADING U²-NETP OBJECT", "ONNX OFFLINE", 0.35f))

        if (!OfflineModelManager.isReadyCached(OfflineModelId.U2NETP_OBJECT) &&
            !OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.U2NETP_PRODUCT)
        ) {
            val dl = OfflineModelManager.ensureModelDownloaded(context, OfflineModelId.U2NETP_OBJECT)
            if (dl.isFailure) throw IllegalStateException(dl.exceptionOrNull()?.message ?: "U²-Netp download failed")
        }

        val inW = 320
        val inH = 320
        val scaled = Bitmap.createScaledBitmap(segBitmap, inW, inH, true)
        val pixels = IntArray(inW * inH)
        scaled.getPixels(pixels, 0, inW, 0, 0, inW, inH)
        if (scaled !== segBitmap && !scaled.isRecycled) scaled.recycle()

        val plane = inW * inH
        val floats = FloatArray(3 * plane)
        val meanR = 0.485f; val meanG = 0.456f; val meanB = 0.406f
        val stdR = 0.229f; val stdG = 0.224f; val stdB = 0.225f
        for (i in 0 until plane) {
            val px = pixels[i]
            floats[i] = (((px ushr 16) and 0xFF) / 255f - meanR) / stdR
            floats[plane + i] = (((px ushr 8) and 0xFF) / 255f - meanG) / stdG
            floats[2 * plane + i] = ((px and 0xFF) / 255f - meanB) / stdB
        }

        val inspected = OfflineModelManager.getOrCreateSession(context, OfflineModelId.U2NETP_OBJECT, preferNnapi = false)
        onProgress(BlurSegmentProgress("DETECTING OBJECT", inspected.backendLabel, 0.65f))
        if (cancelFlag.get()) throw CancellationException("Cancelled")

        val inputName = inspected.session.inputNames.first()
        val outputNames = inspected.session.outputNames.toList()
        val outputName = outputNames.firstOrNull { it.equals("d0", ignoreCase = true) } ?: outputNames.first()
        val shape = longArrayOf(1L, 3L, inH.toLong(), inW.toLong())

        val rawOut = OnnxTensor.createTensor(inspected.env, FloatBuffer.wrap(floats), shape).use { tensor ->
            inspected.session.run(mapOf(inputName to tensor), setOf(outputName)).use { res ->
                val outT = res[0] as OnnxTensor
                val outArr = FloatArray(plane)
                val fb = outT.floatBuffer
                if (fb != null && fb.remaining() >= plane) {
                    fb.get(outArr, 0, plane)
                } else {
                    BlurBackgroundEngine.flattenFloatArrayPublic(outT.value, outArr)
                }
                var minV = Float.POSITIVE_INFINITY
                var maxV = Float.NEGATIVE_INFINITY
                for (v in outArr) {
                    if (v < minV) minV = v
                    if (v > maxV) maxV = v
                }
                val span = maxV - minV
                if (span > 1e-6f) {
                    for (i in outArr.indices) outArr[i] = ((outArr[i] - minV) / span).coerceIn(0f, 1f)
                } else {
                    for (i in outArr.indices) outArr[i] = outArr[i].coerceIn(0f, 1f)
                }
                outArr
            }
        }
        return Triple(inW, inH, rawOut)
    }

    private fun resizeMaskBilinear(src: FloatArray, srcW: Int, srcH: Int, dstW: Int, dstH: Int): FloatArray {
        if (srcW == dstW && srcH == dstH) return src.copyOf()
        val dst = FloatArray(dstW * dstH)
        val scaleX = srcW.toFloat() / dstW.toFloat()
        val scaleY = srcH.toFloat() / dstH.toFloat()
        for (y in 0 until dstH) {
            val fy = ((y + 0.5f) * scaleY - 0.5f).coerceIn(0f, (srcH - 1).toFloat())
            val y0 = fy.toInt()
            val y1 = min(y0 + 1, srcH - 1)
            val wy = fy - y0
            val r0 = y0 * srcW
            val r1 = y1 * srcW
            val dr = y * dstW
            for (x in 0 until dstW) {
                val fx = ((x + 0.5f) * scaleX - 0.5f).coerceIn(0f, (srcW - 1).toFloat())
                val x0 = fx.toInt()
                val x1 = min(x0 + 1, srcW - 1)
                val wx = fx - x0
                val top = src[r0 + x0] + (src[r0 + x1] - src[r0 + x0]) * wx
                val bot = src[r1 + x0] + (src[r1 + x1] - src[r1 + x0]) * wx
                dst[dr + x] = (top + (bot - top) * wy).coerceIn(0f, 1f)
            }
        }
        return dst
    }
}
