package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SmartVisionDarkColorScheme = darkColorScheme(
    primary = OpticalCyan,
    onPrimary = InkDark,
    primaryContainer = OpticalCyanContainer,
    onPrimaryContainer = OpticalCyan,
    secondary = ElectricIndigo,
    onSecondary = InkDark,
    secondaryContainer = ElectricIndigoContainer,
    onSecondaryContainer = ElectricIndigo,
    tertiary = BioEmerald,
    onTertiary = InkDark,
    tertiaryContainer = BioEmeraldContainer,
    onTertiaryContainer = BioEmerald,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = ObsidianBorder,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSoft,
    error = CoralRose,
    onError = InkDark,
    errorContainer = CoralRoseContainer,
    onErrorContainer = CoralRose,
)

private val SmartVisionShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SmartVisionTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SmartVisionDarkColorScheme,
        typography = SmartVisionTypography,
        shapes = SmartVisionShapes,
        content = content
    )
}
