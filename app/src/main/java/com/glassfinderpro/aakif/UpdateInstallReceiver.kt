package com.glassfinderpro.aakif

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import androidx.core.content.IntentCompat
import java.io.File

private const val RECEIVER_TAG = "UpdateInstallReceiver"

/**
 * Receives installation session status callbacks from Android's PackageInstaller.Session API.
 *
 * - On Android 12+ when Glass Finder is the installer/update owner with
 *   UPDATE_PACKAGES_WITHOUT_USER_ACTION, commits silently straight to STATUS_SUCCESS.
 * - On STATUS_PENDING_USER_ACTION:
 *   - Never relies on blocked background Activity launches from a BroadcastReceiver.
 *   - When the app is in the background (or the update dialog isn't foreground-active), posts
 *     the "Update ready, tap to install" notification whose PendingIntent launches confirmation cleanly.
 *   - When UpdateDialog is open in the foreground, delivers confirmIntent + sessionId via
 *     InstallState.PendingUserConfirmation so the foreground Activity launches it directly.
 * - Reports real Success, Cancelled (STATUS_FAILURE_ABORTED), SignatureConflict, or Error status.
 */
class UpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return

        val appCtx = context.applicationContext
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val versionName = intent.getStringExtra(EXTRA_VERSION_NAME).orEmpty()
        val apkPath = intent.getStringExtra(EXTRA_APK_PATH).orEmpty()

        Log.d(
            RECEIVER_TAG,
            "PackageInstaller status=$status sessionId=$sessionId version=$versionName msg=$statusMessage"
        )

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java
                )
                if (confirmIntent != null) {
                    AppUpdateManager.reportPendingUserAction(
                        context = appCtx,
                        versionName = versionName,
                        confirmIntent = confirmIntent,
                        sessionId = sessionId,
                        apkPath = apkPath
                    )
                    // Always post "Update ready, tap to install" when not actively inside UpdateDialog
                    // (especially in background, where startActivity from a BroadcastReceiver is blocked).
                    if (!AppUpdateManager.isAppInForeground() || !AppUpdateManager.isUpdateDialogVisible()) {
                        AppUpdateManager.showTapToInstallNotification(
                            context = appCtx,
                            versionName = versionName,
                            apkPath = apkPath
                        )
                    }
                } else {
                    AppUpdateManager.reportInstallFailure(
                        appCtx,
                        "System confirmation prompt was unavailable."
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                if (apkPath.isNotBlank()) {
                    try {
                        val file = File(apkPath)
                        if (file.exists()) file.delete()
                    } catch (_: Exception) {}
                }
                AppUpdateManager.reportInstallSuccess(appCtx, versionName)
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                AppUpdateManager.reportSignatureConflict(
                    appCtx,
                    statusMessage.ifBlank { "INSTALL_FAILED_UPDATE_INCOMPATIBLE" }
                )
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppUpdateManager.reportInstallCancelled(
                    context = appCtx,
                    versionName = versionName,
                    message = "Installation was cancelled."
                )
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                AppUpdateManager.reportInstallFailure(
                    appCtx,
                    "Not enough free storage space to install this update."
                )
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                AppUpdateManager.reportInstallFailure(
                    appCtx,
                    statusMessage.ifBlank { "Downloaded APK package is invalid or corrupted." }
                )
            }

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                AppUpdateManager.reportInstallFailure(
                    appCtx,
                    statusMessage.ifBlank { "This update package is incompatible with your device." }
                )
            }

            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                AppUpdateManager.reportInstallFailure(
                    appCtx,
                    statusMessage.ifBlank { "Installation was blocked by Android security settings." }
                )
            }

            else -> {
                val lowerMsg = statusMessage.lowercase()
                if (lowerMsg.contains("update_incompatible") ||
                    lowerMsg.contains("signatures do not match") ||
                    lowerMsg.contains("conflict")
                ) {
                    AppUpdateManager.reportSignatureConflict(appCtx, statusMessage)
                } else {
                    AppUpdateManager.reportInstallFailure(
                        appCtx,
                        statusMessage.ifBlank { "Package installation failed (status $status)." }
                    )
                }
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.glassfinderpro.aakif.ACTION_UPDATE_INSTALL_STATUS"
        const val EXTRA_VERSION_NAME = "extra_update_version_name"
        const val EXTRA_APK_PATH = "extra_update_apk_path"
    }
}

/**
 * Triggered by Android immediately after Glass Finder replaces itself with a newer APK.
 * Restarts the 6-hour WorkManager update checks, cleans up cached APKs, records the updated
 * version for an in-app banner/snackbar, and posts the "Updated to version X" notification.
 */
class PackageReplacedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val appCtx = context.applicationContext
        val installedVersion = BuildConfig.VERSION_NAME.ifBlank {
            AppUpdateManager.getPendingInstallVersion(appCtx)
        }
        AppUpdateManager.clearPendingInstallVersion(appCtx)
        AppUpdateManager.clearStagedBackgroundUpdate(appCtx)
        AppUpdateManager.cleanupAllUpdateApksSync(appCtx)
        AppUpdateManager.saveJustUpdatedVersion(appCtx, installedVersion)
        AppUpdateScheduler.schedulePeriodicChecks(appCtx, replaceExisting = true)
        AppUpdateManager.showUpdateCompletedNotification(appCtx, installedVersion)
    }
}
