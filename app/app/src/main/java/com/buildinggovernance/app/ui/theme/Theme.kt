package com.buildinggovernance.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.buildinggovernance.app.ui.designsystem.style.BqtDesignSystemTheme
import com.buildinggovernance.app.ui.designsystem.tokens.LightBqtColors

// Compatibility aliases mapped directly to BQT Design System color tokens
val BrandPrimary = LightBqtColors.brand.primary                 // #076AF5 Electric Blue
val BrandPrimaryHover = LightBqtColors.brand.primaryHover       // #0556CE
val BrandPrimaryContainer = LightBqtColors.brand.primarySubtle  // #E8F1FF
val BrandSecondary = LightBqtColors.chart.expense               // #F37021 Chart Expense / Warm Accent
val BrandSecondaryContainer = Color(0xFFFFEDE2)
val BrandBackground = LightBqtColors.surface.canvas             // #F6F7F9
val BrandSurface = LightBqtColors.surface.surface               // #FFFFFF
val BrandSurfaceVariant = LightBqtColors.surface.segmented      // #EBEEF2
val BrandBorder = LightBqtColors.border.default                 // #E5E7EB
val BrandError = LightBqtColors.status.danger.onSubtle          // #C91D16 accessible danger ink
val BrandErrorSolid = LightBqtColors.status.danger.solid        // #F22A22 Danger solid
val BrandErrorContainer = LightBqtColors.status.danger.subtle   // #FFEAE9
val BrandSuccess = LightBqtColors.status.success.solid          // #15803D
val BrandSuccessContainer = LightBqtColors.status.success.subtle // #DCFCE7
val BrandWarning = LightBqtColors.status.warning.onSubtle       // #7A5300 accessible warning ink
val BrandWarningSolid = LightBqtColors.status.warning.solid     // #F2C354 Warning solid
val BrandWarningContainer = LightBqtColors.status.warning.subtle // #FEF6DC
val BrandMutedText = LightBqtColors.text.secondary              // #4B5563
val BrandTertiaryText = LightBqtColors.text.tertiary            // #6B7280
val BrandTextPrimary = LightBqtColors.text.primary              // #111827
val BrandGovernance = LightBqtColors.status.governance.solid    // #6D28D9
val BrandGovernanceContainer = LightBqtColors.status.governance.subtle // #EDE9FE

@Composable
fun BuildingGovernanceTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    BqtDesignSystemTheme(
        darkTheme = darkTheme,
        content = content,
    )
}
