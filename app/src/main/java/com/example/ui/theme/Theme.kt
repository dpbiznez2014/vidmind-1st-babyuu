package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

private val VideoMindLightColorScheme = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = CrispWhite,
    primaryContainer = ElectricBlueSoft,
    onPrimaryContainer = DeepNavy,
    secondary = SubtleViolet,
    onSecondary = CrispWhite,
    secondaryContainer = VioletSoft,
    onSecondaryContainer = DeepNavy,
    tertiary = SkyAccent,
    onTertiary = DeepNavy,
    background = SoftSnow,
    onBackground = SlateText,
    surface = CrispWhite,
    onSurface = SlateText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = SlateMuted,
    outline = SlateOutline,
    error = ErrorRed,
    onError = CrispWhite
)

private val VideoMindDarkColorScheme = darkColorScheme(
    primary = ElectricBlueBright,
    onPrimary = CrispWhite,
    primaryContainer = DeepNavyContainer,
    onPrimaryContainer = ElectricBlueSoft,
    secondary = VioletBright,
    onSecondary = DeepNavy,
    secondaryContainer = ColorTokens.VioletDarkContainer,
    onSecondaryContainer = VioletSoft,
    tertiary = SkyAccent,
    onTertiary = DeepNavy,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DeepNavySurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DeepNavyContainer,
    onSurfaceVariant = DarkTextMuted,
    outline = DarkOutline,
    error = ErrorRed,
    onError = CrispWhite
)

private object ColorTokens {
    val VioletDarkContainer = androidx.compose.ui.graphics.Color(0xFF2D1B69)
}

val VideoMindShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VideoMindTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDarkTheme) VideoMindDarkColorScheme else VideoMindLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = VideoMindTypography,
        shapes = VideoMindShapes,
        content = content
    )
}
