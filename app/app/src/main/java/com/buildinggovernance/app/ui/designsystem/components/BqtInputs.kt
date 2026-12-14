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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.icons.BqtIcons
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget
import com.buildinggovernance.app.ui.designsystem.tokens.tabular

/**
 * Standardized BQT text field (`56dp` min height, `bodyMd` label, `bodyLg` placeholder,
 * `radius-md = 12dp`, Trust Blue `#076AF5` focus ring, and clear/clean icon when focused or filled).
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
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    showClearIcon: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailingIcon: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    tabularText: Boolean = false,
) {
    val colors = BqtTheme.colors
    var isFocused by remember { mutableStateOf(false) }
    val showCleanAction = showClearIcon && enabled && !readOnly && (isFocused || value.isNotEmpty())
    val textStyle = if (tabularText) BqtTheme.typography.bodyLg.tabular() else BqtTheme.typography.bodyLg

    BqtLabeledTextFieldLayout(
        label = label,
        supportingError = supportingError,
        enabled = enabled,
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = bqtPlaceholder(placeholder),
            textStyle = textStyle,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            enabled = enabled,
            readOnly = readOnly,
            isError = !supportingError.isNullOrBlank(),
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            leadingIcon = leadingIcon,
            trailingIcon = bqtTrailingRow(
                showClean = showCleanAction,
                onClear = { onValueChange("") },
                extraTrailing = trailingIcon,
            ),
            shape = BqtTheme.radius.mdShape,
            colors = bqtTextFieldColors(colors),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = BqtTheme.sizes.inputHeight)
                .onFocusChanged { isFocused = it.isFocused },
        )
    }
}

/**
 * Overload preserving explicit cursor/selection state ([TextFieldValue]) while keeping identical Design System styling.
 */
@Composable
fun BqtTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    supportingError: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    showClearIcon: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    tabularText: Boolean = false,
) {
    val colors = BqtTheme.colors
    var isFocused by remember { mutableStateOf(false) }
    val showCleanAction = showClearIcon && enabled && !readOnly && (isFocused || value.text.isNotEmpty())
    val textStyle = if (tabularText) BqtTheme.typography.bodyLg.tabular() else BqtTheme.typography.bodyLg

    BqtLabeledTextFieldLayout(
        label = label,
        supportingError = supportingError,
        enabled = enabled,
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = bqtPlaceholder(placeholder),
            textStyle = textStyle,
            singleLine = singleLine,
            enabled = enabled,
            readOnly = readOnly,
            isError = !supportingError.isNullOrBlank(),
            keyboardOptions = keyboardOptions,
            leadingIcon = leadingIcon,
            trailingIcon = bqtTrailingRow(
                showClean = showCleanAction,
                onClear = { onValueChange(TextFieldValue("")) },
                extraTrailing = trailingIcon,
            ),
            shape = BqtTheme.radius.mdShape,
            colors = bqtTextFieldColors(colors),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = BqtTheme.sizes.inputHeight)
                .onFocusChanged { isFocused = it.isFocused },
        )
    }
}

@Composable
private fun BqtLabeledTextFieldLayout(
    label: String,
    supportingError: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    fieldContent: @Composable () -> Unit,
) {
    val colors = BqtTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
    ) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = BqtTheme.typography.bodyMd,
                color = if (enabled) colors.text.primary else colors.text.disabled,
            )
        }
        fieldContent()
        if (!supportingError.isNullOrBlank()) {
            Text(
                text = supportingError,
                style = BqtTheme.typography.bodySm,
                color = colors.status.danger.onSubtle,
            )
        }
    }
}

@Composable
private fun bqtPlaceholder(placeholder: String): (@Composable () -> Unit)? =
    if (placeholder.isNotBlank()) {
        {
            Text(
                text = placeholder,
                style = BqtTheme.typography.bodyLg,
                color = BqtTheme.colors.text.tertiary,
            )
        }
    } else {
        null
    }

@Composable
private fun bqtTrailingRow(
    showClean: Boolean,
    onClear: () -> Unit,
    extraTrailing: (@Composable () -> Unit)?,
): (@Composable () -> Unit)? =
    if (showClean || extraTrailing != null) {
        {
            val tint = BqtTheme.colors.text.tertiary
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = BqtTheme.spacing.space1),
            ) {
                if (showClean) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.bqtMinTouchTarget(),
                    ) {
                        Icon(
                            imageVector = BqtIcons.Close.line,
                            contentDescription = "Xóa nội dung",
                            tint = tint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                extraTrailing?.invoke()
            }
        }
    } else {
        null
    }

@Composable
private fun bqtTextFieldColors(colors: com.buildinggovernance.app.ui.designsystem.tokens.BqtColorTokens) =
    OutlinedTextFieldDefaults.colors(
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
    )

/**
 * Progress bar using `chart-track` (#E5E7EB) and clean borderless chart/semantic fill.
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
    val chartColors = BqtTheme.colors.chart
    val fill = when (tone) {
        BqtTone.Brand -> chartColors.fundPrimary
        BqtTone.Success -> chartColors.income
        else -> tone.statusColor().solid
    }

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
                .background(chartColors.track),
        ) {
            if (clamped > 0f) {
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
}
