package de.amon.trainsammler.features.spotting

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSpotBottomSheet(
    onTakePhoto: () -> Unit,
    onSelectTrain: () -> Unit,
    onPickFromGallery: () -> Unit,
    onIdentifyLater: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isCameraAvailable: Boolean = true,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = TrainSammlerTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvas,
        modifier = modifier,
    ) {
        QuickSpotBottomSheetContent(
            onTakePhoto = onTakePhoto,
            onSelectTrain = onSelectTrain,
            onPickFromGallery = onPickFromGallery,
            onIdentifyLater = onIdentifyLater,
            isCameraAvailable = isCameraAvailable,
            onDismiss = onDismiss,
        )
    }
}

@Composable
fun QuickSpotBottomSheetContent(
    onTakePhoto: () -> Unit,
    onSelectTrain: () -> Unit,
    onPickFromGallery: () -> Unit,
    onIdentifyLater: () -> Unit,
    modifier: Modifier = Modifier,
    isCameraAvailable: Boolean = true,
    onDismiss: (() -> Unit)? = null,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .padding(horizontal = spacing.md)
            .padding(bottom = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.quick_spot_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 1. Primäre Aktion: Foto aufnehmen (signalrot)
        QuickSpotActionRow(
            icon = TrainSammlerIcons.Camera,
            title = stringResource(R.string.quick_spot_take_photo),
            subtitle = if (isCameraAvailable) {
                stringResource(R.string.quick_spot_take_photo_subtitle)
            } else {
                stringResource(R.string.quick_spot_camera_unavailable_hint)
            },
            isPrimary = true,
            onClick = onTakePhoto,
        )

        // 2. Zug auswählen
        QuickSpotActionRow(
            icon = TrainSammlerIcons.TrainDex,
            title = stringResource(R.string.quick_spot_select_train),
            subtitle = stringResource(R.string.quick_spot_select_train_subtitle),
            onClick = onSelectTrain,
        )

        // 3. Aus Galerie wählen
        QuickSpotActionRow(
            icon = TrainSammlerIcons.Photo,
            title = stringResource(R.string.quick_spot_pick_gallery),
            subtitle = stringResource(R.string.quick_spot_pick_gallery_subtitle),
            onClick = onPickFromGallery,
        )

        // 4. Später bestimmen
        QuickSpotActionRow(
            icon = TrainSammlerIcons.HelpOutline,
            title = stringResource(R.string.quick_spot_identify_later),
            subtitle = stringResource(R.string.quick_spot_identify_later_subtitle),
            accentColor = colors.warning,
            onClick = onIdentifyLater,
        )

        Text(
            text = stringResource(R.string.quick_spot_long_press_hint),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = spacing.xxs),
        )
    }
}

@Composable
private fun QuickSpotActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    accentColor: Color? = null,
) {
    val colors = TrainSammlerTheme.colors
    val radii = TrainSammlerTheme.radii
    val spacing = TrainSammlerTheme.spacing
    val shape = RoundedCornerShape(radii.card)

    val containerColor = if (isPrimary) colors.brandFill else colors.surface
    val border = if (isPrimary) null else BorderStroke(1.dp, colors.borderSubtle)
    val iconContainerColor = when {
        isPrimary -> Color.White.copy(alpha = 0.18f)
        accentColor != null -> accentColor.copy(alpha = 0.14f)
        else -> colors.surfaceElevated
    }
    val iconTint = when {
        isPrimary -> Color.White
        accentColor != null -> accentColor
        else -> colors.brandText
    }
    val titleColor = if (isPrimary) Color.White else MaterialTheme.colorScheme.onSurface
    val subtitleColor = if (isPrimary) {
        Color.White.copy(alpha = 0.86f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val chevronColor = if (isPrimary) {
        Color.White.copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "$title. $subtitle"
            },
        shape = shape,
        color = containerColor,
        border = border,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp),
                )
            }

            Spacer(modifier = Modifier.width(spacing.sm))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(spacing.xs))

            Icon(
                imageVector = TrainSammlerIcons.ChevronRight,
                contentDescription = null,
                tint = chevronColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Preview(name = "QuickSpot Sheet Light", showBackground = true)
@Preview(
    name = "QuickSpot Sheet Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun QuickSpotBottomSheetContentPreview() {
    val isDark = (LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    TrainSammlerTheme(darkTheme = isDark) {
        QuickSpotBottomSheetContent(
            onTakePhoto = {},
            onSelectTrain = {},
            onPickFromGallery = {},
            onIdentifyLater = {},
            onDismiss = {},
        )
    }
}
