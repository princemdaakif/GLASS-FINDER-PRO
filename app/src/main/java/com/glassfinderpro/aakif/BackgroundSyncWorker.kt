package com.glassfinderpro.aakif

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

private const val BG_SYNC_TAG = "BackgroundSyncWorker"

/**
 * Schedules a single deduplicated WorkManager background sync job whenever the user leaves
 * the app (Home button / background).
 *
 * Requires [NetworkType.CONNECTED] and never runs heavy downloads while the user is actively
 * using the app in the foreground.
 */
object BackgroundSyncScheduler {
    const val UNIQUE_BG_SYNC_WORK_NAME = "glass_finder_background_sync"
    const val BG_SYNC_WORK_TAG = "glass_finder_background_sync_tag"

    fun enqueueOnAppBackground(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<BackgroundSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    5L,
                    TimeUnit.MINUTES
                )
                .addTag(BG_SYNC_WORK_TAG)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    UNIQUE_BG_SYNC_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    request
                )
            Log.i(BG_SYNC_TAG, "Enqueued background sync WorkManager job (NetworkType.CONNECTED)")
        } catch (t: Throwable) {
            Log.w(BG_SYNC_TAG, "Failed to enqueue background sync job: ${t.message}")
        }
    }
}

/**
 * WorkManager job triggered when the app goes to the background (Home button):
 * 1. Updates Meibo & NE-Minute catalogs in Room (using ETag / Last-Modified and skipping
 *    catalog checks if already checked within the last 1 hour).
 * 2. Prefetches photos & specs for recently searched models.
 * 3. Checks & stages any available app update (when auto-update is enabled).
 *
 * Yields early if the user returns to the foreground so large downloads never compete
 * with active interactive searches.
 */
class BackgroundSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val appCtx = applicationContext

        // Never run large background downloads while the user is actively using the app
        if (AppUpdateManager.isAppInForeground()) {
            Log.d(BG_SYNC_TAG, "App is currently in foreground; skipping background sync run.")
            return Result.success()
        }

        if (!NetworkMonitor.isValidatedInternetAvailable(appCtx)) {
            Log.d(BG_SYNC_TAG, "No validated internet available during background sync; retrying later.")
            return if (runAttemptCount < 3) Result.retry() else Result.success()
        }

        // 1. Update Meibo & NE-Minute catalogs in Room (skips automatically if checked within last 1 hour)
        try {
            CatalogIndexRepository.getInstance(appCtx).refreshBothCatalogsInParallel(
                force = false,
                minCheckIntervalMs = CatalogIndexRepository.ONE_HOUR_MS
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(BG_SYNC_TAG, "Background catalog sync error: ${t.message}")
        }

        if (AppUpdateManager.isAppInForeground()) {
            Log.d(BG_SYNC_TAG, "App returned to foreground after catalog sync; yielding remaining work.")
            return Result.success()
        }

        // 1b. Refresh Latest Launches & Best Deals if empty or older than 6 hours
        try {
            LatestLaunchesRepository.getInstance(appCtx).refreshIfStale(
                force = false,
                maxAgeMs = LatestLaunchesRepository.SIX_HOURS_MS
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(BG_SYNC_TAG, "Background latest launches sync error: ${t.message}")
        }

        if (AppUpdateManager.isAppInForeground()) {
            return Result.success()
        }

        try {
            BestDealsRepository.getInstance(appCtx).refreshIfStale(
                force = false,
                maxAgeMs = BestDealsRepository.SIX_HOURS_MS
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(BG_SYNC_TAG, "Background best deals sync error: ${t.message}")
        }

        if (AppUpdateManager.isAppInForeground()) {
            return Result.success()
        }

        // 2. Prefetch photos & specs for recently searched models (only if missing or stale)
        try {
            val recentModels = AppDatabase.getDatabase(appCtx)
                .searchDao()
                .getRecentSearchesSnapshot(limit = MAX_RECENT_MODELS_PREFETCH)
                .map { it.query.trim() }
                .filter { it.length >= 2 }
                .distinctBy { it.lowercase() }

            if (recentModels.isNotEmpty()) {
                val cardRepo = GsmArenaModelCardRepository.getInstance(appCtx)
                val specRepo = GsmArenaRepository.getInstance(appCtx)
                for (modelQuery in recentModels) {
                    if (AppUpdateManager.isAppInForeground()) {
                        Log.d(BG_SYNC_TAG, "App returned to foreground during recent-model prefetch; yielding.")
                        return Result.success()
                    }
                    try {
                        cardRepo.prefetchIfMissingOrStale(modelQuery)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Log.w(BG_SYNC_TAG, "Recent model card prefetch failed for '$modelQuery': ${t.message}")
                    }
                    if (AppUpdateManager.isAppInForeground()) return Result.success()
                    try {
                        specRepo.getOrFetchDeviceSpec(query = modelQuery, forceRefresh = false)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Log.w(BG_SYNC_TAG, "Recent model spec prefetch failed for '$modelQuery': ${t.message}")
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(BG_SYNC_TAG, "Background recent-model prefetch error: ${t.message}")
        }

        if (AppUpdateManager.isAppInForeground()) {
            return Result.success()
        }

        // 3. Check & download any app update in the background when auto-update is enabled
        try {
            val themePreferences = ThemePreferences(appCtx)
            val autoBackgroundEnabled = try {
                themePreferences.autoBackgroundUpdate.first()
            } catch (_: Throwable) {
                true
            }
            if (autoBackgroundEnabled) {
                val outcome = AppUpdateManager.runBackgroundWorkerSync(
                    context = appCtx,
                    themePreferences = themePreferences
                )
                if (outcome == BackgroundUpdateOutcome.RETRYABLE_NETWORK_ERROR && runAttemptCount < 3) {
                    return Result.retry()
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(BG_SYNC_TAG, "Background app update sync error: ${t.message}")
        }

        return Result.success()
    }

    companion object {
        private const val MAX_RECENT_MODELS_PREFETCH = 8
    }
}
