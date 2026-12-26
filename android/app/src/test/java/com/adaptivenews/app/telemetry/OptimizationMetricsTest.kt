package com.adaptivenews.app.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OptimizationMetricsTest {
    @Test
    fun disabledStoreIgnoresRuntimeInstrumentationForZeroBenchmarkOverhead() {
        val store = OptimizationMetricsStore(initialEnabled = false)
        store.onItemComposed()
        store.onFeedScreenComposed()
        store.onSearchKeystroke()
        store.onSearchRequestDispatched()
        store.onHttpRequestEnd("network", 1024L, cancelled = false)
        store.onDedupCall(coalesced = true)
        store.onGateState(active = 4, queued = 2, preemptedDelta = 1)
        val s = store.stats.value
        assertEquals(0L, s.itemCompositions)
        assertEquals(0L, s.searchKeystrokes)
        assertEquals(0L, s.httpNetworkCount)
        assertEquals(0L, s.dedupCoalescedCount)
        assertEquals(0, s.peakActiveRequests)
        assertNull(s.httpCacheHitPct)
    }

    @Test
    fun enabledStoreAggregatesImageHeadersCacheAndSearchSavings() {
        val store = OptimizationMetricsStore(initialEnabled = true)
        store.onImageHeader(
            articleId = 1L, width = 360, format = "webp",
            bytes = 20_000L, baselineBytes = 120_000L, cacheSource = "network", prefetch = false,
        )
        store.onImageRendered(
            articleId = 1L, requestedWidth = 360, decodedWidth = 240, decodedHeight = 160,
            dataSource = "MEMORY_CACHE", cacheUsedBytes = 4_000_000L, cacheMaxBytes = 16_000_000L,
        )
        store.onSearchKeystroke()
        store.onSearchKeystroke()
        store.onSearchKeystroke()
        store.onSearchRequestDispatched()
        store.onHttpRequestEnd("network", 20_000L, cancelled = false)
        store.onHttpRequestEnd("conditional_cache", 0L, cancelled = false)

        val s = store.stats.value
        assertEquals(100_000L, s.webpBaselineBytesSaved)
        assertEquals(100, s.memoryCacheHitPct)
        assertEquals(50, s.httpCacheHitPct)
        assertEquals(2L, s.searchQueriesFiltered)
        val info = requireNotNull(s.imageMetaByArticle[1L])
        assertEquals(83, info.savingsPctVs1080)
        assertEquals(240, info.decodedWidth)
    }

    @Test
    fun rgb565HalvesEstimatedBitmapRamAndTracksMemoryTrimAndFrames() {
        val store = OptimizationMetricsStore(initialEnabled = true)
        store.onImageRendered(
            articleId = 2L, requestedWidth = 360, decodedWidth = 320, decodedHeight = 200,
            dataSource = "NETWORK", cacheUsedBytes = 2_000_000L, cacheMaxBytes = 16_000_000L,
            bitmapConfig = "RGB_565",
        )
        // 320 * 200 * 2 bytes / 1024 = 125 KiB (half of ARGB_8888's 250 KiB)
        assertEquals(125L, store.stats.value.lastDecodedBitmapKiB)
        assertEquals("RGB_565", store.stats.value.lastBitmapConfig)

        store.onMemoryTrimEviction(1_500_000L)
        store.onFrameMetrics(fps = 58.5, p95Ms = 14.2, jankPct = 2.5, totalFrames = 40L)
        val s = store.stats.value
        assertEquals(1L, s.memoryTrimEvictions)
        assertEquals(1_500_000L, s.memoryBytesReclaimed)
        assertEquals(58.5, s.frameFps, 0.01)
        assertEquals(40L, s.totalMeasuredFrames)
    }
}
