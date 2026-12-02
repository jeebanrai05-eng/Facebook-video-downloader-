package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.data.preferences.ThemeMode

@Immutable
data class AppAccentColors(
    val isDark: Boolean,
    val cyanAccent: Color,
    val cobaltAccent: Color,
    val violetAccent: Color,
    val hdrAccent: Color,
    val dolbyAccent: Color,
    val successAccent: Color,
    val warningAccent: Color,
    val errorAccent: Color,
    val glassSurface: Color,
    val cardBorder: Color,
    val textMuted: Color
)

private val LightAccentColors = AppAccentColors(
    isDark = false,
    cyanAccent = LightPrimary,
    cobaltAccent = LightSecondary,
    violetAccent = LightTertiary,
    hdrAccent = LightHdrAccent,
    dolbyAccent = LightDolbyAccent,
    successAccent = LightSuccess,
    warningAccent = LightWarning,
    errorAccent = LightError,
    glassSurface = LightGlass,
    cardBorder = LightBorder,
    textMuted = LightTextMuted
)

private val DarkAccentColors = AppAccentColors(
    isDark = true,
    cyanAccent = ElectricCyan,
    cobaltAccent = CobaltBlue,
    violetAccent = SpectrumViolet,
    hdrAccent = HdrGold,
    dolbyAccent = DolbyViolet,
    successAccent = EmeraldSuccess,
    warningAccent = AmberWarning,
    errorAccent = CoralError,
    glassSurface = ObsidianGlass,
    cardBorder = ObsidianCardBorder,
    textMuted = TextMuted
)

val LocalAppColors = staticCompositionLocalOf { LightAccentColors }

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F2FA),
    onPrimaryContainer = LightTextPrimary,
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightElevated,
    onSecondaryContainer = LightSecondary,
    tertiary = LightTertiary,
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightDivider,
    error = LightError,
    onError = Color.White
)

private val AmoledDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = PureBlack,
    primaryContainer = CobaltBlue,
    onPrimaryContainer = TextPrimary,
    secondary = CobaltBlue,
    onSecondary = TextPrimary,
    secondaryContainer = ObsidianElevated,
    onSecondaryContainer = ElectricCyan,
    tertiary = SpectrumViolet,
    onTertiary = TextPrimary,
    background = PureBlack,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianCardBorder,
    outlineVariant = ObsidianDivider,
    error = CoralError,
    onError = PureBlack
)

@Composable
fun FacebookDownloaderProTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }

    val colorScheme = if (useDark) AmoledDarkColorScheme else LightColorScheme
    val accentColors = if (useDark) DarkAccentColors else LightAccentColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }

    CompositionLocalProvider(LocalAppColors provides accentColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            content = content
        )
    }
}
