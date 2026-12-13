package com.glassfinderpro.aakif

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private const val NET_MONITOR_TAG = "NetworkMonitor"

/**
 * Application-wide connectivity monitor backed strictly by
 * [ConnectivityManager.registerDefaultNetworkCallback] and
 * [NetworkCapabilities.NET_CAPABILITY_VALIDATED].
 *
 * Key guarantees:
 * - Never flips offline because of a single failed/timed-out HTTP request.
 * - Never flips falsely offline during Wi-Fi <-> Mobile Data handoff when an alternate
 *   default network is already validated.
 * - On every app resume ([refreshNow]), re-checks the active default network, ensures the
 *   callback is still registered, evicts stale keep-alive sockets, and immediately clears
 *   the offline state as soon as validated connectivity is present.
 */
object NetworkMonitor {

    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val isRegistered = AtomicBoolean(false)
    private val lastActiveNetwork = AtomicReference<Network?>(null)

    @Volatile
    private var registeredCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var appContextRef: Context? = null

    /**
     * Checks whether the current system default network has both INTERNET and VALIDATED
     * capabilities.
     */
    fun isValidatedInternetAvailable(context: Context): Boolean {
        val cm = context.applicationContext
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        return evaluateValidatedNetwork(cm)
    }

    internal fun evaluateValidatedNetwork(cm: ConnectivityManager): Boolean {
        return try {
            val activeNetwork = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
            isValidatedCapabilities(capabilities)
        } catch (_: Throwable) {
            false
        }
    }

    @Volatile
    internal var testIsOnMobileDataOverride: Boolean? = null

    /**
     * Returns true when the active default network is metered cellular mobile data
     * (and not Wi-Fi or Ethernet). Returns false when offline or on unmetered Wi-Fi.
     */
    fun isOnMobileData(context: Context): Boolean {
        testIsOnMobileDataOverride?.let { return it }
        val cm = context.applicationContext
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return try {
            val activeNetwork = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
            val hasCellular = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            val hasUnmeteredTransport = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            hasCellular && !hasUnmeteredTransport
        } catch (_: Throwable) {
            false
        }
    }

    internal fun isValidatedCapabilities(capabilities: NetworkCapabilities): Boolean {
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * Starts observing the system default network once per process.
     */
    fun start(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return

        // Always sync immediate state before/alongside callback registration
        updateStateFromSystem(cm, evictOnNetworkChange = false)

        if (!isRegistered.compareAndSet(false, true)) {
            return
        }
        registerCallbackInternal(cm)
    }

    /**
     * Re-checks the active default network synchronously on every resume (e.g., returning after
     * Home/Doze or switching between Wi-Fi and Mobile Data), ensures callback registration is
     * healthy, evicts stale pooled connections so the next request opens a fresh socket, and
     * returns the current validated online status.
     */
    fun refreshNow(context: Context, evictStaleConnections: Boolean = true): Boolean {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return _isOnline.value

        if (!isRegistered.get()) {
            start(appCtx)
        }

        val wasOnline = _isOnline.value
        val nowOnline = updateStateFromSystem(cm, evictOnNetworkChange = true)

        if (evictStaleConnections && (nowOnline || !wasOnline)) {
            NetworkHelper.evictIdleConnections()
        }

        return nowOnline
    }

    private fun registerCallbackInternal(cm: ConnectivityManager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val previous = lastActiveNetwork.getAndSet(network)
                if (previous != null && previous != network) {
                    NetworkHelper.evictIdleConnections()
                }
                val caps = try {
                    cm.getNetworkCapabilities(network)
                } catch (_: Throwable) {
                    null
                }
                val validated = caps != null && isValidatedCapabilities(caps)
                if (validated) {
                    _isOnline.value = true
                } else {
                    // Re-check current active default network in case it is already validated
                    _isOnline.value = evaluateValidatedNetwork(cm)
                }
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val previous = lastActiveNetwork.getAndSet(network)
                val validated = isValidatedCapabilities(networkCapabilities)
                if (validated && (!_isOnline.value || (previous != null && previous != network))) {
                    NetworkHelper.evictIdleConnections()
                }
                _isOnline.value = validated
            }

            override fun onLost(network: Network) {
                // Never blindly mark offline on onLost; a replacement default network (e.g.
                // Wi-Fi <-> Mobile Data handoff) may already be active and validated.
                NetworkHelper.evictIdleConnections()
                val active = try {
                    cm.activeNetwork
                } catch (_: Throwable) {
                    null
                }
                if (active == null || active == network) {
                    lastActiveNetwork.set(null)
                    _isOnline.value = false
                } else {
                    lastActiveNetwork.set(active)
                    _isOnline.value = evaluateValidatedNetwork(cm)
                }
            }

            override fun onUnavailable() {
                lastActiveNetwork.set(null)
                _isOnline.value = evaluateValidatedNetwork(cm)
            }
        }

        try {
            cm.registerDefaultNetworkCallback(callback)
            registeredCallback = callback
        } catch (t: Throwable) {
            isRegistered.set(false)
            Log.w(NET_MONITOR_TAG, "registerDefaultNetworkCallback failed: ${t.message}")
        }
    }

    private fun updateStateFromSystem(
        cm: ConnectivityManager,
        evictOnNetworkChange: Boolean
    ): Boolean {
        val active = try {
            cm.activeNetwork
        } catch (_: Throwable) {
            null
        }
        val previous = lastActiveNetwork.getAndSet(active)
        if (evictOnNetworkChange && previous != active) {
            NetworkHelper.evictIdleConnections()
        }
        val validated = evaluateValidatedNetwork(cm)
        _isOnline.value = validated
        return validated
    }

    internal fun stopAndResetForTesting(context: Context? = appContextRef) {
        val cb = registeredCallback
        if (cb != null && context != null) {
            try {
                val cm = context.applicationContext
                    .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            } catch (_: Throwable) {
            }
        }
        registeredCallback = null
        isRegistered.set(false)
        lastActiveNetwork.set(null)
        _isOnline.value = true
    }
}
