package de.amon.trainsammler

import de.amon.trainsammler.data.shared.SharedResourceLoadException
import de.amon.trainsammler.data.shared.SharedResourceLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SharedResourceLoaderTest {
    private val generatedDir: File = generatedSharedAssetsDir()
    private val baseSource = FileSystemSharedAssetSource(generatedDir)
    private val loader = SharedResourceLoader(baseSource)

    @Test
    fun validateAllResources_succeedsWithCanonicalCounts() {
        val bundle = loader.validateAllResources()

        assertEquals(50, bundle.trainCatalog.trains.size)
        val byCategory = bundle.trainCatalog.trains.groupingBy { it.category }.eachCount()
        assertEquals(6, byCategory["special"])
        assertEquals(19, byCategory["high_speed"])
        assertEquals(18, byCategory["regional"])
        assertEquals(7, byCategory["s_bahn"])

        assertEquals(107, bundle.photoCatalog.photos.size)
        assertEquals(1, bundle.photoCatalog.photos.count { it.isLegacyAsset })
        assertTrue(bundle.photoCatalog.photos.single { it.isLegacyAsset }.assetName == "et_423")

        val nonDefaultFocals = bundle.photoCatalog.photos.count {
            it.focalPoint.x != 0.5 || it.focalPoint.y != 0.5
        }
        assertEquals(34, nonDefaultFocals)

        assertEquals("ICE_IC_ONLY", bundle.bingoCatalog.eligibleTrainScope)
        assertEquals(240, bundle.bingoCatalog.incidents.size)

        assertEquals(5, bundle.gamificationRules.progression.ranks.size)
        assertEquals(14, bundle.gamificationRules.achievements.size)
    }

    @Test
    fun activeTrains_neverIncludeLegacyIdOrLegacyPhotoAndResolveValidJpegs() {
        val bundle = loader.validateAllResources()
        val legacyAssetNames = bundle.photoCatalog.photos
            .filter { it.isLegacyAsset }
            .map { it.assetName }
            .toSet()

        val photosByName = bundle.photoCatalog.photos.associateBy { it.assetName }

        bundle.trainCatalog.trains.forEach { train ->
            assertFalse(train.catalogId == SharedResourceLoader.CANONICAL_LEGACY_ID)
            val refs = listOf(train.assetName) + train.galleryAssetNames
            refs.forEach { ref ->
                assertFalse("Legacy-Foto '$ref' in aktivem Zug '${train.catalogId}'", ref in legacyAssetNames)
                val photo = requireNotNull(photosByName[ref])
                val file = generatedDir.resolve("${SharedResourceLoader.TRAIN_IMAGES_DIR}/${photo.filename}")
                assertTrue("Bilddatei fehlt: ${file.absolutePath}", file.isFile)
                val header = file.inputStream().use { stream ->
                    ByteArray(3).also { stream.read(it) }
                }
                assertEquals(0xFF.toByte(), header[0])
                assertEquals(0xD8.toByte(), header[1])
                assertEquals(0xFF.toByte(), header[2])
            }
        }
    }

    @Test(expected = SharedResourceLoadException.MissingAsset::class)
    fun missingTrainsJson_throwsMissingAsset() {
        val broken = OverlaySharedAssetSource(
            delegate = baseSource,
            overrides = mapOf(SharedResourceLoader.TRAINS_PATH to null),
        )
        SharedResourceLoader(broken).loadTrainCatalog()
    }

    @Test(expected = SharedResourceLoadException.UnsupportedSchemaVersion::class)
    fun unsupportedSchemaVersion_isRejected() {
        val raw = baseSource.readText(SharedResourceLoader.TRAINS_PATH)
            .replaceFirst("\"schemaVersion\": 1", "\"schemaVersion\": 99")
        val broken = OverlaySharedAssetSource(
            delegate = baseSource,
            overrides = mapOf(SharedResourceLoader.TRAINS_PATH to raw),
        )
        SharedResourceLoader(broken).loadTrainCatalog()
    }

    @Test(expected = SharedResourceLoadException.InvalidCatalogData::class)
    fun legacyIdInActiveTrains_isRejected() {
        val raw = baseSource.readText(SharedResourceLoader.TRAINS_PATH)
            .replaceFirst("\"catalogID\": \"ice_regenbogen\"", "\"catalogID\": \"legacy_s_bahn_423_430\"")
        val broken = OverlaySharedAssetSource(
            delegate = baseSource,
            overrides = mapOf(SharedResourceLoader.TRAINS_PATH to raw),
        )
        SharedResourceLoader(broken).loadTrainCatalog()
    }

    @Test(expected = SharedResourceLoadException.InvalidCatalogData::class)
    fun activeTrainReferencingLegacyAsset_isRejected() {
        val raw = baseSource.readText(SharedResourceLoader.TRAINS_PATH)
            .replaceFirst("\"assetName\": \"ice_regenbogen\"", "\"assetName\": \"et_423\"")
        val broken = OverlaySharedAssetSource(
            delegate = baseSource,
            overrides = mapOf(SharedResourceLoader.TRAINS_PATH to raw),
        )
        val brokenLoader = SharedResourceLoader(broken)
        val photos = brokenLoader.loadPhotoCatalog()
        brokenLoader.loadTrainCatalog(photos)
    }

    @Test(expected = SharedResourceLoadException.InvalidCatalogData::class)
    fun focalPointOutOfBounds_isRejected() {
        val raw = baseSource.readText(SharedResourceLoader.PHOTOS_PATH)
            .replaceFirst("\"x\": 0.15", "\"x\": 1.5")
        val broken = OverlaySharedAssetSource(
            delegate = baseSource,
            overrides = mapOf(SharedResourceLoader.PHOTOS_PATH to raw),
        )
        SharedResourceLoader(broken).loadPhotoCatalog()
    }

    @Test(expected = SharedResourceLoadException.InvalidRuleData::class)
    fun pendingPointsNonZero_isRejected() {
        val raw = baseSource.readText(SharedResourceLoader.GAMIFICATION_PATH)
            .replaceFirst("\"pendingIdentificationPoints\": 0", "\"pendingIdentificationPoints\": 10")
        val broken = OverlaySharedAssetSource(
            delegate = baseSource,
            overrides = mapOf(SharedResourceLoader.GAMIFICATION_PATH to raw),
        )
        SharedResourceLoader(broken).loadGamificationRules()
    }
}
