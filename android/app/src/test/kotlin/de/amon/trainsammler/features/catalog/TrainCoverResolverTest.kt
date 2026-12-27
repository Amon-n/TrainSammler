package de.amon.trainsammler.features.catalog

import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.SpottingRecord
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TrainCoverResolverTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val validJpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)

    private fun sampleTrain(catalogId: String = "ice_3neo"): CatalogTrain {
        val primary = TrainPhoto(
            assetName = "ice_3neo",
            filename = "ice_3neo.jpg",
            assetPath = "file:///android_asset/shared/assets/trains/ice_3neo.jpg",
            focalPoint = FocalPoint(0.4f, 0.5f),
            label = "Titelbild",
            photographer = "Test Fotograf",
            license = "CC BY-SA 4.0",
        )
        return CatalogTrain(
            catalogId = catalogId,
            seriesCode = "BR 408",
            commercialName = "ICE 3neo",
            displayTitle = "ICE 3neo",
            designation = "BR 408",
            rarity = RarityTier.UNCOMMON,
            category = TrainCategory.HIGH_SPEED,
            propulsion = PropulsionType.ELECTRIC,
            isDieselMultipleUnit = false,
            maxSpeedKmH = 300,
            manufacturer = "Siemens",
            builtFromYear = 2022,
            overviewDescription = "Testbeschreibung",
            primaryPhoto = primary,
            galleryPhotos = listOf(primary),
        )
    }

    private fun samplePersistedState(
        catalogId: String = "ice_3neo",
        customCoverSpottingId: String? = null,
    ): PersistedTrainState = PersistedTrainState(
        catalogId = catalogId,
        seriesCode = "BR 408",
        commercialName = "ICE 3neo",
        rarity = RarityTier.UNCOMMON,
        category = TrainCategory.HIGH_SPEED,
        isLegacyEntry = false,
        customCoverSpottingId = customCoverSpottingId,
    )

    private fun sampleSpotting(
        id: String,
        trainCatalogId: String = "ice_3neo",
        photoFileName: String? = null,
    ): SpottingRecord = SpottingRecord(
        id = id,
        trainCatalogId = trainCatalogId,
        spottedAtEpochMs = 1_700_000_000_000L,
        tzNumber = "8012",
        latitude = null,
        longitude = null,
        stationOrLocationName = "Frankfurt Hbf",
        notes = null,
        photoFileName = photoFileName,
        isPendingIdentification = false,
    )

    @Test
    fun resolveCover_withValidUserCover_returnsUserPhotoSource() = runTest {
        val store = PhotoFileStore(tempFolder.root)
        val spotId = "11111111-1111-4111-8111-111111111111"
        val fileName = store.photoFileNameForSpotting(spotId)
        val writtenFile = store.writePhotoAtomic(fileName, validJpegBytes)
        val train = sampleTrain()

        val result = TrainCoverResolver.resolveCover(
            train = train,
            persistedState = samplePersistedState(customCoverSpottingId = spotId.uppercase()),
            spottingsForTrain = listOf(sampleSpotting(id = spotId, photoFileName = fileName)),
            photoFileStore = store,
        )

        assertTrue(result is TrainCoverSource.UserPhoto)
        val userPhoto = result as TrainCoverSource.UserPhoto
        assertEquals(writtenFile.canonicalPath, userPhoto.file.canonicalPath)
        assertEquals(spotId, userPhoto.spottingId)
        assertEquals(train.primaryPhoto, userPhoto.fallbackCatalogPhoto)
    }

    @Test
    fun resolveCover_withMissingFile_fallsBackToCatalogPhoto() {
        val store = PhotoFileStore(tempFolder.root)
        val spotId = "22222222-2222-4222-8222-222222222222"
        val fileName = store.photoFileNameForSpotting(spotId)
        val train = sampleTrain()

        val result = TrainCoverResolver.resolveCover(
            train = train,
            persistedState = samplePersistedState(customCoverSpottingId = spotId),
            spottingsForTrain = listOf(sampleSpotting(id = spotId, photoFileName = fileName)),
            photoFileStore = store,
        )

        assertEquals(TrainCoverSource.CatalogPhoto(train.primaryPhoto), result)
    }

    @Test
    fun resolveCover_withCorruptBytes_fallsBackToCatalogPhoto() {
        val store = PhotoFileStore(tempFolder.root)
        val spotId = "33333333-3333-4333-8333-333333333333"
        val fileName = store.photoFileNameForSpotting(spotId)
        store.photosDir.mkdirs()
        File(store.photosDir, fileName).writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
        val train = sampleTrain()

        val result = TrainCoverResolver.resolveCover(
            train = train,
            persistedState = samplePersistedState(customCoverSpottingId = spotId),
            spottingsForTrain = listOf(sampleSpotting(id = spotId, photoFileName = fileName)),
            photoFileStore = store,
        )

        assertEquals(TrainCoverSource.CatalogPhoto(train.primaryPhoto), result)
    }

    @Test
    fun resolveCover_withEmptyFileOrTooShortHeader_fallsBackToCatalogPhoto() {
        val store = PhotoFileStore(tempFolder.root)
        val spotId = "44444444-4444-4444-8444-444444444444"
        val fileName = store.photoFileNameForSpotting(spotId)
        store.photosDir.mkdirs()
        val file = File(store.photosDir, fileName)
        file.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
        val train = sampleTrain()

        assertEquals(
            TrainCoverSource.CatalogPhoto(train.primaryPhoto),
            TrainCoverResolver.resolveCover(
                train = train,
                persistedState = samplePersistedState(customCoverSpottingId = spotId),
                spottingsForTrain = listOf(sampleSpotting(id = spotId, photoFileName = fileName)),
                photoFileStore = store,
            ),
        )

        file.writeBytes(byteArrayOf())
        assertEquals(
            TrainCoverSource.CatalogPhoto(train.primaryPhoto),
            TrainCoverResolver.resolveCover(
                train = train,
                persistedState = samplePersistedState(customCoverSpottingId = spotId),
                spottingsForTrain = listOf(sampleSpotting(id = spotId, photoFileName = fileName)),
                photoFileStore = store,
            ),
        )
    }

    @Test
    fun resolveCover_withNoCustomCoverOrMismatchedTrain_fallsBackToCatalogPhoto() = runTest {
        val store = PhotoFileStore(tempFolder.root)
        val spotId = "55555555-5555-4555-8555-555555555555"
        val fileName = store.photoFileNameForSpotting(spotId)
        store.writePhotoAtomic(fileName, validJpegBytes)
        val train = sampleTrain()

        assertEquals(
            TrainCoverSource.CatalogPhoto(train.primaryPhoto),
            TrainCoverResolver.resolveCover(
                train = train,
                persistedState = null,
                spottingsForTrain = listOf(sampleSpotting(id = spotId, photoFileName = fileName)),
                photoFileStore = store,
            ),
        )

        assertEquals(
            TrainCoverSource.CatalogPhoto(train.primaryPhoto),
            TrainCoverResolver.resolveCover(
                train = train,
                persistedState = samplePersistedState(customCoverSpottingId = spotId),
                spottingsForTrain = listOf(
                    sampleSpotting(
                        id = spotId,
                        trainCatalogId = "ice_4",
                        photoFileName = fileName,
                    ),
                ),
                photoFileStore = store,
            ),
        )

        assertEquals(
            TrainCoverSource.CatalogPhoto(train.primaryPhoto),
            TrainCoverResolver.resolveCover(
                train = train,
                persistedState = samplePersistedState(customCoverSpottingId = spotId),
                spottingsForTrain = listOf(sampleSpotting(id = spotId, photoFileName = null)),
                photoFileStore = store,
            ),
        )
    }

    @Test
    fun resolveCover_withInvalidPathTraversalFileName_fallsBackToCatalogPhoto() {
        val store = PhotoFileStore(tempFolder.root)
        val spotId = "66666666-6666-4666-8666-666666666666"
        val train = sampleTrain()

        val result = TrainCoverResolver.resolveCover(
            train = train,
            persistedState = samplePersistedState(customCoverSpottingId = spotId),
            spottingsForTrain = listOf(sampleSpotting(id = spotId, photoFileName = "../secret.jpg")),
            photoFileStore = store,
        )

        assertEquals(TrainCoverSource.CatalogPhoto(train.primaryPhoto), result)
    }
}
