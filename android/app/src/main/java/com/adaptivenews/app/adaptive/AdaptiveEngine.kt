package com.adaptivenews.app.adaptive

import com.adaptivenews.app.core.contract.AnimationLevel
import com.adaptivenews.app.core.contract.EngineDiagnostics
import com.adaptivenews.app.core.contract.LinkQuality
import com.adaptivenews.app.core.contract.MemoryPressure
import com.adaptivenews.app.core.contract.Mode
import com.adaptivenews.app.core.contract.Policy
import com.adaptivenews.app.core.contract.ResourceSnapshot
import com.adaptivenews.app.core.contract.Thermal
import com.adaptivenews.app.core.contract.Variant

/** Pure decision logic. All time comes from ResourceSnapshot.elapsedMs (monotonic). */
class AdaptiveEngine(private val variant: Variant) {
    private var mode = when (variant) {
        Variant.V1 -> Mode.BASELINE
        else -> Mode.BALANCED
    }
    private var lastModeChangeMs: Long? = null
    private var pendingMode: Mode? = null
    private var consecutiveSamples = 0
    private var modeSwitches = 0
    private var suppressedOscillations = 0

    var diagnostics: EngineDiagnostics = EngineDiagnostics(
        variant = variant,
        currentMode = mode,
        candidateMode = mode,
        lastDecisionSummary = when (variant) {
            Variant.V1 -> "V1 Baseline cố định (tắt tối ưu thích ứng A1/A2)"
            Variant.V2 -> "V2 Balanced tĩnh (tắt thích ứng ngữ cảnh A1/A2)"
            Variant.V3 -> "V3 khởi tạo ở Balanced, đang chờ tín hiệu ngữ cảnh"
        }
    )
        private set

    fun evaluate(snapshot: ResourceSnapshot): Policy {
        val constraints = activeNetworkConstraints(snapshot)
        if (variant == Variant.V1) {
            val policy = baseline(snapshot)
            diagnostics = EngineDiagnostics(
                variant = variant,
                currentMode = policy.mode,
                candidateMode = policy.mode,
                networkConstraints = if (snapshot.link == LinkQuality.OFFLINE) listOf("OFFLINE") else emptyList(),
                lastDecisionSummary = if (snapshot.link == LinkQuality.OFFLINE)
                    "V1 Baseline: chỉ tuân thủ Offline an toàn, không đổi cấu hình tối ưu"
                else
                    "V1 Baseline: cố định 1080px, nạp eager, tắt A1/A2",
                modeSwitches = modeSwitches,
                suppressedOscillations = suppressedOscillations,
            )
            return policy
        }
        if (variant == Variant.V2) {
            val policy = balanced(snapshot)
            diagnostics = EngineDiagnostics(
                variant = variant,
                currentMode = policy.mode,
                candidateMode = policy.mode,
                networkConstraints = if (snapshot.link == LinkQuality.OFFLINE) listOf("OFFLINE") else emptyList(),
                lastDecisionSummary = if (snapshot.link == LinkQuality.OFFLINE)
                    "V2 Tối ưu tĩnh: chỉ dừng mạng khi Offline, giữ cấu hình Balanced cố định"
                else
                    "V2 Tối ưu tĩnh: giữ cố định Balanced (720px, Paging 20, Prefetch 4), tắt A1/A2",
                modeSwitches = modeSwitches,
                suppressedOscillations = suppressedOscillations,
            )
            return policy
        }

        val candidate = chooseMode(snapshot)
        var required = 0
        var emergencyTriggered = false
        var recoveryBlocked: String? = null
        var decisionSummary: String

        val cooldownRemaining = lastModeChangeMs?.let {
            (COOLDOWN_MS - (snapshot.elapsedMs - it)).coerceAtLeast(0L)
        } ?: 0L

        if (candidate == mode) {
            if (pendingMode != null) {
                suppressedOscillations++
                decisionSummary = "A2 chống dao động: tín hiệu về lại $mode, hủy chờ chuyển sang $pendingMode"
            } else {
                decisionSummary = "Đang ổn định ở $mode (${reason(snapshot)})"
            }
            pendingMode = null
            consecutiveSamples = 0
        } else {
            if (pendingMode == candidate) {
                consecutiveSamples++
            } else {
                if (pendingMode != null) suppressedOscillations++
                pendingMode = candidate
                consecutiveSamples = 1
            }
            val emergency = candidate == Mode.ECO && (
                snapshot.memory == MemoryPressure.CRITICAL ||
                    snapshot.thermal == Thermal.SEVERE || snapshot.powerSave == true
                )
            val downgrade = rank(candidate) < rank(mode)
            required = when {
                emergency -> 1
                downgrade -> 2
                else -> 3
            }
            val recovered = when (mode) {
                Mode.ECO -> snapshot.batteryPct == null || snapshot.batteryPct > 25
                Mode.BALANCED -> snapshot.batteryPct == null || snapshot.batteryPct > 45
                else -> true
            }
            val cooldownPassed = cooldownRemaining == 0L
            if (emergency || (downgrade && consecutiveSamples >= 2) ||
                (!downgrade && recovered && consecutiveSamples >= 3 && cooldownPassed)
            ) {
                val previous = mode
                mode = candidate
                lastModeChangeMs = snapshot.elapsedMs
                pendingMode = null
                consecutiveSamples = 0
                modeSwitches++
                emergencyTriggered = emergency
                decisionSummary = when {
                    emergency -> "Hạ cấp KHẨN CẤP $previous → $mode ngay lập tức (${reason(snapshot)})"
                    downgrade -> "Đủ 2/2 mẫu áp lực → hạ cấp $previous → $mode (${reason(snapshot)})"
                    else -> "Đủ 3/3 mẫu tốt & hết cooldown → nâng cấp $previous → $mode"
                }
            } else {
                recoveryBlocked = when {
                    !downgrade && !recovered && mode == Mode.ECO ->
                        "Biên phục hồi pin: ${snapshot.batteryPct}% ≤ 25% (chưa cho thoát ECO)"
                    !downgrade && !recovered && mode == Mode.BALANCED ->
                        "Biên phục hồi pin: ${snapshot.batteryPct}% ≤ 45% (chưa cho lên PERFORMANCE)"
                    !downgrade && !cooldownPassed ->
                        "Cooldown A2 còn ${(cooldownRemaining + 999) / 1000}s (tránh bật/tắt liên tục)"
                    else -> null
                }
                decisionSummary = when {
                    downgrade -> "Chờ hạ cấp $mode → $candidate: mẫu $consecutiveSamples/$required"
                    recoveryBlocked != null -> "Giữ $mode (ứng viên $candidate · mẫu $consecutiveSamples/$required): $recoveryBlocked"
                    else -> "Chờ nâng cấp $mode → $candidate: mẫu $consecutiveSamples/$required"
                }
            }
        }

        val profile = when (mode) {
            Mode.PERFORMANCE -> performance(snapshot)
            Mode.ECO -> eco(snapshot)
            else -> balanced(snapshot)
        }
        val finalPolicy = constrainNetwork(profile, snapshot).copy(reason = reason(snapshot))
        val updatedCooldown = lastModeChangeMs?.let {
            (COOLDOWN_MS - (snapshot.elapsedMs - it)).coerceAtLeast(0L)
        } ?: 0L
        diagnostics = EngineDiagnostics(
            variant = variant,
            currentMode = finalPolicy.mode,
            candidateMode = candidate,
            pendingMode = pendingMode,
            consecutiveSamples = consecutiveSamples,
            requiredSamples = required,
            cooldownRemainingMs = if (pendingMode != null && rank(pendingMode!!) > rank(mode)) updatedCooldown else updatedCooldown,
            cooldownTotalMs = COOLDOWN_MS,
            recoveryBlockedReason = recoveryBlocked,
            emergencyTriggered = emergencyTriggered,
            networkConstraints = constraints,
            lastDecisionSummary = decisionSummary,
            modeSwitches = modeSwitches,
            suppressedOscillations = suppressedOscillations,
        )
        return finalPolicy
    }

    fun chooseMode(snapshot: ResourceSnapshot): Mode = when {
        snapshot.memory == MemoryPressure.CRITICAL || snapshot.batteryPct != null && snapshot.batteryPct <= 20 ||
            snapshot.powerSave == true || snapshot.thermal == Thermal.SEVERE -> Mode.ECO
        snapshot.memory == MemoryPressure.MODERATE || snapshot.batteryPct != null && snapshot.batteryPct <= 40 ||
            snapshot.thermal == Thermal.MODERATE || snapshot.link == LinkQuality.SLOW ||
            snapshot.memory == MemoryPressure.UNKNOWN || snapshot.batteryPct == null ||
            snapshot.powerSave == null || snapshot.link == LinkQuality.UNKNOWN -> Mode.BALANCED
        // Thermal UNKNOWN is expected on API 26–28 and alone does not block Performance.
        else -> Mode.PERFORMANCE
    }

    private fun activeNetworkConstraints(s: ResourceSnapshot): List<String> = buildList {
        if (s.link == LinkQuality.OFFLINE) add("OFFLINE (chặn mạng, prefetch=0)")
        else {
            if (s.metered != false) add("METERED (prefetch=0, req≤2)")
            if (s.link == LinkQuality.SLOW) add("SLOW (prefetch≤2, req≤2)")
        }
    }

    private fun rank(value: Mode) = when (value) {
        Mode.ECO -> 0
        Mode.BALANCED -> 1
        Mode.PERFORMANCE -> 2
        Mode.BASELINE -> 1
    }

    private fun reason(s: ResourceSnapshot): String = when {
        s.memory == MemoryPressure.CRITICAL -> "memory_critical"
        s.thermal == Thermal.SEVERE -> "thermal_severe"
        s.powerSave == true -> "power_save"
        s.batteryPct != null && s.batteryPct <= 20 -> "battery_critical"
        s.link == LinkQuality.OFFLINE -> "offline"
        s.metered != false -> "metered_or_unknown"
        s.link == LinkQuality.SLOW -> "link_slow"
        s.memory == MemoryPressure.MODERATE -> "memory_moderate"
        s.batteryPct != null && s.batteryPct <= 40 -> "battery_low"
        s.thermal == Thermal.MODERATE -> "thermal_moderate"
        s.memory == MemoryPressure.UNKNOWN || s.link == LinkQuality.UNKNOWN ||
            s.batteryPct == null || s.powerSave == null -> "signal_unknown"
        else -> "normal"
    }

    private fun baseline(s: ResourceSnapshot) = Policy(
        Mode.BASELINE, 1080, 100, 0L, 0, 0, true, 15,
        s.link != LinkQuality.OFFLINE, false, "baseline", AnimationLevel.FULL
    )

    private fun balanced(s: ResourceSnapshot) = Policy(
        Mode.BALANCED, 720, 20, 32L * MIB, 4, 4, false, 30,
        s.link != LinkQuality.OFFLINE, true, "fixed_balanced", AnimationLevel.REDUCED
    )

    private fun performance(s: ResourceSnapshot) = Policy(
        Mode.PERFORMANCE, 1080, 40, 64L * MIB, 10, 6, true, 15,
        s.link != LinkQuality.OFFLINE, true, "normal", AnimationLevel.FULL
    )

    private fun eco(s: ResourceSnapshot) = Policy(
        Mode.ECO, 360, 10, 16L * MIB, 0, 2, false, 60,
        s.link != LinkQuality.OFFLINE, true, "eco", AnimationLevel.OFF
    )

    private fun constrainNetwork(policy: Policy, s: ResourceSnapshot): Policy {
        if (s.link == LinkQuality.OFFLINE) return policy.copy(allowNetwork = false, prefetchCount = 0)
        var prefetch = policy.prefetchCount
        var concurrent = policy.maxConcurrentRequests
        if (s.metered != false) {
            prefetch = 0
            concurrent = minOf(concurrent, 2)
        }
        if (s.link == LinkQuality.SLOW) {
            prefetch = minOf(prefetch, 2)
            concurrent = minOf(concurrent, 2)
        }
        return policy.copy(prefetchCount = prefetch, maxConcurrentRequests = concurrent)
    }

    companion object {
        private const val MIB = 1024L * 1024L
        const val COOLDOWN_MS = 30_000L
    }
}
