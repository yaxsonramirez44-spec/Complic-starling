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

private val ForgeDarkColorScheme = darkColorScheme(
    primary = CopperPrimary,
    onPrimary = OnCopperDark,
    primaryContainer = CopperContainerDark,
    onPrimaryContainer = CopperPrimaryBright,
    secondary = StarlingCyan,
    onSecondary = OnStarlingCyan,
    secondaryContainer = StarlingCyanContainer,
    onSecondaryContainer = StarlingCyan,
    tertiary = EmberOrange,
    onTertiary = Color(0xFF3B0814),
    tertiaryContainer = Color(0xFF4C1321),
    onTertiaryContainer = Color(0xFFFFD9DF),
    background = ObsidianBase,
    onBackground = Color(0xFFF1F5F9),
    surface = ObsidianSurface,
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = ObsidianBase,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = ErrorCoral,
    onError = Color(0xFF3F0B0B)
)

private val ForgeLightColorScheme = lightColorScheme(
    primary = LightCopperPrimary,
    onPrimary = Color.White,
    primaryContainer = LightCopperContainer,
    onPrimaryContainer = Color(0xFF451A03),
    secondary = LightCyanSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightCyanContainer,
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = Color(0xFFBE123C),
    onTertiary = Color.White,
    background = LightParchment,
    onBackground = LightInk,
    surface = LightSurface,
    onSurface = LightInk,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = LightMutedInk,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceHigh,
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0)
)

val ForgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StarlingForgeTheme(
    darkTheme: Boolean = true, // Obsidian developer forge aesthetic by default, toggleable or system-aware
    followSystemTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = if (followSystemTheme) isSystemInDarkTheme() else darkTheme
    val colorScheme = if (isDark) ForgeDarkColorScheme else ForgeLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = ForgeShapes,
        content = content
    )
}
