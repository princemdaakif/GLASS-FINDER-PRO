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
import java.util.concurrent.TimeUnit

private const val BEST_DEALS_WORKER_TAG = "BestDealsWorker"

/**
 * Schedules a once-per-day WorkManager background refresh for "Best deals"
 * (`https://gadgets.beebom.com/mobile-deals`), plus an initial one-time fetch if empty.
 */
object BestDealsScheduler {
    const val UNIQUE_DAILY_WORK_NAME = "glass_finder_best_deals_daily"
    const val UNIQUE_INITIAL_WORK_NAME = "glass_finder_best_deals_initial"
    const val REFRESH_INTERVAL_HOURS = 24L

    fun scheduleDailyRefresh(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<BestDealsWorker>(
                REFRESH_INTERVAL_HOURS,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    15L,
                    TimeUnit.MINUTES
                )
                .addTag(UNIQUE_DAILY_WORK_NAME)
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    UNIQUE_DAILY_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            Log.d(BEST_DEALS_WORKER_TAG, "Scheduled daily Best Deals WorkManager job (24h)")
        } catch (t: Throwable) {
            Log.w(BEST_DEALS_WORKER_TAG, "Failed to schedule daily best deals sync: ${t.message}")
        }
    }

    fun enqueueInitialRefreshIfEmpty(context: Context) {
        val appCtx = context.applicationContext
        if (BestDealsRepository.getInstance(appCtx).hasSavedDeals()) return
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<BestDealsWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    5L,
                    TimeUnit.MINUTES
                )
                .addTag(UNIQUE_INITIAL_WORK_NAME)
                .build()

            WorkManager.getInstance(appCtx)
                .enqueueUniqueWork(
                    UNIQUE_INITIAL_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    request
                )
        } catch (t: Throwable) {
            Log.w(BEST_DEALS_WORKER_TAG, "Failed to enqueue initial best deals fetch: ${t.message}")
        }
    }
}

class BestDealsWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val repo = BestDealsRepository.getInstance(applicationContext)
        return when (repo.refreshIfStale(force = false, maxAgeMs = BestDealsRepository.ONE_DAY_MS)) {
            is BestDealsFetchResult.Success,
            is BestDealsFetchResult.Blocked,
            is BestDealsFetchResult.StructureChanged -> Result.success()
            is BestDealsFetchResult.Failed -> {
                if (runAttemptCount < 3) Result.retry() else Result.success()
            }
        }
    }
}
