package com.glassfinderpro.aakif

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class UpscaleFactor(val factor: Int, val label: String) {
    X2(2, "2X"),
    X4(4, "4X")
}

data class UpscalerConfig(
    val scale: UpscaleFactor = UpscaleFactor.X2,
    val fastModeFor2x: Boolean = true, // Default ON for 2x: halve photo -> run x4
    val enableSharpness: Boolean = false,
    val enableDenoise: Boolean = false,
    val export300Dpi: Boolean = false,
    val outputFormat: ExtenderOutputFormat = ExtenderOutputFormat.PNG,
    val jpgQuality: Int = 92
)

data class UpscalerTargetInfo(
    val inputW: Int,
    val inputH: Int,
    val outputW: Int,
    val outputH: Int,
    val effectiveFast2x: Boolean,
    val wasCappedToMaxSide: Boolean,
    val estimatedTiles: Int
)

data class UpscaleProgress(
    val stageName: String,
    val completedTiles: Int,
    val totalTiles: Int,
    val fraction: Float,
    val backendLabel: String,
    val lastTileCompletedAtMs: Long,
    val etaSeconds: Long?
)

/**
 * High-speed, memory-safe Real-ESRGAN x4 tiled upscaler.
 *
 * Guarantees:
 * - Always runs strictly on Dispatchers.IO / Dispatchers.Default background threads (never UI).
 * - Always tiles with 128px tiles and 16px overlap (feathered linear blend) — never a full-photo pass.
 * - Reuses tile input/output buffers across all tiles to avoid GC stalls and OOM.
 * - Checks [cancelFlag] before and after every tile for instant cancellation and memory release.
 * - Fast mode (default for 2x): halves source photo then runs x4 -> exact 2x output with 4x fewer tiles.
 * - 4x stays full quality (capped at ~16 MP).
 */
object ImageUpscalerEngine {

    const val MAX_OUTPUT_SIDE = 4096
    const val DEFAULT_TILE_SIZE = 128
    const val DEFAULT_TILE_OVERLAP = 16
    private const val MODEL_NATIVE_SCALE = 4

    /**
     * Computes exact working input size, final output size (longest side capped at 4096px),
     * and accurate initial tile count for 128px tiles with 16px overlap.
     */
    fun computeTargetDimensions(
        srcW: Int,
        srcH: Int,
        scale: UpscaleFactor,
        fastModeFor2x: Boolean
    ): UpscalerTargetInfo {
        val rawOutW = srcW.toLong() * scale.factor
        val rawOutH = srcH.toLong() * scale.factor
        val rawLongest = max(rawOutW, rawOutH)

        val cappedBaseW: Int
        val cappedBaseH: Int
        val wasCapped: Boolean

        if (rawLongest <= MAX_OUTPUT_SIDE) {
            cappedBaseW = srcW
            cappedBaseH = srcH
            wasCapped = false
        } else {
            val ratio = MAX_OUTPUT_SIDE.toDouble() / rawLongest.toDouble()
            cappedBaseW = max(32, (srcW * ratio).roundToInt())
            cappedBaseH = max(32, (srcH * ratio).roundToInt())
            wasCapped = true
        }

        val effectiveFast2x = (scale == UpscaleFactor.X2 && fastModeFor2x)
        // In Fast 2x mode, halve the input and run native x4 (4x fewer tiles, exact 2x final size!)
        val workInW = if (effectiveFast2x) max(32, (cappedBaseW / 2f).roundToInt()) else cappedBaseW
        val workInH = if (effectiveFast2x) max(32, (cappedBaseH / 2f).roundToInt()) else cappedBaseH

        val finalOutW = if (effectiveFast2x) workInW * MODEL_NATIVE_SCALE else cappedBaseW * scale.factor
        val finalOutH = if (effectiveFast2x) workInH * MODEL_NATIVE_SCALE else cappedBaseH * scale.factor

        val step = DEFAULT_TILE_SIZE - DEFAULT_TILE_OVERLAP
        val tilesX = buildTileStarts(workInW, DEFAULT_TILE_SIZE, step).size
        val tilesY = buildTileStarts(workInH, DEFAULT_TILE_SIZE, step).size

        return UpscalerTargetInfo(
            inputW = workInW,
            inputH = workInH,
            outputW = finalOutW,
            outputH = finalOutH,
            effectiveFast2x = effectiveFast2x,
            wasCappedToMaxSide = wasCapped,
            estimatedTiles = max(1, tilesX * tilesY)
        )
    }

    /**
     * Runs Real-ESRGAN x4 on [sourceBitmap] in 128px tiles with 16px feathered overlap,
     * followed by optional edge-preserving denoise and unsharp mask sharpening.
     * Respects [cancelFlag] immediately between every stage and every tile.
     */
    suspend fun upscaleImage(
        context: Context,
        sourceBitmap: Bitmap,
        scale: UpscaleFactor,
        fastModeFor2x: Boolean,
        enableSharpness: Boolean = false,
        enableDenoise: Boolean = false,
        cancelFlag: AtomicBoolean,
        onProgress: (UpscaleProgress) -> Unit
    ): Bitmap = withContext(Dispatchers.IO) {
        val targetInfo = computeTargetDimensions(sourceBitmap.width, sourceBitmap.height, scale, fastModeFor2x)
        val runStartMs = System.currentTimeMillis()
        var lastTileMs = runStartMs
        val initialTiles = targetInfo.estimatedTiles

        fun checkCancelled() {
            if (cancelFlag.get()) throw CancellationException("Upscale cancelled by user")
        }

        onProgress(
            UpscaleProgress(
                stageName = "PREPARING PHOTO",
                completedTiles = 0,
                totalTiles = initialTiles,
                fraction = 0f,
                backendLabel = "CPU (${OnDeviceAiModelManager.optimalCpuThreads()}T)",
                lastTileCompletedAtMs = lastTileMs,
                etaSeconds = null
            )
        )
        checkCancelled()

        val workingBitmap = if (targetInfo.inputW != sourceBitmap.width || targetInfo.inputH != sourceBitmap.height) {
            Bitmap.createScaledBitmap(sourceBitmap, targetInfo.inputW, targetInfo.inputH, true)
        } else {
            sourceBitmap
        }

        val srcW = workingBitmap.width
        val srcH = workingBitmap.height
        val srcPixels = IntArray(srcW * srcH)
        workingBitmap.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)
        if (workingBitmap !== sourceBitmap) workingBitmap.recycle()

        checkCancelled()

        val useCompactV3 = OfflineModelManager.findExistingValidFileOnDisk(
            context,
            OfflineModelId.REALESR_X4V3
        ) != null
        var loaded = if (useCompactV3) {
            val inspected = OfflineModelManager.getOrCreateSession(
                context = context,
                model = OfflineModelId.REALESR_X4V3,
                preferNnapi = false
            )
            LoadedOrtSession(
                env = inspected.env,
                session = inspected.session,
                backendLabel = inspected.backendLabel,
                isNnapi = false
            )
        } else {
            OnDeviceAiModelManager.getOrCreateSession(
                context = context,
                model = OnDeviceAiModel.REALESRGAN_X4,
                tryNnapiWithOneTileTest = true,
                probeTileSize = DEFAULT_TILE_SIZE,
                onStage = { stage ->
                    if (!cancelFlag.get()) {
                        onProgress(
                            UpscaleProgress(
                                stageName = stage,
                                completedTiles = 0,
                                totalTiles = initialTiles,
                                fraction = 0f,
                                backendLabel = if (stage.contains("GPU")) "TESTING NNAPI" else "CPU (${OnDeviceAiModelManager.optimalCpuThreads()}T)",
                                lastTileCompletedAtMs = lastTileMs,
                                etaSeconds = null
                            )
                        )
                    }
                }
            )
        }
        checkCancelled()

        val inputName = loaded.session.inputNames.first()
        val inputMeta = loaded.session.inputInfo[inputName]?.info as? TensorInfo
        val inputShape = inputMeta?.shape ?: longArrayOf(1L, 3L, -1L, -1L)
        val inputType = inputMeta?.type ?: OnnxJavaType.FLOAT

        val isNhwc = inputShape.size == 4 && inputShape[3] == 3L && inputShape[1] != 3L
        val fixedH = if (inputShape.size == 4) (if (isNhwc) inputShape[1] else inputShape[2]).toInt() else -1
        val fixedW = if (inputShape.size == 4) (if (isNhwc) inputShape[2] else inputShape[3]).toInt() else -1

        // Always tile at 128px (respecting model fixed dim only if model graph requires an exact static dim)
        val tileW = if (fixedW > 0) fixedW else DEFAULT_TILE_SIZE
        val tileH = if (fixedH > 0) fixedH else DEFAULT_TILE_SIZE

        // 16px overlap (clamped safely if fixed tile is unusually tiny)
        val overlapInX = if (srcW > tileW) min(DEFAULT_TILE_OVERLAP, max(4, tileW / 4)) else 0
        val overlapInY = if (srcH > tileH) min(DEFAULT_TILE_OVERLAP, max(4, tileH / 4)) else 0

        val stepX = max(1, tileW - overlapInX)
        val stepY = max(1, tileH - overlapInY)

        val tileStartsX = buildTileStarts(srcW, tileW, stepX)
        val tileStartsY = buildTileStarts(srcH, tileH, stepY)
        val totalTiles = tileStartsX.size * tileStartsY.size

        // In Fast 2x mode we already halved the input, so the x4 output IS the final 2x image directly!
        val needHalfDownscale = (scale == UpscaleFactor.X2 && !targetInfo.effectiveFast2x)
        val tileOutputScale = if (needHalfDownscale) 2 else MODEL_NATIVE_SCALE
        val outW = srcW * tileOutputScale
        val outH = srcH * tileOutputScale
        val tileOutW = tileW * tileOutputScale
        val tileOutH = tileH * tileOutputScale

        val outPixels = IntArray(outW * outH)
        val rowStrip = IntArray(outW * tileOutH)

        // Reusable per-tile buffers (allocated ONCE and reused for every tile -> zero GC thrash)
        val planeSize = tileW * tileH
        val tileInPixels = IntArray(planeSize)
        val reusableFloatInput = if (inputType != OnnxJavaType.UINT8) FloatArray(3 * planeSize) else null
        val reusableByteInput = if (inputType == OnnxJavaType.UINT8) ByteBuffer.allocateDirect(3 * planeSize) else null
        val reusableX4Pixels = IntArray((tileW * MODEL_NATIVE_SCALE) * (tileH * MODEL_NATIVE_SCALE))
        val reusableHalfPixels = if (needHalfDownscale) IntArray(tileOutW * tileOutH) else null

        val tileTensorShape = if (isNhwc) {
            longArrayOf(1L, tileH.toLong(), tileW.toLong(), 3L)
        } else {
            longArrayOf(1L, 3L, tileH.toLong(), tileW.toLong())
        }

        var completedTiles = 0
        val tilingStartMs = System.currentTimeMillis()
        lastTileMs = tilingStartMs
        var switchedToCpu = !loaded.isNnapi

        onProgress(
            UpscaleProgress(
                stageName = "UPSCALING TILES",
                completedTiles = 0,
                totalTiles = totalTiles,
                fraction = 0f,
                backendLabel = loaded.backendLabel,
                lastTileCompletedAtMs = lastTileMs,
                etaSeconds = null
            )
        )

        for (rowIdx in tileStartsY.indices) {
            val inY0 = tileStartsY[rowIdx]
            val outY0 = inY0 * tileOutputScale
            val prevRowEndOutY = if (rowIdx > 0) (tileStartsY[rowIdx - 1] + tileH) * tileOutputScale else outY0
            val overlapOutY = (prevRowEndOutY - outY0).coerceAtLeast(0)
            val validRowOutH = min(tileOutH, outH - outY0)

            for (colIdx in tileStartsX.indices) {
                checkCancelled()
                currentCoroutineContext().ensureActive()

                val inX0 = tileStartsX[colIdx]
                val outX0 = inX0 * tileOutputScale
                val prevColEndOutX = if (colIdx > 0) (tileStartsX[colIdx - 1] + tileW) * tileOutputScale else outX0
                val overlapOutX = (prevColEndOutX - outX0).coerceAtLeast(0)
                val validColOutW = min(tileOutW, outW - outX0)

                // Fill reusable tile input pixel buffer with edge-clamp padding
                for (ty in 0 until tileH) {
                    val sy = (inY0 + ty).coerceIn(0, srcH - 1)
                    val sRow = sy * srcW
                    val tRow = ty * tileW
                    for (tx in 0 until tileW) {
                        val sx = (inX0 + tx).coerceIn(0, srcW - 1)
                        tileInPixels[tRow + tx] = srcPixels[sRow + sx]
                    }
                }

                // Execute tile inference (auto fall back to CPU if NNAPI throws)
                try {
                    runTileIntoReusableBuffer(
                        env = loaded.env,
                        session = loaded.session,
                        inputName = inputName,
                        inputType = inputType,
                        isNhwc = isNhwc,
                        tensorShape = tileTensorShape,
                        tileInPixels = tileInPixels,
                        reusableFloatInput = reusableFloatInput,
                        reusableByteInput = reusableByteInput,
                        outX4Pixels = reusableX4Pixels,
                        tileW = tileW,
                        tileH = tileH
                    )
                } catch (e: Throwable) {
                    if (e is CancellationException) throw e
                    if (!switchedToCpu) {
                        switchedToCpu = true
                        loaded = if (useCompactV3) {
                            val cpuInspected = OfflineModelManager.recreateCpuSession(context, OfflineModelId.REALESR_X4V3)
                            LoadedOrtSession(cpuInspected.env, cpuInspected.session, cpuInspected.backendLabel, false)
                        } else {
                            OnDeviceAiModelManager.recreateCpuSession(
                                context = context,
                                model = OnDeviceAiModel.REALESRGAN_X4
                            )
                        }
                        runTileIntoReusableBuffer(
                            env = loaded.env,
                            session = loaded.session,
                            inputName = inputName,
                            inputType = inputType,
                            isNhwc = isNhwc,
                            tensorShape = tileTensorShape,
                            tileInPixels = tileInPixels,
                            reusableFloatInput = reusableFloatInput,
                            reusableByteInput = reusableByteInput,
                            outX4Pixels = reusableX4Pixels,
                            tileW = tileW,
                            tileH = tileH
                        )
                    } else {
                        throw e
                    }
                }

                // Instant cancel check right after native inference returns
                checkCancelled()

                val tileFinalPixels = if (needHalfDownscale && reusableHalfPixels != null) {
                    downscaleTileHalfInto(
                        x4Pixels = reusableX4Pixels,
                        x4W = tileW * MODEL_NATIVE_SCALE,
                        x4H = tileH * MODEL_NATIVE_SCALE,
                        outHalf = reusableHalfPixels
                    )
                    reusableHalfPixels
                } else {
                    reusableX4Pixels
                }

                // Feathered horizontal overlap blend into rowStrip
                for (ty in 0 until validRowOutH) {
                    val dstRowBase = ty * outW + outX0
                    val srcRowBase = ty * tileOutW
                    for (tx in 0 until validColOutW) {
                        val newPx = tileFinalPixels[srcRowBase + tx]
                        if (colIdx > 0 && tx < overlapOutX) {
                            val alpha = smoothFeather((tx + 0.5f) / overlapOutX.toFloat())
                            rowStrip[dstRowBase + tx] = lerpRgb(rowStrip[dstRowBase + tx], newPx, alpha)
                        } else {
                            rowStrip[dstRowBase + tx] = newPx
                        }
                    }
                }

                completedTiles++
                val nowMs = System.currentTimeMillis()
                lastTileMs = nowMs
                val elapsedTilingMs = (nowMs - tilingStartMs).coerceAtLeast(1L)
                val remainingTiles = (totalTiles - completedTiles).coerceAtLeast(0)
                val avgMsPerTile = elapsedTilingMs.toDouble() / completedTiles.toDouble()
                val etaSec = ((remainingTiles * avgMsPerTile) / 1000.0).roundToInt().toLong().coerceAtLeast(0L)

                onProgress(
                    UpscaleProgress(
                        stageName = "UPSCALING TILES",
                        completedTiles = completedTiles,
                        totalTiles = totalTiles,
                        fraction = (completedTiles.toFloat() / totalTiles.toFloat()).coerceIn(0f, 1f),
                        backendLabel = loaded.backendLabel,
                        lastTileCompletedAtMs = lastTileMs,
                        etaSeconds = etaSec
                    )
                )
            }

            // Feathered vertical overlap blend of finished rowStrip into final outPixels
            for (ty in 0 until validRowOutH) {
                val outRowBase = (outY0 + ty) * outW
                val stripRowBase = ty * outW
                if (rowIdx > 0 && ty < overlapOutY) {
                    val alpha = smoothFeather((ty + 0.5f) / overlapOutY.toFloat())
                    for (x in 0 until outW) {
                        outPixels[outRowBase + x] = lerpRgb(
                            outPixels[outRowBase + x],
                            rowStrip[stripRowBase + x],
                            alpha
                        )
                    }
                } else {
                    System.arraycopy(rowStrip, stripRowBase, outPixels, outRowBase, outW)
                }
            }
        }

        checkCancelled()
        onProgress(
            UpscaleProgress(
                stageName = "FINALIZING IMAGE",
                completedTiles = totalTiles,
                totalTiles = totalTiles,
                fraction = 1f,
                backendLabel = loaded.backendLabel,
                lastTileCompletedAtMs = System.currentTimeMillis(),
                etaSeconds = 0L
            )
        )

        var resultBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        resultBitmap.setPixels(outPixels, 0, outW, 0, 0, outW, outH)

        if (enableDenoise) {
            checkCancelled()
            onProgress(
                UpscaleProgress(
                    stageName = "DENOISING IMAGE",
                    completedTiles = totalTiles,
                    totalTiles = totalTiles,
                    fraction = 1f,
                    backendLabel = loaded.backendLabel,
                    lastTileCompletedAtMs = System.currentTimeMillis(),
                    etaSeconds = 0L
                )
            )
            val denoised = PhotoProcessingUtils.applyEdgePreservingDenoise(resultBitmap, strength = 0.45f)
            if (denoised !== resultBitmap && !resultBitmap.isRecycled) resultBitmap.recycle()
            resultBitmap = denoised
        }

        if (enableSharpness) {
            checkCancelled()
            onProgress(
                UpscaleProgress(
                    stageName = "SHARPENING DETAILS",
                    completedTiles = totalTiles,
                    totalTiles = totalTiles,
                    fraction = 1f,
                    backendLabel = loaded.backendLabel,
                    lastTileCompletedAtMs = System.currentTimeMillis(),
                    etaSeconds = 0L
                )
            )
            val sharpened = PhotoProcessingUtils.applyUnsharpMask(resultBitmap, amount = 0.42f)
            if (sharpened !== resultBitmap && !resultBitmap.isRecycled) resultBitmap.recycle()
            resultBitmap = sharpened
        }

        resultBitmap
    }

    private fun runTileIntoReusableBuffer(
        env: OrtEnvironment,
        session: OrtSession,
        inputName: String,
        inputType: OnnxJavaType,
        isNhwc: Boolean,
        tensorShape: LongArray,
        tileInPixels: IntArray,
        reusableFloatInput: FloatArray?,
        reusableByteInput: ByteBuffer?,
        outX4Pixels: IntArray,
        tileW: Int,
        tileH: Int
    ) {
        val planeSize = tileW * tileH
        val outW = tileW * MODEL_NATIVE_SCALE
        val outH = tileH * MODEL_NATIVE_SCALE
        val outPlaneSize = outW * outH

        val inputTensor: OnnxTensor = when {
            inputType == OnnxJavaType.UINT8 && reusableByteInput != null -> {
                reusableByteInput.clear()
                if (isNhwc) {
                    for (i in 0 until planeSize) {
                        val px = tileInPixels[i]
                        reusableByteInput.put(((px ushr 16) and 0xFF).toByte())
                        reusableByteInput.put(((px ushr 8) and 0xFF).toByte())
                        reusableByteInput.put((px and 0xFF).toByte())
                    }
                } else {
                    for (i in 0 until planeSize) {
                        val px = tileInPixels[i]
                        reusableByteInput.put(i, ((px ushr 16) and 0xFF).toByte())
                        reusableByteInput.put(planeSize + i, ((px ushr 8) and 0xFF).toByte())
                        reusableByteInput.put(2 * planeSize + i, (px and 0xFF).toByte())
                    }
                }
                reusableByteInput.position(0)
                reusableByteInput.limit(3 * planeSize)
                OnnxTensor.createTensor(env, reusableByteInput, tensorShape, OnnxJavaType.UINT8)
            }
            else -> {
                val floats = reusableFloatInput ?: FloatArray(3 * planeSize)
                val inv255 = 1f / 255f
                if (isNhwc) {
                    for (i in 0 until planeSize) {
                        val px = tileInPixels[i]
                        val base = i * 3
                        floats[base] = ((px ushr 16) and 0xFF) * inv255
                        floats[base + 1] = ((px ushr 8) and 0xFF) * inv255
                        floats[base + 2] = (px and 0xFF) * inv255
                    }
                } else {
                    for (i in 0 until planeSize) {
                        val px = tileInPixels[i]
                        floats[i] = ((px ushr 16) and 0xFF) * inv255
                        floats[planeSize + i] = ((px ushr 8) and 0xFF) * inv255
                        floats[2 * planeSize + i] = (px and 0xFF) * inv255
                    }
                }
                OnnxTensor.createTensor(env, FloatBuffer.wrap(floats), tensorShape)
            }
        }

        inputTensor.use { tensor ->
            session.run(mapOf(inputName to tensor)).use { results ->
                val outTensor = results[0] as OnnxTensor
                val outInfo = outTensor.info as? TensorInfo
                val outShape = outInfo?.shape ?: longArrayOf(1L, 3L, outH.toLong(), outW.toLong())
                val outIsNhwc = outShape.size == 4 && outShape[3] == 3L && outShape[1] != 3L

                if (outInfo?.type == OnnxJavaType.UINT8) {
                    val bb = outTensor.byteBuffer
                    val base = bb.position()
                    if (outIsNhwc) {
                        for (i in 0 until outPlaneSize) {
                            val p = base + i * 3
                            val r = bb.get(p).toInt() and 0xFF
                            val g = bb.get(p + 1).toInt() and 0xFF
                            val b = bb.get(p + 2).toInt() and 0xFF
                            outX4Pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    } else {
                        for (i in 0 until outPlaneSize) {
                            val r = bb.get(base + i).toInt() and 0xFF
                            val g = bb.get(base + outPlaneSize + i).toInt() and 0xFF
                            val b = bb.get(base + 2 * outPlaneSize + i).toInt() and 0xFF
                            outX4Pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    }
                } else {
                    val fb = outTensor.floatBuffer
                    if (fb != null && fb.remaining() >= 3 * outPlaneSize) {
                        val base = fb.position()
                        var sampleMax = 0f
                        val probeStep = max(1, (3 * outPlaneSize) / 64)
                        var idx = 0
                        while (idx < 3 * outPlaneSize) {
                            val v = fb.get(base + idx)
                            if (v > sampleMax) sampleMax = v
                            idx += probeStep
                        }
                        val mult = if (sampleMax > 2.0f) 1f else 255f

                        if (outIsNhwc) {
                            for (i in 0 until outPlaneSize) {
                                val p = base + i * 3
                                val r = (fb.get(p) * mult).roundToInt().coerceIn(0, 255)
                                val g = (fb.get(p + 1) * mult).roundToInt().coerceIn(0, 255)
                                val b = (fb.get(p + 2) * mult).roundToInt().coerceIn(0, 255)
                                outX4Pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                            }
                        } else {
                            for (i in 0 until outPlaneSize) {
                                val r = (fb.get(base + i) * mult).roundToInt().coerceIn(0, 255)
                                val g = (fb.get(base + outPlaneSize + i) * mult).roundToInt().coerceIn(0, 255)
                                val b = (fb.get(base + 2 * outPlaneSize + i) * mult).roundToInt().coerceIn(0, 255)
                                outX4Pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                            }
                        }
                    }
                }
            }
        }
    }

    private fun downscaleTileHalfInto(
        x4Pixels: IntArray,
        x4W: Int,
        x4H: Int,
        outHalf: IntArray
    ) {
        val x2W = x4W / 2
        val x2H = x4H / 2
        for (y in 0 until x2H) {
            val row0 = (y * 2) * x4W
            val row1 = (y * 2 + 1) * x4W
            val outRow = y * x2W
            for (x in 0 until x2W) {
                val sx = x * 2
                val p00 = x4Pixels[row0 + sx]
                val p10 = x4Pixels[row0 + sx + 1]
                val p01 = x4Pixels[row1 + sx]
                val p11 = x4Pixels[row1 + sx + 1]

                val r = (((p00 ushr 16) and 0xFF) + ((p10 ushr 16) and 0xFF) + ((p01 ushr 16) and 0xFF) + ((p11 ushr 16) and 0xFF) + 2) ushr 2
                val g = (((p00 ushr 8) and 0xFF) + ((p10 ushr 8) and 0xFF) + ((p01 ushr 8) and 0xFF) + ((p11 ushr 8) and 0xFF) + 2) ushr 2
                val b = ((p00 and 0xFF) + (p10 and 0xFF) + (p01 and 0xFF) + (p11 and 0xFF) + 2) ushr 2
                outHalf[outRow + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    /**
     * Smooth hermite feather curve (3t^2 - 2t^3) for invisible overlap transitions.
     */
    private fun smoothFeather(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun buildTileStarts(totalLen: Int, tileSize: Int, step: Int): List<Int> {
        if (totalLen <= tileSize) return listOf(0)
        val starts = mutableListOf<Int>()
        var pos = 0
        while (pos + tileSize < totalLen) {
            starts.add(pos)
            pos += step
        }
        val lastStart = max(0, totalLen - tileSize)
        if (starts.isEmpty() || starts.last() != lastStart) {
            starts.add(lastStart)
        }
        return starts
    }

    private fun lerpRgb(a: Int, b: Int, t: Float): Int {
        val inv = 1f - t
        val r = (((a ushr 16) and 0xFF) * inv + ((b ushr 16) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val g = (((a ushr 8) and 0xFF) * inv + ((b ushr 8) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val bl = ((a and 0xFF) * inv + (b and 0xFF) * t).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }
}
