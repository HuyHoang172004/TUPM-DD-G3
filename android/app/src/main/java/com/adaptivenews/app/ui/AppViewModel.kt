package com.adaptivenews.app.ui

import android.content.ComponentCallbacks2
import android.os.Debug
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.adaptivenews.app.adaptive.PolicyController
import com.adaptivenews.app.core.contract.ArticleDetail
import com.adaptivenews.app.core.contract.ArticleSummary
import com.adaptivenews.app.core.contract.Mode
import com.adaptivenews.app.core.contract.NewsRepository
import com.adaptivenews.app.core.contract.Variant
import com.adaptivenews.app.data.NewsData
import com.adaptivenews.app.telemetry.OptimizationMetricsStore
import com.adaptivenews.app.telemetry.Telemetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

enum class AppScreen { FEED, SEARCH, DETAIL, SAVED, LAB }

class AppViewModel(
    val newsData: NewsData,
    val controller: PolicyController,
    val telemetry: Telemetry,
    val variant: Variant,
    val automatedRun: Boolean = false,
) : ViewModel() {
    val metrics: OptimizationMetricsStore = newsData.metrics
    private val repository: NewsRepository = newsData.repository
    private val mutableScreen = MutableStateFlow(AppScreen.FEED)
    val screen: StateFlow<AppScreen> = mutableScreen.asStateFlow()
    private val mutableItems = MutableStateFlow<List<ArticleSummary>>(emptyList())
    val items: StateFlow<List<ArticleSummary>> = mutableItems.asStateFlow()
    private val mutableQuery = MutableStateFlow("")
    val query: StateFlow<String> = mutableQuery.asStateFlow()
    private val mutableSelectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = mutableSelectedCategory.asStateFlow()
    private val mutableHudEnabled = MutableStateFlow(!automatedRun)
    val hudEnabled: StateFlow<Boolean> = mutableHudEnabled.asStateFlow()
    private val mutableSelectedHudMethod = MutableStateFlow("ALL")
    val selectedHudMethod: StateFlow<String> = mutableSelectedHudMethod.asStateFlow()
    private val mutableDemoSlow3g = MutableStateFlow(false)
    val demoSlow3g: StateFlow<Boolean> = mutableDemoSlow3g.asStateFlow()
    private val mutableProbeBusy = MutableStateFlow<String?>(null)
    val probeBusy: StateFlow<String?> = mutableProbeBusy.asStateFlow()
    private val mutableProbeMessage = MutableStateFlow<String?>(null)
    val probeMessage: StateFlow<String?> = mutableProbeMessage.asStateFlow()

    private val activeQueryFlow = MutableStateFlow("")
    private val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var presentedQuery = ""
    val pagedItems: Flow<PagingData<ArticleSummary>> =
        newsData.feed.paged(activeQueryFlow, refreshes)
            .onEach { presentedQuery = activeQueryFlow.value }
            .cachedIn(viewModelScope)
    private var prefetcher = newsData.prefetcher(viewModelScope)
    private var prefetchPaused = false
    private val mutableLoading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = mutableLoading.asStateFlow()
    private val mutableError = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = mutableError.asStateFlow()
    private val mutableDetail = MutableStateFlow<ArticleDetail?>(null)
    val detail: StateFlow<ArticleDetail?> = mutableDetail.asStateFlow()
    private val mutableSaved = MutableStateFlow<List<ArticleDetail>>(emptyList())
    val saved: StateFlow<List<ArticleDetail>> = mutableSaved.asStateFlow()
    private var nextCursor: String? = null
    private var hasFirstPage = false
    private var pageJob: Job? = null
    private var detailJob: Job? = null
    private var selectedArticleId: Long? = null
    private var activeQuery = ""
    private var searchStartedAt: Long? = null
    private var generation = 0

    init {
        metrics.enabled = !automatedRun
        viewModelScope.launch { repository.saved().collect { mutableSaved.value = it } }
        if (variant == Variant.V1) refresh("")
        if (!automatedRun) {
            sampleHeapStats()
            viewModelScope.launch { newsData.refreshDatasetMeta() }
            // K9 proactive eviction: automatically trim image cache when V3 enters ECO due to memory_critical
            viewModelScope.launch {
                controller.policy.collect { p ->
                    sampleHeapStats()
                    if (variant == Variant.V3 && p.mode == Mode.ECO && p.reason == "memory_critical") {
                        @Suppress("DEPRECATION")
                        ImageLoaderHolder.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL, metrics)
                        sampleHeapStats()
                    }
                }
            }
        } else {
            newsData.demoSlow3gEnabled = false
        }
    }

    fun toggleDemoSlow3g() {
        if (automatedRun) return
        val next = !mutableDemoSlow3g.value
        mutableDemoSlow3g.value = next
        newsData.demoSlow3gEnabled = next
    }

    fun sampleHeapStats() {
        if (automatedRun) return
        val rt = Runtime.getRuntime()
        val usedMiB = (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
        val maxMiB = rt.maxMemory() / (1024.0 * 1024.0)
        val nativeMiB = Debug.getNativeHeapAllocatedSize() / (1024.0 * 1024.0)
        metrics.onHeapSample(usedMiB, maxMiB, nativeMiB)
        val (usedCache, maxCache) = ImageLoaderHolder.cacheStats()
        if (maxCache > 0L) metrics.onMemoryCacheStats(usedCache, maxCache)
    }

    fun triggerMemoryTrimDemo() {
        if (variant == Variant.V1) {
            mutableProbeMessage.value = "K9 (V1 Baseline): Tắt thu hồi cache chủ động khi áp lực RAM — bộ nhớ ảnh không được giải phóng."
            sampleHeapStats()
            return
        }
        @Suppress("DEPRECATION")
        val reclaimed = ImageLoaderHolder.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW, metrics)
        sampleHeapStats()
        mutableProbeMessage.value = "K9 onTrimMemory: Đã thu hồi chủ động ${formatBytes(reclaimed)} từ RAM Cache ảnh để bảo vệ tiến trình khỏi LMK."
    }

    fun toggleHud() {
        if (automatedRun) return
        val next = !mutableHudEnabled.value
        mutableHudEnabled.value = next
        metrics.enabled = next
    }

    fun selectCategory(category: String?) {
        mutableSelectedCategory.value = category
    }

    fun selectHudMethod(code: String) {
        mutableSelectedHudMethod.value = code
    }

    fun navigate(target: AppScreen) {
        if (mutableScreen.value != target) clearPrefetch()
        mutableScreen.value = target
        if (target == AppScreen.FEED && activeQuery.isNotEmpty()) refresh("")
        if (target == AppScreen.SEARCH && activeQuery != mutableQuery.value.trim()) {
            if (variant == Variant.V1) refresh(mutableQuery.value) else {
                activeQuery = mutableQuery.value.trim()
                activeQueryFlow.value = activeQuery
            }
        }
        if (target == AppScreen.SAVED && !automatedRun) {
            inspectSavedPlan()
        }
        if (target == AppScreen.LAB && !automatedRun) {
            viewModelScope.launch {
                sampleHeapStats()
                if (metrics.stats.value.datasetMeta == null) newsData.refreshDatasetMeta()
            }
        }
    }

    fun setQuery(value: String) {
        mutableQuery.value = value
        searchStartedAt = SystemClock.elapsedRealtime()
        if (value.isNotEmpty()) metrics.onSearchKeystroke() else metrics.resetSearchStats()
        if (variant != Variant.V1) {
            // V2 & V3: passes through ArticleFeed.results() -> trim + distinctUntilChanged + debounce(300) + flatMapLatest
            activeQuery = value.trim()
            activeQueryFlow.value = activeQuery
            return
        }
        // V1 baseline (D3 contrast): fires immediately on every keystroke without debounce or distinct check
        if (value.isNotEmpty()) metrics.onSearchRequestDispatched()
        refresh(value)
    }

    fun refresh(query: String = activeQuery) {
        if (variant != Variant.V1) {
            activeQuery = query.trim()
            if (activeQueryFlow.value == activeQuery) refreshes.tryEmit(Unit)
            else activeQueryFlow.value = activeQuery
            return
        }
        generation++
        pageJob?.cancel()
        activeQuery = query.trim()
        nextCursor = null
        hasFirstPage = false
        mutableItems.value = emptyList()
        mutableError.value = null
        mutableLoading.value = false
        loadMore()
    }

    fun loadMore() {
        if (variant != Variant.V1) return
        if (mutableLoading.value || hasFirstPage && nextCursor == null) return
        mutableLoading.value = true
        val requestGeneration = generation
        val requestQuery = activeQuery
        pageJob = viewModelScope.launch {
            try {
                do {
                    val page = repository.page(requestQuery, nextCursor, controller.policy.value.pageSize)
                    if (requestGeneration != generation) return@launch
                    val updated = mutableItems.value + page.items
                    mutableItems.value = updated
                    metrics.onLoadedItems(updated.size)
                    nextCursor = page.nextCursor
                    if (!hasFirstPage && requestQuery.isNotEmpty()) {
                        searchStartedAt?.let { started ->
                            telemetry.record(
                                "search_ready", mode = controller.policy.value.mode.name,
                                source = "real",
                                value = SystemClock.elapsedRealtime() - started, unit = "ms",
                                attrs = mapOf("query" to requestQuery)
                            )
                        }
                        searchStartedAt = null
                    }
                    hasFirstPage = true
                } while (variant == Variant.V1 && nextCursor != null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestGeneration == generation) mutableError.value = e.message ?: "Không thể tải bài viết"
            } finally {
                if (requestGeneration == generation) mutableLoading.value = false
            }
        }
    }

    fun onPagedReady(itemCount: Int = 0) {
        if (itemCount > 0) metrics.onLoadedItems(itemCount)
        val started = searchStartedAt ?: return
        if (activeQuery.isEmpty() || presentedQuery != activeQuery) return
        searchStartedAt = null
        telemetry.record(
            "search_ready", mode = controller.policy.value.mode.name,
            value = SystemClock.elapsedRealtime() - started, unit = "ms",
            attrs = mapOf("query" to activeQuery)
        )
    }

    fun updatePrefetch(upcoming: List<ArticleSummary>) {
        if (!prefetchPaused && variant != Variant.V1 &&
            (mutableScreen.value == AppScreen.FEED || mutableScreen.value == AppScreen.SEARCH)
        ) {
            prefetcher.update(upcoming)
        }
    }

    fun clearPrefetch() = prefetcher.clear()

    suspend fun stopPrefetch() {
        prefetchPaused = true
        prefetcher.stop()
    }

    fun restartPrefetch() {
        prefetcher = newsData.prefetcher(viewModelScope)
        prefetchPaused = false
    }

    fun imageDisplayed(article: ArticleSummary, width: Int) {
        newsData.imageDisplayed(newsData.imageUrls.url(article, width))
    }

    fun openArticle(id: Long) {
        clearPrefetch()
        selectedArticleId = id
        detailJob?.cancel()
        mutableDetail.value = null
        mutableError.value = null
        mutableScreen.value = AppScreen.DETAIL
        detailJob = viewModelScope.launch {
            val start = SystemClock.elapsedRealtime()
            try {
                mutableDetail.value = repository.detail(id)
                telemetry.record(
                    "detail_ready", mode = controller.policy.value.mode.name,
                    source = "real",
                    value = SystemClock.elapsedRealtime() - start, unit = "ms", attrs = mapOf("id" to id)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableError.value = e.message ?: "Không thể mở bài viết"
            }
        }
    }

    fun retryDetail() { selectedArticleId?.let(::openArticle) }

    fun toggleSave() {
        val article = mutableDetail.value ?: return
        val alreadySaved = mutableSaved.value.any { it.article.id == article.article.id }
        viewModelScope.launch { repository.setSaved(article, !alreadySaved) }
    }

    fun inspectSavedPlan() {
        viewModelScope.launch { runCatching { newsData.inspectSavedQueryPlan() } }
    }

    // --- Lab Interactive Micro-Demos (D2, D4, D5, D7) ---

    fun runRoomIndexDemo() = runProbe("D2") {
        val res = newsData.runRoomIndexBenchmark(rowCount = 1000)
        "D2 Room Index (${res.rowCount} dòng): Có Index ${"%.2f".format(res.indexedMedianMs)}ms vs Không Index ${"%.2f".format(res.unindexedMedianMs)}ms"
    }

    fun runEtagDemo() = runProbe("D4") {
        val res = newsData.runEtagProbe(articleId = 1L)
        "D4 ETag: Lần 1 ${res.firstSource} (${res.firstBytes}B) → Lần 2 ${res.secondSource} (${res.secondBytes}B)"
    }

    fun runDedupDemo() = runProbe("D5") {
        val res = newsData.runDedupProbe(articleId = 9999L, consumers = 8)
        "D5 Dedup: ${res.consumerCount} yêu cầu cùng lúc → ${res.actualNetworkCalls} gọi mạng, gộp ${res.coalescedCount} (${res.elapsedMs}ms)"
    }

    fun runConcurrencyDemo() = runProbe("D7") {
        val res = newsData.runConcurrencyProbe(count = 10)
        val lim = if (res.configuredLimit > 0) "${res.configuredLimit}" else "Không giới hạn"
        "D7 Concurrency: Bắn ${res.totalLaunched} ảnh → Đỉnh song song ${res.observedPeakActive} / Giới hạn $lim (${res.elapsedMs}ms)"
    }

    private fun runProbe(id: String, action: suspend () -> String) {
        if (mutableProbeBusy.value != null) return
        viewModelScope.launch {
            mutableProbeBusy.value = id
            try {
                mutableProbeMessage.value = action()
            } catch (e: Exception) {
                mutableProbeMessage.value = "$id thất bại: ${e.message ?: "Không thể kết nối backend"}"
            } finally {
                mutableProbeBusy.value = null
            }
        }
    }
}
