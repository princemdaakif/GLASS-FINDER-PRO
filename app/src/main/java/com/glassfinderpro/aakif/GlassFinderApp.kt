package com.glassfinderpro.aakif

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File

class GlassFinderApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        // Lightweight non-blocking setup only; heavy IO is deferred off main thread in MainActivity/ViewModels.
    }

    override fun newImageLoader(): ImageLoader {
        val builder = ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .crossfade(150)
            .respectCacheHeaders(false)

        try {
            val imageCacheDir = File(cacheDir, "image_cache")
            if (!imageCacheDir.exists()) imageCacheDir.mkdirs()
            builder.diskCache {
                DiskCache.Builder()
                    .directory(imageCacheDir)
                    .maxSizeBytes(50L * 1024L * 1024L)
                    .build()
            }
        } catch (_: Throwable) {
            // Safely continue without disk cache if storage is unavailable
        }

        try {
            builder.okHttpClient {
                NetworkHelper.sharedImageClient(this)
            }
        } catch (_: Throwable) {
            // Fallback to default Coil OkHttpClient if needed
        }

        return builder.build()
    }
}
