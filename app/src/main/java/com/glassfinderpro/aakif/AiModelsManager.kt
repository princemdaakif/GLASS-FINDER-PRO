package com.glassfinderpro.aakif

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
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
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * All on-device ONNX AI models bundled on demand and managed in Settings -> Performance and Data.
 */
enum class OnDeviceAiModel(
    val id: String,
    val displayName: String,
    val toolLabel: String,
    val fileName: String,
    val primaryUrl: String,
    val fallbackUrl: String?,
    val expectedApproxBytes: Long,
    val minValidBytes: Long
) {
    MIGAN_EXTENDER(
        id = "migan_extender",
        displayName = "MI-GAN v2",
        toolLabel = "AI PHOTO EXTENDER",
        fileName = "migan_pipeline_v2.onnx",
        primaryUrl = "https://huggingface.co/andraniksargsyan/migan/resolve/main/migan_pipeline_v2.onnx",
        fallbackUrl = null,
        expectedApproxBytes = 28_079_181L,
        minValidBytes = 25_000_000L
    ),
    MODNET_PERSON(
        id = "modnet_person",
        displayName = "MODNet Portrait",
        toolLabel = "BLUR BACKGROUND · PERSON",
        fileName = "modnet_person.onnx",
        primaryUrl = "https://huggingface.co/Xenova/modnet/resolve/main/onnx/model.onnx",
        fallbackUrl = null,
        expectedApproxBytes = 25_888_640L,
        minValidBytes = 22_000_000L
    ),
    U2NETP_PRODUCT(
        id = "u2netp_product",
        displayName = "U-2-Net Small",
        toolLabel = "BLUR BACKGROUND · PRODUCT",
        fileName = "u2netp.onnx",
        primaryUrl = "https://github.com/danielgatis/rembg/releases/download/v0.0.0/u2netp.onnx",
        fallbackUrl = "https://huggingface.co/tomjackson2023/rembg/resolve/main/u2netp.onnx",
        expectedApproxBytes = 4_574_861L,
        minValidBytes = 4_000_000L
    ),
    REALESRGAN_X4(
        id = "realesrgan_x4",
        displayName = "Real-ESRGAN x4",
        toolLabel = "IMAGE UPSCALER · 2X / 4X",
        fileName = "realesrgan_x4.onnx",
        primaryUrl = "https://huggingface.co/lxfater/inpaint-web/resolve/main/realesrgan-x4.onnx",
        fallbackUrl = null,
        expectedApproxBytes = 67_051_787L,
        minValidBytes = 60_000_000L
    );

    val requiresMobileDataWarning: Boolean
        get() = expectedApproxBytes > OnDeviceAiModelManager.MOBILE_DATA_WARNING_THRESHOLD_BYTES

    companion object {
        fun fromId(id: String?): OnDeviceAiModel? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Shared download/storage/session state for any on-device ONNX model.
 */
sealed class OnDeviceModelState {
    data object NotDownloaded : OnDeviceModelState()
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : OnDeviceModelState()

    data class Ready(val sizeBytes: Long) : OnDeviceModelState()
    data class Error(val message: String) : OnDeviceModelState()
}

/**
 * Loaded ONNX Runtime session bundled with its verified execution backend label ("CPU" or "GPU/NNAPI").
 */
data class LoadedOrtSession(
    val env: OrtEnvironment,
    val session: OrtSession,
    val backendLabel: String,
    val isNnapi: Boolean
)

/**
 * Unified manager for downloading, verifying, resuming, caching, deleting, and running
 * on-device ONNX Runtime models.
 *
 * Startup & status rules:
 * - Zero ONNX/AI initialization at cold start.
 * - Saved model files on disk are re-verified whenever the Toolkit opens or the app restarts,
 *   so downloaded tools never ask to download again (even offline).
 * - Background downloads run through [ModelDownloadWorker] (WorkManager) and resume partial
 *   downloads via HTTP Range headers if interrupted or retried.
 * - Shared models (e.g. MI-GAN shared by AI Photo Extender & AI Magic Eraser) download once
 *   and update all subscribing tools simultaneously.
 */
object OnDeviceAiModelManager {

    private const val MODEL_DIR_NAME = "ai_models"
    const val MOBILE_DATA_WARNING_THRESHOLD_BYTES: Long = 50L * 1_000_000L

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val hasScannedFilesOnce = AtomicBoolean(false)

    private val stateFlows = ConcurrentHashMap<OnDeviceAiModel, MutableStateFlow<OnDeviceModelState>>()
    private val downloadMutexes = ConcurrentHashMap<OnDeviceAiModel, Mutex>()
    private val sessionMutexes = ConcurrentHashMap<OnDeviceAiModel, Mutex>()
    private val activeJobs = ConcurrentHashMap<OnDeviceAiModel, Job>()
    private val explicitlyCancelled = ConcurrentHashMap.newKeySet<OnDeviceAiModel>()
    private val cachedSessions = ConcurrentHashMap<OnDeviceAiModel, LoadedOrtSession>()
    private val warmedModels = ConcurrentHashMap.newKeySet<OnDeviceAiModel>()
    private val warmupInFlight = ConcurrentHashMap.newKeySet<OnDeviceAiModel>()

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var cachedEnv: OrtEnvironment? = null

    @Volatile
    internal var testMinValidBytesOverride: Map<OnDeviceAiModel, Long>? = null

    @Volatile
    internal var testUrlOverride: ((OnDeviceAiModel) -> String)? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private fun effectiveMinValidBytes(model: OnDeviceAiModel): Long {
        return testMinValidBytesOverride?.get(model) ?: model.minValidBytes
    }

    fun isExplicitlyCancelled(model: OnDeviceAiModel): Boolean {
        return explicitlyCancelled.contains(model)
    }

    fun optimalCpuThreads(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        return (cores - 1).coerceAtLeast(1)
    }

    fun observeState(model: OnDeviceAiModel): StateFlow<OnDeviceModelState> {
        return getMutableState(model).asStateFlow()
    }

    /**
     * Pure in-memory check (zero disk I/O; safe on any thread).
     */
    fun isModelReadyCached(model: OnDeviceAiModel): Boolean {
        return getMutableState(model).value is OnDeviceModelState.Ready
    }

    /**
     * Pushes a live state update directly into the in-memory StateFlow
     * (used so MiganModelManager and OnDeviceAiModelManager stay 100% synchronized in real time).
     */
    fun notifyModelState(model: OnDeviceAiModel, state: OnDeviceModelState) {
        getMutableState(model).value = state
    }

    private fun emitState(model: OnDeviceAiModel, state: OnDeviceModelState) {
        getMutableState(model).value = state
        if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
            MiganModelManager.syncStateFromExternal(state)
        }
    }

    private fun getMutableState(model: OnDeviceAiModel): MutableStateFlow<OnDeviceModelState> {
        return stateFlows.getOrPut(model) { MutableStateFlow(OnDeviceModelState.NotDownloaded) }
    }

    private fun getDownloadMutex(model: OnDeviceAiModel): Mutex {
        return downloadMutexes.getOrPut(model) { Mutex() }
    }

    private fun getSessionMutex(model: OnDeviceAiModel): Mutex {
        return sessionMutexes.getOrPut(model) { Mutex() }
    }

    fun getModelFile(context: Context, model: OnDeviceAiModel): File {
        val dir = File(context.applicationContext.filesDir, MODEL_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, model.fileName)
    }

    internal fun getTempFile(context: Context, model: OnDeviceAiModel): File {
        val dir = File(context.applicationContext.filesDir, MODEL_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${model.fileName}.part")
    }

    /**
     * Checks disk validity of a model file. Call ONLY from a background thread (Dispatchers.IO).
     */
    fun isModelReady(context: Context, model: OnDeviceAiModel): Boolean {
        val file = getModelFile(context, model)
        return file.exists() && file.isFile && file.canRead() && file.length() >= effectiveMinValidBytes(model)
    }

    /**
     * Checks all model files ONCE on a background thread at app startup.
     * Never loads ONNX Runtime or creates sessions. Subsequent calls are instant no-ops.
     */
    fun initStatusOnceAsync(context: Context) {
        val appContext = context.applicationContext
        appContextRef = appContext
        if (!hasScannedFilesOnce.compareAndSet(false, true)) return
        managerScope.launch {
            reconcileWithDiskAndWorkInternal(appContext)
        }
    }

    /**
     * Refreshes one model's file status on Dispatchers.IO (never blocks main thread).
     */
    suspend fun refreshStatusAsync(context: Context, model: OnDeviceAiModel) = withContext(Dispatchers.IO) {
        appContextRef = context.applicationContext
        scanModelFileOnIo(context.applicationContext, model)
    }

    /**
     * Refreshes all models on Dispatchers.IO and reconciles with any active WorkManager jobs.
     * Called every time the Toolkit sheet opens so downloaded tools never ask again.
     */
    suspend fun refreshAllStatusesAsync(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        appContextRef = appContext
        reconcileWithDiskAndWorkInternal(appContext)
    }

    private fun reconcileWithDiskAndWorkInternal(appContext: Context) {
        OnDeviceAiModel.entries.forEach { model ->
            val targetFile = getModelFile(appContext, model)
            val minValid = effectiveMinValidBytes(model)
            if (targetFile.exists() && targetFile.isFile && targetFile.canRead() && targetFile.length() >= minValid) {
                emitState(model, OnDeviceModelState.Ready(targetFile.length()))
                return@forEach
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }

            val current = getMutableState(model).value
            if (activeJobs[model]?.isActive == true && current is OnDeviceModelState.Downloading) {
                return@forEach
            }

            val isWorkActive = isWorkManagerDownloadActive(appContext, model)
            if (isWorkActive) {
                val partBytes = getTempFile(appContext, model).takeIf { it.exists() }?.length() ?: 0L
                val total = model.expectedApproxBytes.coerceAtLeast(1L)
                val progress = (partBytes.toFloat() / total.toFloat()).coerceIn(0f, 0.99f)
                emitState(
                    model,
                    OnDeviceModelState.Downloading(
                        progress = progress,
                        downloadedBytes = partBytes,
                        totalBytes = total
                    )
                )
            } else if (current is OnDeviceModelState.Error) {
                // Keep Error ("Retry") state so user can resume from partial .part bytes
                emitState(model, current)
            } else {
                val partFile = getTempFile(appContext, model)
                if (partFile.exists() && partFile.isFile && partFile.length() > 0L) {
                    emitState(model, OnDeviceModelState.Error("Download incomplete. Tap Retry to resume."))
                } else {
                    emitState(model, OnDeviceModelState.NotDownloaded)
                }
            }
        }
    }

    private fun isWorkManagerDownloadActive(appContext: Context, model: OnDeviceAiModel): Boolean {
        return try {
            val infos = androidx.work.WorkManager.getInstance(appContext)
                .getWorkInfosForUniqueWork(ModelDownloadWorker.uniqueWorkName(model))
                .get(1500L, TimeUnit.MILLISECONDS)
            infos.any { info ->
                info.state == androidx.work.WorkInfo.State.RUNNING ||
                    info.state == androidx.work.WorkInfo.State.ENQUEUED
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun scanModelFileOnIo(appContext: Context, model: OnDeviceAiModel) {
        val flow = getMutableState(model)
        if (flow.value is OnDeviceModelState.Downloading && activeJobs[model]?.isActive == true) return
        val file = getModelFile(appContext, model)
        val newState = if (file.exists() && file.isFile && file.canRead() && file.length() >= effectiveMinValidBytes(model)) {
            OnDeviceModelState.Ready(file.length())
        } else {
            if (file.exists()) file.delete()
            OnDeviceModelState.NotDownloaded
        }
        emitState(model, newState)
    }

    /**
     * Starts or resumes a background WorkManager download for [model].
     * Continues running even if the Toolkit sheet or app is closed.
     */
    fun startBackgroundDownload(context: Context, model: OnDeviceAiModel) {
        val appContext = context.applicationContext
        appContextRef = appContext
        explicitlyCancelled.remove(model)

        // Fast check in-memory
        if (getMutableState(model).value is OnDeviceModelState.Ready) return
        if (activeJobs[model]?.isActive == true) return

        val partBytes = try {
            getTempFile(appContext, model).takeIf { it.exists() }?.length() ?: 0L
        } catch (_: Throwable) {
            0L
        }
        val total = model.expectedApproxBytes.coerceAtLeast(1L)
        val initialProgress = (partBytes.toFloat() / total.toFloat()).coerceIn(0f, 0.99f)
        emitState(
            model,
            OnDeviceModelState.Downloading(
                progress = initialProgress,
                downloadedBytes = partBytes,
                totalBytes = total
            )
        )

        managerScope.launch {
            if (isModelReady(appContext, model)) {
                val file = getModelFile(appContext, model)
                emitState(model, OnDeviceModelState.Ready(file.length()))
                return@launch
            }
            ModelDownloadWorker.enqueue(appContext, model)
        }
    }

    fun cancelDownload(model: OnDeviceAiModel, context: Context? = null) {
        val ctx = context?.applicationContext ?: appContextRef
        explicitlyCancelled.add(model)
        activeJobs.remove(model)?.cancel()
        if (ctx != null) {
            ModelDownloadWorker.cancel(ctx, model)
        }
        if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
            MiganModelManager.cancelDownload()
        }
        if (ctx != null) {
            managerScope.launch {
                val tempFile = getTempFile(ctx, model)
                if (tempFile.exists()) tempFile.delete()
                scanModelFileOnIo(ctx, model)
            }
        } else {
            emitState(model, OnDeviceModelState.NotDownloaded)
        }
    }

    suspend fun ensureModelDownloaded(
        context: Context,
        model: OnDeviceAiModel,
        forceRedownload: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        appContextRef = appContext
        explicitlyCancelled.remove(model)

        getDownloadMutex(model).withLock {
            val targetFile = getModelFile(appContext, model)
            val minValid = effectiveMinValidBytes(model)
            if (!forceRedownload && targetFile.exists() && targetFile.isFile && targetFile.length() >= minValid) {
                emitState(model, OnDeviceModelState.Ready(targetFile.length()))
                return@withLock Result.success(targetFile)
            }

            if (forceRedownload) {
                closeSessionInternal(model)
                val temp = getTempFile(appContext, model)
                if (temp.exists()) temp.delete()
            }

            val overrideUrl = testUrlOverride?.invoke(model)
            val urls = if (overrideUrl != null) {
                listOf(overrideUrl)
            } else {
                listOfNotNull(model.primaryUrl, model.fallbackUrl)
            }
            var lastFailure: Throwable? = null

            for (url in urls) {
                val result = downloadFromUrl(
                    appContext = appContext,
                    model = model,
                    url = url,
                    targetFile = targetFile,
                    allowResume = !forceRedownload
                )
                if (result.isSuccess) {
                    return@withLock result
                }
                val ex = result.exceptionOrNull()
                if (ex is CancellationException) throw ex
                lastFailure = ex
            }

            val msg = lastFailure?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Failed to download ${model.displayName}."
            emitState(model, OnDeviceModelState.Error(msg))
            Result.failure(lastFailure ?: IllegalStateException(msg))
        }
    }

    private suspend fun downloadFromUrl(
        appContext: Context,
        model: OnDeviceAiModel,
        url: String,
        targetFile: File,
        allowResume: Boolean
    ): Result<File> {
        val tempFile = getTempFile(appContext, model)
        val minValid = effectiveMinValidBytes(model)
        if (!allowResume && tempFile.exists()) {
            tempFile.delete()
        }

        val existingBytes = if (allowResume && tempFile.exists() && tempFile.isFile) {
            tempFile.length().coerceAtLeast(0L)
        } else {
            0L
        }

        currentCoroutineContext()[Job]?.let { activeJobs[model] = it }
        val approxTotal = model.expectedApproxBytes.coerceAtLeast(1L)
        emitState(
            model,
            OnDeviceModelState.Downloading(
                progress = (existingBytes.toFloat() / approxTotal.toFloat()).coerceIn(0f, 0.99f),
                downloadedBytes = existingBytes,
                totalBytes = approxTotal
            )
        )

        return try {
            val requestBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", "GlassFinder/${BuildConfig.VERSION_NAME} (Android)")
            if (existingBytes > 0L) {
                requestBuilder.header("Range", "bytes=$existingBytes-")
            }

            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                // Handle HTTP 416 Range Not Satisfiable (partial file already at or past server size)
                if (response.code == 416 && existingBytes > 0L) {
                    val serverTotal = parseTotalFromContentRange(response.header("Content-Range"))
                    if (serverTotal != null && existingBytes == serverTotal && existingBytes >= minValid) {
                        return commitVerifiedFile(tempFile, targetFile, model)
                    }
                    // Corrupt partial file: delete and retry cleanly from byte 0
                    tempFile.delete()
                    return downloadFromUrl(appContext, model, url, targetFile, allowResume = false)
                }

                if (!response.isSuccessful) {
                    return Result.failure(
                        IllegalStateException("Download failed (HTTP ${response.code}). Check internet connection.")
                    )
                }

                val body = response.body
                    ?: return Result.failure(IllegalStateException("Empty response from model host."))

                val isResuming = response.code == 206 && existingBytes > 0L
                val bodyLength = body.contentLength()
                val expectedTotalBytes = if (isResuming) {
                    parseTotalFromContentRange(response.header("Content-Range"))
                        ?: if (bodyLength > 0L) existingBytes + bodyLength else -1L
                } else {
                    if (bodyLength > 0L) bodyLength else -1L
                }
                val displayTotal = if (expectedTotalBytes > 0L) expectedTotalBytes else model.expectedApproxBytes
                var downloadedBytes = if (isResuming) existingBytes else 0L
                var lastEmit = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile, isResuming).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 75L || (expectedTotalBytes > 0L && downloadedBytes >= expectedTotalBytes)) {
                                lastEmit = now
                                val progress = (downloadedBytes.toFloat() / displayTotal.toFloat().coerceAtLeast(1f))
                                    .coerceIn(0f, 1f)
                                emitState(
                                    model,
                                    OnDeviceModelState.Downloading(
                                        progress = progress,
                                        downloadedBytes = downloadedBytes,
                                        totalBytes = displayTotal
                                    )
                                )
                            }
                        }
                        output.flush()
                    }
                }

                val actualSize = tempFile.length()
                if (expectedTotalBytes > 0L && actualSize != expectedTotalBytes) {
                    // Keep partial tempFile on disk so Retry resumes cleanly from actualSize
                    return Result.failure(
                        IllegalStateException("Incomplete download ($actualSize / $expectedTotalBytes bytes).")
                    )
                }
                if (actualSize < minValid) {
                    tempFile.delete()
                    return Result.failure(
                        IllegalStateException("Model file size check failed (${formatMegabytes(actualSize)}).")
                    )
                }

                commitVerifiedFile(tempFile, targetFile, model)
            }
        } catch (ce: CancellationException) {
            if (explicitlyCancelled.contains(model)) {
                tempFile.delete()
                scanModelFileOnIo(appContext, model)
            }
            throw ce
        } catch (e: Exception) {
            // Preserve partial tempFile on disk so Retry / WorkManager resumes via Range header
            Result.failure(e)
        } finally {
            activeJobs.remove(model)
        }
    }

    private fun commitVerifiedFile(
        tempFile: File,
        targetFile: File,
        model: OnDeviceAiModel
    ): Result<File> {
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        emitState(model, OnDeviceModelState.Ready(targetFile.length()))
        return Result.success(targetFile)
    }

    private fun parseTotalFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slash = header.lastIndexOf('/')
        if (slash < 0 || slash >= header.lastIndex) return null
        val totalStr = header.substring(slash + 1).trim()
        if (totalStr == "*") return null
        return totalStr.toLongOrNull()?.takeIf { it > 0L }
    }

    suspend fun deleteModel(context: Context, model: OnDeviceAiModel): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        cancelDownload(model, appContext)
        if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
            MiganModelManager.deleteModel(appContext)
        }
        getDownloadMutex(model).withLock {
            closeSessionInternal(model)
            val file = getModelFile(appContext, model)
            val temp = getTempFile(appContext, model)
            if (temp.exists()) temp.delete()
            val deleted = if (file.exists()) file.delete() else true
            emitState(model, OnDeviceModelState.NotDownloaded)
            deleted
        }
    }

    /**
     * Clears in-memory caches/states to simulate a cold app process restart in unit tests
     * while leaving saved files on disk intact.
     */
    internal fun resetInMemoryStateForTesting() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        explicitlyCancelled.clear()
        hasScannedFilesOnce.set(false)
        stateFlows.values.forEach { it.value = OnDeviceModelState.NotDownloaded }
        MiganModelManager.syncStateFromExternal(OnDeviceModelState.NotDownloaded)
    }

    /**
     * Lazily creates and warms up the ONNX session on a background thread (Dispatchers.IO)
     * when a tool opens or its row is tapped. No-op if the model is not yet downloaded
     * or the session is already warmed and cached in memory.
     */
    fun warmupSessionInBackground(context: Context, model: OnDeviceAiModel) {
        if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
            MiganModelManager.warmupSessionInBackground(context)
            return
        }
        if (warmedModels.contains(model) && cachedSessions.containsKey(model)) return
        if (!warmupInFlight.add(model)) return

        val appContext = context.applicationContext
        managerScope.launch {
            try {
                if (!isModelReady(appContext, model)) return@launch
                val probeSize = when (model) {
                    OnDeviceAiModel.REALESRGAN_X4 -> 64
                    OnDeviceAiModel.MODNET_PERSON -> 128
                    OnDeviceAiModel.U2NETP_PRODUCT -> 320
                    OnDeviceAiModel.MIGAN_EXTENDER -> 64
                }
                val loaded = getOrCreateSession(
                    context = appContext,
                    model = model,
                    tryNnapiWithOneTileTest = true,
                    probeTileSize = probeSize
                )
                if (!loaded.isNnapi) {
                    runTinyWarmupRun(loaded, probeSize)
                }
                warmedModels.add(model)
            } catch (_: Throwable) {
                // Warmup is strictly best-effort; inference path handles real errors
            } finally {
                warmupInFlight.remove(model)
            }
        }
    }

    /**
     * Returns a cached, verified [LoadedOrtSession].
     * Always runs on Dispatchers.IO (never UI thread).
     *
     * Speed & stability rules:
     * - CPU threads = (cores - 1).coerceAtLeast(1)
     * - Full graph optimization (OptLevel.ALL_OPT)
     * - Keeps verified session loaded in memory across runs
     * - Skips NNAPI unless a fast one-tile verification test actually succeeds (auto falls back to CPU)
     * - Warms up a newly created CPU session with one tiny dummy run
     */
    suspend fun getOrCreateSession(
        context: Context,
        model: OnDeviceAiModel,
        tryNnapiWithOneTileTest: Boolean = true,
        probeTileSize: Int = 128,
        onStage: ((String) -> Unit)? = null
    ): LoadedOrtSession = withContext(Dispatchers.IO) {
        // Fast path without blocking if already cached
        cachedSessions[model]?.let { return@withContext it }

        getSessionMutex(model).withLock {
            cachedSessions[model]?.let { return@withLock it }

            val file = getModelFile(context.applicationContext, model)
            require(file.exists() && file.length() >= model.minValidBytes) {
                "${model.displayName} model is not downloaded yet."
            }

            val env = cachedEnv ?: OrtEnvironment.getEnvironment().also { cachedEnv = it }
            val threads = optimalCpuThreads()

            if (tryNnapiWithOneTileTest) {
                onStage?.invoke("TESTING GPU / NNAPI")
                val nnapiLoaded = tryCreateAndVerifyNnapiSession(env, file.absolutePath, threads, probeTileSize)
                if (nnapiLoaded != null) {
                    cachedSessions[model] = nnapiLoaded
                    warmedModels.add(model)
                    return@withLock nnapiLoaded
                }
            }

            onStage?.invoke("LOADING CPU ENGINE")
            val cpuSession = createCpuSession(env, file.absolutePath, threads)
            val loaded = LoadedOrtSession(
                env = env,
                session = cpuSession,
                backendLabel = "CPU (${threads}T)",
                isNnapi = false
            )
            cachedSessions[model] = loaded
            loaded
        }
    }

    /**
     * Forces fallback to CPU session if a previously verified NNAPI session fails during execution.
     */
    suspend fun recreateCpuSession(
        context: Context,
        model: OnDeviceAiModel
    ): LoadedOrtSession = withContext(Dispatchers.IO) {
        getSessionMutex(model).withLock {
            try {
                cachedSessions.remove(model)?.session?.close()
            } catch (_: Exception) {
            }
            warmedModels.remove(model)
            val file = getModelFile(context.applicationContext, model)
            val env = cachedEnv ?: OrtEnvironment.getEnvironment().also { cachedEnv = it }
            val threads = optimalCpuThreads()
            val session = createCpuSession(env, file.absolutePath, threads)
            val loaded = LoadedOrtSession(
                env = env,
                session = session,
                backendLabel = "CPU (${threads}T)",
                isNnapi = false
            )
            cachedSessions[model] = loaded
            loaded
        }
    }

    /**
     * Runs one tiny dummy inference pass on a freshly created session so native memory arenas,
     * graph optimizers, and thread pools are warm before the user triggers real work.
     */
    private fun runTinyWarmupRun(loaded: LoadedOrtSession, tinySpatialSize: Int) {
        try {
            val sess = loaded.session
            val inputName = sess.inputNames.firstOrNull() ?: return
            val info = sess.inputInfo[inputName]?.info as? TensorInfo ?: return
            val rawShape = info.shape
            if (rawShape.size != 4) return

            val isNhwc = rawShape[3] == 3L && rawShape[1] != 3L
            val h = (if (isNhwc) rawShape[1] else rawShape[2]).let { if (it > 0) it.toInt() else tinySpatialSize }
            val w = (if (isNhwc) rawShape[2] else rawShape[3]).let { if (it > 0) it.toInt() else tinySpatialSize }
            val shape = if (isNhwc) {
                longArrayOf(1L, h.toLong(), w.toLong(), 3L)
            } else {
                longArrayOf(1L, 3L, h.toLong(), w.toLong())
            }
            val elemCount = 3 * h * w
            val tensor = if (info.type == OnnxJavaType.UINT8) {
                OnnxTensor.createTensor(loaded.env, ByteBuffer.allocateDirect(elemCount), shape, OnnxJavaType.UINT8)
            } else {
                OnnxTensor.createTensor(loaded.env, FloatBuffer.wrap(FloatArray(elemCount)), shape)
            }
            tensor.use { t ->
                sess.run(mapOf(inputName to t)).use { }
            }
        } catch (_: Throwable) {
            // Safe best-effort warmup
        }
    }

    /**
     * Tries to create an NNAPI-accelerated session and executes a real 1-tile probe.
     * Returns null if NNAPI isn't supported, fails, or takes longer than 3.5 seconds.
     */
    private suspend fun tryCreateAndVerifyNnapiSession(
        env: OrtEnvironment,
        modelPath: String,
        threads: Int,
        probeTileSize: Int
    ): LoadedOrtSession? {
        var candidate: OrtSession? = null
        val ok = withTimeoutOrNull(3_500L) {
            try {
                val opts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(threads)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    addNnapi()
                }
                val sess = env.createSession(modelPath, opts)
                candidate = sess

                // Verify NNAPI actually works quickly on a single tile
                val inputName = sess.inputNames.firstOrNull() ?: return@withTimeoutOrNull false
                val info = sess.inputInfo[inputName]?.info as? TensorInfo ?: return@withTimeoutOrNull false
                val rawShape = info.shape
                if (rawShape.size != 4) return@withTimeoutOrNull false

                val isNhwc = rawShape[3] == 3L && rawShape[1] != 3L
                val probeH = (if (isNhwc) rawShape[1] else rawShape[2]).let { if (it > 0) it.toInt() else probeTileSize }
                val probeW = (if (isNhwc) rawShape[2] else rawShape[3]).let { if (it > 0) it.toInt() else probeTileSize }
                val probeShape = if (isNhwc) {
                    longArrayOf(1L, probeH.toLong(), probeW.toLong(), 3L)
                } else {
                    longArrayOf(1L, 3L, probeH.toLong(), probeW.toLong())
                }
                val elemCount = 3 * probeH * probeW

                val tensor = if (info.type == OnnxJavaType.UINT8) {
                    val bb = ByteBuffer.allocateDirect(elemCount)
                    OnnxTensor.createTensor(env, bb, probeShape, OnnxJavaType.UINT8)
                } else {
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(FloatArray(elemCount)), probeShape)
                }

                tensor.use { t ->
                    sess.run(mapOf(inputName to t)).use { res ->
                        res.size() > 0
                    }
                }
            } catch (_: Throwable) {
                false
            }
        }

        return if (ok == true && candidate != null) {
            LoadedOrtSession(
                env = env,
                session = candidate!!,
                backendLabel = "GPU / NNAPI",
                isNnapi = true
            )
        } else {
            try {
                candidate?.close()
            } catch (_: Exception) {
            }
            null
        }
    }

    private fun createCpuSession(env: OrtEnvironment, modelPath: String, threads: Int): OrtSession {
        val cpuOpts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        return env.createSession(modelPath, cpuOpts)
    }

    private suspend fun closeSessionInternal(model: OnDeviceAiModel) {
        getSessionMutex(model).withLock {
            try {
                cachedSessions.remove(model)?.session?.close()
            } catch (_: Exception) {
            }
            warmedModels.remove(model)
        }
    }

    fun releaseIdleSessions() {
        cachedSessions.keys.toList().forEach { model ->
            try {
                cachedSessions.remove(model)?.session?.close()
            } catch (_: Throwable) {
            }
            warmedModels.remove(model)
        }
    }

    fun formatMegabytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
