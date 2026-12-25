package de.amon.trainsammler.features.spotting

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.designsystem.components.FoundationStatusCard
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.SharedResourceSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpottingScreen(
    summary: SharedResourceSummary?,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.canvas,
        topBar = {
            TopAppBar(
                title = { Text(text = "Spotten") },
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
            contentPadding = PaddingValues(
                start = spacing.md,
                end = spacing.md,
                top = spacing.xs,
                bottom = spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(radii.hero))
                        .background(colors.brandHeroBrush)
                        .padding(spacing.lg),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        ) {
                            Icon(
                                imageVector = TrainSammlerIcons.TrainDex,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = "TRAINSAMMLER",
                                style = TrainSammlerTheme.typography.technicalCaption,
                                color = Color.White.copy(alpha = 0.88f),
                            )
                        }
                        Text(
                            text = "Bereit für deine nächste Sichtung",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                        )
                        Text(
                            text = "Offline-fähiges Android-Grundgerüst auf Basis von shared/ v${summary?.catalogVersion ?: "—"}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.90f),
                        )
                    }
                }
            }

            item {
                FoundationStatusCard(
                    badge = "WP4 · Grundgerüst",
                    title = "Schnell-Sichtung folgt in WP5/WP6",
                    description = "Kamera, Mediathek (Photo Picker), optionaler Standortstempel, manuelle Bahnhofsangabe sowie unbestimmte Sichtungen (0 XP) werden nach der Room-Datenbank (WP5) in WP6 umgesetzt.",
                    metrics = listOf(
                        "Aktive Baureihen (shared/)" to (summary?.activeTrainCount?.toString() ?: "—"),
                        "Katalogfotos (offline)" to (summary?.photoCount?.toString() ?: "—"),
                        "DB-Bingo-Ereignisse" to (summary?.bingoIncidentCount?.toString() ?: "—"),
                        "Achievements" to (summary?.achievementCount?.toString() ?: "—"),
                    ),
                )
            }
        }
    }
}
