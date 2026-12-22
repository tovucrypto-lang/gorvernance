package com.buildinggovernance.app.ui.designsystem.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Brand identity tokens for the NOVAT-X product across Splash, Auth, Workspace, and Design System Showcase.
 */
@Immutable
data class BqtBrandIdentityTokens(
    val appName: String,
    val appTagline: String,
    val defaultBuildingLabel: String,
    val iconForegroundSafeRatio: Float,
)

val DefaultBqtBrandIdentity = BqtBrandIdentityTokens(
    appName = "NOVAT-X",
    appTagline = "Minh bạch vận hành · Kết nối Ban Quản Trị",
    defaultBuildingLabel = "NOVAT-X",
    iconForegroundSafeRatio = 66f / 108f,
)

val LocalBqtBrandIdentity = staticCompositionLocalOf { DefaultBqtBrandIdentity }
