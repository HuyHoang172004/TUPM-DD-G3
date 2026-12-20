package com.adaptivenews.app.ui

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adaptivenews.app.core.contract.AnimationLevel
import com.adaptivenews.app.core.contract.EngineDiagnostics
import com.adaptivenews.app.core.contract.LinkQuality
import com.adaptivenews.app.core.contract.MemoryPressure
import com.adaptivenews.app.core.contract.Mode
import com.adaptivenews.app.core.contract.ModeTransitionRecord
import com.adaptivenews.app.core.contract.Policy
import com.adaptivenews.app.core.contract.ResourceSnapshot
import com.adaptivenews.app.core.contract.Thermal
import com.adaptivenews.app.core.contract.Variant
import com.adaptivenews.app.telemetry.ComponentInitMode
import com.adaptivenews.app.telemetry.OptimizationLiveStats
import java.util.Locale
import kotlin.math.roundToInt

private enum class MethodGroupFilter(val label: String) {
    ALL("Tất cả (18)"),
    UI("UI (6)"),
    DATA("Data & Mạng (10)"),
    ADAPTIVE("Adaptive (2)"),
    DIFF("Khác V1"),
}

private enum class MethodStatus(val label: String, val bg: Color, val ink: Color) {
    ACTIVE("BẬT", EditorialColors.PerformanceSoft, EditorialColors.PerformanceGreen),
    ADAPTIVE("THÍCH ỨNG", EditorialColors.BalancedSoft, EditorialColors.BalancedBlue),
    LIMITED("GIỚI HẠN", EditorialColors.WarningSoft, EditorialColors.WarningAmber),
    FIXED("CỐ ĐỊNH", EditorialColors.NeutralBadgeBg, EditorialColors.NeutralBadgeInk),
    OFF("TẮT", EditorialColors.BaselineSoft, EditorialColors.BaselineRed),
}

private data class MethodCardModel(
    val id: String,
    val group: MethodGroupFilter,
    val name: String,
    val status: MethodStatus,
    val differsFromV1: Boolean,
    val configVsBaseline: String,
    val liveMetric: String,
    val probeLabel: String? = null,
    val probeResult: String? = null,
    val onProbe: (() -> Unit)? = null,
)

@Composable
fun LabScreen(
    viewModel: AppViewModel,
    onVariantSelected: (Variant) -> Unit,
    onExport: () -> Unit,
    onResetImageCache: () -> Unit,
    onResetAllData: () -> Unit,
) {
    val policy by viewModel.controller.policy.collectAsState()
    val previousPolicy by viewModel.controller.previousPolicy.collectAsState()
    val snapshot by viewModel.controller.snapshot.collectAsState()
    val source by viewModel.controller.source.collectAsState()
    val diagnostics by viewModel.controller.diagnostics.collectAsState()
    val history by viewModel.controller.history.collectAsState()
    val sequenceRunning by viewModel.controller.sequenceRunning.collectAsState()
    val stats by viewModel.metrics.stats.collectAsState()
    val hudEnabled by viewModel.hudEnabled.collectAsState()
    val probeBusy by viewModel.probeBusy.collectAsState()
    val probeMessage by viewModel.probeMessage.collectAsState()

    var filter by remember { mutableStateOf(MethodGroupFilter.ALL) }
    var showFineControls by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorialColors.PaperCanvas)
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
            .testTag("lab_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Section 1: Variant & Active Policy Summary
        VariantAndModeCard(
            variant = viewModel.variant,
            policy = policy,
            previousPolicy = previousPolicy,
            snapshot = snapshot,
            source = source,
            diagnostics = diagnostics,
            onVariantSelected = onVariantSelected,
        )

        // Section 2: Context Simulator & A1/A2 Visualizer
        ContextAndHysteresisCard(
            variant = viewModel.variant,
            policy = policy,
            snapshot = snapshot,
            source = source,
            diagnostics = diagnostics,
            history = history,
            sequenceRunning = sequenceRunning,
            showFineControls = showFineControls,
            onToggleFineControls = { showFineControls = !showFineControls },
            onInject = { viewModel.controller.inject(it) },
            onStep = { viewModel.controller.stepSimulated(it) },
            onRunOscillation = {
                val base = simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST)
                val mod = simulatedSnapshot(MemoryPressure.MODERATE, LinkQuality.FAST)
                viewModel.controller.runSimulatedSequence(
                    listOf(
                        5_000L to mod,
                        5_000L to base,
                        5_000L to mod,
                        5_000L to base,
                        5_000L to mod,
                        5_000L to base,
                    )
                )
            },
            onRunS6 = {
                val normal = simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST)
                val critical = simulatedSnapshot(MemoryPressure.CRITICAL, LinkQuality.FAST)
                viewModel.controller.runSimulatedSequence(
                    listOf(
                        5_000L to normal,
                        5_000L to normal,
                        5_000L to normal,
                        5_000L to critical,
                        5_000L to normal,
                        5_000L to normal,
                        25_000L to normal,
                    )
                )
            },
            onClearInjection = viewModel.controller::clearInjection,
        )

        // Section 3: Complete 18-Method Live Matrix (U1-U6, D1-D10, A1-A2)
        val allMethods = build18Methods(
            variant = viewModel.variant,
            policy = policy,
            diagnostics = diagnostics,
            stats = stats,
            viewModel = viewModel,
        )
        val filtered = when (filter) {
            MethodGroupFilter.ALL -> allMethods
            MethodGroupFilter.DIFF -> allMethods.filter { it.differsFromV1 }
            else -> allMethods.filter { it.group == filter }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Ma trận 18 phương pháp tối ưu (Live)",
                style = MaterialTheme.typography.titleLarge,
            )
            if (probeMessage != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EditorialColors.BalancedSoft,
                    border = BorderStroke(1.dp, EditorialColors.BalancedBlue.copy(0.35f)),
                ) {
                    Text(
                        text = probeMessage ?: "",
                        style = MaterialTheme.typography.labelMedium,
                        color = EditorialColors.BalancedBlue,
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MethodGroupFilter.entries.forEach { tab ->
                    val selected = filter == tab
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) EditorialColors.VnBurgundy else Color.White,
                        border = BorderStroke(1.dp, if (selected) EditorialColors.VnBurgundy else EditorialColors.Hairline),
                        modifier = Modifier.clickable { filter = tab },
                    ) {
                        Text(
                            text = tab.label,
                            color = if (selected) Color.White else EditorialColors.InkSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            filtered.forEach { method ->
                MethodCard(method = method, busyId = probeBusy)
            }
        }

        // Section 4: 5-Mode Comparison Table & Lab Utilities
        FiveModeComparisonCard(variant = viewModel.variant, mode = policy.mode)

        LabActionsCard(
            hudEnabled = hudEnabled,
            automatedRun = viewModel.automatedRun,
            onToggleHud = viewModel::toggleHud,
            onExport = onExport,
            onResetImageCache = onResetImageCache,
            onResetAllData = onResetAllData,
        )

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun VariantAndModeCard(
    variant: Variant,
    policy: Policy,
    previousPolicy: Policy?,
    snapshot: ResourceSnapshot?,
    source: String,
    diagnostics: EngineDiagnostics,
    onVariantSelected: (Variant) -> Unit,
) {
    val (modeBg, modeInk) = modeColors(policy.mode)
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, EditorialColors.Hairline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("1. Phiên bản & Chính sách đang thực thi", style = MaterialTheme.typography.titleMedium)
            Row(
                Modifier.fillMaxWidth().testTag("variant_selector"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Variant.entries.forEach { v ->
                    val selected = v == variant
                    Button(
                        onClick = { onVariantSelected(v) },
                        enabled = !selected,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EditorialColors.PaperCanvas,
                            contentColor = EditorialColors.InkPrimary,
                            disabledContainerColor = EditorialColors.VnBurgundy,
                            disabledContentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = when (v) {
                                Variant.V1 -> "V1\nGốc"
                                Variant.V2 -> "V2\nTĩnh"
                                Variant.V3 -> "V3\nThích ứng"
                            },
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = modeBg,
                border = BorderStroke(1.dp, modeInk.copy(alpha = 0.35f)),
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Chế độ: ${policy.mode} · ${policy.reason}",
                        color = modeInk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.testTag("mode_label"),
                    )
                    Text(
                        text = "${variantDisplayName(variant)} — ${reasonDisplayVi(policy.reason)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EditorialColors.InkPrimary,
                    )
                    val cacheLabel = if (policy.memoryCacheBytes > 0) "${policy.memoryCacheBytes / (1024 * 1024)} MiB" else "Mặc định"
                    val reqLabel = if (policy.optimized) "${policy.maxConcurrentRequests}" else "Mặc định (∞)"
                    Text(
                        text = "Ảnh ${policy.imageWidth}px · Page ${policy.pageSize} · Cache $cacheLabel · Prefetch ${policy.prefetchCount} · Req $reqLabel · Anim ${policy.animationLevel} · Sync ${policy.syncMinutes}p · Mạng ${if (policy.allowNetwork) "BẬT" else "TẮT"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EditorialColors.InkSecondary,
                    )
                    Text(
                        text = "Cảm biến ($source): RAM ${snapshot?.memory ?: "—"} · Pin ${snapshot?.batteryPct ?: "—"}% · PowerSave ${snapshot?.powerSave ?: "—"} · Nhiệt ${snapshot?.thermal ?: "—"} · Mạng ${snapshot?.link ?: "—"} · Metered ${snapshot?.metered ?: "—"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EditorialColors.InkMuted,
                    )
                }
            }

            // Live Diff highlight when mode/policy just transitioned
            val diffs = remember(policy, previousPolicy) { policyDiffs(previousPolicy, policy) }
            if (diffs.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EditorialColors.WarningSoft,
                    border = BorderStroke(1.dp, EditorialColors.WarningAmber.copy(0.35f)),
                ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Thay đổi vừa áp dụng (${previousPolicy?.mode} → ${policy.mode}):",
                            style = MaterialTheme.typography.labelMedium,
                            color = EditorialColors.WarningAmber,
                        )
                        Text(
                            text = diffs.joinToString("  ·  "),
                            style = MaterialTheme.typography.labelSmall,
                            color = EditorialColors.InkPrimary,
                        )
                    }
                }
            } else if (diagnostics.networkConstraints.isNotEmpty()) {
                Text(
                    text = "Ràng buộc mạng đang kích hoạt: ${diagnostics.networkConstraints.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EditorialColors.EcoOrange,
                )
            }
        }
    }
}

@Composable
private fun ContextAndHysteresisCard(
    variant: Variant,
    policy: Policy,
    snapshot: ResourceSnapshot?,
    source: String,
    diagnostics: EngineDiagnostics,
    history: List<ModeTransitionRecord>,
    sequenceRunning: Boolean,
    showFineControls: Boolean,
    onToggleFineControls: () -> Unit,
    onInject: (ResourceSnapshot) -> Unit,
    onStep: (Long) -> Unit,
    onRunOscillation: () -> Unit,
    onRunS6: () -> Unit,
    onClearInjection: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, EditorialColors.Hairline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("2. Mô phỏng ngữ cảnh (A1) & Hysteresis (A2)", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (showFineControls) "Ẩn tùy chỉnh ▲" else "Tùy chỉnh chi tiết ▼",
                    style = MaterialTheme.typography.labelMedium,
                    color = EditorialColors.VnBurgundy,
                    modifier = Modifier.clickable(onClick = onToggleFineControls),
                )
            }

            if (variant != Variant.V3) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EditorialColors.NeutralBadgeBg,
                ) {
                    Text(
                        text = "Bạn đang ở ${variant.name}: A1 & A2 đang TẮT. Tiêm ngữ cảnh sẽ không đổi cấu hình tối ưu (chỉ tuân thủ Offline an toàn) — hãy chuyển sang V3 để thấy tự động chuyển đổi!",
                        style = MaterialTheme.typography.labelSmall,
                        color = EditorialColors.InkSecondary,
                        modifier = Modifier.fillMaxWidth().padding(9.dp),
                    )
                }
            }

            // 1-tap scenario presets covering every rule in AdaptiveEngine
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PresetChip("Normal (Perf)") {
                    onInject(simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST, battery = 80))
                }
                PresetChip("RAM Moderate") {
                    onInject(simulatedSnapshot(MemoryPressure.MODERATE, LinkQuality.FAST, battery = 80))
                }
                PresetChip("RAM Critical", highlight = EditorialColors.BaselineRed) {
                    onInject(simulatedSnapshot(MemoryPressure.CRITICAL, LinkQuality.FAST, battery = 80))
                }
                PresetChip("Pin 15%", highlight = EditorialColors.EcoOrange) {
                    onInject(simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST, battery = 15))
                }
                PresetChip("Pin 23% (biên)") {
                    onInject(simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST, battery = 23))
                }
                PresetChip("PowerSave", highlight = EditorialColors.EcoOrange) {
                    onInject(simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST, powerSave = true))
                }
                PresetChip("Thermal Severe", highlight = EditorialColors.BaselineRed) {
                    onInject(simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST, thermal = Thermal.SEVERE))
                }
                PresetChip("Mạng Slow", highlight = EditorialColors.BalancedBlue) {
                    onInject(simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.SLOW, battery = 80))
                }
                PresetChip("4G Metered", highlight = EditorialColors.WarningAmber) {
                    onInject(simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST, metered = true))
                }
                PresetChip("Offline", highlight = EditorialColors.BaselineRed) {
                    onInject(simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.OFFLINE))
                }
            }

            if (showFineControls) {
                FineContextEditor(current = snapshot, onInject = onInject)
            }

            // A2 Hysteresis & Cooldown Live Visualizer
            val (_, modeInk) = modeColors(policy.mode)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = EditorialColors.PaperCanvas,
                border = BorderStroke(1.dp, EditorialColors.Hairline),
            ) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "Trạng thái A2 Hysteresis & Cooldown",
                            style = MaterialTheme.typography.labelMedium,
                            color = EditorialColors.InkPrimary,
                        )
                        Text(
                            text = "Eval: ${"%.3f".format(diagnostics.lastEvalDurationMs)} ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = EditorialColors.InkMuted,
                        )
                    }
                    Text(
                        text = diagnostics.lastDecisionSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = modeInk,
                        fontWeight = FontWeight.Medium,
                    )
                    if (variant == Variant.V3) {
                        val sampleProgress = if (diagnostics.requiredSamples > 0) {
                            (diagnostics.consecutiveSamples.toFloat() / diagnostics.requiredSamples.toFloat()).coerceIn(0f, 1f)
                        } else 1f
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (diagnostics.pendingMode != null)
                                    "Đếm mẫu xác nhận → ${diagnostics.pendingMode}: ${diagnostics.consecutiveSamples}/${diagnostics.requiredSamples}"
                                else
                                    "Đang ổn định tại ${diagnostics.currentMode} (Ứng viên: ${diagnostics.candidateMode})",
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                text = "Đổi mode: ${diagnostics.modeSwitches} · Chặn dao động: ${diagnostics.suppressedOscillations}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EditorialColors.InkMuted,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { sampleProgress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                            color = modeInk,
                            trackColor = Color.White,
                        )
                        val cooldownSec = (diagnostics.cooldownRemainingMs + 999L) / 1000L
                        val cooldownRatio = 1f - (diagnostics.cooldownRemainingMs.toFloat() / diagnostics.cooldownTotalMs.toFloat()).coerceIn(0f, 1f)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (cooldownSec > 0) "Cooldown nâng cấp còn: ${cooldownSec}s / 30s" else "Cooldown 30s: Đã sẵn sàng nâng cấp",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (cooldownSec > 0) EditorialColors.EcoOrange else EditorialColors.PerformanceGreen,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { cooldownRatio },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                            color = if (cooldownSec > 0) EditorialColors.EcoOrange else EditorialColors.PerformanceGreen,
                            trackColor = Color.White,
                        )
                        if (diagnostics.recoveryBlockedReason != null) {
                            Text(
                                text = "Lý do giữ mode: ${diagnostics.recoveryBlockedReason}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EditorialColors.BaselineRed,
                            )
                        }
                    }

                    // Honest simulation steppers & automated demo sequences
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onStep(5_000L) },
                            enabled = !sequenceRunning,
                        ) { Text("+1 mẫu (+5s)", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = { onStep(30_000L) },
                            enabled = !sequenceRunning,
                        ) { Text("+30s cooldown", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = onRunOscillation,
                            enabled = !sequenceRunning,
                        ) { Text("Dao động 69–71%", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = onRunS6,
                            enabled = !sequenceRunning,
                        ) { Text("Chuỗi S6", fontSize = 11.sp) }
                        OutlinedButton(
                            onClick = onClearInjection,
                            enabled = source == "simulated",
                        ) { Text("Dùng cảm biến thật", fontSize = 11.sp) }
                    }
                }
            }

            if (history.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Nhật ký chuyển chế độ gần nhất:", style = MaterialTheme.typography.labelMedium)
                    history.take(4).forEach { rec ->
                        Text(
                            text = "• ${rec.fromMode} → ${rec.toMode} (${rec.reason}) · ${rec.note}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EditorialColors.InkSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FineContextEditor(
    current: ResourceSnapshot?,
    onInject: (ResourceSnapshot) -> Unit,
) {
    var mem by remember(current) { mutableStateOf(current?.memory ?: MemoryPressure.NORMAL) }
    var battery by remember(current) { mutableFloatStateOf((current?.batteryPct ?: 80).toFloat()) }
    var powerSave by remember(current) { mutableStateOf(current?.powerSave ?: false) }
    var thermal by remember(current) { mutableStateOf(current?.thermal ?: Thermal.NORMAL) }
    var link by remember(current) { mutableStateOf(current?.link ?: LinkQuality.FAST) }
    var metered by remember(current) { mutableStateOf(current?.metered ?: false) }

    fun push() {
        onInject(
            ResourceSnapshot(
                elapsedMs = SystemClock.elapsedRealtime(),
                memory = mem,
                batteryPct = battery.roundToInt(),
                powerSave = powerSave,
                thermal = thermal,
                link = link,
                metered = metered,
            )
        )
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = EditorialColors.PaperCanvas,
        border = BorderStroke(1.dp, EditorialColors.Hairline),
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("RAM Pressure:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MemoryPressure.entries.forEach { m ->
                    SelectableMiniChip(m.name, mem == m) { mem = m; push() }
                }
            }
            Text("Mức pin: ${battery.roundToInt()}% (≤20% ECO · ≤40% BAL · >25% thoát ECO · >45% lên PERF)", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = battery,
                onValueChange = { battery = it },
                onValueChangeFinished = { push() },
                valueRange = 5f..100f,
            )
            Text("Nhiệt độ (Thermal):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Thermal.entries.forEach { t ->
                    SelectableMiniChip(t.name, thermal == t) { thermal = t; push() }
                }
            }
            Text("Chất lượng mạng (Link):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LinkQuality.entries.forEach { l ->
                    SelectableMiniChip(l.name, link == l) { link = l; push() }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Power Save:", style = MaterialTheme.typography.labelSmall)
                    Switch(checked = powerSave, onCheckedChange = { powerSave = it; push() })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Metered (4G):", style = MaterialTheme.typography.labelSmall)
                    Switch(checked = metered, onCheckedChange = { metered = it; push() })
                }
            }
        }
    }
}

@Composable
private fun PresetChip(text: String, highlight: Color = EditorialColors.InkPrimary, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        border = BorderStroke(1.dp, highlight.copy(alpha = 0.45f)),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            color = highlight,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SelectableMiniChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (selected) EditorialColors.VnBurgundy else Color.White,
        border = BorderStroke(1.dp, if (selected) EditorialColors.VnBurgundy else EditorialColors.Hairline),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else EditorialColors.InkSecondary,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun MethodCard(method: MethodCardModel, busyId: String?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, EditorialColors.Hairline),
        shape = RoundedCornerShape(10.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = EditorialColors.VnBurgundySoft,
                    ) {
                        Text(
                            text = method.id,
                            color = EditorialColors.VnBurgundy,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    Text(
                        text = method.name,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = method.status.bg,
                ) {
                    Text(
                        text = method.status.label,
                        color = method.status.ink,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Text(
                text = method.configVsBaseline,
                style = MaterialTheme.typography.bodySmall,
                color = EditorialColors.InkSecondary,
            )
            Text(
                text = "Đo trực tiếp: ${method.liveMetric}",
                style = MaterialTheme.typography.labelSmall,
                color = EditorialColors.InkPrimary,
                fontWeight = FontWeight.Medium,
            )
            if (method.probeResult != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = EditorialColors.PerformanceSoft,
                ) {
                    Text(
                        text = method.probeResult,
                        style = MaterialTheme.typography.labelSmall,
                        color = EditorialColors.PerformanceGreen,
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                    )
                }
            }
            if (method.probeLabel != null && method.onProbe != null) {
                val running = busyId == method.id
                OutlinedButton(
                    onClick = method.onProbe,
                    enabled = busyId == null,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(if (running) "Đang chạy kiểm chứng..." else method.probeLabel, fontSize = 12.sp)
                }
            }
        }
    }
}

private fun build18Methods(
    variant: Variant,
    policy: Policy,
    diagnostics: EngineDiagnostics,
    stats: OptimizationLiveStats,
    viewModel: AppViewModel,
): List<MethodCardModel> {
    val opt = policy.optimized
    val isV3 = variant == Variant.V3
    val cacheBudgetLabel = if (policy.memoryCacheBytes > 0) "${policy.memoryCacheBytes / (1024 * 1024)} MiB" else "Mặc định thư viện"
    val memHitStr = stats.memoryCacheHitPct?.let { "$it% (${stats.memoryCacheHits}/${stats.memoryCacheHits + stats.memoryCacheMisses})" } ?: "Chưa có mẫu"
    val httpHitStr = stats.httpCacheHitPct?.let { "$it%" } ?: "Chưa có mẫu"
    val deferredCount = stats.componentInits.values.count { it.mode == ComponentInitMode.DEFERRED }
    val onDemandCount = stats.componentInits.values.count { it.mode == ComponentInitMode.ON_DEMAND }
    val eagerCount = stats.componentInits.values.count { it.mode == ComponentInitMode.EAGER }
    val wm = stats.workManagerStatus
    val datasetStr = stats.datasetMeta?.let {
        "TB server: 360px=${formatBytes(it.avgBytes360)} · 720px=${formatBytes(it.avgBytes720)} · 1080px=${formatBytes(it.avgBytes1080)}"
    } ?: "Đang đọc metadata server..."

    return listOf(
        // --- GROUP U (6) ---
        MethodCardModel(
            id = "U1",
            group = MethodGroupFilter.UI,
            name = "Lazy list + stable keys & contentType",
            status = if (opt) MethodStatus.ACTIVE else MethodStatus.OFF,
            differsFromV1 = opt,
            configVsBaseline = if (opt) "Đang dùng itemKey(id) + contentType(hero/article) (V1: không key/type)" else "V1 Baseline: LazyColumn không khai báo key & contentType",
            liveMetric = "Lượt bind item đã ghi nhận: ${stats.listItemBinds}",
        ),
        MethodCardModel(
            id = "U2",
            group = MethodGroupFilter.UI,
            name = "Giảm recomposition & tách state",
            status = if (opt) MethodStatus.ACTIVE else MethodStatus.OFF,
            differsFromV1 = opt,
            configVsBaseline = if (opt) "remember(ImageRequest) + snapshotFlow tách scroll (V1: tạo mới & đọc scroll trực tiếp)" else "V1 Baseline: tạo lại ImageRequest mỗi lần recompose, đọc scroll trực tiếp",
            liveMetric = "Item compositions: ${stats.itemCompositions} · Feed recompositions: ${stats.feedScreenRecompositions}",
        ),
        MethodCardModel(
            id = "U3",
            group = MethodGroupFilter.UI,
            name = "Image downsampling theo vùng hiển thị",
            status = if (opt) MethodStatus.ACTIVE else MethodStatus.OFF,
            differsFromV1 = opt,
            configVsBaseline = if (opt) "Decode đúng khung hiển thị Precision.INEXACT (V1: Size.ORIGINAL 1080×720)" else "V1 Baseline: ép giải mã Size.ORIGINAL toàn bộ ảnh nguồn",
            liveMetric = if (stats.lastDecodedWidth > 0)
                "Ảnh gần nhất: decode ${stats.lastDecodedWidth}×${stats.lastDecodedHeight} px (~${stats.lastDecodedBitmapKiB} KB RAM bitmap)"
            else "Cuộn Feed để quan sát kích thước bitmap decode thật",
        ),
        MethodCardModel(
            id = "U4",
            group = MethodGroupFilter.UI,
            name = "Cache ảnh LRU / budget theo policy",
            status = when {
                !opt -> MethodStatus.FIXED
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            differsFromV1 = opt,
            configVsBaseline = "Ngân sách RAM cache: $cacheBudgetLabel (V1: mặc định · V2: 32 MiB · V3: 64/32/16 MiB)",
            liveMetric = "Đang dùng ${formatBytes(stats.memoryCacheUsedBytes)} / ${formatBytes(stats.memoryCacheMaxBytes)} · Memory Hit: $memHitStr",
        ),
        MethodCardModel(
            id = "U5",
            group = MethodGroupFilter.UI,
            name = "Adaptive animations (3 mức hiệu ứng)",
            status = when (policy.animationLevel) {
                AnimationLevel.OFF -> MethodStatus.OFF
                AnimationLevel.REDUCED -> MethodStatus.LIMITED
                AnimationLevel.FULL -> if (isV3) MethodStatus.ADAPTIVE else MethodStatus.FIXED
            },
            differsFromV1 = policy.animationLevel != AnimationLevel.FULL,
            configVsBaseline = "Mức hiện tại: ${animationLevelLabel(policy.animationLevel)} (V1: FULL · V2/Bal: REDUCED · Eco: OFF)",
            liveMetric = "Bấm \"Mở rộng\" trên thẻ bài ở Feed để thấy rõ khác biệt spring / tween / tắt tức thì",
        ),
        MethodCardModel(
            id = "U6",
            group = MethodGroupFilter.UI,
            name = "Lazy initialization khi khởi động",
            status = if (stats.lazyInitEnabled) MethodStatus.ACTIVE else MethodStatus.OFF,
            differsFromV1 = stats.lazyInitEnabled,
            configVsBaseline = if (stats.lazyInitEnabled) "Khởi tạo lười theo nhu cầu cho Room/OkHttp/Retrofit/Coil/WorkManager (V1: Eager toàn bộ)" else "V1 Baseline: Khởi tạo Eager đồng loạt ngay lúc mở app",
            liveMetric = "Startup data init: ${"%.2f".format(stats.startupInitMs)} ms · Eager=$eagerCount · Deferred=$deferredCount · OnDemand=$onDemandCount",
        ),

        // --- GROUP D (10) ---
        MethodCardModel(
            id = "D1",
            group = MethodGroupFilter.DATA,
            name = "Paging 3 + cursor pagination",
            status = when {
                !opt -> MethodStatus.OFF
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            differsFromV1 = opt,
            configVsBaseline = if (opt) "Paging 3 cửa sổ giới hạn · pageSize=${policy.pageSize} (V1: nạp eager 100/lần tới 10.000 bài)" else "V1 Baseline: Nạp tuần tự toàn bộ 10.000 bài vào bộ nhớ",
            liveMetric = "Bài đang giữ trong danh sách: ${stats.loadedItemsCount} · Số trang đã gọi: ${stats.pagesFetched}",
        ),
        MethodCardModel(
            id = "D2",
            group = MethodGroupFilter.DATA,
            name = "Room composite index & đọc Offline",
            status = MethodStatus.ACTIVE,
            differsFromV1 = false,
            configVsBaseline = "Index (publishedAt, id) trên saved_articles · đọc ngoại tuyến không cần mạng",
            liveMetric = "Query gần nhất: ${"%.2f".format(stats.roomLastQueryMs)} ms · Plan: ${stats.roomQueryPlan}",
            probeLabel = "Thử nhanh: Đo Room Index (1.000 dòng)",
            probeResult = stats.roomIndexBench?.let { b ->
                "Có Index: ${"%.2f".format(b.indexedMedianMs)} ms (${b.indexedPlan})\nKhông Index: ${"%.2f".format(b.unindexedMedianMs)} ms (${b.unindexedPlan})"
            },
            onProbe = viewModel::runRoomIndexDemo,
        ),
        MethodCardModel(
            id = "D3",
            group = MethodGroupFilter.DATA,
            name = "Debounce tìm kiếm (300ms) + distinct",
            status = if (opt) MethodStatus.ACTIVE else MethodStatus.OFF,
            differsFromV1 = opt,
            configVsBaseline = if (opt) "trim → distinctUntilChanged → debounce(300ms) (V1: 0ms, bắn request mỗi ký tự)" else "V1 Baseline: Tắt debounce & distinct, gửi API ngay từng ký tự gõ",
            liveMetric = "Phím gõ: ${stats.searchKeystrokes} · Request gửi: ${stats.searchRequestsSent} · Đã lọc thừa: ${stats.searchQueriesFiltered}",
        ),
        MethodCardModel(
            id = "D4",
            group = MethodGroupFilter.DATA,
            name = "HTTP disk cache (64 MiB) & ETag 304",
            status = if (opt) MethodStatus.ACTIVE else MethodStatus.OFF,
            differsFromV1 = opt,
            configVsBaseline = if (opt) "Bật OkHttp Cache 64 MiB + xác thực ETag If-None-Match (V1: no-cache, no-store)" else "V1 Baseline: Ép Cache-Control: no-cache, no-store mọi request",
            liveMetric = "Hit: $httpHitStr · Disk=${stats.httpCacheHits} · 304=${stats.http304Count} · Net=${stats.httpNetworkCount} · Body=${formatBytes(stats.networkBodyBytes)} (Tiết kiệm ${formatBytes(stats.httpSavedBytes)})",
            probeLabel = "Thử nhanh: Gọi lặp 2 lần kiểm tra ETag/304",
            probeResult = stats.etagProbe?.let { e ->
                "Lần 1: ${e.firstSource} (${formatBytes(e.firstBytes)}) → Lần 2: ${e.secondSource} (${formatBytes(e.secondBytes)})"
            },
            onProbe = viewModel::runEtagDemo,
        ),
        MethodCardModel(
            id = "D5",
            group = MethodGroupFilter.DATA,
            name = "Request deduplication (gộp yêu cầu trùng)",
            status = if (opt) MethodStatus.ACTIVE else MethodStatus.OFF,
            differsFromV1 = opt,
            configVsBaseline = if (opt) "SharedRequests dùng chung Deferred cho khóa trùng (V1: gửi song song riêng lẻ)" else "V1 Baseline: Tắt deduplication, mỗi consumer tự gọi mạng riêng",
            liveMetric = "Tổng lượt gọi: ${stats.dedupTotalCalls} · Đã gộp trùng: ${stats.dedupCoalescedCount}",
            probeLabel = "Thử nhanh: Bắn 8 request cùng ID 9999",
            probeResult = stats.dedupProbe?.let { d ->
                "8 consumer đồng thời → ${d.actualNetworkCalls} gọi mạng thật · Gộp ${d.coalescedCount} yêu cầu (${d.elapsedMs} ms)"
            },
            onProbe = viewModel::runDedupDemo,
        ),
        MethodCardModel(
            id = "D6",
            group = MethodGroupFilter.DATA,
            name = "Prefetch ảnh có giới hạn theo ngữ cảnh",
            status = when {
                !opt || policy.prefetchCount == 0 -> MethodStatus.OFF
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            differsFromV1 = policy.prefetchCount > 0 || isV3,
            configVsBaseline = "Hạn mức prefetch: ${policy.prefetchCount} ảnh kế tiếp (V1: 0 · V2: 4 · V3: 10/4/2/0)",
            liveMetric = "Đã tải trước: ${stats.prefetchCompleted} · Đã dùng: ${stats.prefetchUsed} (${stats.prefetchUsePct?.let { "$it%" } ?: "N/A"}) · Đã hủy: ${stats.prefetchCancelled} · Lãng phí: ${formatBytes(stats.prefetchWasteBytes)}",
        ),
        MethodCardModel(
            id = "D7",
            group = MethodGroupFilter.DATA,
            name = "Concurrency limiter & ưu tiên foreground",
            status = when {
                !opt -> MethodStatus.OFF
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            differsFromV1 = opt,
            configVsBaseline = if (opt) "RequestGate giới hạn tối đa ${policy.maxConcurrentRequests} request + nhường foreground (V1: không gate)" else "V1 Baseline: Không giới hạn RequestGate, dùng mặc định OkHttp",
            liveMetric = "Đang chạy: ${stats.activeRequests}/${if (opt) policy.maxConcurrentRequests else "∞"} · Đỉnh: ${stats.peakActiveRequests} · Hàng đợi max: ${stats.maxQueuedRequests} · Hủy prefetch nhường: ${stats.preemptedPrefetches}",
            probeLabel = "Thử nhanh: Bắn 10 ảnh song song kiểm tra Gate",
            probeResult = stats.concurrencyProbe?.let { c ->
                val lim = if (c.configuredLimit > 0) "${c.configuredLimit}" else "Không gate"
                "10 request song song → Đỉnh thực tế: ${c.observedPeakActive} / Giới hạn: $lim · Hàng đợi max: ${c.observedMaxQueued} (${c.elapsedMs} ms)"
            },
            onProbe = viewModel::runConcurrencyDemo,
        ),
        MethodCardModel(
            id = "D8",
            group = MethodGroupFilter.DATA,
            name = "Coroutine Dispatchers.IO & cancellation",
            status = MethodStatus.ACTIVE,
            differsFromV1 = isV3,
            configVsBaseline = "Tác vụ mạng/DB chạy hoàn toàn trên Dispatchers.IO; tự hủy khi đổi truy vấn/màn hình/hạ cấp V3",
            liveMetric = "Tác vụ trên IO: ${stats.ioDispatcherCalls} · Request đã hủy chủ động: ${stats.cancelledRequests} · IO trên Main: 0",
        ),
        MethodCardModel(
            id = "D9",
            group = MethodGroupFilter.DATA,
            name = "WorkManager unique periodic sync + batch",
            status = if (isV3) MethodStatus.ADAPTIVE else MethodStatus.FIXED,
            differsFromV1 = policy.syncMinutes != 15L,
            configVsBaseline = "Chu kỳ hiện tại: ${policy.syncMinutes} phút (V1: 15p · V2: 30p · V3: 15/30/60p, duy nhất 1 lịch)",
            liveMetric = "Trạng thái WorkManager: ${wm.state} · Số lịch duy nhất: ${wm.uniqueWorkCount} · Chu kỳ đăng ký: ${wm.intervalMinutes} phút",
        ),
        MethodCardModel(
            id = "D10",
            group = MethodGroupFilter.DATA,
            name = "WebP đa kích thước phía server (360/720/1080)",
            status = when {
                policy.imageWidth < 1080 -> if (isV3) MethodStatus.ADAPTIVE else MethodStatus.ACTIVE
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.FIXED
            },
            differsFromV1 = policy.imageWidth != 1080,
            configVsBaseline = "Độ phân giải đang tải: ${policy.imageWidth}px WebP (V1/Perf: 1080px · V2/Bal: 720px · Eco: 360px)",
            liveMetric = "TB phiên này: ${formatBytes(stats.avgWebpBytes)}/ảnh · Đã tiết kiệm ${formatBytes(stats.webpBaselineBytesSaved)} so với 1080px · $datasetStr",
        ),

        // --- GROUP A (2) ---
        MethodCardModel(
            id = "A1",
            group = MethodGroupFilter.ADAPTIVE,
            name = "Rule-based adaptive profiles & ràng buộc mạng",
            status = if (isV3) MethodStatus.ADAPTIVE else MethodStatus.OFF,
            differsFromV1 = isV3,
            configVsBaseline = if (isV3) "BẬT: Tự chọn Performance / Balanced / Eco + ràng buộc Slow/Metered/Offline" else "${variant.name}: TẮT điều phối thích ứng ngữ cảnh",
            liveMetric = "Profile: ${policy.mode} · Lý do: ${reasonDisplayVi(policy.reason)} · Eval: ${"%.3f".format(diagnostics.lastEvalDurationMs)} ms",
        ),
        MethodCardModel(
            id = "A2",
            group = MethodGroupFilter.ADAPTIVE,
            name = "Hysteresis (2/3 mẫu) + Cooldown 30s + Biên pin",
            status = if (isV3) MethodStatus.ADAPTIVE else MethodStatus.OFF,
            differsFromV1 = isV3,
            configVsBaseline = if (isV3) "Khẩn cấp hạ ngay · Hạ thường 2 mẫu · Nâng cấp 3 mẫu + 30s cooldown + biên pin >25%/45%" else "${variant.name}: TẮT chống dao động mode",
            liveMetric = "Đổi mode: ${diagnostics.modeSwitches} · Đã chặn dao động: ${diagnostics.suppressedOscillations} · Cooldown còn: ${(diagnostics.cooldownRemainingMs + 999L) / 1000L}s",
        ),
    )
}

@Composable
private fun FiveModeComparisonCard(variant: Variant, mode: Mode) {
    val activeCol = when {
        variant == Variant.V1 -> 0
        variant == Variant.V2 -> 1
        mode == Mode.PERFORMANCE -> 2
        mode == Mode.BALANCED -> 3
        else -> 4
    }
    val headers = listOf("Thông số", "V1", "V2", "V3-P", "V3-B", "V3-E")
    val rows = listOf(
        listOf("Ảnh WebP", "1080", "720", "1080", "720", "360"),
        listOf("Paging", "Eager", "20", "40", "20", "10"),
        listOf("RAM Cache", "Def", "32M", "64M", "32M", "16M"),
        listOf("Prefetch", "0", "4", "10", "4", "0"),
        listOf("Concurrency", "∞", "4", "6", "4", "2"),
        listOf("Animation", "FULL", "RED", "FULL", "RED", "OFF"),
        listOf("Sync (phút)", "15", "30", "15", "30", "60"),
        listOf("HTTP/Dedup", "Tắt", "Bật", "Bật", "Bật", "Bật"),
        listOf("A1/A2", "Tắt", "Tắt", "Bật", "Bật", "Bật"),
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, EditorialColors.Hairline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("3. Bảng đối chiếu 5 chế độ (cột đang chạy được tô nổi)", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth()) {
                headers.forEachIndexed { idx, title ->
                    val isActive = idx - 1 == activeCol
                    Text(
                        text = title,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) Color.White else EditorialColors.InkPrimary,
                        modifier = Modifier
                            .weight(if (idx == 0) 1.5f else 0.85f)
                            .background(if (isActive) EditorialColors.VnBurgundy else EditorialColors.PaperCanvas)
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                    )
                }
            }
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEachIndexed { idx, cell ->
                        val isActive = idx - 1 == activeCol
                        Text(
                            text = cell,
                            fontSize = 11.sp,
                            fontWeight = if (idx == 0 || isActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isActive) EditorialColors.VnBurgundyDark else EditorialColors.InkSecondary,
                            modifier = Modifier
                                .weight(if (idx == 0) 1.5f else 0.85f)
                                .background(if (isActive) EditorialColors.VnBurgundySoft else Color.White)
                                .padding(vertical = 5.dp, horizontal = 4.dp),
                        )
                    }
                }
                HorizontalDivider(color = EditorialColors.Hairline, thickness = 0.5.dp)
            }
        }
    }
}

@Composable
private fun LabActionsCard(
    hudEnabled: Boolean,
    automatedRun: Boolean,
    onToggleHud: () -> Unit,
    onExport: () -> Unit,
    onResetImageCache: () -> Unit,
    onResetAllData: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, EditorialColors.Hairline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("4. Công cụ thí nghiệm & Xuất dữ liệu", style = MaterialTheme.typography.titleMedium)
            if (!automatedRun) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Hiển thị HUD & Badge trên màn đọc tin", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text("Tự động tắt khi chạy benchmark tự động", style = MaterialTheme.typography.labelSmall, color = EditorialColors.InkMuted)
                    }
                    Switch(checked = hudEnabled, onCheckedChange = { onToggleHud() })
                }
            }
            Button(
                onClick = onExport,
                colors = ButtonDefaults.buttonColors(containerColor = EditorialColors.VnBurgundy),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().testTag("export_button"),
            ) {
                Text("Xuất log JSONL")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onResetImageCache, modifier = Modifier.weight(1f)) {
                    Text("Reset cache ảnh", fontSize = 12.sp)
                }
                OutlinedButton(onClick = onResetAllData, modifier = Modifier.weight(1f)) {
                    Text("Reset dữ liệu", fontSize = 12.sp)
                }
            }
        }
    }
}

private fun policyDiffs(old: Policy?, next: Policy): List<String> {
    if (old == null) return emptyList()
    return buildList {
        if (old.imageWidth != next.imageWidth) add("Ảnh: ${old.imageWidth}→${next.imageWidth}px")
        if (old.pageSize != next.pageSize) add("Page: ${old.pageSize}→${next.pageSize}")
        if (old.memoryCacheBytes != next.memoryCacheBytes) {
            add("Cache: ${old.memoryCacheBytes / (1024 * 1024)}→${next.memoryCacheBytes / (1024 * 1024)}MiB")
        }
        if (old.prefetchCount != next.prefetchCount) add("Prefetch: ${old.prefetchCount}→${next.prefetchCount}")
        if (old.maxConcurrentRequests != next.maxConcurrentRequests) add("Req: ${old.maxConcurrentRequests}→${next.maxConcurrentRequests}")
        if (old.animationLevel != next.animationLevel) add("Anim: ${old.animationLevel}→${next.animationLevel}")
        if (old.syncMinutes != next.syncMinutes) add("Sync: ${old.syncMinutes}→${next.syncMinutes}p")
        if (old.allowNetwork != next.allowNetwork) add("Mạng: ${if (old.allowNetwork) "BẬT" else "TẮT"}→${if (next.allowNetwork) "BẬT" else "TẮT"}")
    }
}

private fun simulatedSnapshot(
    memory: MemoryPressure,
    link: LinkQuality,
    battery: Int = 80,
    powerSave: Boolean = false,
    thermal: Thermal = Thermal.NORMAL,
    metered: Boolean = false,
) = ResourceSnapshot(
    elapsedMs = SystemClock.elapsedRealtime(),
    memory = memory,
    batteryPct = battery,
    powerSave = powerSave,
    thermal = thermal,
    link = link,
    metered = metered,
)
