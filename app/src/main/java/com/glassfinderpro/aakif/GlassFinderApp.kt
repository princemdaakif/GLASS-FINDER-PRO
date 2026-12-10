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
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(50L * 1024L * 1024L)
                    .build()
            }
            .okHttpClient {
                NetworkHelper.sharedImageClient(this)
            }
            .crossfade(150)
            .respectCacheHeaders(false)
            .build()
    }
}
