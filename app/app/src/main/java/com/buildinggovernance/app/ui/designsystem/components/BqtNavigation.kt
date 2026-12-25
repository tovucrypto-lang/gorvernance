package com.buildinggovernance.app.ui.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.buildinggovernance.app.ui.designsystem.icons.BqtIconPair
import com.buildinggovernance.app.ui.designsystem.icons.BqtIcons
import com.buildinggovernance.app.ui.designsystem.style.BqtTheme
import com.buildinggovernance.app.ui.designsystem.style.bqtMinTouchTarget

data class BqtNavDestination(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val badgeCount: Int = 0,
) {
    constructor(
        id: String,
        label: String,
        iconPair: BqtIconPair,
        badgeCount: Int = 0,
    ) : this(
        id = id,
        label = label,
        icon = iconPair.line,
        selectedIcon = iconPair.solid,
        badgeCount = badgeCount,
    )
}

/**
 * Atoms-inspired Floating Bottom Navigation Bar (`16dp` side margin, `12dp` bottom inset,
 * `64dp` height, `6dp` internal padding, `radius-full`, subtle floating shadow).
 */
@Composable
fun BqtFloatingBottomNavBar(
    destinations: List<BqtNavDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = BqtTheme.colors
    val sizes = BqtTheme.sizes
    val spacing = BqtTheme.spacing

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = sizes.bottomNavMarginHorizontal,
                end = sizes.bottomNavMarginHorizontal,
                bottom = sizes.bottomNavMarginBottom,
            ),
    ) {
        Surface(
            color = colors.surface.surface,
            shape = BqtTheme.radius.fullShape,
            shadowElevation = BqtTheme.elevation.floating,
            border = BorderStroke(BqtTheme.strokes.card, colors.border.default),
            modifier = Modifier
                .fillMaxWidth()
                .height(sizes.bottomNavHeight),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(sizes.bottomNavPadding),
                horizontalArrangement = Arrangement.spacedBy(spacing.space1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEach { dest ->
                    val selected = dest.id == selectedId
                    val activeTint = colors.brand.primary
                    val inactiveTint = colors.text.secondary

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(sizes.bottomNavHeight - sizes.bottomNavPadding * 2)
                            .clip(BqtTheme.radius.fullShape)
                            .background(if (selected) colors.brand.primarySubtle else Color.Transparent)
                            .clickable { onSelect(dest.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.icon,
                                    contentDescription = dest.label,
                                    tint = if (selected) activeTint else inactiveTint,
                                    modifier = Modifier.size(sizes.bottomNavIconSize),
                                )
                                if (dest.badgeCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(colors.status.danger.solid),
                                    )
                                }
                            }
                            Text(
                                text = dest.label,
                                style = BqtTheme.typography.captionNav,
                                color = if (selected) activeTint else inactiveTint,
                                maxLines = 1,
                                softWrap = false,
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
 * Standardized overlay header bar enforcing `44dp` back touch target and `heading-section` typography.
 */
@Composable
fun BqtTopOverlayBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
    shadowElevation: Dp = BqtTheme.elevation.card,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = BqtTheme.colors
    val spacing = BqtTheme.spacing
    Surface(
        color = colors.surface.surface,
        shadowElevation = shadowElevation,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.space2, vertical = spacing.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.bqtMinTouchTarget(),
                ) {
                    Icon(
                        imageVector = BqtIcons.ArrowBack.line,
                        contentDescription = "Quay lại",
                        tint = colors.text.primary,
                    )
                }
                Text(
                    text = title,
                    style = BqtTheme.typography.headingSection,
                    color = colors.text.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                actions()
            }
            if (showDivider) {
                BqtDivider()
            }
        }
    }
}
