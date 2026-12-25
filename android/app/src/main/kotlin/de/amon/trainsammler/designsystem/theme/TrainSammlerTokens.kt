package de.amon.trainsammler.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.data.shared.AdaptiveColorDto
import de.amon.trainsammler.data.shared.ColorValueDto
import de.amon.trainsammler.data.shared.DesignTokensDto
import de.amon.trainsammler.data.shared.GradientDto

/**
 * Konvertiert einen `ColorValueDto` zuverlässig in eine Compose-`Color`.
 * Verwendet bewusst das `rgba`-Array ([r, g, b, a] in 0.0..1.0), da 8-stellige
 * Hex-Strings in `shared/design/tokens.json` im `#RRGGBBAA`-Format (CSS/iOS) vorliegen
 * und nicht im Android-Format `#AARRGGBB`.
 */
fun ColorValueDto.toComposeColor(): Color {
    require(rgba.size == 4) { "ColorValueDto benötigt genau 4 RGBA-Komponenten: $rgba" }
    return Color(
        red = rgba[0].toFloat().coerceIn(0f, 1f),
        green = rgba[1].toFloat().coerceIn(0f, 1f),
        blue = rgba[2].toFloat().coerceIn(0f, 1f),
        alpha = rgba[3].toFloat().coerceIn(0f, 1f),
    )
}

fun GradientDto.toComposeColorStops(): Array<Pair<Float, Color>> =
    stops.map { stop ->
        stop.location.toFloat().coerceIn(0f, 1f) to
            Color(
                red = stop.rgba[0].toFloat().coerceIn(0f, 1f),
                green = stop.rgba[1].toFloat().coerceIn(0f, 1f),
                blue = stop.rgba[2].toFloat().coerceIn(0f, 1f),
                alpha = stop.rgba[3].toFloat().coerceIn(0f, 1f),
            )
    }.toTypedArray()

@Immutable
data class TrainSammlerExtendedColors(
    val signalRed: Color,
    val brandFill: Color,
    val brandText: Color,
    val success: Color,
    val successFill: Color,
    val gold: Color,
    val goldFill: Color,
    val legendaryGlow: Color,
    val uncommon: Color,
    val rare: Color,
    val warning: Color,
    val warningFill: Color,
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val tileBackground: Color,
    val chipBackground: Color,
    val progressTrack: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val brandHeroStops: List<Pair<Float, Color>>,
    val legendaryBorderStops: List<Pair<Float, Color>>,
    val cardPhotoScrimStops: List<Pair<Float, Color>>,
) {
    val brandHeroBrush: Brush
        get() = Brush.linearGradient(colorStops = brandHeroStops.toTypedArray())

    val legendaryBorderBrush: Brush
        get() = Brush.linearGradient(colorStops = legendaryBorderStops.toTypedArray())

    val cardPhotoScrimBrush: Brush
        get() = Brush.verticalGradient(colorStops = cardPhotoScrimStops.toTypedArray())

    companion object {
        private fun AdaptiveColorDto.pick(darkTheme: Boolean): Color =
            (if (darkTheme) dark else light).toComposeColor()

        fun fromTokens(tokens: DesignTokensDto, darkTheme: Boolean): TrainSammlerExtendedColors {
            val adaptive = tokens.colors.adaptive
            val solid = tokens.colors.solid
            val gradients = tokens.colors.gradients

            fun reqAdaptive(key: String): Color =
                adaptive.getValue(key).pick(darkTheme)

            fun reqSolid(key: String): Color =
                solid.getValue(key).toComposeColor()

            fun reqStops(key: String): List<Pair<Float, Color>> =
                gradients.getValue(key).toComposeColorStops().toList()

            return TrainSammlerExtendedColors(
                signalRed = reqSolid("signalRed"),
                brandFill = reqAdaptive("brandFill"),
                brandText = reqAdaptive("brandText"),
                success = reqAdaptive("success"),
                successFill = reqSolid("successFill"),
                gold = reqAdaptive("gold"),
                goldFill = reqSolid("goldFill"),
                legendaryGlow = reqAdaptive("legendaryGlow"),
                uncommon = reqAdaptive("uncommon"),
                rare = reqAdaptive("rare"),
                warning = reqAdaptive("warning"),
                warningFill = reqSolid("warningFill"),
                canvas = reqAdaptive("canvas"),
                surface = reqAdaptive("surface"),
                surfaceElevated = reqAdaptive("surfaceElevated"),
                tileBackground = reqAdaptive("tileBackground"),
                chipBackground = reqAdaptive("chipBackground"),
                progressTrack = reqAdaptive("progressTrack"),
                borderSubtle = reqAdaptive("borderSubtle"),
                borderStrong = reqAdaptive("borderStrong"),
                brandHeroStops = reqStops("brandHeroGradient"),
                legendaryBorderStops = reqStops("legendaryBorderGradient"),
                cardPhotoScrimStops = reqStops("cardPhotoScrim"),
            )
        }

        // Fallback-Werte ausschließlich für Compose-@Preview ohne Application-Kontext.
        // Zur Laufzeit werden immer die Werte aus `shared/design/tokens.json` geladen.
        fun previewDefaults(darkTheme: Boolean): TrainSammlerExtendedColors =
            if (darkTheme) {
                TrainSammlerExtendedColors(
                    signalRed = Color(0xFFEC0016),
                    brandFill = Color(0xFFDF0F22),
                    brandText = Color(0xFFFF5A67),
                    success = Color(0xFF47D180),
                    successFill = Color(0xFF177A3D),
                    gold = Color(0xFFF5C442),
                    goldFill = Color(0xFF8F5C00),
                    legendaryGlow = Color(0.96f, 0.78f, 0.26f, 0.35f),
                    uncommon = Color(0xFF61C7E6),
                    rare = Color(0xFFA3A1FA),
                    warning = Color(0xFFFCB047),
                    warningFill = Color(0xFFA35400),
                    canvas = Color(0xFF0B0B0E),
                    surface = Color(0xFF18181D),
                    surfaceElevated = Color(0xFF222229),
                    tileBackground = Color(0xFF131318),
                    chipBackground = Color(0xFF1E1E24),
                    progressTrack = Color(1f, 1f, 1f, 0.18f),
                    borderSubtle = Color(1f, 1f, 1f, 0.09f),
                    borderStrong = Color(1f, 1f, 1f, 0.18f),
                    brandHeroStops = listOf(0f to Color(0xFFEC0016), 1f to Color(0xFFA80010)),
                    legendaryBorderStops = listOf(
                        0f to Color(0xFFF7D96B),
                        0.25f to Color(0xFFD49E1F),
                        0.5f to Color(0xFFFFE68F),
                        0.75f to Color(0xFFB88014),
                        1f to Color(0xFFEDC44C),
                    ),
                    cardPhotoScrimStops = listOf(
                        0f to Color(0f, 0f, 0f, 0f),
                        0.42f to Color(0f, 0f, 0f, 0.08f),
                        0.74f to Color(0f, 0f, 0f, 0.62f),
                        1f to Color(0f, 0f, 0f, 0.88f),
                    ),
                )
            } else {
                TrainSammlerExtendedColors(
                    signalRed = Color(0xFFEC0016),
                    brandFill = Color(0xFFD90015),
                    brandText = Color(0xFFC80013),
                    success = Color(0xFF177A3D),
                    successFill = Color(0xFF177A3D),
                    gold = Color(0xFF8F5C00),
                    goldFill = Color(0xFF8F5C00),
                    legendaryGlow = Color(0.85f, 0.64f, 0.10f, 0.28f),
                    uncommon = Color(0xFF176B8A),
                    rare = Color(0xFF524CC2),
                    warning = Color(0xFFA35400),
                    warningFill = Color(0xFFA35400),
                    canvas = Color(0xFFF6F6F8),
                    surface = Color(0xFFFFFFFF),
                    surfaceElevated = Color(0xFFEEEEF2),
                    tileBackground = Color(0xFFFFFFFF),
                    chipBackground = Color(0xFFEAEAEE),
                    progressTrack = Color(0f, 0f, 0f, 0.09f),
                    borderSubtle = Color(0f, 0f, 0f, 0.07f),
                    borderStrong = Color(0f, 0f, 0f, 0.14f),
                    brandHeroStops = listOf(0f to Color(0xFFEC0016), 1f to Color(0xFFA80010)),
                    legendaryBorderStops = listOf(
                        0f to Color(0xFFF7D96B),
                        0.25f to Color(0xFFD49E1F),
                        0.5f to Color(0xFFFFE68F),
                        0.75f to Color(0xFFB88014),
                        1f to Color(0xFFEDC44C),
                    ),
                    cardPhotoScrimStops = listOf(
                        0f to Color(0f, 0f, 0f, 0f),
                        0.42f to Color(0f, 0f, 0f, 0.08f),
                        0.74f to Color(0f, 0f, 0f, 0.62f),
                        1f to Color(0f, 0f, 0f, 0.88f),
                    ),
                )
            }
    }
}

@Immutable
data class TrainSammlerSpacing(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
) {
    companion object {
        fun fromTokens(tokens: DesignTokensDto): TrainSammlerSpacing = TrainSammlerSpacing(
            xxs = (tokens.spacing["xxs"] ?: 4.0).dp,
            xs = (tokens.spacing["xs"] ?: 8.0).dp,
            sm = (tokens.spacing["sm"] ?: 12.0).dp,
            md = (tokens.spacing["md"] ?: 16.0).dp,
            lg = (tokens.spacing["lg"] ?: 20.0).dp,
            xl = (tokens.spacing["xl"] ?: 24.0).dp,
            xxl = (tokens.spacing["xxl"] ?: 32.0).dp,
        )
    }
}

@Immutable
data class TrainSammlerRadii(
    val chip: Dp = 10.dp,
    val tile: Dp = 12.dp,
    val card: Dp = 16.dp,
    val hero: Dp = 20.dp,
    val modal: Dp = 24.dp,
) {
    companion object {
        fun fromTokens(tokens: DesignTokensDto): TrainSammlerRadii = TrainSammlerRadii(
            chip = (tokens.radius["chip"] ?: 10.0).dp,
            tile = (tokens.radius["tile"] ?: 12.0).dp,
            card = (tokens.radius["card"] ?: 16.0).dp,
            hero = (tokens.radius["hero"] ?: 20.0).dp,
            modal = (tokens.radius["modal"] ?: 24.0).dp,
        )
    }
}

val LocalTrainSammlerColors = staticCompositionLocalOf {
    TrainSammlerExtendedColors.previewDefaults(darkTheme = false)
}

val LocalTrainSammlerSpacing = staticCompositionLocalOf {
    TrainSammlerSpacing()
}

val LocalTrainSammlerRadii = staticCompositionLocalOf {
    TrainSammlerRadii()
}
