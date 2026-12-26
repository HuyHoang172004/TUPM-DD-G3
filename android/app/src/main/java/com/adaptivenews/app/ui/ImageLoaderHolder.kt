package com.adaptivenews.app.ui

import android.content.ComponentCallbacks2
import android.content.Context
import android.os.SystemClock
import coil3.ImageLoader
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.adaptivenews.app.telemetry.ComponentInitMode
import com.adaptivenews.app.telemetry.OptimizationMetricsStore
import okhttp3.Call

/** One active loader. A cache-budget change replaces it only after the engine changes mode. */
object ImageLoaderHolder {
    private var loader: ImageLoader? = null
    private var budget: Long? = null
    private var calls: Call.Factory? = null

    @Synchronized
    fun get(
        context: Context,
        memoryCacheBytes: Long,
        imageCalls: Call.Factory,
        metrics: OptimizationMetricsStore? = null,
        lazyMode: Boolean = true,
    ): ImageLoader {
        if (loader == null || budget != memoryCacheBytes || calls !== imageCalls) {
            val start = SystemClock.elapsedRealtimeNanos()
            loader?.shutdown()
            val builder = ImageLoader.Builder(context.applicationContext)
            if (memoryCacheBytes > 0) {
                builder.memoryCache { MemoryCache.Builder().maxSizeBytes(memoryCacheBytes).build() }
            }
            builder.components { add(OkHttpNetworkFetcherFactory(callFactory = { imageCalls })) }
            loader = builder.build()
            budget = memoryCacheBytes
            calls = imageCalls
            val elapsedMs = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
            metrics?.recordComponentInit(
                "Coil ImageLoader",
                if (lazyMode) ComponentInitMode.ON_DEMAND else ComponentInitMode.EAGER,
                elapsedMs,
            )
            val cache = loader?.memoryCache
            if (cache != null) {
                metrics?.onMemoryCacheStats(cache.size, cache.maxSize)
            }
        }
        return requireNotNull(loader)
    }

    /**
     * M3 Proactive Memory Eviction: trims or clears the LRU image cache when Android signals
     * memory pressure (onTrimMemory) or when V3 enters ECO due to memory_critical.
     */
    @Synchronized
    fun trimMemory(level: Int, metrics: OptimizationMetricsStore? = null): Long {
        val cache = loader?.memoryCache ?: return 0L
        val before = cache.size
        @Suppress("DEPRECATION")
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> cache.clear()
            else -> cache.trimToSize(cache.size / 2L)
        }
        val after = cache.size
        val reclaimed = (before - after).coerceAtLeast(0L)
        metrics?.onMemoryTrimEviction(reclaimed)
        metrics?.onMemoryCacheStats(after, cache.maxSize)
        return reclaimed
    }

    @Synchronized
    fun cacheStats(): Pair<Long, Long> {
        val cache = loader?.memoryCache ?: return 0L to 0L
        return cache.size to cache.maxSize
    }

    @Synchronized
    fun clear() {
        loader?.memoryCache?.clear()
        loader?.diskCache?.clear()
    }

    @Synchronized
    fun reset() {
        clear()
        loader?.shutdown()
        loader = null
        budget = null
        calls = null
    }
}
