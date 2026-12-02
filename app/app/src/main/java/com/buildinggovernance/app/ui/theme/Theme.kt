package com.buildinggovernance.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val BrandPrimary = Color(0xFF1B4D44)
val BrandPrimaryContainer = Color(0xFFD5EBE5)
val BrandSecondary = Color(0xFFB36B1E)
val BrandSecondaryContainer = Color(0xFFFBE6CE)
val BrandBackground = Color(0xFFF4F6F5)
val BrandSurface = Color(0xFFFFFFFF)
val BrandSurfaceVariant = Color(0xFFE7ECEA)
val BrandError = Color(0xFFB3261E)
val BrandErrorContainer = Color(0xFFF9DEDC)
val BrandSuccess = Color(0xFF1E6F43)
val BrandSuccessContainer = Color(0xFFD7F0E2)
val BrandWarning = Color(0xFFB85C00)
val BrandWarningContainer = Color(0xFFFFE7CC)
val BrandMutedText = Color(0xFF56635F)

private val AppColorScheme = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = Color.White,
    primaryContainer = BrandPrimaryContainer,
    onPrimaryContainer = Color(0xFF0A241F),
    secondary = BrandSecondary,
    onSecondary = Color.White,
    secondaryContainer = BrandSecondaryContainer,
    onSecondaryContainer = Color(0xFF3A1F00),
    background = BrandBackground,
    onBackground = Color(0xFF171D1B),
    surface = BrandSurface,
    onSurface = Color(0xFF171D1B),
    surfaceVariant = BrandSurfaceVariant,
    onSurfaceVariant = BrandMutedText,
    error = BrandError,
    onError = Color.White,
    errorContainer = BrandErrorContainer,
    onErrorContainer = Color(0xFF410E0B),
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun BuildingGovernanceTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        typography = AppTypography,
        content = content,
    )
}
