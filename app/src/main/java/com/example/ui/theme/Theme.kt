package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val HealthFileDarkColorScheme = darkColorScheme(
    primary = HealthPrimary,
    onPrimary = HealthOnPrimary,
    primaryContainer = HealthPrimaryContainer,
    onPrimaryContainer = HealthOnPrimaryContainer,
    secondary = HealthSecondary,
    onSecondary = HealthOnSecondary,
    secondaryContainer = HealthSecondaryContainer,
    onSecondaryContainer = HealthOnSecondaryContainer,
    tertiary = HealthTertiary,
    onTertiary = HealthOnTertiary,
    tertiaryContainer = HealthTertiaryContainer,
    onTertiaryContainer = HealthOnTertiaryContainer,
    background = HealthBg,
    onBackground = HealthTextPrimary,
    surface = HealthSurface,
    onSurface = HealthTextPrimary,
    surfaceVariant = HealthSurfaceHigh,
    onSurfaceVariant = HealthTextSecondary,
    surfaceContainerLowest = HealthSurfaceLowest,
    surfaceContainerLow = HealthSurface,
    surfaceContainer = HealthSurfaceHigh,
    surfaceContainerHigh = HealthSurfaceHighest,
    surfaceContainerHighest = HealthOutline,
    outline = HealthOutline,
    outlineVariant = HealthOutlineSubtle,
    error = HealthError,
    onError = HealthOnError,
    errorContainer = HealthErrorContainer,
    onErrorContainer = HealthOnErrorContainer,
)

private val HealthFileShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun HealthFileTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = HealthFileDarkColorScheme,
        typography = HealthFileTypography,
        shapes = HealthFileShapes,
        content = content,
    )
}
