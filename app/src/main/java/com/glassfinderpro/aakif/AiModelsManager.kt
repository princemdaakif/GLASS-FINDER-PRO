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
    )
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
 * Unified manager for downloading, verifying, caching, deleting, and running
 * on-device ONNX Runtime models.
 *
 * Startup & status rules:
 * - Zero ONNX/AI initialization at cold start.
 * - Model files are scanned ONCE on a background thread (Dispatchers.IO) at startup via [initStatusOnceAsync].
 * - Statuses stay in memory in StateFlows and update instantaneously on download/delete with zero UI-thread disk I/O.
 * - ONNX sessions are created lazily on Dispatchers.IO when a tool opens or is tapped, kept loaded for reuse,
 *   and warmed up with one tiny dummy inference run.
 */
object OnDeviceAiModelManager {

    private const val MODEL_DIR_NAME = "ai_models"

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val hasScannedFilesOnce = AtomicBoolean(false)

    private val stateFlows = ConcurrentHashMap<OnDeviceAiModel, MutableStateFlow<OnDeviceModelState>>()
    private val downloadMutexes = ConcurrentHashMap<OnDeviceAiModel, Mutex>()
    private val sessionMutexes = ConcurrentHashMap<OnDeviceAiModel, Mutex>()
    private val activeJobs = ConcurrentHashMap<OnDeviceAiModel, Job>()
    private val cachedSessions = ConcurrentHashMap<OnDeviceAiModel, LoadedOrtSession>()
    private val warmedModels = ConcurrentHashMap.newKeySet<OnDeviceAiModel>()
    private val warmupInFlight = ConcurrentHashMap.newKeySet<OnDeviceAiModel>()

    @Volatile
    private var cachedEnv: OrtEnvironment? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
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

    private fun getTempFile(context: Context, model: OnDeviceAiModel): File {
        val dir = File(context.applicationContext.filesDir, MODEL_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${model.fileName}.part")
    }

    /**
     * Checks disk validity of a model file. Call ONLY from a background thread (Dispatchers.IO).
     */
    fun isModelReady(context: Context, model: OnDeviceAiModel): Boolean {
        val file = getModelFile(context, model)
        return file.exists() && file.isFile && file.length() >= model.minValidBytes
    }

    /**
     * Checks all model files ONCE on a background thread at app startup.
     * Never loads ONNX Runtime or creates sessions. Subsequent calls are instant no-ops.
     */
    fun initStatusOnceAsync(context: Context) {
        if (!hasScannedFilesOnce.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        managerScope.launch {
            OnDeviceAiModel.entries.forEach { model ->
                scanModelFileOnIo(appContext, model)
            }
        }
    }

    /**
     * Refreshes one model's file status on Dispatchers.IO (never blocks main thread).
     */
    suspend fun refreshStatusAsync(context: Context, model: OnDeviceAiModel) = withContext(Dispatchers.IO) {
        scanModelFileOnIo(context.applicationContext, model)
    }

    /**
     * Refreshes all models on Dispatchers.IO (never blocks main thread).
     */
    suspend fun refreshAllStatusesAsync(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        OnDeviceAiModel.entries.forEach { model ->
            scanModelFileOnIo(appContext, model)
        }
    }

    private fun scanModelFileOnIo(appContext: Context, model: OnDeviceAiModel) {
        val flow = getMutableState(model)
        if (flow.value is OnDeviceModelState.Downloading) return
        val file = getModelFile(appContext, model)
        val newState = if (file.exists() && file.isFile && file.length() >= model.minValidBytes) {
            OnDeviceModelState.Ready(file.length())
        } else {
            if (file.exists()) file.delete()
            OnDeviceModelState.NotDownloaded
        }
        flow.value = newState
        if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
            MiganModelManager.syncStateFromExternal(newState)
        }
    }

    fun cancelDownload(model: OnDeviceAiModel) {
        activeJobs.remove(model)?.cancel()
        if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
            MiganModelManager.cancelDownload()
        }
    }

    suspend fun ensureModelDownloaded(
        context: Context,
        model: OnDeviceAiModel,
        forceRedownload: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val flow = getMutableState(model)

        getDownloadMutex(model).withLock {
            val targetFile = getModelFile(appContext, model)
            if (!forceRedownload && targetFile.exists() && targetFile.length() >= model.minValidBytes) {
                val readyState = OnDeviceModelState.Ready(targetFile.length())
                flow.value = readyState
                if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
                    MiganModelManager.syncStateFromExternal(readyState)
                }
                return@withLock Result.success(targetFile)
            }

            if (forceRedownload) {
                closeSessionInternal(model)
            }

            val urls = listOfNotNull(model.primaryUrl, model.fallbackUrl)
            var lastFailure: Throwable? = null

            for (url in urls) {
                val result = downloadFromUrl(appContext, model, url, targetFile, flow)
                if (result.isSuccess) {
                    if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
                        MiganModelManager.syncStateFromExternal(flow.value)
                    }
                    return@withLock result
                }
                val ex = result.exceptionOrNull()
                if (ex is CancellationException) throw ex
                lastFailure = ex
            }

            val msg = lastFailure?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Failed to download ${model.displayName}."
            val errState = OnDeviceModelState.Error(msg)
            flow.value = errState
            if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
                MiganModelManager.syncStateFromExternal(errState)
            }
            Result.failure(lastFailure ?: IllegalStateException(msg))
        }
    }

    private suspend fun downloadFromUrl(
        appContext: Context,
        model: OnDeviceAiModel,
        url: String,
        targetFile: File,
        flow: MutableStateFlow<OnDeviceModelState>
    ): Result<File> {
        val tempFile = getTempFile(appContext, model)
        if (tempFile.exists()) tempFile.delete()

        currentCoroutineContext()[Job]?.let { activeJobs[model] = it }
        val initialDl = OnDeviceModelState.Downloading(0f, 0L, model.expectedApproxBytes)
        flow.value = initialDl
        if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
            MiganModelManager.syncStateFromExternal(initialDl)
        }

        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "GlassFinder/${BuildConfig.VERSION_NAME} (Android)")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(
                        IllegalStateException("Download failed (HTTP ${response.code}). Check internet connection.")
                    )
                }

                val body = response.body
                    ?: return Result.failure(IllegalStateException("Empty response from model host."))

                val headerLength = body.contentLength()
                val displayTotal = if (headerLength > 0L) headerLength else model.expectedApproxBytes
                var downloadedBytes = 0L
                var lastEmit = 0L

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
                            if (now - lastEmit >= 75L || (headerLength > 0L && downloadedBytes == headerLength)) {
                                lastEmit = now
                                val progress = (downloadedBytes.toFloat() / displayTotal.toFloat().coerceAtLeast(1f))
                                    .coerceIn(0f, 1f)
                                val dlState = OnDeviceModelState.Downloading(
                                    progress = progress,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = displayTotal
                                )
                                flow.value = dlState
                                if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
                                    MiganModelManager.syncStateFromExternal(dlState)
                                }
                            }
                        }
                        output.flush()
                    }
                }

                val actualSize = tempFile.length()
                if (headerLength > 0L && actualSize != headerLength) {
                    tempFile.delete()
                    return Result.failure(
                        IllegalStateException("Incomplete download ($actualSize / $headerLength bytes).")
                    )
                }
                if (actualSize < model.minValidBytes) {
                    tempFile.delete()
                    return Result.failure(
                        IllegalStateException("Model file size check failed (${formatMegabytes(actualSize)}).")
                    )
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                val readyState = OnDeviceModelState.Ready(targetFile.length())
                flow.value = readyState
                if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
                    MiganModelManager.syncStateFromExternal(readyState)
                }
                Result.success(targetFile)
            }
        } catch (ce: CancellationException) {
            tempFile.delete()
            scanModelFileOnIo(appContext, model)
            throw ce
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        } finally {
            activeJobs.remove(model)
        }
    }

    suspend fun deleteModel(context: Context, model: OnDeviceAiModel): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        cancelDownload(model)
        if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
            MiganModelManager.deleteModel(appContext)
        }
        getDownloadMutex(model).withLock {
            closeSessionInternal(model)
            val file = getModelFile(appContext, model)
            val temp = getTempFile(appContext, model)
            if (temp.exists()) temp.delete()
            val deleted = if (file.exists()) file.delete() else true
            getMutableState(model).value = OnDeviceModelState.NotDownloaded
            if (model == OnDeviceAiModel.MIGAN_EXTENDER) {
                MiganModelManager.syncStateFromExternal(OnDeviceModelState.NotDownloaded)
            }
            deleted
        }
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

    fun formatMegabytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
