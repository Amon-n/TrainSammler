package de.amon.trainsammler.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.TrainPhoto

/**
 * Lädt Katalogfotos offline über Coil 3 direkt aus `file:///android_asset/shared/assets/trains/`
 * und wendet den kuratierten `focalPoint` aus `shared/catalog/photos.json` exakt wie iOS an:
 * `horizontalBias = x * 2 - 1` (-1 = links, 0 = mittig, +1 = rechts).
 */
@Composable
fun TrainPhotoImage(
    photo: TrainPhoto,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    isMonochrome: Boolean = false,
) {
    val alignment = remember(photo.focalPoint) {
        BiasAlignment(
            horizontalBias = (photo.focalPoint.x * 2f - 1f).coerceIn(-1f, 1f),
            verticalBias = (photo.focalPoint.y * 2f - 1f).coerceIn(-1f, 1f),
        )
    }
    val monochromeFilter = remember(isMonochrome) {
        if (isMonochrome) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        } else {
            null
        }
    }

    AsyncImage(
        model = photo.assetPath,
        contentDescription = contentDescription,
        modifier = modifier.background(TrainSammlerTheme.colors.surfaceElevated),
        contentScale = ContentScale.Crop,
        alignment = alignment,
        colorFilter = monochromeFilter,
    )
}
