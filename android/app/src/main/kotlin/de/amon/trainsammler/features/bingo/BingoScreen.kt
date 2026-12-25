package de.amon.trainsammler.features.bingo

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
import de.amon.trainsammler.designsystem.components.FoundationStatusCard
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.SharedResourceSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BingoScreen(
    summary: SharedResourceSummary?,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.canvas,
        topBar = {
            TopAppBar(
                title = { Text(text = "DB-Bingo") },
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
                    title = "DB-Bingo für ICE- & IC-Fahrten folgt in WP7",
                    description = "Die gemeinsamen Bingo-Ereignisse aus shared/bingo/incidents.json sind bereits gebündelt und validiert. Brettgenerator (3×3, 4×4, 5×5), Alltagsnah/Chaos-Mix, Feldtausch, Archiv und Share-Cards folgen in WP7.",
                    metrics = listOf(
                        "Ereignisse geladen" to (summary?.bingoIncidentCount?.toString() ?: "—"),
                        "Geltungsbereich" to "ICE / IC",
                    ),
                )
            }
        }
    }
}
