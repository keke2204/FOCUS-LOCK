package com.focuslock.core.designsystem.theme

import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.RoundedCornerShape
import com.focuslock.core.common.model.ThemeMode

@Immutable
data class FocusLockMotionPolicy(
    val reduceMotion: Boolean
) {
    val screenTransitionMs: Int get() = if (reduceMotion) 0 else 200
    val buttonFeedbackMs: Int get() = if (reduceMotion) 0 else 120
}

@Immutable
data class FocusLockExtendedColors(
    val background: Color,
    val secondarySurface: Color,
    val elevatedSurface: Color,
    val primaryAccent: Color,
    val onPrimaryAccent: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val warning: Color,
    val error: Color,
    val divider: Color
)

val LocalFocusLockColors = staticCompositionLocalOf {
    FocusLockExtendedColors(
        background = FocusLockColors.MainBackground,
        secondarySurface = FocusLockColors.SecondarySurface,
        elevatedSurface = FocusLockColors.ElevatedSurface,
        primaryAccent = FocusLockColors.PrimaryAccent,
        onPrimaryAccent = FocusLockColors.OnPrimaryAccent,
        primaryText = FocusLockColors.PrimaryText,
        secondaryText = FocusLockColors.SecondaryText,
        warning = FocusLockColors.Warning,
        error = FocusLockColors.Error,
        divider = FocusLockColors.Divider
    )
}

val LocalFocusLockMotion = staticCompositionLocalOf {
    FocusLockMotionPolicy(reduceMotion = false)
}

private val FocusLockShapes = Shapes(
    small = RoundedCornerShape(FocusLockSpacing.RadiusSmall),
    medium = RoundedCornerShape(FocusLockSpacing.RadiusStandard),
    large = RoundedCornerShape(FocusLockSpacing.RadiusLarge)
)

@Composable
fun FocusLockTheme(
    themeMode: ThemeMode = ThemeMode.PRECISION_DARK,
    forceReduceMotion: Boolean? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemReduceMotion = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)

    val motionPolicy = FocusLockMotionPolicy(
        reduceMotion = forceReduceMotion ?: systemReduceMotion
    )

    val bg = when (themeMode) {
        ThemeMode.PRECISION_DARK -> FocusLockColors.MainBackground
        ThemeMode.TRUE_BLACK -> FocusLockColors.TrueBlackBackground
    }

    val extendedColors = FocusLockExtendedColors(
        background = bg,
        secondarySurface = FocusLockColors.SecondarySurface,
        elevatedSurface = FocusLockColors.ElevatedSurface,
        primaryAccent = FocusLockColors.PrimaryAccent,
        onPrimaryAccent = FocusLockColors.OnPrimaryAccent,
        primaryText = FocusLockColors.PrimaryText,
        secondaryText = FocusLockColors.SecondaryText,
        warning = FocusLockColors.Warning,
        error = FocusLockColors.Error,
        divider = FocusLockColors.Divider
    )

    val colorScheme = darkColorScheme(
        primary = extendedColors.primaryAccent,
        onPrimary = extendedColors.onPrimaryAccent,
        secondary = extendedColors.elevatedSurface,
        onSecondary = extendedColors.primaryText,
        background = extendedColors.background,
        onBackground = extendedColors.primaryText,
        surface = extendedColors.secondarySurface,
        onSurface = extendedColors.primaryText,
        surfaceVariant = extendedColors.elevatedSurface,
        onSurfaceVariant = extendedColors.secondaryText,
        outline = extendedColors.divider,
        error = extendedColors.error,
        onError = extendedColors.background
    )

    CompositionLocalProvider(
        LocalFocusLockColors provides extendedColors,
        LocalFocusLockMotion provides motionPolicy
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FocusLockMaterialTypography,
            shapes = FocusLockShapes,
            content = content
        )
    }
}
