package de.amon.trainsammler.designsystem.components

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.R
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
    val isDark = colors.canvas.luminance() < 0.5f
    val rarityLabel = when (rarity) {
        RarityTier.COMMON -> stringResource(R.string.rarity_common)
        RarityTier.UNCOMMON -> stringResource(R.string.rarity_uncommon)
        RarityTier.RARE -> stringResource(R.string.rarity_rare)
        RarityTier.LEGENDARY -> stringResource(R.string.rarity_legendary)
    }

    val tint = if (onPhoto) {
        when (rarity) {
            RarityTier.LEGENDARY -> Color(0xFFF5C442)
            else -> Color.White
        }
    } else {
        when (rarity) {
            RarityTier.COMMON -> if (isDark) {
                Color(0xFFDADAE5)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            RarityTier.UNCOMMON -> colors.uncommon
            RarityTier.RARE -> colors.rare
            RarityTier.LEGENDARY -> colors.gold
        }
    }

    val background = if (onPhoto) {
        Color.Black.copy(alpha = 0.72f)
    } else {
        when (rarity) {
            RarityTier.COMMON -> if (isDark) {
                colors.surfaceElevated
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
            }
            RarityTier.UNCOMMON, RarityTier.RARE -> tint.copy(
                alpha = if (isDark) 0.18f else 0.11f,
            )
            RarityTier.LEGENDARY -> colors.gold.copy(
                alpha = if (isDark) 0.22f else 0.13f,
            )
        }
    }

    val borderColor = if (onPhoto) {
        when (rarity) {
            RarityTier.LEGENDARY -> Color(0xFFF5C442).copy(alpha = 0.70f)
            else -> Color.White.copy(alpha = 0.36f)
        }
    } else {
        when (rarity) {
            RarityTier.COMMON -> if (isDark) colors.borderStrong else colors.borderSubtle
            RarityTier.UNCOMMON, RarityTier.RARE -> tint.copy(
                alpha = if (isDark) 0.38f else 0.28f,
            )
            RarityTier.LEGENDARY -> colors.gold.copy(
                alpha = if (isDark) 0.58f else 0.42f,
            )
        }
    }

    val icon = when (rarity) {
        RarityTier.COMMON -> null
        RarityTier.UNCOMMON -> null
        RarityTier.RARE -> null
        RarityTier.LEGENDARY -> TrainSammlerIcons.Star
    }

    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "Seltenheit: $rarityLabel"
        },
        shape = CircleShape,
        color = background,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(11.dp),
                )
            }
            Text(
                text = rarityLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
                maxLines = 1,
            )
        }
    }
}

@Preview(name = "RarityBadge Light", showBackground = true)
@Preview(
    name = "RarityBadge Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun RarityBadgePreview() {
    val isDark = (LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    TrainSammlerTheme(darkTheme = isDark) {
        Column(
            modifier = Modifier
                .background(TrainSammlerTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RarityBadge(rarity = RarityTier.COMMON)
                RarityBadge(rarity = RarityTier.UNCOMMON)
                RarityBadge(rarity = RarityTier.RARE)
                RarityBadge(rarity = RarityTier.LEGENDARY)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RarityBadge(rarity = RarityTier.LEGENDARY, onPhoto = true)
                RarityBadge(rarity = RarityTier.RARE, onPhoto = true)
            }
        }
    }
}
