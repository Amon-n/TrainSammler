package de.amon.trainsammler.features.spotting

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.R
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.designsystem.components.RarityBadge
import de.amon.trainsammler.designsystem.components.TrainPhotoImage
import de.amon.trainsammler.designsystem.components.TrainSammlerEmptyState
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import de.amon.trainsammler.domain.search.TrainCatalogSearch
import de.amon.trainsammler.domain.search.TrainSortOption

/**
 * Wiederverwendbares Bottom-Sheet zur Auswahl einer aktiven Baureihe.
 * Filtert ausschließlich über [TrainCatalogSearch] und schließt den Altbestand-Platzhalter
 * `legacy_s_bahn_423_430` strikt aus.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainPickerBottomSheet(
    trains: List<CatalogTrain>,
    selectedCatalogId: String?,
    title: String,
    onSelectTrain: (CatalogTrain) -> Unit,
    onDismiss: () -> Unit,
    allowUnidentifiedOption: Boolean = false,
    onSelectUnidentified: (() -> Unit)? = null,
    unidentifiedOptionLabel: String? = null,
    preferredCatalogIds: List<String> = emptyList(),
    preferredSectionTitle: String? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = TrainSammlerTheme.colors
    var searchQuery by rememberSaveable { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvas,
    ) {
        TrainPickerBottomSheetContent(
            trains = trains,
            selectedCatalogId = selectedCatalogId,
            title = title,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            onSelectTrain = onSelectTrain,
            onDismiss = onDismiss,
            allowUnidentifiedOption = allowUnidentifiedOption,
            onSelectUnidentified = onSelectUnidentified,
            unidentifiedOptionLabel = unidentifiedOptionLabel,
            preferredCatalogIds = preferredCatalogIds,
            preferredSectionTitle = preferredSectionTitle,
            modifier = Modifier.fillMaxHeight(0.88f),
        )
    }
}

@Composable
fun TrainPickerBottomSheetContent(
    trains: List<CatalogTrain>,
    selectedCatalogId: String?,
    title: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectTrain: (CatalogTrain) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    allowUnidentifiedOption: Boolean = false,
    onSelectUnidentified: (() -> Unit)? = null,
    unidentifiedOptionLabel: String? = null,
    preferredCatalogIds: List<String> = emptyList(),
    preferredSectionTitle: String? = null,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val focusManager = LocalFocusManager.current

    val filteredTrains = remember(trains, searchQuery) {
        TrainCatalogSearch.filterAndSort(
            activeTrains = trains,
            searchQuery = searchQuery,
            sortOption = TrainSortOption.SERIES,
            legacy423430CatalogId = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID,
        )
    }
    val preferredTrains = remember(filteredTrains, preferredCatalogIds, searchQuery) {
        if (preferredCatalogIds.isEmpty() || searchQuery.isNotBlank()) {
            emptyList()
        } else {
            val byId = filteredTrains.associateBy { it.catalogId }
            preferredCatalogIds.mapNotNull { id -> byId[id] }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.canvas),
    ) {
        // Kopfzeile
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = spacing.md, end = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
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

        // Suchfeld
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.spotting_picker_search_placeholder),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = TrainSammlerIcons.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Close,
                            contentDescription = stringResource(R.string.cd_clear),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(radii.tile),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                focusedBorderColor = colors.brandFill,
                unfocusedBorderColor = colors.borderSubtle,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = spacing.xs),
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = spacing.md,
                end = spacing.md,
                top = spacing.xs,
                bottom = spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            if (allowUnidentifiedOption && onSelectUnidentified != null && searchQuery.isBlank()) {
                item(key = "option_unidentified") {
                    UnidentifiedPickerRow(
                        isSelected = selectedCatalogId == null,
                        title = unidentifiedOptionLabel
                            ?: stringResource(R.string.spotting_unidentified_title),
                        onClick = onSelectUnidentified,
                    )
                }
            }

            if (preferredTrains.isNotEmpty()) {
                if (!preferredSectionTitle.isNullOrBlank()) {
                    item(key = "preferred_header") {
                        Text(
                            text = preferredSectionTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.brandText,
                            modifier = Modifier.padding(top = spacing.xxs, bottom = 2.dp),
                        )
                    }
                }
                items(
                    items = preferredTrains,
                    key = { train -> "preferred_${train.catalogId}" },
                ) { train ->
                    TrainPickerRow(
                        train = train,
                        isSelected = train.catalogId == selectedCatalogId,
                        onClick = { onSelectTrain(train) },
                    )
                }
                item(key = "all_trains_header") {
                    Text(
                        text = stringResource(R.string.logbook_picker_all_section),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = spacing.xs, bottom = 2.dp),
                    )
                }
            }

            if (filteredTrains.isEmpty()) {
                item(key = "empty_search") {
                    TrainSammlerEmptyState(
                        title = stringResource(R.string.spotting_picker_empty_title),
                        message = stringResource(R.string.spotting_picker_empty_message),
                        actionLabel = if (searchQuery.isNotBlank()) {
                            stringResource(R.string.action_reset_filters)
                        } else {
                            null
                        },
                        onAction = if (searchQuery.isNotBlank()) {
                            { onSearchQueryChange("") }
                        } else {
                            null
                        },
                    )
                }
            } else {
                items(
                    items = filteredTrains,
                    key = { train -> train.catalogId },
                ) { train ->
                    TrainPickerRow(
                        train = train,
                        isSelected = train.catalogId == selectedCatalogId,
                        onClick = { onSelectTrain(train) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UnidentifiedPickerRow(
    isSelected: Boolean,
    title: String,
    onClick: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val shape = RoundedCornerShape(radii.card)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = isSelected },
        shape = shape,
        color = if (isSelected) colors.warning.copy(alpha = 0.12f) else colors.surface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) colors.warning else colors.borderSubtle,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = spacing.sm, vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 56.dp, height = 44.dp)
                    .clip(RoundedCornerShape(radii.chip))
                    .background(colors.warning.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = TrainSammlerIcons.HelpOutline,
                    contentDescription = null,
                    tint = colors.warning,
                    modifier = Modifier.size(22.dp),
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
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.spotting_unidentified_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.warning,
                    maxLines = 1,
                )
            }
            if (isSelected) {
                Spacer(modifier = Modifier.width(spacing.xs))
                SelectionCheckBadge(color = colors.warning)
            }
        }
    }
}

@Composable
private fun TrainPickerRow(
    train: CatalogTrain,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val shape = RoundedCornerShape(radii.card)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = isSelected },
        shape = shape,
        color = if (isSelected) colors.brandFill.copy(alpha = 0.09f) else colors.surface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) colors.brandFill else colors.borderSubtle,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .padding(horizontal = spacing.sm, vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrainPhotoImage(
                photo = train.primaryPhoto,
                contentDescription = null,
                maxSizePx = 220,
                modifier = Modifier
                    .size(width = 64.dp, height = 46.dp)
                    .clip(RoundedCornerShape(radii.chip)),
            )

            Spacer(modifier = Modifier.width(spacing.sm))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    Text(
                        text = train.seriesCode,
                        style = TrainSammlerTheme.typography.seriesCode,
                        color = colors.brandText,
                        maxLines = 1,
                    )
                    RarityBadge(rarity = train.rarity)
                }
                Text(
                    text = train.displayTitle,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = buildList {
                    add(train.category.shortLabel)
                    if (train.operators.isNotEmpty()) {
                        add(train.operators.first())
                    }
                }.joinToString(" · ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isSelected) {
                Spacer(modifier = Modifier.width(spacing.xs))
                SelectionCheckBadge(color = colors.brandFill)
            }
        }
    }
}

@Composable
private fun SelectionCheckBadge(
    color: androidx.compose.ui.graphics.Color,
) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = TrainSammlerIcons.Check,
            contentDescription = null,
            tint = androidx.compose.ui.graphics.Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}

private fun previewPickerTrains(): List<CatalogTrain> = listOf(
    CatalogTrain(
        catalogId = "ice_3neo",
        seriesCode = "BR 408",
        commercialName = "ICE 3neo",
        displayTitle = "ICE 3neo",
        designation = "Velaro MS",
        rarity = RarityTier.RARE,
        category = TrainCategory.HIGH_SPEED,
        propulsion = PropulsionType.ELECTRIC,
        isDieselMultipleUnit = false,
        maxSpeedKmH = 320,
        manufacturer = "Siemens Mobility",
        builtFromYear = 2022,
        overviewDescription = "Moderner Mehrsystem-Hochgeschwindigkeitszug.",
        primaryPhoto = TrainPhoto(
            assetName = "ice_3neo",
            filename = "ice_3neo.jpg",
            assetPath = "file:///android_asset/shared/assets/trains/ice_3neo.jpg",
            focalPoint = FocalPoint.Center,
            label = "ICE 3neo",
            photographer = "Preview",
            license = "CC BY-SA 4.0",
        ),
        operators = listOf("DB Fernverkehr"),
        regions = listOf("Deutschland", "Benelux"),
    ),
    CatalogTrain(
        catalogId = "ice_4",
        seriesCode = "BR 412",
        commercialName = "ICE 4",
        displayTitle = "ICE 4",
        designation = "ICx",
        rarity = RarityTier.COMMON,
        category = TrainCategory.HIGH_SPEED,
        propulsion = PropulsionType.ELECTRIC,
        isDieselMultipleUnit = false,
        maxSpeedKmH = 265,
        manufacturer = "Siemens / Bombardier",
        builtFromYear = 2017,
        overviewDescription = "Rückgrat des deutschen Fernverkehrs.",
        primaryPhoto = TrainPhoto(
            assetName = "ice_4",
            filename = "ice_4.jpg",
            assetPath = "file:///android_asset/shared/assets/trains/ice_4.jpg",
            focalPoint = FocalPoint.Center,
            label = "ICE 4",
            photographer = "Preview",
            license = "CC BY-SA 4.0",
        ),
        operators = listOf("DB Fernverkehr"),
        regions = listOf("Deutschland"),
    ),
)

@Preview(name = "TrainPicker Light", showBackground = true)
@Preview(
    name = "TrainPicker Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TrainPickerBottomSheetPreview() {
    val isDark = (LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    TrainSammlerTheme(darkTheme = isDark) {
        TrainPickerBottomSheetContent(
            trains = previewPickerTrains(),
            selectedCatalogId = "ice_3neo",
            title = "Baureihe auswählen",
            searchQuery = "",
            onSearchQueryChange = {},
            onSelectTrain = {},
            onDismiss = {},
            allowUnidentifiedOption = true,
            onSelectUnidentified = {},
            modifier = Modifier.height(480.dp),
        )
    }
}
