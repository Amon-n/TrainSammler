package de.amon.trainsammler.features.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.SharedResourceSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    summary: SharedResourceSummary?,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.canvas,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.nav_statistics)) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = TrainSammlerIcons.Settings,
                            contentDescription = stringResource(R.string.cd_open_settings),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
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
                    title = "Statistiken, Ränge & Achievements folgen in WP6c",
                    description = "XP-Berechnung (`SpottingXpCalculator`) und Statistik-Domäne (`StatsCalculator`) sind seit WP5 vorhanden. Die Übersicht für XP, Ränge, Kategorie-Fortschritt und Achievements folgt in WP6c.",
                    metrics = listOf(
                        "Ränge (shared/)" to (summary?.rankCount?.toString() ?: "—"),
                        "Achievements (shared/)" to (summary?.achievementCount?.toString() ?: "—"),
                    ),
                )
            }
        }
    }
}
