package com.adaptivenews.app.adaptive

import android.os.SystemClock
import com.adaptivenews.app.core.contract.EngineDiagnostics
import com.adaptivenews.app.core.contract.LinkQuality
import com.adaptivenews.app.core.contract.MemoryPressure
import com.adaptivenews.app.core.contract.ModeTransitionRecord
import com.adaptivenews.app.core.contract.Policy
import com.adaptivenews.app.core.contract.PolicyProvider
import com.adaptivenews.app.core.contract.ResourceMonitor
import com.adaptivenews.app.core.contract.ResourceSnapshot
import com.adaptivenews.app.core.contract.Thermal
import com.adaptivenews.app.core.contract.Variant
import com.adaptivenews.app.telemetry.Telemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PolicyController(
    private val monitor: ResourceMonitor,
    private val telemetry: Telemetry,
    private val scope: CoroutineScope,
    val variant: Variant
) : PolicyProvider {
    private val engine = AdaptiveEngine(variant)
    private val initial = ResourceSnapshot(0, MemoryPressure.UNKNOWN, null, null, Thermal.UNKNOWN, LinkQuality.UNKNOWN, null)
    private val mutablePolicy = MutableStateFlow(engine.evaluate(initial))
    override val policy: StateFlow<Policy> = mutablePolicy.asStateFlow()
    private val mutablePreviousPolicy = MutableStateFlow<Policy?>(null)
    val previousPolicy: StateFlow<Policy?> = mutablePreviousPolicy.asStateFlow()
    private val mutableSnapshot = MutableStateFlow<ResourceSnapshot?>(null)
    val snapshot: StateFlow<ResourceSnapshot?> = mutableSnapshot.asStateFlow()
    private val mutableSource = MutableStateFlow("real")
    val source: StateFlow<String> = mutableSource.asStateFlow()
    private val mutableDiagnostics = MutableStateFlow(engine.diagnostics)
    val diagnostics: StateFlow<EngineDiagnostics> = mutableDiagnostics.asStateFlow()
    private val mutableHistory = MutableStateFlow<List<ModeTransitionRecord>>(emptyList())
    val history: StateFlow<List<ModeTransitionRecord>> = mutableHistory.asStateFlow()
    private val mutableSequenceRunning = MutableStateFlow(false)
    val sequenceRunning: StateFlow<Boolean> = mutableSequenceRunning.asStateFlow()

    private var simulated: ResourceSnapshot? = null
    private var lastReal: ResourceSnapshot? = null
    private var simulatedJob: Job? = null
    private var sequenceJob: Job? = null
    private var foreground = false
    private var simulatedClockMs: Long = SystemClock.elapsedRealtime()

    init {
        scope.launch {
            monitor.snapshots.collect { real ->
                val powerSaveToggled = lastReal != null && real.powerSave != lastReal?.powerSave
                lastReal = real
                if (powerSaveToggled && simulated != null) {
                    // User explicitly toggled real Android Battery Saver: switch back to real sensor immediately.
                    sequenceJob?.cancel()
                    mutableSequenceRunning.value = false
                    simulatedJob?.cancel()
                    simulatedJob = null
                    simulated = null
                }
                if (simulated == null) apply(real, "real")
            }
        }
    }

    private fun nextSimulatedTimestamp(advanceMs: Long = 0L): Long {
        val now = SystemClock.elapsedRealtime()
        simulatedClockMs = maxOf(simulatedClockMs + advanceMs, now)
        return simulatedClockMs
    }

    fun inject(snapshot: ResourceSnapshot) {
        sequenceJob?.cancel()
        mutableSequenceRunning.value = false
        simulatedJob?.cancel()
        simulated = snapshot
        apply(snapshot.copy(elapsedMs = nextSimulatedTimestamp(0L)), "simulated")
        if (foreground) startSimulatedLoop()
    }

    /** Advance simulated monotonic clock and feed one honest engine evaluation step for live demos. */
    fun stepSimulated(advanceMs: Long = 5_000L) {
        val current = simulated ?: mutableSnapshot.value ?: ResourceSnapshot(
            elapsedMs = 0L, memory = MemoryPressure.NORMAL, batteryPct = 80,
            powerSave = false, thermal = Thermal.NORMAL, link = LinkQuality.FAST, metered = false
        )
        simulated = current
        simulatedJob?.cancel()
        apply(current.copy(elapsedMs = nextSimulatedTimestamp(advanceMs)), "simulated")
        if (foreground) startSimulatedLoop()
    }

    /** Run a deterministic multi-step scenario (e.g. oscillation 69-71% or S6 Normal->Critical->Normal). */
    fun runSimulatedSequence(steps: List<Pair<Long, ResourceSnapshot>>) {
        if (steps.isEmpty()) return
        sequenceJob?.cancel()
        simulatedJob?.cancel()
        sequenceJob = scope.launch {
            mutableSequenceRunning.value = true
            try {
                for ((advanceMs, snap) in steps) {
                    simulated = snap
                    apply(snap.copy(elapsedMs = nextSimulatedTimestamp(advanceMs)), "simulated")
                    delay(260L)
                }
            } finally {
                mutableSequenceRunning.value = false
                if (foreground && simulated != null) startSimulatedLoop()
            }
        }
    }

    fun setForeground(value: Boolean) {
        foreground = value
        simulatedJob?.cancel()
        simulatedJob = null
        if (value && simulated != null && !mutableSequenceRunning.value) startSimulatedLoop()
    }

    private fun startSimulatedLoop() {
        simulatedJob = scope.launch {
            while (true) {
                delay(5_000L)
                simulated?.let {
                    apply(it.copy(elapsedMs = nextSimulatedTimestamp(5_000L)), "simulated")
                }
            }
        }
    }

    fun clearInjection() {
        sequenceJob?.cancel()
        mutableSequenceRunning.value = false
        simulatedJob?.cancel()
        simulatedJob = null
        simulated = null
        simulatedClockMs = SystemClock.elapsedRealtime()
        lastReal?.let { apply(it.copy(elapsedMs = SystemClock.elapsedRealtime()), "real") }
    }

    private fun apply(snapshot: ResourceSnapshot, source: String) {
        mutableSnapshot.value = snapshot
        mutableSource.value = source
        telemetry.snapshot(snapshot, source)
        val started = SystemClock.elapsedRealtimeNanos()
        val next = engine.evaluate(snapshot)
        val durationMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
        val diag = engine.diagnostics.copy(lastEvalDurationMs = durationMs)
        mutableDiagnostics.value = diag

        val old = mutablePolicy.value
        val changed = old.copy(reason = next.reason) != next
        telemetry.record(
            "engine_eval", mode = next.mode.name, source = source,
            value = durationMs, unit = "ms", attrs = mapOf("changed" to changed)
        )
        if (changed) {
            mutablePreviousPolicy.value = old
            mutablePolicy.value = next
            telemetry.policyChange(old, next, source)
            val record = ModeTransitionRecord(
                elapsedMs = snapshot.elapsedMs,
                fromMode = old.mode,
                toMode = next.mode,
                reason = next.reason,
                source = source,
                note = diag.lastDecisionSummary
            )
            mutableHistory.value = (listOf(record) + mutableHistory.value).take(12)
        } else if (old.reason != next.reason) {
            mutablePolicy.value = next
        }
    }
}
