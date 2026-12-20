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
import androidx.core.content.pm.PackageInfoCompat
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
private const val DOWNLOAD_BUFFER_BYTES = 32 * 1024 // 32 KB streaming buffer
private const val UPDATE_PREFS_NAME = "glass_finder_update_meta"
private const val KEY_PENDING_INSTALL_VERSION = "pending_install_version"
private const val KEY_STAGED_APK_PATH = "staged_bg_apk_path"
private const val KEY_STAGED_APK_VERSION = "staged_bg_apk_version"
private const val KEY_JUST_UPDATED_VERSION = "just_updated_version"
private const val KEY_PARTIAL_VERSION = "partial_dl_version"
private const val KEY_PARTIAL_ETAG = "partial_dl_etag"
private const val KEY_PARTIAL_TOTAL_BYTES = "partial_dl_total_bytes"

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
        val totalBytes: Long,
        val resumedFromBytes: Long = 0L
    ) : UpdateDownloadState()
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState()
    data class Error(val message: String) : UpdateDownloadState()
}

sealed class InstallState {
    data object Idle : InstallState()
    data class Verifying(val versionName: String) : InstallState()
    data class ReadyForBackgroundInstall(
        val versionName: String,
        val apkFile: File
    ) : InstallState()
    data class Installing(val versionName: String) : InstallState()
    data class PendingUserConfirmation(
        val versionName: String,
        val confirmIntent: Intent? = null,
        val sessionId: Int = -1,
        val apkPath: String = ""
    ) : InstallState()
    data class PendingLegacyOneTap(
        val versionName: String,
        val apkFile: File
    ) : InstallState()
    data class Success(val versionName: String) : InstallState()
    data class Cancelled(
        val versionName: String,
        val message: String = "Installation was cancelled."
    ) : InstallState()
    data class SignatureConflict(val rawMessage: String) : InstallState()
    data class Failed(val message: String) : InstallState()
}

enum class BackgroundUpdateOutcome {
    UP_TO_DATE,
    STAGED_OR_INSTALLED,
    SKIPPED_BUSY,
    VERIFICATION_REJECTED,
    RETRYABLE_NETWORK_ERROR
}

/**
 * Application-scoped in-app GitHub Releases self-updater for Glass Finder by AAKIF.
 *
 * - Periodic 6-hour and startup checks driven by WorkManager ([AppUpdateScheduler] / [AppUpdateWorker]).
 * - Resumable background APK downloads using HTTP `Range: bytes=<offset>-` and `If-Range` ETag checks.
 * - Strict pre-install verification: package name, strictly higher `versionCode`, and matching
 *   signing certificate SHA-256 before any install attempt.
 * - Android 12+ (API 31+): commits via `PackageInstaller.Session` with `USER_ACTION_NOT_REQUIRED`
 *   and `setRequestUpdateOwnership(true)` (API 34+), deferring automatic background installs until
 *   the app moves to the background so active searches are never closed.
 * - Android 11 and lower (API <= 30): uses the standard one-tap installer (`FileProvider` + `ACTION_VIEW`).
 * - Fallback: `STATUS_PENDING_USER_ACTION` posts `"Update ready, tap to install"` notification when
 *   not inside the foreground dialog, and `UpdateDialog` reconciles real Success/Cancelled/Failed states.
 */
object AppUpdateManager {
    const val GITHUB_OWNER = "princemdaakif"
    const val GITHUB_REPO = "GLASS-FINDER-PRO"

    const val NOTIFICATION_CHANNEL_ID = "glassfinder_updates"
    const val NOTIFICATION_READY_CHANNEL_ID = "glassfinder_update_ready"
    private const val NOTIFICATION_CHANNEL_NAME = "App Updates"
    private const val NOTIFICATION_READY_CHANNEL_NAME = "Update Ready Alerts"
    private const val NOTIFICATION_ID_PROGRESS = 9101
    private const val NOTIFICATION_ID_COMPLETE = 9102
    private const val NOTIFICATION_ID_TAP_TO_INSTALL = 9103

    const val EXTRA_OPEN_PENDING_INSTALL = "com.glassfinderpro.aakif.EXTRA_OPEN_PENDING_INSTALL"
    const val EXTRA_INSTALL_VERSION = "com.glassfinderpro.aakif.EXTRA_INSTALL_VERSION"
    const val EXTRA_INSTALL_APK_PATH = "com.glassfinderpro.aakif.EXTRA_INSTALL_APK_PATH"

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
    private val isAppForegroundFlag = AtomicBoolean(false)
    private val isUpdateDialogVisibleFlag = AtomicBoolean(false)
    private val isBackgroundCommitInFlight = AtomicBoolean(false)

    @Volatile
    private var activeUpdateJob: Job? = null

    @Volatile
    private var lastActiveSessionId: Int = -1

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

        ### Automatic Background Self-Updater
        - **Resumable Background Downloads**: Checks on startup and every 6 hours via WorkManager, resumes interrupted downloads, verifies package name, versionCode & signing certificate, and applies updates in the background without closing active searches.
    """.trimIndent()

    // ---- Lifecycle & Visibility Tracking ----

    fun initializeUpdaterInBackground(context: Context) {
        val appCtx = context.applicationContext
        updaterScope.launch {
            AppUpdateScheduler.schedulePeriodicChecks(appCtx, replaceExisting = false)
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        isAppForegroundFlag.set(inForeground)
    }

    fun isAppInForeground(): Boolean = isAppForegroundFlag.get()

    fun setUpdateDialogVisible(visible: Boolean) {
        isUpdateDialogVisibleFlag.set(visible)
    }

    fun isUpdateDialogVisible(): Boolean = isUpdateDialogVisibleFlag.get()

    fun isAwaitingInstallConfirmation(): Boolean {
        val st = _installState.value
        return isAwaitingInstallConfirmation.get() ||
            st is InstallState.PendingUserConfirmation ||
            st is InstallState.PendingLegacyOneTap
    }

    fun isUpdateWorkActive(): Boolean {
        val st = _installState.value
        return isDownloadInFlight.get() ||
            isAwaitingInstallConfirmation() ||
            _downloadState.value is UpdateDownloadState.Downloading ||
            st is InstallState.Verifying ||
            st is InstallState.Installing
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
        val st = _installState.value
        if (!isDownloadInFlight.get() &&
            _downloadState.value !is UpdateDownloadState.Downloading &&
            st !is InstallState.Verifying &&
            st !is InstallState.Installing
        ) {
            isAwaitingInstallConfirmation.set(false)
            if (st !is InstallState.ReadyForBackgroundInstall) {
                _installState.value = InstallState.Idle
            }
            if (_downloadState.value is UpdateDownloadState.Error) {
                _downloadState.value = UpdateDownloadState.Idle
            }
            _isMinimizedToBackground.value = false
        }
    }

    /**
     * Triggered from [GlassFinderApp] when the last Activity stops (app enters background).
     * If a verified APK was staged while the user was searching, commits it now so the app
     * never closes unexpectedly during a search.
     */
    fun onAppMovedToBackground(context: Context) {
        val appCtx = context.applicationContext
        val staged = getStagedBackgroundUpdate(appCtx) ?: return
        val (stagedVersion, stagedFile) = staged
        if (!stagedFile.exists()) {
            clearStagedBackgroundUpdate(appCtx)
            return
        }
        if (isUpdateWorkActive() || !isBackgroundCommitInFlight.compareAndSet(false, true)) {
            return
        }

        updaterScope.launch {
            try {
                // Brief settle delay to ensure the user actually left the app (not a quick dialog transition)
                delay(1_200L)
                if (isAppInForeground()) {
                    return@launch
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (canInstallUnknownApps(appCtx)) {
                        clearStagedBackgroundUpdate(appCtx)
                        Log.d(UPDATER_TAG, "App moved to background; committing staged v$stagedVersion silently.")
                        installApkAutomatically(
                            context = appCtx,
                            apkFile = stagedFile,
                            versionName = stagedVersion,
                            userInitiated = false
                        )
                    } else {
                        showTapToInstallNotification(appCtx, stagedVersion, stagedFile.absolutePath)
                    }
                } else {
                    showTapToInstallNotification(appCtx, stagedVersion, stagedFile.absolutePath)
                }
            } finally {
                isBackgroundCommitInFlight.set(false)
            }
        }
    }

    /**
     * Entrypoint executed by [AppUpdateWorker] on app start and every 6 hours.
     * Checks GitHub Releases, downloads with resume support, verifies package/versionCode/cert,
     * and installs in background (Android 12+) or stages/notifies without closing foreground searches.
     */
    suspend fun runBackgroundWorkerSync(
        context: Context,
        themePreferences: ThemePreferences
    ): BackgroundUpdateOutcome = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        if (isUpdateWorkActive()) {
            return@withContext BackgroundUpdateOutcome.SKIPPED_BUSY
        }

        val checkResult = checkForUpdate(
            context = appCtx,
            themePreferences = themePreferences,
            force = false
        )

        val release = when (checkResult) {
            is UpdateCheckResult.UpdateAvailable -> checkResult.release
            is UpdateCheckResult.UpToDate -> {
                clearStagedBackgroundUpdate(appCtx)
                return@withContext BackgroundUpdateOutcome.UP_TO_DATE
            }
            is UpdateCheckResult.Error -> return@withContext BackgroundUpdateOutcome.RETRYABLE_NETWORK_ERROR
            UpdateCheckResult.Skipped -> return@withContext BackgroundUpdateOutcome.UP_TO_DATE
        }

        if (!isDownloadInFlight.compareAndSet(false, true)) {
            return@withContext BackgroundUpdateOutcome.SKIPPED_BUSY
        }

        try {
            _activeRelease.value = release
            _downloadState.value = UpdateDownloadState.Downloading(0f, 0L, release.apkSizeBytes)
            val downloadResult = downloadApkInternal(appCtx, release) { st ->
                _downloadState.value = st
                if (st is UpdateDownloadState.Downloading && isAppInForeground()) {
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

            val downloadedFile = downloadResult.getOrElse { err ->
                cancelProgressNotification(appCtx)
                if (err is CancellationException) throw err
                _downloadState.value = UpdateDownloadState.Error(
                    err.localizedMessage ?: "Download paused; will resume automatically."
                )
                return@withContext BackgroundUpdateOutcome.RETRYABLE_NETWORK_ERROR
            }

            cancelProgressNotification(appCtx)
            _downloadState.value = UpdateDownloadState.ReadyToInstall(downloadedFile)
            _installState.value = InstallState.Verifying(release.versionName)

            val verification = AppUpdateVerifier.verifyApkFile(appCtx, downloadedFile)
            if (verification !is ApkVerificationResult.Valid) {
                handleVerificationFailure(appCtx, downloadedFile, verification)
                return@withContext BackgroundUpdateOutcome.VERIFICATION_REJECTED
            }

            stageOrInstallVerifiedUpdate(
                context = appCtx,
                release = release,
                apkFile = downloadedFile,
                userInitiated = false
            )
            return@withContext BackgroundUpdateOutcome.STAGED_OR_INSTALLED
        } finally {
            isDownloadInFlight.set(false)
        }
    }

    /**
     * Starts an application-scoped background download + verification + install.
     * - When `deferInstallUntilBackground = true` (automatic check while app is open), downloads &
     *   verifies silently and waits until the app goes to background before installing on Android 12+.
     * - When `deferInstallUntilBackground = false` (user tapped "Update Now" in UpdateDialog),
     *   installs immediately after verification.
     */
    fun startBackgroundDownloadAndInstall(
        context: Context,
        release: AppReleaseInfo,
        minimized: Boolean = false,
        deferInstallUntilBackground: Boolean = false
    ) {
        val appCtx = context.applicationContext
        if (isDownloadInFlight.get() && activeUpdateJob?.isActive == true) {
            if (minimized) _isMinimizedToBackground.value = true
            return
        }
        if (!isDownloadInFlight.compareAndSet(false, true)) {
            return
        }

        isAwaitingInstallConfirmation.set(false)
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
                    _installState.value = InstallState.Verifying(release.versionName)
                    val verification = AppUpdateVerifier.verifyApkFile(appCtx, validatedApk)
                    if (verification !is ApkVerificationResult.Valid) {
                        handleVerificationFailure(appCtx, validatedApk, verification)
                        return@onSuccess
                    }

                    stageOrInstallVerifiedUpdate(
                        context = appCtx,
                        release = release,
                        apkFile = validatedApk,
                        userInitiated = !deferInstallUntilBackground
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

    private suspend fun stageOrInstallVerifiedUpdate(
        context: Context,
        release: AppReleaseInfo,
        apkFile: File,
        userInitiated: Boolean
    ) {
        val appCtx = context.applicationContext
        val isAndroid12Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        if (!userInitiated) {
            // Automatic background update flow: NEVER close the app while user is searching!
            if (isAndroid12Plus) {
                if (isAppInForeground()) {
                    saveStagedBackgroundUpdate(appCtx, release.versionName, apkFile.absolutePath)
                    cancelProgressNotification(appCtx)
                    _installState.value = InstallState.ReadyForBackgroundInstall(
                        versionName = release.versionName,
                        apkFile = apkFile
                    )
                    Log.d(
                        UPDATER_TAG,
                        "Verified v${release.versionName} staged; will install when app enters background."
                    )
                } else if (canInstallUnknownApps(appCtx)) {
                    clearStagedBackgroundUpdate(appCtx)
                    postInstallingNotification(appCtx, release.versionName)
                    installApkAutomatically(
                        context = appCtx,
                        apkFile = apkFile,
                        versionName = release.versionName,
                        userInitiated = false
                    )
                } else {
                    saveStagedBackgroundUpdate(appCtx, release.versionName, apkFile.absolutePath)
                    cancelProgressNotification(appCtx)
                    _installState.value = InstallState.ReadyForBackgroundInstall(
                        versionName = release.versionName,
                        apkFile = apkFile
                    )
                    showTapToInstallNotification(appCtx, release.versionName, apkFile.absolutePath)
                }
            } else {
                // Android 11 and lower: normal one-tap install via notification or foreground tap
                saveStagedBackgroundUpdate(appCtx, release.versionName, apkFile.absolutePath)
                cancelProgressNotification(appCtx)
                _installState.value = InstallState.ReadyForBackgroundInstall(
                    versionName = release.versionName,
                    apkFile = apkFile
                )
                showTapToInstallNotification(appCtx, release.versionName, apkFile.absolutePath)
            }
            return
        }

        // User-initiated install (tapped "Update Now" / "Install Now" / notification)
        clearStagedBackgroundUpdate(appCtx)
        if (isAndroid12Plus) {
            postInstallingNotification(appCtx, release.versionName)
            installApkAutomatically(
                context = appCtx,
                apkFile = apkFile,
                versionName = release.versionName,
                userInitiated = true
            )
        } else {
            // Android 11 and lower: normal one-tap install
            cancelProgressNotification(appCtx)
            savePendingInstallVersion(appCtx, release.versionName)
            isAwaitingInstallConfirmation.set(true)
            _installState.value = InstallState.PendingLegacyOneTap(
                versionName = release.versionName,
                apkFile = apkFile
            )
        }
    }

    /**
     * Retries installation if a verified APK is already on disk (abandoning any stale session),
     * otherwise resumes or starts downloading.
     */
    fun retryInstallOrDownload(
        context: Context,
        release: AppReleaseInfo,
        forceRetry: Boolean = false
    ) {
        val appCtx = context.applicationContext
        if (isAwaitingInstallConfirmation() && !forceRetry) {
            return
        }
        abandonLastActiveSession(appCtx)
        isAwaitingInstallConfirmation.set(false)
        cancelTapToInstallNotification(appCtx)

        val cachedApk = File(getUpdatesDirectory(appCtx), "Glass-Finder-v${release.versionName}.apk")
        if (isValidApkFile(cachedApk, release.apkSizeBytes)) {
            if (isDownloadInFlight.get() && activeUpdateJob?.isActive == true) return
            if (!isDownloadInFlight.compareAndSet(false, true)) return
            _activeRelease.value = release
            _downloadState.value = UpdateDownloadState.ReadyToInstall(cachedApk)
            activeUpdateJob = updaterScope.launch {
                try {
                    _installState.value = InstallState.Verifying(release.versionName)
                    val verification = AppUpdateVerifier.verifyApkFile(appCtx, cachedApk)
                    if (verification !is ApkVerificationResult.Valid) {
                        handleVerificationFailure(appCtx, cachedApk, verification)
                        return@launch
                    }
                    ensureUpdateNotificationChannel(appCtx)
                    stageOrInstallVerifiedUpdate(
                        context = appCtx,
                        release = release,
                        apkFile = cachedApk,
                        userInitiated = true
                    )
                } finally {
                    isDownloadInFlight.set(false)
                }
            }
        } else {
            startBackgroundDownloadAndInstall(
                context = appCtx,
                release = release,
                minimized = false,
                deferInstallUntilBackground = false
            )
        }
    }

    /**
     * Called when the user taps the "Update ready, tap to install" notification and enters MainActivity.
     * Returns an existing confirmation Intent if a live PackageInstaller session is waiting,
     * otherwise triggers install of the verified APK on disk.
     */
    fun resolveNotificationTapAction(
        context: Context,
        versionName: String,
        apkPath: String
    ): NotificationTapResolution {
        val appCtx = context.applicationContext
        cancelTapToInstallNotification(appCtx)

        // 1. Live PendingUserConfirmation session with valid confirmIntent
        val currentState = _installState.value
        if (currentState is InstallState.PendingUserConfirmation &&
            currentState.confirmIntent != null &&
            isSessionStillOpen(appCtx, currentState.sessionId)
        ) {
            return NotificationTapResolution.LaunchConfirmIntent(
                confirmIntent = currentState.confirmIntent,
                sessionId = currentState.sessionId,
                versionName = currentState.versionName
            )
        }

        // 2. Verified APK already on disk (either passed in intent or staged in prefs)
        val candidateFile = when {
            apkPath.isNotBlank() && File(apkPath).exists() -> File(apkPath)
            else -> getStagedBackgroundUpdate(appCtx)?.second
        }
        val resolvedVersion = versionName.ifBlank {
            getStagedBackgroundUpdate(appCtx)?.first ?: _activeRelease.value?.versionName.orEmpty()
        }

        if (candidateFile != null && candidateFile.exists()) {
            val release = _activeRelease.value ?: AppReleaseInfo(
                versionName = resolvedVersion.ifBlank { "Latest" },
                tagName = "v${resolvedVersion.ifBlank { "Latest" }}",
                releaseName = "Glass Finder v$resolvedVersion",
                changelog = DEFAULT_FALLBACK_CHANGELOG,
                publishedAt = "",
                downloadUrl = "",
                apkSizeBytes = candidateFile.length(),
                htmlUrl = ""
            )
            _activeRelease.value = release

            if (!canInstallUnknownApps(appCtx)) {
                return NotificationTapResolution.OpenUpdateDialog(release)
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                val verification = AppUpdateVerifier.verifyApkFile(appCtx, candidateFile)
                if (verification is ApkVerificationResult.Valid) {
                    savePendingInstallVersion(appCtx, release.versionName)
                    isAwaitingInstallConfirmation.set(true)
                    _installState.value = InstallState.PendingLegacyOneTap(release.versionName, candidateFile)
                    return NotificationTapResolution.LaunchLegacyOneTap(candidateFile, release.versionName)
                } else {
                    handleVerificationFailure(appCtx, candidateFile, verification)
                    return NotificationTapResolution.OpenUpdateDialog(release)
                }
            } else {
                retryInstallOrDownload(appCtx, release, forceRetry = true)
                return NotificationTapResolution.OpenUpdateDialog(release)
            }
        }

        return _activeRelease.value?.let { NotificationTapResolution.OpenUpdateDialog(it) }
            ?: NotificationTapResolution.None
    }

    fun cancelActiveUpdate(context: Context) {
        val appCtx = context.applicationContext
        activeUpdateJob?.cancel()
        activeUpdateJob = null
        abandonLastActiveSession(appCtx)
        isDownloadInFlight.set(false)
        isAwaitingInstallConfirmation.set(false)
        _downloadState.value = UpdateDownloadState.Idle
        _installState.value = InstallState.Idle
        _isMinimizedToBackground.value = false
        cancelProgressNotification(appCtx)
        cancelTapToInstallNotification(appCtx)
        clearStagedBackgroundUpdate(appCtx)
        updaterScope.launch {
            clearPartialDownloadFiles(appCtx)
        }
    }

    /**
     * Reconciles UI state after the Android system installer sheet returns to our foreground Activity.
     * Prevents the dialog from EVER getting stuck on "Opening system installer confirmation..."
     * if the user dismissed the system prompt without Android emitting STATUS_FAILURE_ABORTED.
     */
    fun reconcileAfterConfirmationReturned(
        context: Context,
        expectedSessionId: Int,
        versionName: String
    ) {
        val appCtx = context.applicationContext
        updaterScope.launch {
            // Allow any in-flight UpdateInstallReceiver broadcast to arrive first
            delay(650L)
            val current = _installState.value
            if (current !is InstallState.PendingUserConfirmation) return@launch
            if (expectedSessionId >= 0 && current.sessionId >= 0 && current.sessionId != expectedSessionId) {
                return@launch
            }

            val installer = appCtx.packageManager.packageInstaller
            val sessionInfo = if (current.sessionId >= 0) {
                try {
                    installer.getSessionInfo(current.sessionId)
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }

            if (sessionInfo != null && sessionInfo.isActive && sessionInfo.progress > 0f && sessionInfo.progress < 1f) {
                // Actively installing in PackageInstaller right now — reflect real Installing state
                _installState.value = InstallState.Installing(versionName)
                return@launch
            }

            // Session either vanished without success or user pressed Back/Cancel on the system sheet
            if (current.sessionId >= 0) {
                try {
                    installer.abandonSession(current.sessionId)
                } catch (_: Exception) {}
            }
            reportInstallCancelled(
                context = appCtx,
                versionName = versionName,
                message = "Installation was cancelled."
            )
        }
    }

    /**
     * Reconciles UI state after Android 11-and-lower one-tap ACTION_VIEW installer returns.
     */
    fun reconcileLegacyOneTapReturned(context: Context, versionName: String) {
        val appCtx = context.applicationContext
        updaterScope.launch {
            delay(450L)
            if (_installState.value !is InstallState.PendingLegacyOneTap) return@launch
            // If installation succeeded, Android restarts our process; returning here means cancelled.
            reportInstallCancelled(
                context = appCtx,
                versionName = versionName,
                message = "Installation was cancelled."
            )
        }
    }

    private fun isSessionStillOpen(context: Context, sessionId: Int): Boolean {
        if (sessionId < 0) return false
        return try {
            context.packageManager.packageInstaller.getSessionInfo(sessionId) != null
        } catch (_: Exception) {
            false
        }
    }

    private fun abandonLastActiveSession(context: Context) {
        val sid = lastActiveSessionId
        lastActiveSessionId = -1
        if (sid >= 0) {
            try {
                context.packageManager.packageInstaller.abandonSession(sid)
            } catch (_: Exception) {}
        }
    }

    private fun handleVerificationFailure(
        context: Context,
        apkFile: File,
        result: ApkVerificationResult
    ) {
        cancelProgressNotification(context)
        when (result) {
            is ApkVerificationResult.SignatureMismatch -> {
                Log.w(UPDATER_TAG, "APK verification rejected (signature): ${result.reason}")
                reportSignatureConflict(context, result.reason)
            }
            is ApkVerificationResult.PackageMismatch -> {
                try { apkFile.delete() } catch (_: Exception) {}
                val msg = "Security check failed: APK package '${result.actualPackage}' does not match '${result.expectedPackage}'."
                Log.w(UPDATER_TAG, msg)
                reportInstallFailure(context, msg)
            }
            is ApkVerificationResult.VersionNotNewer -> {
                try { apkFile.delete() } catch (_: Exception) {}
                val msg = "Downloaded build (versionCode ${result.candidateVersionCode}) is not newer than installed build (${result.installedVersionCode})."
                Log.w(UPDATER_TAG, msg)
                reportInstallFailure(context, msg)
            }
            is ApkVerificationResult.CorruptApk -> {
                try { apkFile.delete() } catch (_: Exception) {}
                Log.w(UPDATER_TAG, "APK verification rejected (corrupt): ${result.reason}")
                reportInstallFailure(context, result.reason)
            }
            is ApkVerificationResult.Valid -> Unit
        }
    }

    // ---- Receiver State Reporting ----

    internal fun reportPendingUserAction(
        context: Context,
        versionName: String,
        confirmIntent: Intent?,
        sessionId: Int,
        apkPath: String
    ) {
        isAwaitingInstallConfirmation.set(true)
        if (sessionId >= 0) {
            lastActiveSessionId = sessionId
        }
        cancelProgressNotification(context.applicationContext)
        _installState.value = InstallState.PendingUserConfirmation(
            versionName = versionName,
            confirmIntent = confirmIntent,
            sessionId = sessionId,
            apkPath = apkPath
        )
    }

    internal fun reportInstallSuccess(context: Context, versionName: String) {
        isAwaitingInstallConfirmation.set(false)
        lastActiveSessionId = -1
        val appCtx = context.applicationContext
        val resolvedVersion = versionName.ifBlank { getPendingInstallVersion(appCtx) }
            .ifBlank { BuildConfig.VERSION_NAME }
        clearPendingInstallVersion(appCtx)
        clearStagedBackgroundUpdate(appCtx)
        cancelProgressNotification(appCtx)
        cancelTapToInstallNotification(appCtx)
        _installState.value = InstallState.Success(resolvedVersion)
        _downloadState.value = UpdateDownloadState.Idle
        _isMinimizedToBackground.value = false
        showUpdateCompletedNotification(appCtx, resolvedVersion)
        updaterScope.launch {
            cleanupAllUpdateApksSync(appCtx)
        }
    }

    internal fun reportInstallCancelled(
        context: Context,
        versionName: String,
        message: String = "Installation was cancelled."
    ) {
        isAwaitingInstallConfirmation.set(false)
        lastActiveSessionId = -1
        val appCtx = context.applicationContext
        cancelProgressNotification(appCtx)
        cancelTapToInstallNotification(appCtx)
        _isMinimizedToBackground.value = false
        _installState.value = InstallState.Cancelled(
            versionName = versionName.ifBlank { _activeRelease.value?.versionName.orEmpty() },
            message = message
        )
    }

    internal fun reportSignatureConflict(context: Context, rawMessage: String) {
        isAwaitingInstallConfirmation.set(false)
        lastActiveSessionId = -1
        cancelProgressNotification(context.applicationContext)
        cancelTapToInstallNotification(context.applicationContext)
        _isMinimizedToBackground.value = false
        _installState.value = InstallState.SignatureConflict(rawMessage)
    }

    internal fun reportInstallFailure(context: Context, message: String) {
        isAwaitingInstallConfirmation.set(false)
        lastActiveSessionId = -1
        cancelProgressNotification(context.applicationContext)
        cancelTapToInstallNotification(context.applicationContext)
        _isMinimizedToBackground.value = false
        _installState.value = InstallState.Failed(message)
    }

    // ---- Persistent Update Metadata ----

    private fun updatePrefs(context: Context) =
        context.applicationContext.getSharedPreferences(UPDATE_PREFS_NAME, Context.MODE_PRIVATE)

    private fun savePendingInstallVersion(context: Context, versionName: String) {
        try {
            updatePrefs(context).edit().putString(KEY_PENDING_INSTALL_VERSION, versionName).apply()
        } catch (_: Exception) {}
    }

    internal fun getPendingInstallVersion(context: Context): String {
        return try {
            updatePrefs(context).getString(KEY_PENDING_INSTALL_VERSION, "").orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    internal fun clearPendingInstallVersion(context: Context) {
        try {
            updatePrefs(context).edit().remove(KEY_PENDING_INSTALL_VERSION).apply()
        } catch (_: Exception) {}
    }

    private fun saveStagedBackgroundUpdate(context: Context, versionName: String, apkPath: String) {
        try {
            updatePrefs(context).edit()
                .putString(KEY_STAGED_APK_VERSION, versionName)
                .putString(KEY_STAGED_APK_PATH, apkPath)
                .apply()
        } catch (_: Exception) {}
    }

    fun getStagedBackgroundUpdate(context: Context): Pair<String, File>? {
        return try {
            val prefs = updatePrefs(context)
            val version = prefs.getString(KEY_STAGED_APK_VERSION, "").orEmpty()
            val path = prefs.getString(KEY_STAGED_APK_PATH, "").orEmpty()
            if (version.isNotBlank() && path.isNotBlank()) {
                val file = File(path)
                if (file.exists() && file.isFile) version to file else null
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun clearStagedBackgroundUpdate(context: Context) {
        try {
            updatePrefs(context).edit()
                .remove(KEY_STAGED_APK_VERSION)
                .remove(KEY_STAGED_APK_PATH)
                .apply()
        } catch (_: Exception) {}
    }

    internal fun saveJustUpdatedVersion(context: Context, versionName: String) {
        try {
            updatePrefs(context).edit().putString(KEY_JUST_UPDATED_VERSION, versionName).apply()
        } catch (_: Exception) {}
    }

    fun consumeJustUpdatedVersion(context: Context): String? {
        return try {
            val prefs = updatePrefs(context)
            val version = prefs.getString(KEY_JUST_UPDATED_VERSION, "").orEmpty()
            if (version.isNotBlank()) {
                prefs.edit().remove(KEY_JUST_UPDATED_VERSION).apply()
                version
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun savePartialMeta(context: Context, versionName: String, etag: String, totalBytes: Long) {
        try {
            updatePrefs(context).edit()
                .putString(KEY_PARTIAL_VERSION, versionName)
                .putString(KEY_PARTIAL_ETAG, etag)
                .putLong(KEY_PARTIAL_TOTAL_BYTES, totalBytes)
                .apply()
        } catch (_: Exception) {}
    }

    private fun getPartialMeta(context: Context, versionName: String): Pair<String, Long> {
        return try {
            val prefs = updatePrefs(context)
            val savedVersion = prefs.getString(KEY_PARTIAL_VERSION, "").orEmpty()
            if (savedVersion == versionName) {
                val etag = prefs.getString(KEY_PARTIAL_ETAG, "").orEmpty()
                val total = prefs.getLong(KEY_PARTIAL_TOTAL_BYTES, 0L)
                etag to total
            } else {
                "" to 0L
            }
        } catch (_: Exception) {
            "" to 0L
        }
    }

    private fun clearPartialMeta(context: Context) {
        try {
            updatePrefs(context).edit()
                .remove(KEY_PARTIAL_VERSION)
                .remove(KEY_PARTIAL_ETAG)
                .remove(KEY_PARTIAL_TOTAL_BYTES)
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
                if (nm.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        NOTIFICATION_CHANNEL_ID,
                        NOTIFICATION_CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Download progress for Glass Finder app updates"
                        setShowBadge(false)
                    }
                    nm.createNotificationChannel(channel)
                }
                if (nm.getNotificationChannel(NOTIFICATION_READY_CHANNEL_ID) == null) {
                    val readyChannel = NotificationChannel(
                        NOTIFICATION_READY_CHANNEL_ID,
                        NOTIFICATION_READY_CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Tap-to-install and update completion alerts for Glass Finder"
                        setShowBadge(true)
                    }
                    nm.createNotificationChannel(readyChannel)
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

    private fun createTapToInstallPendingIntent(
        context: Context,
        versionName: String,
        apkPath: String
    ): PendingIntent {
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            action = "com.glassfinderpro.aakif.ACTION_TAP_TO_INSTALL_UPDATE"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PENDING_INSTALL, true)
            putExtra(EXTRA_INSTALL_VERSION, versionName)
            putExtra(EXTRA_INSTALL_APK_PATH, apkPath)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getActivity(context, NOTIFICATION_ID_TAP_TO_INSTALL, tapIntent, flags)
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
                .setContentText("Applying verified update")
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

    /**
     * Fallback notification required whenever STATUS_PENDING_USER_ACTION occurs in the background,
     * on Android 11 and lower, or when user confirmation is needed.
     */
    fun showTapToInstallNotification(
        context: Context,
        versionName: String,
        apkPath: String
    ) {
        cancelProgressNotification(context)
        if (!canPostNotifications(context)) return
        try {
            ensureUpdateNotificationChannel(context)
            val label = versionName.ifBlank { "latest" }
            val notification = NotificationCompat.Builder(context, NOTIFICATION_READY_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Update ready, tap to install")
                .setContentText("Glass Finder v$label has been verified and is ready.")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(createTapToInstallPendingIntent(context, versionName, apkPath))
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_TAP_TO_INSTALL, notification)
        } catch (_: SecurityException) {
        } catch (_: Exception) {}
    }

    fun showUpdateCompletedNotification(context: Context, versionName: String) {
        cancelProgressNotification(context)
        cancelTapToInstallNotification(context)
        if (!canPostNotifications(context)) return
        try {
            ensureUpdateNotificationChannel(context)
            val notification = NotificationCompat.Builder(context, NOTIFICATION_READY_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Updated to version $versionName")
                .setContentText("Glass Finder by AAKIF is now up to date.")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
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

    fun cancelTapToInstallNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_TAP_TO_INSTALL)
        } catch (_: Exception) {}
    }

    // ---- Changelog & Version Utilities ----

    fun sanitizeReleaseChangelog(rawBody: String): String {
        if (rawBody.isBlank() || rawBody.trim().equals("null", ignoreCase = true)) {
            return DEFAULT_FALLBACK_CHANGELOG
        }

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

    private fun JSONObject.optNonNullString(key: String, fallback: String = ""): String {
        if (isNull(key)) return fallback
        val value = optString(key, fallback).trim()
        return if (value.equals("null", ignoreCase = true)) fallback else value
    }

    private fun parseReleaseJson(bodyStr: String): AppReleaseInfo? {
        if (bodyStr.isBlank()) return null
        return try {
            val json = JSONObject(bodyStr)
            val tagName = json.optNonNullString("tag_name")
            val versionName = normalizeVersionLabel(tagName).ifEmpty {
                normalizeVersionLabel(json.optNonNullString("name"))
            }
            if (versionName.isEmpty()) return null

            val releaseName = json.optNonNullString("name", "v$versionName").ifEmpty { "v$versionName" }
            val rawBody = json.optNonNullString("body")
            val cleanChangelog = sanitizeReleaseChangelog(rawBody)
            val publishedAt = json.optNonNullString("published_at")
            val htmlUrl = json.optNonNullString("html_url")

            var apiAssetUrl = ""
            var browserDownloadUrl = ""
            var apkSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val assetName = asset.optNonNullString("name")
                    if (assetName.endsWith(".apk", ignoreCase = true)) {
                        apiAssetUrl = asset.optNonNullString("url")
                        browserDownloadUrl = asset.optNonNullString("browser_download_url")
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

    // ---- Resumable Dual-Endpoint Binary APK Downloader ----

    fun isValidApkFile(file: File, expectedSizeBytes: Long = 0L): Boolean {
        if (!file.exists() || !file.isFile) return false
        val len = file.length()
        if (len <= MIN_VALID_APK_BYTES) return false
        if (expectedSizeBytes > MIN_VALID_APK_BYTES && len != expectedSizeBytes) return false
        return AppUpdateVerifier.hasZipApkMagicHeader(file)
    }

    private fun getPartialApkFile(updatesDir: File, versionName: String): File {
        val safeVer = versionName.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
        return File(updatesDir, "Glass-Finder-v$safeVer.apk.part")
    }

    private fun clearPartialDownloadFiles(context: Context, keepFileName: String? = null) {
        try {
            val dir = getUpdatesDirectory(context)
            dir.listFiles()?.forEach { f ->
                if (f.isFile &&
                    (f.name.endsWith(".apk.part", true) || f.name.endsWith(".apk.tmp", true)) &&
                    f.name != keepFileName
                ) {
                    f.delete()
                }
            }
            if (keepFileName == null) {
                clearPartialMeta(context)
            }
        } catch (_: Exception) {}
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
        val partFile = getPartialApkFile(updatesDir, release.versionName)

        try {
            // Instant reuse if a valid APK for this exact release is already downloaded
            if (isValidApkFile(finalFile, release.apkSizeBytes)) {
                onProgress(UpdateDownloadState.ReadyToInstall(finalFile))
                return@withContext Result.success(finalFile)
            }
            if (finalFile.exists()) finalFile.delete()
            // Remove stale partial downloads from older versions, but KEEP current version's .part
            clearPartialDownloadFiles(context, keepFileName = partFile.name)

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

                try {
                    val existingBytes = if (partFile.exists() && partFile.isFile) partFile.length() else 0L
                    val (savedEtag, savedTotal) = getPartialMeta(context, release.versionName)
                    val expectedTotal = when {
                        release.apkSizeBytes > 0L -> release.apkSizeBytes
                        savedTotal > 0L -> savedTotal
                        else -> 0L
                    }

                    // If partial file somehow exceeded expected total, reset it cleanly
                    val resumeOffset = if (existingBytes > 0L && (expectedTotal <= 0L || existingBytes <= expectedTotal)) {
                        existingBytes
                    } else {
                        if (partFile.exists()) partFile.delete()
                        clearPartialMeta(context)
                        0L
                    }

                    Log.d(
                        UPDATER_TAG,
                        "APK download attempt ${attemptIndex + 1}/${attemptUrls.size} (resumeOffset=$resumeOffset): $targetUrl"
                    )

                    val reqBuilder = Request.Builder()
                        .url(targetUrl)
                        .header("Accept", "application/octet-stream")
                        .header("User-Agent", "GlassFinder-Android")

                    if (resumeOffset > 0L) {
                        reqBuilder.header("Range", "bytes=$resumeOffset-")
                        if (savedEtag.isNotBlank()) {
                            reqBuilder.header("If-Range", savedEtag)
                        }
                    }

                    var shouldResetAndRetry = false

                    client.newCall(reqBuilder.build()).execute().use { response ->
                        val httpCode = response.code
                        if (httpCode != 200 && httpCode != 206 && httpCode != 416) {
                            throw IOException("Download server returned HTTP $httpCode")
                        }

                        val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                        if (httpCode != 416 && contentType.contains("text/html")) {
                            throw IOException("Server returned HTML page instead of APK binary")
                        }

                        val body = response.body
                        val contentLength = body?.contentLength() ?: -1L
                        val decision = AppUpdateVerifier.decideRangeResponseAction(
                            httpCode = httpCode,
                            existingBytes = resumeOffset,
                            contentRangeHeader = response.header("Content-Range"),
                            contentLength = contentLength,
                            expectedTotalBytes = expectedTotal
                        )

                        when (decision.action) {
                            RangeResponseAction.ALREADY_COMPLETE -> {
                                Log.d(UPDATER_TAG, "Partial APK already complete ($resumeOffset bytes).")
                            }

                            RangeResponseAction.RESET_AND_RETRY -> {
                                Log.w(UPDATER_TAG, "Range response mismatch (HTTP $httpCode); resetting partial file.")
                                if (partFile.exists()) partFile.delete()
                                clearPartialMeta(context)
                                shouldResetAndRetry = true
                            }

                            RangeResponseAction.APPEND_PARTIAL,
                            RangeResponseAction.RESTART_FULL -> {
                                val streamBody = body ?: throw IOException("Empty APK response stream")
                                val appendMode = decision.action == RangeResponseAction.APPEND_PARTIAL
                                val startBytes = if (appendMode) decision.startOffsetBytes else 0L
                                val totalBytes = decision.totalBytes

                                val respEtag = response.header("ETag").orEmpty().ifBlank { savedEtag }
                                savePartialMeta(context, release.versionName, respEtag, totalBytes)

                                val initialProgress = if (totalBytes > 0L) {
                                    (startBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                onProgress(
                                    UpdateDownloadState.Downloading(
                                        progress = initialProgress,
                                        downloadedBytes = startBytes,
                                        totalBytes = totalBytes,
                                        resumedFromBytes = if (appendMode) startBytes else 0L
                                    )
                                )

                                streamBody.byteStream().use { input ->
                                    FileOutputStream(partFile, appendMode).use { output ->
                                        val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
                                        var downloaded = startBytes
                                        var lastUiEmit = 0L
                                        try {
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
                                                        onProgress(
                                                            UpdateDownloadState.Downloading(
                                                                progress = progress,
                                                                downloadedBytes = downloaded,
                                                                totalBytes = totalBytes,
                                                                resumedFromBytes = if (appendMode) startBytes else 0L
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        } finally {
                                            // Always flush bytes written so far so interruptions can resume cleanly
                                            try {
                                                output.flush()
                                                output.fd.sync()
                                            } catch (_: Exception) {}
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (shouldResetAndRetry) {
                        continue
                    }

                    // Post-EOF integrity check
                    if (!partFile.exists() || partFile.length() <= MIN_VALID_APK_BYTES) {
                        val actualBytes = if (partFile.exists()) partFile.length() else 0L
                        throw IOException("Downloaded APK is incomplete ($actualBytes bytes).")
                    }
                    if (!AppUpdateVerifier.hasZipApkMagicHeader(partFile)) {
                        // Corrupt partial file — discard so next attempt starts clean
                        try { partFile.delete() } catch (_: Exception) {}
                        clearPartialMeta(context)
                        throw IOException("Downloaded file is not a valid APK archive (invalid header).")
                    }
                    if (release.apkSizeBytes > MIN_VALID_APK_BYTES && partFile.length() < release.apkSizeBytes) {
                        // Truncated stream (connection dropped before full size): KEEP partFile for resume!
                        throw IOException(
                            "Connection interrupted at ${formatBytes(partFile.length())} / ${formatBytes(release.apkSizeBytes)}."
                        )
                    }

                    // Atomic rename to final versioned APK
                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        partFile.copyTo(finalFile, overwrite = true)
                        partFile.delete()
                    }
                    clearPartialMeta(context)

                    if (!isValidApkFile(finalFile)) {
                        try { finalFile.delete() } catch (_: Exception) {}
                        throw IOException("Verified APK file failed integrity check after rename.")
                    }

                    onProgress(UpdateDownloadState.ReadyToInstall(finalFile))
                    return@withContext Result.success(finalFile)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    lastError = t
                    Log.w(UPDATER_TAG, "APK download attempt ${attemptIndex + 1} failed: ${t.message}")
                    // Keep partFile intact on network interruptions so next attempt / WorkManager resumes!
                    if (attemptIndex < attemptUrls.lastIndex) {
                        delay(600L * (attemptIndex + 1))
                    }
                }
            }

            throw lastError ?: IOException("Unable to download APK from GitHub Releases.")
        } catch (ce: CancellationException) {
            onProgress(UpdateDownloadState.Idle)
            throw ce
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Download failed"
            onProgress(UpdateDownloadState.Error(msg))
            Result.failure(e)
        }
    }

    // ---- Android 12+ PackageInstaller.Session Installer ----

    /**
     * Commits a verified APK using Android's PackageInstaller.Session API (Android 12+ / API 31+).
     * Always verifies package name, higher versionCode, and matching signing certificate first.
     */
    suspend fun installApkAutomatically(
        context: Context,
        apkFile: File,
        versionName: String,
        userInitiated: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            // Android 11 and lower always uses normal one-tap install
            val verification = AppUpdateVerifier.verifyApkFile(appCtx, apkFile)
            if (verification !is ApkVerificationResult.Valid) {
                handleVerificationFailure(appCtx, apkFile, verification)
                return@withContext false
            }
            if (userInitiated) {
                savePendingInstallVersion(appCtx, versionName)
                isAwaitingInstallConfirmation.set(true)
                _installState.value = InstallState.PendingLegacyOneTap(versionName, apkFile)
            } else {
                saveStagedBackgroundUpdate(appCtx, versionName, apkFile.absolutePath)
                showTapToInstallNotification(appCtx, versionName, apkFile.absolutePath)
            }
            return@withContext true
        }

        // Strict pre-install verification: package name, higher versionCode, same signing certificate
        _installState.value = InstallState.Verifying(versionName)
        val verification = AppUpdateVerifier.verifyApkFile(appCtx, apkFile)
        if (verification !is ApkVerificationResult.Valid) {
            handleVerificationFailure(appCtx, apkFile, verification)
            return@withContext false
        }

        abandonLastActiveSession(appCtx)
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
            lastActiveSessionId = sessionId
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
                e.localizedMessage ?: "Failed to start installation."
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
        if (lastActiveSessionId == sessionId) {
            lastActiveSessionId = -1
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

    /**
     * Builds the standard one-tap Android 11-and-lower install Intent via FileProvider.
     * Note: Android 12+ always uses PackageInstaller.Session and never calls this.
     */
    fun createLegacyOneTapInstallIntent(context: Context, apkFile: File): Intent? {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                apkFile
            )
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun getInstalledVersionCode(context: Context): Long {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            PackageInfoCompat.getLongVersionCode(info)
        } catch (_: Exception) {
            BuildConfig.VERSION_CODE.toLong()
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
            clearPartialMeta(context)
        } catch (_: Exception) {}
    }

    suspend fun cleanupOldApksAsync(context: Context) = withContext(Dispatchers.IO) {
        if (isDownloadInFlight.get()) return@withContext
        try {
            val stagedPath = getStagedBackgroundUpdate(context)?.second?.absolutePath
            val dir = getUpdatesDirectory(context)
            dir.listFiles()?.forEach { file ->
                if (!file.isFile) return@forEach
                if (stagedPath != null && file.absolutePath == stagedPath) return@forEach
                val isUpdateArtifact = file.name.endsWith(".apk", true) ||
                    file.name.endsWith(".apk.part", true) ||
                    file.name.endsWith(".apk.tmp", true)
                if (!isUpdateArtifact) return@forEach

                val currentApkName = "Glass-Finder-v${BuildConfig.VERSION_NAME}.apk"
                val legacyApkName = "A2Z-GlassFinder-Pro-v${BuildConfig.VERSION_NAME}.apk"
                val ageMs = System.currentTimeMillis() - file.lastModified()
                when {
                    file.name == currentApkName || file.name == legacyApkName -> file.delete()
                    file.name.endsWith(".apk.tmp", true) -> file.delete()
                    // Keep active .apk.part files for up to 24h so interrupted downloads can resume
                    file.name.endsWith(".apk.part", true) && ageMs > TimeUnit.HOURS.toMillis(24) -> {
                        file.delete()
                        clearPartialMeta(context)
                    }
                    file.name.endsWith(".apk", true) && ageMs > TimeUnit.HOURS.toMillis(24) -> file.delete()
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

sealed class NotificationTapResolution {
    data object None : NotificationTapResolution()
    data class LaunchConfirmIntent(
        val confirmIntent: Intent,
        val sessionId: Int,
        val versionName: String
    ) : NotificationTapResolution()
    data class LaunchLegacyOneTap(
        val apkFile: File,
        val versionName: String
    ) : NotificationTapResolution()
    data class OpenUpdateDialog(val release: AppReleaseInfo) : NotificationTapResolution()
}
