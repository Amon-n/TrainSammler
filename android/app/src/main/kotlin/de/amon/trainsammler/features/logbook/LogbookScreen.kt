package de.amon.trainsammler.features.logbook

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.components.HorizontalRailwayTicketShape
import de.amon.trainsammler.designsystem.components.RarityBadge
import de.amon.trainsammler.designsystem.components.TrainSammlerEmptyState
import de.amon.trainsammler.designsystem.components.TrainSammlerErrorState
import de.amon.trainsammler.designsystem.components.TrainSammlerLoadingState
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import de.amon.trainsammler.features.spotting.TrainPickerBottomSheet
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.delay

@Composable
fun LogbookScreen(
    viewModel: LogbookViewModel,
    onSpottingClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LogbookScreenContent(
        state = uiState,
        onSpottingClick = onSpottingClick,
        modifier = modifier,
        onFilterSelected = viewModel::selectFilter,
        onSearchExpandedChange = viewModel::setSearchExpanded,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onResetFilters = viewModel::resetFilters,
        onRequestIdentify = viewModel::requestIdentify,
        onDismissIdentifyPicker = viewModel::dismissIdentifyPicker,
        onIdentifyTrainSelected = viewModel::identifySpotting,
        onDismissToast = viewModel::dismissToast,
        onDismissError = viewModel::dismissError,
        onRetry = viewModel::retry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogbookScreenContent(
    state: LogbookUiState,
    onSpottingClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onFilterSelected: (LogbookFilter) -> Unit = {},
    onSearchExpandedChange: (Boolean) -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onResetFilters: () -> Unit = {},
    onRequestIdentify: (String) -> Unit = {},
    onDismissIdentifyPicker: () -> Unit = {},
    onIdentifyTrainSelected: (String, CatalogTrain) -> Unit = { _, _ -> },
    onDismissToast: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val readyState = state as? LogbookUiState.Ready
    val hasActiveQuery = readyState?.searchQuery?.isNotBlank() == true

    LaunchedEffect(readyState?.toastBanner?.id) {
        if (readyState?.toastBanner != null) {
            delay(3_600L)
            onDismissToast()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.canvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.logbook_title),
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (readyState != null && readyState.totalCount > 0) {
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
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.canvas,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (state) {
                LogbookUiState.Loading -> {
                    TrainSammlerLoadingState(
                        message = stringResource(R.string.status_loading),
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is LogbookUiState.Error -> {
                    TrainSammlerErrorState(
                        title = stringResource(R.string.logbook_error_title),
                        message = state.message,
                        retryLabel = stringResource(R.string.action_retry),
                        onRetry = onRetry,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(spacing.md),
                    )
                }

                is LogbookUiState.Ready -> {
                    LogbookReadyContent(
                        state = state,
                        onSpottingClick = onSpottingClick,
                        onFilterSelected = onFilterSelected,
                        onSearchExpandedChange = onSearchExpandedChange,
                        onSearchQueryChange = onSearchQueryChange,
                        onResetFilters = onResetFilters,
                        onRequestIdentify = onRequestIdentify,
                        onDismissError = onDismissError,
                    )
                }
            }

            // One-Shot XP-Erfolgsbanner oben über der Liste
            AnimatedVisibility(
                visible = readyState?.toastBanner != null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = spacing.md, vertical = spacing.xs),
            ) {
                readyState?.toastBanner?.let { banner ->
                    LogbookXpToastBanner(
                        banner = banner,
                        onDismiss = onDismissToast,
                    )
                }
            }
        }
    }

    val identifyingId = readyState?.identifyingSpottingId
    if (readyState != null && identifyingId != null) {
        val identifyingEntry = remember(readyState.sections, identifyingId) {
            readyState.sections.firstNotNullOfOrNull { section ->
                section.entries.firstOrNull { it.id == identifyingId }
            }
        }
        val isLegacyAmbiguous = identifyingEntry?.status == LogbookEntryStatus.LEGACY_AMBIGUOUS
        TrainPickerBottomSheet(
            trains = readyState.activeTrains,
            selectedCatalogId = null,
            title = stringResource(
                if (isLegacyAmbiguous) {
                    R.string.logbook_picker_legacy_title
                } else {
                    R.string.logbook_picker_identify_title
                },
            ),
            onSelectTrain = { train ->
                onIdentifyTrainSelected(identifyingId, train)
            },
            onDismiss = onDismissIdentifyPicker,
            allowUnidentifiedOption = false,
            onSelectUnidentified = null,
            preferredCatalogIds = if (isLegacyAmbiguous) {
                listOf("s_bahn_br423", "s_bahn_br430")
            } else {
                emptyList()
            },
            preferredSectionTitle = if (isLegacyAmbiguous) {
                stringResource(R.string.logbook_picker_legacy_quick_section)
            } else {
                null
            },
        )
    }
}

@Composable
private fun LogbookReadyContent(
    state: LogbookUiState.Ready,
    onSpottingClick: (String) -> Unit,
    onFilterSelected: (LogbookFilter) -> Unit,
    onSearchExpandedChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onResetFilters: () -> Unit,
    onRequestIdentify: (String) -> Unit,
    onDismissError: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val focusManager = LocalFocusManager.current

    Column(modifier = Modifier.fillMaxSize()) {
        // Suchleiste
        AnimatedVisibility(
            visible = state.isSearchExpanded && state.totalCount > 0,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md)
                    .padding(bottom = spacing.xs),
                placeholder = {
                    Text(
                        text = stringResource(R.string.logbook_search_placeholder),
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
                        onClick = {
                            if (state.searchQuery.isNotEmpty()) {
                                onSearchQueryChange("")
                            } else {
                                onSearchExpandedChange(false)
                            }
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Close,
                            contentDescription = stringResource(R.string.logbook_search_clear),
                        )
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { focusManager.clearFocus() },
                ),
                shape = RoundedCornerShape(TrainSammlerTheme.radii.tile),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.brandFill,
                    unfocusedBorderColor = colors.borderSubtle,
                ),
            )
        }

        // Filter-Chips mit echter Anzahl (inkl. automatischem Einscrollen bei großer Schrift)
        if (state.totalCount > 0) {
            val filterListState = rememberLazyListState()
            LaunchedEffect(state.selectedFilter, state.legacyCount) {
                val targetIndex = when (state.selectedFilter) {
                    LogbookFilter.ALL -> 0
                    LogbookFilter.UNIDENTIFIED -> 1
                    LogbookFilter.LEGACY -> if (state.legacyCount > 0) 2 else 0
                }
                filterListState.animateScrollToItem(targetIndex)
            }
            LazyRow(
                state = filterListState,
                contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.xxs),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                item(key = "filter_all") {
                    LogbookFilterChip(
                        label = stringResource(R.string.logbook_filter_all, state.totalCount),
                        selected = state.selectedFilter == LogbookFilter.ALL,
                        onClick = { onFilterSelected(LogbookFilter.ALL) },
                    )
                }
                item(key = "filter_unidentified") {
                    LogbookFilterChip(
                        label = stringResource(
                            R.string.logbook_filter_unidentified,
                            state.unidentifiedCount,
                        ),
                        selected = state.selectedFilter == LogbookFilter.UNIDENTIFIED,
                        accentColor = if (state.unidentifiedCount > 0) colors.warning else null,
                        onClick = { onFilterSelected(LogbookFilter.UNIDENTIFIED) },
                    )
                }
                if (state.legacyCount > 0) {
                    item(key = "filter_legacy") {
                        LogbookFilterChip(
                            label = stringResource(
                                R.string.logbook_filter_legacy,
                                state.legacyCount,
                            ),
                            selected = state.selectedFilter == LogbookFilter.LEGACY,
                            accentColor = colors.warning,
                            onClick = { onFilterSelected(LogbookFilter.LEGACY) },
                        )
                    }
                }
            }
        }

        // Fehlerbanner (falls eine Aktion fehlschlug)
        AnimatedVisibility(visible = state.errorMessage != null) {
            state.errorMessage?.let { message ->
                LogbookInlineErrorBanner(
                    message = message,
                    onDismiss = onDismissError,
                    modifier = Modifier
                        .padding(horizontal = spacing.md)
                        .padding(top = spacing.xs),
                )
            }
        }

        when {
            state.totalCount == 0 -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    TrainSammlerEmptyState(
                        title = stringResource(R.string.logbook_empty_title),
                        message = stringResource(R.string.logbook_empty_message),
                        icon = TrainSammlerIcons.Logbook,
                    )
                }
            }

            state.sections.isEmpty() -> {
                val hasSearch = state.searchQuery.isNotBlank()
                val title = when {
                    hasSearch -> stringResource(R.string.logbook_empty_search_title)
                    state.selectedFilter == LogbookFilter.UNIDENTIFIED ->
                        stringResource(R.string.logbook_empty_unidentified_title)

                    else -> stringResource(R.string.logbook_empty_search_title)
                }
                val message = when {
                    hasSearch -> stringResource(R.string.logbook_empty_search_message)
                    state.selectedFilter == LogbookFilter.UNIDENTIFIED ->
                        stringResource(R.string.logbook_empty_unidentified_message)

                    else -> stringResource(R.string.logbook_empty_search_message)
                }
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    TrainSammlerEmptyState(
                        title = title,
                        message = message,
                        actionLabel = stringResource(R.string.action_reset_filters),
                        onAction = onResetFilters,
                        icon = if (hasSearch) TrainSammlerIcons.Search else TrainSammlerIcons.Check,
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = spacing.md,
                        end = spacing.md,
                        top = spacing.xs,
                        bottom = spacing.xxl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    state.sections.forEach { section ->
                        item(
                            key = "day_${section.key}",
                            contentType = "day_header",
                        ) {
                            LogbookDayHeader(
                                label = section.label,
                                count = section.entries.size,
                                modifier = Modifier.padding(top = spacing.xxs),
                            )
                        }

                        items(
                            items = section.entries,
                            key = { entry -> entry.id },
                            contentType = { entry ->
                                if (entry.needsIdentification) "entry_action" else "entry_regular"
                            },
                        ) { entry ->
                            LogbookTicketCard(
                                entry = entry,
                                isIdentifying = state.isIdentifying &&
                                    state.identifyingSpottingId == entry.id,
                                onClick = { onSpottingClick(entry.id) },
                                onIdentifyClick = { onRequestIdentify(entry.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogbookFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accentColor: Color? = null,
) {
    val colors = TrainSammlerTheme.colors
    val selectedColor = accentColor ?: colors.brandFill
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surface,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = selectedColor.copy(alpha = 0.14f),
            selectedLabelColor = accentColor ?: colors.brandText,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.borderSubtle,
            selectedBorderColor = selectedColor.copy(alpha = 0.48f),
        ),
    )
}

@Composable
private fun LogbookDayHeader(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (count == 1) "1 Eintrag" else "$count Einträge",
            style = TrainSammlerTheme.typography.technicalCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LogbookTicketCard(
    entry: LogbookEntryItem,
    isIdentifying: Boolean,
    onClick: () -> Unit,
    onIdentifyClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val radii = TrainSammlerTheme.radii
    val isDark = colors.canvas.luminance() < 0.5f
    val fontScale = LocalDensity.current.fontScale
    val notchRadius = 5.5.dp

    var measuredLeftWidth by remember { mutableFloatStateOf(0f) }
    val ticketShape = remember(radii.card, notchRadius, measuredLeftWidth) {
        HorizontalRailwayTicketShape(
            cornerRadius = radii.card,
            notchRadius = notchRadius,
            notchXRatio = 0.30f,
            notchXPx = measuredLeftWidth.takeIf { it > 0f },
        )
    }

    val borderStroke = when {
        entry.status == LogbookEntryStatus.UNIDENTIFIED ->
            BorderStroke(1.2.dp, colors.warning.copy(alpha = if (isDark) 0.50f else 0.42f))

        entry.status == LogbookEntryStatus.LEGACY_AMBIGUOUS ->
            BorderStroke(1.2.dp, colors.warning.copy(alpha = if (isDark) 0.45f else 0.35f))

        entry.rarity == RarityTier.LEGENDARY ->
            BorderStroke(1.5.dp, colors.legendaryBorderBrush)

        else ->
            BorderStroke(1.dp, colors.borderSubtle)
    }

    val timeLabel = remember(entry.spottedAtEpochMs) {
        LogbookDateFormatter.formatTime(entry.spottedAtEpochMs)
    }

    val a11ySummary = buildString {
        append(entry.title)
        entry.seriesCode?.takeIf { it != entry.title }?.let { append(", $it") }
        append(", $timeLabel Uhr")
        entry.stationOrLocationName?.let { append(", $it") }
        entry.normalizedTz?.let { append(", Tz $it") }
        if (entry.earnedXp > 0) append(", plus ${entry.earnedXp} XP")
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 90.dp)
            .semantics(mergeDescendants = false) {
                role = Role.Button
                contentDescription = a11ySummary
            },
        shape = ticketShape,
        color = colors.surface,
        border = borderStroke,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Linke Sektion: Persönliches Foto ODER klar erkennbare Ersatzdarstellung (kein Katalogfoto!)
            Box(
                modifier = Modifier
                    .onSizeChanged { measuredLeftWidth = it.width.toFloat() }
                    .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                LogbookPhotoThumbnail(
                    entry = entry,
                    modifier = Modifier.size(width = 88.dp, height = 74.dp),
                )
            }

            LogbookVerticalPerforation(
                color = colors.borderStrong,
                verticalInset = notchRadius + 3.dp,
            )

            // Rechte Sektion: Titel, Metadaten, Badges, Notiz & ggf. „Jetzt bestimmen“
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 11.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = if (fontScale >= 1.3f) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val seriesLine = buildList {
                            entry.seriesCode
                                ?.takeIf { it != entry.title }
                                ?.replace(' ', '\u00A0')
                                ?.let(::add)
                            entry.normalizedTz?.let { add("Tz\u00A0$it") }
                            add("$timeLabel\u00A0Uhr")
                        }.joinToString(" · ")
                        Text(
                            text = seriesLine,
                            style = TrainSammlerTheme.typography.technicalCaption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (fontScale >= 1.3f) 3 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // XP-Pill
                    LogbookXpBadge(
                        earnedXp = entry.earnedXp,
                        isPending = entry.status == LogbookEntryStatus.UNIDENTIFIED,
                    )
                }

                // Ort
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.MapPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = entry.stationOrLocationName
                            ?: stringResource(R.string.logbook_location_fallback),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (fontScale >= 1.3f) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Status-/Seltenheitszeile
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when (entry.status) {
                        LogbookEntryStatus.REGULAR -> {
                            entry.rarity?.let { RarityBadge(rarity = it) }
                            if (entry.isCustomCover) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.gold.copy(alpha = if (isDark) 0.22f else 0.14f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(
                                            imageVector = TrainSammlerIcons.Star,
                                            contentDescription = null,
                                            tint = colors.gold,
                                            modifier = Modifier.size(10.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.logbook_badge_cover),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = colors.gold,
                                        )
                                    }
                                }
                            }
                        }

                        LogbookEntryStatus.UNIDENTIFIED -> {
                            LogbookStatusChip(
                                label = stringResource(R.string.logbook_unidentified_title),
                                tint = colors.warning,
                            )
                        }

                        LogbookEntryStatus.LEGACY_AMBIGUOUS,
                        LogbookEntryStatus.LEGACY_UNLINKED,
                        -> {
                            LogbookStatusChip(
                                label = stringResource(R.string.logbook_legacy_ambiguous_badge),
                                tint = colors.warning,
                            )
                        }
                    }
                }

                // Notiz-Vorschau
                if (!entry.notes.isNullOrBlank()) {
                    Text(
                        text = entry.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (entry.status == LogbookEntryStatus.LEGACY_AMBIGUOUS) {
                    Text(
                        text = stringResource(R.string.logbook_legacy_ambiguous_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.warning,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (entry.status == LogbookEntryStatus.UNIDENTIFIED) {
                    Text(
                        text = stringResource(R.string.logbook_unidentified_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Direktaktion für unbestimmte & Altbestand-Sichtungen (>= 48 dp Touch-Target)
                if (entry.needsIdentification) {
                    val actionLabel = when {
                        isIdentifying -> "Wird zugeordnet …"
                        entry.status == LogbookEntryStatus.LEGACY_AMBIGUOUS ->
                            stringResource(R.string.logbook_action_resolve_legacy)
                        else -> stringResource(R.string.logbook_action_identify_now)
                    }
                    TextButton(
                        onClick = onIdentifyClick,
                        enabled = !isIdentifying,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(TrainSammlerTheme.radii.chip),
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = colors.brandFill.copy(alpha = 0.12f),
                            contentColor = colors.brandText,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Sparkles,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LogbookPhotoThumbnail(
    entry: LogbookEntryItem,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val shape = RoundedCornerShape(10.dp)
    var loadFailed by remember(entry.photoFile?.absolutePath) { mutableStateOf(false) }

    if (entry.photoFile != null && !loadFailed) {
        val context = LocalContext.current
        val request = remember(context, entry.photoFile.absolutePath) {
            ImageRequest.Builder(context)
                .data(entry.photoFile)
                .size(320)
                .build()
        }
        Box(
            modifier = modifier
                .clip(shape)
                .background(colors.surfaceElevated),
        ) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
            if (entry.isCustomCover) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.76f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.Star,
                        contentDescription = null,
                        tint = Color(0xFFF5C442),
                        modifier = Modifier
                            .padding(3.dp)
                            .size(10.dp),
                    )
                }
            }
        }
    } else {
        // Bewusst klar erkennbare Ersatzdarstellung (kein Katalogfoto!).
        val isNeedsAction = entry.needsIdentification
        val tint = if (isNeedsAction) colors.warning else MaterialTheme.colorScheme.onSurfaceVariant
        val containerColor = if (isNeedsAction) {
            colors.warning.copy(alpha = 0.12f)
        } else {
            colors.surfaceElevated
        }
        val placeholderIcon = when {
            entry.status == LogbookEntryStatus.UNIDENTIFIED -> TrainSammlerIcons.HelpOutline
            entry.status == LogbookEntryStatus.LEGACY_AMBIGUOUS -> TrainSammlerIcons.Warning
            else -> TrainSammlerIcons.Photo
        }
        val caption = when {
            entry.hasMissingOrInvalidPhoto || loadFailed ->
                stringResource(R.string.logbook_photo_unavailable)

            else -> stringResource(R.string.logbook_no_photo)
        }

        Column(
            modifier = modifier
                .clip(shape)
                .background(containerColor)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = placeholderIcon,
                contentDescription = null,
                tint = tint.copy(alpha = 0.85f),
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = tint.copy(alpha = 0.90f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun LogbookVerticalPerforation(
    color: Color,
    verticalInset: Dp,
) {
    Canvas(
        modifier = Modifier
            .fillMaxHeight()
            .padding(vertical = verticalInset)
            .width(1.dp),
    ) {
        drawLine(
            color = color,
            start = Offset(size.width / 2f, 0f),
            end = Offset(size.width / 2f, size.height),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(4.dp.toPx(), 4.dp.toPx()),
                phase = 0f,
            ),
        )
    }
}

@Composable
private fun LogbookStatusChip(
    label: String,
    tint: Color,
) {
    val isDark = TrainSammlerTheme.colors.canvas.luminance() < 0.5f
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = if (isDark) 0.20f else 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = if (isDark) 0.44f else 0.30f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun LogbookXpBadge(
    earnedXp: Int,
    isPending: Boolean,
) {
    val colors = TrainSammlerTheme.colors
    val tint = if (isPending) MaterialTheme.colorScheme.onSurfaceVariant else colors.success
    val bg = if (isPending) colors.surfaceElevated else colors.success.copy(alpha = 0.14f)
    Surface(
        shape = CircleShape,
        color = bg,
    ) {
        Text(
            text = if (isPending) {
                stringResource(R.string.logbook_xp_pending)
            } else {
                stringResource(R.string.logbook_xp_format, earnedXp)
            },
            style = TrainSammlerTheme.typography.technicalCaption.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = tint,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun LogbookXpToastBanner(
    banner: LogbookToastBanner,
    onDismiss: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val accent = if (banner.isFirstCatch) colors.gold else colors.success

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onDismiss)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
            },
        shape = RoundedCornerShape(TrainSammlerTheme.radii.card),
        color = colors.surface,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (banner.isFirstCatch) {
                            TrainSammlerIcons.Crown
                        } else {
                            TrainSammlerIcons.Check
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = banner.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    banner.badge?.let { badge ->
                        Surface(
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.18f),
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                ),
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = banner.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun LogbookInlineErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(TrainSammlerTheme.radii.tile),
        color = colors.brandFill.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, colors.brandText.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = TrainSammlerIcons.ErrorOutline,
                contentDescription = null,
                tint = colors.brandText,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = TrainSammlerIcons.Close,
                    contentDescription = stringResource(R.string.cd_close),
                    tint = colors.brandText,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private fun previewCatalogTrain(
    catalogId: String = "ice_3neo",
    seriesCode: String = "BR 408",
    title: String = "ICE 3neo",
    rarity: RarityTier = RarityTier.UNCOMMON,
): CatalogTrain = CatalogTrain(
    catalogId = catalogId,
    seriesCode = seriesCode,
    commercialName = title,
    displayTitle = title,
    designation = null,
    rarity = rarity,
    category = TrainCategory.HIGH_SPEED,
    propulsion = PropulsionType.ELECTRIC,
    isDieselMultipleUnit = false,
    maxSpeedKmH = 320,
    manufacturer = "Siemens",
    builtFromYear = 2022,
    overviewDescription = "",
    primaryPhoto = TrainPhoto(
        assetName = catalogId,
        filename = "$catalogId.jpg",
        assetPath = "file:///android_asset/shared/assets/trains/$catalogId.jpg",
        focalPoint = FocalPoint.Center,
        label = title,
        photographer = "Beispiel",
        license = "CC BY-SA 4.0",
    ),
)

private fun previewLogbookReadyState(
    filter: LogbookFilter = LogbookFilter.ALL,
    empty: Boolean = false,
): LogbookUiState.Ready {
    val today = LocalDate.of(2026, 12, 30)
    val yesterday = today.minusDays(1)
    val ice = previewCatalogTrain()
    val regen = previewCatalogTrain(
        catalogId = "ice_regenbogen",
        seriesCode = "BR 403",
        title = "Regenbogen-ICE",
        rarity = RarityTier.LEGENDARY,
    )
    if (empty) {
        return LogbookUiState.Ready(
            sections = emptyList(),
            activeTrains = listOf(ice, regen),
            totalCount = 0,
            unidentifiedCount = 0,
            legacyCount = 0,
            selectedFilter = filter,
        )
    }

    val entry1 = LogbookEntryItem(
        id = "11111111-1111-1111-1111-111111111111",
        trainCatalogId = null,
        train = null,
        status = LogbookEntryStatus.UNIDENTIFIED,
        title = "Unbestimmt",
        seriesCode = null,
        rarity = null,
        category = null,
        spottedAtEpochMs = 1_798_632_000_000L,
        dayKey = today,
        stationOrLocationName = "Frankfurt (Main) Hbf",
        latitude = 50.1071,
        longitude = 8.6638,
        normalizedTz = null,
        rawTzNumber = null,
        notes = "Roter Doppelstockzug am Gleis 9",
        photoFile = null,
        hasMissingOrInvalidPhoto = false,
        earnedXp = 0,
        isCustomCover = false,
    )
    val entry2 = LogbookEntryItem(
        id = "22222222-2222-2222-2222-222222222222",
        trainCatalogId = regen.catalogId,
        train = regen,
        status = LogbookEntryStatus.REGULAR,
        title = regen.displayTitle,
        seriesCode = regen.seriesCode,
        rarity = regen.rarity,
        category = regen.category,
        spottedAtEpochMs = 1_798_624_800_000L,
        dayKey = today,
        stationOrLocationName = "München Hbf",
        latitude = 48.1402,
        longitude = 11.5586,
        normalizedTz = "304",
        rawTzNumber = "Tz 304",
        notes = "Pünktliche Einfahrt im Abendlicht.",
        photoFile = null,
        hasMissingOrInvalidPhoto = false,
        earnedXp = 225,
        isCustomCover = false,
    )
    val entry3 = LogbookEntryItem(
        id = "33333333-3333-3333-3333-333333333333",
        trainCatalogId = "legacy_s_bahn_423_430",
        train = null,
        status = LogbookEntryStatus.LEGACY_AMBIGUOUS,
        title = "BR 423 / 430",
        seriesCode = "BR 423 / 430",
        rarity = null,
        category = TrainCategory.S_BAHN,
        spottedAtEpochMs = 1_798_542_000_000L,
        dayKey = yesterday,
        stationOrLocationName = "Stuttgart Hbf (tief)",
        latitude = null,
        longitude = null,
        normalizedTz = null,
        rawTzNumber = null,
        notes = null,
        photoFile = null,
        hasMissingOrInvalidPhoto = false,
        earnedXp = 50,
        isCustomCover = false,
    )

    val sections = if (filter == LogbookFilter.UNIDENTIFIED) {
        listOf(LogbookDaySection(today.toString(), today, "Heute", listOf(entry1)))
    } else {
        listOf(
            LogbookDaySection(today.toString(), today, "Heute", listOf(entry1, entry2)),
            LogbookDaySection(yesterday.toString(), yesterday, "Gestern", listOf(entry3)),
        )
    }

    return LogbookUiState.Ready(
        sections = sections,
        activeTrains = listOf(ice, regen),
        totalCount = 3,
        unidentifiedCount = 1,
        legacyCount = 1,
        selectedFilter = filter,
    )
}

@Preview(name = "Logbook List – Light", showBackground = true)
@Preview(
    name = "Logbook List – Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun LogbookListPreview() {
    val isDark = (LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    TrainSammlerTheme(darkTheme = isDark) {
        LogbookScreenContent(
            state = previewLogbookReadyState(),
            onSpottingClick = {},
        )
    }
}

@Preview(name = "Logbook Filter Unidentified", showBackground = true)
@Composable
private fun LogbookFilterUnidentifiedPreview() {
    TrainSammlerTheme(darkTheme = false) {
        LogbookScreenContent(
            state = previewLogbookReadyState(filter = LogbookFilter.UNIDENTIFIED),
            onSpottingClick = {},
        )
    }
}

@Preview(name = "Logbook Empty", showBackground = true)
@Composable
private fun LogbookEmptyPreview() {
    TrainSammlerTheme(darkTheme = false) {
        LogbookScreenContent(
            state = previewLogbookReadyState(empty = true),
            onSpottingClick = {},
        )
    }
}
