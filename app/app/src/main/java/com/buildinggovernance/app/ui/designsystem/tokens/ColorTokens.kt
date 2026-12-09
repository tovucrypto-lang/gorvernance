package com.buildinggovernance.app.ui.designsystem.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class BqtBrandColors(
    val primary: Color,
    val primaryHover: Color,
    val primarySubtle: Color,
)

@Immutable
data class BqtActionColors(
    val primaryBg: Color,
    val primaryPressed: Color,
    val secondaryBg: Color,
    val disabledBg: Color,
)

@Immutable
data class BqtSurfaceColors(
    val canvas: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val segmented: Color,
    val overlayScrim: Color,
)

@Immutable
data class BqtBorderColors(
    val default: Color,
    val strong: Color,
    val focus: Color,
    val dashed: Color,
)

@Immutable
data class BqtTextColors(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val disabled: Color,
    val inverse: Color,
)

@Immutable
data class BqtStatusColor(
    val solid: Color,
    val subtle: Color,
    val border: Color,
)

@Immutable
data class BqtStatusPalette(
    val success: BqtStatusColor,
    val warning: BqtStatusColor,
    val danger: BqtStatusColor,
    val info: BqtStatusColor,
    val governance: BqtStatusColor,
    val neutral: BqtStatusColor,
)

@Immutable
data class BqtChartColors(
    val fundPrimary: Color,
    val income: Color,
    val expense: Color,
    val track: Color,
)

@Immutable
data class BqtColorTokens(
    val brand: BqtBrandColors,
    val action: BqtActionColors,
    val surface: BqtSurfaceColors,
    val border: BqtBorderColors,
    val text: BqtTextColors,
    val status: BqtStatusPalette,
    val chart: BqtChartColors,
    val isDark: Boolean,
)

val LightBqtColors = BqtColorTokens(
    brand = BqtBrandColors(
        primary = Color(0xFF0F4C81),
        primaryHover = Color(0xFF0B3961),
        primarySubtle = Color(0xFFEBF3FA),
    ),
    action = BqtActionColors(
        primaryBg = Color(0xFF111827),
        primaryPressed = Color(0xFF1F2937),
        secondaryBg = Color(0xFFF3F4F6),
        disabledBg = Color(0xFFE5E7EB),
    ),
    surface = BqtSurfaceColors(
        canvas = Color(0xFFF6F7F9),
        surface = Color(0xFFFFFFFF),
        surfaceSubtle = Color(0xFFF9FAFB),
        segmented = Color(0xFFEBEEF2),
        overlayScrim = Color(0x8C111827),
    ),
    border = BqtBorderColors(
        default = Color(0xFFE5E7EB),
        strong = Color(0xFFD1D5DB),
        focus = Color(0xFF0F4C81),
        dashed = Color(0xFFCBD5E1),
    ),
    text = BqtTextColors(
        primary = Color(0xFF111827),
        secondary = Color(0xFF4B5563),
        tertiary = Color(0xFF6B7280),
        disabled = Color(0xFF9CA3AF),
        inverse = Color(0xFFFFFFFF),
    ),
    status = BqtStatusPalette(
        success = BqtStatusColor(
            solid = Color(0xFF15803D),
            subtle = Color(0xFFDCFCE7),
            border = Color(0xFFBBF7D0),
        ),
        warning = BqtStatusColor(
            solid = Color(0xFFB45309),
            subtle = Color(0xFFFEF3C7),
            border = Color(0xFFFDE68A),
        ),
        danger = BqtStatusColor(
            solid = Color(0xFFB91C1C),
            subtle = Color(0xFFFEE2E2),
            border = Color(0xFFFECACA),
        ),
        info = BqtStatusColor(
            solid = Color(0xFF1D4ED8),
            subtle = Color(0xFFDBEAFE),
            border = Color(0xFFBFDBFE),
        ),
        governance = BqtStatusColor(
            solid = Color(0xFF6D28D9),
            subtle = Color(0xFFEDE9FE),
            border = Color(0xFFDDD6FE),
        ),
        neutral = BqtStatusColor(
            solid = Color(0xFF4B5563),
            subtle = Color(0xFFF3F4F6),
            border = Color(0xFFE5E7EB),
        ),
    ),
    chart = BqtChartColors(
        fundPrimary = Color(0xFF0F4C81),
        income = Color(0xFF16A34A),
        expense = Color(0xFFEA580C),
        track = Color(0xFFE5E7EB),
    ),
    isDark = false,
)

/**
 * Dark Mode token scaffold extending the semantic design system cleanly when Dark Mode is enabled.
 */
val DarkBqtColors = BqtColorTokens(
    brand = BqtBrandColors(
        primary = Color(0xFF60A5FA),
        primaryHover = Color(0xFF93C5FD),
        primarySubtle = Color(0xFF172554),
    ),
    action = BqtActionColors(
        primaryBg = Color(0xFFF9FAFB),
        primaryPressed = Color(0xFFE5E7EB),
        secondaryBg = Color(0xFF1F2937),
        disabledBg = Color(0xFF374151),
    ),
    surface = BqtSurfaceColors(
        canvas = Color(0xFF0B1120),
        surface = Color(0xFF111827),
        surfaceSubtle = Color(0xFF1E293B),
        segmented = Color(0xFF1F2937),
        overlayScrim = Color(0xB3000000),
    ),
    border = BqtBorderColors(
        default = Color(0xFF1F2937),
        strong = Color(0xFF374151),
        focus = Color(0xFF60A5FA),
        dashed = Color(0xFF475569),
    ),
    text = BqtTextColors(
        primary = Color(0xFFF9FAFB),
        secondary = Color(0xFFD1D5DB),
        tertiary = Color(0xFF9CA3AF),
        disabled = Color(0xFF6B7280),
        inverse = Color(0xFF111827),
    ),
    status = BqtStatusPalette(
        success = BqtStatusColor(
            solid = Color(0xFF4ADE80),
            subtle = Color(0xFF052E16),
            border = Color(0xFF166534),
        ),
        warning = BqtStatusColor(
            solid = Color(0xFFFBBF24),
            subtle = Color(0xFF451A03),
            border = Color(0xFF92400E),
        ),
        danger = BqtStatusColor(
            solid = Color(0xFFF87171),
            subtle = Color(0xFF450A0A),
            border = Color(0xFF991B1B),
        ),
        info = BqtStatusColor(
            solid = Color(0xFF60A5FA),
            subtle = Color(0xFF172554),
            border = Color(0xFF1E40AF),
        ),
        governance = BqtStatusColor(
            solid = Color(0xFFA78BFA),
            subtle = Color(0xFF2E1065),
            border = Color(0xFF5B21B6),
        ),
        neutral = BqtStatusColor(
            solid = Color(0xFFD1D5DB),
            subtle = Color(0xFF1F2937),
            border = Color(0xFF374151),
        ),
    ),
    chart = BqtChartColors(
        fundPrimary = Color(0xFF60A5FA),
        income = Color(0xFF4ADE80),
        expense = Color(0xFFFB923C),
        track = Color(0xFF1F2937),
    ),
    isDark = true,
)
