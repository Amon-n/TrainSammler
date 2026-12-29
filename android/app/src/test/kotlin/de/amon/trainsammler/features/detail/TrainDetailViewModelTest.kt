package de.amon.trainsammler.features.detail

import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.storage.OrphanCleanupResult
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.CreateUnidentifiedSpottingRequest
import de.amon.trainsammler.domain.spotting.IdentificationResult
import de.amon.trainsammler.domain.spotting.IdentifySpottingRequest
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.SavedSpottingResult
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.domain.spotting.UpdateSpottingRequest
import de.amon.trainsammler.generatedSharedAssetsDir
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class TrainDetailViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private val validJpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)

    private class FakeDetailSpottingRepository : SpottingRepositoryContract {
        val spottingsFlow = MutableStateFlow<List<SpottingRecord>>(emptyList())
        val trainStatesFlow = MutableStateFlow<List<PersistedTrainState>>(emptyList())

        override fun observeAllSpottings(): Flow<List<SpottingRecord>> = spottingsFlow
        override fun observeTrainStates(): Flow<List<PersistedTrainState>> = trainStatesFlow
        override suspend fun ensureSeeded() = Unit
        override suspend fun reconcileOrphanPhotos(minTempAgeMs: Long): OrphanCleanupResult =
            OrphanCleanupResult(emptyList(), emptyList())

        override suspend fun saveSpotting(request: CreateSpottingRequest): SavedSpottingResult =
            error("Not used in TrainDetailViewModelTest")

        override suspend fun saveUnidentifiedSpotting(request: CreateUnidentifiedSpottingRequest): SpottingRecord =
            error("Not used in TrainDetailViewModelTest")

        override suspend fun identifySpotting(request: IdentifySpottingRequest): IdentificationResult =
            error("Not used in TrainDetailViewModelTest")

        override suspend fun updateSpotting(request: UpdateSpottingRequest): SpottingRecord =
            error("Not used in TrainDetailViewModelTest")

        override suspend fun deleteSpotting(spottingId: String) =
            error("Not used in TrainDetailViewModelTest")

        override suspend fun setCustomCover(trainCatalogId: String, spottingId: String) {
            trainStatesFlow.value = trainStatesFlow.value.map { state ->
                if (state.catalogId == trainCatalogId) {
                    state.copy(customCoverSpottingId = spottingId)
                } else {
                    state
                }
            }
        }

        override suspend fun clearCustomCover(trainCatalogId: String) {
            trainStatesFlow.value = trainStatesFlow.value.map { state ->
                if (state.catalogId == trainCatalogId) {
                    state.copy(customCoverSpottingId = null)
                } else {
                    state
                }
            }
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createLoader(): SharedResourceLoader =
        SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir()))

    private fun createCatalogRepository(loader: SharedResourceLoader = createLoader()): SharedCatalogRepository =
        SharedCatalogRepository(loader = loader, ioDispatcher = testDispatcher)

    @Test
    fun loadsActiveTrainWithGalleryOrderUserNewestFirstSkippingMissingAndCorrupt_tzDedup_andXp() = runTest {
        val loader = createLoader()
        val catalogRepo = createCatalogRepository(loader)
        val snapshot = catalogRepo.loadCatalogSnapshot()
        val rules = loader.validateAllResources().gamificationRules
        val targetTrain = snapshot.trains.first { it.catalogId == "ice_3neo" }
        val photoStore = PhotoFileStore(tempFolder.root, ioDispatcher = testDispatcher)

        val oldValidId = "11111111-1111-4111-8111-111111111111"
        val newValidId = "22222222-2222-4222-8222-222222222222"
        val missingPhotoId = "33333333-3333-4333-8333-333333333333"
        val corruptPhotoId = "44444444-4444-4444-8444-444444444444"

        val oldValidName = photoStore.photoFileNameForSpotting(oldValidId)
        val newValidName = photoStore.photoFileNameForSpotting(newValidId)
        val missingName = photoStore.photoFileNameForSpotting(missingPhotoId)
        val corruptName = photoStore.photoFileNameForSpotting(corruptPhotoId)

        photoStore.writePhotoAtomic(oldValidName, validJpegBytes)
        photoStore.writePhotoAtomic(newValidName, validJpegBytes)
        photoStore.photosDir.mkdirs()
        File(photoStore.photosDir, corruptName).writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04))

        val records = listOf(
            SpottingRecord(
                id = oldValidId,
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_700_000_000_000L,
                tzNumber = "tz 8012",
                latitude = null,
                longitude = null,
                stationOrLocationName = "Köln Hbf",
                notes = "Erstsichtung",
                photoFileName = oldValidName,
                isPendingIdentification = false,
            ),
            SpottingRecord(
                id = newValidId,
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_700_000_200_000L,
                tzNumber = "TZ. 8012", // Duplikat nach Normalisierung
                latitude = null,
                longitude = null,
                stationOrLocationName = "Frankfurt Hbf",
                notes = null,
                photoFileName = newValidName,
                isPendingIdentification = false,
            ),
            SpottingRecord(
                id = missingPhotoId,
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_700_000_100_000L,
                tzNumber = "8005",
                latitude = null,
                longitude = null,
                stationOrLocationName = "Stuttgart Hbf",
                notes = null,
                photoFileName = missingName,
                isPendingIdentification = false,
            ),
            SpottingRecord(
                id = corruptPhotoId,
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_700_000_050_000L,
                tzNumber = "  ",
                latitude = null,
                longitude = null,
                stationOrLocationName = "Mannheim Hbf",
                notes = null,
                photoFileName = corruptName,
                isPendingIdentification = false,
            ),
        )

        val fakeRepo = FakeDetailSpottingRepository()
        fakeRepo.spottingsFlow.value = records
        fakeRepo.trainStatesFlow.value = listOf(
            PersistedTrainState(
                catalogId = "ice_3neo",
                seriesCode = targetTrain.seriesCode,
                commercialName = targetTrain.commercialName,
                rarity = targetTrain.rarity,
                category = targetTrain.category,
                isLegacyEntry = false,
                customCoverSpottingId = oldValidId.uppercase(),
            ),
        )

        val viewModel = TrainDetailViewModel(
            catalogId = "ice_3neo",
            catalogRepository = catalogRepo,
            spottingRepository = fakeRepo,
            photoFileStore = photoStore,
            gamificationRulesProvider = { rules },
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        val ready = viewModel.uiState.value as TrainDetailUiState.Ready
        assertEquals("ice_3neo", ready.train.catalogId)
        assertTrue(ready.isSpotted)
        assertEquals(4, ready.spotCount)
        assertEquals(oldValidId, ready.customCoverSpottingId)

        // Tz dedupliziert und normalisiert (neueste zuerst)
        assertEquals(listOf("8012", "8005"), ready.uniqueTzUnits)

        // Galerie-Reihenfolge: erst gültige User-Fotos (neueste zuerst), dann Katalogfotos mit Attribution
        val userItems = ready.galleryItems.filterIsInstance<DetailGalleryItem.UserPhoto>()
        val catalogItems = ready.galleryItems.filterIsInstance<DetailGalleryItem.CatalogPhoto>()
        assertEquals(listOf(newValidId, oldValidId), userItems.map { it.spottingId })
        assertFalse(userItems[0].isCustomCover)
        assertTrue(userItems[1].isCustomCover)

        val expectedCatalogPhotos = targetTrain.galleryPhotos.ifEmpty { listOf(targetTrain.primaryPhoto) }
        assertEquals(expectedCatalogPhotos.size, catalogItems.size)
        assertEquals(userItems + catalogItems, ready.galleryItems)
        catalogItems.forEach { catItem ->
            assertTrue(catItem.photo.photographer.isNotBlank())
            assertTrue(catItem.photo.license.isNotBlank())
        }

        // XP exakt gemäß SpottingXpCalculator
        val expectedPoints = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = records,
            rarityByCatalogId = snapshot.trains.associate { it.catalogId to it.rarity },
            rules = rules,
        )
        ready.spottings.forEach { item ->
            assertEquals("XP für ${item.id} weicht ab", expectedPoints[item.id], item.earnedXp)
        }

        // Fehlende/korrupte Dateien werden in der Detail-Sichtungsliste sicher als null aufgelöst
        assertNotNull(ready.spottings.first { it.id == newValidId }.photoFile)
        assertNotNull(ready.spottings.first { it.id == oldValidId }.photoFile)
        assertNull(ready.spottings.first { it.id == missingPhotoId }.photoFile)
        assertNull(ready.spottings.first { it.id == corruptPhotoId }.photoFile)

        // Titelbild-Toggle: anderes gültiges Foto setzen -> dann aktuelles Titelbild wieder entfernen
        viewModel.toggleCustomCover(newValidId)
        advanceUntilIdle()
        val switched = viewModel.uiState.value as TrainDetailUiState.Ready
        assertEquals(newValidId, switched.customCoverSpottingId)
        assertTrue(switched.spottings.first { it.id == newValidId }.isCustomCover)
        assertFalse(switched.spottings.first { it.id == oldValidId }.isCustomCover)

        viewModel.toggleCustomCover(newValidId)
        advanceUntilIdle()
        val cleared = viewModel.uiState.value as TrainDetailUiState.Ready
        assertNull(cleared.customCoverSpottingId)
        assertTrue(cleared.spottings.none { it.isCustomCover })
    }

    @Test
    fun rejectsUnknownBlankAndLegacyCatalogIdsWithErrorState() = runTest {
        val loader = createLoader()
        val catalogRepo = createCatalogRepository(loader)
        val rules = loader.validateAllResources().gamificationRules
        val photoStore = PhotoFileStore(tempFolder.root, ioDispatcher = testDispatcher)
        val fakeRepo = FakeDetailSpottingRepository()

        for (badId in listOf("", "   ", "does_not_exist_br999", CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID)) {
            val viewModel = TrainDetailViewModel(
                catalogId = badId,
                catalogRepository = catalogRepo,
                spottingRepository = fakeRepo,
                photoFileStore = photoStore,
                gamificationRulesProvider = { rules },
                ioDispatcher = testDispatcher,
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue("ID '$badId' sollte Error-Zustand liefern, war $state", state is TrainDetailUiState.Error)
        }
    }
}
