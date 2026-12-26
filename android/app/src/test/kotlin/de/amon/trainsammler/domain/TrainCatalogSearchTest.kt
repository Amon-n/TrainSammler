package de.amon.trainsammler.domain

import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.search.TrainCatalogSearch
import de.amon.trainsammler.domain.search.TrainSortOption
import de.amon.trainsammler.domain.stats.CollectionProgressCalculator
import de.amon.trainsammler.generatedSharedAssetsDir
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainCatalogSearchTest {
    private val loader by lazy { SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir())) }

    @Test
    fun trainEnums_matchIosProperties() {
        assertFalse(TrainCategory.HIGH_SPEED.isLocalTransit)
        assertTrue(TrainCategory.REGIONAL.isLocalTransit)
        assertTrue(TrainCategory.S_BAHN.isLocalTransit)
        assertFalse(TrainCategory.SPECIAL.isLocalTransit)

        assertEquals("Elektrisch (Oberleitung)", PropulsionType.ELECTRIC.fullLabel)
        assertEquals("Elektrisch (Stromschiene)", PropulsionType.THIRD_RAIL.fullLabel)
        assertEquals("Diesel", PropulsionType.DIESEL.fullLabel)
        assertEquals("Batterie-Hybrid", PropulsionType.BATTERY.fullLabel)
        assertEquals("Wasserstoff", PropulsionType.HYDROGEN.fullLabel)
        assertEquals("Zweikraft", PropulsionType.DUAL_MODE.fullLabel)

        assertTrue(PropulsionType.BATTERY.isAlternativeCleanPropulsion)
        assertTrue(PropulsionType.HYDROGEN.isAlternativeCleanPropulsion)
        assertFalse(PropulsionType.ELECTRIC.isAlternativeCleanPropulsion)
        assertFalse(PropulsionType.DIESEL.isAlternativeCleanPropulsion)
        assertFalse(PropulsionType.DUAL_MODE.isAlternativeCleanPropulsion)
    }

    @Test
    fun tokenizedDiacriticInsensitiveSearch_matchesRealCatalog() = runTest {
        val snapshot = SharedCatalogRepository(loader, StandardTestDispatcher(testScheduler)).loadCatalogSnapshot()
        val byId = snapshot.trains.associateBy { it.catalogId }

        assertTrue(TrainCatalogSearch.matches(byId.getValue("coradia_ilint"), "Wasserstoff"))
        assertTrue(TrainCatalogSearch.matches(byId.getValue("coradia_ilint"), "BR 554"))
        assertFalse(TrainCatalogSearch.matches(byId.getValue("coradia_ilint"), "654"))
        assertTrue(TrainCatalogSearch.matches(byId.getValue("flirt_akku"), "Stadler Akku"))
        assertFalse(TrainCatalogSearch.matches(byId.getValue("mireo_plus_b"), "Stadler Akku"))
        assertTrue(TrainCatalogSearch.matches(byId.getValue("s_bahn_br423"), "Munchen S-Bahn"))
        assertTrue(TrainCatalogSearch.matches(byId.getValue("oebb_nightjet"), "Osterreich Nachtzug"))
        assertTrue(TrainCatalogSearch.matches(byId.getValue("s_bahn_br481"), "Berlin Stromschiene"))
        assertFalse(TrainCatalogSearch.matches(byId.getValue("s_bahn_br423"), "Berlin Stromschiene"))
        assertTrue(TrainCatalogSearch.matches(byId.getValue("desiro_ml_460"), "Trans Regio"))
        assertTrue(TrainCatalogSearch.matches(byId.getValue("ic2_twindexx"), "weiss"))
        assertTrue(TrainCatalogSearch.matches(byId.getValue("ic2_twindexx"), "WEISS"))
        assertTrue(TrainCatalogSearch.matches(byId.getValue("ic2_twindexx"), "weiß"))
        assertEquals("grossraumwagen weiss", TrainCatalogSearch.fold("Großraumwagen WEIẞ"))
        assertTrue(TrainCatalogSearch.matches(byId.getValue("ice_3neo"), "   "))
    }

    @Test
    fun filterAndSort_supportsAllOptionsWithoutAffectingCollectionProgress() = runTest {
        val snapshot = SharedCatalogRepository(loader, StandardTestDispatcher(testScheduler)).loadCatalogSnapshot()
        val spotted = setOf("ice_4", "ice_3neo")

        val progressBefore = CollectionProgressCalculator.calculate(snapshot.trains, spotted)
        val filtered = TrainCatalogSearch.filterAndSort(
            activeTrains = snapshot.trains,
            spottedCatalogIds = spotted,
            searchQuery = "Wasserstoff",
            sortOption = TrainSortOption.SERIES,
        )
        val progressAfter = CollectionProgressCalculator.calculate(snapshot.trains, spotted)

        assertTrue(filtered.isNotEmpty())
        assertEquals(progressBefore, progressAfter)

        val bySeries = TrainCatalogSearch.filterAndSort(snapshot.trains, sortOption = TrainSortOption.SERIES)
        assertTrue(
            bySeries.indexOfFirst { it.seriesCode == "BR 146 + Dosto" } <
                bySeries.indexOfFirst { it.seriesCode == "BR 1428 / 1429" },
        )

        val byRarity = TrainCatalogSearch.filterAndSort(snapshot.trains, sortOption = TrainSortOption.RARITY)
        assertTrue(byRarity.first().rarity.ordinal >= byRarity.last().rarity.ordinal)

        val unspottedFirst = TrainCatalogSearch.filterAndSort(
            activeTrains = snapshot.trains,
            spottedCatalogIds = spotted,
            sortOption = TrainSortOption.UNSPOTTED_FIRST,
        )
        assertFalse(unspottedFirst.first().catalogId in spotted)
        assertTrue(unspottedFirst.last().catalogId in spotted)

        val onlyUnspotted = TrainCatalogSearch.filterAndSort(
            activeTrains = snapshot.trains,
            spottedCatalogIds = spotted,
            onlyUnspotted = true,
        )
        assertEquals(snapshot.trains.size - 2, onlyUnspotted.size)
        assertTrue(onlyUnspotted.none { it.catalogId in spotted })

        val byName = TrainCatalogSearch.filterAndSort(snapshot.trains, sortOption = TrainSortOption.NAME)
        assertEquals(snapshot.trains.size, byName.size)
    }
}
