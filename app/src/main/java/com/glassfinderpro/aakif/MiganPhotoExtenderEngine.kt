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
     * Downloads migan_pipeline_v2.onnx into app internal storage, streaming progress and
     * verifying exact Content-Length + minimum file size before committing atomically.
     */
    suspend fun ensureModelDownloaded(
        context: Context,
        forceRedownload: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        downloadMutex.withLock {
            val targetFile = getModelFile(appContext)
            if (!forceRedownload && targetFile.exists() && targetFile.length() >= MIN_VALID_SIZE_BYTES) {
                emitState(MiganModelState.Ready(targetFile.length()))
                return@withLock Result.success(targetFile)
            }

            if (forceRedownload) {
                closeSessionInternal()
            }

            val tempFile = getTempFile(appContext)
            if (tempFile.exists()) tempFile.delete()

            activeDownloadJob = currentCoroutineContext()[Job]
            emitState(MiganModelState.Downloading(0f, 0L, 28_079_181L))

            try {
                val request = Request.Builder()
                    .url(MODEL_URL)
                    .header("User-Agent", "GlassFinder/${BuildConfig.VERSION_NAME} (Android)")
                    .build()

                val call = httpClient.newCall(request)
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val msg = "Download failed (HTTP ${response.code}). Check internet connection."
                        emitState(MiganModelState.Error(msg))
                        return@withLock Result.failure(IllegalStateException(msg))
                    }

                    val body = response.body
                        ?: run {
                            val msg = "Empty response from model server."
                            emitState(MiganModelState.Error(msg))
                            return@withLock Result.failure(IllegalStateException(msg))
                        }

                    val totalBytes = body.contentLength()
                    var downloadedBytes = 0L
                    var lastEmitTime = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(32 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmitTime >= 80L || (totalBytes > 0 && downloadedBytes == totalBytes)) {
                                    lastEmitTime = now
                                    val progress = if (totalBytes > 0) {
                                        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        (downloadedBytes.toFloat() / 28_079_181f).coerceIn(0f, 0.99f)
                                    }
                                    emitState(
                                        MiganModelState.Downloading(
                                            progress = progress,
                                            downloadedBytes = downloadedBytes,
                                            totalBytes = if (totalBytes > 0) totalBytes else 28_079_181L
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    // Validate integrity by exact Content-Length (when provided) and minimum size
                    val actualSize = tempFile.length()
                    if (totalBytes > 0L && actualSize != totalBytes) {
                        tempFile.delete()
                        val msg = "Incomplete model download ($actualSize / $totalBytes bytes)."
                        emitState(MiganModelState.Error(msg))
                        return@withLock Result.failure(IllegalStateException(msg))
                    }
                    if (actualSize < MIN_VALID_SIZE_BYTES) {
                        tempFile.delete()
                        val msg = "Model file size verification failed (${formatMegabytes(actualSize)})."
                        emitState(MiganModelState.Error(msg))
                        return@withLock Result.failure(IllegalStateException(msg))
                    }

                    if (targetFile.exists()) {
                        targetFile.delete()
                    }
                    val renamed = tempFile.renameTo(targetFile)
                    if (!renamed) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }

                    emitState(MiganModelState.Ready(targetFile.length()))
                    Result.success(targetFile)
                }
            } catch (ce: CancellationException) {
                tempFile.delete()
                refreshStatusOnIo(appContext)
                throw ce
            } catch (e: Exception) {
                tempFile.delete()
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Network error while downloading AI model."
                emitState(MiganModelState.Error(msg))
                Result.failure(e)
            } finally {
                activeDownloadJob = null
            }
        }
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

    /**
     * Runs MI-GAN offline ONNX inference to outpaint extended borders around [sourceBitmap].
     *
     * Model contract:
     * - Input `image`: uint8 [1, 3, H, W] RGB
     * - Input `mask`: uint8 [1, 1, H, W] where 255 = keep photo, 0 = AI fills
     * - Output: uint8 [1, 3, H, W] RGB
     * - Shrinks the keep-mask by 2 px ONLY on sides that are actually extended to eliminate seams.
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

        // Render source photo into target canvas (fill background with average edge color)
        val avgColor = estimateAverageColor(sourceBitmap)
        val canvasBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)
        canvas.drawColor(avgColor)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(
            sourceBitmap,
            null,
            Rect(photoLeft, photoTop, photoRight, photoBottom),
            paint
        )

        // Compute visible photo bounds clipped to canvas
        val visLeft = photoLeft.coerceIn(0, outW)
        val visTop = photoTop.coerceIn(0, outH)
        val visRight = photoRight.coerceIn(0, outW)
        val visBottom = photoBottom.coerceIn(0, outH)

        val extendLeft = visLeft > 0
        val extendTop = visTop > 0
        val extendRight = visRight < outW
        val extendBottom = visBottom < outH

        // If the photo already covers 100% of the canvas with no extended sides, return directly
        if (!extendLeft && !extendTop && !extendRight && !extendBottom) {
            return@withContext canvasBitmap
        }

        // Shrink keep-mask by 2 px on each side that gets extended to prevent seams
        val seamShrinkPx = 2
        val keepLeft = if (extendLeft) (visLeft + seamShrinkPx).coerceAtMost(visRight) else 0
        val keepTop = if (extendTop) (visTop + seamShrinkPx).coerceAtMost(visBottom) else 0
        val keepRight = if (extendRight) (visRight - seamShrinkPx).coerceAtLeast(keepLeft) else outW
        val keepBottom = if (extendBottom) (visBottom - seamShrinkPx).coerceAtLeast(keepTop) else outH

        val planeSize = outW * outH
        val pixels = IntArray(planeSize)
        canvasBitmap.getPixels(pixels, 0, outW, 0, 0, outW, outH)

        // Direct ByteBuffers for zero-copy ONNX Runtime uint8 tensors
        val imageBuf = ByteBuffer.allocateDirect(3 * planeSize)
        val maskBuf = ByteBuffer.allocateDirect(planeSize)

        val rPlaneOffset = 0
        val gPlaneOffset = planeSize
        val bPlaneOffset = 2 * planeSize

        var fillCount = 0
        for (y in 0 until outH) {
            val rowBase = y * outW
            val inYKeep = y in keepTop until keepBottom
            for (x in 0 until outW) {
                val idx = rowBase + x
                val px = pixels[idx]
                imageBuf.put(rPlaneOffset + idx, ((px ushr 16) and 0xFF).toByte())
                imageBuf.put(gPlaneOffset + idx, ((px ushr 8) and 0xFF).toByte())
                imageBuf.put(bPlaneOffset + idx, (px and 0xFF).toByte())

                val keep = inYKeep && (x in keepLeft until keepRight)
                if (keep) {
                    maskBuf.put(idx, 0xFF.toByte()) // 255 = keep photo
                } else {
                    maskBuf.put(idx, 0x00.toByte()) // 0 = AI fills
                    fillCount++
                }
            }
        }

        if (fillCount == 0) {
            return@withContext canvasBitmap
        }

        imageBuf.rewind()
        maskBuf.rewind()

        val (env, session) = MiganModelManager.getOrCreateSession(context)
        val inputNames = session.inputNames.toList()
        val imageInputName = inputNames.firstOrNull { it.equals("image", ignoreCase = true) }
            ?: inputNames.getOrElse(0) { "image" }
        val maskInputName = inputNames.firstOrNull { it.equals("mask", ignoreCase = true) }
            ?: inputNames.getOrElse(1) { "mask" }

        val imageShape = longArrayOf(1L, 3L, outH.toLong(), outW.toLong())
        val maskShape = longArrayOf(1L, 1L, outH.toLong(), outW.toLong())

        OnnxTensor.createTensor(env, imageBuf, imageShape, OnnxJavaType.UINT8).use { imageTensor ->
            OnnxTensor.createTensor(env, maskBuf, maskShape, OnnxJavaType.UINT8).use { maskTensor ->
                val inputs = mapOf(
                    imageInputName to imageTensor,
                    maskInputName to maskTensor
                )
                session.run(inputs).use { results ->
                    val outputTensor = results[0] as OnnxTensor
                    val outPixels = IntArray(planeSize)

                    val outBuf = outputTensor.byteBuffer
                    if (outBuf != null && outBuf.remaining() >= 3 * planeSize) {
                        val basePos = outBuf.position()
                        for (i in 0 until planeSize) {
                            val r = outBuf.get(basePos + i).toInt() and 0xFF
                            val g = outBuf.get(basePos + planeSize + i).toInt() and 0xFF
                            val b = outBuf.get(basePos + 2 * planeSize + i).toInt() and 0xFF
                            outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    } else {
                        // Safe fallback if backend returns structured array
                        @Suppress("UNCHECKED_CAST")
                        val nested = outputTensor.value as Array<Array<Array<ByteArray>>>
                        val rCh = nested[0][0]
                        val gCh = nested[0][1]
                        val bCh = nested[0][2]
                        for (y in 0 until outH) {
                            val rowBase = y * outW
                            for (x in 0 until outW) {
                                val r = rCh[y][x].toInt() and 0xFF
                                val g = gCh[y][x].toInt() and 0xFF
                                val b = bCh[y][x].toInt() and 0xFF
                                outPixels[rowBase + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                            }
                        }
                    }

                    canvasBitmap.recycle()
                    val resultBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                    resultBitmap.setPixels(outPixels, 0, outW, 0, 0, outW, outH)
                    resultBitmap
                }
            }
        }
    }

    private fun estimateAverageColor(bitmap: Bitmap): Int {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return 0xFF808080.toInt()
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        val stepX = max(1, w / 24)
        val stepY = max(1, h / 24)
        var x = 0
        while (x < w) {
            for (y in listOf(0, h - 1)) {
                val px = bitmap.getPixel(x, y)
                rSum += (px ushr 16) and 0xFF
                gSum += (px ushr 8) and 0xFF
                bSum += px and 0xFF
                count++
            }
            x += stepX
        }
        var y = 0
        while (y < h) {
            for (xEdge in listOf(0, w - 1)) {
                val px = bitmap.getPixel(xEdge, y)
                rSum += (px ushr 16) and 0xFF
                gSum += (px ushr 8) and 0xFF
                bSum += px and 0xFF
                count++
            }
            y += stepY
        }
        if (count == 0L) return 0xFF808080.toInt()
        val r = (rSum / count).toInt().coerceIn(0, 255)
        val g = (gSum / count).toInt().coerceIn(0, 255)
        val b = (bSum / count).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}

/**
 * Storage, camera URI, EXIF decoding, gallery export (MediaStore), and Share helper
 * for AI Photo Extender. Uses zero broad storage permissions.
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
            // Read bounds first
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

            // Apply EXIF orientation transform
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

            // Cap final dimension to maxDimension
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
     * Saves the extended image to the device Gallery using MediaStore (no storage permission required on Android 10+).
     */
    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        format: ExtenderOutputFormat,
        jpgQuality: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "GlassFinder_Extended_${timestamp}.${format.extension}"
            val compressFormat = when (format) {
                ExtenderOutputFormat.PNG -> Bitmap.CompressFormat.PNG
                ExtenderOutputFormat.JPG -> Bitmap.CompressFormat.JPEG
            }
            val quality = if (format == ExtenderOutputFormat.PNG) 100 else jpgQuality.coerceIn(50, 100)

            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Glass Finder")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: return@withContext Result.failure(IllegalStateException("Unable to create gallery entry."))

            resolver.openOutputStream(uri)?.use { out ->
                val ok = bitmap.compress(compressFormat, quality, out)
                if (!ok) throw IllegalStateException("Failed to encode image.")
            } ?: return@withContext Result.failure(IllegalStateException("Unable to open gallery stream."))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }

            Result.success(fileName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Writes the extended image to app cache and opens Android's Share sheet via FileProvider.
     */
    suspend fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        format: ExtenderOutputFormat,
        jpgQuality: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "extender_shares").apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val shareFile = File(dir, "GlassFinder_Extended_${timestamp}.${format.extension}")
            val compressFormat = when (format) {
                ExtenderOutputFormat.PNG -> Bitmap.CompressFormat.PNG
                ExtenderOutputFormat.JPG -> Bitmap.CompressFormat.JPEG
            }
            val quality = if (format == ExtenderOutputFormat.PNG) 100 else jpgQuality.coerceIn(50, 100)

            FileOutputStream(shareFile).use { out ->
                bitmap.compress(compressFormat, quality, out)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                shareFile
            )

            withContext(Dispatchers.Main) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = format.mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share Extended Photo"))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
