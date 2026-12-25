package de.amon.trainsammler

import de.amon.trainsammler.data.shared.SharedResourceLoadException
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.domain.model.TrainCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SharedResourceLoaderTest {
    private val generatedDir: File = generatedSharedAssetsDir()
    private val sharedRoot: File = sharedRepoDir()
    private val baseSource = FileSystemSharedAssetSource(generatedDir)
    private val loader = SharedResourceLoader(baseSource)
    private val repoLoader = SharedResourceLoader(FileSystemSharedAssetSource(sharedRoot))

    @Test
    fun validateAllResources_matchesSharedSourceAndStructuralInvariants() {
        val bundle = loader.validateAllResources()
        val expectedBundle = repoLoader.validateAllResources()

        assertEquals(expectedBundle.trainCatalog.trains.size, bundle.trainCatalog.trains.size)
        assertTrue(bundle.trainCatalog.trains.size >= 50)
        val byCategory = bundle.trainCatalog.trains.groupingBy { it.category }.eachCount()
        TrainCategory.entries.forEach { category ->
            val count = byCategory[category.jsonValue] ?: 0
            assertTrue("Kategorie '${category.jsonValue}' darf nicht leer sein", count > 0)
        }

        assertEquals(expectedBundle.photoCatalog.photos.size, bundle.photoCatalog.photos.size)
        assertTrue(bundle.photoCatalog.photos.size >= bundle.trainCatalog.trains.size)
        val legacyPhotos = bundle.photoCatalog.photos.filter { it.isLegacyAsset }
        assertEquals(1, legacyPhotos.size)
        assertEquals("et_423", legacyPhotos.single().assetName)

        val nonDefaultFocals = bundle.photoCatalog.photos.count {
            it.focalPoint.x != 0.5 || it.focalPoint.y != 0.5
        }
        assertTrue("Es werden kuratierte focalPoint-Overrides erwartet", nonDefaultFocals > 0)

        assertEquals("ICE_IC_ONLY", bundle.bingoCatalog.eligibleTrainScope)
        assertEquals(expectedBundle.bingoCatalog.incidents.size, bundle.bingoCatalog.incidents.size)
        assertTrue(bundle.bingoCatalog.incidents.isNotEmpty())

        assertTrue(bundle.gamificationRules.progression.ranks.size >= 5)
        assertTrue(bundle.gamificationRules.achievements.size >= 14)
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
    fun invalidLegacySeriesCodeTarget_isRejected() {
        val raw = baseSource.readText(SharedResourceLoader.TRAINS_PATH)
            .replaceFirst(
                "\"legacySeriesCodeToCatalogID\": {",
                "\"legacySeriesCodeToCatalogID\": {\n    \"INVALID_SERIES\": \"does_not_exist\",",
            )
        val broken = OverlaySharedAssetSource(
            delegate = baseSource,
            overrides = mapOf(SharedResourceLoader.TRAINS_PATH to raw),
        )
        SharedResourceLoader(broken).loadTrainCatalog()
    }

    @Test(expected = SharedResourceLoadException.InvalidCatalogData::class)
    fun defaultFocalPointOutOfBounds_isRejected() {
        val raw = baseSource.readText(SharedResourceLoader.PHOTOS_PATH)
            .replaceFirst(
                "\"defaultFocalPoint\": {\n    \"x\": 0.5,",
                "\"defaultFocalPoint\": {\n    \"x\": 1.2,",
            )
        val broken = OverlaySharedAssetSource(
            delegate = baseSource,
            overrides = mapOf(SharedResourceLoader.PHOTOS_PATH to raw),
        )
        SharedResourceLoader(broken).loadPhotoCatalog()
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

    @Test(expected = SharedResourceLoadException.InvalidRuleData::class)
    fun invalidBingoQuotaSum_isRejected() {
        val original = baseSource.readText(SharedResourceLoader.GAMIFICATION_PATH)
        val raw = original.replaceFirst(
            Regex("\"3\":\\s*\\{\\s*\"realistic\":\\s*\\[\\s*\\d+,"),
            "\"3\": {\n        \"realistic\": [\n          9,",
        )
        check(raw != original) { "Test-Mutation hat bingo.quotas['3'].realistic nicht verändert." }
        val broken = OverlaySharedAssetSource(
            delegate = baseSource,
            overrides = mapOf(SharedResourceLoader.GAMIFICATION_PATH to raw),
        )
        SharedResourceLoader(broken).loadGamificationRules()
    }

    @Test(expected = SharedResourceLoadException.InvalidDesignTokenData::class)
    fun missingSuccessFillToken_isRejected() {
        val raw = baseSource.readText(SharedResourceLoader.TOKENS_PATH)
            .replaceFirst("\"successFill\"", "\"removedSuccessFill\"")
        val broken = OverlaySharedAssetSource(
            delegate = baseSource,
            overrides = mapOf(SharedResourceLoader.TOKENS_PATH to raw),
        )
        SharedResourceLoader(broken).loadDesignTokens()
    }
}
