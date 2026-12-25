package de.amon.trainsammler.features.logbook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import de.amon.trainsammler.designsystem.components.FoundationStatusCard
import de.amon.trainsammler.designsystem.components.RailwayTicketCard
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogbookScreen(
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.canvas,
        topBar = {
            TopAppBar(
                title = { Text(text = "Logbuch") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.canvas,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            item {
                FoundationStatusCard(
                    badge = "WP4 · Grundgerüst",
                    title = "Logbuch & Kartenansicht folgen in WP5–WP8",
                    description = "Lokale Sichtungs- und Bingo-Historie (Room + Dateispeicher) folgt in WP5/WP6. Die Kartenansicht (MapLibre + OpenFreeMap vorbehaltlich Datenschutzprüfung) ist für WP8 geplant.",
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = "Designsystem-Vorschau: Fahrkarten-Komponente",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    RailwayTicketCard(
                        header = {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.md),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                                    Text(
                                        text = "Muster-Layout",
                                        style = TrainSammlerTheme.typography.cardTitle,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "BR 408 · Platzhalter WP4",
                                        style = TrainSammlerTheme.typography.seriesCode,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = "Ticket-Stil",
                                    style = TrainSammlerTheme.typography.technicalCaption,
                                    color = colors.brandText,
                                )
                            }
                        },
                        footer = {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = spacing.md, vertical = spacing.sm),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Ohne gespeicherte Sichtung",
                                    style = TrainSammlerTheme.typography.technicalCaption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "WP6",
                                    style = TrainSammlerTheme.typography.technicalCaption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}
