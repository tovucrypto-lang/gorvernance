package com.buildinggovernance.app.ui.designsystem.style

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Draws a dashed rounded border matching `--border-dashed` (`1.5dp #CBD5E1`) for upload dropzones and empty cards.
 */
fun Modifier.bqtDashedBorder(
    color: Color? = null,
    strokeWidth: Dp? = null,
    cornerRadius: Dp? = null,
    dashLength: Dp = 6.dp,
    gapLength: Dp = 4.dp,
): Modifier = composed {
    val resolvedColor = color ?: BqtTheme.colors.border.dashed
    val resolvedStroke = strokeWidth ?: BqtTheme.strokes.dashed
    val resolvedCorner = cornerRadius ?: BqtTheme.radius.lg
    val density = LocalDensity.current

    val strokePx = with(density) { resolvedStroke.toPx() }
    val cornerPx = with(density) { resolvedCorner.toPx() }
    val dashPx = with(density) { dashLength.toPx() }
    val gapPx = with(density) { gapLength.toPx() }

    drawBehind {
        val halfStroke = strokePx / 2f
        drawRoundRect(
            color = resolvedColor,
            topLeft = androidx.compose.ui.geometry.Offset(halfStroke, halfStroke),
            size = androidx.compose.ui.geometry.Size(
                width = (size.width - strokePx).coerceAtLeast(0f),
                height = (size.height - strokePx).coerceAtLeast(0f),
            ),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(
                width = strokePx,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashPx, gapPx), 0f),
            ),
        )
    }
}

/**
 * Enforces the minimum mobile ergonomics touch target (`44dp x 44dp`).
 */
@Composable
fun Modifier.bqtMinTouchTarget(): Modifier =
    defaultMinSize(minWidth = BqtTheme.sizes.minTouchTarget, minHeight = BqtTheme.sizes.minTouchTarget)
