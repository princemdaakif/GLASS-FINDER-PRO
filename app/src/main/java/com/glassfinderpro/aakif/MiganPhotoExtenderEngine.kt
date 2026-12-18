package com.glassfinderpro.aakif

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Live status of the on-device MI-GAN ONNX model.
 */
sealed class MiganModelState {
    data object NotDownloaded : MiganModelState()
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : MiganModelState()

    data class Ready(val sizeBytes: Long) : MiganModelState()
    data class Error(val message: String) : MiganModelState()
}

/**
 * Preset and custom aspect-ratio shapes supported by AI Photo Extender.
 */
enum class ExtenderAspectPreset(
    val id: String,
    val label: String,
    val ratioW: Float,
    val ratioH: Float
) {
    RATIO_16_9("16_9", "16:9", 16f, 9f),
    RATIO_9_16("9_16", "9:16", 9f, 16f),
    RATIO_1_1("1_1", "1:1", 1f, 1f),
    RATIO_4_5("4_5", "4:5", 4f, 5f),
    RATIO_3_1("3_1", "3:1", 3f, 1f),
    RATIO_4_3("4_3", "4:3", 4f, 3f),
    RATIO_3_4("3_4", "3:4", 3f, 4f),
    RATIO_21_9("21_9", "21:9", 21f, 9f),
    CUSTOM("custom", "CUSTOM", 4f, 3f)
}

enum class ExtenderOutputFormat(val label: String, val extension: String, val mimeType: String) {
    PNG("PNG", "png", "image/png"),
    JPG("JPG", "jpg", "image/jpeg")
}

enum class QuickAlignMode {
    LEFT, CENTER, RIGHT, TOP, BOTTOM
}

enum class ExtenderFillMode(val id: String, val label: String) {
    AUTO("auto", "AUTO"),
    SAME_COLOR("same_color", "SAME COLOR"),
    BLUR_EDGE("blur_edge", "BLUR EDGE"),
    AI_SCENE("ai_scene", "AI SCENE")
}

/**
 * Normalized placement state of the photo inside the chosen target canvas shape.
 * Shared identically between the live preview and the ONNX inference engine for 1:1 WYSIWYG.
 */
data class ExtenderPlacement(
    val extraRoom: Float = 0.25f,      // 0f..1f (0%..100%, up to 2x room around photo)
    val userZoom: Float = 1.0f,        // pinch zoom multiplier (0.35f..2.5f)
    val offsetXFraction: Float = 0f,   // horizontal shift in canvas width fractions
    val offsetYFraction: Float = 0f    // vertical shift in canvas height fractions
)

data class ExtenderConfig(
    val aspectPreset: ExtenderAspectPreset = ExtenderAspectPreset.RATIO_16_9,
    val customW: Float = 5f,
    val customH: Float = 4f,
    val placement: ExtenderPlacement = ExtenderPlacement(),
    val fillMode: ExtenderFillMode = ExtenderFillMode.AUTO,
    val customPickedColorArgb: Int? = null,
    val outputFormat: ExtenderOutputFormat = ExtenderOutputFormat.PNG,
    val jpgQuality: Int = 92,
    val maxLongSidePx: Int = 1800
) {
    val targetAspectRatio: Float
        get() {
            val w = if (aspectPreset == ExtenderAspectPreset.CUSTOM) customW else aspectPreset.ratioW
            val h = if (aspectPreset == ExtenderAspectPreset.CUSTOM) customH else aspectPreset.ratioH
            return (w.coerceAtLeast(0.1f) / h.coerceAtLeast(0.1f)).coerceIn(0.2f, 5f)
        }

    fun targetCanvasSize(): Pair<Int, Int> {
        val maxSide = maxLongSidePx.coerceIn(256, 2400)
        val ratio = targetAspectRatio
        val rawW: Int
        val rawH: Int
        if (ratio >= 1f) {
            rawW = maxSide
            rawH = (maxSide / ratio).roundToInt()
        } else {
            rawH = maxSide
            rawW = (maxSide * ratio).roundToInt()
        }
        // Keep even dimensions and sensible lower bound
        val evenW = (rawW.coerceIn(64, 2400) / 2) * 2
        val evenH = (rawH.coerceIn(64, 2400) / 2) * 2
        return max(64, evenW) to max(64, evenH)
    }
}

/**
 * Singleton manager for downloading, validating, caching, and deleting the MI-GAN ONNX model.
 * Observed by both AI Photo Extender and Settings -> Performance and Data.
 */
object MiganModelManager {
    const val MODEL_URL =
        "https://huggingface.co/andraniksargsyan/migan/resolve/main/migan_pipeline_v2.onnx"
    private const val MODEL_DIR_NAME = "ai_models"
    private const val MODEL_FILE_NAME = "migan_pipeline_v2.onnx"
    private const val TEMP_FILE_NAME = "migan_pipeline_v2.onnx.part"

    // Verified model file size is 28,079,181 bytes (~26.78 MB).
    const val MIN_VALID_SIZE_BYTES = 25_000_000L
    const val EXPECTED_APPROX_MB = 26.8

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<MiganModelState>(MiganModelState.NotDownloaded)
    val state: StateFlow<MiganModelState> = _state.asStateFlow()

    private val sessionMutex = Mutex()
    private val downloadMutex = Mutex()
    private val warmupInFlight = AtomicBoolean(false)

    @Volatile
    private var activeDownloadJob: Job? = null

    @Volatile
    private var cachedSession: OrtSession? = null

    @Volatile
    private var cachedEnv: OrtEnvironment? = null

    @Volatile
    private var isSessionWarmed = false

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private fun emitState(newState: MiganModelState) {
        _state.value = newState
        val mapped = when (newState) {
            is MiganModelState.NotDownloaded -> OnDeviceModelState.NotDownloaded
            is MiganModelState.Downloading -> OnDeviceModelState.Downloading(
                progress = newState.progress,
                downloadedBytes = newState.downloadedBytes,
                totalBytes = if (newState.totalBytes > 0L) newState.totalBytes else 28_079_181L
            )
            is MiganModelState.Ready -> OnDeviceModelState.Ready(newState.sizeBytes)
            is MiganModelState.Error -> OnDeviceModelState.Error(newState.message)
        }
        OnDeviceAiModelManager.notifyModelState(OnDeviceAiModel.MIGAN_EXTENDER, mapped)
    }

    /**
     * Receives in-memory state updates pushed by [OnDeviceAiModelManager] without touching disk.
     */
    fun syncStateFromExternal(state: OnDeviceModelState) {
        _state.value = when (state) {
            is OnDeviceModelState.NotDownloaded -> MiganModelState.NotDownloaded
            is OnDeviceModelState.Downloading -> MiganModelState.Downloading(
                progress = state.progress,
                downloadedBytes = state.downloadedBytes,
                totalBytes = state.totalBytes
            )
            is OnDeviceModelState.Ready -> MiganModelState.Ready(state.sizeBytes)
            is OnDeviceModelState.Error -> MiganModelState.Error(state.message)
        }
    }

    /**
     * Pure in-memory readiness check (zero disk I/O; safe on main thread).
     */
    fun isModelReadyCached(): Boolean = _state.value is MiganModelState.Ready

    fun getModelFile(context: Context): File {
        val dir = File(context.applicationContext.filesDir, MODEL_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, MODEL_FILE_NAME)
    }

    private fun getTempFile(context: Context): File {
        val dir = File(context.applicationContext.filesDir, MODEL_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, TEMP_FILE_NAME)
    }

    /**
     * Checks disk validity of the MI-GAN model file. Call ONLY on a background thread (Dispatchers.IO).
     */
    fun isModelReady(context: Context): Boolean {
        val file = getModelFile(context)
        return file.exists() && file.isFile && file.length() >= MIN_VALID_SIZE_BYTES
    }

    suspend fun refreshStatusAsync(context: Context) = withContext(Dispatchers.IO) {
        refreshStatusOnIo(context.applicationContext)
    }

    private fun refreshStatusOnIo(context: Context) {
        if (_state.value is MiganModelState.Downloading) return
        val file = getModelFile(context)
        if (file.exists() && file.isFile && file.length() >= MIN_VALID_SIZE_BYTES) {
            emitState(MiganModelState.Ready(file.length()))
        } else {
            if (file.exists()) {
                // Corrupted or partial file left behind; remove it cleanly
                file.delete()
            }
            emitState(MiganModelState.NotDownloaded)
        }
    }

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
    }

    /**
     * Downloads migan_pipeline_v2.onnx via the shared [OnDeviceAiModelManager] engine
     * with HTTP Range resume and verification, keeping both Photo Extender and Magic Eraser in sync.
     */
    suspend fun ensureModelDownloaded(
        context: Context,
        forceRedownload: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        if (forceRedownload) {
            closeSessionInternal()
        }
        OnDeviceAiModelManager.ensureModelDownloaded(
            context = context.applicationContext,
            model = OnDeviceAiModel.MIGAN_EXTENDER,
            forceRedownload = forceRedownload
        )
    }

    /**
     * Deletes the locally cached ONNX model and releases any loaded OrtSession.
     */
    suspend fun deleteModel(context: Context): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        cancelDownload()
        downloadMutex.withLock {
            closeSessionInternal()
            val file = getModelFile(appContext)
            val temp = getTempFile(appContext)
            if (temp.exists()) temp.delete()
            val deleted = if (file.exists()) file.delete() else true
            emitState(MiganModelState.NotDownloaded)
            deleted
        }
    }

    /**
     * Lazily loads the MI-GAN ONNX session on Dispatchers.IO when the tool opens/is tapped,
     * and warms it up with one tiny 64x64 dummy run so the first extension is much faster.
     */
    fun warmupSessionInBackground(context: Context) {
        if (cachedSession != null && isSessionWarmed) return
        if (!warmupInFlight.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        managerScope.launch {
            try {
                if (!isModelReady(appContext)) return@launch
                val (env, session) = getOrCreateSession(appContext)
                if (!isSessionWarmed) {
                    runTinyDummyWarmup(env, session)
                    isSessionWarmed = true
                }
            } catch (_: Throwable) {
                // Best-effort warmup only
            } finally {
                warmupInFlight.set(false)
            }
        }
    }

    private fun runTinyDummyWarmup(env: OrtEnvironment, session: OrtSession) {
        try {
            val h = 64
            val w = 64
            val inputNames = session.inputNames.toList()
            val imageInputName = inputNames.firstOrNull {
                it.contains("image", ignoreCase = true) || it.contains("img", ignoreCase = true)
            } ?: inputNames.getOrElse(0) { "image" }
            val maskInputName = inputNames.firstOrNull {
                it.contains("mask", ignoreCase = true)
            } ?: inputNames.getOrElse(1) { "mask" }

            val imgBuf = ByteBuffer.allocateDirect(3 * h * w)
            val maskBuf = ByteBuffer.allocateDirect(h * w)
            for (i in 0 until h * w) maskBuf.put(0xFF.toByte())
            maskBuf.rewind()

            val imgTensor = OnnxTensor.createTensor(
                env,
                imgBuf,
                longArrayOf(1L, 3L, h.toLong(), w.toLong()),
                OnnxJavaType.UINT8
            )
            val maskTensor = OnnxTensor.createTensor(
                env,
                maskBuf,
                longArrayOf(1L, 1L, h.toLong(), w.toLong()),
                OnnxJavaType.UINT8
            )
            imgTensor.use { itImg ->
                maskTensor.use { itMask ->
                    session.run(mapOf(imageInputName to itImg, maskInputName to itMask)).use { }
                }
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * Returns (or creates) a cached ONNX Runtime OrtSession for offline inference on Dispatchers.IO.
     */
    suspend fun getOrCreateSession(context: Context): Pair<OrtEnvironment, OrtSession> =
        withContext(Dispatchers.IO) {
            cachedSession?.let { sess ->
                cachedEnv?.let { env -> return@withContext env to sess }
            }
            sessionMutex.withLock {
                val existing = cachedSession
                val existingEnv = cachedEnv
                if (existing != null && existingEnv != null) {
                    return@withLock existingEnv to existing
                }
                val file = getModelFile(context.applicationContext)
                require(file.exists() && file.length() >= MIN_VALID_SIZE_BYTES) {
                    "MI-GAN model is not downloaded yet."
                }
                val env = existingEnv ?: OrtEnvironment.getEnvironment().also { cachedEnv = it }
                val opts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(OnDeviceAiModelManager.optimalCpuThreads())
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                val session = env.createSession(file.absolutePath, opts)
                cachedSession = session
                env to session
            }
        }

    private suspend fun closeSessionInternal() {
        sessionMutex.withLock {
            try {
                cachedSession?.close()
            } catch (_: Exception) {
            } finally {
                cachedSession = null
                isSessionWarmed = false
            }
        }
    }

    fun formatMegabytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}

/**
 * Geometry & ONNX Runtime inference engine for MI-GAN Photo Extender.
 */
object MiganPhotoExtenderEngine {

    /**
     * Computes the exact photo rectangle inside a canvas of size (canvasW x canvasH).
     * Used identically by both the Live Preview composable and ONNX inference.
     */
    fun computePhotoRect(
        canvasW: Float,
        canvasH: Float,
        photoW: Float,
        photoH: Float,
        placement: ExtenderPlacement
    ): RectF {
        if (canvasW <= 0f || canvasH <= 0f || photoW <= 0f || photoH <= 0f) {
            return RectF(0f, 0f, canvasW, canvasH)
        }
        // Fit the photo inside the chosen shape at extraRoom = 0%
        val baseFitScale = min(canvasW / photoW, canvasH / photoH)
        // Extra room 0..100% expands available room up to 2x (photo shrinks down to 0.5x of fit)
        val roomDivisor = 1f + placement.extraRoom.coerceIn(0f, 1f)
        val effectiveScale = (baseFitScale / roomDivisor) * placement.userZoom.coerceIn(0.35f, 2.5f)

        val drawnW = photoW * effectiveScale
        val drawnH = photoH * effectiveScale

        val centerX = (canvasW * 0.5f) + (placement.offsetXFraction * canvasW)
        val centerY = (canvasH * 0.5f) + (placement.offsetYFraction * canvasH)

        return RectF(
            centerX - drawnW * 0.5f,
            centerY - drawnH * 0.5f,
            centerX + drawnW * 0.5f,
            centerY + drawnH * 0.5f
        )
    }

    /**
     * Clamps pan offsets so at least 25% of the photo stays visible inside the frame.
     */
    fun clampPlacement(
        canvasW: Float,
        canvasH: Float,
        photoW: Float,
        photoH: Float,
        placement: ExtenderPlacement
    ): ExtenderPlacement {
        if (canvasW <= 0f || canvasH <= 0f || photoW <= 0f || photoH <= 0f) return placement
        val clampedZoom = placement.userZoom.coerceIn(0.35f, 2.5f)
        val clampedRoom = placement.extraRoom.coerceIn(0f, 1f)
        val baseFitScale = min(canvasW / photoW, canvasH / photoH)
        val effectiveScale = (baseFitScale / (1f + clampedRoom)) * clampedZoom
        val drawnW = photoW * effectiveScale
        val drawnH = photoH * effectiveScale

        val maxShiftX = ((canvasW + drawnW * 0.5f) * 0.5f) / canvasW
        val maxShiftY = ((canvasH + drawnH * 0.5f) * 0.5f) / canvasH

        return placement.copy(
            extraRoom = clampedRoom,
            userZoom = clampedZoom,
            offsetXFraction = placement.offsetXFraction.coerceIn(-maxShiftX, maxShiftX),
            offsetYFraction = placement.offsetYFraction.coerceIn(-maxShiftY, maxShiftY)
        )
    }

    /**
     * Computes updated ExtenderPlacement for Quick Align buttons (Left, Center, Right, Top, Bottom).
     */
    fun applyQuickAlign(
        mode: QuickAlignMode,
        targetRatio: Float,
        photoW: Int,
        photoH: Int,
        current: ExtenderPlacement
    ): ExtenderPlacement {
        val canvasW = 1000f
        val canvasH = 1000f / targetRatio.coerceIn(0.2f, 5f)
        val rect = computePhotoRect(
            canvasW = canvasW,
            canvasH = canvasH,
            photoW = photoW.toFloat(),
            photoH = photoH.toFloat(),
            placement = current
        )
        val drawnW = rect.width()
        val drawnH = rect.height()

        return when (mode) {
            QuickAlignMode.CENTER -> current.copy(offsetXFraction = 0f, offsetYFraction = 0f)
            QuickAlignMode.LEFT -> {
                val targetCenterX = drawnW * 0.5f
                val offsetX = (targetCenterX - canvasW * 0.5f) / canvasW
                current.copy(offsetXFraction = offsetX)
            }
            QuickAlignMode.RIGHT -> {
                val targetCenterX = canvasW - drawnW * 0.5f
                val offsetX = (targetCenterX - canvasW * 0.5f) / canvasW
                current.copy(offsetXFraction = offsetX)
            }
            QuickAlignMode.TOP -> {
                val targetCenterY = drawnH * 0.5f
                val offsetY = (targetCenterY - canvasH * 0.5f) / canvasH
                current.copy(offsetYFraction = offsetY)
            }
            QuickAlignMode.BOTTOM -> {
                val targetCenterY = canvasH - drawnH * 0.5f
                val offsetY = (targetCenterY - canvasH * 0.5f) / canvasH
                current.copy(offsetYFraction = offsetY)
            }
        }
    }

    private const val MIGAN_PATCH_SIZE = 512

    /**
     * Returns true only when MI-GAN ONNX inference is actually required for the selected mode
     * and photo edge complexity (Auto skips MI-GAN cleanly on plain/gradient studio backgrounds).
     */
    fun requiresMiganModel(sourceBitmap: Bitmap?, config: ExtenderConfig): Boolean {
        return when (config.fillMode) {
            ExtenderFillMode.SAME_COLOR, ExtenderFillMode.BLUR_EDGE -> false
            ExtenderFillMode.AI_SCENE -> true
            ExtenderFillMode.AUTO -> {
                if (sourceBitmap == null || sourceBitmap.isRecycled) return true
                if (config.customPickedColorArgb != null) return false
                val stats = PhotoProcessingUtils.analyzeEdgeBorders(sourceBitmap, stripDepthPx = 8)
                !stats.isUniformOrGradient(18.0)
            }
        }
    }

    /**
     * Extends borders around [sourceBitmap] using the active [ExtenderFillMode]:
     * - AUTO: exact trimmed-median edge color / gradient match when border stdDev < 18, otherwise MI-GAN.
     * - SAME_COLOR: exact edge color/gradient (or eyedropper custom color) + cosine seam feather.
     * - BLUR_EDGE: softly blurred mirrored edge continuation + cosine seam feather.
     * - AI_SCENE: mirror-padded 512x512 MI-GAN v2 outpainting compositing ONLY extended regions
     *   back over untouched original pixels with smooth cosine seam blending.
     */
    suspend fun extendPhoto(
        context: Context,
        sourceBitmap: Bitmap,
        config: ExtenderConfig
    ): Bitmap = withContext(Dispatchers.Default) {
        val (outW, outH) = config.targetCanvasSize()

        val photoRectF = computePhotoRect(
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

        // If the photo already covers 100% of the canvas with no extended sides, render directly
        if (!extendLeft && !extendTop && !extendRight && !extendBottom) {
            val direct = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(direct)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(sourceBitmap, null, Rect(photoLeft, photoTop, photoRight, photoBottom), paint)
            return@withContext direct
        }

        val effectiveMode = when (config.fillMode) {
            ExtenderFillMode.SAME_COLOR -> ExtenderFillMode.SAME_COLOR
            ExtenderFillMode.BLUR_EDGE -> ExtenderFillMode.BLUR_EDGE
            ExtenderFillMode.AI_SCENE -> ExtenderFillMode.AI_SCENE
            ExtenderFillMode.AUTO -> {
                if (config.customPickedColorArgb != null) {
                    ExtenderFillMode.SAME_COLOR
                } else {
                    val stats = PhotoProcessingUtils.analyzeEdgeBorders(sourceBitmap, stripDepthPx = 8)
                    if (stats.isUniformOrGradient(18.0)) ExtenderFillMode.SAME_COLOR else ExtenderFillMode.AI_SCENE
                }
            }
        }

        when (effectiveMode) {
            ExtenderFillMode.SAME_COLOR -> {
                return@withContext PhotoProcessingUtils.renderEdgeColorOrGradientCanvas(
                    sourceBitmap = sourceBitmap,
                    outW = outW,
                    outH = outH,
                    photoRect = photoRectF,
                    overrideColor = config.customPickedColorArgb
                )
            }

            ExtenderFillMode.BLUR_EDGE -> {
                return@withContext PhotoProcessingUtils.renderBlurEdgeCanvas(
                    sourceBitmap = sourceBitmap,
                    outW = outW,
                    outH = outH,
                    photoRect = photoRectF,
                    blurRadiusPx = max(12, min(outW, outH) / 48)
                )
            }

            ExtenderFillMode.AI_SCENE, ExtenderFillMode.AUTO -> {
                currentCoroutineContext().ensureActive()

                // 1. Build crisp full-res mirror-padded base at target (outW x outH)
                val (fullMirroredPx, visRect) = PhotoProcessingUtils.buildMirrorPaddedPixels(
                    sourceBitmap = sourceBitmap,
                    outW = outW,
                    outH = outH,
                    photoRect = photoRectF
                )

                // 2. Render exact crisp original photo layer at (outW x outH) so kept pixels stay sharp
                val crispCanvas = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(crispCanvas)
                canvas.drawColor(PhotoProcessingUtils.analyzeEdgeBorders(sourceBitmap, 6).overallColor)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(sourceBitmap, null, Rect(photoLeft, photoTop, photoRight, photoBottom), paint)

                // 3. Downscale mirror-padded canvas into MI-GAN's native 512x512 square context
                val mirrorBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
                    setPixels(fullMirroredPx, 0, outW, 0, 0, outW, outH)
                }
                val scaled512 = if (outW == MIGAN_PATCH_SIZE && outH == MIGAN_PATCH_SIZE) {
                    mirrorBmp
                } else {
                    Bitmap.createScaledBitmap(mirrorBmp, MIGAN_PATCH_SIZE, MIGAN_PATCH_SIZE, true)
                }
                if (scaled512 !== mirrorBmp && !mirrorBmp.isRecycled) {
                    mirrorBmp.recycle()
                }

                val patchPlane = MIGAN_PATCH_SIZE * MIGAN_PATCH_SIZE
                val rgb512 = IntArray(patchPlane)
                scaled512.getPixels(rgb512, 0, MIGAN_PATCH_SIZE, 0, 0, MIGAN_PATCH_SIZE, MIGAN_PATCH_SIZE)
                if (!scaled512.isRecycled) scaled512.recycle()

                // Compute 512x512 keep bounds (255 = keep original, 0 = AI fills), inset slightly on extended edges
                val sx = MIGAN_PATCH_SIZE.toFloat() / outW.toFloat()
                val sy = MIGAN_PATCH_SIZE.toFloat() / outH.toFloat()
                val keepLeft512 = if (extendLeft) ((visRect.left * sx).roundToInt() + 2).coerceIn(0, MIGAN_PATCH_SIZE) else 0
                val keepTop512 = if (extendTop) ((visRect.top * sy).roundToInt() + 2).coerceIn(0, MIGAN_PATCH_SIZE) else 0
                val keepRight512 = if (extendRight) ((visRect.right * sx).roundToInt() - 2).coerceIn(keepLeft512, MIGAN_PATCH_SIZE) else MIGAN_PATCH_SIZE
                val keepBottom512 = if (extendBottom) ((visRect.bottom * sy).roundToInt() - 2).coerceIn(keepTop512, MIGAN_PATCH_SIZE) else MIGAN_PATCH_SIZE

                val mask512 = ByteArray(patchPlane)
                var hasFill = false
                for (y in 0 until MIGAN_PATCH_SIZE) {
                    val rowBase = y * MIGAN_PATCH_SIZE
                    val yKeep = y in keepTop512 until keepBottom512
                    for (x in 0 until MIGAN_PATCH_SIZE) {
                        if (yKeep && x in keepLeft512 until keepRight512) {
                            mask512[rowBase + x] = 0xFF.toByte()
                        } else {
                            mask512[rowBase + x] = 0x00.toByte()
                            hasFill = true
                        }
                    }
                }

                if (!hasFill) {
                    return@withContext crispCanvas
                }

                currentCoroutineContext().ensureActive()
                val (env, session) = MiganModelManager.getOrCreateSession(context)
                val out512 = PhotoProcessingUtils.runMiganInpainting(
                    env = env,
                    session = session,
                    rgbPixels = rgb512,
                    maskKeep255Fill0 = mask512,
                    w = MIGAN_PATCH_SIZE,
                    h = MIGAN_PATCH_SIZE,
                    preserveKeepPixels = false
                )

                val gen512Bmp = Bitmap.createBitmap(MIGAN_PATCH_SIZE, MIGAN_PATCH_SIZE, Bitmap.Config.ARGB_8888).apply {
                    setPixels(out512, 0, MIGAN_PATCH_SIZE, 0, 0, MIGAN_PATCH_SIZE, MIGAN_PATCH_SIZE)
                }
                val genFullBmp = if (outW == MIGAN_PATCH_SIZE && outH == MIGAN_PATCH_SIZE) {
                    gen512Bmp
                } else {
                    Bitmap.createScaledBitmap(gen512Bmp, outW, outH, true).also {
                        if (!gen512Bmp.isRecycled) gen512Bmp.recycle()
                    }
                }

                val genPixels = IntArray(outW * outH)
                genFullBmp.getPixels(genPixels, 0, outW, 0, 0, outW, outH)
                if (!genFullBmp.isRecycled) genFullBmp.recycle()

                val crispPixels = IntArray(outW * outH)
                crispCanvas.getPixels(crispPixels, 0, outW, 0, 0, outW, outH)
                if (!crispCanvas.isRecycled) crispCanvas.recycle()

                // 4. Composite filled regions back onto crisp untouched originals with cosine seam blend
                val seamPx = 12
                val outPixels = IntArray(outW * outH)
                for (y in 0 until outH) {
                    val row = y * outW
                    for (x in 0 until outW) {
                        val idx = row + x
                        val inside = x in visRect.left until visRect.right && y in visRect.top until visRect.bottom
                        if (!inside) {
                            outPixels[idx] = genPixels[idx]
                        } else {
                            val dL = if (extendLeft) x - visRect.left else Int.MAX_VALUE
                            val dR = if (extendRight) visRect.right - 1 - x else Int.MAX_VALUE
                            val dT = if (extendTop) y - visRect.top else Int.MAX_VALUE
                            val dB = if (extendBottom) visRect.bottom - 1 - y else Int.MAX_VALUE
                            val minDist = min(min(dL, dR), min(dT, dB))
                            if (minDist < seamPx) {
                                val t = PhotoProcessingUtils.cosineFeather((minDist + 1f) / seamPx.toFloat())
                                outPixels[idx] = PhotoProcessingUtils.lerpRgb(genPixels[idx], crispPixels[idx], t)
                            } else {
                                outPixels[idx] = crispPixels[idx]
                            }
                        }
                    }
                }

                return@withContext Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
                    setPixels(outPixels, 0, outW, 0, 0, outW, outH)
                }
            }
        }
    }
}

/**
 * Storage, camera URI, EXIF decoding, gallery export (MediaStore `Pictures/GlassFinderStudio`),
 * and Share helper. Uses zero broad storage permissions.
 */
object PhotoExtenderStorageHelper {

    fun createTempCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "extender_captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.provider",
            file
        )
    }

    /**
     * Decodes a gallery or camera URI into a software ARGB_8888 Bitmap with correct EXIF orientation,
     * safely downsampled to [maxDimension] to prevent OOM on ultra-high-megapixel cameras.
     */
    suspend fun decodeBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 2400
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sampleSize = 1
            while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDimension * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val orientation = try {
                context.contentResolver.openInputStream(uri)?.use { exifStream ->
                    ExifInterface(exifStream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            } catch (_: Exception) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                }
            }

            val oriented = if (!matrix.isIdentity) {
                val transformed = Bitmap.createBitmap(
                    rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true
                )
                if (transformed !== rawBitmap) rawBitmap.recycle()
                transformed
            } else {
                rawBitmap
            }

            val longest = max(oriented.width, oriented.height)
            if (longest > maxDimension) {
                val scale = maxDimension.toFloat() / longest.toFloat()
                val scaledW = max(1, (oriented.width * scale).roundToInt())
                val scaledH = max(1, (oriented.height * scale).roundToInt())
                val scaled = Bitmap.createScaledBitmap(oriented, scaledW, scaledH, true)
                if (scaled !== oriented) oriented.recycle()
                scaled
            } else {
                oriented
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Saves the processed image to `Pictures/GlassFinderStudio` via MediaStore with optional DPI metadata.
     */
    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        format: ExtenderOutputFormat,
        jpgQuality: Int,
        dpi: Int? = null,
        fileNamePrefix: String = "GlassFinder_Extended"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bytes = when (format) {
                ExtenderOutputFormat.PNG -> if (dpi != null) {
                    PhotoProcessingUtils.encodePngWithDpi(bitmap, dpi)
                } else {
                    java.io.ByteArrayOutputStream().also {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }.toByteArray()
                }
                ExtenderOutputFormat.JPG -> {
                    val q = jpgQuality.coerceIn(50, 100)
                    if (dpi != null) {
                        PhotoProcessingUtils.encodeJpegWithDpi(bitmap, q, dpi)
                    } else {
                        java.io.ByteArrayOutputStream().also {
                            bitmap.compress(Bitmap.CompressFormat.JPEG, q, it)
                        }.toByteArray()
                    }
                }
            }
            PhotoProcessingUtils.saveImageBytesToGallery(
                context = context,
                bytes = bytes,
                fileNamePrefix = fileNamePrefix,
                format = format
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Writes the processed image to app cache and opens Android's Share sheet via FileProvider.
     */
    suspend fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        format: ExtenderOutputFormat,
        jpgQuality: Int,
        dpi: Int? = null,
        fileNamePrefix: String = "GlassFinder_Extended",
        chooserTitle: String = "Share Photo"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val bytes = when (format) {
                ExtenderOutputFormat.PNG -> if (dpi != null) {
                    PhotoProcessingUtils.encodePngWithDpi(bitmap, dpi)
                } else {
                    java.io.ByteArrayOutputStream().also {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }.toByteArray()
                }
                ExtenderOutputFormat.JPG -> {
                    val q = jpgQuality.coerceIn(50, 100)
                    if (dpi != null) {
                        PhotoProcessingUtils.encodeJpegWithDpi(bitmap, q, dpi)
                    } else {
                        java.io.ByteArrayOutputStream().also {
                            bitmap.compress(Bitmap.CompressFormat.JPEG, q, it)
                        }.toByteArray()
                    }
                }
            }
            PhotoProcessingUtils.shareBytes(
                context = context,
                bytes = bytes,
                fileNamePrefix = fileNamePrefix,
                extension = format.extension,
                mimeType = format.mimeType,
                chooserTitle = chooserTitle
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

