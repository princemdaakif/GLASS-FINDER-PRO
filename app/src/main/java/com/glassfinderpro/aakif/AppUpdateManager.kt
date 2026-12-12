package com.glassfinderpro.aakif

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val UPDATER_TAG = "AppUpdateManager"
private const val MIN_VALID_APK_BYTES = 1_000_000L // 1 MB minimum to reject HTML error pages
private const val TEMP_APK_FILENAME = "update_in_progress.apk.tmp"
private const val DOWNLOAD_BUFFER_BYTES = 32 * 1024 // 32 KB streaming buffer
private const val UPDATE_PREFS_NAME = "glass_finder_update_meta"
private const val KEY_PENDING_INSTALL_VERSION = "pending_install_version"

@Immutable
data class AppReleaseInfo(
    val versionName: String,
    val tagName: String,
    val releaseName: String,
    val changelog: String,
    val publishedAt: String,
    val downloadUrl: String,
    val apkSizeBytes: Long,
    val htmlUrl: String,
    val apiAssetUrl: String = ""
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult()
    data class UpToDate(
        val currentVersion: String,
        val latestRelease: AppReleaseInfo? = null
    ) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
    data object Skipped : UpdateCheckResult()
}

sealed class UpdateDownloadState {
    data object Idle : UpdateDownloadState()
    data class Downloading(
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateDownloadState()
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState()
    data class Error(val message: String) : UpdateDownloadState()
}

sealed class InstallState {
    data object Idle : InstallState()
    data class Installing(val versionName: String) : InstallState()
    data class PendingUserConfirmation(val versionName: String) : InstallState()
    data class Success(val versionName: String) : InstallState()
    data class SignatureConflict(val rawMessage: String) : InstallState()
    data class Failed(val message: String) : InstallState()
}

/**
 * Application-scoped in-app GitHub Releases self-updater for Glass Finder by AAKIF.
 *
 * - Runs all downloads and PackageInstaller.Session commits inside a singleton
 *   CoroutineScope(SupervisorJob() + Dispatchers.IO) so Compose recompositions or
 *   dialog minimization never cancel or truncate downloads.
 * - Dual-endpoint GitHub asset downloader: primary GitHub REST API asset URL
 *   (`Accept: application/octet-stream`) with automatic fallback & retries to
 *   `browser_download_url`.
 * - Atomic `.tmp` write with 32 KB buffer, `flush()` + `fd.sync()`, > 1 MB size check,
 *   and `PK\x03\x04` (0x50 0x4B 0x03 0x04) ZIP/APK magic header verification.
 * - Posts low-importance progress & completion notifications safely guarded for Android 13+.
 * - Automatically installs via PackageInstaller.Session with USER_ACTION_NOT_REQUIRED (API 31+)
 *   and setRequestUpdateOwnership(true) (API 34+).
 */
object AppUpdateManager {
    const val GITHUB_OWNER = "princemdaakif"
    const val GITHUB_REPO = "GLASS-FINDER-PRO"

    const val NOTIFICATION_CHANNEL_ID = "glassfinder_updates"
    private const val NOTIFICATION_CHANNEL_NAME = "App Updates"
    private const val NOTIFICATION_ID_PROGRESS = 9101
    private const val NOTIFICATION_ID_COMPLETE = 9102

    private const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    private const val DEFAULT_FALLBACK_CHANGELOG =
        "Bug fixes, stability improvements, and performance upgrades."

    private val NON_DIGIT_SPLIT_REGEX = Regex("""[^0-9]+""")
    private val VERSION_CLEAN_REGEX = Regex("""^[vV]+""")
    private val SHA256_LINE_REGEX = Regex("""(?i)\b[0-9a-f]{64}\b""")
    private val VERIFICATION_HEADING_REGEX = Regex("""(?i)^#{1,4}\s*verification.*sha-?256.*$""")

    // Singleton application-scoped coroutine scope — never cancelled by Compose UI lifecycle
    private val updaterScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isCheckInFlight = AtomicBoolean(false)
    private val isDownloadInFlight = AtomicBoolean(false)
    private val isAwaitingInstallConfirmation = AtomicBoolean(false)

    @Volatile
    private var activeUpdateJob: Job? = null

    private val _activeRelease = MutableStateFlow<AppReleaseInfo?>(null)
    val activeRelease: StateFlow<AppReleaseInfo?> = _activeRelease.asStateFlow()

    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState.asStateFlow()

    private val _installState = MutableStateFlow<InstallState>(InstallState.Idle)
    val installState: StateFlow<InstallState> = _installState.asStateFlow()

    private val _isMinimizedToBackground = MutableStateFlow(false)
    val isMinimizedToBackground: StateFlow<Boolean> = _isMinimizedToBackground.asStateFlow()

    val BUNDLED_V3_6_RELEASE_NOTES = """
        ## What's New in Glass Finder v${BuildConfig.VERSION_NAME}

        ### Zero-Key Unlimited AI Compatibility Engine
        - **4-Stage Keyless AI Response**: Auto-corrects brand typos (e.g. Techno → Tecno), searches 200 verified twin-display groups, synthesizes live Meibo & NE-Minute catalogs, and matches public display specs with zero API keys.

        ### Zero-Bloat Smart Tools
        - **Unified Top-Bar Smart Scanner**: Instant IMEI barcode lookup, Model Code OCR (0 MB • ML Kit), and Google Lens in one studio.
        - **Rambler Natural Voice Search**: Speak naturally in English or Hinglish with live extracted model preview.
        - **AI Magic Object Eraser & Photo Lab**: Offline MI-GAN v2 powered object eraser, photo extender, upscaler, and blur tools.

        ### One-Click Background Self-Updater
        - **Uninterrupted Background Downloads**: Dual-endpoint GitHub asset streaming with binary APK verification, live notification progress, and automatic silent-capable installation on Android 12+.
    """.trimIndent()

    fun isAwaitingInstallConfirmation(): Boolean {
        return isAwaitingInstallConfirmation.get() ||
            _installState.value is InstallState.PendingUserConfirmation
    }

    fun isUpdateWorkActive(): Boolean {
        return isDownloadInFlight.get() ||
            isAwaitingInstallConfirmation() ||
            _downloadState.value is UpdateDownloadState.Downloading ||
            _installState.value is InstallState.Installing
    }

    fun minimizeToBackground() {
        _isMinimizedToBackground.value = true
    }

    fun restoreFromBackground() {
        _isMinimizedToBackground.value = false
    }

    fun resetInstallState() {
        if (!isUpdateWorkActive()) {
            _installState.value = InstallState.Idle
        }
    }

    fun clearCompletedOrErrorStateIfIdle() {
        if (!isUpdateWorkActive()) {
            _downloadState.value = UpdateDownloadState.Idle
            _installState.value = InstallState.Idle
            _isMinimizedToBackground.value = false
        }
    }

    /**
     * Starts an application-scoped background download + automatic PackageInstaller install.
     * Safe to call repeatedly — deduplicated via AtomicBoolean + active Job check.
     */
    fun startBackgroundDownloadAndInstall(
        context: Context,
        release: AppReleaseInfo,
        minimized: Boolean = false
    ) {
        val appCtx = context.applicationContext
        if (isAwaitingInstallConfirmation()) {
            if (minimized) _isMinimizedToBackground.value = true
            return
        }
        if (isDownloadInFlight.get() && activeUpdateJob?.isActive == true) {
            // Already running for a release — keep it alive without interrupting
            if (minimized) _isMinimizedToBackground.value = true
            return
        }
        if (!isDownloadInFlight.compareAndSet(false, true)) {
            return
        }

        _activeRelease.value = release
        _isMinimizedToBackground.value = minimized
        _installState.value = InstallState.Idle
        _downloadState.value = UpdateDownloadState.Downloading(0f, 0L, release.apkSizeBytes)

        ensureUpdateNotificationChannel(appCtx)
        postProgressNotification(appCtx, release.versionName, 0, 0L, release.apkSizeBytes)

        activeUpdateJob = updaterScope.launch {
            try {
                val result = downloadApkInternal(appCtx, release) { st ->
                    _downloadState.value = st
                    if (st is UpdateDownloadState.Downloading) {
                        val pct = (st.progress * 100f).toInt().coerceIn(0, 100)
                        postProgressNotification(
                            appCtx,
                            release.versionName,
                            pct,
                            st.downloadedBytes,
                            st.totalBytes
                        )
                    }
                }

                result.onSuccess { validatedApk ->
                    _downloadState.value = UpdateDownloadState.ReadyToInstall(validatedApk)
                    postInstallingNotification(appCtx, release.versionName)
                    installApkAutomatically(
                        context = appCtx,
                        apkFile = validatedApk,
                        versionName = release.versionName
                    )
                }.onFailure { err ->
                    cancelProgressNotification(appCtx)
                    if (err !is CancellationException) {
                        _downloadState.value = UpdateDownloadState.Error(
                            err.localizedMessage ?: "Download failed"
                        )
                    }
                }
            } catch (ce: CancellationException) {
                cancelProgressNotification(appCtx)
                _downloadState.value = UpdateDownloadState.Idle
                _installState.value = InstallState.Idle
                _isMinimizedToBackground.value = false
                throw ce
            } finally {
                isDownloadInFlight.set(false)
            }
        }
    }

    /**
     * Retries automatic installation if a validated APK is already on disk,
     * otherwise triggers a fresh background download + install.
     */
    fun retryInstallOrDownload(
        context: Context,
        release: AppReleaseInfo,
        forceRetry: Boolean = false
    ) {
        val appCtx = context.applicationContext
        if (isAwaitingInstallConfirmation()) {
            if (!forceRetry) return
            isAwaitingInstallConfirmation.set(false)
        }
        val cachedApk = File(getUpdatesDirectory(appCtx), "Glass-Finder-v${release.versionName}.apk")
        if (isValidApkFile(cachedApk, release.apkSizeBytes)) {
            if (isDownloadInFlight.get() && activeUpdateJob?.isActive == true) return
            if (!isDownloadInFlight.compareAndSet(false, true)) return
            _activeRelease.value = release
            _downloadState.value = UpdateDownloadState.ReadyToInstall(cachedApk)
            activeUpdateJob = updaterScope.launch {
                try {
                    ensureUpdateNotificationChannel(appCtx)
                    postInstallingNotification(appCtx, release.versionName)
                    installApkAutomatically(appCtx, cachedApk, release.versionName)
                } finally {
                    isDownloadInFlight.set(false)
                }
            }
        } else {
            startBackgroundDownloadAndInstall(appCtx, release, minimized = false)
        }
    }

    fun cancelActiveUpdate(context: Context) {
        val appCtx = context.applicationContext
        activeUpdateJob?.cancel()
        activeUpdateJob = null
        isDownloadInFlight.set(false)
        isAwaitingInstallConfirmation.set(false)
        _downloadState.value = UpdateDownloadState.Idle
        _installState.value = InstallState.Idle
        _isMinimizedToBackground.value = false
        cancelProgressNotification(appCtx)
        updaterScope.launch {
            try {
                val temp = File(getUpdatesDirectory(appCtx), TEMP_APK_FILENAME)
                if (temp.exists()) temp.delete()
            } catch (_: Exception) {}
        }
    }

    internal fun reportPendingUserAction(context: Context, versionName: String) {
        isAwaitingInstallConfirmation.set(true)
        cancelProgressNotification(context.applicationContext)
        _installState.value = InstallState.PendingUserConfirmation(versionName)
    }

    internal fun reportInstallSuccess(context: Context, versionName: String) {
        isAwaitingInstallConfirmation.set(false)
        val appCtx = context.applicationContext
        val resolvedVersion = versionName.ifBlank { getPendingInstallVersion(appCtx) }
            .ifBlank { BuildConfig.VERSION_NAME }
        clearPendingInstallVersion(appCtx)
        _installState.value = InstallState.Success(resolvedVersion)
        _downloadState.value = UpdateDownloadState.Idle
        _isMinimizedToBackground.value = false
        cancelProgressNotification(appCtx)
        showUpdateCompletedNotification(appCtx, resolvedVersion)
        updaterScope.launch {
            cleanupAllUpdateApksSync(appCtx)
        }
    }

    internal fun reportSignatureConflict(context: Context, rawMessage: String) {
        isAwaitingInstallConfirmation.set(false)
        cancelProgressNotification(context.applicationContext)
        _isMinimizedToBackground.value = false
        _installState.value = InstallState.SignatureConflict(rawMessage)
    }

    internal fun reportInstallFailure(context: Context, message: String) {
        isAwaitingInstallConfirmation.set(false)
        cancelProgressNotification(context.applicationContext)
        _isMinimizedToBackground.value = false
        _installState.value = InstallState.Failed(message)
    }

    private fun savePendingInstallVersion(context: Context, versionName: String) {
        try {
            context.applicationContext
                .getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PENDING_INSTALL_VERSION, versionName)
                .apply()
        } catch (_: Exception) {}
    }

    internal fun getPendingInstallVersion(context: Context): String {
        return try {
            context.applicationContext
                .getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PENDING_INSTALL_VERSION, "")
                .orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    internal fun clearPendingInstallVersion(context: Context) {
        try {
            context.applicationContext
                .getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_PENDING_INSTALL_VERSION)
                .apply()
        } catch (_: Exception) {}
    }

    // ---- System Notifications (Android 13+ POST_NOTIFICATIONS Safe) ----

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureUpdateNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val existing = nm.getNotificationChannel(NOTIFICATION_CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        NOTIFICATION_CHANNEL_ID,
                        NOTIFICATION_CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Download progress and completion status for Glass Finder app updates"
                        setShowBadge(false)
                    }
                    nm.createNotificationChannel(channel)
                }
            } catch (e: Exception) {
                Log.w(UPDATER_TAG, "Failed to create notification channel: ${e.message}")
            }
        }
    }

    private fun createLaunchAppPendingIntent(context: Context): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getActivity(context, 9100, launchIntent, flags)
    }

    private var lastNotificationEmitMs = 0L

    private fun postProgressNotification(
        context: Context,
        versionName: String,
        percent: Int,
        downloadedBytes: Long,
        totalBytes: Long
    ) {
        if (!canPostNotifications(context)) return
        val now = System.currentTimeMillis()
        if (percent in 1..99 && now - lastNotificationEmitMs < 400L) return
        lastNotificationEmitMs = now

        try {
            ensureUpdateNotificationChannel(context)
            val contentText = if (totalBytes > 0L) {
                "$percent% • ${formatBytes(downloadedBytes)} / ${formatBytes(totalBytes)}"
            } else {
                "Downloading update..."
            }
            val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Downloading Glass Finder v$versionName...")
                .setContentText(contentText)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setProgress(100, percent, totalBytes <= 0L)
                .setContentIntent(createLaunchAppPendingIntent(context))
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_PROGRESS, notification)
        } catch (se: SecurityException) {
            Log.w(UPDATER_TAG, "Notification permission missing: ${se.message}")
        } catch (_: Exception) {}
    }

    private fun postInstallingNotification(context: Context, versionName: String) {
        if (!canPostNotifications(context)) return
        try {
            ensureUpdateNotificationChannel(context)
            val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Installing Glass Finder v$versionName...")
                .setContentText("Applying verified update automatically")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setProgress(0, 0, true)
                .setContentIntent(createLaunchAppPendingIntent(context))
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_PROGRESS, notification)
        } catch (_: SecurityException) {
        } catch (_: Exception) {}
    }

    fun showUpdateCompletedNotification(context: Context, versionName: String) {
        cancelProgressNotification(context)
        if (!canPostNotifications(context)) return
        try {
            ensureUpdateNotificationChannel(context)
            val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Glass Finder updated to v$versionName")
                .setContentText("Tap to open Glass Finder by AAKIF")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(createLaunchAppPendingIntent(context))
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_COMPLETE, notification)
        } catch (_: SecurityException) {
        } catch (_: Exception) {}
    }

    fun cancelProgressNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_PROGRESS)
        } catch (_: Exception) {}
    }

    // ---- Changelog & Version Utilities ----

    /**
     * Strips accidental 64-char SHA-256 checksum blocks/lines from GitHub release bodies so
     * "What's New" always shows clean, readable user-facing commit notes.
     */
    fun sanitizeReleaseChangelog(rawBody: String): String {
        if (rawBody.isBlank()) return DEFAULT_FALLBACK_CHANGELOG

        val rawLines = rawBody.lines()
        val cleaned = ArrayList<String>(rawLines.size)
        var inVerificationSection = false
        var inCodeFence = false

        for (line in rawLines) {
            val trimmed = line.trim()

            if (VERIFICATION_HEADING_REGEX.matches(trimmed)) {
                inVerificationSection = true
                continue
            }

            if (inVerificationSection) {
                if (trimmed.startsWith("#")) {
                    inVerificationSection = false
                } else {
                    continue
                }
            }

            if (trimmed.startsWith("```")) {
                inCodeFence = !inCodeFence
                continue
            }

            if (SHA256_LINE_REGEX.containsMatchIn(trimmed)) {
                continue
            }

            if (inCodeFence && trimmed.endsWith(".apk", ignoreCase = true)) {
                continue
            }

            cleaned.add(line)
        }

        val result = cleaned
            .joinToString("\n")
            .trim()

        val hasReadableContent = result.lines().any { l ->
            val t = l.trim()
            t.isNotEmpty() && !t.startsWith("#") && t != "---"
        }

        return if (hasReadableContent) result else DEFAULT_FALLBACK_CHANGELOG
    }

    fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun isWifiConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun isNewerVersion(latestRaw: String, currentRaw: String): Boolean {
        val latest = parseVersionParts(latestRaw)
        val current = parseVersionParts(currentRaw)
        val maxLen = maxOf(latest.size, current.size)
        for (i in 0 until maxLen) {
            val l = latest.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = VERSION_CLEAN_REGEX.replace(raw.trim(), "")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isEmpty()) return listOf(0)
        return cleaned.split(NON_DIGIT_SPLIT_REGEX)
            .mapNotNull { it.toIntOrNull() }
            .ifEmpty { listOf(0) }
    }

    fun normalizeVersionLabel(raw: String): String {
        return VERSION_CLEAN_REGEX.replace(raw.trim(), "")
    }

    // ---- Unrestricted Release Checker (ETag / 304 Zero-Quota) ----

    suspend fun checkForUpdate(
        context: Context,
        themePreferences: ThemePreferences,
        force: Boolean = false
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!isCheckInFlight.compareAndSet(false, true)) {
            return@withContext UpdateCheckResult.Skipped
        }
        try {
            val appCtx = context.applicationContext
            val cachedMeta = try {
                themePreferences.getCachedReleaseHttpMeta()
            } catch (_: Exception) {
                CachedReleaseHttpMeta()
            }

            if (!isNetworkConnected(appCtx)) {
                val cachedRelease = parseReleaseJson(cachedMeta.rawJson)
                if (cachedRelease != null &&
                    (cachedRelease.downloadUrl.isNotBlank() || cachedRelease.apiAssetUrl.isNotBlank()) &&
                    isNewerVersion(cachedRelease.versionName, BuildConfig.VERSION_NAME)
                ) {
                    return@withContext UpdateCheckResult.UpdateAvailable(cachedRelease)
                }
                return@withContext if (force) {
                    UpdateCheckResult.Error("No internet connection. Connect and try again.")
                } else {
                    UpdateCheckResult.Skipped
                }
            }

            val reqBuilder = Request.Builder()
                .url(LATEST_RELEASE_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "GlassFinder-Android")

            if (cachedMeta.rawJson.isNotBlank()) {
                if (cachedMeta.etag.isNotBlank()) {
                    reqBuilder.header("If-None-Match", cachedMeta.etag)
                }
                if (cachedMeta.lastModified.isNotBlank()) {
                    reqBuilder.header("If-Modified-Since", cachedMeta.lastModified)
                }
            }

            NetworkHelper.sharedClient(appCtx).newCall(reqBuilder.build()).execute().use { response ->
                when (response.code) {
                    304 -> {
                        val cachedRelease = parseReleaseJson(cachedMeta.rawJson)
                            ?: return@withContext if (force) {
                                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME, null)
                            } else {
                                UpdateCheckResult.Skipped
                            }
                        return@withContext evaluateRelease(cachedRelease, force)
                    }

                    404 -> {
                        return@withContext if (force) {
                            UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME, null)
                        } else {
                            UpdateCheckResult.Skipped
                        }
                    }

                    200 -> {
                        val bodyStr = response.body?.string().orEmpty()
                        if (bodyStr.isBlank()) {
                            return@withContext fallbackFromCacheOrError(
                                cachedRawJson = cachedMeta.rawJson,
                                force = force,
                                errorMsg = "Empty response from update server"
                            )
                        }
                        val release = parseReleaseJson(bodyStr)
                            ?: return@withContext UpdateCheckResult.Error("Invalid release version metadata")

                        val newEtag = response.header("ETag").orEmpty()
                        val newLastMod = response.header("Last-Modified").orEmpty()
                        try {
                            themePreferences.setCachedReleaseHttpMeta(
                                etag = newEtag,
                                lastModified = newLastMod,
                                rawJson = bodyStr,
                                version = release.versionName,
                                notes = release.changelog
                            )
                        } catch (_: Exception) {}

                        return@withContext evaluateRelease(release, force)
                    }

                    else -> {
                        val errMsg = if (response.code == 403 || response.code == 429) {
                            "GitHub API rate limit reached. Please retry in a few minutes."
                        } else {
                            "Update server returned HTTP ${response.code}"
                        }
                        return@withContext fallbackFromCacheOrError(
                            cachedRawJson = cachedMeta.rawJson,
                            force = force,
                            errorMsg = errMsg
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val cachedMeta = try {
                themePreferences.getCachedReleaseHttpMeta()
            } catch (_: Exception) {
                CachedReleaseHttpMeta()
            }
            fallbackFromCacheOrError(
                cachedRawJson = cachedMeta.rawJson,
                force = force,
                errorMsg = e.localizedMessage ?: "Failed to check for updates"
            )
        } finally {
            isCheckInFlight.set(false)
        }
    }

    private fun evaluateRelease(release: AppReleaseInfo, force: Boolean): UpdateCheckResult {
        return if (isNewerVersion(release.versionName, BuildConfig.VERSION_NAME)) {
            if (release.downloadUrl.isBlank() && release.apiAssetUrl.isBlank()) {
                if (force) {
                    UpdateCheckResult.Error("Release v${release.versionName} has no APK file attached yet.")
                } else {
                    UpdateCheckResult.Skipped
                }
            } else {
                UpdateCheckResult.UpdateAvailable(release)
            }
        } else {
            UpdateCheckResult.UpToDate(
                currentVersion = BuildConfig.VERSION_NAME,
                latestRelease = release
            )
        }
    }

    private fun fallbackFromCacheOrError(
        cachedRawJson: String,
        force: Boolean,
        errorMsg: String
    ): UpdateCheckResult {
        val cachedRelease = parseReleaseJson(cachedRawJson)
        if (cachedRelease != null &&
            (cachedRelease.downloadUrl.isNotBlank() || cachedRelease.apiAssetUrl.isNotBlank()) &&
            isNewerVersion(cachedRelease.versionName, BuildConfig.VERSION_NAME)
        ) {
            return UpdateCheckResult.UpdateAvailable(cachedRelease)
        }
        return if (force) {
            UpdateCheckResult.Error(errorMsg)
        } else {
            UpdateCheckResult.Skipped
        }
    }

    private fun parseReleaseJson(bodyStr: String): AppReleaseInfo? {
        if (bodyStr.isBlank()) return null
        return try {
            val json = JSONObject(bodyStr)
            val tagName = json.optString("tag_name", "").trim()
            val versionName = normalizeVersionLabel(tagName).ifEmpty {
                normalizeVersionLabel(json.optString("name", ""))
            }
            if (versionName.isEmpty()) return null

            val releaseName = json.optString("name", "v$versionName").trim()
            val rawBody = json.optString("body", "").trim()
            val cleanChangelog = sanitizeReleaseChangelog(rawBody)
            val publishedAt = json.optString("published_at", "").trim()
            val htmlUrl = json.optString("html_url", "").trim()

            var apiAssetUrl = ""
            var browserDownloadUrl = ""
            var apkSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val assetName = asset.optString("name", "")
                    if (assetName.endsWith(".apk", ignoreCase = true)) {
                        apiAssetUrl = asset.optString("url", "").trim()
                        browserDownloadUrl = asset.optString("browser_download_url", "").trim()
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            AppReleaseInfo(
                versionName = versionName,
                tagName = tagName.ifEmpty { "v$versionName" },
                releaseName = releaseName,
                changelog = cleanChangelog,
                publishedAt = publishedAt,
                downloadUrl = browserDownloadUrl,
                apkSizeBytes = apkSize,
                htmlUrl = htmlUrl,
                apiAssetUrl = apiAssetUrl
            )
        } catch (_: Exception) {
            null
        }
    }

    // ---- Dual-Endpoint Binary APK Downloader with Magic-Byte Validation ----

    private fun hasZipApkMagicHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return try {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                val read = fis.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isValidApkFile(file: File, expectedSizeBytes: Long = 0L): Boolean {
        if (!file.exists() || !file.isFile) return false
        val len = file.length()
        if (len <= MIN_VALID_APK_BYTES) return false
        if (expectedSizeBytes > MIN_VALID_APK_BYTES && len != expectedSizeBytes) return false
        return hasZipApkMagicHeader(file)
    }

    private suspend fun downloadApkInternal(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (UpdateDownloadState) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = getUpdatesDirectory(context)
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        }
        val finalFile = File(updatesDir, "Glass-Finder-v${release.versionName}.apk")
        val tempFile = File(updatesDir, TEMP_APK_FILENAME)

        try {
            // Instant reuse if a validated APK for this exact release is already on disk
            if (isValidApkFile(finalFile, release.apkSizeBytes)) {
                onProgress(UpdateDownloadState.ReadyToInstall(finalFile))
                return@withContext Result.success(finalFile)
            }
            if (finalFile.exists()) finalFile.delete()
            if (tempFile.exists()) tempFile.delete()

            // Build ordered attempt list:
            // Primary: GitHub REST API asset URL (Accept: application/octet-stream)
            // Fallback (up to 3 retries): browser_download_url (Accept: application/octet-stream)
            val attemptUrls = buildList {
                if (release.apiAssetUrl.isNotBlank()) {
                    add(release.apiAssetUrl)
                }
                if (release.downloadUrl.isNotBlank()) {
                    add(release.downloadUrl)
                    add(release.downloadUrl)
                    add(release.downloadUrl)
                } else if (release.apiAssetUrl.isNotBlank()) {
                    add(release.apiAssetUrl)
                    add(release.apiAssetUrl)
                }
            }

            if (attemptUrls.isEmpty()) {
                throw IOException("Release v${release.versionName} does not contain a valid APK URL.")
            }

            val client = NetworkHelper.apkDownloadClient()
            var lastError: Throwable? = null

            for ((attemptIndex, targetUrl) in attemptUrls.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (tempFile.exists()) tempFile.delete()

                try {
                    Log.d(UPDATER_TAG, "APK download attempt ${attemptIndex + 1}/${attemptUrls.size}: $targetUrl")
                    val request = Request.Builder()
                        .url(targetUrl)
                        .header("Accept", "application/octet-stream")
                        .header("User-Agent", "GlassFinder-Android")
                        .build()

                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IOException("Download server returned HTTP ${response.code}")
                        }
                        val body = response.body ?: throw IOException("Empty APK response stream")
                        val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                        if (contentType.contains("text/html")) {
                            throw IOException("Server returned HTML page instead of APK binary")
                        }

                        val headerLen = body.contentLength()
                        val totalBytes = if (headerLen > 0L) headerLen else release.apkSizeBytes

                        onProgress(UpdateDownloadState.Downloading(0f, 0L, totalBytes))

                        body.byteStream().use { input ->
                            FileOutputStream(tempFile).use { output ->
                                val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                                var downloaded = 0L
                                var lastUiEmit = 0L
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    if (read > 0) {
                                        output.write(buffer, 0, read)
                                        downloaded += read

                                        val now = System.currentTimeMillis()
                                        if (now - lastUiEmit >= 80L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                            lastUiEmit = now
                                            val progress = if (totalBytes > 0L) {
                                                (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                            } else {
                                                0f
                                            }
                                            onProgress(UpdateDownloadState.Downloading(progress, downloaded, totalBytes))
                                        }
                                    }
                                }
                                // Flush & fsync to disk BEFORE closing and inspecting file size/header
                                output.flush()
                                try {
                                    output.fd.sync()
                                } catch (_: Exception) {}
                            }
                        }
                    }

                    // Strict post-close binary validation
                    if (!tempFile.exists() || tempFile.length() <= MIN_VALID_APK_BYTES) {
                        val actualBytes = if (tempFile.exists()) tempFile.length() else 0L
                        throw IOException("Downloaded APK is incomplete ($actualBytes bytes).")
                    }
                    if (!hasZipApkMagicHeader(tempFile)) {
                        throw IOException("Downloaded file is not a valid APK archive (invalid header).")
                    }

                    // Atomic rename to final versioned APK
                    if (finalFile.exists()) finalFile.delete()
                    if (!tempFile.renameTo(finalFile)) {
                        tempFile.copyTo(finalFile, overwrite = true)
                        tempFile.delete()
                    }

                    if (!isValidApkFile(finalFile)) {
                        throw IOException("Verified APK file failed integrity check after rename.")
                    }

                    onProgress(UpdateDownloadState.ReadyToInstall(finalFile))
                    return@withContext Result.success(finalFile)
                } catch (ce: CancellationException) {
                    try { tempFile.delete() } catch (_: Exception) {}
                    throw ce
                } catch (t: Throwable) {
                    lastError = t
                    Log.w(UPDATER_TAG, "APK download attempt ${attemptIndex + 1} failed: ${t.message}")
                    try { tempFile.delete() } catch (_: Exception) {}
                    if (attemptIndex < attemptUrls.lastIndex) {
                        delay(500L * (attemptIndex + 1))
                    }
                }
            }

            throw lastError ?: IOException("Unable to download APK from GitHub Releases.")
        } catch (ce: CancellationException) {
            try { tempFile.delete() } catch (_: Exception) {}
            onProgress(UpdateDownloadState.Idle)
            throw ce
        } catch (e: Exception) {
            try { tempFile.delete() } catch (_: Exception) {}
            val msg = e.localizedMessage ?: "Download failed"
            onProgress(UpdateDownloadState.Error(msg))
            Result.failure(e)
        }
    }

    // ---- Automatic & Silent PackageInstaller.Session Installer ----

    /**
     * Immediately commits the validated APK using Android's PackageInstaller.Session API.
     *
     * - Sets USER_ACTION_NOT_REQUIRED on Android 12+ (API 31+) for silent self-updates once
     *   Glass Finder is the installer/update owner.
     * - Sets setRequestUpdateOwnership(true) on Android 14+ (API 34+).
     * - Streams APK bytes safely on Dispatchers.IO, calls session.fsync(), and commits to
     *   [UpdateInstallReceiver].
     */
    suspend fun installApkAutomatically(
        context: Context,
        apkFile: File,
        versionName: String
    ): Boolean = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        if (isAwaitingInstallConfirmation()) {
            return@withContext false
        }
        if (!isValidApkFile(apkFile)) {
            reportInstallFailure(appCtx, "Downloaded APK file failed integrity verification. Tap Retry.")
            return@withContext false
        }

        _installState.value = InstallState.Installing(versionName)
        savePendingInstallVersion(appCtx, versionName)

        val packageInstaller = appCtx.packageManager.packageInstaller
        var sessionId = -1
        var session: PackageInstaller.Session? = null

        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(appCtx.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    setRequestUpdateOwnership(true)
                }
            }

            sessionId = packageInstaller.createSession(params)
            session = packageInstaller.openSession(sessionId)

            val apkLength = apkFile.length()
            session.openWrite("glass_finder_update.apk", 0L, apkLength).use { outStream ->
                FileInputStream(apkFile).use { inStream ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = inStream.read(buffer)
                        if (read == -1) break
                        outStream.write(buffer, 0, read)
                    }
                }
                session.fsync(outStream)
            }

            val callbackIntent = Intent(appCtx, UpdateInstallReceiver::class.java).apply {
                action = UpdateInstallReceiver.ACTION_INSTALL_STATUS
                putExtra(UpdateInstallReceiver.EXTRA_VERSION_NAME, versionName)
                putExtra(UpdateInstallReceiver.EXTRA_APK_PATH, apkFile.absolutePath)
            }
            val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val statusReceiverIntent = PendingIntent.getBroadcast(
                appCtx,
                sessionId,
                callbackIntent,
                pendingIntentFlags
            )

            session.commit(statusReceiverIntent.intentSender)
            session.close()
            session = null
            true
        } catch (ce: CancellationException) {
            abandonSessionSafely(packageInstaller, session, sessionId)
            _installState.value = InstallState.Idle
            cancelProgressNotification(appCtx)
            throw ce
        } catch (se: SecurityException) {
            abandonSessionSafely(packageInstaller, session, sessionId)
            reportInstallFailure(
                appCtx,
                "Install permission is required. Allow 'Install unknown apps' for Glass Finder."
            )
            false
        } catch (e: Exception) {
            abandonSessionSafely(packageInstaller, session, sessionId)
            reportInstallFailure(
                appCtx,
                e.localizedMessage ?: "Failed to start automatic installation."
            )
            false
        }
    }

    private fun abandonSessionSafely(
        installer: PackageInstaller,
        session: PackageInstaller.Session?,
        sessionId: Int
    ) {
        try {
            session?.abandon()
        } catch (_: Exception) {}
        try {
            session?.close()
        } catch (_: Exception) {}
        if (sessionId >= 0) {
            try {
                installer.abandonSession(sessionId)
            } catch (_: Exception) {}
        }
    }

    fun canInstallUnknownApps(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                context.packageManager.canRequestPackageInstalls()
            } catch (_: Exception) {
                false
            }
        } else {
            true
        }
    }

    fun createUnknownAppSourcesIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun createUninstallCurrentAppIntent(context: Context): Intent {
        return Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun cleanupAllUpdateApksSync(context: Context) {
        try {
            val dir = getUpdatesDirectory(context)
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (
                        file.name.endsWith(".apk", true) ||
                            file.name.endsWith(".apk.part", true) ||
                            file.name.endsWith(".apk.tmp", true)
                        )
                ) {
                    file.delete()
                }
            }
        } catch (_: Exception) {}
    }

    suspend fun cleanupOldApksAsync(context: Context) = withContext(Dispatchers.IO) {
        if (isDownloadInFlight.get()) return@withContext
        try {
            val dir = getUpdatesDirectory(context)
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (
                        file.name.endsWith(".apk", true) ||
                            file.name.endsWith(".apk.part", true) ||
                            file.name.endsWith(".apk.tmp", true)
                        )
                ) {
                    val currentApkName = "Glass-Finder-v${BuildConfig.VERSION_NAME}.apk"
                    val legacyApkName = "A2Z-GlassFinder-Pro-v${BuildConfig.VERSION_NAME}.apk"
                    val ageMs = System.currentTimeMillis() - file.lastModified()
                    if (file.name == currentApkName ||
                        file.name == legacyApkName ||
                        file.name.endsWith(".part") ||
                        file.name.endsWith(".tmp") ||
                        ageMs > TimeUnit.HOURS.toMillis(12)
                    ) {
                        file.delete()
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun getUpdatesDirectory(context: Context): File {
        return context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.cacheDir, "updates")
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun formatReleaseDate(isoDate: String): String {
        if (isoDate.isBlank()) return "Latest Release"
        return isoDate.substringBefore('T')
    }
}
