package com.glassfinderpro.aakif

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Provides resilient OkHttpClient instances with custom SSL trust configuration
 * ensuring compatibility with servers using self-signed, intermediate, or private CA certificates
 * such as www.princeshop.cn without CertPathValidatorException.
 */
object NetworkHelper {
    private val trustAllCerts: Array<TrustManager> = arrayOf(
        object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
    )

    fun createResilientClient(
        connectionPool: ConnectionPool? = null,
        timeoutSeconds: Long = 18
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)

        if (connectionPool != null) {
            builder.connectionPool(connectionPool)
        }

        try {
            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(null, trustAllCerts, SecureRandom())
            builder.sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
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
