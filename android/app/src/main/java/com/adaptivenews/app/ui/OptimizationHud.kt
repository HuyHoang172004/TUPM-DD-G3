package com.adaptivenews.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adaptivenews.app.core.contract.AnimationLevel
import com.adaptivenews.app.core.contract.EngineDiagnostics
import com.adaptivenews.app.core.contract.Mode
import com.adaptivenews.app.core.contract.Policy
import com.adaptivenews.app.core.contract.Variant
import com.adaptivenews.app.telemetry.ComponentInitMode
import com.adaptivenews.app.telemetry.ImageLoadInfo
import com.adaptivenews.app.telemetry.OptimizationLiveStats

// 3 Core Problems — 10 User-Witnessable Techniques (K1–K10)
private val HUD_METHOD_OPTIONS = listOf(
    "ALL" to "Tổng quan",
    "K1" to "K1 Paging",
    "K2" to "K2 Shimmer/Pre",
    "K3" to "K3 FPS/Anim",
    "K4" to "K4 WebP",
    "K5" to "K5 Cache/304",
    "K6" to "K6 Gate",
    "K7" to "K7 Search",
    "K8" to "K8 Bitmap/565",
    "K9" to "K9 RAM/Trim",
    "K10" to "K10 Thích ứng",
)

private data class HudChipData(
    val text: String,
    val bg: Color = Color.White,
    val ink: Color = EditorialColors.InkPrimary,
)

@Composable
fun EditorialModeTopBar(
    variant: Variant,
    policy: Policy,
    diagnostics: EngineDiagnostics,
    stats: OptimizationLiveStats,
    hudEnabled: Boolean,
    demoSlow3g: Boolean = false,
    automatedRun: Boolean,
    selectedMethod: String = "ALL",
    onSelectMethod: (String) -> Unit = {},
    onToggleHud: () -> Unit,
    onToggleDemo3g: () -> Unit = {},
    onOpenLab: () -> Unit,
) {
    val (rawBg, rawInk) = modeColors(policy.mode)
    val badgeBg by animateColorAsState(
        targetValue = rawBg,
        animationSpec = tween(if (policy.animationLevel == AnimationLevel.OFF) 0 else 250),
        label = "mode_bg"
    )
    val badgeInk by animateColorAsState(
        targetValue = rawInk,
        animationSpec = tween(if (policy.animationLevel == AnimationLevel.OFF) 0 else 250),
        label = "mode_ink"
    )

    Column(Modifier.fillMaxWidth().background(EditorialColors.PaperWhite)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Adaptive",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp,
                        color = EditorialColors.VnBurgundy,
                    )
                    Text(
                        text = "News",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = EditorialColors.InkPrimary,
                    )
                }
                Text(
                    text = "${variant.name} · ${policy.mode} · ${reasonDisplayVi(policy.reason)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EditorialColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeBg,
                    border = BorderStroke(1.dp, badgeInk.copy(alpha = 0.35f)),
                    modifier = Modifier.clickable(onClick = onOpenLab),
                ) {
                    Text(
                        text = "${variant.name}·${policy.mode.name.take(4)}",
                        color = badgeInk,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                if (!automatedRun) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (demoSlow3g) EditorialColors.EcoOrange else EditorialColors.NeutralBadgeBg,
                        modifier = Modifier.clickable(onClick = onToggleDemo3g),
                    ) {
                        Text(
                            text = if (demoSlow3g) "3G: BẬT" else "3G: TẮT",
                            color = if (demoSlow3g) Color.White else EditorialColors.InkSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (hudEnabled) EditorialColors.VnBurgundy else EditorialColors.NeutralBadgeBg,
                        modifier = Modifier.clickable(onClick = onToggleHud),
                    ) {
                        Text(
                            text = if (hudEnabled) "HUD" else "HUD Tắt",
                            color = if (hudEnabled) Color.White else EditorialColors.InkSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        if (hudEnabled && !automatedRun) {
            LiveTelemetryStrip(
                variant = variant,
                policy = policy,
                diagnostics = diagnostics,
                stats = stats,
                demoSlow3g = demoSlow3g,
                selectedMethod = selectedMethod,
                onSelectMethod = onSelectMethod,
                onOpenLab = onOpenLab,
            )
        }
        HorizontalDivider(color = EditorialColors.Hairline, thickness = 1.dp)
    }
}

@Composable
private fun LiveTelemetryStrip(
    variant: Variant,
    policy: Policy,
    diagnostics: EngineDiagnostics,
    stats: OptimizationLiveStats,
    demoSlow3g: Boolean,
    selectedMethod: String,
    onSelectMethod: (String) -> Unit,
    onOpenLab: () -> Unit,
) {
    val (stripBg, accentInk) = modeColors(policy.mode)
    Column(
        Modifier
            .fillMaxWidth()
            .background(stripBg.copy(alpha = 0.72f))
            .padding(vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Row 1: Compact K1–K10 selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HUD_METHOD_OPTIONS.forEach { (code, label) ->
                val isSelected = selectedMethod == code
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isSelected) EditorialColors.VnBurgundy else Color.White.copy(alpha = 0.92f),
                    border = BorderStroke(
                        0.75.dp,
                        if (isSelected) EditorialColors.VnBurgundy else EditorialColors.Hairline,
                    ),
                    modifier = Modifier.clickable { onSelectMethod(code) },
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) Color.White else EditorialColors.InkSecondary,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }

        // Row 2: Minimal report-ready metrics for selected technique
        val chips = buildMethodHudChips(selectedMethod, variant, policy, diagnostics, stats, demoSlow3g, accentInk)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .clickable(onClick = onOpenLab)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            chips.forEach { chip ->
                HudPill(text = chip.text, bg = chip.bg, ink = chip.ink)
            }
        }

        if (variant == Variant.V3 && (diagnostics.pendingMode != null || diagnostics.recoveryBlockedReason != null)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenLab)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "K10: ${diagnostics.lastDecisionSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentInk,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (diagnostics.requiredSamples > 0) {
                    val progress = (diagnostics.consecutiveSamples.toFloat() / diagnostics.requiredSamples.toFloat())
                        .coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.width(64.dp).height(5.dp).clip(RoundedCornerShape(99.dp)),
                        color = accentInk,
                        trackColor = Color.White,
                    )
                }
            }
        }
    }
}

private fun buildMethodHudChips(
    code: String,
    variant: Variant,
    policy: Policy,
    diagnostics: EngineDiagnostics,
    stats: OptimizationLiveStats,
    demoSlow3g: Boolean,
    accentInk: Color,
): List<HudChipData> {
    val opt = policy.optimized
    val isV3 = variant == Variant.V3
    val onChip = HudChipData("BẬT", EditorialColors.PerformanceGreen, Color.White)
    val offChip = HudChipData("TẮT", EditorialColors.BaselineRed, Color.White)
    val adaptiveChip = HudChipData("THÍCH ỨNG", EditorialColors.BalancedBlue, Color.White)
    val bmpMode = when {
        !opt -> "ARGB_8888 (4B/px)"
        policy.mode == Mode.ECO -> "RGB_565 (2B/px)"
        else -> "HARDWARE"
    }

    return when (code) {
        "K1" -> listOf(
            if (isV3) adaptiveChip else if (opt) onChip else offChip,
            HudChipData(if (opt) "Paging ${policy.pageSize}/trang" else "Eager 100/lần", Color.White, accentInk),
            HudChipData("Trong RAM: ${stats.loadedItemsCount} bài"),
            HudChipData("Trang gọi: ${stats.pagesFetched}"),
        )
        "K2" -> listOf(
            if (!opt) offChip else if (isV3) adaptiveChip else onChip,
            HudChipData(if (opt && policy.animationLevel != AnimationLevel.OFF) "Shimmer: BẬT" else "Shimmer: TẮT", Color.White, accentInk),
            HudChipData("Prefetch: ${policy.prefetchCount} ảnh (Dùng ${stats.prefetchUsed})"),
            HudChipData("Hủy: ${stats.prefetchCancelled}"),
        )
        "K3" -> {
            val fpsText = if (stats.totalMeasuredFrames > 0) "${"%.0f".format(stats.frameFps)} FPS" else "Cuộn để đo"
            val p95Text = if (stats.totalMeasuredFrames > 0) "p95: ${"%.1f".format(stats.frameP95Ms)}ms" else "p95: —"
            val jankColor = if (stats.frameJankPct > 10.0) EditorialColors.BaselineRed else EditorialColors.PerformanceGreen
            listOf(
                if (isV3) adaptiveChip else if (opt) onChip else offChip,
                HudChipData(fpsText, Color.White, jankColor),
                HudChipData("$p95Text · Jank ${"%.1f".format(stats.frameJankPct)}%"),
                HudChipData("Anim: ${policy.animationLevel}"),
            )
        }
        "K4" -> listOf(
            if (policy.imageWidth < 1080) onChip else if (isV3) adaptiveChip else offChip,
            HudChipData("${policy.imageWidth}px WebP", Color.White, accentInk),
            HudChipData("TB: ${formatBytes(stats.avgWebpBytes)}/ảnh"),
            HudChipData("Tiết kiệm: ${formatBytes(stats.webpBaselineBytesSaved)}"),
        )
        "K5" -> listOf(
            if (opt) onChip else offChip,
            HudChipData("HTTP Hit: ${stats.httpCacheHitPct?.let { "$it%" } ?: "—"} · 304: ${stats.http304Count}", Color.White, accentInk),
            HudChipData("Dedup: ${stats.dedupCoalescedCount}/${stats.dedupTotalCalls}"),
            HudChipData("Net: ${formatBytes(stats.networkBodyBytes)}"),
        )
        "K6" -> listOf(
            if (isV3) adaptiveChip else if (opt) onChip else offChip,
            HudChipData("Gate: ${stats.activeRequests}/${if (opt) policy.maxConcurrentRequests else "∞"}", Color.White, accentInk),
            HudChipData("Đỉnh: ${stats.peakActiveRequests} · Chờ max: ${stats.maxQueuedRequests}"),
            HudChipData("Hủy pre nhường: ${stats.preemptedPrefetches}"),
        )
        "K7" -> listOf(
            if (opt) onChip else offChip,
            HudChipData(if (opt) "Debounce 300ms" else "0ms (mỗi phím)", Color.White, accentInk),
            HudChipData("Phím: ${stats.searchKeystrokes} · Gửi: ${stats.searchRequestsSent}"),
            HudChipData("Lọc thừa: ${stats.searchQueriesFiltered} · Hủy: ${stats.cancelledRequests}"),
        )
        "K8" -> listOf(
            if (opt) (if (policy.mode == Mode.ECO) adaptiveChip else onChip) else offChip,
            HudChipData(bmpMode, Color.White, accentInk),
            HudChipData(
                if (stats.lastDecodedWidth > 0) "Decode: ${stats.lastDecodedWidth}×${stats.lastDecodedHeight}"
                else if (opt) "Sub-sample khung" else "Size.ORIGINAL"
            ),
            HudChipData("Bitmap: ~${stats.lastDecodedBitmapKiB} KB"),
        )
        "K9" -> {
            val budget = if (policy.memoryCacheBytes > 0) "${policy.memoryCacheBytes / (1024 * 1024)}M" else "Def"
            val deferred = stats.componentInits.values.count { it.mode == ComponentInitMode.DEFERRED }
            listOf(
                if (isV3) adaptiveChip else if (opt) onChip else offChip,
                HudChipData("Heap: ${"%.0f".format(stats.javaHeapUsedMiB)}/${"%.0f".format(stats.javaHeapMaxMiB)}MB · LRU ${formatBytes(stats.memoryCacheUsedBytes)}/$budget", Color.White, accentInk),
                HudChipData("Evict: ${stats.memoryTrimEvictions} (${formatBytes(stats.memoryBytesReclaimed)})"),
                HudChipData("Start: ${"%.1f".format(stats.startupInitMs)}ms (Def:$deferred)"),
            )
        }
        "K10" -> listOf(
            if (isV3) adaptiveChip else offChip,
            HudChipData("${policy.mode} · ${reasonDisplayVi(policy.reason)}", Color.White, accentInk),
            HudChipData("Đổi: ${diagnostics.modeSwitches} · Chặn: ${diagnostics.suppressedOscillations} · CD: ${(diagnostics.cooldownRemainingMs + 999L) / 1000L}s"),
            HudChipData("Sync: ${policy.syncMinutes}p (${stats.workManagerStatus.constraintsLabel})"),
        )
        else -> buildList {
            if (demoSlow3g) add(HudChipData("MẠNG 3G YẾU (800Kbps)", EditorialColors.EcoOrange, Color.White))
            if (!policy.allowNetwork) add(HudChipData("OFFLINE", EditorialColors.BaselineRed, Color.White))
            diagnostics.networkConstraints.filter { !it.startsWith("OFFLINE") }.forEach { tag ->
                add(HudChipData(tag.substringBefore(" "), EditorialColors.EcoOrange, Color.White))
            }
            if (stats.totalMeasuredFrames > 0) {
                add(HudChipData("K3 ${"%.0f".format(stats.frameFps)}FPS · p95 ${"%.0f".format(stats.frameP95Ms)}ms", Color.White, accentInk))
            }
            add(HudChipData("K4/K8 ${policy.imageWidth}px · ${if (!opt) "8888" else if (policy.mode == Mode.ECO) "565" else "HW"}"))
            add(HudChipData("K1 ${if (opt) "Page ${policy.pageSize}" else "Eager"} (${stats.loadedItemsCount})"))
            add(HudChipData("K5 Net ${formatBytes(stats.networkBodyBytes)} · 304:${stats.http304Count}"))
            add(HudChipData("K9 Heap ${"%.0f".format(stats.javaHeapUsedMiB)}MB · Evict:${stats.memoryTrimEvictions}"))
        }
    }
}

@Composable
private fun HudPill(text: String, bg: Color, ink: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(0.5.dp, EditorialColors.Hairline),
    ) {
        Text(
            text = text,
            color = ink,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun ImageMetricsBadge(
    requestedWidth: Int,
    info: ImageLoadInfo?,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
) {
    val srcTag = when (info?.dataSource) {
        "MEMORY_CACHE" -> "MEM"
        "DISK" -> "DISK"
        "NETWORK" -> "NET"
        else -> ""
    }
    val bmpShort = when (info?.bitmapConfig) {
        "RGB_565" -> "565"
        "HARDWARE" -> "HW"
        else -> "8888"
    }
    val sizePart = if (info != null && info.bytes > 0) "·${formatBytes(info.bytes)}" else ""
    val savePart = if (!compact && info != null && info.savingsPctVs1080 > 0) " (-${info.savingsPctVs1080}%)" else ""
    val decPart = if (info != null && info.decodedWidth > 0) {
        if (compact) "\n$bmpShort ${info.decodedWidth}×${info.decodedHeight}"
        else " · $bmpShort ${info.decodedWidth}×${info.decodedHeight} (~${info.estimatedBitmapKiB}KB RAM)"
    } else ""
    val preTag = if (info?.fromPrefetch == true) "·PRE" else ""
    val text = "${requestedWidth}px$sizePart$savePart${if (srcTag.isNotEmpty()) "·$srcTag" else ""}$preTag$decPart"

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.74f))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = if (compact) 9.sp else 10.sp,
            lineHeight = if (compact) 11.sp else 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
fun SearchDiagnosticsBanner(
    variant: Variant,
    stats: OptimizationLiveStats,
) {
    val active = variant != Variant.V1
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(8.dp),
        color = if (active) EditorialColors.PerformanceSoft else EditorialColors.BaselineSoft,
        border = BorderStroke(1.dp, if (active) EditorialColors.PerformanceGreen.copy(0.3f) else EditorialColors.BaselineRed.copy(0.3f)),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = if (active) "K7 BẬT: Debounce 300ms + Distinct + Hủy truy vấn cũ"
                else "K7 TẮT (V1 Baseline): Gửi request ngay mỗi ký tự gõ (0ms debounce)",
                style = MaterialTheme.typography.labelMedium,
                color = if (active) EditorialColors.PerformanceGreen else EditorialColors.BaselineRed,
            )
            Text(
                text = "Phím đã gõ: ${stats.searchKeystrokes}  ·  Request gửi: ${stats.searchRequestsSent}  ·  Đã lọc thừa: ${stats.searchQueriesFiltered}  ·  Đã hủy: ${stats.cancelledRequests}",
                style = MaterialTheme.typography.labelSmall,
                color = EditorialColors.InkPrimary,
            )
        }
    }
}

@Composable
fun SavedDiagnosticsBanner(
    stats: OptimizationLiveStats,
    savedCount: Int,
    allowNetwork: Boolean,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(8.dp),
        color = EditorialColors.BalancedSoft,
        border = BorderStroke(1.dp, EditorialColors.BalancedBlue.copy(alpha = 0.3f)),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Room Offline Storage · Composite Index (publishedAt, id)",
                    style = MaterialTheme.typography.labelMedium,
                    color = EditorialColors.BalancedBlue,
                )
                HudPill(
                    text = if (allowNetwork) "OFFLINE READY" else "ĐANG ĐỌC OFFLINE",
                    bg = EditorialColors.PerformanceGreen,
                    ink = Color.White,
                )
            }
            Text(
                text = "Bài đã lưu: $savedCount  ·  Truy vấn gần nhất: ${"%.2f".format(stats.roomLastQueryMs)} ms",
                style = MaterialTheme.typography.labelSmall,
                color = EditorialColors.InkPrimary,
            )
        }
    }
}
