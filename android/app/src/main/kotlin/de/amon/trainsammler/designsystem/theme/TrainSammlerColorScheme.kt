package de.amon.trainsammler.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

fun buildLightColorScheme(colors: TrainSammlerExtendedColors): ColorScheme =
    lightColorScheme(
        primary = colors.brandFill,
        onPrimary = Color.White,
        primaryContainer = colors.brandFill.copy(alpha = 0.12f),
        onPrimaryContainer = colors.brandText,
        secondary = colors.brandText,
        onSecondary = Color.White,
        secondaryContainer = colors.chipBackground,
        onSecondaryContainer = colors.brandText,
        tertiary = colors.gold,
        onTertiary = Color.White,
        background = colors.canvas,
        onBackground = Color(0xFF111114),
        surface = colors.surface,
        onSurface = Color(0xFF111114),
        surfaceVariant = colors.surfaceElevated,
        onSurfaceVariant = Color(0xFF54545E),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = colors.surface,
        surfaceContainer = colors.surface,
        surfaceContainerHigh = colors.surfaceElevated,
        surfaceContainerHighest = colors.chipBackground,
        outline = colors.borderStrong,
        outlineVariant = colors.borderSubtle,
        error = colors.brandText,
        onError = Color.White,
    )

fun buildDarkColorScheme(colors: TrainSammlerExtendedColors): ColorScheme =
    darkColorScheme(
        primary = colors.brandFill,
        onPrimary = Color.White,
        primaryContainer = colors.brandFill.copy(alpha = 0.22f),
        onPrimaryContainer = colors.brandText,
        secondary = colors.brandText,
        onSecondary = Color(0xFF18181D),
        secondaryContainer = colors.chipBackground,
        onSecondaryContainer = colors.brandText,
        tertiary = colors.gold,
        onTertiary = Color(0xFF18181D),
        background = colors.canvas,
        onBackground = Color(0xFFF5F5F7),
        surface = colors.surface,
        onSurface = Color(0xFFF5F5F7),
        surfaceVariant = colors.surfaceElevated,
        onSurfaceVariant = Color(0xFFA5A5B0),
        surfaceContainerLowest = Color(0xFF0B0B0E),
        surfaceContainerLow = colors.tileBackground,
        surfaceContainer = colors.surface,
        surfaceContainerHigh = colors.surfaceElevated,
        surfaceContainerHighest = Color(0xFF2B2B33),
        outline = colors.borderStrong,
        outlineVariant = colors.borderSubtle,
        error = colors.brandText,
        onError = Color(0xFF18181D),
    )
