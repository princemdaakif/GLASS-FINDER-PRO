package com.glassfinderpro.aakif

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class GlassFinderApp : Application(), ImageLoaderFactory {

    private val startedActivities = AtomicInteger(0)

    override fun onCreate() {
        super.onCreate()
        NetworkMonitor.start(applicationContext)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

            override fun onActivityStarted(activity: Activity) {
                val count = startedActivities.incrementAndGet()
                if (count > 0) {
                    AppUpdateManager.setAppInForeground(true)
                }
            }

            override fun onActivityResumed(activity: Activity) = Unit

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) {
                val count = startedActivities.decrementAndGet().coerceAtLeast(0)
                if (count == 0) {
                    startedActivities.set(0)
                }
                if (count == 0 && !activity.isChangingConfigurations) {
                    AppUpdateManager.setAppInForeground(false)
                    AppUpdateManager.onAppMovedToBackground(applicationContext)
                    BackgroundSyncScheduler.enqueueOnAppBackground(applicationContext)
                }
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        })

        // Schedule 6-hour periodic WorkManager self-update checks off the main thread.
        AppUpdateManager.initializeUpdaterInBackground(applicationContext)

        // Schedule once-per-day Latest Launches & Best Deals background refresh (and initial fetch if empty).
        LatestLaunchesScheduler.scheduleDailyRefresh(applicationContext)
        LatestLaunchesScheduler.enqueueInitialRefreshIfEmpty(applicationContext)
        BestDealsScheduler.scheduleDailyRefresh(applicationContext)
        BestDealsScheduler.enqueueInitialRefreshIfEmpty(applicationContext)
    }

    override fun newImageLoader(): ImageLoader {
        val builder = ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.30)
                    .build()
            }
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .allowHardware(true)
            .allowRgb565(false)
            .crossfade(false)
            .respectCacheHeaders(false)
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .okHttpClient {
                NetworkHelper.sharedImageClient(this)
            }

        return builder.build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND || level >= TRIM_MEMORY_RUNNING_LOW) {
            OfflineModelManager.releaseIdleSessions()
            OnDeviceAiModelManager.releaseIdleSessions()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        OfflineModelManager.releaseIdleSessions()
        OnDeviceAiModelManager.releaseIdleSessions()
    }
}
