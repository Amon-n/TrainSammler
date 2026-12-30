package de.amon.trainsammler.features.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.amon.trainsammler.BuildConfig
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.components.FoundationStatusCard
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.SharedResourceSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    summary: SharedResourceSummary?,
    onNavigateBack: () -> Unit,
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
                title = { Text(text = stringResource(R.string.nav_settings)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = TrainSammlerIcons.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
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
                SettingsInfoCard(
                    title = "App-Version",
                    rows = listOf(
                        "Produktversion" to BuildConfig.VERSION_NAME,
                        "Buildnummer (versionCode)" to BuildConfig.VERSION_CODE.toString(),
                        "Application-ID" to BuildConfig.APPLICATION_ID,
                        "Katalogversion" to (summary?.catalogVersion ?: "—"),
                    ),
                )
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(radii.card),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        ) {
                            Icon(
                                imageVector = TrainSammlerIcons.Lock,
                                contentDescription = null,
                                tint = colors.success,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Datenschutz & Offline-Betrieb",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = "Kein Benutzerkonto, kein Backend, kein Tracking, keine Werbung und aktuell keine Laufzeitberechtigungen im Manifest. Cloud Auto Backup ist deaktiviert; lokale direkte Geräteübertragung ist ab Android 12 erlaubt.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                FoundationStatusCard(
                    badge = "WP6c / WP7 · Ausblick",
                    title = "Einstellungen (WP6c) & Backup v2 (WP7)",
                    description = "Erweiterte App-Einstellungen, Bildnachweise und Datenschutzdialoge folgen in WP6c; manuelle lokale Sicherungen im Format v2 (inkl. v1-Import) über das Storage Access Framework folgen in WP7.",
                    metrics = listOf(
                        "Baureihen (shared/)" to (summary?.activeTrainCount?.toString() ?: "—"),
                        "Fotos (shared/)" to (summary?.photoCount?.toString() ?: "—"),
                        "Bingo-Ereignisse" to (summary?.bingoIncidentCount?.toString() ?: "—"),
                        "Achievements" to (summary?.achievementCount?.toString() ?: "—"),
                    ),
                )
            }
        }
    }
}

@Composable
private fun SettingsInfoCard(
    title: String,
    rows: List<Pair<String, String>>,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(radii.card),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = value,
                        style = TrainSammlerTheme.typography.technicalCaption,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
