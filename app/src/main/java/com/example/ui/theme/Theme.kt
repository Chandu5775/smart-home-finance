package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = OnNavy,
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = NavyPrimary,
    secondary = TealSecondary,
    onSecondary = Color.White,
    secondaryContainer = TealContainer,
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = EmeraldPositiveDark,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = Color(0xFF022C22),
    error = CoralNegative,
    onError = Color.White,
    errorContainer = CoralContainer,
    onErrorContainer = Color(0xFF7F1D1D),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = Color(0xFFE2E8F0)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF06152B),
    primaryContainer = NavyContainer,
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = TealBright,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = TealDarkContainer,
    onSecondaryContainer = TealContainer,
    tertiary = EmeraldPositive,
    onTertiary = Color(0xFF022C22),
    tertiaryContainer = EmeraldDarkContainer,
    onTertiaryContainer = EmeraldContainer,
    error = CoralNegativeLight,
    onError = Color(0xFF450A0A),
    errorContainer = CoralDarkContainer,
    onErrorContainer = CoralContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF1E3554)
)

val SmartHomeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SmartHomeFinanceTheme(
    themeMode: String = "SYSTEM",
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SmartHomeTypography,
        shapes = SmartHomeShapes,
        content = content
    )
}
