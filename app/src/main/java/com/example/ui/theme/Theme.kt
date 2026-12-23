package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.ThemeMode

@Immutable
data class CallVaultAccentColors(
    val recActive: Color,
    val recContainer: Color,
    val onRecContainer: Color,
    val incoming: Color,
    val outgoing: Color,
    val manual: Color,
    val imported: Color,
    val star: Color,
    val heroTextPrimary: Color,
    val heroTextSecondary: Color,
    val subtleSurface: Color
)

private val DarkAccents = CallVaultAccentColors(
    recActive = SignalCoral,
    recContainer = SignalCoralContainer,
    onRecContainer = OnSignalCoralContainer,
    incoming = StudioTeal,
    outgoing = StudioBlue,
    manual = StudioAmber,
    imported = StudioViolet,
    star = StudioAmber,
    heroTextPrimary = Color(0xFFF4F8FA),
    heroTextSecondary = Color(0xFFB3C5CF),
    subtleSurface = ObsidianSurfaceHigh
)

private val LightAccents = CallVaultAccentColors(
    recActive = DeepCoral,
    recContainer = DeepCoralContainer,
    onRecContainer = OnDeepCoralContainer,
    incoming = DeepTeal,
    outgoing = DeepBlue,
    manual = DeepAmber,
    imported = DeepViolet,
    star = DeepAmber,
    heroTextPrimary = Color(0xFFF4F8FA),
    heroTextSecondary = Color(0xFFB7CCD6),
    subtleSurface = AlabasterSurfaceHigh
)

val LocalCallVaultAccents = staticCompositionLocalOf { DarkAccents }

object CallVaultThemeTokens {
    val accents: CallVaultAccentColors
        @Composable
        get() = LocalCallVaultAccents.current
}

private val DarkColorScheme = darkColorScheme(
    primary = StudioTeal,
    onPrimary = OnStudioTeal,
    primaryContainer = StudioTealContainer,
    onPrimaryContainer = OnStudioTealContainer,
    secondary = StudioBlue,
    onSecondary = Color(0xFF061B38),
    secondaryContainer = Color(0xFF152946),
    onSecondaryContainer = Color(0xFFD0E3FF),
    tertiary = SignalCoral,
    onTertiary = Color(0xFF33040A),
    tertiaryContainer = SignalCoralContainer,
    onTertiaryContainer = OnSignalCoralContainer,
    error = SignalCoral,
    onError = Color(0xFF35050A),
    errorContainer = SignalCoralContainer,
    onErrorContainer = OnSignalCoralContainer,
    background = ObsidianBg,
    onBackground = InkLight,
    surface = ObsidianSurface,
    onSurface = InkLight,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2B3645),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSoft
)

private val LightColorScheme = lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    primaryContainer = DeepTealContainer,
    onPrimaryContainer = OnDeepTealContainer,
    secondary = DeepBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF102A6B),
    tertiary = DeepCoral,
    onTertiary = Color.White,
    tertiaryContainer = DeepCoralContainer,
    onTertiaryContainer = OnDeepCoralContainer,
    error = DeepCoral,
    onError = Color.White,
    errorContainer = DeepCoralContainer,
    onErrorContainer = OnDeepCoralContainer,
    background = AlabasterBg,
    onBackground = InkDark,
    surface = AlabasterSurface,
    onSurface = InkDark,
    surfaceVariant = AlabasterSurfaceHigh,
    onSurfaceVariant = InkDarkMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = AlabasterSurface,
    surfaceContainer = AlabasterSurfaceHigh,
    surfaceContainerHigh = AlabasterSurfaceHighest,
    surfaceContainerHighest = Color(0xFFD3DEE5),
    outline = AlabasterOutline,
    outlineVariant = AlabasterOutlineSoft
)

private val CallVaultShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CallVaultTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val accents = if (isDark) DarkAccents else LightAccents

    CompositionLocalProvider(LocalCallVaultAccents provides accents) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CallVaultTypography,
            shapes = CallVaultShapes,
            content = content
        )
    }
}
