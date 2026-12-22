package com.buildinggovernance.app.ui.designsystem.style

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.buildinggovernance.app.ui.designsystem.tokens.BqtBrandIdentityTokens
import com.buildinggovernance.app.ui.designsystem.tokens.BqtColorTokens
import com.buildinggovernance.app.ui.designsystem.tokens.BqtElevationTokens
import com.buildinggovernance.app.ui.designsystem.tokens.BqtRadiusTokens
import com.buildinggovernance.app.ui.designsystem.tokens.BqtSizeTokens
import com.buildinggovernance.app.ui.designsystem.tokens.BqtSpacingTokens
import com.buildinggovernance.app.ui.designsystem.tokens.BqtStrokeTokens
import com.buildinggovernance.app.ui.designsystem.tokens.BqtTypographyTokens
import com.buildinggovernance.app.ui.designsystem.tokens.DarkBqtColors
import com.buildinggovernance.app.ui.designsystem.tokens.DefaultBqtBrandIdentity
import com.buildinggovernance.app.ui.designsystem.tokens.DefaultBqtElevation
import com.buildinggovernance.app.ui.designsystem.tokens.DefaultBqtRadius
import com.buildinggovernance.app.ui.designsystem.tokens.DefaultBqtSizes
import com.buildinggovernance.app.ui.designsystem.tokens.DefaultBqtSpacing
import com.buildinggovernance.app.ui.designsystem.tokens.DefaultBqtStrokes
import com.buildinggovernance.app.ui.designsystem.tokens.DefaultBqtTypography
import com.buildinggovernance.app.ui.designsystem.tokens.LightBqtColors
import com.buildinggovernance.app.ui.designsystem.tokens.LocalBqtBrandIdentity

private val LocalBqtColors = staticCompositionLocalOf { LightBqtColors }
private val LocalBqtTypography = staticCompositionLocalOf { DefaultBqtTypography }
private val LocalBqtSpacing = staticCompositionLocalOf { DefaultBqtSpacing }
private val LocalBqtSizes = staticCompositionLocalOf { DefaultBqtSizes }
private val LocalBqtRadius = staticCompositionLocalOf { DefaultBqtRadius }
private val LocalBqtStrokes = staticCompositionLocalOf { DefaultBqtStrokes }
private val LocalBqtElevation = staticCompositionLocalOf { DefaultBqtElevation }

object BqtTheme {
    val colors: BqtColorTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalBqtColors.current

    val typography: BqtTypographyTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalBqtTypography.current

    val spacing: BqtSpacingTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalBqtSpacing.current

    val sizes: BqtSizeTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalBqtSizes.current

    val radius: BqtRadiusTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalBqtRadius.current

    val strokes: BqtStrokeTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalBqtStrokes.current

    val elevation: BqtElevationTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalBqtElevation.current

    val brand: BqtBrandIdentityTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalBqtBrandIdentity.current
}

private fun BqtColorTokens.toMaterialColorScheme() = if (isDark) {
    darkColorScheme(
        primary = brand.primary,
        onPrimary = brand.onPrimary,
        primaryContainer = brand.primarySubtle,
        onPrimaryContainer = text.primary,
        secondary = status.governance.solid,
        onSecondary = text.inverse,
        secondaryContainer = status.governance.subtle,
        onSecondaryContainer = status.governance.solid,
        background = surface.canvas,
        onBackground = text.primary,
        surface = surface.surface,
        onSurface = text.primary,
        surfaceVariant = surface.segmented,
        onSurfaceVariant = text.secondary,
        outline = border.strong,
        outlineVariant = border.default,
        error = status.danger.solid,
        onError = status.danger.onSolid,
        errorContainer = status.danger.subtle,
        onErrorContainer = status.danger.onSubtle,
        scrim = surface.overlayScrim,
    )
} else {
    lightColorScheme(
        primary = brand.primary,
        onPrimary = brand.onPrimary,
        primaryContainer = brand.primarySubtle,
        onPrimaryContainer = brand.primary,
        secondary = status.governance.solid,
        onSecondary = text.inverse,
        secondaryContainer = status.governance.subtle,
        onSecondaryContainer = status.governance.solid,
        background = surface.canvas,
        onBackground = text.primary,
        surface = surface.surface,
        onSurface = text.primary,
        surfaceVariant = surface.segmented,
        onSurfaceVariant = text.secondary,
        outline = border.strong,
        outlineVariant = border.default,
        error = status.danger.solid,
        onError = status.danger.onSolid,
        errorContainer = status.danger.subtle,
        onErrorContainer = status.danger.onSubtle,
        scrim = surface.overlayScrim,
    )
}

private fun BqtTypographyTokens.toMaterialTypography() = Typography(
    displaySmall = displayKpi,
    headlineMedium = headingPage,
    headlineSmall = headingSection,
    titleLarge = titleCard,
    titleMedium = titleGroup,
    bodyLarge = bodyLg,
    bodyMedium = bodyMd,
    bodySmall = bodySm,
    labelLarge = labelBtn,
    labelMedium = labelBadge,
    labelSmall = captionNav,
)

private fun BqtRadiusTokens.toMaterialShapes() = Shapes(
    extraSmall = RoundedCornerShape(sm),
    small = RoundedCornerShape(sm),
    medium = RoundedCornerShape(md),
    large = RoundedCornerShape(lg),
    extraLarge = RoundedCornerShape(xl),
)

/**
 * Root theme composable providing both custom semantic BQT tokens and aligned Material 3 tokens.
 */
@Composable
fun BqtDesignSystemTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkBqtColors else LightBqtColors
    val typography = DefaultBqtTypography
    val radius = DefaultBqtRadius

    CompositionLocalProvider(
        LocalBqtColors provides colors,
        LocalBqtTypography provides typography,
        LocalBqtSpacing provides DefaultBqtSpacing,
        LocalBqtSizes provides DefaultBqtSizes,
        LocalBqtRadius provides radius,
        LocalBqtStrokes provides DefaultBqtStrokes,
        LocalBqtElevation provides DefaultBqtElevation,
        LocalBqtBrandIdentity provides DefaultBqtBrandIdentity,
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterialColorScheme(),
            typography = typography.toMaterialTypography(),
            shapes = radius.toMaterialShapes(),
            content = content,
        )
    }
}
