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
import androidx.compose.foundation.layout.Spacer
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
import com.adaptivenews.app.core.contract.Policy
import com.adaptivenews.app.core.contract.Variant
import com.adaptivenews.app.telemetry.ImageLoadInfo
import com.adaptivenews.app.telemetry.OptimizationLiveStats

@Composable
fun EditorialModeTopBar(
    variant: Variant,
    policy: Policy,
    diagnostics: EngineDiagnostics,
    stats: OptimizationLiveStats,
    hudEnabled: Boolean,
    automatedRun: Boolean,
    onToggleHud: () -> Unit,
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Adaptive",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        color = EditorialColors.VnBurgundy,
                    )
                    Text(
                        text = "News",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeBg,
                    border = BorderStroke(1.dp, badgeInk.copy(alpha = 0.35f)),
                    modifier = Modifier.clickable(onClick = onOpenLab),
                ) {
                    Text(
                        text = "${variant.name} · ${policy.mode.name}",
                        color = badgeInk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                if (!automatedRun) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (hudEnabled) EditorialColors.VnBurgundy else EditorialColors.NeutralBadgeBg,
                        modifier = Modifier.clickable(onClick = onToggleHud),
                    ) {
                        Text(
                            text = if (hudEnabled) "HUD: BẬT" else "HUD: TẮT",
                            color = if (hudEnabled) Color.White else EditorialColors.InkSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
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
    onOpenLab: () -> Unit,
) {
    val (stripBg, accentInk) = modeColors(policy.mode)
    Column(
        Modifier
            .fillMaxWidth()
            .background(stripBg.copy(alpha = 0.72f))
            .clickable(onClick = onOpenLab)
            .padding(vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!policy.allowNetwork) {
                HudPill("OFFLINE", EditorialColors.BaselineRed, Color.White)
            }
            diagnostics.networkConstraints.filter { !it.startsWith("OFFLINE") }.forEach { tag ->
                HudPill(tag.substringBefore(" "), EditorialColors.EcoOrange, Color.White)
            }
            HudPill(
                text = "D10 Ảnh ${policy.imageWidth}px·WebP",
                bg = Color.White,
                ink = accentInk,
            )
            val cacheBudget = if (policy.memoryCacheBytes > 0) "${policy.memoryCacheBytes / (1024 * 1024)}MB" else "Mặc định"
            val memHitText = stats.memoryCacheHitPct?.let { " · Hit $it%" } ?: ""
            HudPill(
                text = "U4 RAM Cache $cacheBudget$memHitText",
                bg = Color.White,
                ink = EditorialColors.InkPrimary,
            )
            val feedMode = if (variant == Variant.V1) "Eager (${stats.loadedItemsCount})" else "Paging ${policy.pageSize} (${stats.loadedItemsCount})"
            HudPill(
                text = "D1 $feedMode",
                bg = Color.White,
                ink = EditorialColors.InkPrimary,
            )
            HudPill(
                text = "D4 Net ${formatBytes(stats.networkBodyBytes)} · 304:${stats.http304Count}",
                bg = Color.White,
                ink = EditorialColors.InkPrimary,
            )
            val limitLabel = if (policy.optimized) "${policy.maxConcurrentRequests}" else "∞"
            HudPill(
                text = "D6/D7 Prefetch ${policy.prefetchCount} · Req ${stats.activeRequests}/$limitLabel",
                bg = Color.White,
                ink = EditorialColors.InkPrimary,
            )
            HudPill(
                text = "U5 Anim ${policy.animationLevel.name}",
                bg = Color.White,
                ink = EditorialColors.InkPrimary,
            )
        }

        // Inline A2 Hysteresis / Cooldown progress notice whenever V3 is holding/transitioning
        if (variant == Variant.V3 && (diagnostics.pendingMode != null || diagnostics.recoveryBlockedReason != null)) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "A2: ${diagnostics.lastDecisionSummary}",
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
    val sizePart = if (info != null && info.bytes > 0) "·${formatBytes(info.bytes)}" else ""
    val savePart = if (!compact && info != null && info.savingsPctVs1080 > 0) " (-${info.savingsPctVs1080}%)" else ""
    val decPart = if (info != null && info.decodedWidth > 0) {
        if (compact) "\ndec ${info.decodedWidth}×${info.decodedHeight}" else " · dec ${info.decodedWidth}×${info.decodedHeight} (~${info.estimatedBitmapKiB}KB RAM)"
    } else ""
    val preTag = if (info?.fromPrefetch == true) "·PRE" else ""
    val text = "${requestedWidth}px$sizePart$savePart${if (srcTag.isNotEmpty()) "·$srcTag" else ""}$preTag$decPart"

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.72f))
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
                text = if (active) "D3 & D8 BẬT: Debounce 300ms + Distinct + Hủy truy vấn cũ"
                else "D3 TẮT (V1 Baseline): Gửi request ngay mỗi ký tự gõ (0ms debounce)",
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
                    text = "D2 Room Composite Index (publishedAt, id)",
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
            Text(
                text = "EXPLAIN: ${stats.roomQueryPlan}",
                style = MaterialTheme.typography.labelSmall,
                color = EditorialColors.InkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
