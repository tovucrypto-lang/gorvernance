package com.buildinggovernance.app.ui.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtDashedBorder
import com.buildinggovernance.app.ui.designsystem.tokens.tabular

/**
 * Standard BQT card (`#FFFFFF`, `1dp #E5E7EB` stroke, `radius-lg = 16dp`, subtle shadow).
 */
@Composable
fun BqtCard(
    modifier: Modifier = Modifier,
    isHero: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = BqtTheme.colors
    val spacing = BqtTheme.spacing
    val shape = if (isHero) BqtTheme.radius.xlShape else BqtTheme.radius.lgShape
    val pad = contentPadding ?: PaddingValues(if (isHero) spacing.space5 else spacing.space4)

    Surface(
        color = colors.surface.surface,
        shape = shape,
        shadowElevation = BqtTheme.elevation.card,
        border = BorderStroke(BqtTheme.strokes.card, colors.border.default),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it },
    ) {
        Column(
            modifier = Modifier.padding(pad),
            verticalArrangement = Arrangement.spacedBy(spacing.space3),
            content = content,
        )
    }
}

/**
 * Nested subtle summary box (`#F9FAFB`, `radius-md = 12dp`) placed inside cards or bottom sheets.
 */
@Composable
fun BqtSubtleBox(
    modifier: Modifier = Modifier,
    padding: Dp = BqtTheme.spacing.space3,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = BqtTheme.colors.surface.surfaceSubtle,
        shape = BqtTheme.radius.mdShape,
        border = BorderStroke(BqtTheme.strokes.card, BqtTheme.colors.border.default),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
            content = content,
        )
    }
}

/**
 * Aligned key-value line using tabular lining figures (`tnum, lnum`) for numbers, money, codes, and dates.
 */
@Composable
fun BqtKeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueTone: BqtTone? = null,
) {
    val valueColor = valueTone?.statusColor()?.solid ?: BqtTheme.colors.text.primary
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = BqtTheme.typography.bodySm,
            color = BqtTheme.colors.text.secondary,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(BqtTheme.spacing.space3))
        Text(
            text = value,
            style = BqtTheme.typography.bodyMd.tabular(),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun BqtDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = BqtTheme.strokes.divider,
        color = BqtTheme.colors.border.default,
    )
}

/**
 * Dashed upload / empty placeholder zone (`1.5dp dashed #CBD5E1`, `radius-lg = 16dp`).
 */
@Composable
fun BqtDashedZone(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val spacing = BqtTheme.spacing
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(BqtTheme.radius.lgShape)
            .bqtDashedBorder()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(spacing.space5),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.space1),
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.height(spacing.space1))
            }
            Text(
                text = title,
                style = BqtTheme.typography.titleGroup,
                color = BqtTheme.colors.text.primary,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = BqtTheme.typography.bodySm,
                    color = BqtTheme.colors.text.secondary,
                )
            }
        }
    }
}
