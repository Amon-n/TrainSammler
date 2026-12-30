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

/**
 * Nicht allein über Farbe codierte Statusanzeige für den Sammlungszustand einer Baureihe:
 * `✓ Entdeckt` (Erfolgsgrün + Häkchen) vs. `Fehlt` (kontrastreiches Neutralgrau).
 */
@Composable
fun DiscoveryStatusBadge(
    isSpotted: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    spotCount: Int? = null,
) {
    val colors = TrainSammlerTheme.colors
    val isDark = colors.canvas.luminance() < 0.5f
    val discoveredText = stringResource(R.string.status_discovered)
    val missingText = stringResource(R.string.status_missing)

    val positiveCount = spotCount?.takeIf { it > 0 }
    val label = when {
        isSpotted && compact && positiveCount != null -> "${positiveCount}×"
        isSpotted && compact -> null
        isSpotted && positiveCount != null && positiveCount > 1 -> "$discoveredText · ${positiveCount}×"
        isSpotted -> discoveredText
        else -> missingText
    }

    val a11yDescription = when {
        isSpotted && positiveCount != null ->
            if (positiveCount == 1) "$discoveredText, 1 Sichtung" else "$discoveredText, $positiveCount Sichtungen"
        isSpotted -> discoveredText
        else -> "Noch nicht entdeckt"
    }

    if (isSpotted) {
        Surface(
            modifier = modifier.semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
            },
            shape = CircleShape,
            color = colors.success.copy(alpha = if (isDark) 0.18f else 0.10f),
            border = BorderStroke(
                width = 1.dp,
                color = colors.success.copy(alpha = if (isDark) 0.42f else 0.26f),
            ),
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (compact && label == null) 5.dp else 7.dp,
                    vertical = 3.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = TrainSammlerIcons.Check,
                    contentDescription = null,
                    tint = colors.success,
                    modifier = Modifier.size(11.dp),
                )
                if (label != null) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.success,
                        maxLines = 1,
                    )
                }
            }
        }
    } else {
        Surface(
            modifier = modifier.semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
            },
            shape = CircleShape,
            color = if (isDark) {
                colors.surfaceElevated
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (isDark) colors.borderStrong else colors.borderSubtle,
            ),
        ) {
            Text(
                text = missingText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (isDark) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (isDark) {
                    Color(0xFFD4D4DF)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
}

@Preview(name = "DiscoveryStatusBadge Light", showBackground = true)
@Preview(
    name = "DiscoveryStatusBadge Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DiscoveryStatusBadgePreview() {
    val isDark = (LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    TrainSammlerTheme(darkTheme = isDark) {
        Column(
            modifier = Modifier
                .background(TrainSammlerTheme.colors.canvas)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiscoveryStatusBadge(isSpotted = true)
                DiscoveryStatusBadge(isSpotted = true, spotCount = 4)
                DiscoveryStatusBadge(isSpotted = false)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiscoveryStatusBadge(isSpotted = true, compact = true)
                DiscoveryStatusBadge(isSpotted = true, compact = true, spotCount = 4)
                DiscoveryStatusBadge(isSpotted = false, compact = true)
            }
        }
    }
}
