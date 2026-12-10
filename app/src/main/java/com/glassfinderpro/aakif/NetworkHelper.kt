package com.glassfinderpro.aakif

import android.content.Context
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.io.File
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Provides a shared, resilient OkHttpClient singleton with:
 * - Shared 5-connection HTTP pool (5 min keep-alive)
 * - 20 MB OkHttp disk Cache for faster repeat responses
 * - Tuned connect/read/write timeouts
 * - Custom SSL trust compatibility for servers using self-signed/intermediate CA certificates (e.g. princeshop.cn)
 */
object NetworkHelper {
    private const val HTTP_CACHE_SIZE_BYTES = 20L * 1024L * 1024L // 20 MB

    private val sharedConnectionPool = ConnectionPool(5, 5, TimeUnit.MINUTES)

    private val trustAllCerts: Array<TrustManager> = arrayOf(
        object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
    )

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
                        // Rebuild singleton so future calls pick up the disk cache
                        cachedResilientClient = null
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
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .apply {
                    try {
                        sslSocketFactory(sslSocketFactory, trustAllCerts[0] as X509TrustManager)
                        hostnameVerifier { _, _ -> true }
                    } catch (_: Exception) {}
                }
                .build()
                .also { cachedImageClient = it }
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
