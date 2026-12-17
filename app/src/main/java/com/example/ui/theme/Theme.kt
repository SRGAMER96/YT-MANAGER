package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioCyan,
    onPrimary = StudioVoidNavy,
    primaryContainer = StudioBlueDeep,
    onPrimaryContainer = StudioTextPrimary,
    secondary = StudioElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = StudioGlassNavy,
    onSecondaryContainer = StudioTextPrimary,
    tertiary = StudioViolet,
    onTertiary = Color.White,
    tertiaryContainer = StudioVioletDeep,
    onTertiaryContainer = StudioTextPrimary,
    background = StudioVoidNavy,
    onBackground = StudioTextPrimary,
    surface = StudioDeepNavy,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioCardNavy,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioVoidNavy,
    surfaceContainerLow = StudioDeepNavy,
    surfaceContainer = StudioCardNavy,
    surfaceContainerHigh = StudioGlassNavy,
    surfaceContainerHighest = Color(0xFF1F2F56),
    outline = StudioBorderNavy,
    outlineVariant = Color(0xFF1B294A),
    error = StudioCrimson,
    onError = Color.White,
    errorContainer = StudioCrimsonMuted,
    onErrorContainer = Color(0xFFFEE2E2),
)

private val StudioLightColorScheme = lightColorScheme(
    primary = StudioBlueDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = StudioLightOnSurface,
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = StudioLightSurfaceVariant,
    onSecondaryContainer = StudioLightOnSurface,
    tertiary = StudioVioletDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEDE9FE),
    onTertiaryContainer = StudioLightOnSurface,
    background = StudioLightBackground,
    onBackground = StudioLightOnSurface,
    surface = StudioLightSurface,
    onSurface = StudioLightOnSurface,
    surfaceVariant = StudioLightSurfaceVariant,
    onSurfaceVariant = StudioLightOnSurfaceVariant,
    outline = StudioLightOutline,
    outlineVariant = Color(0xFFE2E8F0),
    error = StudioCrimson,
    onError = Color.White,
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun YouTubeManagerTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content,
    )
}
