package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

private const val WORKER_TAG = "AppUpdateWorker"

/**
 * Schedules WorkManager background self-update checks:
 * - Periodic check every 6 hours (with connected network constraint and exponential backoff).
 * - One-time check on app start.
 * - Restarted cleanly from [PackageReplacedReceiver] after MY_PACKAGE_REPLACED.
 */
object AppUpdateScheduler {
    const val UNIQUE_PERIODIC_WORK_NAME = "glass_finder_periodic_update_check"
    const val UNIQUE_STARTUP_WORK_NAME = "glass_finder_startup_update_check"
    const val CHECK_INTERVAL_HOURS = 6L

    fun schedulePeriodicChecks(
        context: Context,
        replaceExisting: Boolean = false
    ) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(
                CHECK_INTERVAL_HOURS,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    15L,
                    TimeUnit.MINUTES
                )
                .addTag(UNIQUE_PERIODIC_WORK_NAME)
                .build()

            val policy = if (replaceExisting) {
                ExistingPeriodicWorkPolicy.UPDATE
            } else {
                ExistingPeriodicWorkPolicy.KEEP
            }

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(UNIQUE_PERIODIC_WORK_NAME, policy, request)

            Log.d(
                WORKER_TAG,
                "Scheduled 6-hour WorkManager update checks (replaceExisting=$replaceExisting)"
            )
        } catch (e: Exception) {
            Log.w(WORKER_TAG, "Failed to schedule periodic update checks: ${e.message}")
        }
    }

    fun enqueueStartupCheck(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<AppUpdateWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    5L,
                    TimeUnit.MINUTES
                )
                .addTag(UNIQUE_STARTUP_WORK_NAME)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    UNIQUE_STARTUP_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    request
                )
        } catch (e: Exception) {
            Log.w(WORKER_TAG, "Failed to enqueue startup update check: ${e.message}")
        }
    }
}

/**
 * WorkManager worker that checks GitHub Releases, downloads new APKs with resume support,
 * verifies package name / versionCode / signing certificate, and either installs silently
 * while the app is in the background (Android 12+) or stages / notifies for tap-to-install.
 */
class AppUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val appCtx = applicationContext
        val themePreferences = ThemePreferences(appCtx)

        val autoBackgroundEnabled = try {
            themePreferences.autoBackgroundUpdate.first()
        } catch (_: Exception) {
            true
        }

        if (!autoBackgroundEnabled) {
            Log.d(WORKER_TAG, "Auto background update disabled by user preference; skipping worker run.")
            return Result.success()
        }

        if (AppUpdateManager.isAppInForeground()) {
            Log.d(WORKER_TAG, "App is active in foreground; deferring background update worker.")
            return Result.success()
        }

        val outcome = AppUpdateManager.runBackgroundWorkerSync(
            context = appCtx,
            themePreferences = themePreferences
        )

        return when (outcome) {
            BackgroundUpdateOutcome.UP_TO_DATE,
            BackgroundUpdateOutcome.STAGED_OR_INSTALLED,
            BackgroundUpdateOutcome.SKIPPED_BUSY,
            BackgroundUpdateOutcome.VERIFICATION_REJECTED -> Result.success()

            BackgroundUpdateOutcome.RETRYABLE_NETWORK_ERROR -> {
                if (runAttemptCount < 4) Result.retry() else Result.failure()
            }
        }
    }
}
