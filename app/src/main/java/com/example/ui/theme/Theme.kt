package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DocuForgeDarkScheme = darkColorScheme(
    primary = CinemaAmber,
    onPrimary = ObsidianBg,
    primaryContainer = CinemaAmberDark,
    onPrimaryContainer = CinemaAmberSoft,
    secondary = ResearchCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = ResearchCyanDark,
    onSecondaryContainer = ResearchCyanSoft,
    tertiary = VerifiedEmerald,
    onTertiary = ObsidianBg,
    tertiaryContainer = VerifiedEmeraldDark,
    onTertiaryContainer = VerifiedEmeraldSoft,
    background = ObsidianBg,
    onBackground = WarmIvory,
    surface = StudioSurface,
    onSurface = WarmIvory,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = MutedSlateText,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHighest,
    outline = StudioOutline,
    outlineVariant = StudioSurfaceHighest,
    error = StudioError,
    onError = ObsidianBg,
    errorContainer = StudioErrorDark,
    onErrorContainer = WarmIvory
)

private val DocuForgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DocuForgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DocuForgeDarkScheme,
        typography = DocuForgeTypography,
        shapes = DocuForgeShapes,
        content = content
    )
}
