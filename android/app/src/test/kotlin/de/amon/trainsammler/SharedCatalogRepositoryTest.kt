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
    fun loadsAllTrainsWithCuratedFocalPointsAndAssetUris() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val loader = SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir()))
        val repository = SharedCatalogRepository(loader = loader, ioDispatcher = dispatcher)

        val snapshot = repository.loadCatalogSnapshot()

        assertEquals(50, snapshot.trains.size)
        assertEquals("2.1", snapshot.summary.catalogVersion)
        assertEquals(107, snapshot.summary.photoCount)
        assertEquals(240, snapshot.summary.bingoIncidentCount)

        val regenbogen = snapshot.trains.single { it.catalogId == "ice_regenbogen" }
        assertEquals(0.15f, regenbogen.primaryPhoto.focalPoint.x, 0.001f)
        assertEquals(0.50f, regenbogen.primaryPhoto.focalPoint.y, 0.001f)
        assertTrue(regenbogen.primaryPhoto.assetPath.startsWith("file:///android_asset/shared/assets/trains/"))

        val europa = snapshot.trains.single { it.catalogId == "ice_europa" }
        assertEquals(0.08f, europa.primaryPhoto.focalPoint.x, 0.001f)
    }
}
