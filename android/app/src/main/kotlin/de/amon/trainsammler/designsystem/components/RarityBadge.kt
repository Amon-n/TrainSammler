package de.amon.trainsammler.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.RarityTier

@Composable
fun RarityBadge(
    rarity: RarityTier,
    modifier: Modifier = Modifier,
    onPhoto: Boolean = false,
) {
    val colors = TrainSammlerTheme.colors
    val tint = if (onPhoto) {
        when (rarity) {
            RarityTier.LEGENDARY -> Color(0xFFF5C442)
            else -> Color.White
        }
    } else {
        when (rarity) {
            RarityTier.COMMON -> MaterialTheme.colorScheme.onSurfaceVariant
            RarityTier.UNCOMMON -> colors.uncommon
            RarityTier.RARE -> colors.rare
            RarityTier.LEGENDARY -> colors.gold
        }
    }
    val background = if (onPhoto) {
        Color.Black.copy(alpha = 0.72f)
    } else {
        when (rarity) {
            RarityTier.COMMON -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
            RarityTier.UNCOMMON, RarityTier.RARE -> tint.copy(alpha = 0.14f)
            RarityTier.LEGENDARY -> colors.gold.copy(alpha = 0.18f)
        }
    }
    val borderColor = if (onPhoto) {
        when (rarity) {
            RarityTier.LEGENDARY -> Color(0xFFF5C442).copy(alpha = 0.70f)
            else -> Color.White.copy(alpha = 0.36f)
        }
    } else {
        when (rarity) {
            RarityTier.COMMON -> colors.borderSubtle
            RarityTier.UNCOMMON, RarityTier.RARE -> tint.copy(alpha = 0.32f)
            RarityTier.LEGENDARY -> colors.gold.copy(alpha = 0.48f)
        }
    }
    val icon = when (rarity) {
        RarityTier.COMMON -> TrainSammlerIcons.CircleDot
        RarityTier.UNCOMMON -> TrainSammlerIcons.Shield
        RarityTier.RARE -> TrainSammlerIcons.Sparkles
        RarityTier.LEGENDARY -> TrainSammlerIcons.Crown
    }

    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "Seltenheit: ${rarity.displayName}"
        },
        shape = CircleShape,
        color = background,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = rarity.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
            )
        }
    }
}
