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
}
