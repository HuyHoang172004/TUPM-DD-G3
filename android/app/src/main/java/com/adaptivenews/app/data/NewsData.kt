package com.adaptivenews.app.data

import android.content.Context
import android.os.SystemClock
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import com.adaptivenews.app.core.contract.PolicyProvider
import com.adaptivenews.app.telemetry.ComponentInitMode
import com.adaptivenews.app.telemetry.ConcurrencyProbeResult
import com.adaptivenews.app.telemetry.DatasetMeta
import com.adaptivenews.app.telemetry.DedupProbeResult
import com.adaptivenews.app.telemetry.EtagProbeResult
import com.adaptivenews.app.telemetry.OptimizationMetricsStore
import com.adaptivenews.app.telemetry.RoomIndexBenchResult
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit

/** One instance per app process; share imageCalls with Coil's network fetcher. */
class NewsData(
    context: Context,
    private val baseUrl: HttpUrl,
    private val policies: PolicyProvider,
    telemetry: DataTelemetry,
    onArticleNetworkSuccess: (Long) -> Unit = {},
    val metrics: OptimizationMetricsStore = OptimizationMetricsStore(initialEnabled = true),
) {
    @Volatile
    var demoSlow3gEnabled: Boolean = false
    private val app = context.applicationContext
    private val lazyInit: Boolean = policies.policy.value.optimized
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val usage = PrefetchUsage(telemetry, metrics)
    private val transport = NewsTransport(
        policies, telemetry, usage, onArticleNetworkSuccess,
        metrics = metrics,
        demoSlow3g = { demoSlow3gEnabled },
    )

    private val httpCacheDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        timedComponent("HTTP Cache (64 MiB)") {
            Cache(app.cacheDir.resolve("news-http"), 64L * 1024 * 1024)
        }
    }
    private val httpCache: Cache by httpCacheDelegate

    private val clientDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        timedComponent("OkHttp Client & Gate") {
            OkHttpClient.Builder()
                .cache(httpCache)
                .dispatcher(Dispatcher().apply {
                    // In optimized variants the shared gate controls the limit, including 6 in Performance.
                    if (policies.policy.value.optimized) maxRequestsPerHost = maxRequests
                })
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(false)
                .addInterceptor(transport.application)
                .addNetworkInterceptor(transport.network)
                .build()
        }
    }
    private val client: OkHttpClient by clientDelegate

    private val databaseDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        timedComponent("Room Database (SQLite)") {
            Room.databaseBuilder(app, NewsDatabase::class.java, "news.db").build().also { db ->
                if (!lazyInit) db.openHelper.writableDatabase
            }
        }
    }
    private val database: NewsDatabase by databaseDelegate

    private val apiDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        timedComponent("Retrofit REST API") {
            Retrofit.Builder().baseUrl(baseUrl).callFactory(client).build()
                .create(NewsApi::class.java)
        }
    }
    private val api: NewsApi by apiDelegate

    init {
        val initStart = SystemClock.elapsedRealtimeNanos()
        if (lazyInit) {
            metrics.recordComponentInit("HTTP Cache (64 MiB)", ComponentInitMode.DEFERRED, 0.0)
            metrics.recordComponentInit("OkHttp Client & Gate", ComponentInitMode.DEFERRED, 0.0)
            metrics.recordComponentInit("Room Database (SQLite)", ComponentInitMode.DEFERRED, 0.0)
            metrics.recordComponentInit("Retrofit REST API", ComponentInitMode.DEFERRED, 0.0)
            metrics.recordComponentInit("WorkManager Sync", ComponentInitMode.DEFERRED, 0.0)
        } else {
            // V1 baseline: eager initialization of all subsystems upfront on startup
            httpCache
            client
            database
            api
        }
        val elapsedMs = (SystemClock.elapsedRealtimeNanos() - initStart) / 1_000_000.0
        metrics.recordStartupInit(lazyEnabled = lazyInit, startupMs = elapsedMs)
    }

    private inline fun <T> timedComponent(name: String, block: () -> T): T {
        val start = SystemClock.elapsedRealtimeNanos()
        val result = block()
        val durationMs = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
        metrics.recordComponentInit(
            name,
            if (lazyInit) ComponentInitMode.ON_DEMAND else ComponentInitMode.EAGER,
            durationMs,
        )
        return result
    }

    val repository = RemoteNewsRepository(
        apiProvider = { api },
        daoProvider = { database.articles() },
        policies = policies,
        requests = scope,
        metrics = metrics,
    )
    val feed = ArticleFeed(repository, policies) { metrics.onSearchRequestDispatched() }
    val imageUrls = NewsImageUrls(baseUrl)
    val imageCalls: Call.Factory get() = client
    val syncWorkerFactory = NewsSyncWorkerFactory { repository }

    fun prefetcher(screenScope: CoroutineScope) =
        ImagePrefetcher(screenScope, policies, imageUrls, client, usage)

    /** Call when an image with this exact URL first becomes ready on a visible item. */
    fun imageDisplayed(url: HttpUrl) = usage.displayed(url.toString())

    fun startSync(schedulerScope: CoroutineScope) =
        timedComponent("WorkManager Sync") {
            scheduleNewsSync(app, policies, schedulerScope, metrics)
        }

    /** Inspect real EXPLAIN QUERY PLAN and query time on saved_articles table for D2 HUD/Lab. */
    suspend fun inspectSavedQueryPlan(): Pair<String, Double> = withContext(Dispatchers.IO) {
        val sql = "SELECT * FROM saved_articles ORDER BY publishedAt DESC, id DESC"
        val db = database.openHelper.readableDatabase
        val plan = explainPlan(db, sql)
        val start = SystemClock.elapsedRealtimeNanos()
        db.query(sql).use { cursor -> while (cursor.moveToNext()) cursor.getLong(0) }
        val durationMs = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
        metrics.onRoomQuery(plan, durationMs)
        plan to durationMs
    }

    /** In-memory Room index benchmark (does not alter user's real news.db) for Lab D2 micro-demo. */
    suspend fun runRoomIndexBenchmark(rowCount: Int = 1000): RoomIndexBenchResult = withContext(Dispatchers.IO) {
        val sql = "SELECT * FROM saved_articles ORDER BY publishedAt DESC, id DESC"
        val room = Room.inMemoryDatabaseBuilder(app, NewsDatabase::class.java).build()
        try {
            val db = room.openHelper.writableDatabase
            room.runInTransaction {
                val start = Instant.parse("2026-01-01T00:00:00Z")
                for (i in 1L..rowCount.toLong()) {
                    db.execSQL(
                        "INSERT INTO saved_articles VALUES (?, ?, ?, ?, ?, ?, ?)",
                        arrayOf(
                            i, "Bài mẫu $i", "Tóm tắt $i", "Technology",
                            start.plusSeconds(i * 60).toString(), "/v1/images/$i", "Nội dung $i",
                        ),
                    )
                }
            }
            val indexedPlan = explainPlan(db, sql)
            val indexedMs = medianQueryMs(db, sql)
            db.execSQL("DROP INDEX index_saved_articles_publishedAt_id")
            val unindexedPlan = explainPlan(db, sql)
            val unindexedMs = medianQueryMs(db, sql)
            RoomIndexBenchResult(
                indexedPlan = indexedPlan,
                unindexedPlan = unindexedPlan,
                indexedMedianMs = indexedMs,
                unindexedMedianMs = unindexedMs,
                rowCount = rowCount,
            ).also { metrics.onRoomIndexBench(it) }
        } finally {
            room.close()
        }
    }

    /** Micro-demo for D4: fetch /v1/articles/1 twice to show 200 NET vs 304 conditional_cache / cache. */
    suspend fun runEtagProbe(articleId: Long = 1L): EtagProbeResult = withContext(Dispatchers.IO) {
        val url = requireNotNull(baseUrl.resolve("/v1/articles/$articleId"))
        fun exec(forceRevalidate: Boolean): Triple<Int, String, Long> {
            val reqBuilder = Request.Builder().url(url)
            if (forceRevalidate && policies.policy.value.optimized) {
                reqBuilder.cacheControl(CacheControl.Builder().maxAge(0, TimeUnit.SECONDS).build())
            }
            return client.newCall(reqBuilder.build()).execute().use { resp ->
                val bytes = resp.body?.bytes()?.size?.toLong() ?: 0L
                val source = when {
                    resp.cacheResponse != null && resp.networkResponse?.code == 304 -> "304 ETag (conditional_cache)"
                    resp.networkResponse != null -> "network (200)"
                    resp.cacheResponse != null -> "disk cache (0 B net)"
                    else -> "none"
                }
                val wireBytes = if (resp.networkResponse?.code == 304 || resp.networkResponse == null) 0L else bytes
                Triple(resp.networkResponse?.code ?: resp.code, source, wireBytes)
            }
        }
        val first = exec(forceRevalidate = false)
        val second = exec(forceRevalidate = true)
        EtagProbeResult(
            firstStatus = first.first,
            firstSource = first.second,
            firstBytes = first.third,
            secondStatus = second.first,
            secondSource = second.second,
            secondBytes = second.third,
        ).also { metrics.onEtagProbe(it) }
    }

    /** Micro-demo for D5: launch 8 simultaneous consumers for the same article detail ID. */
    suspend fun runDedupProbe(articleId: Long = 9999L, consumers: Int = 8): DedupProbeResult = coroutineScope {
        val beforeNet = metrics.stats.value.httpNetworkCount.toInt()
        val beforeCoalesced = metrics.stats.value.dedupCoalescedCount.toInt()
        val start = SystemClock.elapsedRealtime()
        List(consumers) {
            async(Dispatchers.IO) {
                runCatching { repository.detailRemoteForProbe(articleId) }
            }
        }.awaitAll()
        val elapsed = SystemClock.elapsedRealtime() - start
        val afterNet = metrics.stats.value.httpNetworkCount.toInt()
        val afterCoalesced = metrics.stats.value.dedupCoalescedCount.toInt()
        DedupProbeResult(
            consumerCount = consumers,
            networkCallsBefore = beforeNet,
            networkCallsAfter = afterNet,
            coalescedCount = (afterCoalesced - beforeCoalesced).coerceAtLeast(0),
            elapsedMs = elapsed,
        ).also { metrics.onDedupProbe(it) }
    }

    /** Micro-demo for D7: burst 10 parallel image requests to expose live RequestGate concurrency cap. */
    suspend fun runConcurrencyProbe(count: Int = 10): ConcurrencyProbeResult = coroutineScope {
        val width = policies.policy.value.imageWidth
        val limit = if (policies.policy.value.optimized) policies.policy.value.maxConcurrentRequests else 0
        val start = SystemClock.elapsedRealtime()
        var localPeak = 0
        var localQueued = 0
        List(count) { idx ->
            async(Dispatchers.IO) {
                val url = requireNotNull(baseUrl.resolve("/v1/images/${100 + idx}"))
                    .newBuilder().setQueryParameter("width", width.toString()).build()
                val req = Request.Builder().url(url)
                    .cacheControl(CacheControl.Builder().noCache().build())
                    .build()
                runCatching {
                    client.newCall(req).execute().use { resp ->
                        val s = metrics.stats.value
                        synchronized(this@NewsData) {
                            localPeak = maxOf(localPeak, s.activeRequests)
                            localQueued = maxOf(localQueued, s.queuedRequests)
                        }
                        resp.body?.bytes()
                    }
                }
            }
        }.awaitAll()
        val elapsed = SystemClock.elapsedRealtime() - start
        val finalStats = metrics.stats.value
        ConcurrencyProbeResult(
            totalLaunched = count,
            configuredLimit = limit,
            observedPeakActive = maxOf(localPeak, finalStats.peakActiveRequests),
            observedMaxQueued = maxOf(localQueued, finalStats.maxQueuedRequests),
            elapsedMs = elapsed,
        ).also { metrics.onConcurrencyProbe(it) }
    }

    suspend fun refreshDatasetMeta(): DatasetMeta? {
        return repository.fetchDatasetMeta()?.also { metrics.onDatasetMeta(it) }
    }

    private fun explainPlan(db: SupportSQLiteDatabase, sql: String): String =
        db.query("EXPLAIN QUERY PLAN $sql").use { cursor ->
            buildString {
                while (cursor.moveToNext()) {
                    if (isNotEmpty()) append(" · ")
                    append(cursor.getString(3))
                }
            }
        }

    private fun medianQueryMs(db: SupportSQLiteDatabase, sql: String): Double {
        fun exec() {
            db.query(sql).use { cursor -> while (cursor.moveToNext()) cursor.getLong(0) }
        }
        repeat(3) { exec() }
        val samples = List(15) {
            val s = SystemClock.elapsedRealtimeNanos()
            exec()
            (SystemClock.elapsedRealtimeNanos() - s) / 1_000_000.0
        }.sorted()
        return samples[samples.size / 2]
    }

    /** Call after cancelling viewport prefetch and quiescing image requests at the reset boundary. */
    suspend fun clearHttpCache() = withContext(Dispatchers.IO) {
        if (httpCacheDelegate.isInitialized()) httpCache.evictAll()
        usage.reset()
        metrics.resetRuntimeCounters()
    }

    fun resetPrefetchUsage() = usage.reset()

    /** For tests or explicit process-graph teardown, after UI and workers have been stopped. */
    suspend fun close() = withContext(Dispatchers.IO) {
        scope.cancel()
        if (clientDelegate.isInitialized()) {
            client.dispatcher.cancelAll()
            client.connectionPool.evictAll()
        }
        if (httpCacheDelegate.isInitialized()) httpCache.close()
        if (databaseDelegate.isInitialized()) database.close()
    }
}
