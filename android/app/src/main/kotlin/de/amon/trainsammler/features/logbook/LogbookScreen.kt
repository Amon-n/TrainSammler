package de.amon.trainsammler.features.logbook

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.components.FoundationStatusCard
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
                title = { Text(text = stringResource(R.string.nav_logbook)) },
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
                    badge = "WP6c · In Vorbereitung",
                    title = "Logbuch folgt in WP6c",
                    description = "Chronologische Sichtungsliste, Filter, Detailbearbeitung und nachträgliche Zuordnung offener Sichtungen folgen in WP6c. Die optionale Kartenansicht (MapLibre + OpenFreeMap vorbehaltlich Datenschutzprüfung) ist für WP8 geplant.",
                )
            }
        }
    }
}
