package com.buildinggovernance.app.ui.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.tokens.tabular

/**
 * Standardized BQT text field (`48dp` min height, `radius-md = 12dp`, Trust Blue `#0F4C81` focus ring).
 */
@Composable
fun BqtTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    supportingError: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    tabularText: Boolean = false,
) {
    val colors = BqtTheme.colors
    val textStyle = if (tabularText) BqtTheme.typography.bodyLg.tabular() else BqtTheme.typography.bodyLg

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
    ) {
        Text(
            text = label,
            style = BqtTheme.typography.titleGroup,
            color = if (enabled) colors.text.primary else colors.text.disabled,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = if (placeholder.isNotBlank()) {
                {
                    Text(
                        text = placeholder,
                        style = BqtTheme.typography.bodyLg,
                        color = colors.text.tertiary,
                    )
                }
            } else {
                null
            },
            textStyle = textStyle,
            singleLine = singleLine,
            enabled = enabled,
            readOnly = readOnly,
            isError = !supportingError.isNullOrBlank(),
            keyboardOptions = keyboardOptions,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            shape = BqtTheme.radius.mdShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.border.focus,
                unfocusedBorderColor = colors.border.strong,
                errorBorderColor = colors.status.danger.solid,
                disabledBorderColor = colors.border.default,
                focusedContainerColor = colors.surface.surface,
                unfocusedContainerColor = colors.surface.surfaceSubtle,
                disabledContainerColor = colors.action.disabledBg,
                focusedTextColor = colors.text.primary,
                unfocusedTextColor = colors.text.primary,
                disabledTextColor = colors.text.disabled,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = BqtTheme.sizes.inputHeight),
        )
        if (!supportingError.isNullOrBlank()) {
            Text(
                text = supportingError,
                style = BqtTheme.typography.bodySm,
                color = colors.status.danger.solid,
            )
        }
    }
}

/**
 * Progress bar using `chart-track` (#E5E7EB) and `brand-primary` or semantic tone fill.
 */
@Composable
fun BqtProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    tone: BqtTone = BqtTone.Brand,
    height: Dp = 8.dp,
    labelLeft: String? = null,
    labelRight: String? = null,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val fill = if (tone == BqtTone.Brand) BqtTheme.colors.chart.fundPrimary else tone.statusColor().solid

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space1),
    ) {
        if (!labelLeft.isNullOrBlank() || !labelRight.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labelLeft.orEmpty(),
                    style = BqtTheme.typography.bodySm,
                    color = BqtTheme.colors.text.secondary,
                )
                Text(
                    text = labelRight.orEmpty(),
                    style = BqtTheme.typography.bodySm.tabular(),
                    color = BqtTheme.colors.text.primary,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(BqtTheme.radius.fullShape)
                .background(BqtTheme.colors.chart.track),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(BqtTheme.radius.fullShape)
                    .background(fill),
            )
        }
    }
}
