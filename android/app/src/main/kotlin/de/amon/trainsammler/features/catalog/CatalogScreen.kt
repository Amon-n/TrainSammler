package de.amon.trainsammler.features.catalog

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.amon.trainsammler.R
import de.amon.trainsammler.data.preferences.TrainDexViewMode
import de.amon.trainsammler.designsystem.components.RailwayProgressTrack
import de.amon.trainsammler.designsystem.components.TrainGridCard
import de.amon.trainsammler.designsystem.components.TrainSammlerEmptyState
import de.amon.trainsammler.designsystem.components.TrainSammlerErrorState
import de.amon.trainsammler.designsystem.components.TrainSammlerLoadingState
import de.amon.trainsammler.designsystem.components.TrainTicketListCard
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import de.amon.trainsammler.domain.search.TrainSortOption
import de.amon.trainsammler.domain.stats.CollectionProgress

@Composable
fun CatalogScreen(
    viewModel: CatalogViewModel,
    onTrainClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    CatalogScreenContent(
        state = uiState,
        onTrainClick = onTrainClick,
        onCategorySelected = viewModel::selectCategory,
        onToggleOnlyUnspotted = viewModel::toggleOnlyUnspotted,
        onSearchExpandedChange = viewModel::setSearchExpanded,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onSortOptionSelected = viewModel::selectSortOption,
        onViewModeSelected = viewModel::selectViewMode,
        onResetFilters = viewModel::resetFilters,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreenContent(
    state: CatalogUiState,
    onTrainClick: (String) -> Unit,
    onCategorySelected: (TrainCategory?) -> Unit,
    onToggleOnlyUnspotted: () -> Unit,
    onSearchExpandedChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSortOptionSelected: (TrainSortOption) -> Unit,
    onViewModeSelected: (TrainDexViewMode) -> Unit,
    onResetFilters: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val readyState = state as? CatalogUiState.Ready
    val hasActiveQuery = readyState?.searchQuery?.isNotBlank() == true
    val isNonDefaultSort = readyState != null && readyState.sortOption != TrainSortOption.SERIES

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.canvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.nav_catalog),
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (readyState != null) {
                        Box {
                            IconButton(
                                onClick = { onSearchExpandedChange(!readyState.isSearchExpanded) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = TrainSammlerIcons.Search,
                                    contentDescription = stringResource(R.string.cd_search),
                                    tint = if (readyState.isSearchExpanded || hasActiveQuery) {
                                        colors.brandText
                                    } else {
                                        MaterialTheme.colorScheme.onBackground
                                    },
                                )
                            }
                            if (hasActiveQuery && !readyState.isSearchExpanded) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 10.dp, end = 10.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.brandFill),
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { sortMenuExpanded = true },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = TrainSammlerIcons.Sort,
                                    contentDescription = stringResource(R.string.cd_sort),
                                    tint = if (isNonDefaultSort) {
                                        colors.brandText
                                    } else {
                                        MaterialTheme.colorScheme.onBackground
                                    },
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                                containerColor = colors.surface,
                            ) {
                                TrainSortOption.entries.forEach { option ->
                                    val isSelected = readyState.sortOption == option
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.displayLabel(),
                                                fontWeight = if (isSelected) {
                                                    FontWeight.SemiBold
                                                } else {
                                                    FontWeight.Normal
                                                },
                                                color = if (isSelected) {
                                                    colors.brandText
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        },
                                        trailingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = TrainSammlerIcons.Check,
                                                    contentDescription = null,
                                                    tint = colors.brandText,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            sortMenuExpanded = false
                                            onSortOptionSelected(option)
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.canvas,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        when (state) {
            CatalogUiState.Loading -> {
                TrainSammlerLoadingState(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    message = stringResource(R.string.status_loading),
                )
            }

            is CatalogUiState.Error -> {
                TrainSammlerErrorState(
                    title = "Katalog nicht verfügbar",
                    message = state.message,
                    retryLabel = stringResource(R.string.action_retry),
                    onRetry = onRetry,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(spacing.md),
                )
            }

            is CatalogUiState.Ready -> {
                CatalogReadyContent(
                    state = state,
                    onTrainClick = onTrainClick,
                    onCategorySelected = onCategorySelected,
                    onToggleOnlyUnspotted = onToggleOnlyUnspotted,
                    onSearchExpandedChange = onSearchExpandedChange,
                    onSearchQueryChange = onSearchQueryChange,
                    onViewModeSelected = onViewModeSelected,
                    onResetFilters = onResetFilters,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }
}

@Composable
private fun CatalogReadyContent(
    state: CatalogUiState.Ready,
    onTrainClick: (String) -> Unit,
    onCategorySelected: (TrainCategory?) -> Unit,
    onToggleOnlyUnspotted: () -> Unit,
    onSearchExpandedChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onViewModeSelected: (TrainDexViewMode) -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val fontScale = LocalDensity.current.fontScale

    // Beide Scroll-Zustände bleiben erhalten, damit Raster <-> Liste denselben Anker-Zug behält
    // und die Rücknavigation aus den Zugdetails die Scrollposition wiederherstellt.
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    var pendingAnchorCatalogId by remember { mutableStateOf<String?>(null) }
    var previousViewMode by remember { mutableStateOf(state.viewMode) }

    val filterSignature = remember(
        state.selectedCategory,
        state.onlyUnspotted,
        state.searchQuery,
        state.sortOption,
    ) {
        "${state.selectedCategory?.jsonValue.orEmpty()}|${state.onlyUnspotted}|" +
            "${state.searchQuery.trim()}|${state.sortOption.name}"
    }
    var previousFilterSignature by rememberSaveable { mutableStateOf(filterSignature) }

    LaunchedEffect(filterSignature) {
        if (previousFilterSignature != filterSignature) {
            previousFilterSignature = filterSignature
            gridState.scrollToItem(0)
            listState.scrollToItem(0)
        }
    }

    val handleViewModeChange: (TrainDexViewMode) -> Unit = { targetMode ->
        if (targetMode != state.viewMode) {
            val visibleKey = when (state.viewMode) {
                TrainDexViewMode.GRID -> {
                    gridState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
                }
                TrainDexViewMode.TICKET_LIST -> {
                    listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
                }
            }
            val fallbackIndex = when (state.viewMode) {
                TrainDexViewMode.GRID -> gridState.firstVisibleItemIndex
                TrainDexViewMode.TICKET_LIST -> listState.firstVisibleItemIndex
            }
            pendingAnchorCatalogId = visibleKey ?: state.visibleItems.getOrNull(fallbackIndex)?.catalogId
            onViewModeSelected(targetMode)
        }
    }

    LaunchedEffect(state.viewMode) {
        if (previousViewMode == state.viewMode && pendingAnchorCatalogId == null) {
            return@LaunchedEffect
        }
        val anchorId = pendingAnchorCatalogId
        pendingAnchorCatalogId = null
        val targetIndex = anchorId?.let { id ->
            state.visibleItems.indexOfFirst { it.catalogId == id }
        }?.takeIf { it >= 0 }
        if (targetIndex != null) {
            when (state.viewMode) {
                TrainDexViewMode.GRID -> gridState.scrollToItem(targetIndex)
                TrainDexViewMode.TICKET_LIST -> listState.scrollToItem(targetIndex)
            }
        }
        previousViewMode = state.viewMode
    }

    Column(
        modifier = modifier,
    ) {
        AnimatedVisibility(
            visible = state.isSearchExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            CatalogSearchField(
                query = state.searchQuery,
                onQueryChange = onSearchQueryChange,
                onClose = {
                    if (state.searchQuery.isNotEmpty()) {
                        onSearchQueryChange("")
                    } else {
                        onSearchExpandedChange(false)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md, vertical = spacing.xxs),
            )
        }

        if (!state.isSearchExpanded && state.searchQuery.isNotBlank()) {
            ActiveSearchIndicatorRow(
                query = state.searchQuery,
                onOpenSearch = { onSearchExpandedChange(true) },
                onClearQuery = { onSearchQueryChange("") },
                modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xxs),
            )
        }

        CatalogProgressSection(
            progress = state.progress,
            selectedCategory = state.selectedCategory,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = spacing.xxs),
        )

        Spacer(modifier = Modifier.height(spacing.xs))

        CategoryFilterRow(
            selectedCategory = state.selectedCategory,
            onCategorySelected = onCategorySelected,
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.md, vertical = spacing.xxs),
        ) {
            val useStackedControls = fontScale >= 1.35f || maxWidth < 340.dp
            CatalogControlBar(
                visibleCount = state.visibleItems.size,
                onlyUnspotted = state.onlyUnspotted,
                viewMode = state.viewMode,
                stacked = useStackedControls,
                onToggleOnlyUnspotted = onToggleOnlyUnspotted,
                onViewModeSelected = handleViewModeChange,
            )
        }

        if (state.visibleItems.isEmpty()) {
            val (emptyTitle, emptyMessage) = when {
                state.searchQuery.isNotBlank() -> {
                    "Keine Treffer" to "Für „${state.searchQuery.trim()}“ wurden keine Baureihen gefunden."
                }
                state.onlyUnspotted -> {
                    "Alles entdeckt" to "Du hast in dieser Auswahl bereits jede Baureihe gespottet."
                }
                else -> {
                    "Keine Züge gefunden" to "In dieser Auswahl sind aktuell keine Baureihen vorhanden."
                }
            }

            TrainSammlerEmptyState(
                title = emptyTitle,
                message = emptyMessage,
                actionLabel = if (state.hasActiveFilters) {
                    stringResource(R.string.action_reset_filters)
                } else {
                    null
                },
                onAction = if (state.hasActiveFilters) onResetFilters else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(colors.canvas),
            ) {
                val columnCount = when {
                    fontScale >= 1.5f -> 1
                    maxWidth >= 840.dp -> 4
                    maxWidth >= 600.dp -> 3
                    else -> 2
                }

                when (state.viewMode) {
                    TrainDexViewMode.GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columnCount),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = spacing.md,
                                end = spacing.md,
                                top = spacing.xs,
                                bottom = spacing.xl,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            gridItems(
                                items = state.visibleItems,
                                key = { it.catalogId },
                            ) { item ->
                                TrainGridCard(
                                    train = item.train,
                                    isSpotted = item.isSpotted,
                                    spotCount = item.spotCount.takeIf { it > 0 },
                                    customCoverFile = (item.coverSource as? TrainCoverSource.UserPhoto)?.file,
                                    onClick = { onTrainClick(item.catalogId) },
                                )
                            }
                        }
                    }

                    TrainDexViewMode.TICKET_LIST -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = spacing.md,
                                end = spacing.md,
                                top = spacing.xs,
                                bottom = spacing.xl,
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            listItems(
                                items = state.visibleItems,
                                key = { it.catalogId },
                            ) { item ->
                                TrainTicketListCard(
                                    train = item.train,
                                    isSpotted = item.isSpotted,
                                    spotCount = item.spotCount.takeIf { it > 0 },
                                    customCoverFile = (item.coverSource as? TrainCoverSource.UserPhoto)?.file,
                                    onClick = { onTrainClick(item.catalogId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.focusRequester(focusRequester),
        singleLine = true,
        placeholder = {
            Text(
                text = "Züge suchen",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = TrainSammlerIcons.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon = {
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = TrainSammlerIcons.Close,
                    contentDescription = stringResource(R.string.cd_clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        shape = RoundedCornerShape(TrainSammlerTheme.radii.tile),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surface,
            unfocusedContainerColor = colors.surface,
            focusedBorderColor = colors.brandFill,
            unfocusedBorderColor = colors.borderSubtle,
            cursorColor = colors.brandFill,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = { focusManager.clearFocus() },
        ),
    )
}

@Composable
private fun ActiveSearchIndicatorRow(
    query: String,
    onOpenSearch: () -> Unit,
    onClearQuery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(TrainSammlerTheme.radii.chip),
        color = colors.brandFill.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, colors.brandFill.copy(alpha = 0.28f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable(onClick = onOpenSearch)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = TrainSammlerIcons.Search,
                contentDescription = null,
                tint = colors.brandText,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Suche: „${query.trim()}“",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.brandText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onClearQuery,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = TrainSammlerIcons.Close,
                    contentDescription = stringResource(R.string.cd_clear),
                    tint = colors.brandText,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun CatalogProgressSection(
    progress: CollectionProgress,
    selectedCategory: TrainCategory?,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val scopePrefix = selectedCategory?.let { "${it.chipLabel}: " } ?: ""
    val percentageColor = if (progress.isComplete) colors.success else colors.brandText
    val trackTint = if (progress.isComplete) colors.success else colors.brandFill
    val a11yLabel = selectedCategory?.let { "Fortschritt ${it.displayName}" }
        ?: "Gesamtfortschritt Train-Dex"

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$scopePrefix${progress.spottedCount} von ${progress.totalCount} entdeckt",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${progress.percentageInt} %",
                style = TrainSammlerTheme.typography.technicalValue,
                color = percentageColor,
                maxLines = 1,
            )
        }
        RailwayProgressTrack(
            progress = (progress.percentage / 100.0).toFloat(),
            tint = trackTint,
            accessibilityLabel = a11yLabel,
        )
    }
}

@Composable
private fun CategoryFilterRow(
    selectedCategory: TrainCategory?,
    onCategorySelected: (TrainCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val selectedIndex = if (selectedCategory == null) {
        0
    } else {
        TrainCategory.entries.indexOf(selectedCategory) + 1
    }
    val initialFirstVisibleIndex = if (selectedIndex >= TrainCategory.entries.size) {
        (selectedIndex - 2).coerceAtLeast(0)
    } else {
        0
    }
    val rowState = rememberLazyListState(initialFirstVisibleItemIndex = initialFirstVisibleIndex)

    LaunchedEffect(selectedIndex) {
        val layoutInfo = rowState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        val isFullyVisible = itemInfo != null &&
            itemInfo.offset >= layoutInfo.viewportStartOffset &&
            (itemInfo.offset + itemInfo.size) <= layoutInfo.viewportEndOffset
        if (!isFullyVisible) {
            rowState.animateScrollToItem(index = selectedIndex)
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            state = rowState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = spacing.md),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "all") {
                val isSelected = selectedCategory == null
                FilterChip(
                    selected = isSelected,
                    onClick = { onCategorySelected(null) },
                    label = {
                        Text(
                            text = "Alle",
                            maxLines = 1,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.brandFill,
                        selectedLabelColor = Color.White,
                        containerColor = colors.surface,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = colors.borderSubtle,
                        selectedBorderColor = colors.brandFill,
                        borderWidth = 1.dp,
                    ),
                )
            }
            listItems(
                items = TrainCategory.entries,
                key = { it.jsonValue },
            ) { category ->
                val isSelected = selectedCategory == category
                FilterChip(
                    selected = isSelected,
                    onClick = { onCategorySelected(if (isSelected) null else category) },
                    label = {
                        Text(
                            text = category.chipLabel,
                            maxLines = 1,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.brandFill,
                        selectedLabelColor = Color.White,
                        containerColor = colors.surface,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = colors.borderSubtle,
                        selectedBorderColor = colors.brandFill,
                        borderWidth = 1.dp,
                    ),
                )
            }
        }

        if (rowState.canScrollBackward) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(22.dp)
                    .height(48.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(colors.canvas, Color.Transparent),
                        ),
                    ),
            )
        }

        if (rowState.canScrollForward) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(24.dp)
                    .height(48.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, colors.canvas),
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun CatalogControlBar(
    visibleCount: Int,
    onlyUnspotted: Boolean,
    viewMode: TrainDexViewMode,
    stacked: Boolean,
    onToggleOnlyUnspotted: () -> Unit,
    onViewModeSelected: (TrainDexViewMode) -> Unit,
) {
    val countText = if (visibleCount == 1) "1 Zug" else "$visibleCount Züge"

    val countLabel: @Composable () -> Unit = {
        Text(
            text = countText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }

    val controlsCluster: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TrainSammlerTheme.spacing.xs),
        ) {
            MissingFilterSwitch(
                checked = onlyUnspotted,
                onToggle = onToggleOnlyUnspotted,
            )
            ViewModeToggle(
                viewMode = viewMode,
                onViewModeSelected = onViewModeSelected,
            )
        }
    }

    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(TrainSammlerTheme.spacing.xxs),
        ) {
            countLabel()
            controlsCluster()
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            countLabel()
            controlsCluster()
        }
    }
}

@Composable
private fun MissingFilterSwitch(
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .toggleable(
                value = checked,
                onValueChange = { onToggle() },
                role = Role.Switch,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "Fehlt mir"
            }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Fehlt mir",
            style = MaterialTheme.typography.labelLarge,
            color = if (checked) colors.brandText else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.brandFill,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = colors.chipBackground,
                uncheckedBorderColor = colors.borderStrong,
            ),
        )
    }
}

@Composable
private fun ViewModeToggle(
    viewMode: TrainDexViewMode,
    onViewModeSelected: (TrainDexViewMode) -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val gridCd = stringResource(R.string.cd_grid_view)
    val listCd = stringResource(R.string.cd_list_view)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.borderSubtle),
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ViewModeSegmentButton(
                isSelected = viewMode == TrainDexViewMode.GRID,
                contentDescription = gridCd,
                icon = TrainSammlerIcons.GridView,
                onClick = { onViewModeSelected(TrainDexViewMode.GRID) },
            )
            ViewModeSegmentButton(
                isSelected = viewMode == TrainDexViewMode.TICKET_LIST,
                contentDescription = listCd,
                icon = TrainSammlerIcons.ListView,
                onClick = { onViewModeSelected(TrainDexViewMode.TICKET_LIST) },
            )
        }
    }
}

@Composable
private fun ViewModeSegmentButton(
    isSelected: Boolean,
    contentDescription: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) colors.brandFill else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Tab
                this.selected = isSelected
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

private fun TrainSortOption.displayLabel(): String = when (this) {
    TrainSortOption.SERIES -> "Baureihe"
    TrainSortOption.RARITY -> "Seltenheit"
    TrainSortOption.NAME -> "Name A–Z"
    TrainSortOption.UNSPOTTED_FIRST -> "Unentdeckt zuerst"
}

// MARK: - Isolated Previews

private fun previewCatalogPhoto(assetName: String, label: String): TrainPhoto = TrainPhoto(
    assetName = assetName,
    filename = "$assetName.jpg",
    assetPath = "file:///android_asset/shared/assets/trains/$assetName.jpg",
    focalPoint = FocalPoint.Center,
    label = label,
    photographer = "TrainSammler Vorschau",
    license = "CC BY-SA 4.0",
)

private fun previewTrainItems(): List<TrainDexItemUiModel> {
    val trains = listOf(
        Triple(
            CatalogTrain(
                catalogId = "ice_regenbogen",
                seriesCode = "BR 403 (Tz 304)",
                commercialName = "Regenbogen-ICE",
                displayTitle = "Regenbogen-ICE",
                designation = "München",
                rarity = RarityTier.LEGENDARY,
                category = TrainCategory.SPECIAL,
                propulsion = PropulsionType.ELECTRIC,
                isDieselMultipleUnit = false,
                maxSpeedKmH = 330,
                manufacturer = "Siemens / Bombardier",
                builtFromYear = 2000,
                overviewDescription = "ICE 3 mit Regenbogen-Zierstreifen.",
                primaryPhoto = previewCatalogPhoto("ice_regenbogen", "Hauptansicht"),
            ),
            true,
            2,
        ),
        Triple(
            CatalogTrain(
                catalogId = "ice_3neo",
                seriesCode = "BR 408",
                commercialName = "ICE 3neo",
                displayTitle = "ICE 3neo",
                designation = null,
                rarity = RarityTier.UNCOMMON,
                category = TrainCategory.HIGH_SPEED,
                propulsion = PropulsionType.ELECTRIC,
                isDieselMultipleUnit = false,
                maxSpeedKmH = 320,
                manufacturer = "Siemens",
                builtFromYear = 2022,
                overviewDescription = "Moderner Hochgeschwindigkeitszug.",
                primaryPhoto = previewCatalogPhoto("ice_3neo", "Hauptansicht"),
            ),
            true,
            1,
        ),
        Triple(
            CatalogTrain(
                catalogId = "s_bahn_br423",
                seriesCode = "BR 423",
                commercialName = "S-Bahn Triebzug",
                displayTitle = "S-Bahn BR 423",
                designation = null,
                rarity = RarityTier.COMMON,
                category = TrainCategory.S_BAHN,
                propulsion = PropulsionType.ELECTRIC,
                isDieselMultipleUnit = false,
                maxSpeedKmH = 140,
                manufacturer = "Alstom / Bombardier",
                builtFromYear = 1998,
                overviewDescription = "Klassiker im S-Bahn-Netz.",
                primaryPhoto = previewCatalogPhoto("s_bahn_br423", "Hauptansicht"),
            ),
            false,
            0,
        ),
        Triple(
            CatalogTrain(
                catalogId = "mireo_plus_b",
                seriesCode = "BR 563",
                commercialName = "Mireo Plus B",
                displayTitle = "Mireo Plus B",
                designation = null,
                rarity = RarityTier.RARE,
                category = TrainCategory.REGIONAL,
                propulsion = PropulsionType.BATTERY,
                isDieselMultipleUnit = false,
                maxSpeedKmH = 140,
                manufacturer = "Siemens",
                builtFromYear = 2023,
                overviewDescription = "Batterie-Hybrid-Regionalzug.",
                primaryPhoto = previewCatalogPhoto("mireo_plus_b", "Hauptansicht"),
            ),
            false,
            0,
        ),
    )

    return trains.map { (train, spotted, count) ->
        TrainDexItemUiModel(
            train = train,
            isSpotted = spotted,
            spotCount = count,
            coverSource = TrainCoverSource.CatalogPhoto(train.primaryPhoto),
        )
    }
}

private fun previewReadyState(
    viewMode: TrainDexViewMode = TrainDexViewMode.GRID,
    empty: Boolean = false,
): CatalogUiState.Ready {
    val items = if (empty) emptyList() else previewTrainItems()
    return CatalogUiState.Ready(
        allTrains = previewTrainItems().map { it.train },
        summary = SharedResourceSummary(
            catalogVersion = "2.1",
            activeTrainCount = 50,
            photoCount = 107,
            bingoIncidentCount = 40,
            rankCount = 8,
            achievementCount = 12,
        ),
        progress = CollectionProgress(
            spottedCount = 2,
            totalCount = 4,
            percentage = 50.0,
            percentageInt = 50,
            remainingCount = 2,
            isComplete = false,
        ),
        visibleItems = items,
        selectedCategory = null,
        onlyUnspotted = empty,
        searchQuery = if (empty) "Transrapid" else "",
        viewMode = viewMode,
    )
}

@Preview(name = "Train-Dex Grid Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun CatalogGridLightPreview() {
    TrainSammlerTheme(darkTheme = false) {
        CatalogScreenContent(
            state = previewReadyState(viewMode = TrainDexViewMode.GRID),
            onTrainClick = {},
            onCategorySelected = {},
            onToggleOnlyUnspotted = {},
            onSearchExpandedChange = {},
            onSearchQueryChange = {},
            onSortOptionSelected = {},
            onViewModeSelected = {},
            onResetFilters = {},
            onRetry = {},
        )
    }
}

@Preview(name = "Train-Dex List Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun CatalogListLightPreview() {
    TrainSammlerTheme(darkTheme = false) {
        CatalogScreenContent(
            state = previewReadyState(viewMode = TrainDexViewMode.TICKET_LIST),
            onTrainClick = {},
            onCategorySelected = {},
            onToggleOnlyUnspotted = {},
            onSearchExpandedChange = {},
            onSearchQueryChange = {},
            onSortOptionSelected = {},
            onViewModeSelected = {},
            onResetFilters = {},
            onRetry = {},
        )
    }
}

@Preview(name = "Train-Dex Grid Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun CatalogGridDarkPreview() {
    TrainSammlerTheme(darkTheme = true) {
        CatalogScreenContent(
            state = previewReadyState(viewMode = TrainDexViewMode.GRID),
            onTrainClick = {},
            onCategorySelected = {},
            onToggleOnlyUnspotted = {},
            onSearchExpandedChange = {},
            onSearchQueryChange = {},
            onSortOptionSelected = {},
            onViewModeSelected = {},
            onResetFilters = {},
            onRetry = {},
        )
    }
}

@Preview(name = "Train-Dex List Dark", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun CatalogListDarkPreview() {
    TrainSammlerTheme(darkTheme = true) {
        CatalogScreenContent(
            state = previewReadyState(viewMode = TrainDexViewMode.TICKET_LIST),
            onTrainClick = {},
            onCategorySelected = {},
            onToggleOnlyUnspotted = {},
            onSearchExpandedChange = {},
            onSearchQueryChange = {},
            onSortOptionSelected = {},
            onViewModeSelected = {},
            onResetFilters = {},
            onRetry = {},
        )
    }
}

@Preview(name = "Train-Dex Empty Light", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun CatalogEmptyLightPreview() {
    TrainSammlerTheme(darkTheme = false) {
        CatalogScreenContent(
            state = previewReadyState(empty = true),
            onTrainClick = {},
            onCategorySelected = {},
            onToggleOnlyUnspotted = {},
            onSearchExpandedChange = {},
            onSearchQueryChange = {},
            onSortOptionSelected = {},
            onViewModeSelected = {},
            onResetFilters = {},
            onRetry = {},
        )
    }
}

@Preview(
    name = "Train-Dex Large Font",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    fontScale = 1.6f,
)
@Composable
private fun CatalogLargeFontPreview() {
    TrainSammlerTheme(darkTheme = false) {
        CatalogScreenContent(
            state = previewReadyState(viewMode = TrainDexViewMode.GRID),
            onTrainClick = {},
            onCategorySelected = {},
            onToggleOnlyUnspotted = {},
            onSearchExpandedChange = {},
            onSearchQueryChange = {},
            onSortOptionSelected = {},
            onViewModeSelected = {},
            onResetFilters = {},
            onRetry = {},
        )
    }
}
