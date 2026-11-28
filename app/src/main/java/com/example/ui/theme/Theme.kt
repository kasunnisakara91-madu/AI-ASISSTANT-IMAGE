package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AIAssistantDarkScheme =
  darkColorScheme(
    primary = ElectricViolet,
    onPrimary = TextPrimary,
    primaryContainer = VioletContainer,
    onPrimaryContainer = VioletSoft,
    secondary = NeonCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = NeonCyan,
    tertiary = IndigoAccent,
    onTertiary = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceGlass,
    surfaceContainerHighest = SurfaceHighlight,
    outline = BorderSubtle,
    outlineVariant = BorderSubtle.copy(alpha = 0.55f),
    error = ErrorCoral,
    onError = TextPrimary,
    errorContainer = ErrorContainer,
    onErrorContainer = ErrorCoral,
  )

val AppShapes =
  Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun AIAssistantTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = AIAssistantDarkScheme,
    typography = Typography,
    shapes = AppShapes,
    content = content,
  )
}
