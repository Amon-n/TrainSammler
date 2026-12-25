package de.amon.trainsammler

import de.amon.trainsammler.navigation.TopLevelDestination
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TopLevelDestinationTest {
    @Test
    fun allDestinationsMapToDistinctSerializableRouteClasses() {
        val entries = TopLevelDestination.entries
        assertEquals(5, entries.size)

        val routeClasses = entries.map { it.routeClass }.toSet()
        assertEquals(5, routeClasses.size)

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
}
