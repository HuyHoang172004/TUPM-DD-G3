package com.adaptivenews.app.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameWindowStatsTest {
    @Test
    fun smoothFramesReport60FpsAndZeroJank() {
        val stats = FrameWindowStats(windowSize = 20)
        var summary = stats.record(8.0)
        repeat(19) { summary = stats.record(10.0) }
        assertEquals(20L, summary.totalFrames)
        assertEquals(60.0, summary.fps, 0.1)
        assertEquals(0.0, summary.jankPct, 0.01)
        assertEquals(10.0, summary.p95Ms, 0.1)
    }

    @Test
    fun jankyFramesIncreaseJankPercentageAndP95() {
        val stats = FrameWindowStats(windowSize = 10)
        repeat(8) { stats.record(10.0) }
        stats.record(30.0)
        val summary = stats.record(40.0)
        assertEquals(10L, summary.totalFrames)
        assertEquals(20.0, summary.jankPct, 0.01)
        assertTrue(summary.p95Ms >= 30.0)
    }
}
