package de.amon.trainsammler.designsystem.components

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import java.io.File

/**
 * Vertikale Sammelkarte im Fahrkartenstil (Variant A — Sammelraster).
 * Enthält vollflächiges Kopffoto (`aspectRatio(1.6f)`), Titel, Monospace-Baureihe,
 * gestrichelte Perforationslinie mit seitlichen Aussparungen sowie Fußzeile mit
 * [RarityBadge] und [DiscoveryStatusBadge]. Legendäre entdeckte Baureihen erhalten
 * einen dezenten metallischen Goldrahmen.
 */
@Composable
fun TrainGridCard(
    train: CatalogTrain,
    isSpotted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spotCount: Int? = null,
    customCoverFile: File? = null,
) {
    val colors = TrainSammlerTheme.colors
    val radii = TrainSammlerTheme.radii
    val notchRadius = 6.dp
    val isLegendarySpotted = train.rarity == RarityTier.LEGENDARY && isSpotted

    var measuredHeaderHeight by remember { mutableFloatStateOf(0f) }
    val ticketShape = remember(radii.card, notchRadius, measuredHeaderHeight) {
        RailwayTicketShape(
            cornerRadius = radii.card,
            notchRadius = notchRadius,
            notchYRatio = 0.72f,
            notchYPx = measuredHeaderHeight.takeIf { it > 0f },
        )
    }

    val borderStroke = if (isLegendarySpotted) {
        BorderStroke(width = 1.6.dp, brush = colors.legendaryBorderBrush)
    } else {
        BorderStroke(width = 1.dp, color = colors.borderSubtle)
    }

    val statusText = when {
        isSpotted && spotCount != null && spotCount > 0 ->
            if (spotCount == 1) "Entdeckt, 1 Sichtung" else "Entdeckt, $spotCount Sichtungen"
        isSpotted -> "Entdeckt"
        else -> "Fehlt"
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "${train.displayTitle}, ${train.seriesCode}, " +
                    "${train.category.displayName}, Seltenheit ${train.rarity.displayName}, $statusText"
            },
        shape = ticketShape,
        color = colors.surface,
        border = borderStroke,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Kopf: Foto + Titel + Baureihe (für exakte Perforationshöhe gemessen)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { measuredHeaderHeight = it.height.toFloat() },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.6f),
                ) {
                    TrainPhotoImage(
                        photo = train.primaryPhoto,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        isMonochrome = !isSpotted,
                        customCoverFile = customCoverFile,
                        maxSizePx = 640,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = train.displayTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        minLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = train.seriesCode,
                        style = TrainSammlerTheme.typography.seriesCode,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            TicketPerforationDivider(
                color = colors.borderStrong,
                horizontalInset = notchRadius + 4.dp,
            )

            // Fußzeile: Seltenheit + Status
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                val useCompactStatus = maxWidth < 175.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RarityBadge(rarity = train.rarity)
                    Spacer(modifier = Modifier.width(4.dp))
                    DiscoveryStatusBadge(
                        isSpotted = isSpotted,
                        compact = useCompactStatus,
                        spotCount = spotCount,
                    )
                }
            }
        }
    }
}

@Preview(name = "TrainGridCard Light", showBackground = true, widthDp = 390)
@Preview(
    name = "TrainGridCard Dark",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TrainGridCardPreview() {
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
    val spottedLegendary = CatalogTrain(
        catalogId = "ice_s_advanced",
        seriesCode = "BR 411",
        commercialName = "advanced TrainLab",
        displayTitle = "advanced TrainLab",
        designation = null,
        rarity = RarityTier.LEGENDARY,
        category = TrainCategory.SPECIAL,
        propulsion = PropulsionType.ELECTRIC,
        isDieselMultipleUnit = false,
        maxSpeedKmH = 230,
        manufacturer = "Siemens",
        builtFromYear = 2000,
        overviewDescription = "",
        primaryPhoto = samplePhoto,
    )
    val unspottedIce = spottedLegendary.copy(
        catalogId = "ice_3neo",
        seriesCode = "BR 408",
        commercialName = "ICE 3neo",
        displayTitle = "ICE 3neo",
        rarity = RarityTier.RARE,
        category = TrainCategory.HIGH_SPEED,
    )
    TrainSammlerTheme(darkTheme = isDark) {
        Row(
            modifier = Modifier
                .background(TrainSammlerTheme.colors.canvas)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrainGridCard(
                train = spottedLegendary,
                isSpotted = true,
                spotCount = 2,
                onClick = {},
                modifier = Modifier.weight(1f),
            )
            TrainGridCard(
                train = unspottedIce,
                isSpotted = false,
                onClick = {},
                modifier = Modifier.weight(1f),
            )
        }
    }
}
