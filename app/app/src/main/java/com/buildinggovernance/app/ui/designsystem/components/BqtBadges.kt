package com.buildinggovernance.app.ui.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.tokens.BqtStatusColor

enum class BqtTone {
    Success,
    Warning,
    Danger,
    Info,
    Governance,
    Neutral,
    Brand,
}

@Composable
@ReadOnlyComposable
fun BqtTone.statusColor(): BqtStatusColor {
    val colors = BqtTheme.colors
    return when (this) {
        BqtTone.Success -> colors.status.success
        BqtTone.Warning -> colors.status.warning
        BqtTone.Danger -> colors.status.danger
        BqtTone.Info -> colors.status.info
        BqtTone.Governance -> colors.status.governance
        BqtTone.Neutral -> colors.status.neutral
        BqtTone.Brand -> BqtStatusColor(
            solid = colors.brand.primary,
            subtle = colors.brand.primarySubtle,
            border = colors.brand.primary.copy(alpha = 0.25f),
        )
    }
}

/**
 * Semantic Status Pill (`radius-full`, subtle tint + `1dp` border + solid badge text).
 */
@Composable
fun BqtStatusPill(
    text: String,
    tone: BqtTone,
    modifier: Modifier = Modifier,
    showDot: Boolean = false,
) {
    val palette = tone.statusColor()
    Surface(
        color = palette.subtle,
        shape = BqtTheme.radius.fullShape,
        border = BorderStroke(BqtTheme.strokes.card, palette.border),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(palette.solid),
                )
            }
            Text(
                text = text,
                color = palette.solid,
                style = BqtTheme.typography.labelBadge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Filter pill chip honoring 44dp vertical touch target & pill radius.
 */
@Composable
fun BqtFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = BqtTheme.colors
    val bg = if (selected) colors.brand.primarySubtle else colors.surface.surface
    val fg = if (selected) colors.brand.primary else colors.text.secondary
    val borderColor = if (selected) colors.brand.primary else colors.border.default

    Surface(
        color = bg,
        shape = BqtTheme.radius.fullShape,
        border = BorderStroke(BqtTheme.strokes.card, borderColor),
        modifier = modifier
            .defaultMinSize(minHeight = BqtTheme.sizes.minTouchTarget)
            .clip(BqtTheme.radius.fullShape)
            .clickable(onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = BqtTheme.spacing.space4, vertical = BqtTheme.spacing.space2),
        ) {
            Text(
                text = label,
                color = fg,
                style = BqtTheme.typography.labelBadge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Segmented control (`bg-segmented` #EBEEF2 container + elevated active pill #FFFFFF).
 */
@Composable
fun BqtSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = BqtTheme.colors
    val spacing = BqtTheme.spacing
    Surface(
        color = colors.surface.segmented,
        shape = BqtTheme.radius.fullShape,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.space1),
            horizontalArrangement = Arrangement.spacedBy(spacing.space1),
        ) {
            options.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                Surface(
                    color = if (isSelected) colors.surface.surface else colors.surface.segmented,
                    shadowElevation = if (isSelected) BqtTheme.elevation.card else 0.dp,
                    shape = BqtTheme.radius.fullShape,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 40.dp)
                        .clip(BqtTheme.radius.fullShape)
                        .clickable { onSelect(idx) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = spacing.space3, vertical = spacing.space2),
                    ) {
                        Text(
                            text = label,
                            style = BqtTheme.typography.labelBtn,
                            color = if (isSelected) colors.text.primary else colors.text.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
