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
import kotlin.math.roundToInt

private enum class ProblemFilter(val label: String) {
    ALL("Tất cả (10)"),
    SMOOTH("1. Mượt & Tải (K1–K3)"),
    NETWORK("2. Mạng 4G (K4–K7)"),
    RESOURCE("3. RAM & Pin (K8–K10)"),
}

private enum class MethodStatus(val label: String, val bg: Color, val ink: Color) {
    ACTIVE("BẬT", EditorialColors.PerformanceSoft, EditorialColors.PerformanceGreen),
    ADAPTIVE("THÍCH ỨNG", EditorialColors.BalancedSoft, EditorialColors.BalancedBlue),
    LIMITED("GIỚI HẠN", EditorialColors.WarningSoft, EditorialColors.WarningAmber),
    OFF("TẮT", EditorialColors.BaselineSoft, EditorialColors.BaselineRed),
}

private data class ProbeAction(
    val id: String,
    val label: String,
    val onClick: () -> Unit,
)

private data class TechniqueCardModel(
    val id: String,
    val problem: ProblemFilter,
    val name: String,
    val status: MethodStatus,
    val configVsV1: String,
    val liveMetric: String,
    val probeResult: String? = null,
    val probes: List<ProbeAction> = emptyList(),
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
    val demoSlow3g by viewModel.demoSlow3g.collectAsState()
    val probeBusy by viewModel.probeBusy.collectAsState()
    val probeMessage by viewModel.probeMessage.collectAsState()

    var filter by remember { mutableStateOf(ProblemFilter.ALL) }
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

        // Section 2: Context Simulator & K10 Hysteresis Visualizer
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
                        5_000L to mod, 5_000L to base,
                        5_000L to mod, 5_000L to base,
                        5_000L to mod, 5_000L to base,
                    )
                )
            },
            onRunS6 = {
                val normal = simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST)
                val critical = simulatedSnapshot(MemoryPressure.CRITICAL, LinkQuality.FAST)
                viewModel.controller.runSimulatedSequence(
                    listOf(
                        5_000L to normal, 5_000L to normal, 5_000L to normal,
                        5_000L to critical,
                        5_000L to normal, 5_000L to normal, 25_000L to normal,
                    )
                )
            },
            onClearInjection = viewModel.controller::clearInjection,
        )

        // Section 3: 3 Core Problems — 10 User-Witnessable Techniques (K1–K10)
        val allTechniques = build10Techniques(
            variant = viewModel.variant,
            policy = policy,
            diagnostics = diagnostics,
            stats = stats,
            viewModel = viewModel,
        )
        val filtered = if (filter == ProblemFilter.ALL) allTechniques else allTechniques.filter { it.problem == filter }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "3 Vấn đề cốt lõi — 10 Kỹ thuật tối ưu (K1–K10)",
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
                ProblemFilter.entries.forEach { tab ->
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
            filtered.forEach { technique ->
                TechniqueCard(technique = technique, busyId = probeBusy)
            }
        }

        // Section 4: 5-Mode Comparison Table & Lab Utilities
        FiveModeComparisonCard(variant = viewModel.variant, mode = policy.mode)

        LabActionsCard(
            hudEnabled = hudEnabled,
            demoSlow3g = demoSlow3g,
            automatedRun = viewModel.automatedRun,
            onToggleHud = viewModel::toggleHud,
            onToggleDemo3g = viewModel::toggleDemoSlow3g,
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
                                Variant.V1 -> "V1\nGốc (0/10)"
                                Variant.V2 -> "V2\nTĩnh (9/10)"
                                Variant.V3 -> "V3\nThích ứng"
                            },
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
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
                    val bmpLabel = when {
                        !policy.optimized -> "ARGB_8888"
                        policy.mode == Mode.ECO -> "RGB_565"
                        else -> "HARDWARE"
                    }
                    val reqLabel = if (policy.optimized) "${policy.maxConcurrentRequests}" else "∞"
                    Text(
                        text = "Ảnh ${policy.imageWidth}px ($bmpLabel) · Page ${policy.pageSize} · Cache $cacheLabel · Pre ${policy.prefetchCount} · Gate $reqLabel · Anim ${policy.animationLevel} · Sync ${policy.syncMinutes}p",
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
                Text("2. Ngữ cảnh & Chống dao động (K10)", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (showFineControls) "Ẩn tùy chỉnh ▲" else "Tùy chỉnh chi tiết ▼",
                    style = MaterialTheme.typography.labelMedium,
                    color = EditorialColors.VnBurgundy,
                    modifier = Modifier.clickable(onClick = onToggleFineControls),
                )
            }

            if (variant != Variant.V3) {
                Surface(shape = RoundedCornerShape(8.dp), color = EditorialColors.NeutralBadgeBg) {
                    Text(
                        text = "Bạn đang ở ${variant.name}: K10 đang TẮT. Bật Battery Saver thật hay tiêm ngữ cảnh sẽ không đổi cấu hình — hãy chuyển sang V3 để thấy tự động chuyển đổi!",
                        style = MaterialTheme.typography.labelSmall,
                        color = EditorialColors.InkSecondary,
                        modifier = Modifier.fillMaxWidth().padding(9.dp),
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PresetChip("Normal (Perf)") { onInject(simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST, battery = 80)) }
                PresetChip("RAM Moderate") { onInject(simulatedSnapshot(MemoryPressure.MODERATE, LinkQuality.FAST, battery = 80)) }
                PresetChip("RAM Critical", highlight = EditorialColors.BaselineRed) {
                    onInject(simulatedSnapshot(MemoryPressure.CRITICAL, LinkQuality.FAST, battery = 80))
                }
                PresetChip("Pin 15%", highlight = EditorialColors.EcoOrange) {
                    onInject(simulatedSnapshot(MemoryPressure.NORMAL, LinkQuality.FAST, battery = 15))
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

            val (_, modeInk) = modeColors(policy.mode)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = EditorialColors.PaperCanvas,
                border = BorderStroke(1.dp, EditorialColors.Hairline),
            ) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Bộ lọc Hysteresis & Cooldown 30s", style = MaterialTheme.typography.labelMedium)
                        Text("Eval: ${"%.3f".format(diagnostics.lastEvalDurationMs)} ms", style = MaterialTheme.typography.labelSmall, color = EditorialColors.InkMuted)
                    }
                    Text(diagnostics.lastDecisionSummary, style = MaterialTheme.typography.bodySmall, color = modeInk, fontWeight = FontWeight.Medium)
                    if (variant == Variant.V3) {
                        val sampleProgress = if (diagnostics.requiredSamples > 0) {
                            (diagnostics.consecutiveSamples.toFloat() / diagnostics.requiredSamples.toFloat()).coerceIn(0f, 1f)
                        } else 1f
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (diagnostics.pendingMode != null)
                                    "Xác nhận → ${diagnostics.pendingMode}: ${diagnostics.consecutiveSamples}/${diagnostics.requiredSamples}"
                                else "Ổn định tại ${diagnostics.currentMode}",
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
                        Text(
                            text = if (cooldownSec > 0) "Cooldown nâng cấp còn: ${cooldownSec}s / 30s" else "Cooldown 30s: Sẵn sàng nâng cấp",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (cooldownSec > 0) EditorialColors.EcoOrange else EditorialColors.PerformanceGreen,
                        )
                        LinearProgressIndicator(
                            progress = { cooldownRatio },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                            color = if (cooldownSec > 0) EditorialColors.EcoOrange else EditorialColors.PerformanceGreen,
                            trackColor = Color.White,
                        )
                        if (diagnostics.recoveryBlockedReason != null) {
                            Text("Giữ mode: ${diagnostics.recoveryBlockedReason}", style = MaterialTheme.typography.labelSmall, color = EditorialColors.BaselineRed)
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(onClick = { onStep(5_000L) }, enabled = !sequenceRunning) { Text("+1 mẫu (+5s)", fontSize = 11.sp) }
                        OutlinedButton(onClick = { onStep(30_000L) }, enabled = !sequenceRunning) { Text("+30s cooldown", fontSize = 11.sp) }
                        OutlinedButton(onClick = onRunOscillation, enabled = !sequenceRunning) { Text("Dao động 69–71%", fontSize = 11.sp) }
                        OutlinedButton(onClick = onRunS6, enabled = !sequenceRunning) { Text("Chuỗi S6", fontSize = 11.sp) }
                        OutlinedButton(onClick = onClearInjection, enabled = source == "simulated") { Text("Cảm biến thật", fontSize = 11.sp) }
                    }
                }
            }

            if (history.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Nhật ký chuyển chế độ:", style = MaterialTheme.typography.labelMedium)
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
                MemoryPressure.entries.forEach { m -> SelectableMiniChip(m.name, mem == m) { mem = m; push() } }
            }
            Text("Mức pin: ${battery.roundToInt()}%", style = MaterialTheme.typography.labelSmall)
            Slider(value = battery, onValueChange = { battery = it }, onValueChangeFinished = { push() }, valueRange = 5f..100f)
            Text("Nhiệt độ:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Thermal.entries.forEach { t -> SelectableMiniChip(t.name, thermal == t) { thermal = t; push() } }
            }
            Text("Mạng:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LinkQuality.entries.forEach { l -> SelectableMiniChip(l.name, link == l) { link = l; push() } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Power Save:", style = MaterialTheme.typography.labelSmall)
                    Switch(checked = powerSave, onCheckedChange = { powerSave = it; push() })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Metered 4G:", style = MaterialTheme.typography.labelSmall)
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
private fun TechniqueCard(technique: TechniqueCardModel, busyId: String?) {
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
                    Surface(shape = RoundedCornerShape(6.dp), color = EditorialColors.VnBurgundySoft) {
                        Text(
                            text = technique.id,
                            color = EditorialColors.VnBurgundy,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    Text(technique.name, style = MaterialTheme.typography.titleSmall)
                }
                Surface(shape = RoundedCornerShape(999.dp), color = technique.status.bg) {
                    Text(
                        text = technique.status.label,
                        color = technique.status.ink,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Text(technique.configVsV1, style = MaterialTheme.typography.bodySmall, color = EditorialColors.InkSecondary)
            Text("Đo trực tiếp: ${technique.liveMetric}", style = MaterialTheme.typography.labelSmall, color = EditorialColors.InkPrimary, fontWeight = FontWeight.Medium)
            if (technique.probeResult != null) {
                Surface(shape = RoundedCornerShape(6.dp), color = EditorialColors.PerformanceSoft) {
                    Text(
                        text = technique.probeResult,
                        style = MaterialTheme.typography.labelSmall,
                        color = EditorialColors.PerformanceGreen,
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                    )
                }
            }
            if (technique.probes.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    technique.probes.forEach { probe ->
                        val running = busyId == probe.id
                        OutlinedButton(
                            onClick = probe.onClick,
                            enabled = busyId == null,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(if (running) "Đang chạy..." else probe.label, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

private fun build10Techniques(
    variant: Variant,
    policy: Policy,
    diagnostics: EngineDiagnostics,
    stats: OptimizationLiveStats,
    viewModel: AppViewModel,
): List<TechniqueCardModel> {
    val opt = policy.optimized
    val isV3 = variant == Variant.V3
    val cacheBudgetLabel = if (policy.memoryCacheBytes > 0) "${policy.memoryCacheBytes / (1024 * 1024)} MiB" else "Mặc định"
    val httpHitStr = stats.httpCacheHitPct?.let { "$it%" } ?: "Chưa có mẫu"
    val deferredCount = stats.componentInits.values.count { it.mode == ComponentInitMode.DEFERRED }
    val onDemandCount = stats.componentInits.values.count { it.mode == ComponentInitMode.ON_DEMAND }
    val wm = stats.workManagerStatus
    val datasetStr = stats.datasetMeta?.let {
        "TB server: 360px=${formatBytes(it.avgBytes360)} · 720px=${formatBytes(it.avgBytes720)} · 1080px=${formatBytes(it.avgBytes1080)}"
    } ?: "Đang đọc metadata server..."

    val k5ProbeText = buildList {
        stats.etagProbe?.let { e ->
            add("ETag: Lần 1 ${e.firstSource} (${formatBytes(e.firstBytes)}) → Lần 2 ${e.secondSource} (${formatBytes(e.secondBytes)})")
        }
        stats.dedupProbe?.let { d ->
            add("Dedup: 8 yêu cầu đồng thời → ${d.actualNetworkCalls} gọi mạng · Gộp ${d.coalescedCount} (${d.elapsedMs}ms)")
        }
    }.takeIf { it.isNotEmpty() }?.joinToString("\n")

    return listOf(
        // --- Vấn đề 1: Mượt & Tốc độ hiển thị (K1–K3) ---
        TechniqueCardModel(
            id = "K1",
            problem = ProblemFilter.SMOOTH,
            name = "Phân trang cửa sổ trượt (Paging 3)",
            status = when {
                !opt -> MethodStatus.OFF
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            configVsV1 = if (opt) "Paging 3 cửa sổ trượt · pageSize=${policy.pageSize} (V1: nạp Eager 100/lần tới 10.000 bài)" else "V1 Gốc: Nạp tuần tự toàn bộ 10.000 bài vào danh sách RAM",
            liveMetric = "Bài đang giữ trong RAM: ${stats.loadedItemsCount} · Số trang đã gọi: ${stats.pagesFetched}",
        ),
        TechniqueCardModel(
            id = "K2",
            problem = ProblemFilter.SMOOTH,
            name = "Khung xương Shimmer + Prefetch theo cuộn",
            status = when {
                !opt -> MethodStatus.OFF
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            configVsV1 = if (opt) "Shimmer mượt khi chờ ảnh + tải trước ${policy.prefetchCount} ảnh kế tiếp, tự hủy khi đổi hướng (V1: nền tĩnh, prefetch=0)" else "V1 Gốc: Khung xám tĩnh, tắt hoàn toàn tải trước ảnh",
            liveMetric = "Tải trước: ${stats.prefetchCompleted} · Đã dùng: ${stats.prefetchUsed} · Đã hủy: ${stats.prefetchCancelled} · Lãng phí: ${formatBytes(stats.prefetchWasteBytes)}",
        ),
        TechniqueCardModel(
            id = "K3",
            problem = ProblemFilter.SMOOTH,
            name = "Đồ họa thích ứng 3 mức + Đo FPS/Jank thật",
            status = when {
                !opt -> MethodStatus.OFF
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            configVsV1 = if (opt) "Stable key/contentType + snapshotFlow + Anim ${animationLevelLabel(policy.animationLevel)} (V1: không key, luôn FULL)" else "V1 Gốc: Không key/contentType, đọc scroll trực tiếp, luôn chạy hiệu ứng nặng",
            liveMetric = if (stats.totalMeasuredFrames > 0)
                "${"%.1f".format(stats.frameFps)} FPS · Frame p95: ${"%.1f".format(stats.frameP95Ms)} ms · Jank (>16,7ms): ${"%.1f".format(stats.frameJankPct)}% (${stats.totalMeasuredFrames} frames)"
            else "Cuộn danh sách ở Tin mới để đo trực tiếp FPS & Jank từ Window.FrameMetrics",
        ),

        // --- Vấn đề 2: Tiết kiệm 4G & Mạng yếu (K4–K7) ---
        TechniqueCardModel(
            id = "K4",
            problem = ProblemFilter.NETWORK,
            name = "WebP đa độ phân giải thích ứng (1080/720/360px)",
            status = when {
                !opt -> MethodStatus.OFF
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            configVsV1 = "Đang tải: ${policy.imageWidth}px WebP (V1: luôn 1080px · V2: 720px · V3: 1080/720/360px)",
            liveMetric = "TB phiên này: ${formatBytes(stats.avgWebpBytes)}/ảnh · Tiết kiệm ${formatBytes(stats.webpBaselineBytesSaved)} vs 1080px · $datasetStr",
        ),
        TechniqueCardModel(
            id = "K5",
            problem = ProblemFilter.NETWORK,
            name = "Đệm đĩa HTTP 64M + ETag 304 + Gộp Dedup",
            status = if (opt) MethodStatus.ACTIVE else MethodStatus.OFF,
            configVsV1 = if (opt) "Disk Cache 64 MiB + ETag 304 (0 B) + SharedRequests gộp trùng (V1: no-store, gọi lặp)" else "V1 Gốc: Tắt HTTP cache (no-store) và tắt gộp request trùng",
            liveMetric = "HTTP Hit: $httpHitStr · 304=${stats.http304Count} · Disk=${stats.httpCacheHits} · Dedup gộp=${stats.dedupCoalescedCount} · Net=${formatBytes(stats.networkBodyBytes)}",
            probeResult = k5ProbeText,
            probes = listOf(
                ProbeAction("D4", "Thử ETag 304", viewModel::runEtagDemo),
                ProbeAction("D5", "Bắn 8 request Dedup", viewModel::runDedupDemo),
            ),
        ),
        TechniqueCardModel(
            id = "K6",
            problem = ProblemFilter.NETWORK,
            name = "Priority Concurrency Gate + Hủy prefetch nhường bài",
            status = when {
                !opt -> MethodStatus.OFF
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            configVsV1 = if (opt) "RequestGate giới hạn ${policy.maxConcurrentRequests} luồng + ưu tiên bài người dùng bấm (V1: không gate)" else "V1 Gốc: Bắn song song không kiểm soát hàng đợi, dễ kẹt Head-of-Line",
            liveMetric = "Đang chạy: ${stats.activeRequests}/${if (opt) policy.maxConcurrentRequests else "∞"} · Đỉnh: ${stats.peakActiveRequests} · Chờ max: ${stats.maxQueuedRequests} · Hủy pre nhường: ${stats.preemptedPrefetches}",
            probeResult = stats.concurrencyProbe?.let { c ->
                val lim = if (c.configuredLimit > 0) "${c.configuredLimit}" else "Không gate"
                "Bắn ${c.totalLaunched} ảnh → Đỉnh thực tế: ${c.observedPeakActive} / Giới hạn: $lim · Hàng đợi max: ${c.observedMaxQueued} (${c.elapsedMs}ms)"
            },
            probes = listOf(ProbeAction("D7", "Bắn 10 ảnh kiểm tra Gate", viewModel::runConcurrencyDemo)),
        ),
        TechniqueCardModel(
            id = "K7",
            problem = ProblemFilter.NETWORK,
            name = "Tìm kiếm tức thì chống nháy (Debounce 300ms + Hủy cũ)",
            status = if (opt) MethodStatus.ACTIVE else MethodStatus.OFF,
            configVsV1 = if (opt) "trim → distinct → debounce(300ms) + flatMapLatest hủy truy vấn cũ (V1: 0ms mỗi phím)" else "V1 Gốc: Gửi API ngay sau từng ký tự gõ làm màn hình nháy liên tục",
            liveMetric = "Phím gõ: ${stats.searchKeystrokes} · Request gửi: ${stats.searchRequestsSent} · Đã lọc thừa: ${stats.searchQueriesFiltered} · Đã hủy: ${stats.cancelledRequests}",
        ),

        // --- Vấn đề 3: RAM, Pin & Tự thích ứng (K8–K10) ---
        TechniqueCardModel(
            id = "K8",
            problem = ProblemFilter.RESOURCE,
            name = "Pipeline ảnh tiết kiệm RAM (Sub-sample + Hardware / RGB_565)",
            status = when {
                !opt -> MethodStatus.OFF
                policy.mode == Mode.ECO -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            configVsV1 = when {
                !opt -> "V1 Gốc: Size.ORIGINAL (1080×720) + ARGB_8888 phần mềm (~3 MB RAM/ảnh)"
                policy.mode == Mode.ECO -> "V3 ECO: Sub-sample đúng khung + RGB_565 (2 byte/px → giảm ~20× RAM bitmap so với V1!)"
                else -> "V2/V3: Sub-sample đúng khung + Hardware Bitmap (GraphicBuffer GPU, giảm ~10× RAM)"
            },
            liveMetric = if (stats.lastDecodedWidth > 0)
                "Gần nhất: ${stats.lastBitmapConfig} · decode ${stats.lastDecodedWidth}×${stats.lastDecodedHeight} (~${stats.lastDecodedBitmapKiB} KB RAM bitmap)"
            else "Cuộn Feed để quan sát định dạng Bitmap và dung lượng RAM decode thật",
        ),
        TechniqueCardModel(
            id = "K9",
            problem = ProblemFilter.RESOURCE,
            name = "Thu hồi RAM chủ động (onTrimMemory) + Dynamic LRU + Lazy Init",
            status = when {
                !opt -> MethodStatus.OFF
                isV3 -> MethodStatus.ADAPTIVE
                else -> MethodStatus.ACTIVE
            },
            configVsV1 = if (opt) "Khởi tạo Lazy + LRU $cacheBudgetLabel + chủ động thu hồi cache khi thiếu RAM (V1: Eager, không thu hồi)" else "V1 Gốc: Khởi tạo Eager đồng loạt lúc mở app, không thu hồi cache khi thiếu RAM",
            liveMetric = "Java Heap: ${"%.1f".format(stats.javaHeapUsedMiB)}/${"%.0f".format(stats.javaHeapMaxMiB)} MiB · Native: ${"%.1f".format(stats.nativeHeapMiB)} MiB · LRU: ${formatBytes(stats.memoryCacheUsedBytes)} · Evict: ${stats.memoryTrimEvictions} (${formatBytes(stats.memoryBytesReclaimed)}) · Startup: ${"%.1f".format(stats.startupInitMs)}ms (Def=$deferredCount/OnDemand=$onDemandCount)",
            probes = listOf(ProbeAction("K9_TRIM", "Giả lập áp lực RAM (onTrimMemory)", viewModel::triggerMemoryTrimDemo)),
        ),
        TechniqueCardModel(
            id = "K10",
            problem = ProblemFilter.RESOURCE,
            name = "Điều phối thích ứng ngữ cảnh + Hysteresis + Power WorkManager",
            status = if (isV3) MethodStatus.ADAPTIVE else MethodStatus.OFF,
            configVsV1 = if (isV3) "BẬT: Phản ứng 0ms với Battery Saver thật, Hysteresis 2/3 + Cooldown 30s, WorkManager ${policy.syncMinutes}p (${wm.constraintsLabel})" else "${variant.name}: TẮT điều phối thích ứng ngữ cảnh (WorkManager ${policy.syncMinutes}p · ${wm.constraintsLabel})",
            liveMetric = "Mode: ${policy.mode} · Đổi: ${diagnostics.modeSwitches} · Chặn dao động: ${diagnostics.suppressedOscillations} · Lịch Sync: ${wm.uniqueWorkCount} (${wm.state})",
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
        listOf("Bitmap", "8888", "HW", "HW", "HW", "565"),
        listOf("Paging", "Eager", "20", "40", "20", "10"),
        listOf("RAM LRU", "Def", "32M", "64M", "32M", "16M"),
        listOf("Prefetch", "0", "4", "10", "4", "0"),
        listOf("Gate Req", "∞", "4", "6", "4", "2"),
        listOf("Animation", "FULL", "RED", "FULL", "RED", "OFF"),
        listOf("Sync Pin", "15p", "30+P", "15+P", "30+P", "60+W"),
        listOf("Thích ứng", "Tắt", "Tắt", "Bật", "Bật", "Bật"),
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, EditorialColors.Hairline),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("3. Bảng đối chiếu 5 chế độ (cột đang chạy tô nổi)", style = MaterialTheme.typography.titleMedium)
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
    demoSlow3g: Boolean,
    automatedRun: Boolean,
    onToggleHud: () -> Unit,
    onToggleDemo3g: () -> Unit,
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
            Text("4. Công cụ Demo & Xuất dữ liệu", style = MaterialTheme.typography.titleMedium)
            if (!automatedRun) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Mô phỏng mạng 3G yếu (~800 Kbps · 220ms)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text("Giúp thấy rõ bằng mắt sự khác biệt tải ảnh 1080 vs 360px, Shimmer, Cache & Search", style = MaterialTheme.typography.labelSmall, color = EditorialColors.InkMuted)
                    }
                    Switch(checked = demoSlow3g, onCheckedChange = { onToggleDemo3g() })
                }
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
        if (old.mode != next.mode && (old.mode == Mode.ECO || next.mode == Mode.ECO)) {
            val oldBmp = if (old.mode == Mode.ECO) "RGB_565" else "HARDWARE"
            val newBmp = if (next.mode == Mode.ECO) "RGB_565" else "HARDWARE"
            add("Bitmap: $oldBmp→$newBmp")
        }
        if (old.pageSize != next.pageSize) add("Page: ${old.pageSize}→${next.pageSize}")
        if (old.memoryCacheBytes != next.memoryCacheBytes) {
            add("Cache: ${old.memoryCacheBytes / (1024 * 1024)}→${next.memoryCacheBytes / (1024 * 1024)}MiB")
        }
        if (old.prefetchCount != next.prefetchCount) add("Prefetch: ${old.prefetchCount}→${next.prefetchCount}")
        if (old.maxConcurrentRequests != next.maxConcurrentRequests) add("Gate: ${old.maxConcurrentRequests}→${next.maxConcurrentRequests}")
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
