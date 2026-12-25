package de.amon.trainsammler.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import de.amon.trainsammler.app.AppContainer
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.features.bingo.BingoScreen
import de.amon.trainsammler.features.catalog.CatalogScreen
import de.amon.trainsammler.features.catalog.CatalogViewModel
import de.amon.trainsammler.features.logbook.LogbookScreen
import de.amon.trainsammler.features.settings.SettingsScreen
import de.amon.trainsammler.features.spotting.SpottingScreen
import de.amon.trainsammler.features.statistics.StatisticsScreen

@Composable
fun TrainSammlerNavHost(
    navController: NavHostController,
    appContainer: AppContainer,
    summary: SharedResourceSummary?,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = SpottingRoute,
        modifier = modifier,
    ) {
        composable<SpottingRoute> {
            SpottingScreen(summary = summary)
        }
        composable<CatalogRoute> {
            val viewModel: CatalogViewModel = viewModel(
                factory = CatalogViewModel.factory(appContainer.catalogRepository),
            )
            CatalogScreen(viewModel = viewModel)
        }
        composable<BingoRoute> {
            BingoScreen(summary = summary)
        }
        composable<LogbookRoute> {
            LogbookScreen()
        }
        composable<StatisticsRoute> {
            StatisticsScreen(
                summary = summary,
                onOpenSettings = { navController.navigate(SettingsRoute) },
            )
        }
        composable<SettingsRoute> {
            SettingsScreen(
                summary = summary,
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
