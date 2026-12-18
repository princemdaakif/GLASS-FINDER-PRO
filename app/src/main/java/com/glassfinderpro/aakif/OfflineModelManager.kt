package com.glassfinderpro.aakif

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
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
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Downloadable on-device ONNX AI models available inside Glass Finder Photo Studio.
 * All models run 100% offline once downloaded to `filesDir/ai_models/`.
 */
enum class OfflineModelId(
    val id: String,
    val displayName: String,
    val description: String,
    val categoryLabel: String,
    val fileName: String,
    val legacyAliasFileName: String? = null,
    val primaryUrl: String,
    val fallbackUrl: String? = null,
    val expectedApproxBytes: Long,
    val minValidBytes: Long,
    val badgeText: String
) {
    LAMA_INT8(
        id = "lama_512_int8",
        displayName = "LaMa 512 HD (Recommended)",
        description = "Clean scene outpainting & object removal without hallucinations",
        categoryLabel = "EXTEND & ERASER",
        fileName = "lama_512_int8.onnx",
        primaryUrl = "https://huggingface.co/g-ronimo/lama/resolve/main/lama_512_int8.onnx",
        expectedApproxBytes = 64_800_000L, // ~62 MB
        minValidBytes = 45_000_000L,
        badgeText = "62 MB"
    ),
    LAMA_FP32(
        id = "lama_fp32",
        displayName = "LaMa FP32 Ultra",
        description = "Studio full-precision inpainting for dense backgrounds",
        categoryLabel = "EXTEND & ERASER",
        fileName = "lama_fp32.onnx",
        primaryUrl = "https://huggingface.co/Carve/LaMa-ONNX/resolve/main/lama_fp32.onnx",
        expectedApproxBytes = 218_000_000L, // ~208 MB
        minValidBytes = 180_000_000L,
        badgeText = "208 MB"
    ),
    MIGAN_512(
        id = "migan_512",
        displayName = "MI-GAN v2 Fast",
        description = "Lightweight fast scene extender & eraser fallback",
        categoryLabel = "EXTEND & ERASER",
        fileName = "migan_pipeline_v2.onnx",
        legacyAliasFileName = "migan.onnx",
        primaryUrl = "https://huggingface.co/andraniksargsyan/migan/resolve/main/migan_pipeline_v2.onnx",
        fallbackUrl = "https://huggingface.co/imagingforgood/mi-gan-512-onnx/resolve/main/migan.onnx",
        expectedApproxBytes = 28_079_181L,
        minValidBytes = 25_000_000L,
        badgeText = "27 MB"
    ),
    MODNET_CUTOUT(
        id = "modnet",
        displayName = "MODNet HD Hair",
        description = "Fine hair strand & studio portrait alpha matting",
        categoryLabel = "CUTOUT",
        fileName = "modnet_person.onnx",
        legacyAliasFileName = "modnet.onnx",
        primaryUrl = "https://huggingface.co/gradio/Modnet/resolve/main/modnet.onnx",
        fallbackUrl = "https://huggingface.co/Xenova/modnet/resolve/main/onnx/model.onnx",
        expectedApproxBytes = 25_888_640L,
        minValidBytes = 22_000_000L,
        badgeText = "25 MB"
    ),
    U2NETP_OBJECT(
        id = "u2netp",
        displayName = "U²-Netp Object",
        description = "Compact 320px cutout for phones, products & documents",
        categoryLabel = "CUTOUT",
        fileName = "u2netp.onnx",
        primaryUrl = "https://huggingface.co/nfa04/u2netp-onnx/resolve/main/u2netp.onnx",
        fallbackUrl = "https://github.com/danielgatis/rembg/releases/download/v0.0.0/u2netp.onnx",
        expectedApproxBytes = 4_820_000L,
        minValidBytes = 4_000_000L,
        badgeText = "4.6 MB"
    ),
    REALESR_X4V3(
        id = "realesr_x4v3",
        displayName = "Real-ESRGAN x4v3",
        description = "Ultra-compact 4.9 MB crisp 2x/4x photo upscaler",
        categoryLabel = "UPSCALER",
        fileName = "realesr-general-x4v3.onnx",
        legacyAliasFileName = "realesrgan_x4.onnx",
        primaryUrl = "https://huggingface.co/SteveShines-0123/realesr-general-x4v3-onnx/resolve/main/realesr-general-x4v3.onnx",
        fallbackUrl = "https://huggingface.co/lxfater/inpaint-web/resolve/main/realesrgan-x4.onnx",
        expectedApproxBytes = 5_096_000L,
        minValidBytes = 4_000_000L,
        badgeText = "4.9 MB"
    );

    val requiresMobileDataWarning: Boolean
        get() = expectedApproxBytes > OfflineModelManager.MOBILE_DATA_WARNING_BYTES
}

@Immutable
sealed class OfflineModelStatus {
    data object NotDownloaded : OfflineModelStatus()
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : OfflineModelStatus()

    data class Ready(val sizeBytes: Long, val filePath: String) : OfflineModelStatus()
    data class Error(val message: String, val hasPartialBytes: Boolean = false) : OfflineModelStatus()
}

@Immutable
data class OfflineModelEntryState(
    val spec: OfflineModelId,
    val status: OfflineModelStatus
)

@Immutable
data class ModelRegistryState(
    val hasScannedDisk: Boolean = false,
    val entries: Map<OfflineModelId, OfflineModelStatus> =
        OfflineModelId.entries.associateWith { OfflineModelStatus.NotDownloaded }
) {
    val readyCount: Int
        get() = entries.values.count { it is OfflineModelStatus.Ready }

    val totalDownloadedBytes: Long
        get() = entries.values.sumOf { (it as? OfflineModelStatus.Ready)?.sizeBytes ?: 0L }

    fun statusOf(id: OfflineModelId): OfflineModelStatus =
        entries[id] ?: OfflineModelStatus.NotDownloaded

    fun isReady(id: OfflineModelId): Boolean =
        entries[id] is OfflineModelStatus.Ready
}

data class InspectedOrtSession(
    val env: OrtEnvironment,
    val session: OrtSession,
    val inputShapes: Map<String, LongArray>,
    val outputShapes: Map<String, LongArray>,
    val backendLabel: String
)

/**
 * Multi-Model Offline ONNX Manager (`filesDir/ai_models/`).
 *
 * Guarantees:
 * - ZERO main-thread disk I/O or ONNX initialization at startup or Hub entry.
 * - Pre-caches disk scan asynchronously via [refreshAsync] onto [registryState].
 * - Resumable OkHttp downloads (`Range: bytes=X-`), byte-size verification, and safe delete.
 * - Lazy [OrtSession] caching with [releaseIdleSessions] hooked to `GlassFinderApp.onTrimMemory`.
 * - Dynamic `session.inputInfo` / `session.outputInfo` inspection for heterogeneous model variants.
 */
object OfflineModelManager {

    private const val MODEL_DIR = "ai_models"
    const val MOBILE_DATA_WARNING_BYTES = 50L * 1_000_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val hasScannedOnce = AtomicBoolean(false)

    private val _registryState = MutableStateFlow(ModelRegistryState())
    val registryState: StateFlow<ModelRegistryState> = _registryState.asStateFlow()

    private val downloadMutexes = ConcurrentHashMap<OfflineModelId, Mutex>()
    private val sessionMutexes = ConcurrentHashMap<OfflineModelId, Mutex>()
    private val activeJobs = ConcurrentHashMap<OfflineModelId, Job>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<OfflineModelId>()
    private val cachedSessions = ConcurrentHashMap<OfflineModelId, InspectedOrtSession>()

    @Volatile
    private var cachedEnv: OrtEnvironment? = null

    @Volatile
    internal var testMinValidBytesOverride: Map<OfflineModelId, Long>? = null

    @Volatile
    internal var testUrlOverride: ((OfflineModelId) -> String)? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private fun effectiveMinBytes(model: OfflineModelId): Long {
        return testMinValidBytesOverride?.get(model) ?: model.minValidBytes
    }

    fun getModelsDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, MODEL_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getPrimaryFile(context: Context, model: OfflineModelId): File {
        return File(getModelsDir(context), model.fileName)
    }

    fun getTempFile(context: Context, model: OfflineModelId): File {
        return File(getModelsDir(context), "${model.fileName}.part")
    }

    /**
     * Checks either primary filename or legacy alias (e.g. `migan.onnx` / `migan_pipeline_v2.onnx`).
     * Call only on background thread.
     */
    fun findExistingValidFileOnDisk(context: Context, model: OfflineModelId): File? {
        val dir = getModelsDir(context)
        val minBytes = effectiveMinBytes(model)
        val candidates = listOfNotNull(model.fileName, model.legacyAliasFileName)
        for (name in candidates) {
            val f = File(dir, name)
            if (f.exists() && f.isFile && f.canRead() && f.length() >= minBytes) {
                return f
            }
        }
        return null
    }

    /**
     * Pure in-memory readiness check (zero I/O; safe on UI thread).
     */
    fun isReadyCached(model: OfflineModelId): Boolean {
        return _registryState.value.isReady(model)
    }

    /**
     * Returns the best available offline inpainting model (`LAMA_FP32` > `LAMA_INT8` > `MIGAN_512`)
     * from the cached state (zero disk I/O).
     */
    fun bestReadyInpaintModelCached(): OfflineModelId? {
        val state = _registryState.value
        return when {
            state.isReady(OfflineModelId.LAMA_FP32) -> OfflineModelId.LAMA_FP32
            state.isReady(OfflineModelId.LAMA_INT8) -> OfflineModelId.LAMA_INT8
            state.isReady(OfflineModelId.MIGAN_512) -> OfflineModelId.MIGAN_512
            else -> null
        }
    }

    /**
     * Pre-caches disk availability asynchronously on Dispatchers.IO without blocking UI Frame 1.
     */
    fun initOnceAsync(context: Context) {
        val appContext = context.applicationContext
        if (!hasScannedOnce.compareAndSet(false, true)) return
        scope.launch {
            scanDiskInternal(appContext)
        }
    }

    suspend fun refreshAsync(context: Context) = withContext(Dispatchers.IO) {
        scanDiskInternal(context.applicationContext)
    }

    private fun scanDiskInternal(appContext: Context) {
        val currentMap = _registryState.value.entries.toMutableMap()
        OfflineModelId.entries.forEach { id ->
            val validFile = findExistingValidFileOnDisk(appContext, id)
            if (validFile != null) {
                currentMap[id] = OfflineModelStatus.Ready(validFile.length(), validFile.absolutePath)
            } else {
                val existingStatus = currentMap[id]
                if (activeJobs[id]?.isActive == true && existingStatus is OfflineModelStatus.Downloading) {
                    // Keep active download progress intact
                } else {
                    val part = getTempFile(appContext, id)
                    if (part.exists() && part.length() > 0L) {
                        currentMap[id] = OfflineModelStatus.Error(
                            message = "Incomplete download. Tap Retry to resume.",
                            hasPartialBytes = true
                        )
                    } else if (existingStatus !is OfflineModelStatus.Error) {
                        currentMap[id] = OfflineModelStatus.NotDownloaded
                    }
                }
            }
        }
        _registryState.value = ModelRegistryState(hasScannedDisk = true, entries = currentMap)
        syncLegacyBridgeStatuses(appContext)
    }

    private fun updateModelStatus(model: OfflineModelId, status: OfflineModelStatus) {
        val updated = _registryState.value.entries.toMutableMap()
        updated[model] = status
        _registryState.value = _registryState.value.copy(hasScannedDisk = true, entries = updated)
        syncLegacySingleModel(model, status)
    }

    private fun syncLegacyBridgeStatuses(appContext: Context) {
        // Keep OnDeviceAiModelManager synchronized for legacy callers
        OnDeviceAiModelManager.initStatusOnceAsync(appContext)
        OfflineModelId.entries.forEach { id ->
            syncLegacySingleModel(id, _registryState.value.statusOf(id))
        }
    }

    private fun syncLegacySingleModel(id: OfflineModelId, status: OfflineModelStatus) {
        val legacyModel = when (id) {
            OfflineModelId.MIGAN_512 -> OnDeviceAiModel.MIGAN_EXTENDER
            OfflineModelId.MODNET_CUTOUT -> OnDeviceAiModel.MODNET_PERSON
            OfflineModelId.U2NETP_OBJECT -> OnDeviceAiModel.U2NETP_PRODUCT
            OfflineModelId.REALESR_X4V3 -> OnDeviceAiModel.REALESRGAN_X4
            OfflineModelId.LAMA_INT8, OfflineModelId.LAMA_FP32 -> null
        } ?: return

        val mapped = when (status) {
            is OfflineModelStatus.NotDownloaded -> OnDeviceModelState.NotDownloaded
            is OfflineModelStatus.Downloading -> OnDeviceModelState.Downloading(
                progress = status.progress,
                downloadedBytes = status.downloadedBytes,
                totalBytes = status.totalBytes
            )
            is OfflineModelStatus.Ready -> OnDeviceModelState.Ready(status.sizeBytes)
            is OfflineModelStatus.Error -> OnDeviceModelState.Error(status.message)
        }
        // Only propagate Downloading / Ready cleanly without clobbering existing larger REALESRGAN_X4 if separate
        if (id == OfflineModelId.MIGAN_512 || id == OfflineModelId.MODNET_CUTOUT || id == OfflineModelId.U2NETP_OBJECT) {
            OnDeviceAiModelManager.notifyModelState(legacyModel, mapped)
        }
    }

    fun startDownloadInBackground(context: Context, model: OfflineModelId) {
        val appContext = context.applicationContext
        cancelledIds.remove(model)
        if (activeJobs[model]?.isActive == true) return
        val job = scope.launch {
            ensureModelDownloaded(appContext, model)
        }
        activeJobs[model] = job
    }

    fun cancelDownload(context: Context, model: OfflineModelId) {
        cancelledIds.add(model)
        activeJobs.remove(model)?.cancel()
        scope.launch {
            val part = getTempFile(context.applicationContext, model)
            if (part.exists()) part.delete()
            scanDiskInternal(context.applicationContext)
        }
    }

    suspend fun deleteModel(context: Context, model: OfflineModelId): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        cancelDownload(appContext, model)
        downloadMutexes.getOrPut(model) { Mutex() }.withLock {
            closeSessionInternal(model)
            val dir = getModelsDir(appContext)
            var deleted = true
            listOfNotNull(model.fileName, model.legacyAliasFileName).forEach { name ->
                val f = File(dir, name)
                if (f.exists() && !f.delete()) deleted = false
            }
            val part = getTempFile(appContext, model)
            if (part.exists()) part.delete()
            updateModelStatus(model, OfflineModelStatus.NotDownloaded)
            deleted
        }
    }

    suspend fun ensureModelDownloaded(
        context: Context,
        model: OfflineModelId
    ): Result<File> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        cancelledIds.remove(model)
        downloadMutexes.getOrPut(model) { Mutex() }.withLock {
            val existing = findExistingValidFileOnDisk(appContext, model)
            if (existing != null) {
                updateModelStatus(model, OfflineModelStatus.Ready(existing.length(), existing.absolutePath))
                return@withLock Result.success(existing)
            }

            val targetFile = getPrimaryFile(appContext, model)
            val overrideUrl = testUrlOverride?.invoke(model)
            val urls = if (overrideUrl != null) {
                listOf(overrideUrl)
            } else {
                listOfNotNull(model.primaryUrl, model.fallbackUrl)
            }

            var lastError: Throwable? = null
            for (url in urls) {
                val res = downloadResumable(appContext, model, url, targetFile)
                if (res.isSuccess) return@withLock res
                val err = res.exceptionOrNull()
                if (err is CancellationException) throw err
                lastError = err
            }

            val msg = lastError?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Download failed for ${model.displayName}"
            val hasPart = getTempFile(appContext, model).let { it.exists() && it.length() > 0L }
            updateModelStatus(model, OfflineModelStatus.Error(msg, hasPartialBytes = hasPart))
            Result.failure(lastError ?: IllegalStateException(msg))
        }
    }

    private suspend fun downloadResumable(
        appContext: Context,
        model: OfflineModelId,
        url: String,
        targetFile: File,
        allowResume: Boolean = true
    ): Result<File> {
        val tempFile = getTempFile(appContext, model)
        if (!allowResume && tempFile.exists()) tempFile.delete()
        val existingBytes = if (allowResume && tempFile.exists() && tempFile.isFile) tempFile.length() else 0L
        val approxTotal = model.expectedApproxBytes.coerceAtLeast(1L)
        val minBytes = effectiveMinBytes(model)

        updateModelStatus(
            model,
            OfflineModelStatus.Downloading(
                progress = (existingBytes.toFloat() / approxTotal.toFloat()).coerceIn(0f, 0.99f),
                downloadedBytes = existingBytes,
                totalBytes = approxTotal
            )
        )

        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "GlassFinder/${BuildConfig.VERSION_NAME} (Android)")
                .apply {
                    if (existingBytes > 0L) header("Range", "bytes=$existingBytes-")
                }
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 416 && existingBytes > 0L) {
                    val serverTotal = parseTotalFromRange(resp.header("Content-Range"))
                    if (serverTotal != null && existingBytes == serverTotal && existingBytes >= minBytes) {
                        return commitDownloadedFile(tempFile, targetFile, model)
                    }
                    tempFile.delete()
                    return downloadResumable(appContext, model, url, targetFile, allowResume = false)
                }

                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("HTTP ${resp.code} from host"))
                }

                val body = resp.body ?: return Result.failure(IllegalStateException("Empty body"))
                val resuming = resp.code == 206 && existingBytes > 0L
                val bodyLen = body.contentLength()
                val expectedTotal = if (resuming) {
                    parseTotalFromRange(resp.header("Content-Range"))
                        ?: if (bodyLen > 0L) existingBytes + bodyLen else -1L
                } else {
                    if (bodyLen > 0L) bodyLen else -1L
                }
                val displayTotal = if (expectedTotal > 0L) expectedTotal else approxTotal
                var downloaded = if (resuming) existingBytes else 0L
                var lastEmit = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile, resuming).use { output ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n == -1) break
                            output.write(buf, 0, n)
                            downloaded += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 75L || (expectedTotal > 0L && downloaded >= expectedTotal)) {
                                lastEmit = now
                                updateModelStatus(
                                    model,
                                    OfflineModelStatus.Downloading(
                                        progress = (downloaded.toFloat() / displayTotal.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f),
                                        downloadedBytes = downloaded,
                                        totalBytes = displayTotal
                                    )
                                )
                            }
                        }
                        output.flush()
                    }
                }

                val actual = tempFile.length()
                if (expectedTotal > 0L && actual != expectedTotal) {
                    return Result.failure(IllegalStateException("Incomplete download ($actual/$expectedTotal bytes)"))
                }
                if (actual < minBytes) {
                    tempFile.delete()
                    return Result.failure(IllegalStateException("Downloaded file failed size check"))
                }

                commitDownloadedFile(tempFile, targetFile, model)
            }
        } catch (ce: CancellationException) {
            if (cancelledIds.contains(model)) {
                tempFile.delete()
            }
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            activeJobs.remove(model)
        }
    }

    private fun commitDownloadedFile(tempFile: File, targetFile: File, model: OfflineModelId): Result<File> {
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        updateModelStatus(model, OfflineModelStatus.Ready(targetFile.length(), targetFile.absolutePath))
        return Result.success(targetFile)
    }

    private fun parseTotalFromRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slash = header.lastIndexOf('/')
        if (slash < 0 || slash >= header.lastIndex) return null
        return header.substring(slash + 1).trim().toLongOrNull()?.takeIf { it > 0L }
    }

    /**
     * Returns a lazily created, cached [InspectedOrtSession] with dynamic input/output shape inspection.
     * Call ONLY on Dispatchers.IO / Dispatchers.Default when actual inference runs.
     */
    suspend fun getOrCreateSession(
        context: Context,
        model: OfflineModelId,
        preferNnapi: Boolean = false
    ): InspectedOrtSession = withContext(Dispatchers.IO) {
        cachedSessions[model]?.let { return@withContext it }

        sessionMutexes.getOrPut(model) { Mutex() }.withLock {
            cachedSessions[model]?.let { return@withLock it }

            val file = findExistingValidFileOnDisk(context.applicationContext, model)
                ?: throw IllegalStateException("${model.displayName} is not downloaded yet.")

            val env = cachedEnv ?: OrtEnvironment.getEnvironment().also { cachedEnv = it }
            val threads = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 4)

            val session = if (preferNnapi) {
                try {
                    val opts = OrtSession.SessionOptions().apply {
                        setIntraOpNumThreads(threads)
                        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                        addNnapi()
                    }
                    env.createSession(file.absolutePath, opts)
                } catch (_: Throwable) {
                    val cpuOpts = OrtSession.SessionOptions().apply {
                        setIntraOpNumThreads(threads)
                        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    }
                    env.createSession(file.absolutePath, cpuOpts)
                }
            } else {
                val cpuOpts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(threads)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                env.createSession(file.absolutePath, cpuOpts)
            }

            val inShapes = mutableMapOf<String, LongArray>()
            session.inputInfo.forEach { (k, v) ->
                (v.info as? TensorInfo)?.shape?.let { inShapes[k] = it }
            }
            val outShapes = mutableMapOf<String, LongArray>()
            session.outputInfo.forEach { (k, v) ->
                (v.info as? TensorInfo)?.shape?.let { outShapes[k] = it }
            }

            val inspected = InspectedOrtSession(
                env = env,
                session = session,
                inputShapes = inShapes,
                outputShapes = outShapes,
                backendLabel = "CPU (${threads}T)"
            )
            cachedSessions[model] = inspected
            inspected
        }
    }

    suspend fun recreateCpuSession(
        context: Context,
        model: OfflineModelId
    ): InspectedOrtSession = withContext(Dispatchers.IO) {
        closeSessionInternal(model)
        getOrCreateSession(context, model, preferNnapi = false)
    }

    private suspend fun closeSessionInternal(model: OfflineModelId) {
        sessionMutexes.getOrPut(model) { Mutex() }.withLock {
            try {
                cachedSessions.remove(model)?.session?.close()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Releases all cached OrtSessions immediately (invoked on `Application.onTrimMemory`).
     */
    fun releaseIdleSessions() {
        cachedSessions.keys.toList().forEach { id ->
            try {
                cachedSessions.remove(id)?.session?.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun formatSizeMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}

/**
 * Clean Material 3 ModalBottomSheet for inspecting, downloading, resuming, or deleting
 * optional on-device ONNX AI models (accessible from Photo Studio Hub top bar).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineModelManagerSheet(
    onDismiss: () -> Unit,
    showSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = NeoTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val registryState by OfflineModelManager.registryState.collectAsStateWithLifecycle()
    var mobileDataConfirmModel by remember { mutableStateOf<OfflineModelId?>(null) }

    LaunchedEffect(Unit) {
        OfflineModelManager.refreshAsync(context)
    }

    fun requestDownload(model: OfflineModelId) {
        if (model.requiresMobileDataWarning && NetworkMonitor.isOnMobileData(context)) {
            mobileDataConfirmModel = model
        } else {
            OfflineModelManager.startDownloadInBackground(context, model)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.background,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.56f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.border) },
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("offline_model_manager_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "OFFLINE AI MODELS",
                        style = NeoTextStyles.ScreenTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${registryState.readyCount} of ${OfflineModelId.entries.size} downloaded · ${OfflineModelManager.formatSizeMb(registryState.totalDownloadedBytes)} on device",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                    },
                    modifier = Modifier.testTag("offline_model_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close model manager",
                        tint = colors.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = OfflineModelId.entries,
                    key = { it.id },
                    contentType = { "model_row" }
                ) { model ->
                    OfflineModelManagerRow(
                        model = model,
                        status = registryState.statusOf(model),
                        onDownload = { requestDownload(model) },
                        onCancel = { OfflineModelManager.cancelDownload(context, model) },
                        onDelete = {
                            scope.launch {
                                OfflineModelManager.deleteModel(context, model)
                                showSnackbar("${model.displayName} removed")
                            }
                        }
                    )
                }
            }
        }
    }

    mobileDataConfirmModel?.let { target ->
        AlertDialog(
            onDismissRequest = { mobileDataConfirmModel = null },
            containerColor = colors.card,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Download ${target.badgeText} on mobile data?") },
            text = {
                Text("${target.displayName} uses ${target.badgeText}. Continue downloading over cellular data?")
            },
            dismissButton = {
                TextButton(onClick = { mobileDataConfirmModel = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val m = target
                    mobileDataConfirmModel = null
                    OfflineModelManager.startDownloadInBackground(context, m)
                }) {
                    Text("Download", color = colors.accent, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun OfflineModelManagerRow(
    model: OfflineModelId,
    status: OfflineModelStatus,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = NeoTheme.colors
    val icon: ImageVector = when (model) {
        OfflineModelId.LAMA_INT8, OfflineModelId.LAMA_FP32, OfflineModelId.MIGAN_512 -> Icons.Default.AutoFixHigh
        OfflineModelId.MODNET_CUTOUT -> Icons.Default.BlurOn
        OfflineModelId.U2NETP_OBJECT -> Icons.Default.Inventory2
        OfflineModelId.REALESR_X4V3 -> Icons.Default.HighQuality
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offline_model_row_${model.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.accentContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = model.displayName,
                            tint = colors.onAccentContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = model.displayName,
                            style = NeoTextStyles.RowTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.secondaryCard
                        ) {
                            Text(
                                text = model.categoryLabel,
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp),
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = model.description,
                        style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (status) {
                    is OfflineModelStatus.Ready -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Ready offline",
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(18.dp)
                            )
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.testTag("offline_model_delete_${model.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete ${model.displayName}",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }

                    is OfflineModelStatus.Downloading -> {
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("offline_model_cancel_${model.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel download",
                                tint = colors.textPrimary
                            )
                        }
                    }

                    is OfflineModelStatus.Error -> {
                        Surface(
                            onClick = onDownload,
                            shape = RoundedCornerShape(10.dp),
                            color = colors.error.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.5f)),
                            modifier = Modifier.testTag("offline_model_retry_${model.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Retry",
                                    tint = colors.error,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Retry",
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                    color = colors.error
                                )
                            }
                        }
                    }

                    OfflineModelStatus.NotDownloaded -> {
                        Surface(
                            onClick = onDownload,
                            shape = RoundedCornerShape(10.dp),
                            color = colors.accentContainer,
                            modifier = Modifier.testTag("offline_model_download_${model.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download ${model.badgeText}",
                                    tint = colors.onAccentContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = model.badgeText,
                                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                    color = colors.onAccentContainer
                                )
                            }
                        }
                    }
                }
            }

            if (status is OfflineModelStatus.Downloading) {
                val pct = (status.progress * 100f).roundToInt().coerceIn(0, 100)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    LinearProgressIndicator(
                        progress = { status.progress.coerceIn(0.03f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = colors.accent,
                        trackColor = colors.secondaryCard
                    )
                    Text(
                        text = "$pct% · ${OfflineModelManager.formatSizeMb(status.downloadedBytes)} / ${OfflineModelManager.formatSizeMb(status.totalBytes)}",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp),
                        color = colors.textSecondary
                    )
                }
            } else if (status is OfflineModelStatus.Ready) {
                Text(
                    text = "Ready offline · ${OfflineModelManager.formatSizeMb(status.sizeBytes)}",
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp),
                    color = Color(0xFF10B981)
                )
            } else if (status is OfflineModelStatus.Error) {
                Text(
                    text = status.message,
                    style = NeoTextStyles.Subtitle.copy(fontSize = 10.5.sp),
                    color = colors.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
