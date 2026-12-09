package com.buildinggovernance.app.ui.designsystem.tokens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Base-4px grid spacing scale.
 */
@Immutable
data class BqtSpacingTokens(
    val space1: Dp = 4.dp,
    val space2: Dp = 8.dp,
    val space3: Dp = 12.dp,
    val space4: Dp = 16.dp,
    val space5: Dp = 20.dp,
    val space6: Dp = 24.dp,
    val space8: Dp = 32.dp,
)

/**
 * Mobile ergonomics touch targets & container heights.
 */
@Immutable
data class BqtSizeTokens(
    val minTouchTarget: Dp = 44.dp,
    val ctaHeight: Dp = 48.dp,
    val inputHeight: Dp = 48.dp,
    val smallBtnHeight: Dp = 36.dp,
    val bottomNavHeight: Dp = 64.dp,
    val bottomNavPadding: Dp = 6.dp,
    val bottomNavMarginHorizontal: Dp = 16.dp,
    val bottomNavMarginBottom: Dp = 12.dp,
)

/**
 * Corner radius scale (`xs` = 4dp per component spec; `xsChip` = 6dp for compact tags).
 */
@Immutable
data class BqtRadiusTokens(
    val xs: Dp = 4.dp,
    val xsChip: Dp = 6.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 20.dp,
    val full: Dp = 9999.dp,
) {
    val xsShape: RoundedCornerShape get() = RoundedCornerShape(xs)
    val smShape: RoundedCornerShape get() = RoundedCornerShape(sm)
    val mdShape: RoundedCornerShape get() = RoundedCornerShape(md)
    val lgShape: RoundedCornerShape get() = RoundedCornerShape(lg)
    val xlShape: RoundedCornerShape get() = RoundedCornerShape(xl)
    val sheetTopShape: RoundedCornerShape get() = RoundedCornerShape(topStart = xl, topEnd = xl)
    val fullShape: RoundedCornerShape get() = RoundedCornerShape(percent = 50)
}

@Immutable
data class BqtStrokeTokens(
    val card: Dp = 1.dp,
    val divider: Dp = 1.dp,
    val focus: Dp = 1.5.dp,
    val dashed: Dp = 1.5.dp,
)

@Immutable
data class BqtElevationTokens(
    val card: Dp = 2.dp,
    val floating: Dp = 8.dp,
    val sheet: Dp = 12.dp,
)

val DefaultBqtSpacing = BqtSpacingTokens()
val DefaultBqtSizes = BqtSizeTokens()
val DefaultBqtRadius = BqtRadiusTokens()
val DefaultBqtStrokes = BqtStrokeTokens()
val DefaultBqtElevation = BqtElevationTokens()
