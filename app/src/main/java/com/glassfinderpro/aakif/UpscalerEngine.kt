package com.glassfinderpro.aakif

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Unified Offline Photo Upscaler Engine (`UpscalerEngine`):
 * - Uses `realesr-general-x4v3.onnx` (~4.9 MB) or `realesrgan_x4.onnx` in 128×128 overlapping tiles
 *   (`16px` overlap, feathered overlap blend, 4096px longest side cap).
 * - Falls back automatically to crisp offline **Bicubic + Unsharp Mask HD Enhance** when no AI
 *   upscaler model is downloaded, so 2x/4x upscaling NEVER blocks or fails offline.
 */
object UpscalerEngine {

    /**
     * Checks whether any ONNX upscaler model (`realesr-general-x4v3` or legacy `realesrgan_x4`) is on disk.
     * Safe & fast (checks cached registry state or disk file on background thread).
     */
    fun hasAnyUpscalerModelReady(context: Context): Boolean {
        return OfflineModelManager.isReadyCached(OfflineModelId.REALESR_X4V3) ||
            OnDeviceAiModelManager.isModelReadyCached(OnDeviceAiModel.REALESRGAN_X4) ||
            OfflineModelManager.findExistingValidFileOnDisk(context, OfflineModelId.REALESR_X4V3) != null ||
            OnDeviceAiModelManager.isModelReady(context, OnDeviceAiModel.REALESRGAN_X4)
    }

    /**
     * Upscales [sourceBitmap] using AI ONNX tiles if ready on disk, otherwise uses crisp
     * offline Bicubic + Unsharp Mask HD fallback. Always caps longest output edge at 4096px.
     */
    suspend fun upscaleSmart(
        context: Context,
        sourceBitmap: Bitmap,
        scale: UpscaleFactor,
        fastModeFor2x: Boolean,
        enableSharpness: Boolean,
        enableDenoise: Boolean,
        cancelFlag: AtomicBoolean,
        onProgress: (UpscaleProgress) -> Unit
    ): Bitmap = withContext(Dispatchers.IO) {
        if (cancelFlag.get()) throw CancellationException("Upscale cancelled")

        OfflineModelManager.refreshAsync(context)
        val aiReady = hasAnyUpscalerModelReady(context)
        if (aiReady) {
            return@withContext ImageUpscalerEngine.upscaleImage(
                context = context,
                sourceBitmap = sourceBitmap,
                scale = scale,
                fastModeFor2x = fastModeFor2x,
                enableSharpness = enableSharpness,
                enableDenoise = enableDenoise,
                cancelFlag = cancelFlag,
                onProgress = onProgress
            )
        }

        // Offline Bicubic + Unsharp Mask HD fallback (zero ONNX model required)
        upscaleOfflineFallback(
            sourceBitmap = sourceBitmap,
            scale = scale,
            enableSharpness = enableSharpness,
            enableDenoise = enableDenoise,
            cancelFlag = cancelFlag,
            onProgress = onProgress
        )
    }

    suspend fun upscaleOfflineFallback(
        sourceBitmap: Bitmap,
        scale: UpscaleFactor,
        enableSharpness: Boolean = true,
        enableDenoise: Boolean = false,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (UpscaleProgress) -> Unit = {}
    ): Bitmap = withContext(Dispatchers.Default) {
        if (cancelFlag.get()) throw CancellationException("Upscale cancelled")
        val targetInfo = ImageUpscalerEngine.computeTargetDimensions(
            srcW = sourceBitmap.width,
            srcH = sourceBitmap.height,
            scale = scale,
            fastModeFor2x = false
        )
        val outW = targetInfo.outputW.coerceAtMost(ImageUpscalerEngine.MAX_OUTPUT_SIDE)
        val outH = targetInfo.outputH.coerceAtMost(ImageUpscalerEngine.MAX_OUTPUT_SIDE)

        onProgress(
            UpscaleProgress(
                stageName = "BICUBIC HD UPSCALE",
                completedTiles = 0,
                totalTiles = 2,
                fraction = 0.25f,
                backendLabel = "OFFLINE HD FALLBACK",
                lastTileCompletedAtMs = System.currentTimeMillis(),
                etaSeconds = 1L
            )
        )
        var work = Bitmap.createScaledBitmap(sourceBitmap, outW, outH, true)
        if (cancelFlag.get()) {
            if (work !== sourceBitmap) work.recycle()
            throw CancellationException("Upscale cancelled")
        }

        if (enableDenoise) {
            val denoised = PhotoProcessingUtils.applyEdgePreservingDenoise(work, strength = 0.40f)
            if (denoised !== work && work !== sourceBitmap) work.recycle()
            work = denoised
        }

        onProgress(
            UpscaleProgress(
                stageName = "SHARPENING HD DETAILS",
                completedTiles = 1,
                totalTiles = 2,
                fraction = 0.72f,
                backendLabel = "OFFLINE HD FALLBACK",
                lastTileCompletedAtMs = System.currentTimeMillis(),
                etaSeconds = 0L
            )
        )

        val unsharpAmt = if (enableSharpness) 0.62f else 0.35f
        val finalBmp = PhotoProcessingUtils.applyUnsharpMask(work, amount = unsharpAmt)
        if (finalBmp !== work && work !== sourceBitmap && !work.isRecycled) {
            work.recycle()
        }

        onProgress(
            UpscaleProgress(
                stageName = "HD READY",
                completedTiles = 2,
                totalTiles = 2,
                fraction = 1.0f,
                backendLabel = "OFFLINE HD FALLBACK",
                lastTileCompletedAtMs = System.currentTimeMillis(),
                etaSeconds = 0L
            )
        )
        finalBmp
    }
}
