package de.amon.trainsammler.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.RarityTier

/**
 * Fotografische Sammelkarte (Parität zu iOS `TrainCatalogCard`).
 * Legendäre Baureihen erhalten einen dezenten metallischen Goldrahmen.
 */
@Composable
fun TrainCatalogCard(
    train: CatalogTrain,
    modifier: Modifier = Modifier,
    isSingleColumn: Boolean = false,
    isMonochrome: Boolean = false,
) {
    val colors = TrainSammlerTheme.colors
    val cardShape = RoundedCornerShape(TrainSammlerTheme.radii.card)
    val isLegendary = train.rarity == RarityTier.LEGENDARY
    val ratio = if (isSingleColumn) 1.35f else 0.94f

    val borderModifier = if (isLegendary) {
        Modifier.border(width = 2.dp, brush = colors.legendaryBorderBrush, shape = cardShape)
    } else {
        Modifier.border(width = 1.dp, color = colors.borderSubtle, shape = cardShape)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .clip(cardShape)
            .then(borderModifier)
            .semantics(mergeDescendants = true) {
                contentDescription = "${train.displayTitle}, ${train.seriesCode}, " +
                    "${train.category.displayName}, Seltenheit ${train.rarity.displayName}"
            },
    ) {
        TrainPhotoImage(
            photo = train.primaryPhoto,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            isMonochrome = isMonochrome,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.cardPhotoScrimBrush),
        )

        if (isLegendary) {
            RarityBadge(
                rarity = train.rarity,
                onPhoto = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = train.displayTitle,
                style = TrainSammlerTheme.typography.cardTitle,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = train.seriesCode,
                style = TrainSammlerTheme.typography.seriesCode,
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
