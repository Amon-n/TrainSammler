package de.amon.trainsammler.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import de.amon.trainsammler.data.shared.DesignTokensDto

/**
 * Zentrales Material-3-Theme von TrainSammler.
 * Dynamic Color ist bewusst standardmäßig deaktiviert (`false`), damit das
 * verbindliche Signalrot-Markendesign nicht durch Hintergrundbilder überschrieben wird.
 */
@Composable
fun TrainSammlerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    designTokens: DesignTokensDto? = null,
    content: @Composable () -> Unit,
) {
    val extendedColors = remember(designTokens, darkTheme) {
        if (designTokens != null) {
            TrainSammlerExtendedColors.fromTokens(designTokens, darkTheme)
        } else {
            TrainSammlerExtendedColors.previewDefaults(darkTheme)
        }
    }
    val spacing = remember(designTokens) {
        if (designTokens != null) TrainSammlerSpacing.fromTokens(designTokens) else TrainSammlerSpacing()
    }
    val radii = remember(designTokens) {
        if (designTokens != null) TrainSammlerRadii.fromTokens(designTokens) else TrainSammlerRadii()
    }
    val colorScheme = remember(extendedColors, darkTheme) {
        if (darkTheme) buildDarkColorScheme(extendedColors) else buildLightColorScheme(extendedColors)
    }
    val shapes = remember(radii) {
        Shapes(
            small = RoundedCornerShape(radii.chip),
            medium = RoundedCornerShape(radii.tile),
            large = RoundedCornerShape(radii.card),
            extraLarge = RoundedCornerShape(radii.modal),
        )
    }

    CompositionLocalProvider(
        LocalTrainSammlerColors provides extendedColors,
        LocalTrainSammlerSpacing provides spacing,
        LocalTrainSammlerRadii provides radii,
        LocalTrainSammlerTypography provides TrainSammlerExtraTypography(),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TrainSammlerMaterialTypography,
            shapes = shapes,
            content = content,
        )
    }
}

object TrainSammlerTheme {
    val colors: TrainSammlerExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalTrainSammlerColors.current

    val spacing: TrainSammlerSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalTrainSammlerSpacing.current

    val radii: TrainSammlerRadii
        @Composable
        @ReadOnlyComposable
        get() = LocalTrainSammlerRadii.current

    val typography: TrainSammlerExtraTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalTrainSammlerTypography.current
}
