package de.amon.trainsammler.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import kotlin.reflect.KClass
import kotlinx.serialization.Serializable

@Serializable
data object SpottingRoute

@Serializable
data object CatalogRoute

@Serializable
data object BingoRoute

@Serializable
data object LogbookRoute

@Serializable
data object StatisticsRoute

@Serializable
data object SettingsRoute

enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    SPOTTING(
        route = SpottingRoute,
        routeClass = SpottingRoute::class,
        labelRes = R.string.nav_spotting,
        icon = TrainSammlerIcons.Spotting,
    ),
    CATALOG(
        route = CatalogRoute,
        routeClass = CatalogRoute::class,
        labelRes = R.string.nav_catalog,
        icon = TrainSammlerIcons.TrainDex,
    ),
    BINGO(
        route = BingoRoute,
        routeClass = BingoRoute::class,
        labelRes = R.string.nav_bingo,
        icon = TrainSammlerIcons.Bingo,
    ),
    LOGBOOK(
        route = LogbookRoute,
        routeClass = LogbookRoute::class,
        labelRes = R.string.nav_logbook,
        icon = TrainSammlerIcons.Logbook,
    ),
    STATISTICS(
        route = StatisticsRoute,
        routeClass = StatisticsRoute::class,
        labelRes = R.string.nav_statistics,
        icon = TrainSammlerIcons.Statistics,
    ),
}
