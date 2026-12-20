package com.adaptivenews.app.core.contract

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class Variant { V1, V2, V3 }
enum class Mode { BASELINE, PERFORMANCE, BALANCED, ECO }
enum class MemoryPressure { NORMAL, MODERATE, CRITICAL, UNKNOWN }
enum class Thermal { NORMAL, MODERATE, SEVERE, UNKNOWN }
enum class LinkQuality { FAST, SLOW, UNKNOWN, OFFLINE }
enum class AnimationLevel { FULL, REDUCED, OFF }

data class ResourceSnapshot(
    val elapsedMs: Long, val memory: MemoryPressure,
    val batteryPct: Int?, val powerSave: Boolean?,
    val thermal: Thermal, val link: LinkQuality,
    val metered: Boolean?, val appCpuPct: Double? = null
)

data class Policy(
    val mode: Mode, val imageWidth: Int, val pageSize: Int,
    val memoryCacheBytes: Long, val prefetchCount: Int,
    val maxConcurrentRequests: Int, val animations: Boolean,
    val syncMinutes: Long, val allowNetwork: Boolean,
    val optimized: Boolean, val reason: String,
    val animationLevel: AnimationLevel = if (animations) AnimationLevel.FULL else AnimationLevel.OFF
)

data class EngineDiagnostics(
    val variant: Variant,
    val currentMode: Mode,
    val candidateMode: Mode,
    val pendingMode: Mode? = null,
    val consecutiveSamples: Int = 0,
    val requiredSamples: Int = 0,
    val cooldownRemainingMs: Long = 0L,
    val cooldownTotalMs: Long = 30_000L,
    val recoveryBlockedReason: String? = null,
    val emergencyTriggered: Boolean = false,
    val networkConstraints: List<String> = emptyList(),
    val lastDecisionSummary: String = "",
    val modeSwitches: Int = 0,
    val suppressedOscillations: Int = 0,
    val lastEvalDurationMs: Double = 0.0
)

data class ModeTransitionRecord(
    val elapsedMs: Long,
    val fromMode: Mode,
    val toMode: Mode,
    val reason: String,
    val source: String,
    val note: String
)

data class ArticleSummary(
    val id: Long, val title: String, val summary: String,
    val category: String, val publishedAt: String, val imagePath: String
)
data class ArticleDetail(val article: ArticleSummary, val body: String)
data class ArticlePage(val items: List<ArticleSummary>, val nextCursor: String?)

interface ResourceMonitor { val snapshots: Flow<ResourceSnapshot> }
interface PolicyProvider { val policy: StateFlow<Policy> }
interface NewsRepository {
    suspend fun page(query: String, cursor: String?, limit: Int): ArticlePage
    suspend fun detail(id: Long): ArticleDetail
    fun saved(): Flow<List<ArticleDetail>>
    suspend fun setSaved(article: ArticleDetail, saved: Boolean)
}
