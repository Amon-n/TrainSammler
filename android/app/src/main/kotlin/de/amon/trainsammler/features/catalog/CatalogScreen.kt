package de.amon.trainsammler.features.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.amon.trainsammler.designsystem.components.FoundationStatusCard
import de.amon.trainsammler.designsystem.components.RailwayProgressTrack
import de.amon.trainsammler.designsystem.components.TrainCatalogCard
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.TrainCategory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    viewModel: CatalogViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.canvas,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    ) {
                        Text(text = "Train-Dex")
                        if (uiState is CatalogUiState.Ready) {
                            val ready = uiState as CatalogUiState.Ready
                            Text(
                                text = "· ${ready.summary.activeTrainCount}",
                                style = TrainSammlerTheme.typography.technicalValue,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
        when (val state = uiState) {
            CatalogUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = colors.brandFill)
                }
            }

            is CatalogUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(spacing.md),
                    contentAlignment = Alignment.Center,
                ) {
                    FoundationStatusCard(
                        badge = "Ladefehler",
                        title = "Shared-Ressourcen nicht verfügbar",
                        description = state.message,
                    )
                }
            }

            is CatalogUiState.Ready -> {
                val fontScale = LocalDensity.current.fontScale
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    val columnCount = when {
                        fontScale >= 1.5f -> 1
                        maxWidth >= 600.dp -> 3
                        else -> 2
                    }
                    val isSingleColumn = columnCount == 1
                    val visible = state.visibleTrains

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columnCount),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = spacing.md,
                            end = spacing.md,
                            top = spacing.xxs,
                            bottom = spacing.xl,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${visible.size} von ${state.summary.activeTrainCount} Baureihen geladen",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "v${state.summary.catalogVersion}",
                                        style = TrainSammlerTheme.typography.technicalCaption,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                RailwayProgressTrack(
                                    progress = 0f,
                                    accessibilityLabel = "Train-Dex Katalog-Vorschau, Sammlungsstatus folgt in WP5",
                                )
                                Text(
                                    text = "WP4 Ressourcen-Nachweis: echte Katalogdaten & Fotos aus shared/. Detailansicht, Suche und Entdeckt-Status (Graustufen) folgen in WP5/WP6.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        item(span = { GridItemSpan(maxLineSpan) }) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                item {
                                    FilterChip(
                                        selected = state.selectedCategory == null,
                                        onClick = { viewModel.selectCategory(null) },
                                        label = { Text("Alle") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.brandFill,
                                            selectedLabelColor = androidx.compose.ui.graphics.Color.White,
                                            containerColor = colors.chipBackground,
                                        ),
                                    )
                                }
                                items(TrainCategory.entries) { category ->
                                    val selected = state.selectedCategory == category
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            viewModel.selectCategory(if (selected) null else category)
                                        },
                                        label = { Text(category.shortLabel) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.brandFill,
                                            selectedLabelColor = androidx.compose.ui.graphics.Color.White,
                                            containerColor = colors.chipBackground,
                                        ),
                                    )
                                }
                            }
                        }

                        items(
                            items = visible,
                            key = { it.catalogId },
                        ) { train ->
                            TrainCatalogCard(
                                train = train,
                                isSingleColumn = isSingleColumn,
                            )
                        }
                    }
                }
            }
        }
    }
}
