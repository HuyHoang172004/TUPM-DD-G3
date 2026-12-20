package com.adaptivenews.app.data

import com.adaptivenews.app.telemetry.OptimizationMetricsStore

/** Payload for Hoàng's telemetry layer, which supplies the common run envelope. */
fun interface DataTelemetry {
    fun emit(event: String, value: Long?, unit: String?, attrs: Map<String, Any?>)
}

internal class PrefetchUsage(
    private val telemetry: DataTelemetry,
    private val metrics: OptimizationMetricsStore? = null,
) {
    private val pending = mutableSetOf<String>()
    private val completed = mutableSetOf<String>()
    private val unused = mutableMapOf<String, Long>()
    private val served = mutableSetOf<String>()

    @Synchronized
    fun reserve(key: String) = key !in completed && pending.add(key)

    @Synchronized
    fun release(key: String) {
        pending.remove(key)
    }

    @Synchronized
    fun finished(key: String, success: Boolean, bytes: Long) {
        if (success) {
            completed.add(key)
            if (bytes > 0) unused[key] = bytes
        }
        metrics?.onPrefetchFinished(success, bytes)
        telemetry.emit(
            "prefetch_end", bytes, "body_bytes", mapOf("key" to key, "success" to success),
        )
    }

    @Synchronized
    fun cacheHit(key: String) {
        if (unused.containsKey(key)) served.add(key)
    }

    @Synchronized
    fun displayed(key: String) {
        if (served.remove(key)) {
            val bytes = unused.remove(key) ?: 0L
            metrics?.onPrefetchUsed(bytes)
            telemetry.emit("prefetch_used", null, null, mapOf("key" to key))
        }
    }

    @Synchronized
    fun cancelled(count: Int = 1) {
        metrics?.onPrefetchCancelled(count)
    }

    @Synchronized
    fun reset() {
        completed.clear()
        unused.clear()
        served.clear()
    }
}
