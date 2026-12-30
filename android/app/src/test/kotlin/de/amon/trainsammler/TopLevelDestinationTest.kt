package de.amon.trainsammler

import de.amon.trainsammler.navigation.CatalogRoute
import de.amon.trainsammler.navigation.SettingsRoute
import de.amon.trainsammler.navigation.SpottingDetailRoute
import de.amon.trainsammler.navigation.SpottingLaunchAction
import de.amon.trainsammler.navigation.SpottingRoute
import de.amon.trainsammler.navigation.TopLevelDestination
import de.amon.trainsammler.navigation.TrainDetailRoute
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopLevelDestinationTest {
    @Test
    fun fourMainDestinationsMapToDistinctSerializableRouteClasses() {
        val entries = TopLevelDestination.entries
        assertEquals(4, entries.size)
        assertEquals(
            listOf(
                TopLevelDestination.CATALOG,
                TopLevelDestination.LOGBOOK,
                TopLevelDestination.BINGO,
                TopLevelDestination.STATISTICS,
            ),
            entries,
        )

        val routeClasses = entries.map { it.routeClass }.toSet()
        assertEquals(4, routeClasses.size)

        entries.forEach { destination ->
            assertEquals(
                "routeClass muss zu route::class passen für ${destination.name}",
                destination.route::class,
                destination.routeClass,
            )
            assertTrue(
                "Route ${destination.routeClass} muss @Serializable sein",
                destination.routeClass.java.isAnnotationPresent(Serializable::class.java),
            )
        }
    }

    @Test
    fun catalogRouteIsStartDestinationAndSpottingRoutesAreSerializableOutsideTabs() {
        assertEquals(CatalogRoute, TopLevelDestination.entries.first().route)
        assertFalse(TopLevelDestination.entries.any { it.routeClass == SpottingRoute::class })
        assertFalse(TopLevelDestination.entries.any { it.routeClass == SpottingDetailRoute::class })
        assertTrue(SpottingRoute::class.java.isAnnotationPresent(Serializable::class.java))
        assertTrue(SpottingDetailRoute::class.java.isAnnotationPresent(Serializable::class.java))

        val defaultSpottingRoute = SpottingRoute()
        assertNull(defaultSpottingRoute.preselectedCatalogId)
        assertEquals(SpottingLaunchAction.FORM.name, defaultSpottingRoute.launchAction)

        val preselectedRoute = SpottingRoute(
            preselectedCatalogId = "ice_3neo",
            launchAction = SpottingLaunchAction.CAMERA.name,
        )
        assertEquals("ice_3neo", preselectedRoute.preselectedCatalogId)
        assertEquals(SpottingLaunchAction.CAMERA, SpottingLaunchAction.fromRouteValue(preselectedRoute.launchAction))
        assertEquals(SpottingLaunchAction.FORM, SpottingLaunchAction.fromRouteValue("UNKNOWN_VALUE"))

        val spottingDetailRoute = SpottingDetailRoute(spottingId = "11111111-1111-4111-8111-111111111111")
        assertEquals("11111111-1111-4111-8111-111111111111", spottingDetailRoute.spottingId)
    }

    @Test
    fun detailAndSettingsRoutesAreSerializableAndNotTopLevelTabs() {
        assertTrue(TrainDetailRoute::class.java.isAnnotationPresent(Serializable::class.java))
        assertTrue(SettingsRoute::class.java.isAnnotationPresent(Serializable::class.java))
        assertFalse(TopLevelDestination.entries.any { it.routeClass == TrainDetailRoute::class })
        assertFalse(TopLevelDestination.entries.any { it.routeClass == SettingsRoute::class })

        val detailRoute = TrainDetailRoute(catalogId = "ice_3neo")
        assertEquals("ice_3neo", detailRoute.catalogId)
    }
}
