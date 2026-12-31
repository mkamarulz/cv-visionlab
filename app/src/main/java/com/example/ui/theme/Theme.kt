package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VisionDarkColorScheme = darkColorScheme(
    primary = OpticalCyan,
    onPrimary = OnOpticalCyan,
    primaryContainer = OpticalCyanContainer,
    onPrimaryContainer = OnOpticalCyanContainer,
    secondary = SignalEmerald,
    onSecondary = OnSignalEmerald,
    secondaryContainer = SignalEmeraldContainer,
    onSecondaryContainer = OnSignalEmeraldContainer,
    tertiary = CalibrationAmber,
    onTertiary = OnCalibrationAmber,
    tertiaryContainer = CalibrationAmberContainer,
    onTertiaryContainer = OnCalibrationAmberContainer,
    error = AlertCoral,
    onError = OnAlertCoral,
    errorContainer = AlertCoralContainer,
    onErrorContainer = DarkOnSurface,
    background = ObsidianBg,
    onBackground = DarkOnSurface,
    surface = SlateSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateContainerLow,
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = SlateContainerHigh,
    surfaceContainerHighest = SlateContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

private val VisionLightColorScheme = lightColorScheme(
    primary = LightOpticalTeal,
    onPrimary = OnLightOpticalTeal,
    primaryContainer = LightOpticalTealContainer,
    onPrimaryContainer = OnLightOpticalTealContainer,
    secondary = LightSignalEmerald,
    onSecondary = CeramicSurface,
    secondaryContainer = LightSignalEmeraldContainer,
    onSecondaryContainer = LightOnSurface,
    tertiary = LightCalibrationAmber,
    onTertiary = CeramicSurface,
    tertiaryContainer = LightCalibrationAmberContainer,
    onTertiaryContainer = LightOnSurface,
    error = LightAlertCoral,
    onError = CeramicSurface,
    background = CeramicBg,
    onBackground = LightOnSurface,
    surface = CeramicSurface,
    onSurface = LightOnSurface,
    surfaceVariant = CeramicSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = CeramicSurface,
    surfaceContainerLow = CeramicBg,
    surfaceContainer = CeramicSurface,
    surfaceContainerHigh = CeramicContainerHigh,
    surfaceContainerHighest = CeramicContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

private val VisionLabShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VisionLabTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) VisionDarkColorScheme else VisionLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = VisionLabTypography,
        shapes = VisionLabShapes,
        content = content
    )
}
