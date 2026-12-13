package com.glassfinderpro.aakif

import android.content.Context
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Provides a shared, lazy-initialized OkHttpClient singleton with:
 * - Lazy ConnectionPool (16 connections) & SSL context so zero work runs on cold app start
 * - High-concurrency Dispatchers for parallel GSMArena + Meibo + NE-Minute + Ultra HD images
 * - 24 MB OkHttp disk Cache for fast repeat responses
 * - Tuned connect/read/write timeouts
 */
object NetworkHelper {
    private const val HTTP_CACHE_SIZE_BYTES = 24L * 1024L * 1024L // 24 MB

    private val sharedConnectionPool by lazy {
        ConnectionPool(16, 5, TimeUnit.MINUTES)
    }

    private val sharedApiDispatcher by lazy {
        Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 12
        }
    }

    private val sharedImageDispatcher by lazy {
        Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        }
    }

    private val trustAllCerts: Array<TrustManager> by lazy {
        arrayOf(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            }
        )
    }

    private val sslSocketFactory by lazy {
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, trustAllCerts, SecureRandom())
        sslContext.socketFactory
    }

    @Volatile
    private var diskCache: Cache? = null

    @Volatile
    private var cachedResilientClient: OkHttpClient? = null

    @Volatile
    private var cachedImageClient: OkHttpClient? = null

    @Volatile
    private var cachedApkDownloadClient: OkHttpClient? = null

    fun initDiskCache(context: Context) {
        if (diskCache != null) return
        synchronized(this) {
            if (diskCache == null) {
                try {
                    val baseCacheDir = context.applicationContext.cacheDir ?: return
                    val cacheDir = File(baseCacheDir, "http_cache")
                    if (!cacheDir.exists()) cacheDir.mkdirs()
                    if (cacheDir.canWrite()) {
                        diskCache = Cache(cacheDir, HTTP_CACHE_SIZE_BYTES)
                        cachedResilientClient = null
                        cachedImageClient = null
                    }
                } catch (_: Throwable) {
                    diskCache = null
                }
            }
        }
    }

    fun sharedClient(context: Context? = null): OkHttpClient {
        if (context != null && diskCache == null) {
            initDiskCache(context)
        }
        cachedResilientClient?.let { return it }
        return synchronized(this) {
            cachedResilientClient ?: createResilientClient(
                connectionPool = sharedConnectionPool,
                timeoutSeconds = 15,
                cache = diskCache
            ).also { cachedResilientClient = it }
        }
    }

    fun sharedImageClient(context: Context): OkHttpClient {
        if (diskCache == null) initDiskCache(context)
        cachedImageClient?.let { return it }
        return synchronized(this) {
            cachedImageClient ?: OkHttpClient.Builder()
                .connectionPool(sharedConnectionPool)
                .dispatcher(sharedImageDispatcher)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .apply {
                    diskCache?.let { cache(it) }
                    try {
                        sslSocketFactory(sslSocketFactory, trustAllCerts[0] as X509TrustManager)
                        hostnameVerifier { _, _ -> true }
                    } catch (_: Exception) {}
                }
                .build()
                .also { cachedImageClient = it }
        }
    }

    /**
     * Dedicated binary APK download client:
     * - No HTTP disk cache (prevents large APK stream truncation/cache eviction bugs)
     * - Explicit followRedirects(true) + followSslRedirects(true) for GitHub Release CDN redirects
     * - Connect timeout 20s, Read timeout 60s, Write timeout 30s
     */
    fun apkDownloadClient(): OkHttpClient {
        cachedApkDownloadClient?.let { return it }
        return synchronized(this) {
            cachedApkDownloadClient ?: OkHttpClient.Builder()
                .connectionPool(sharedConnectionPool)
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .apply {
                    try {
                        sslSocketFactory(sslSocketFactory, trustAllCerts[0] as X509TrustManager)
                        hostnameVerifier { _, _ -> true }
                    } catch (_: Exception) {}
                }
                .build()
                .also { cachedApkDownloadClient = it }
        }
    }

    fun createShortTimeoutClient(timeoutSeconds: Long = 2): OkHttpClient {
        return sharedClient().newBuilder()
            .connectTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    fun createResilientClient(
        connectionPool: ConnectionPool? = sharedConnectionPool,
        timeoutSeconds: Long = 15,
        cache: Cache? = diskCache
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeoutSeconds.coerceAtMost(12), TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .connectionPool(connectionPool ?: sharedConnectionPool)
            .dispatcher(sharedApiDispatcher)

        if (cache != null) {
            builder.cache(cache)
        }

        try {
            builder.sslSocketFactory(sslSocketFactory, trustAllCerts[0] as X509TrustManager)
            builder.hostnameVerifier { _, _ -> true }
        } catch (_: Exception) {}

        return builder.build()
    }

    /**
     * Evicts all idle keep-alive sockets from the shared OkHttp ConnectionPool.
     * Called on network handoff (Wi-Fi <-> Mobile Data), app resume, and before retries
     * so requests never stall on half-closed sockets after Doze/backgrounding.
     */
    fun evictIdleConnections() {
        try {
            sharedConnectionPool.evictAll()
        } catch (_: Throwable) {
        }
    }

    /**
     * Default increasing retry delays (3 retries after the initial attempt).
     */
    val DEFAULT_RETRY_DELAYS_MS: LongArray = longArrayOf(400L, 1000L, 2000L)

    fun isRetryableHttpCode(code: Int): Boolean {
        return code == 408 || code == 429 || code == 500 || code == 502 || code == 503 || code == 504
    }

    /**
     * Executes an OkHttp [okhttp3.Request] with up to 3 retries using increasing delays and a
     * fresh connection on each retry (evicting pooled sockets and setting `Connection: close`).
     * Never alters global offline status on a single failed or timed-out request.
     */
    fun <T> executeWithRetry(
        client: OkHttpClient,
        request: okhttp3.Request,
        retryDelaysMs: LongArray = DEFAULT_RETRY_DELAYS_MS,
        sleepFn: (Long) -> Unit = { Thread.sleep(it) },
        onResponse: (okhttp3.Response) -> T
    ): T {
        var lastError: Throwable? = null
        val totalAttempts = 1 + retryDelaysMs.size
        for (attempt in 0 until totalAttempts) {
            val isRetry = attempt > 0
            val attemptClient = if (isRetry) {
                evictIdleConnections()
                client.newBuilder()
                    .connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
                    .build()
            } else {
                client
            }
            val attemptRequest = if (isRetry) {
                request.newBuilder()
                    .header("Connection", "close")
                    .build()
            } else {
                request
            }

            try {
                attemptClient.newCall(attemptRequest).execute().use { response ->
                    if (isRetryableHttpCode(response.code) && attempt < totalAttempts - 1) {
                        lastError = java.io.IOException("Unexpected HTTP code: ${response.code}")
                    } else {
                        return onResponse(response)
                    }
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                lastError = t
                if (attempt >= totalAttempts - 1) {
                    throw t
                }
            }

            if (attempt < retryDelaysMs.size) {
                try {
                    sleepFn(retryDelaysMs[attempt])
                } catch (ie: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw lastError ?: ie
                }
            }
        }
        throw lastError ?: java.io.IOException("Network request failed after $totalAttempts attempts")
    }

    /**
     * Coroutine-friendly variant of [executeWithRetry] using non-blocking [kotlinx.coroutines.delay].
     */
    suspend fun <T> executeWithRetrySuspend(
        client: OkHttpClient,
        request: okhttp3.Request,
        retryDelaysMs: LongArray = DEFAULT_RETRY_DELAYS_MS,
        delayFn: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
        onResponse: (okhttp3.Response) -> T
    ): T {
        var lastError: Throwable? = null
        val totalAttempts = 1 + retryDelaysMs.size
        for (attempt in 0 until totalAttempts) {
            val isRetry = attempt > 0
            val attemptClient = if (isRetry) {
                evictIdleConnections()
                client.newBuilder()
                    .connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
                    .build()
            } else {
                client
            }
            val attemptRequest = if (isRetry) {
                request.newBuilder()
                    .header("Connection", "close")
                    .build()
            } else {
                request
            }

            try {
                attemptClient.newCall(attemptRequest).execute().use { response ->
                    if (isRetryableHttpCode(response.code) && attempt < totalAttempts - 1) {
                        lastError = java.io.IOException("Unexpected HTTP code: ${response.code}")
                    } else {
                        return onResponse(response)
                    }
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                lastError = t
                if (attempt >= totalAttempts - 1) {
                    throw t
                }
            }

            if (attempt < retryDelaysMs.size) {
                delayFn(retryDelaysMs[attempt])
            }
        }
        throw lastError ?: java.io.IOException("Network request failed after $totalAttempts attempts")
    }

    /**
     * Determines whether an error is caused by a network timeout, carrier IP block,
     * DNS failure, or connection reset that requires an Airplane Mode toggle to refresh IP.
     */
    fun isNetworkOrIpIssue(t: Throwable): Boolean {
        val msg = (t.message ?: "").lowercase()
        val className = t.javaClass.simpleName.lowercase()
        return className.contains("timeout") ||
               className.contains("connect") ||
               className.contains("ssl") ||
               className.contains("cert") ||
               className.contains("unknownhost") ||
               className.contains("socket") ||
               msg.contains("timeout") ||
               msg.contains("timed out") ||
               msg.contains("connect") ||
               msg.contains("failed to connect") ||
               msg.contains("trust anchor") ||
               msg.contains("ssl") ||
               msg.contains("route to host") ||
               msg.contains("unreachable") ||
               msg.contains("connection reset") ||
               msg.contains("unexpected http code: 403") ||
               msg.contains("unexpected http code: 429") ||
               msg.contains("unexpected http code: 502") ||
               msg.contains("unexpected http code: 503") ||
               msg.contains("unexpected http code: 504")
    }
}
