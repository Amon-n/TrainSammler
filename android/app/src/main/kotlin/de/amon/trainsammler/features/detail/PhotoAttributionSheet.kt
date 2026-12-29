package de.amon.trainsammler.features.detail

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.components.TrainPhotoImage
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.TrainPhoto

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoAttributionSheet(
    photo: TrainPhoto,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = TrainSammlerTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvas,
        modifier = modifier,
    ) {
        PhotoAttributionSheetContent(
            photo = photo,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun PhotoAttributionSheetContent(
    photo: TrainPhoto,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.md)
            .padding(bottom = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Bildnachweis",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = TrainSammlerIcons.Close,
                    contentDescription = stringResource(R.string.cd_close),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        TrainPhotoImage(
            photo = photo,
            contentDescription = photo.label,
            maxSizePx = 1200,
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(radii.card))
                .background(colors.surfaceElevated),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (photo.label.isNotBlank()) {
                Text(
                    text = photo.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            if (photo.characteristicDescription.isNotBlank()) {
                Text(
                    text = photo.characteristicDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(
                text = "Bildnachweis & Lizenz",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Surface(
                shape = RoundedCornerShape(radii.tile),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.sm, vertical = spacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Urheber / Fotograf",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.size(spacing.sm))
                        Text(
                            text = photo.photographer.ifBlank { "Unbekannt" },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }

                    HorizontalDivider(color = colors.borderSubtle)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.sm, vertical = spacing.sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Lizenz",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = CircleShape,
                            color = colors.brandFill.copy(alpha = 0.12f),
                        ) {
                            Text(
                                text = photo.license.ifBlank { "Nicht angegeben" },
                                style = TrainSammlerTheme.typography.technicalCaption.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.brandText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    val hasCommonsUrl = isSafeExternalUrl(photo.commonsUrl)
                    val hasLicenseUrl = isSafeExternalUrl(photo.licenseUrl)

                    if (hasCommonsUrl) {
                        HorizontalDivider(color = colors.borderSubtle)
                        AttributionLinkRow(
                            label = "Auf Wikimedia Commons ansehen",
                            onClick = { openExternalUrl(context, photo.commonsUrl) },
                        )
                    }

                    if (hasLicenseUrl) {
                        HorizontalDivider(color = colors.borderSubtle)
                        AttributionLinkRow(
                            label = "Lizenztext öffnen (${photo.license})",
                            onClick = { openExternalUrl(context, photo.licenseUrl) },
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(radii.tile),
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, colors.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = TrainSammlerIcons.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp),
                )
                Text(
                    text = "Bearbeitungshinweis: Katalogfotos werden zur lokalen Offline-Darstellung skaliert und zugeschnitten sowie für noch unentdeckte Baureihen im Train-Dex in Graustufen angezeigt. Externe Links öffnen sich nur auf deinen Tipp im Systembrowser.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AttributionLinkRow(
    label: String,
    onClick: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val openInBrowserLabel = stringResource(R.string.cd_open_in_new)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = openInBrowserLabel,
                onClick = onClick,
            )
            .padding(horizontal = spacing.sm, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        Icon(
            imageVector = TrainSammlerIcons.OpenInNew,
            contentDescription = null,
            tint = colors.brandText,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = colors.brandText,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = TrainSammlerIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun isSafeExternalUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return false
    return runCatching {
        val scheme = trimmed.toUri().scheme?.lowercase()
        scheme == "https" || scheme == "http"
    }.getOrDefault(false)
}

private fun openExternalUrl(context: Context, rawUrl: String) {
    val trimmed = rawUrl.trim()
    if (!isSafeExternalUrl(trimmed)) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, trimmed.toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
