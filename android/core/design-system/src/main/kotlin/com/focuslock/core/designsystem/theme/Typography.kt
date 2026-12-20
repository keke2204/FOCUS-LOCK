package com.focuslock.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Typography scale matching Specification Section 4.2:
 * - Large timer: 56sp (range 48–64sp) monospace with tabular numerals
 * - Display: 32sp
 * - Screen title: 26sp
 * - Section title: 18sp
 * - Body: 14–16sp
 * - Metadata: 12sp
 */
object FocusLockTextStyles {
    val LargeTimer = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 56.sp,
        lineHeight = 62.sp,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum"
    )

    val MediumTimer = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    )

    val Display = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp
    )

    val ScreenTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp
    )

    val SectionTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    )

    val BodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    )

    val Body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )

    val Metadata = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    )

    val TabularMetric = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    )
}

val FocusLockMaterialTypography = Typography(
    displayLarge = FocusLockTextStyles.LargeTimer,
    displayMedium = FocusLockTextStyles.Display,
    headlineMedium = FocusLockTextStyles.ScreenTitle,
    titleLarge = FocusLockTextStyles.SectionTitle,
    titleMedium = FocusLockTextStyles.BodyLarge,
    bodyLarge = FocusLockTextStyles.BodyLarge,
    bodyMedium = FocusLockTextStyles.Body,
    labelMedium = FocusLockTextStyles.Metadata,
    labelSmall = FocusLockTextStyles.Metadata
)
