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

private const val LATEST_LAUNCHES_WORKER_TAG = "LatestLaunchesWorker"

/**
 * Schedules a once-per-day WorkManager background refresh for "Latest launches" (top 10 newest
 * launched phones from Beebom), plus a one-time initial fetch if no list is saved yet.
 */
object LatestLaunchesScheduler {
    const val UNIQUE_DAILY_WORK_NAME = "glass_finder_latest_launches_daily"
    const val UNIQUE_INITIAL_WORK_NAME = "glass_finder_latest_launches_initial"
    const val REFRESH_INTERVAL_HOURS = 24L

    fun scheduleDailyRefresh(context: Context) {
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<LatestLaunchesWorker>(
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
            Log.d(LATEST_LAUNCHES_WORKER_TAG, "Scheduled daily Latest Launches WorkManager job (24h)")
        } catch (t: Throwable) {
            Log.w(LATEST_LAUNCHES_WORKER_TAG, "Failed to schedule daily latest launches sync: ${t.message}")
        }
    }

    fun enqueueInitialRefreshIfEmpty(context: Context) {
        val appCtx = context.applicationContext
        if (LatestLaunchesRepository.getInstance(appCtx).hasSavedLaunches()) return
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<LatestLaunchesWorker>()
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
            Log.w(LATEST_LAUNCHES_WORKER_TAG, "Failed to enqueue initial latest launches fetch: ${t.message}")
        }
    }
}

class LatestLaunchesWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val repo = LatestLaunchesRepository.getInstance(applicationContext)
        return when (repo.refreshIfStale(force = false, maxAgeMs = LatestLaunchesRepository.ONE_DAY_MS)) {
            is LatestLaunchesFetchResult.Success,
            is LatestLaunchesFetchResult.Blocked,
            is LatestLaunchesFetchResult.MissingDates,
            is LatestLaunchesFetchResult.StructureChanged -> Result.success()
            is LatestLaunchesFetchResult.Failed -> {
                if (runAttemptCount < 3) Result.retry() else Result.success()
            }
        }
    }
}
