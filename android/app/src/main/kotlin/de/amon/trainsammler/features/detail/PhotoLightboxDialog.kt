package de.amon.trainsammler.features.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.components.TrainPhotoImage
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme

@Composable
fun PhotoLightboxDialog(
    item: DetailGalleryItem,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        val spacing = TrainSammlerTheme.spacing
        var userImageFailed by remember(item) { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 72.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (item) {
                    is DetailGalleryItem.UserPhoto -> {
                        if (userImageFailed) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                                modifier = Modifier.padding(spacing.lg),
                            ) {
                                Icon(
                                    imageVector = TrainSammlerIcons.PhotoLibrary,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(48.dp),
                                )
                                Text(
                                    text = "Foto konnte nicht geladen werden.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.85f),
                                )
                            }
                        } else {
                            val context = LocalContext.current
                            val request = remember(context, item.file) {
                                ImageRequest.Builder(context)
                                    .data(item.file)
                                    .size(2048)
                                    .build()
                            }
                            AsyncImage(
                                model = request,
                                contentDescription = item.station ?: "Eigenes Sichtungsfoto",
                                contentScale = ContentScale.Fit,
                                onError = { userImageFailed = true },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    is DetailGalleryItem.CatalogPhoto -> {
                        TrainPhotoImage(
                            photo = item.photo,
                            contentDescription = item.photo.label,
                            contentScale = ContentScale.Fit,
                            maxSizePx = 2048,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = spacing.xs, vertical = spacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = spacing.xs),
                ) {
                    val title = when (item) {
                        is DetailGalleryItem.UserPhoto -> item.station ?: "Dein Foto"
                        is DetailGalleryItem.CatalogPhoto -> item.photo.label
                    }
                    val subtitle = when (item) {
                        is DetailGalleryItem.UserPhoto -> formatSpottingDateTime(item.spottedAtEpochMs)
                        is DetailGalleryItem.CatalogPhoto -> "${item.photo.photographer} · ${item.photo.license}"
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = Color.White,
                        )
                    }
                }
            }

            if (item is DetailGalleryItem.CatalogPhoto && item.photo.characteristicDescription.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.58f))
                        .navigationBarsPadding()
                        .padding(horizontal = spacing.md, vertical = spacing.sm),
                ) {
                    Text(
                        text = item.photo.characteristicDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.90f),
                    )
                }
            }
        }
    }
}
