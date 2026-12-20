package com.adaptivenews.app.data

import com.adaptivenews.app.core.contract.ArticleDetail
import com.adaptivenews.app.core.contract.ArticlePage
import com.adaptivenews.app.core.contract.NewsRepository
import com.adaptivenews.app.core.contract.PolicyProvider
import com.adaptivenews.app.telemetry.DatasetMeta
import com.adaptivenews.app.telemetry.OptimizationMetricsStore
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import org.json.JSONObject
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

internal interface NewsApi {
    @GET("v1/articles")
    suspend fun page(
        @Query("q") query: String?,
        @Query("cursor") cursor: String?,
        @Query("limit") limit: Int,
    ): Response<ResponseBody>

    @GET("v1/articles/{id}")
    suspend fun detail(@Path("id") id: Long): Response<ResponseBody>

    @GET("v1/meta/dataset")
    suspend fun datasetMeta(): Response<ResponseBody> = throw UnsupportedOperationException("Optional metadata endpoint")
}

class OfflineException : IOException("Network access is unavailable")

class NewsHttpException(val status: Int, message: String) : IOException(message)

class RemoteNewsRepository internal constructor(
    private val apiProvider: () -> NewsApi,
    private val daoProvider: () -> ArticleDao,
    private val policies: PolicyProvider,
    requests: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val metrics: OptimizationMetricsStore? = null,
) : NewsRepository {

    internal constructor(
        api: NewsApi,
        dao: ArticleDao,
        policies: PolicyProvider,
        requests: CoroutineScope,
        io: CoroutineDispatcher = Dispatchers.IO,
        metrics: OptimizationMetricsStore? = null,
    ) : this({ api }, { dao }, policies, requests, io, metrics)

    private data class PageKey(val query: String, val cursor: String?, val limit: Int)

    private val pages = SharedRequests<PageKey, ArticlePage>(requests) { coalesced ->
        metrics?.onDedupCall(coalesced)
    }
    private val details = SharedRequests<Long, ArticleDetail>(requests) { coalesced ->
        metrics?.onDedupCall(coalesced)
    }

    override suspend fun page(query: String, cursor: String?, limit: Int): ArticlePage {
        require(limit in 1..100)
        val trimmed = query.trim()
        if (!policies.policy.value.allowNetwork) {
            if (cursor == null && trimmed.isEmpty()) {
                val cached = withContext(io) {
                    metrics?.onIoCall()
                    daoProvider().firstBatch(limit).map(FeedRow::toDomain)
                }
                if (cached.isNotEmpty()) return ArticlePage(cached, null)
            }
            throw OfflineException()
        }
        return fetchPage(trimmed, cursor, limit)
    }

    private suspend fun fetchPage(query: String, cursor: String?, limit: Int): ArticlePage {
        val fetch: suspend () -> ArticlePage = {
            withContext(io) {
                metrics?.onIoCall()
                retryTransientRead {
                    ArticleWire.page(apiProvider().page(query.ifEmpty { null }, cursor, limit).readJson()).toDomain()
                }
            }.also { metrics?.onPageFetched() }
        }
        return if (policies.policy.value.optimized) {
            pages.run(PageKey(query, cursor, limit), fetch)
        } else {
            metrics?.onDedupCall(coalesced = false)
            fetch()
        }
    }

    override suspend fun detail(id: Long): ArticleDetail {
        require(id > 0)
        val savedRow = withContext(io) {
            metrics?.onIoCall()
            daoProvider().savedById(id)
        }
        if (savedRow != null) return savedRow.toDomain()
        if (!policies.policy.value.allowNetwork) throw OfflineException()
        val fetch: suspend () -> ArticleDetail = {
            withContext(io) {
                metrics?.onIoCall()
                retryTransientRead { ArticleWire.detail(apiProvider().detail(id).readJson()).toDomain() }
            }
        }
        return if (policies.policy.value.optimized) {
            details.run(id, fetch)
        } else {
            metrics?.onDedupCall(coalesced = false)
            fetch()
        }
    }

    /** Explicit network detail fetch (bypasses saved shortcut) for Lab Dedup demo. */
    internal suspend fun detailRemoteForProbe(id: Long): ArticleDetail {
        require(id > 0)
        if (!policies.policy.value.allowNetwork) throw OfflineException()
        val fetch: suspend () -> ArticleDetail = {
            withContext(io) {
                metrics?.onIoCall()
                retryTransientRead { ArticleWire.detail(apiProvider().detail(id).readJson()).toDomain() }
            }
        }
        return if (policies.policy.value.optimized) {
            details.run(id, fetch)
        } else {
            metrics?.onDedupCall(coalesced = false)
            fetch()
        }
    }

    override fun saved(): Flow<List<ArticleDetail>> =
        daoProvider().observeSaved().map { rows ->
            rows.map(SavedArticleRow::toDomain)
        }.flowOn(io)

    override suspend fun setSaved(article: ArticleDetail, saved: Boolean) = withContext(io) {
        metrics?.onIoCall()
        if (saved) daoProvider().save(SavedArticleRow.from(article)) else daoProvider().removeSaved(article.article.id)
    }

    internal suspend fun syncFirstBatch(): Int {
        val policy = policies.policy.value
        if (!policy.allowNetwork) return 0
        val page = fetchPage("", null, policy.pageSize)
        withContext(io) {
            metrics?.onIoCall()
            daoProvider().replaceBatch(page.items.map(FeedRow::from))
        }
        return page.items.size
    }

    internal suspend fun fetchDatasetMeta(): DatasetMeta? = withContext(io) {
        if (!policies.policy.value.allowNetwork) return@withContext null
        runCatching {
            metrics?.onIoCall()
            val raw = apiProvider().datasetMeta().readJson()
            val obj = JSONObject(raw)
            val avgs = obj.getJSONObject("avg_image_bytes_by_width")
            DatasetMeta(
                recordCount = obj.getInt("record_count"),
                format = obj.optString("format", "webp"),
                avgBytes360 = avgs.optLong("360", 0L),
                avgBytes720 = avgs.optLong("720", 0L),
                avgBytes1080 = avgs.optLong("1080", 0L),
            )
        }.getOrNull()
    }

    /** A single retry covers a broken reused connection or truncated GET body. */
    private suspend fun <T> retryTransientRead(read: suspend () -> T): T {
        try {
            return read()
        } catch (failure: IOException) {
            if (failure is NewsHttpException || failure is OfflineException ||
                !policies.policy.value.allowNetwork) throw failure
        }
        delay(100)
        return read()
    }

    private fun Response<ResponseBody>.readJson(): String {
        if (isSuccessful) {
            return body()?.use { it.string() } ?: throw IOException("Empty article response")
        }
        val message = errorBody()?.use { body ->
            runCatching { JSONObject(body.string()).getString("message") }.getOrNull()
        }
        throw NewsHttpException(code(), message ?: "HTTP ${code()}")
    }
}
