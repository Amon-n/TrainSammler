package de.amon.trainsammler.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import de.amon.trainsammler.app.AppContainer
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.features.bingo.BingoScreen
import de.amon.trainsammler.features.catalog.CatalogScreen
import de.amon.trainsammler.features.catalog.CatalogViewModel
import de.amon.trainsammler.features.detail.TrainDetailScreen
import de.amon.trainsammler.features.detail.TrainDetailViewModel
import de.amon.trainsammler.features.logbook.LogbookScreen
import de.amon.trainsammler.features.settings.SettingsScreen
import de.amon.trainsammler.features.spotting.SpottingScreen
import de.amon.trainsammler.features.statistics.StatisticsScreen

private fun NavBackStackEntry.isLifecycleResumed(): Boolean =
    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

private fun NavHostController.popBackStackIfResumed(entry: NavBackStackEntry) {
    if (entry.isLifecycleResumed() && previousBackStackEntry != null) {
        popBackStack()
    }
}

@Composable
fun TrainSammlerNavHost(
    navController: NavHostController,
    appContainer: AppContainer,
    summary: SharedResourceSummary?,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = CatalogRoute,
        modifier = modifier,
    ) {
        composable<CatalogRoute> { backStackEntry ->
            val viewModel: CatalogViewModel = viewModel(
                factory = CatalogViewModel.factory(
                    catalogRepository = appContainer.catalogRepository,
                    spottingRepository = appContainer.spottingRepository,
                    trainDexPreferencesStore = appContainer.trainDexPreferencesStore,
                    photoFileStore = appContainer.photoFileStore,
                ),
            )
            CatalogScreen(
                viewModel = viewModel,
                onTrainClick = { catalogId ->
                    if (backStackEntry.isLifecycleResumed()) {
                        navController.navigate(TrainDetailRoute(catalogId))
                    }
                },
            )
        }
        composable<TrainDetailRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<TrainDetailRoute>()
            val viewModel: TrainDetailViewModel = viewModel(
                key = "train_detail_${route.catalogId}",
                factory = TrainDetailViewModel.factory(
                    catalogId = route.catalogId,
                    catalogRepository = appContainer.catalogRepository,
                    spottingRepository = appContainer.spottingRepository,
                    photoFileStore = appContainer.photoFileStore,
                    gamificationRulesProvider = { appContainer.getValidatedBundle().gamificationRules },
                ),
            )
            TrainDetailScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStackIfResumed(backStackEntry) },
                onSpotTrain = {
                    if (backStackEntry.isLifecycleResumed()) {
                        navController.navigate(SpottingRoute) {
                            launchSingleTop = true
                        }
                    }
                },
            )
        }
        composable<LogbookRoute> {
            LogbookScreen()
        }
        composable<SpottingRoute> { backStackEntry ->
            val canNavigateBack = navController.previousBackStackEntry != null
            SpottingScreen(
                summary = summary,
                onNavigateBack = if (canNavigateBack) {
                    { navController.popBackStackIfResumed(backStackEntry) }
                } else {
                    null
                },
            )
        }
        composable<BingoRoute> {
            BingoScreen(summary = summary)
        }
        composable<StatisticsRoute> { backStackEntry ->
            StatisticsScreen(
                summary = summary,
                onOpenSettings = {
                    if (backStackEntry.isLifecycleResumed()) {
                        navController.navigate(SettingsRoute) {
                            launchSingleTop = true
                        }
                    }
                },
            )
        }
        composable<SettingsRoute> { backStackEntry ->
            SettingsScreen(
                summary = summary,
                onNavigateBack = { navController.popBackStackIfResumed(backStackEntry) },
            )
        }
    }
}
