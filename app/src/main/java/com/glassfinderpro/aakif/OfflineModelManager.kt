package com.glassfinderpro.aakif

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import androidx.compose.runtime.Immutable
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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Verified downloadable on-device ONNX AI models stored inside `filesDir/ai_models/`.
 * All models run 100% offline once downloaded. Zero API keys required.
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
    val expectedSha256: String? = null,
    val isRecommended: Boolean = false,
    val badgeText: String
) {
    LAMA_INT8(
        id = "lama_512_int8",
        displayName = "LaMa 512 INT8",
        description = "Clean scene outpainting & object removal (1x4x512x512)",
        categoryLabel = "Inpaint",
        fileName = "lama_512_int8.onnx",
        primaryUrl = "https://huggingface.co/g-ronimo/lama/resolve/main/lama_512_int8.onnx",
        expectedApproxBytes = 62_074_990L,
        minValidBytes = 45_000_000L,
        expectedSha256 = "cab19978adc306622fe37ef60d4a52103b99c98141d499c2a2366a7ed1255dbe",
        isRecommended = true,
        badgeText = "59.2 MB"
    ),
    LAMA_FP32(
        id = "lama_fp32",
        displayName = "LaMa FP32 Ultra",
        description = "Studio full-precision inpainting for dense scenes",
        categoryLabel = "Inpaint",
        fileName = "lama_fp32.onnx",
        primaryUrl = "https://huggingface.co/Carve/LaMa-ONNX/resolve/main/lama_fp32.onnx",
        expectedApproxBytes = 218_000_000L,
        minValidBytes = 180_000_000L,
        expectedSha256 = null,
        isRecommended = false,
        badgeText = "208 MB"
    ),
    MIGAN_512(
        id = "migan_512",
        displayName = "MI-GAN 512 Fast",
        description = "Lightweight fast backup extender & object eraser",
        categoryLabel = "Inpaint",
        fileName = "migan.onnx",
        legacyAliasFileName = "migan_pipeline_v2.onnx",
        primaryUrl = "https://huggingface.co/imagingforgood/mi-gan-512-onnx/resolve/main/migan.onnx",
        fallbackUrl = "https://huggingface.co/andraniksargsyan/migan/resolve/main/migan_pipeline_v2.onnx",
        expectedApproxBytes = 28_079_181L,
        minValidBytes = 20_000_000L,
        expectedSha256 = null,
        isRecommended = false,
        badgeText = "26.8 MB"
    ),
    MODNET_CUTOUT(
        id = "modnet",
        displayName = "MODNet HD Hair",
        description = "Fine hair strand & portrait alpha matting (512px)",
        categoryLabel = "Cutout",
        fileName = "modnet.onnx",
        legacyAliasFileName = "modnet_person.onnx",
        primaryUrl = "https://huggingface.co/Xenova/modnet/resolve/main/onnx/model.onnx",
        fallbackUrl = "https://huggingface.co/gradio/Modnet/resolve/main/modnet.onnx",
        expectedApproxBytes = 25_888_640L,
        minValidBytes = 22_000_000L,
        expectedSha256 = "07c308cf0fc7e6e8b2065a12ed7fc07e1de8febb7dc7839d7b7f15dd66584df9",
        isRecommended = false,
        badgeText = "24.7 MB"
    ),
    MODNET_Q8(
        id = "modnet_q8",
        displayName = "MODNet Fast Q8",
        description = "Compact quantized hair & portrait matting (6.6 MB)",
        categoryLabel = "Cutout",
        fileName = "modnet_q8.onnx",
        primaryUrl = "https://huggingface.co/Xenova/modnet/resolve/main/onnx/model_quantized.onnx",
        expectedApproxBytes = 6_630_000L,
        minValidBytes = 5_000_000L,
        expectedSha256 = null,
        isRecommended = true,
        badgeText = "6.6 MB"
    ),
    U2NETP_OBJECT(
        id = "u2netp",
        displayName = "U²-Netp Object",
        description = "Compact 320px cutout for phones, products & documents",
        categoryLabel = "Cutout",
        fileName = "u2netp.onnx",
        primaryUrl = "https://huggingface.co/momoapps/optimix-models/resolve/main/u2netp.onnx",
        fallbackUrl = "https://github.com/danielgatis/rembg/releases/download/v0.0.0/u2netp.onnx",
        expectedApproxBytes = 4_574_861L,
        minValidBytes = 4_000_000L,
        expectedSha256 = "309c8469258dda742793dce0ebea8e6dd393174f89934733ecc8b14c76f4ddd8",
        isRecommended = true,
        badgeText = "4.4 MB"
    ),
    RMBG_1_4_Q8(
        id = "rmbg_1_4_q8",
        displayName = "RMBG-1.4 Q8",
        description = "High-precision 1024px studio background removal",
        categoryLabel = "Cutout",
        fileName = "rmbg_1_4_q8.onnx",
        primaryUrl = "https://huggingface.co/briaai/RMBG-1.4/resolve/main/onnx/model_quantized.onnx",
        expectedApproxBytes = 44_403_226L,
        minValidBytes = 38_000_000L,
        expectedSha256 = "a6648479275dfd0ede0f3a8abc20aa5c437b394681b05e5af6d268250aaf40f3",
        isRecommended = false,
        badgeText = "42.3 MB"
    ),
    REALESR_X4V3(
        id = "realesr_x4v3",
        displayName = "Real-ESRGAN x4v3",
        description = "Tiled 128px crisp 2×/4× photo upscaler (4.9 MB)",
        categoryLabel = "Enhance",
        fileName = "realesr-general-x4v3.onnx",
        legacyAliasFileName = "realesrgan_x4.onnx",
        primaryUrl = "https://huggingface.co/momoapps/optimix-models/resolve/main/realesr-general-x4v3.onnx",
        fallbackUrl = "https://huggingface.co/SteveShines-0123/realesr-general-x4v3-onnx/resolve/main/realesr-general-x4v3.onnx",
        expectedApproxBytes = 4_870_000L,
        minValidBytes = 4_000_000L,
        expectedSha256 = "7b10e80021ec3e0ff35017ae5022791879d93a799b2e201e1010a37510202266",
        isRecommended = true,
        badgeText = "4.9 MB"
    ),
    GFPGAN_V1_4_INT8(
        id = "gfpgan_v1_4_int8",
        displayName = "GFPGAN v1.4 Face",
        description = "Restore blurry eyes & skin on aligned face crops",
        categoryLabel = "Enhance",
        fileName = "gfpgan-v1.4-int8.onnx",
        primaryUrl = "https://huggingface.co/momoapps/optimix-models/resolve/main/gfpgan-v1.4-int8.onnx",
        expectedApproxBytes = 85_600_000L,
        minValidBytes = 70_000_000L,
        expectedSha256 = null,
        isRecommended = false,
        badgeText = "81.6 MB"
    ),
    DDCOLOR_TINY_INT8(
        id = "ddcolor_tiny_int8",
        displayName = "DDColor B&W",
        description = "Colorize vintage B&W photos preserving luminance L",
        categoryLabel = "Enhance",
        fileName = "ddcolor-paper-tiny-int8.onnx",
        primaryUrl = "https://huggingface.co/momoapps/optimix-models/resolve/main/ddcolor-paper-tiny-int8.onnx",
        expectedApproxBytes = 56_619_279L,
        minValidBytes = 48_000_000L,
        expectedSha256 = "29f3a5f5f794959faebaf034a142c34712833623f9ce672f6ef8f0a8ae8e5f5a",
        isRecommended = false,
        badgeText = "54.0 MB"
    ),
    DEPTH_ANYTHING_V2_SMALL(
        id = "depth_anything_v2_small",
        displayName = "Depth Anything V2",
        description = "Relative depth map for realistic DSLR lens bokeh",
        categoryLabel = "Bokeh",
        fileName = "depth-anything-v2-small.onnx",
        primaryUrl = "https://huggingface.co/onnx-community/depth-anything-v2-small/resolve/main/onnx/model.onnx",
        expectedApproxBytes = 99_100_000L,
        minValidBytes = 80_000_000L,
        expectedSha256 = "afb6a5c28f3b6bf1618c6e43f02073ef9dfdc70e937502d51603e57b0a1df10c",
        isRecommended = false,
        badgeText = "94.5 MB"
    );

    val requiresMobileDataWarning: Boolean
        get() = expectedApproxBytes > OfflineModelManager.MOBILE_DATA_WARNING_BYTES

    companion object {
        val recommendedPack: List<OfflineModelId>
            get() = entries.filter { it.isRecommended }

        val folderDownloadOrder: List<OfflineModelId>
            get() = entries.filter { it != LAMA_FP32 } + LAMA_FP32
    }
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

    val downloadingCount: Int
        get() = entries.values.count { it is OfflineModelStatus.Downloading }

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
 * Multi-Model Offline ONNX Folder Manager (`context.filesDir/ai_models/`).
 *
 * Guarantees:
 * - ZERO main-thread disk I/O or `OrtEnvironment` initialization.
 * - Streamed OkHttp resumable downloads to `<file>.part` with byte count + SHA-256 verification.
 * - Atomic rename commit to final file; failed SHA-256 cleans bad temp bytes cleanly.
 * - Supports Download All, Recommended Pack, Cancel, Retry, Delete, and live folder storage readout.
 * - Lazy `OrtSession` cache with dynamic `inputInfo` / `outputInfo` inspection and `releaseIdleSessions()`.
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
    internal var testSkipSha256ForTesting: Boolean = false

    @Volatile
    internal var testUrlOverride: ((OfflineModelId) -> String)? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(150, TimeUnit.SECONDS)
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
     * Checks either primary filename or legacy alias. Call ONLY off the main thread.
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
     * Best available offline inpainting model (`LAMA_FP32` > `LAMA_INT8` > `MIGAN_512`) from cache.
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
     * Best available hair/portrait cutout model from cache.
     */
    fun bestReadyPortraitCutoutCached(): OfflineModelId? {
        val state = _registryState.value
        return when {
            state.isReady(OfflineModelId.RMBG_1_4_Q8) -> OfflineModelId.RMBG_1_4_Q8
            state.isReady(OfflineModelId.MODNET_CUTOUT) -> OfflineModelId.MODNET_CUTOUT
            state.isReady(OfflineModelId.MODNET_Q8) -> OfflineModelId.MODNET_Q8
            else -> null
        }
    }

    /**
     * Pre-caches disk availability asynchronously on Dispatchers.IO without blocking Frame 1.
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
                    // Keep active progress state intact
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
            else -> null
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

    fun startPackDownloadInBackground(context: Context, models: List<OfflineModelId>) {
        val appContext = context.applicationContext
        models.forEach { model ->
            if (!isReadyCached(model)) {
                startDownloadInBackground(appContext, model)
            }
        }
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
                        return verifyAndCommit(tempFile, targetFile, model)
                    }
                    tempFile.delete()
                    return downloadResumable(appContext, model, url, targetFile, allowResume = false)
                }

                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("HTTP ${resp.code} from model host"))
                }

                val body = resp.body ?: return Result.failure(IllegalStateException("Empty response body"))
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
                    return Result.failure(IllegalStateException("File failed size check"))
                }

                verifyAndCommit(tempFile, targetFile, model)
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

    private fun verifyAndCommit(tempFile: File, targetFile: File, model: OfflineModelId): Result<File> {
        val expectedHash = model.expectedSha256
        if (!testSkipSha256ForTesting && !expectedHash.isNullOrBlank() && testUrlOverride == null) {
            val actualHash = computeSha256Hex(tempFile)
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                tempFile.delete()
                return Result.failure(IllegalStateException("Checksum mismatch; please retry download"))
            }
        }
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        updateModelStatus(model, OfflineModelStatus.Ready(targetFile.length(), targetFile.absolutePath))
        return Result.success(targetFile)
    }

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun parseTotalFromRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slash = header.lastIndexOf('/')
        if (slash < 0 || slash >= header.lastIndex) return null
        return header.substring(slash + 1).trim().toLongOrNull()?.takeIf { it > 0L }
    }

    /**
     * Returns a lazily created, cached [InspectedOrtSession] with dynamic input/output shape inspection.
     * Call ONLY on Dispatchers.IO / Dispatchers.Default.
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
     * Releases all cached `OrtSession`s immediately (called from `Application.onTrimMemory` / `onCleared`).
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
