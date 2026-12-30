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
import de.amon.trainsammler.features.logbook.LogbookViewModel
import de.amon.trainsammler.features.logbook.SpottingDetailScreen
import de.amon.trainsammler.features.logbook.SpottingDetailViewModel
import de.amon.trainsammler.features.settings.SettingsScreen
import de.amon.trainsammler.features.spotting.SpottingScreen
import de.amon.trainsammler.features.spotting.SpottingViewModel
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
                onSpotTrain = { catalogId ->
                    if (backStackEntry.isLifecycleResumed()) {
                        navController.navigate(
                            SpottingRoute(
                                preselectedCatalogId = catalogId,
                                launchAction = SpottingLaunchAction.FORM.name,
                            ),
                        ) {
                            launchSingleTop = true
                        }
                    }
                },
            )
        }
        composable<LogbookRoute> { backStackEntry ->
            val viewModel: LogbookViewModel = viewModel(
                factory = LogbookViewModel.factory(
                    catalogRepository = appContainer.catalogRepository,
                    spottingRepository = appContainer.spottingRepository,
                    photoFileStore = appContainer.photoFileStore,
                    gamificationRulesProvider = { appContainer.getValidatedBundle().gamificationRules },
                ),
            )
            LogbookScreen(
                viewModel = viewModel,
                onSpottingClick = { spottingId ->
                    if (backStackEntry.isLifecycleResumed()) {
                        navController.navigate(SpottingDetailRoute(spottingId))
                    }
                },
            )
        }
        composable<SpottingRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<SpottingRoute>()
            val launchAction = SpottingLaunchAction.fromRouteValue(route.launchAction)
            val viewModel: SpottingViewModel = viewModel(
                key = "spotting_${route.preselectedCatalogId.orEmpty()}_${launchAction.name}",
                factory = SpottingViewModel.factory(
                    preselectedCatalogId = route.preselectedCatalogId,
                    launchAction = launchAction,
                    catalogRepository = appContainer.catalogRepository,
                    spottingRepository = appContainer.spottingRepository,
                    imageProcessor = appContainer.imageProcessor,
                    locationProvider = appContainer.locationProvider,
                    gamificationRulesProvider = { appContainer.getValidatedBundle().gamificationRules },
                ),
            )
            SpottingScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStackIfResumed(backStackEntry) },
            )
        }
        composable<SpottingDetailRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<SpottingDetailRoute>()
            val viewModel: SpottingDetailViewModel = viewModel(
                key = "spotting_detail_${route.spottingId}",
                factory = SpottingDetailViewModel.factory(
                    spottingId = route.spottingId,
                    catalogRepository = appContainer.catalogRepository,
                    spottingRepository = appContainer.spottingRepository,
                    photoFileStore = appContainer.photoFileStore,
                    imageProcessor = appContainer.imageProcessor,
                    gamificationRulesProvider = { appContainer.getValidatedBundle().gamificationRules },
                ),
            )
            SpottingDetailScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStackIfResumed(backStackEntry) },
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
