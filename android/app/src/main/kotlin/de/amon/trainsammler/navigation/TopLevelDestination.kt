package de.amon.trainsammler.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import kotlin.reflect.KClass
import kotlinx.serialization.Serializable

enum class SpottingLaunchAction {
    FORM,
    CAMERA,
    TRAIN_PICKER,
    GALLERY,
    UNIDENTIFIED;

    companion object {
        fun fromRouteValue(value: String?): SpottingLaunchAction =
            entries.firstOrNull { it.name == value } ?: FORM
    }
}

@Serializable
data object CatalogRoute

@Serializable
data object LogbookRoute

@Serializable
data class SpottingRoute(
    val preselectedCatalogId: String? = null,
    val launchAction: String = SpottingLaunchAction.FORM.name,
)

@Serializable
data class SpottingDetailRoute(
    val spottingId: String,
)

@Serializable
data object BingoRoute

@Serializable
data object StatisticsRoute

@Serializable
data object SettingsRoute

@Serializable
data class TrainDetailRoute(val catalogId: String)

/**
 * Die vier Hauptreiter der unteren Navigationsleiste (bzw. NavigationRail ab 600 dp).
 * Die zentrale Signalrot-`+`-Aktion öffnet das Schnellsichtungs-Sheet bzw. [SpottingRoute]
 * und ist bewusst kein Reiter.
 * Reihenfolge entspricht der freigegebenen Mockup-Struktur:
 * Train-Dex · Logbuch · (+) · DB-Bingo · Statistik.
 */
enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    CATALOG(
        route = CatalogRoute,
        routeClass = CatalogRoute::class,
        labelRes = R.string.nav_catalog,
        icon = TrainSammlerIcons.TrainDex,
    ),
    LOGBOOK(
        route = LogbookRoute,
        routeClass = LogbookRoute::class,
        labelRes = R.string.nav_logbook,
        icon = TrainSammlerIcons.Logbook,
    ),
    BINGO(
        route = BingoRoute,
        routeClass = BingoRoute::class,
        labelRes = R.string.nav_bingo,
        icon = TrainSammlerIcons.Bingo,
    ),
    STATISTICS(
        route = StatisticsRoute,
        routeClass = StatisticsRoute::class,
        labelRes = R.string.nav_statistics,
        icon = TrainSammlerIcons.Statistics,
    ),
}
