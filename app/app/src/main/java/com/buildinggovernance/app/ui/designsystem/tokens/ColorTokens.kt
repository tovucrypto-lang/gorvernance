package com.buildinggovernance.app.ui.designsystem.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class BqtBrandColors(
    val primary: Color,
    val primaryHover: Color,
    val primarySubtle: Color,
    val onPrimary: Color,
)

@Immutable
data class BqtActionColors(
    val primaryBg: Color,
    val primaryGradientRight: Color,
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
    val onSubtle: Color = solid,
    val onSolid: Color = Color(0xFFFFFFFF),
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
        primary = Color(0xFF076AF5),
        primaryHover = Color(0xFF0556CE),
        primarySubtle = Color(0xFFE8F1FF),
        onPrimary = Color(0xFFFFFFFF),
    ),
    action = BqtActionColors(
        primaryBg = Color(0xFF076AF5),
        primaryGradientRight = Color(0xFF2882FE),
        primaryPressed = Color(0xFF0556CE),
        secondaryBg = Color.Transparent,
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
        focus = Color(0xFF076AF5),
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
            solid = Color(0xFFF2C354),
            subtle = Color(0xFFFEF6DC),
            border = Color(0xFFF2C354),
            onSubtle = Color(0xFF7A5300),
            onSolid = Color(0xFF111827),
        ),
        danger = BqtStatusColor(
            solid = Color(0xFFF22A22),
            subtle = Color(0xFFFFEAE9),
            border = Color(0xFFFCACA9),
            onSubtle = Color(0xFFC91D16),
            onSolid = Color(0xFFFFFFFF),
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
        fundPrimary = Color(0xFF076AF5),
        income = Color(0xFF16A34A),
        expense = Color(0xFFF37021),
        track = Color(0xFFE5E7EB),
    ),
    isDark = false,
)

/**
 * Dark Mode token scaffold extending the semantic design system cleanly when Dark Mode is enabled.
 */
val DarkBqtColors = BqtColorTokens(
    brand = BqtBrandColors(
        primary = Color(0xFF3B8CFE),
        primaryHover = Color(0xFF60A5FA),
        primarySubtle = Color(0xFF0C254B),
        onPrimary = Color(0xFFFFFFFF),
    ),
    action = BqtActionColors(
        primaryBg = Color(0xFF1472F5),
        primaryGradientRight = Color(0xFF3B8CFE),
        primaryPressed = Color(0xFF0B5CD6),
        secondaryBg = Color.Transparent,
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
        focus = Color(0xFF3B8CFE),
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
            solid = Color(0xFFF2C354),
            subtle = Color(0xFF332607),
            border = Color(0xFF9E771B),
            onSubtle = Color(0xFFF2C354),
            onSolid = Color(0xFF111827),
        ),
        danger = BqtStatusColor(
            solid = Color(0xFFF22A22),
            subtle = Color(0xFF380D0B),
            border = Color(0xFF9E211C),
            onSubtle = Color(0xFFFF5B54),
            onSolid = Color(0xFFFFFFFF),
        ),
        info = BqtStatusColor(
            solid = Color(0xFF60A5FA),
            subtle = Color(0xFF172554),
            border = Color(0xFF1E40AF),
            onSolid = Color(0xFF111827),
        ),
        governance = BqtStatusColor(
            solid = Color(0xFFA78BFA),
            subtle = Color(0xFF2E1065),
            border = Color(0xFF5B21B6),
            onSolid = Color(0xFF111827),
        ),
        neutral = BqtStatusColor(
            solid = Color(0xFFD1D5DB),
            subtle = Color(0xFF1F2937),
            border = Color(0xFF374151),
            onSolid = Color(0xFF111827),
        ),
    ),
    chart = BqtChartColors(
        fundPrimary = Color(0xFF3B8CFE),
        income = Color(0xFF4ADE80),
        expense = Color(0xFFF37021),
        track = Color(0xFF1F2937),
    ),
    isDark = true,
)
