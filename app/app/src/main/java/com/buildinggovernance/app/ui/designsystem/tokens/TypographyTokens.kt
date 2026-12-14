package com.buildinggovernance.app.ui.designsystem.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Typography scale designed for BQT governance readability (base body 15sp, tabular figures).
 * Uses system sans-serif fallback until Inter font binaries are bundled in res/font.
 */
val BqtFontFamily: FontFamily = FontFamily.SansSerif

@Immutable
data class BqtTypographyTokens(
    val displayKpi: TextStyle,
    val headingPage: TextStyle,
    val headingSection: TextStyle,
    val titleCard: TextStyle,
    val titleGroup: TextStyle,
    val bodyLg: TextStyle,
    val bodyMd: TextStyle,
    val bodySm: TextStyle,
    val labelBtn: TextStyle,
    val labelBadge: TextStyle,
    val captionNav: TextStyle,
)

val DefaultBqtTypography = BqtTypographyTokens(
    displayKpi = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum, lnum",
    ),
    headingPage = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.025).em,
    ),
    headingSection = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.02).em,
    ),
    titleCard = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.015).em,
    ),
    titleGroup = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.01).em,
    ),
    bodyLg = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.01).em,
    ),
    bodyMd = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.005).em,
    ),
    bodySm = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.em,
    ),
    labelBtn = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.005).em,
    ),
    labelBadge = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.01.em,
    ),
    captionNav = TextStyle(
        fontFamily = BqtFontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.01.em,
    ),
)

/**
 * Enforces tabular lining figures (`tnum, lnum`) for financial amounts, apartment codes, dates, and percentages.
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum, lnum")
