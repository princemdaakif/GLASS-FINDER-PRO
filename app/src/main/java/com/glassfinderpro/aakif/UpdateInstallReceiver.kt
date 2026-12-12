package com.glassfinderpro.aakif

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import java.io.File

/**
 * Receives installation session status callbacks from Android's PackageInstaller.Session API.
 *
 * - On Android 12+ when Glass Finder is the update owner, updates commit silently straight to STATUS_SUCCESS.
 * - On OEMs or first-time sideloads requiring confirmation (STATUS_PENDING_USER_ACTION), immediately
 *   launches the system confirmation intent automatically with zero extra user taps.
 * - On STATUS_SUCCESS, deletes cached update APK files and posts the "Updated to v<version>" notification.
 * - On signature mismatches (STATUS_FAILURE_CONFLICT / INSTALL_FAILED_UPDATE_INCOMPATIBLE), emits
 *   InstallState.SignatureConflict so UpdateDialog renders a guided backup + one-time uninstall recovery card.
 */
class UpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return

        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        val versionName = intent.getStringExtra(EXTRA_VERSION_NAME).orEmpty()
        val apkPath = intent.getStringExtra(EXTRA_APK_PATH).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                if (AppUpdateManager.isAwaitingInstallConfirmation()) {
                    return
                }
                val confirmIntent = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java
                )
                if (confirmIntent != null) {
                    AppUpdateManager.reportPendingUserAction(context, versionName)
                    try {
                        confirmIntent.addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                        context.startActivity(confirmIntent)
                    } catch (e: Exception) {
                        AppUpdateManager.reportInstallFailure(
                            context,
                            e.localizedMessage ?: "Unable to launch system package installer."
                        )
                    }
                } else {
                    AppUpdateManager.reportInstallFailure(
                        context,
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
                AppUpdateManager.reportInstallSuccess(context, versionName)
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                AppUpdateManager.reportSignatureConflict(
                    context,
                    statusMessage.ifBlank { "INSTALL_FAILED_UPDATE_INCOMPATIBLE" }
                )
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppUpdateManager.reportInstallFailure(
                    context,
                    "Installation was cancelled. Tap Retry Install to try again."
                )
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                AppUpdateManager.reportInstallFailure(
                    context,
                    "Not enough free storage space to install this update."
                )
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                AppUpdateManager.reportInstallFailure(
                    context,
                    statusMessage.ifBlank { "Downloaded APK package is invalid or corrupted. Tap Retry Install." }
                )
            }

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                AppUpdateManager.reportInstallFailure(
                    context,
                    statusMessage.ifBlank { "This update package is incompatible with your device." }
                )
            }

            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                AppUpdateManager.reportInstallFailure(
                    context,
                    statusMessage.ifBlank { "Installation was blocked by Android security settings." }
                )
            }

            else -> {
                val lowerMsg = statusMessage.lowercase()
                if (lowerMsg.contains("update_incompatible") ||
                    lowerMsg.contains("signatures do not match") ||
                    lowerMsg.contains("conflict")
                ) {
                    AppUpdateManager.reportSignatureConflict(context, statusMessage)
                } else {
                    AppUpdateManager.reportInstallFailure(
                        context,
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
 * Cleans up cached update APKs and posts the "Glass Finder updated to v<version>" notification
 * even when Android restarted the app process during a silent Android 12+ background update.
 */
class PackageReplacedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val appCtx = context.applicationContext
        val installedVersion = AppUpdateManager.getPendingInstallVersion(appCtx)
            .ifBlank { BuildConfig.VERSION_NAME }
        AppUpdateManager.clearPendingInstallVersion(appCtx)
        AppUpdateManager.cleanupAllUpdateApksSync(appCtx)
        AppUpdateManager.showUpdateCompletedNotification(appCtx, installedVersion)
    }
}
