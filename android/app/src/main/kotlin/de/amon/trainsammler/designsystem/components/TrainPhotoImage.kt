package de.amon.trainsammler.designsystem.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.TrainPhoto
import java.io.File

/**
 * Lädt Katalogfotos offline über Coil 3 direkt aus `file:///android_asset/shared/assets/trains/`
 * und optional benutzerdefinierte Titelbilder aus dem lokalen Dateisystem (`customCoverFile`).
 * Schlägt das Laden eines Nutzerfotos fehl, erfolgt automatisch der Rückfall auf [photo].
 *
 * Für Katalogfotos wird der kuratierte `focalPoint` aus `shared/catalog/photos.json` als
 * [BiasAlignment] angewendet (`bias = coord * 2 - 1`); Nutzerfotos werden zentriert beschnitten.
 */
@Composable
fun TrainPhotoImage(
    photo: TrainPhoto,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    isMonochrome: Boolean = false,
    customCoverFile: File? = null,
    contentScale: ContentScale = ContentScale.Crop,
    maxSizePx: Int? = null,
) {
    val colors = TrainSammlerTheme.colors
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current

    var fallbackToCatalog by remember(customCoverFile?.absolutePath, photo.assetPath) {
        mutableStateOf(false)
    }
    val useCustomFile = customCoverFile != null && !fallbackToCatalog

    val alignment = remember(useCustomFile, photo.focalPoint) {
        if (useCustomFile) {
            Alignment.Center
        } else {
            BiasAlignment(
                horizontalBias = (photo.focalPoint.x * 2f - 1f).coerceIn(-1f, 1f),
                verticalBias = (photo.focalPoint.y * 2f - 1f).coerceIn(-1f, 1f),
            )
        }
    }

    val monochromeFilter = remember(isMonochrome) {
        if (isMonochrome) {
            ColorFilter.colorMatrix(buildMonochromeContrastMatrix())
        } else {
            null
        }
    }

    if (isPreview) {
        Box(
            modifier = modifier.background(colors.surfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = TrainSammlerIcons.TrainDex,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (isMonochrome) 0.45f else 0.72f,
                ),
                modifier = Modifier.size(32.dp),
            )
        }
        return
    }

    val modelData: Any = if (useCustomFile) customCoverFile!! else photo.assetPath
    val imageRequest = remember(context, modelData, maxSizePx) {
        ImageRequest.Builder(context)
            .data(modelData)
            .apply {
                if (maxSizePx != null && maxSizePx > 0) {
                    size(maxSizePx)
                }
            }
            .build()
    }

    AsyncImage(
        model = imageRequest,
        contentDescription = contentDescription,
        modifier = modifier.background(colors.surfaceElevated),
        contentScale = contentScale,
        alignment = alignment,
        colorFilter = monochromeFilter,
        onError = if (useCustomFile) {
            { fallbackToCatalog = true }
        } else {
            null
        },
    )
}

private fun buildMonochromeContrastMatrix(): ColorMatrix = ColorMatrix().apply {
    setToSaturation(0f)
    // Leichte Kontrastanhebung (1.06×, Parität zu iOS TrainImageView `.contrast(1.06)`)
    val contrast = 1.06f
    val translate = (1f - contrast) * 127.5f
    for (row in 0..2) {
        val offset = row * 5
        values[offset] *= contrast
        values[offset + 1] *= contrast
        values[offset + 2] *= contrast
        values[offset + 4] = translate
    }
}

@Preview(name = "TrainPhotoImage Light", showBackground = true)
@Preview(
    name = "TrainPhotoImage Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TrainPhotoImagePreview() {
    val isDark = (LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val samplePhoto = TrainPhoto(
        assetName = "ice_3neo",
        filename = "ice_3neo.jpg",
        assetPath = "file:///android_asset/shared/assets/trains/ice_3neo.jpg",
        focalPoint = FocalPoint.Center,
        label = "ICE 3neo",
        photographer = "Beispiel",
        license = "CC BY-SA 4.0",
    )
    TrainSammlerTheme(darkTheme = isDark) {
        Row(
            modifier = Modifier
                .background(TrainSammlerTheme.colors.canvas)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrainPhotoImage(
                photo = samplePhoto,
                contentDescription = "ICE 3neo",
                modifier = Modifier
                    .size(width = 140.dp, height = 90.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            TrainPhotoImage(
                photo = samplePhoto,
                contentDescription = "ICE 3neo unentdeckt",
                isMonochrome = true,
                modifier = Modifier
                    .size(width = 140.dp, height = 90.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
        }
    }
}
