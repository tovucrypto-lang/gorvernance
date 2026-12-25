package com.buildinggovernance.app.ui.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme

enum class BqtButtonVariant {
    /** Vivid Electric Blue `#076AF5` primary CTA (Phê duyệt, Tạo biểu quyết, Lưu). */
    Primary,
    /** Primary-blue stroke outlined secondary CTA (`1.5dp #076AF5` border, `#076AF5` ink). */
    Secondary,
    /** Subtle brand-tinted CTA (`#E8F1FF` surface, `#076AF5` ink). */
    SubtleTonal,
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
    variant: BqtButtonVariant = BqtButtonVariant.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    fullWidth: Boolean = false,
) {
    val colors = BqtTheme.colors
    val sizes = BqtTheme.sizes
    val spacing = BqtTheme.spacing
    val typography = BqtTheme.typography

    val isInteractive = enabled && !loading
    val (leftBg, rightBg, content, border) = when (variant) {
        BqtButtonVariant.Primary -> ButtonStyleSpec(
            leftBg = colors.action.primaryBg,
            rightBg = colors.action.primaryGradientRight,
            content = colors.brand.onPrimary,
            border = null,
        )
        BqtButtonVariant.Secondary -> ButtonStyleSpec(
            leftBg = Color.Transparent,
            rightBg = Color.Transparent,
            content = colors.brand.primary,
            border = BorderStroke(BqtTheme.strokes.focus, colors.brand.primary),
        )
        BqtButtonVariant.SubtleTonal -> ButtonStyleSpec(
            leftBg = colors.brand.primarySubtle,
            rightBg = lerp(colors.brand.primarySubtle, colors.surface.surface, 0.35f),
            content = colors.brand.primary,
            border = null,
        )
        BqtButtonVariant.Destructive -> ButtonStyleSpec(
            leftBg = colors.status.danger.solid,
            rightBg = lerp(colors.status.danger.solid, Color.White, 0.16f),
            content = colors.status.danger.onSolid,
            border = null,
        )
        BqtButtonVariant.DangerTonal -> ButtonStyleSpec(
            leftBg = colors.status.danger.subtle,
            rightBg = lerp(colors.status.danger.subtle, colors.surface.surface, 0.4f),
            content = colors.status.danger.onSubtle,
            border = BorderStroke(BqtTheme.strokes.card, colors.status.danger.border),
        )
    }

    val disabledBg = if (variant == BqtButtonVariant.Secondary) Color.Transparent else colors.action.disabledBg
    val effectiveBorder = if (border != null && !isInteractive) {
        BorderStroke(border.width, colors.border.default)
    } else {
        border
    }

    val gradientModifier = if (isInteractive && leftBg != Color.Transparent) {
        Modifier.background(Brush.horizontalGradient(colors = listOf(leftBg, rightBg)))
    } else {
        Modifier
    }

    val sizedModifier = (if (fullWidth) modifier.fillMaxWidth() else modifier)
        .defaultMinSize(minHeight = sizes.ctaHeight)

    Button(
        onClick = onClick,
        enabled = isInteractive,
        shape = BqtTheme.radius.fullShape,
        border = effectiveBorder,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (variant == BqtButtonVariant.Secondary) Color.Transparent else leftBg,
            contentColor = content,
            disabledContainerColor = disabledBg,
            disabledContentColor = colors.text.disabled,
        ),
        modifier = sizedModifier,
    ) {
        Row(
            modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .defaultMinSize(minHeight = sizes.ctaHeight)
                .then(gradientModifier)
                .padding(horizontal = spacing.space5, vertical = spacing.space3),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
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
}

private data class ButtonStyleSpec(
    val leftBg: Color,
    val rightBg: Color,
    val content: Color,
    val border: BorderStroke?,
)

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
    variant = BqtButtonVariant.Primary,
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
 * Compact card/inline action button (`radius-full` pill with semantic/brand stroke) for downloading PDFs, viewing attachments, etc.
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
    val strokeColor = when {
        !enabled -> BqtTheme.colors.border.default
        tone == BqtTone.Brand -> palette.solid
        else -> palette.border
    }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = BqtTheme.radius.fullShape,
        border = BorderStroke(BqtTheme.strokes.card, strokeColor),
        contentPadding = PaddingValues(horizontal = BqtTheme.spacing.space3, vertical = BqtTheme.spacing.space2),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = palette.onSubtle,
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

/**
 * Circular action icon button (`radius-full` circle) used for Edit/Update and Filter icon actions.
 */
@Composable
fun BqtCircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = BqtTheme.sizes.minTouchTarget,
    containerColor: Color = BqtTheme.colors.brand.primarySubtle,
    borderColor: Color = BqtTheme.colors.brand.primary.copy(alpha = 0.25f),
    iconTint: Color = BqtTheme.colors.brand.primary,
) {
    Surface(
        color = containerColor,
        shape = BqtTheme.radius.fullShape,
        border = BorderStroke(BqtTheme.strokes.card, borderColor),
        modifier = modifier.size(size),
    ) {
        IconButton(
            enabled = enabled,
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
            )
        }
    }
}
