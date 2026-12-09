package com.buildinggovernance.app.ui.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme

enum class BqtButtonVariant {
    /** High-contrast `#111827` primary decision CTA (Phê duyệt, Tạo biểu quyết, Lưu). */
    PrimaryDark,
    /** Trust Blue `#0F4C81` brand CTA. */
    BrandBlue,
    /** Neutral secondary action (`#F3F4F6` surface, `#111827` ink). */
    Secondary,
    /** Solid red destructive CTA (Từ chối, Xóa). */
    Destructive,
    /** Tonal danger CTA (`#FEE2E2` surface, `#B91C1C` text). */
    DangerTonal,
}

@Composable
fun BqtButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: BqtButtonVariant = BqtButtonVariant.PrimaryDark,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    fullWidth: Boolean = false,
) {
    val colors = BqtTheme.colors
    val sizes = BqtTheme.sizes
    val spacing = BqtTheme.spacing
    val typography = BqtTheme.typography

    val (container, content, border) = when (variant) {
        BqtButtonVariant.PrimaryDark -> Triple(colors.action.primaryBg, colors.text.inverse, null)
        BqtButtonVariant.BrandBlue -> Triple(colors.brand.primary, colors.text.inverse, null)
        BqtButtonVariant.Secondary -> Triple(colors.action.secondaryBg, colors.text.primary, BorderStroke(BqtTheme.strokes.card, colors.border.default))
        BqtButtonVariant.Destructive -> Triple(colors.status.danger.solid, colors.text.inverse, null)
        BqtButtonVariant.DangerTonal -> Triple(colors.status.danger.subtle, colors.status.danger.solid, BorderStroke(BqtTheme.strokes.card, colors.status.danger.border))
    }

    val sizedModifier = (if (fullWidth) modifier.fillMaxWidth() else modifier)
        .defaultMinSize(minHeight = sizes.ctaHeight)

    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = BqtTheme.radius.mdShape,
        border = border,
        contentPadding = PaddingValues(horizontal = spacing.space4, vertical = spacing.space3),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = colors.action.disabledBg,
            disabledContentColor = colors.text.disabled,
        ),
        modifier = sizedModifier,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = content,
            )
            Spacer(Modifier.width(spacing.space2))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(spacing.space2))
        }
        Text(
            text = text,
            style = typography.labelBtn,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun BqtPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    fullWidth: Boolean = true,
) = BqtButton(
    text = text,
    onClick = onClick,
    modifier = modifier,
    variant = BqtButtonVariant.PrimaryDark,
    enabled = enabled,
    loading = loading,
    leadingIcon = leadingIcon,
    fullWidth = fullWidth,
)

@Composable
fun BqtSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    fullWidth: Boolean = false,
) = BqtButton(
    text = text,
    onClick = onClick,
    modifier = modifier,
    variant = BqtButtonVariant.Secondary,
    enabled = enabled,
    loading = false,
    leadingIcon = leadingIcon,
    fullWidth = fullWidth,
)

/**
 * Compact card/inline action button (`radius-sm = 8dp`) for downloading PDFs, viewing attachments, etc.
 */
@Composable
fun BqtSmallActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    tone: BqtTone = BqtTone.Brand,
    enabled: Boolean = true,
) {
    val palette = tone.statusColor()
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = BqtTheme.radius.smShape,
        border = BorderStroke(BqtTheme.strokes.card, palette.border),
        contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space3, vertical = BqtTheme.spacing.space2),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = BqtTheme.colors.surface.surface,
            contentColor = palette.solid,
            disabledContentColor = BqtTheme.colors.text.disabled,
        ),
        modifier = modifier.defaultMinSize(minHeight = BqtTheme.sizes.smallBtnHeight),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Text(
                text = text,
                style = BqtTheme.typography.bodySm,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 1.dp),
            )
        }
    }
}
