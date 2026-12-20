package com.adaptivenews.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.adaptivenews.app.core.contract.AnimationLevel
import com.adaptivenews.app.core.contract.Mode
import com.adaptivenews.app.core.contract.Variant
import java.util.Locale

object EditorialColors {
    // Signature VNExpress-inspired editorial burgundy & clean newsprint palette
    val VnBurgundy = Color(0xFF9F224E)
    val VnBurgundyDark = Color(0xFF7B183B)
    val VnBurgundySoft = Color(0xFFFDF2F6)
    val PaperWhite = Color(0xFFFFFFFF)
    val PaperCanvas = Color(0xFFF6F6F6)
    val SurfaceCard = Color(0xFFFFFFFF)
    val Hairline = Color(0xFFE5E5E5)
    val InkPrimary = Color(0xFF1F1F1F)
    val InkSecondary = Color(0xFF4F4F4F)
    val InkMuted = Color(0xFF757575)

    // Semantic colors for optimization variants & modes
    val BaselineRed = Color(0xFFB91C1C)
    val BaselineSoft = Color(0xFFFEF2F2)
    val PerformanceGreen = Color(0xFF15803D)
    val PerformanceSoft = Color(0xFFECFDF5)
    val BalancedBlue = Color(0xFF1D4ED8)
    val BalancedSoft = Color(0xFFEFF6FF)
    val EcoOrange = Color(0xFFC2410C)
    val EcoSoft = Color(0xFFFFF7ED)
    val WarningAmber = Color(0xFFB45309)
    val WarningSoft = Color(0xFFFFFBEB)
    val NeutralBadgeBg = Color(0xFFF3F4F6)
    val NeutralBadgeInk = Color(0xFF374151)
}

private val EditorialColorScheme = lightColorScheme(
    primary = EditorialColors.VnBurgundy,
    onPrimary = Color.White,
    primaryContainer = EditorialColors.VnBurgundySoft,
    onPrimaryContainer = EditorialColors.VnBurgundyDark,
    secondary = EditorialColors.InkSecondary,
    onSecondary = Color.White,
    background = EditorialColors.PaperWhite,
    onBackground = EditorialColors.InkPrimary,
    surface = EditorialColors.PaperWhite,
    onSurface = EditorialColors.InkPrimary,
    surfaceVariant = EditorialColors.PaperCanvas,
    onSurfaceVariant = EditorialColors.InkSecondary,
    outline = EditorialColors.Hairline,
    error = EditorialColors.BaselineRed,
)

private val EditorialTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        color = EditorialColors.InkPrimary,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        color = EditorialColors.InkPrimary,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        color = EditorialColors.InkPrimary,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        color = EditorialColors.InkPrimary,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = EditorialColors.InkPrimary,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = EditorialColors.InkPrimary,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        color = EditorialColors.InkPrimary,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        color = EditorialColors.InkSecondary,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = EditorialColors.InkSecondary,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun EditorialTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EditorialColorScheme,
        typography = EditorialTypography,
        content = content,
    )
}

fun modeColors(mode: Mode): Pair<Color, Color> = when (mode) {
    Mode.BASELINE -> EditorialColors.BaselineSoft to EditorialColors.BaselineRed
    Mode.PERFORMANCE -> EditorialColors.PerformanceSoft to EditorialColors.PerformanceGreen
    Mode.BALANCED -> EditorialColors.BalancedSoft to EditorialColors.BalancedBlue
    Mode.ECO -> EditorialColors.EcoSoft to EditorialColors.EcoOrange
}

fun variantDisplayName(variant: Variant): String = when (variant) {
    Variant.V1 -> "V1 Baseline"
    Variant.V2 -> "V2 Tối ưu tĩnh"
    Variant.V3 -> "V3 Thích ứng"
}

fun modeDisplayName(mode: Mode): String = when (mode) {
    Mode.BASELINE -> "BASELINE"
    Mode.PERFORMANCE -> "PERFORMANCE"
    Mode.BALANCED -> "BALANCED"
    Mode.ECO -> "ECO"
}

fun animationLevelLabel(level: AnimationLevel): String = when (level) {
    AnimationLevel.FULL -> "Đầy đủ (FULL · 300ms)"
    AnimationLevel.REDUCED -> "Giới hạn (REDUCED · 100ms)"
    AnimationLevel.OFF -> "Tắt hoàn toàn (OFF · 0ms)"
}

fun categoryDisplayName(category: String): String = when (category) {
    "Technology" -> "Công nghệ"
    "Science" -> "Khoa học"
    "Business" -> "Kinh doanh"
    "Culture" -> "Văn hóa"
    "Sports" -> "Thể thao"
    else -> category
}

val ALL_CATEGORIES = listOf(
    null to "Mới nhất",
    "Technology" to "Công nghệ",
    "Science" to "Khoa học",
    "Business" to "Kinh doanh",
    "Culture" to "Văn hóa",
    "Sports" to "Thể thao",
)

fun formatEditorialDate(iso: String): String {
    // Format "2026-01-01T07:07:00Z" -> "01/01/2026 · 07:07"
    if (iso.length < 16) return iso
    val year = iso.substring(0, 4)
    val month = iso.substring(5, 7)
    val day = iso.substring(8, 10)
    val time = iso.substring(11, 16)
    return "$day/$month/$year · $time"
}

fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}

fun reasonDisplayVi(reason: String): String = when (reason) {
    "baseline" -> "Cấu hình gốc không tối ưu"
    "fixed_balanced" -> "Cố định Balanced (tĩnh)"
    "memory_critical" -> "RAM nguy cấp (Critical)"
    "thermal_severe" -> "Nhiệt độ cao (Severe)"
    "power_save" -> "Bật tiết kiệm pin hệ thống"
    "battery_critical" -> "Pin yếu ≤ 20%"
    "offline" -> "Mất kết nối mạng (Offline)"
    "metered_or_unknown" -> "Mạng giới hạn dữ liệu (Metered)"
    "link_slow" -> "Mạng chậm (> 800ms)"
    "memory_moderate" -> "RAM áp lực vừa (Moderate)"
    "battery_low" -> "Pin thấp ≤ 40%"
    "thermal_moderate" -> "Máy hơi ấm (Thermal Moderate)"
    "signal_unknown" -> "Chưa đủ tín hiệu cảm biến"
    "normal" -> "Thiết bị & mạng tốt"
    "eco" -> "Chế độ tiết kiệm tối đa"
    else -> reason
}
