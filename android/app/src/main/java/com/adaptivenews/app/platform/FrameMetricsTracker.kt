package com.adaptivenews.app.platform

import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import com.adaptivenews.app.telemetry.OptimizationMetricsStore
import kotlin.math.ceil

/** Pure sliding-window frame timing aggregator (unit-testable without Android Window). */
class FrameWindowStats(
    private val windowSize: Int = 120,
    private val jankThresholdMs: Double = 16.67,
) {
    private val durations = DoubleArray(windowSize)
    private var count = 0
    private var cursor = 0
    private var totalFrames = 0L

    data class Summary(
        val fps: Double,
        val p95Ms: Double,
        val jankPct: Double,
        val totalFrames: Long,
    )

    @Synchronized
    fun record(totalDurationMs: Double): Summary {
        val clamped = totalDurationMs.coerceIn(0.5, 500.0)
        durations[cursor] = clamped
        cursor = (cursor + 1) % windowSize
        if (count < windowSize) count++
        totalFrames++

        val snapshot = durations.copyOf(count)
        snapshot.sort()
        val p95Index = (ceil(0.95 * count).toInt() - 1).coerceIn(0, count - 1)
        val p95 = snapshot[p95Index]
        var jankCount = 0
        var sum = 0.0
        for (i in 0 until count) {
            val d = snapshot[i]
            sum += d
            if (d > jankThresholdMs) jankCount++
        }
        val avgMs = sum / count
        val fps = (1000.0 / maxOf(avgMs, 16.67)).coerceIn(1.0, 60.0)
        val jankPct = (jankCount * 100.0) / count
        return Summary(fps = fps, p95Ms = p95, jankPct = jankPct, totalFrames = totalFrames)
    }

    @Synchronized
    fun reset() {
        count = 0
        cursor = 0
        totalFrames = 0L
    }
}

/**
 * Hardware-backed real-time frame timing listener (API 26+) running on a background HandlerThread
 * so it adds zero main-thread overhead. Automatically disabled during automated benchmark runs.
 */
class FrameMetricsTracker(
    private val window: Window,
    private val metrics: OptimizationMetricsStore,
) {
    private val stats = FrameWindowStats()
    private var thread: HandlerThread? = null
    private var attached = false
    private var lastPublishMs = 0L

    private val listener = Window.OnFrameMetricsAvailableListener { _, frameMetrics, _ ->
        if (!metrics.enabled) return@OnFrameMetricsAvailableListener
        val totalNs = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION)
        if (totalNs <= 0L) return@OnFrameMetricsAvailableListener
        val summary = stats.record(totalNs / 1_000_000.0)
        val now = SystemClock.elapsedRealtime()
        if (now - lastPublishMs >= 250L) {
            lastPublishMs = now
            metrics.onFrameMetrics(
                fps = summary.fps,
                p95Ms = summary.p95Ms,
                jankPct = summary.jankPct,
                totalFrames = summary.totalFrames,
            )
        }
    }

    fun start() {
        if (attached || !metrics.enabled) return
        val handlerThread = HandlerThread("adaptive-frame-metrics").apply { start() }
        thread = handlerThread
        runCatching {
            window.addOnFrameMetricsAvailableListener(listener, Handler(handlerThread.looper))
            attached = true
        }
    }

    fun stop() {
        if (attached) {
            runCatching { window.removeOnFrameMetricsAvailableListener(listener) }
            attached = false
        }
        thread?.quitSafely()
        thread = null
    }
}
