package de.amon.trainsammler

import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.SharedResourceLoader
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedCatalogRepositoryTest {
    @Test
    fun loadsAllTrainsWithNaturalSortingCuratedFocalPointsAndAssetUris() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val loader = SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir()))
        val expectedBundle = loader.validateAllResources()
        val repository = SharedCatalogRepository(loader = loader, ioDispatcher = dispatcher)

        val snapshot = repository.loadCatalogSnapshot()

        assertEquals(expectedBundle.trainCatalog.trains.size, snapshot.trains.size)
        assertEquals(expectedBundle.trainCatalog.catalogVersion, snapshot.summary.catalogVersion)
        assertEquals(expectedBundle.photoCatalog.photos.size, snapshot.summary.photoCount)
        assertEquals(expectedBundle.bingoCatalog.incidents.size, snapshot.summary.bingoIncidentCount)

        // Natürliche Sortierung (wie iOS localizedStandardCompare): BR 146 vor BR 1428
        val idx146 = snapshot.trains.indexOfFirst { it.seriesCode == "BR 146 + Dosto" }
        val idx1428 = snapshot.trains.indexOfFirst { it.seriesCode == "BR 1428 / 1429" }
        assertTrue("BR 146 + Dosto erwartet", idx146 >= 0)
        assertTrue("BR 1428 / 1429 erwartet", idx1428 >= 0)
        assertTrue("Natürliche Sortierung verletzt: BR 146 ($idx146) muss vor BR 1428 ($idx1428) liegen", idx146 < idx1428)

        val regenbogen = snapshot.trains.single { it.catalogId == "ice_regenbogen" }
        assertEquals(0.15f, regenbogen.primaryPhoto.focalPoint.x, 0.001f)
        assertEquals(0.50f, regenbogen.primaryPhoto.focalPoint.y, 0.001f)
        assertTrue(regenbogen.primaryPhoto.assetPath.startsWith("file:///android_asset/shared/assets/trains/"))

        val europa = snapshot.trains.single { it.catalogId == "ice_europa" }
        assertEquals(0.08f, europa.primaryPhoto.focalPoint.x, 0.001f)
    }
}
