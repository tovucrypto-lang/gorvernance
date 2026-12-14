package com.buildinggovernance.app.ui.designsystem.patterns

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.components.BqtButton
import com.buildinggovernance.app.ui.designsystem.components.BqtButtonVariant
import com.buildinggovernance.app.ui.designsystem.components.BqtCard
import com.buildinggovernance.app.ui.designsystem.components.BqtDivider
import com.buildinggovernance.app.ui.designsystem.components.BqtFilterChip
import com.buildinggovernance.app.ui.designsystem.components.BqtPrimaryButton
import com.buildinggovernance.app.ui.designsystem.components.BqtProgressBar
import com.buildinggovernance.app.ui.designsystem.components.BqtSecondaryButton
import com.buildinggovernance.app.ui.designsystem.components.BqtStatusPill
import com.buildinggovernance.app.ui.designsystem.components.BqtSubtleBox
import com.buildinggovernance.app.ui.designsystem.components.BqtTone
import com.buildinggovernance.app.ui.designsystem.components.statusColor
import com.buildinggovernance.app.ui.designsystem.icons.BqtIcons
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget
import com.buildinggovernance.app.ui.designsystem.tokens.tabular

data class BqtKpiMetric(
    val label: String,
    val value: String,
    val tone: BqtTone = BqtTone.Neutral,
)

/**
 * Pattern 1: Hero KPI + 3-column Jomo grid (`display-kpi` 32sp tabular + optional progress bar + 3-column sub-KPIs).
 */
@Composable
fun BqtHeroKpiPattern(
    title: String,
    heroValue: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    statusText: String? = null,
    statusTone: BqtTone = BqtTone.Brand,
    progress: Float? = null,
    progressLabelLeft: String? = null,
    progressLabelRight: String? = null,
    subMetrics: List<BqtKpiMetric> = emptyList(),
    onClick: (() -> Unit)? = null,
) {
    val colors = BqtTheme.colors
    val spacing = BqtTheme.spacing

    BqtCard(
        isHero = true,
        onClick = onClick,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = BqtTheme.typography.titleGroup,
                color = colors.text.secondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!statusText.isNullOrBlank()) {
                BqtStatusPill(text = statusText, tone = statusTone)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(spacing.space1)) {
            Text(
                text = heroValue,
                style = BqtTheme.typography.displayKpi,
                color = colors.text.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = BqtTheme.typography.bodySm.tabular(),
                    color = colors.text.secondary,
                )
            }
        }

        if (progress != null) {
            BqtProgressBar(
                progress = progress,
                tone = statusTone,
                labelLeft = progressLabelLeft,
                labelRight = progressLabelRight,
            )
        }

        if (subMetrics.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.space4),
            ) {
                subMetrics.take(3).forEach { metric ->
                    Surface(
                        color = colors.surface.surfaceSubtle,
                        shape = BqtTheme.radius.mdShape,
                        border = BorderStroke(BqtTheme.strokes.card, colors.border.default),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.space3),
                            verticalArrangement = Arrangement.spacedBy(spacing.space1),
                        ) {
                            Text(
                                text = metric.label,
                                style = BqtTheme.typography.bodySm,
                                color = colors.text.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = metric.value,
                                style = BqtTheme.typography.titleCard.tabular(),
                                color = if (metric.tone == BqtTone.Neutral) colors.text.primary else metric.tone.statusColor().onSubtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pattern 2: Jomo-style Collapsible Section Group (`title-group`, count badge, `12dp` item gap, `24dp` section spacing).
 */
@Composable
fun BqtCollapsibleSectionPattern(
    title: String,
    count: Int,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = true,
    tone: BqtTone = BqtTone.Neutral,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by remember(title) { mutableStateOf(initiallyExpanded) }
    val spacing = BqtTheme.spacing
    val colors = BqtTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = spacing.space2),
        verticalArrangement = Arrangement.spacedBy(spacing.space3),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(BqtTheme.radius.smShape)
                .clickable { expanded = !expanded }
                .padding(vertical = spacing.space1),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.space2),
            ) {
                Text(
                    text = "$title ($count)",
                    style = BqtTheme.typography.titleGroup,
                    color = colors.text.primary,
                )
                if (tone != BqtTone.Neutral) {
                    BqtStatusPill(text = count.toString(), tone = tone)
                }
            }
            Text(
                text = if (expanded) "Thu gọn" else "Mở rộng",
                style = BqtTheme.typography.bodySm,
                color = colors.brand.primary,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.space3),
                content = content,
            )
        }
    }
}

/**
 * Pattern 3: BQT Approval / Resolution Voting Card (`50/50` split 48dp CTA bar + governance vote ratio).
 */
@Composable
fun BqtApprovalDecisionPattern(
    code: String,
    title: String,
    summary: String,
    statusLabel: String,
    statusTone: BqtTone,
    modifier: Modifier = Modifier,
    amountText: String? = null,
    voteProgress: Float? = null,
    voteProgressLabel: String? = null,
    rejectLabel: String = "Từ chối",
    approveLabel: String = "Phê duyệt",
    onReject: (() -> Unit)? = null,
    onApprove: (() -> Unit)? = null,
    onDetail: (() -> Unit)? = null,
) {
    val colors = BqtTheme.colors
    val spacing = BqtTheme.spacing

    BqtCard(onClick = onDetail, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = code,
                style = BqtTheme.typography.bodySm.tabular(),
                color = colors.text.secondary,
            )
            BqtStatusPill(text = statusLabel, tone = statusTone)
        }

        Text(
            text = title,
            style = BqtTheme.typography.titleCard,
            color = colors.text.primary,
        )

        Text(
            text = summary,
            style = BqtTheme.typography.bodyMd,
            color = colors.text.secondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        if (!amountText.isNullOrBlank()) {
            BqtSubtleBox {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Giá trị đề xuất",
                        style = BqtTheme.typography.bodySm,
                        color = colors.text.secondary,
                    )
                    Text(
                        text = amountText,
                        style = BqtTheme.typography.titleCard.tabular(),
                        color = colors.text.primary,
                    )
                }
            }
        }

        if (voteProgress != null) {
            BqtProgressBar(
                progress = voteProgress,
                tone = BqtTone.Governance,
                labelLeft = "Tiến độ biểu quyết BQT",
                labelRight = voteProgressLabel,
            )
        }

        if (onReject != null || onApprove != null) {
            BqtDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.space3),
            ) {
                if (onReject != null) {
                    BqtButton(
                        text = rejectLabel,
                        onClick = onReject,
                        variant = BqtButtonVariant.DangerTonal,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (onApprove != null) {
                    BqtPrimaryButton(
                        text = approveLabel,
                        onClick = onApprove,
                        fullWidth = false,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * Pattern 4: Modal Bottom Sheet Form (`radius-xl` top corners, `20dp` horizontal padding,
 * `32dp` gap above sticky dual CTA bar, IME & navigation bar safe).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BqtBottomSheetFormPattern(
    title: String,
    onDismiss: () -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    primaryEnabled: Boolean = true,
    saving: Boolean = false,
    secondaryLabel: String = "Hủy",
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val spacing = BqtTheme.spacing
    val colors = BqtTheme.colors

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = sheetState,
        shape = BqtTheme.radius.sheetTopShape,
        containerColor = colors.surface.surface,
        scrimColor = colors.surface.overlayScrim,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = spacing.space5, vertical = spacing.space2),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = BqtTheme.typography.headingSection,
                    color = colors.text.primary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    enabled = !saving,
                    onClick = onDismiss,
                    modifier = Modifier.bqtMinTouchTarget(),
                ) {
                    Icon(
                        imageVector = BqtIcons.Close.line,
                        contentDescription = "Đóng",
                        tint = colors.text.secondary,
                    )
                }
            }

            Spacer(Modifier.height(spacing.space3))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.space3),
                content = content,
            )

            Spacer(Modifier.height(spacing.space8))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = spacing.space4),
                horizontalArrangement = Arrangement.spacedBy(spacing.space3),
            ) {
                BqtSecondaryButton(
                    text = secondaryLabel,
                    onClick = onDismiss,
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                )
                BqtPrimaryButton(
                    text = if (saving) "Đang lưu…" else primaryLabel,
                    onClick = onPrimary,
                    enabled = primaryEnabled,
                    loading = saving,
                    fullWidth = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Pattern 5: Horizontal Filter Chip Strip pattern (`4px` / `8px` spacing, pill ergonomics).
 */
@Composable
fun BqtFilterStripPattern(
    filters: List<String>,
    selectedFilter: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(BqtTheme.spacing.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        filters.forEach { item ->
            BqtFilterChip(
                label = item,
                selected = item == selectedFilter,
                onClick = { onSelect(item) },
            )
        }
    }
}
