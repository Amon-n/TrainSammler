package de.amon.trainsammler

import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.designsystem.theme.TrainSammlerExtendedColors
import de.amon.trainsammler.designsystem.theme.TrainSammlerRadii
import de.amon.trainsammler.designsystem.theme.TrainSammlerSpacing
import org.junit.Assert.assertEquals
import org.junit.Test

class DesignTokensParsingTest {
    private val loader = SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir()))

    @Test
    fun parsesBrandAndAlphaColorsFromRgbaWithoutHexByteOrderBugs() {
        val tokens = loader.loadDesignTokens()
        val light = TrainSammlerExtendedColors.fromTokens(tokens, darkTheme = false)
        val dark = TrainSammlerExtendedColors.fromTokens(tokens, darkTheme = true)

        // Signalrot #EC0016
        assertEquals(0xEC / 255f, light.signalRed.red, 0.005f)
        assertEquals(0f, light.signalRed.green, 0.005f)
        assertEquals(0x16 / 255f, light.signalRed.blue, 0.005f)
        assertEquals(1f, light.signalRed.alpha, 0.001f)

        // brandFill Light (#D90015) / Dark (#DF0F22)
        assertEquals(0xD9 / 255f, light.brandFill.red, 0.005f)
        assertEquals(0xDF / 255f, dark.brandFill.red, 0.005f)

        // brandText Light (#C80013) / Dark (#FF5A67)
        assertEquals(0xC8 / 255f, light.brandText.red, 0.005f)
        assertEquals(1f, dark.brandText.red, 0.005f)

        // 8-stellige #RRGGBBAA Tokens dürfen Alpha nicht als Rot fehlinterpretieren
        assertEquals(0.28f, light.legendaryGlow.alpha, 0.005f)
        assertEquals(0.35f, dark.legendaryGlow.alpha, 0.005f)
        assertEquals(0.09f, light.progressTrack.alpha, 0.005f)
        assertEquals(0.18f, dark.progressTrack.alpha, 0.005f)

        // cardPhotoScrim Stops
        assertEquals(4, light.cardPhotoScrimStops.size)
        assertEquals(0f, light.cardPhotoScrimStops.first().second.alpha, 0.001f)
        assertEquals(0.88f, light.cardPhotoScrimStops.last().second.alpha, 0.005f)

        val spacing = TrainSammlerSpacing.fromTokens(tokens)
        val radii = TrainSammlerRadii.fromTokens(tokens)
        assertEquals(16f, spacing.md.value, 0.01f)
        assertEquals(16f, radii.card.value, 0.01f)
    }
}
