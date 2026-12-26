package com.adaptivenews.app.telemetry

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

enum class ComponentInitMode { EAGER, DEFERRED, ON_DEMAND }

data class ComponentInitInfo(
    val name: String,
    val mode: ComponentInitMode,
    val durationMs: Double
)

data class ImageLoadInfo(
    val articleId: Long,
    val requestedWidth: Int,
    val format: String = "webp",
    val bytes: Long = 0L,
    val baselineBytes: Long = 0L,
    val decodedWidth: Int = 0,
    val decodedHeight: Int = 0,
    val dataSource: String = "NETWORK",
    val fromPrefetch: Boolean = false,
    val bitmapConfig: String = "ARGB_8888",
) {
    val bytesPerPixel: Long
        get() = if (bitmapConfig == "RGB_565") 2L else 4L

    val estimatedBitmapKiB: Long
        get() = if (decodedWidth > 0 && decodedHeight > 0) {
            (decodedWidth.toLong() * decodedHeight * bytesPerPixel) / 1024L
        } else 0L

    val savingsPctVs1080: Int
        get() = if (baselineBytes > 0 && bytes > 0 && baselineBytes > bytes) {
            (((baselineBytes - bytes) * 100L) / baselineBytes).toInt()
        } else 0
}

data class WorkManagerStatus(
    val state: String = "CHƯA LÊN LỊCH",
    val uniqueWorkCount: Int = 0,
    val intervalMinutes: Long = 0L,
    val lastSyncedBatchCount: Int = 0,
    val constraintsLabel: String = "Mạng bất kỳ",
)

data class DatasetMeta(
    val recordCount: Int,
    val format: String,
    val avgBytes360: Long,
    val avgBytes720: Long,
    val avgBytes1080: Long
)

data class RoomIndexBenchResult(
    val indexedPlan: String,
    val unindexedPlan: String,
    val indexedMedianMs: Double,
    val unindexedMedianMs: Double,
    val rowCount: Int
)

data class EtagProbeResult(
    val firstStatus: Int,
    val firstSource: String,
    val firstBytes: Long,
    val secondStatus: Int,
    val secondSource: String,
    val secondBytes: Long
)

data class DedupProbeResult(
    val consumerCount: Int,
    val networkCallsBefore: Int,
    val networkCallsAfter: Int,
    val coalescedCount: Int,
    val elapsedMs: Long
) {
    val actualNetworkCalls: Int get() = (networkCallsAfter - networkCallsBefore).coerceAtLeast(0)
}

data class ConcurrencyProbeResult(
    val totalLaunched: Int,
    val configuredLimit: Int,
    val observedPeakActive: Int,
    val observedMaxQueued: Int,
    val elapsedMs: Long
)

data class ComputeProbeResult(
    val itemCount: Int,
    val computeTimeMs: Double,
    val workerThreadName: String,
    val mainThreadBlockedMs: Double,
    val matchedCount: Int,
)

data class OptimizationLiveStats(
    // P1: Graphics Pipeline (WebP + Subsampling + Hardware / RGB_565)
    val lastDecodedWidth: Int = 0,
    val lastDecodedHeight: Int = 0,
    val lastRequestedImageWidth: Int = 0,
    val lastDecodedBitmapKiB: Long = 0L,
    val lastBitmapConfig: String = "ARGB_8888",
    val webpSamplesCount: Long = 0L,
    val webpTotalFetchedBytes: Long = 0L,
    val webpBaselineBytesSaved: Long = 0L,
    val datasetMeta: DatasetMeta? = null,
    // P2: UI & FrameMetrics (FPS, Frame p95, Jank %, Compositions)
    val listItemBinds: Long = 0L,
    val itemCompositions: Long = 0L,
    val feedScreenRecompositions: Long = 0L,
    val frameFps: Double = 0.0,
    val frameP95Ms: Double = 0.0,
    val frameJankPct: Double = 0.0,
    val totalMeasuredFrames: Long = 0L,
    // P3: Tiered Memory & Proactive Eviction (Paging + LRU + onTrimMemory + Heap)
    val loadedItemsCount: Int = 0,
    val pagesFetched: Long = 0L,
    val memoryCacheHits: Long = 0L,
    val memoryCacheMisses: Long = 0L,
    val memoryCacheUsedBytes: Long = 0L,
    val memoryCacheMaxBytes: Long = 0L,
    val javaHeapUsedMiB: Double = 0.0,
    val javaHeapMaxMiB: Double = 0.0,
    val nativeHeapMiB: Double = 0.0,
    val memoryTrimEvictions: Long = 0L,
    val memoryBytesReclaimed: Long = 0L,
    // P4: SQLite WAL + Composite B-Tree Index + Offline
    val sqliteJournalMode: String = "WAL",
    val roomQueryPlan: String = "Chưa đo",
    val roomLastQueryMs: Double = 0.0,
    val roomIndexBench: RoomIndexBenchResult? = null,
    // P5: 3-Tier Network (Coalescing + Disk Cache + ETag 304)
    val httpCacheHits: Long = 0L,
    val http304Count: Long = 0L,
    val httpNetworkCount: Long = 0L,
    val networkBodyBytes: Long = 0L,
    val httpSavedBytes: Long = 0L,
    val etagProbe: EtagProbeResult? = null,
    val dedupTotalCalls: Long = 0L,
    val dedupCoalescedCount: Long = 0L,
    val dedupProbe: DedupProbeResult? = null,
    // P6: Priority Concurrency Gate + Cancellation-Aware Prefetch
    val prefetchCompleted: Long = 0L,
    val prefetchUsed: Long = 0L,
    val prefetchCancelled: Long = 0L,
    val prefetchTotalBytes: Long = 0L,
    val prefetchUsedBytes: Long = 0L,
    val activeRequests: Int = 0,
    val peakActiveRequests: Int = 0,
    val queuedRequests: Int = 0,
    val maxQueuedRequests: Int = 0,
    val preemptedPrefetches: Long = 0L,
    val concurrencyProbe: ConcurrencyProbeResult? = null,
    // P7: Startup Lazy Init + CPU Compute Offload + Reactive Backpressure
    val startupInitMs: Double = 0.0,
    val lazyInitEnabled: Boolean = false,
    val componentInits: Map<String, ComponentInitInfo> = emptyMap(),
    val searchKeystrokes: Long = 0L,
    val searchRequestsSent: Long = 0L,
    val searchQueriesFiltered: Long = 0L,
    val cancelledRequests: Long = 0L,
    val ioDispatcherCalls: Long = 0L,
    val cpuDefaultCalls: Long = 0L,
    val computeProbe: ComputeProbeResult? = null,
    // P8: Power-Aware WorkManager Batching
    val workManagerStatus: WorkManagerStatus = WorkManagerStatus(),
    // Per-article image telemetry for badge rendering
    val imageMetaByArticle: Map<Long, ImageLoadInfo> = emptyMap(),
    val lastImageHeaderBytes: Long = 0L,
    val lastImageBaselineBytes: Long = 0L
) {
    val memoryCacheHitPct: Int?
        get() {
            val total = memoryCacheHits + memoryCacheMisses
            return if (total > 0) ((memoryCacheHits * 100L) / total).toInt() else null
        }

    val httpCacheHitPct: Int?
        get() {
            val total = httpCacheHits + http304Count + httpNetworkCount
            return if (total > 0) (((httpCacheHits + http304Count) * 100L) / total).toInt() else null
        }

    val prefetchWasteBytes: Long
        get() = (prefetchTotalBytes - prefetchUsedBytes).coerceAtLeast(0L)

    val prefetchUsePct: Int?
        get() = if (prefetchCompleted > 0) ((prefetchUsed * 100L) / prefetchCompleted).toInt() else null

    val avgWebpBytes: Long
        get() = if (webpSamplesCount > 0) webpTotalFetchedBytes / webpSamplesCount else 0L
}

/** Lightweight live metrics aggregator for HUD & Lab screen. Disabled automatically on benchmark runs. */
class OptimizationMetricsStore(initialEnabled: Boolean = true) {
    @Volatile
    var enabled: Boolean = initialEnabled

    private val mutableStats = MutableStateFlow(OptimizationLiveStats())
    val stats: StateFlow<OptimizationLiveStats> = mutableStats.asStateFlow()

    private val wireMeta = ConcurrentHashMap<Long, WireImageHeader>()

    data class WireImageHeader(
        val width: Int,
        val format: String,
        val bytes: Long,
        val baselineBytes: Long,
        val fromPrefetch: Boolean
    )

    fun resetRuntimeCounters() {
        wireMeta.clear()
        mutableStats.update { current ->
            OptimizationLiveStats(
                startupInitMs = current.startupInitMs,
                lazyInitEnabled = current.lazyInitEnabled,
                componentInits = current.componentInits,
                workManagerStatus = current.workManagerStatus,
                datasetMeta = current.datasetMeta,
                sqliteJournalMode = current.sqliteJournalMode,
                roomQueryPlan = current.roomQueryPlan,
                roomLastQueryMs = current.roomLastQueryMs,
            )
        }
    }

    fun recordStartupInit(lazyEnabled: Boolean, startupMs: Double) {
        mutableStats.update { it.copy(lazyInitEnabled = lazyEnabled, startupInitMs = startupMs) }
    }

    fun recordComponentInit(name: String, mode: ComponentInitMode, durationMs: Double) {
        mutableStats.update { current ->
            current.copy(componentInits = current.componentInits + (name to ComponentInitInfo(name, mode, durationMs)))
        }
    }

    fun onItemComposed() {
        if (!enabled) return
        mutableStats.update { it.copy(itemCompositions = it.itemCompositions + 1, listItemBinds = it.listItemBinds + 1) }
    }

    fun onFeedScreenComposed() {
        if (!enabled) return
        mutableStats.update { it.copy(feedScreenRecompositions = it.feedScreenRecompositions + 1) }
    }

    fun onFrameMetrics(fps: Double, p95Ms: Double, jankPct: Double, totalFrames: Long) {
        if (!enabled) return
        mutableStats.update {
            it.copy(
                frameFps = fps,
                frameP95Ms = p95Ms,
                frameJankPct = jankPct,
                totalMeasuredFrames = totalFrames,
            )
        }
    }

    fun onHeapSample(javaUsedMiB: Double, javaMaxMiB: Double, nativeMiB: Double) {
        if (!enabled) return
        mutableStats.update {
            it.copy(
                javaHeapUsedMiB = javaUsedMiB,
                javaHeapMaxMiB = javaMaxMiB,
                nativeHeapMiB = nativeMiB,
            )
        }
    }

    fun onMemoryTrimEviction(bytesReclaimed: Long) {
        if (!enabled) return
        mutableStats.update {
            it.copy(
                memoryTrimEvictions = it.memoryTrimEvictions + 1,
                memoryBytesReclaimed = it.memoryBytesReclaimed + bytesReclaimed.coerceAtLeast(0L),
            )
        }
    }

    fun onImageHeader(
        articleId: Long,
        width: Int,
        format: String,
        bytes: Long,
        baselineBytes: Long,
        cacheSource: String,
        prefetch: Boolean
    ) {
        val prev = wireMeta[articleId]
        wireMeta[articleId] = WireImageHeader(
            width = width,
            format = format,
            bytes = bytes,
            baselineBytes = baselineBytes,
            fromPrefetch = prefetch || (prev?.fromPrefetch == true && cacheSource != "network"),
        )
        if (!enabled) return
        mutableStats.update { current ->
            val savedByResolution = if (baselineBytes > bytes && bytes > 0) baselineBytes - bytes else 0L
            val savedByCache = if ((cacheSource == "cache" || cacheSource == "conditional_cache") && bytes > 0) bytes else 0L
            val existing = current.imageMetaByArticle[articleId]
            val merged = (existing ?: ImageLoadInfo(articleId, width)).copy(
                requestedWidth = width,
                format = format,
                bytes = bytes,
                baselineBytes = baselineBytes,
                fromPrefetch = prefetch || (existing?.fromPrefetch == true && cacheSource != "network"),
            )
            current.copy(
                httpSavedBytes = current.httpSavedBytes + savedByCache,
                webpSamplesCount = if (!prefetch) current.webpSamplesCount + 1 else current.webpSamplesCount,
                webpTotalFetchedBytes = if (!prefetch && bytes > 0) current.webpTotalFetchedBytes + bytes else current.webpTotalFetchedBytes,
                webpBaselineBytesSaved = if (!prefetch) current.webpBaselineBytesSaved + savedByResolution else current.webpBaselineBytesSaved,
                lastImageHeaderBytes = bytes,
                lastImageBaselineBytes = baselineBytes,
                imageMetaByArticle = boundedPut(current.imageMetaByArticle, articleId, merged),
            )
        }
    }

    fun onImageRendered(
        articleId: Long,
        requestedWidth: Int,
        decodedWidth: Int,
        decodedHeight: Int,
        dataSource: String,
        cacheUsedBytes: Long,
        cacheMaxBytes: Long,
        bitmapConfig: String = "ARGB_8888",
    ) {
        if (!enabled) return
        val wire = wireMeta[articleId]
        val isMemHit = dataSource == "MEMORY_CACHE"
        val bpp = if (bitmapConfig == "RGB_565") 2L else 4L
        val bitmapKiB = if (decodedWidth > 0 && decodedHeight > 0) {
            (decodedWidth.toLong() * decodedHeight * bpp) / 1024L
        } else 0L
        mutableStats.update { current ->
            val existing = current.imageMetaByArticle[articleId]
            val info = ImageLoadInfo(
                articleId = articleId,
                requestedWidth = wire?.width ?: requestedWidth,
                format = wire?.format ?: "webp",
                bytes = wire?.bytes ?: existing?.bytes ?: 0L,
                baselineBytes = wire?.baselineBytes ?: existing?.baselineBytes ?: 0L,
                decodedWidth = decodedWidth,
                decodedHeight = decodedHeight,
                dataSource = dataSource,
                fromPrefetch = wire?.fromPrefetch ?: existing?.fromPrefetch ?: false,
                bitmapConfig = bitmapConfig,
            )
            current.copy(
                lastDecodedWidth = decodedWidth,
                lastDecodedHeight = decodedHeight,
                lastRequestedImageWidth = requestedWidth,
                lastDecodedBitmapKiB = bitmapKiB,
                lastBitmapConfig = bitmapConfig,
                memoryCacheHits = current.memoryCacheHits + if (isMemHit) 1 else 0,
                memoryCacheMisses = current.memoryCacheMisses + if (isMemHit) 0 else 1,
                memoryCacheUsedBytes = cacheUsedBytes,
                memoryCacheMaxBytes = cacheMaxBytes,
                imageMetaByArticle = boundedPut(current.imageMetaByArticle, articleId, info),
            )
        }
    }

    fun onMemoryCacheStats(usedBytes: Long, maxBytes: Long) {
        if (!enabled) return
        mutableStats.update { it.copy(memoryCacheUsedBytes = usedBytes, memoryCacheMaxBytes = maxBytes) }
    }

    fun onLoadedItems(count: Int, incrementPage: Boolean = false) {
        if (!enabled) return
        mutableStats.update {
            it.copy(
                loadedItemsCount = count,
                pagesFetched = if (incrementPage) it.pagesFetched + 1 else it.pagesFetched,
            )
        }
    }

    fun onPageFetched() {
        if (!enabled) return
        mutableStats.update { it.copy(pagesFetched = it.pagesFetched + 1) }
    }

    fun onRoomQuery(plan: String?, durationMs: Double, journalMode: String? = null) {
        if (!enabled) return
        mutableStats.update {
            it.copy(
                roomQueryPlan = plan ?: it.roomQueryPlan,
                roomLastQueryMs = durationMs,
                sqliteJournalMode = journalMode ?: it.sqliteJournalMode,
            )
        }
    }

    fun onRoomIndexBench(result: RoomIndexBenchResult) {
        mutableStats.update { it.copy(roomIndexBench = result, roomQueryPlan = result.indexedPlan) }
    }

    fun onSearchKeystroke() {
        if (!enabled) return
        mutableStats.update { it.copy(searchKeystrokes = it.searchKeystrokes + 1) }
    }

    fun onSearchRequestDispatched() {
        if (!enabled) return
        mutableStats.update { current ->
            val sent = current.searchRequestsSent + 1
            val filtered = (current.searchKeystrokes - sent).coerceAtLeast(0L)
            current.copy(searchRequestsSent = sent, searchQueriesFiltered = filtered)
        }
    }

    fun resetSearchStats() {
        if (!enabled) return
        mutableStats.update { it.copy(searchKeystrokes = 0, searchRequestsSent = 0, searchQueriesFiltered = 0) }
    }

    fun onHttpRequestEnd(cacheSource: String, bytesBody: Long, cancelled: Boolean) {
        if (!enabled) return
        mutableStats.update { current ->
            current.copy(
                httpCacheHits = current.httpCacheHits + if (cacheSource == "cache") 1 else 0,
                http304Count = current.http304Count + if (cacheSource == "conditional_cache") 1 else 0,
                httpNetworkCount = current.httpNetworkCount + if (cacheSource == "network") 1 else 0,
                networkBodyBytes = current.networkBodyBytes + bytesBody.coerceAtLeast(0L),
                cancelledRequests = current.cancelledRequests + if (cancelled) 1 else 0,
            )
        }
    }

    fun onEtagProbe(result: EtagProbeResult) {
        mutableStats.update { it.copy(etagProbe = result) }
    }

    fun onDedupCall(coalesced: Boolean) {
        if (!enabled) return
        mutableStats.update {
            it.copy(
                dedupTotalCalls = it.dedupTotalCalls + 1,
                dedupCoalescedCount = it.dedupCoalescedCount + if (coalesced) 1 else 0,
            )
        }
    }

    fun onDedupProbe(result: DedupProbeResult) {
        mutableStats.update { it.copy(dedupProbe = result) }
    }

    fun onPrefetchFinished(success: Boolean, bytes: Long) {
        if (!enabled || !success) return
        mutableStats.update {
            it.copy(
                prefetchCompleted = it.prefetchCompleted + 1,
                prefetchTotalBytes = it.prefetchTotalBytes + bytes.coerceAtLeast(0L),
            )
        }
    }

    fun onPrefetchUsed(bytes: Long) {
        if (!enabled) return
        mutableStats.update {
            it.copy(
                prefetchUsed = it.prefetchUsed + 1,
                prefetchUsedBytes = it.prefetchUsedBytes + bytes.coerceAtLeast(0L),
            )
        }
    }

    fun onPrefetchCancelled(count: Int = 1) {
        if (!enabled || count <= 0) return
        mutableStats.update { it.copy(prefetchCancelled = it.prefetchCancelled + count) }
    }

    fun onGateState(active: Int, queued: Int, preemptedDelta: Int = 0) {
        if (!enabled) return
        mutableStats.update {
            it.copy(
                activeRequests = active,
                peakActiveRequests = maxOf(it.peakActiveRequests, active),
                queuedRequests = queued,
                maxQueuedRequests = maxOf(it.maxQueuedRequests, queued),
                preemptedPrefetches = it.preemptedPrefetches + preemptedDelta,
            )
        }
    }

    fun onConcurrencyProbe(result: ConcurrencyProbeResult) {
        mutableStats.update { it.copy(concurrencyProbe = result) }
    }

    fun onIoCall() {
        if (!enabled) return
        mutableStats.update { it.copy(ioDispatcherCalls = it.ioDispatcherCalls + 1) }
    }

    fun onCpuDefaultCall() {
        if (!enabled) return
        mutableStats.update { it.copy(cpuDefaultCalls = it.cpuDefaultCalls + 1) }
    }

    fun onComputeProbe(result: ComputeProbeResult) {
        mutableStats.update { it.copy(computeProbe = result) }
    }

    fun onWorkManagerUpdate(status: WorkManagerStatus) {
        mutableStats.update { it.copy(workManagerStatus = status) }
    }

    fun onDatasetMeta(meta: DatasetMeta) {
        mutableStats.update { it.copy(datasetMeta = meta) }
    }

    private fun <K, V> boundedPut(map: Map<K, V>, key: K, value: V, limit: Int = 120): Map<K, V> {
        if (map.size < limit || map.containsKey(key)) return map + (key to value)
        val trimmed = LinkedHashMap<K, V>(limit)
        var skip = map.size - limit + 1
        for ((k, v) in map) {
            if (skip > 0) { skip--; continue }
            trimmed[k] = v
        }
        trimmed[key] = value
        return trimmed
    }
}
