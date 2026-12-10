package com.looper.music

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import com.looper.music.core.theme.ArtworkColorExtractor
import java.lang.ref.WeakReference

/**
 * Android memory policy for decoded images, the biggest share of the app's memory.
 *
 * - Caps Coil's memory cache at [IMAGE_CACHE_BYTES] (64 MB) instead of letting it grow
 *   unboundedly on high-RAM devices.
 * - Folded [_PressureObserver] via [ComponentCallbacks2]: when Android reports memory
 *   pressure ([onTrimMemory] / [onLowMemory]), drops cached images and extracted artwork
 *   palettes instead of letting the system kill the app.
 */
object MemoryManager : ComponentCallbacks2 {
    const val IMAGE_CACHE_BYTES: Long = 64L shl 20
    const val IMAGE_CACHE_COUNT: Int = 400

    @Volatile
    private var installed = false

    @Volatile
    private var appRef: WeakReference<Application>? = null

    fun install(application: Application) {
        if (installed) return
        installed = true
        appRef = WeakReference(application)
        application.registerComponentCallbacks(this)

        SingletonImageLoader.setSafe { context ->
            buildImageLoader(context)
        }
    }

    fun buildImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context.applicationContext)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(IMAGE_CACHE_BYTES)
                    .build()
            }
            .build()

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        if (
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            clearCaches()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        clearCaches()
    }

    private fun clearCaches() {
        val app = appRef?.get() ?: return
        runCatching {
            SingletonImageLoader.get(app).memoryCache?.clear()
        }
        runCatching {
            ArtworkColorExtractor.clearCache()
        }
    }
}
