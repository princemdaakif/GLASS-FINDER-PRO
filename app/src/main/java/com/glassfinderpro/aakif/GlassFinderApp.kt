package com.glassfinderpro.aakif

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.imageLoader
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

class GlassFinderApp : Application(), ImageLoaderFactory {

    private val startedActivities = AtomicInteger(0)
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        installCrashLogger(applicationContext)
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

        // Defer all non-first-frame WorkManager scheduling off the main thread for instant cold start.
        val appCtx = applicationContext
        appScope.launch {
            runCatching { AppUpdateManager.initializeUpdaterInBackground(appCtx) }
            runCatching { LatestLaunchesScheduler.scheduleDailyRefresh(appCtx) }
            runCatching { LatestLaunchesScheduler.enqueueInitialRefreshIfEmpty(appCtx) }
            runCatching { BestDealsScheduler.scheduleDailyRefresh(appCtx) }
            runCatching { BestDealsScheduler.enqueueInitialRefreshIfEmpty(appCtx) }
            runCatching { BackgroundSyncScheduler.enqueuePeriodicCacheRefresh(appCtx) }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .allowHardware(true)
            .allowRgb565(false)
            .crossfade(false)
            .respectCacheHeaders(false)
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "img_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .okHttpClient {
                NetworkHelper.sharedImageClient(this)
            }
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN || level >= TRIM_MEMORY_RUNNING_LOW) {
            runCatching { imageLoader.memoryCache?.clear() }
        }
        if (level >= TRIM_MEMORY_BACKGROUND || level >= TRIM_MEMORY_RUNNING_LOW) {
            runCatching { OfflineModelManager.releaseIdleSessions() }
            runCatching { OnDeviceAiModelManager.releaseIdleSessions() }
            runCatching {
                AiModeWebViewPool.releaseOnTrimMemory(
                    aggressive = level >= TRIM_MEMORY_BACKGROUND
                )
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { imageLoader.memoryCache?.clear() }
        runCatching { OfflineModelManager.releaseIdleSessions() }
        runCatching { OnDeviceAiModelManager.releaseIdleSessions() }
        runCatching { AiModeWebViewPool.releaseOnTrimMemory(aggressive = true) }
    }

    companion object {
        private const val LAST_CRASH_FILE_NAME = "last_crash.txt"
        private const val MAX_CRASH_LOG_CHARS = 16_000

        private fun installCrashLogger(appContext: Context) {
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                    val sw = StringWriter()
                    PrintWriter(sw).use { pw ->
                        pw.println("Glass Finder v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        pw.println("Time: $timestamp")
                        pw.println("Thread: ${thread.name}")
                        pw.println("Android SDK: ${android.os.Build.VERSION.SDK_INT} • ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                        pw.println()
                        throwable.printStackTrace(pw)
                    }
                    val content = sw.toString().take(MAX_CRASH_LOG_CHARS)
                    File(appContext.filesDir, LAST_CRASH_FILE_NAME).writeText(content)
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
        }

        fun readLastCrashLog(context: Context): String? {
            return runCatching {
                val file = File(context.applicationContext.filesDir, LAST_CRASH_FILE_NAME)
                if (!file.exists()) return@runCatching null
                file.readText().trim().takeIf { it.isNotEmpty() }
            }.getOrNull()
        }

        fun clearLastCrashLog(context: Context) {
            runCatching {
                val file = File(context.applicationContext.filesDir, LAST_CRASH_FILE_NAME)
                if (file.exists()) file.delete()
            }
        }
    }
}
