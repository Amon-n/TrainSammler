package de.amon.trainsammler.features.logbook

import android.app.Application
import android.net.Uri
import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.media.ImageProcessingResult
import de.amon.trainsammler.data.media.SpottingImageProcessorContract
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.storage.OrphanCleanupResult
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.CreateUnidentifiedSpottingRequest
import de.amon.trainsammler.domain.spotting.IdentificationResult
import de.amon.trainsammler.domain.spotting.IdentifySpottingRequest
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.PhotoUpdate
import de.amon.trainsammler.domain.spotting.SavedSpottingResult
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import de.amon.trainsammler.domain.spotting.UpdateSpottingRequest
import de.amon.trainsammler.generatedSharedAssetsDir
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SpottingDetailViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private val validJpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)
    private val replacementJpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0x00, 0x20)

    private lateinit var catalogRepository: SharedCatalogRepository
    private lateinit var snapshot: CatalogSnapshot
    private lateinit var rules: GamificationRulesDto
    private lateinit var photoFileStore: PhotoFileStore

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val loader = SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir()))
        catalogRepository = SharedCatalogRepository(loader = loader, ioDispatcher = testDispatcher)
        rules = loader.validateAllResources().gamificationRules
        snapshot = runBlocking {
            SharedCatalogRepository(loader = loader, ioDispatcher = Dispatchers.Unconfined).loadCatalogSnapshot()
        }
        photoFileStore = PhotoFileStore(tempFolder.root, ioDispatcher = testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private inner class FakeImageProcessor : SpottingImageProcessorContract {
        var result: ImageProcessingResult = ImageProcessingResult.Success(replacementJpegBytes, 1000, 750)
        override fun isCameraAppAvailable(): Boolean = true
        override fun createTemporaryCameraCaptureFile(): File = File(tempFolder.root, "detail_cam.jpg").apply { createNewFile() }
        override fun getUriForCameraCapture(file: File): Uri = Uri.fromFile(file)
        override fun deleteTemporaryCapture(file: File) { file.delete() }
        override fun cleanupStaleCameraCaptures(maxAgeMs: Long) = Unit
        override suspend fun processImageUri(uri: Uri, maxDimensionPx: Int, jpegQuality: Int): ImageProcessingResult = result
        override suspend fun processImageFile(file: File, maxDimensionPx: Int, jpegQuality: Int): ImageProcessingResult = result
    }

    private class FakeDetailRepo : SpottingRepositoryContract {
        val spottingsFlow = MutableStateFlow<List<SpottingRecord>>(emptyList())
        val trainStatesFlow = MutableStateFlow<List<PersistedTrainState>>(emptyList())
        val updates = mutableListOf<UpdateSpottingRequest>()
        val deletedIds = mutableListOf<String>()
        var setCoverCalls = 0
        var clearCoverCalls = 0

        override fun observeAllSpottings(): Flow<List<SpottingRecord>> = spottingsFlow
        override fun observeTrainStates(): Flow<List<PersistedTrainState>> = trainStatesFlow
        override suspend fun ensureSeeded() = Unit
        override suspend fun reconcileOrphanPhotos(minTempAgeMs: Long): OrphanCleanupResult =
            OrphanCleanupResult(emptyList(), emptyList())

        override suspend fun updateSpotting(request: UpdateSpottingRequest): SpottingRecord {
            updates.add(request)
            val existing = spottingsFlow.value.first { it.id == request.spottingId }
            val updated = existing.copy(
                trainCatalogId = request.trainCatalogId,
                stationOrLocationName = request.stationOrLocationName,
                tzNumber = request.tzNumber,
                notes = request.notes,
                spottedAtEpochMs = request.spottedAtEpochMs,
                photoFileName = when (request.photoUpdate) {
                    PhotoUpdate.Keep -> existing.photoFileName
                    PhotoUpdate.Remove -> null
                    is PhotoUpdate.Replace -> "replaced.jpg"
                },
            )
            spottingsFlow.value = spottingsFlow.value.map { if (it.id == updated.id) updated else it }
            return updated
        }

        override suspend fun deleteSpotting(spottingId: String) {
            deletedIds.add(spottingId)
            spottingsFlow.value = spottingsFlow.value.filterNot { it.id == spottingId }
            trainStatesFlow.value = trainStatesFlow.value.map { state ->
                if (state.customCoverSpottingId == spottingId) state.copy(customCoverSpottingId = null) else state
            }
        }

        override suspend fun setCustomCover(trainCatalogId: String, spottingId: String) {
            setCoverCalls += 1
            trainStatesFlow.value = trainStatesFlow.value.map { state ->
                if (state.catalogId == trainCatalogId) state.copy(customCoverSpottingId = spottingId) else state
            }
        }

        override suspend fun clearCustomCover(trainCatalogId: String) {
            clearCoverCalls += 1
            trainStatesFlow.value = trainStatesFlow.value.map { state ->
                if (state.catalogId == trainCatalogId) state.copy(customCoverSpottingId = null) else state
            }
        }

        override suspend fun saveSpotting(request: CreateSpottingRequest): SavedSpottingResult = error("Unused")
        override suspend fun saveUnidentifiedSpotting(request: CreateUnidentifiedSpottingRequest): SpottingRecord = error("Unused")
        override suspend fun identifySpotting(request: IdentifySpottingRequest): IdentificationResult = error("Unused")
    }

    @Test
    fun editReplaceAndRemovePhoto_persistsViaRepository() = runTest {
        val spotId = "11111111-1111-4111-8111-111111111111"
        val fileName = photoFileStore.photoFileNameForSpotting(spotId)
        photoFileStore.writePhotoAtomic(fileName, validJpegBytes)
        val ice3Neo = snapshot.trains.first { it.catalogId == "ice_3neo" }

        val repo = FakeDetailRepo()
        repo.spottingsFlow.value = listOf(
            SpottingRecord(
                id = spotId,
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_760_000_000_000L,
                tzNumber = "8012",
                latitude = 50.1071,
                longitude = 8.6638,
                stationOrLocationName = "Frankfurt Hbf",
                notes = "Alt",
                photoFileName = fileName,
                isPendingIdentification = false,
            ),
        )
        repo.trainStatesFlow.value = listOf(
            PersistedTrainState(
                catalogId = "ice_3neo",
                seriesCode = ice3Neo.seriesCode,
                commercialName = ice3Neo.commercialName,
                rarity = ice3Neo.rarity,
                category = ice3Neo.category,
                isLegacyEntry = false,
                customCoverSpottingId = null,
            ),
        )

        val vm = SpottingDetailViewModel(
            spottingId = spotId,
            catalogRepository = catalogRepository,
            spottingRepository = repo,
            photoFileStore = photoFileStore,
            imageProcessor = FakeImageProcessor(),
            gamificationRulesProvider = { rules },
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        // Bearbeiten starten, Notiz + Foto ersetzen
        vm.startEditing()
        advanceUntilIdle()
        vm.updateStationName("Köln Hbf")
        vm.updateNotes("Neu")
        vm.onPhotoPicked(Uri.parse("content://media/1"))
        advanceUntilIdle()

        val editing = vm.uiState.value as SpottingDetailUiState.Ready
        assertTrue(editing.isEditing)
        assertTrue(editing.hasUnsavedChanges)
        assertTrue(editing.editDraft?.photoState is DraftPhotoState.Replace)

        vm.saveChanges()
        advanceUntilIdle()

        assertEquals(1, repo.updates.size)
        assertEquals("Köln Hbf", repo.updates[0].stationOrLocationName)
        assertEquals("Neu", repo.updates[0].notes)
        assertTrue(repo.updates[0].photoUpdate is PhotoUpdate.Replace)

        // Foto entfernen
        vm.startEditing()
        advanceUntilIdle()
        vm.removeDraftPhoto()
        advanceUntilIdle()
        vm.saveChanges()
        advanceUntilIdle()

        assertEquals(2, repo.updates.size)
        assertEquals(PhotoUpdate.Remove, repo.updates[1].photoUpdate)
        val afterRemove = vm.uiState.value as SpottingDetailUiState.Ready
        assertFalse(afterRemove.canSetAsCustomCover)
    }

    @Test
    fun customCoverToggle_andDeleteWithCoverWarningFlag() = runTest {
        val spotId = "22222222-2222-4222-8222-222222222222"
        val fileName = photoFileStore.photoFileNameForSpotting(spotId)
        photoFileStore.writePhotoAtomic(fileName, validJpegBytes)
        val ice4 = snapshot.trains.first { it.catalogId == "ice_4" }

        val repo = FakeDetailRepo()
        repo.spottingsFlow.value = listOf(
            SpottingRecord(
                id = spotId,
                trainCatalogId = "ice_4",
                spottedAtEpochMs = 1_760_000_000_000L,
                tzNumber = "9001",
                latitude = null,
                longitude = null,
                stationOrLocationName = "Berlin Hbf",
                notes = null,
                photoFileName = fileName,
                isPendingIdentification = false,
            ),
        )
        repo.trainStatesFlow.value = listOf(
            PersistedTrainState(
                catalogId = "ice_4",
                seriesCode = ice4.seriesCode,
                commercialName = ice4.commercialName,
                rarity = ice4.rarity,
                category = ice4.category,
                isLegacyEntry = false,
                customCoverSpottingId = null,
            ),
        )

        val vm = SpottingDetailViewModel(
            spottingId = spotId,
            catalogRepository = catalogRepository,
            spottingRepository = repo,
            photoFileStore = photoFileStore,
            imageProcessor = FakeImageProcessor(),
            gamificationRulesProvider = { rules },
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        val initial = vm.uiState.value as SpottingDetailUiState.Ready
        assertTrue(initial.canSetAsCustomCover)
        assertFalse(initial.isCustomCover)
        assertFalse(initial.isCustomCoverReferenceOnTrain)

        // Als Titelbild setzen
        vm.toggleCustomCover()
        advanceUntilIdle()
        val withCover = vm.uiState.value as SpottingDetailUiState.Ready
        assertEquals(1, repo.setCoverCalls)
        assertTrue(withCover.isCustomCover)
        assertTrue(withCover.isCustomCoverReferenceOnTrain)

        // Löschdialog zeigt Titelbild-Warnflag
        vm.requestDelete()
        advanceUntilIdle()
        val deleteDialogState = vm.uiState.value as SpottingDetailUiState.Ready
        assertTrue(deleteDialogState.isDeleteDialogVisible)
        assertTrue(deleteDialogState.isCustomCoverReferenceOnTrain)

        // Titelbild zurücksetzen
        vm.dismissDeleteDialog()
        advanceUntilIdle()
        vm.toggleCustomCover()
        advanceUntilIdle()
        val cleared = vm.uiState.value as SpottingDetailUiState.Ready
        assertEquals(1, repo.clearCoverCalls)
        assertFalse(cleared.isCustomCover)

        // Wieder als Titelbild setzen und löschen -> isDeleted == true
        vm.toggleCustomCover()
        advanceUntilIdle()
        vm.requestDelete()
        advanceUntilIdle()
        vm.confirmDelete()
        advanceUntilIdle()

        assertEquals(listOf(spotId), repo.deletedIds)
        val deleted = vm.uiState.value as SpottingDetailUiState.Ready
        assertTrue(deleted.isDeleted)
        assertNull(repo.trainStatesFlow.value.first().customCoverSpottingId)
    }

    @Test
    fun unassigningToUnidentifiedWithoutPhotoOrNotes_isRejectedAndPreservesOriginal() = runTest {
        val spotId = "33333333-3333-4333-8333-333333333333"
        val repo = FakeDetailRepo()
        repo.spottingsFlow.value = listOf(
            SpottingRecord(
                id = spotId,
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = 1_760_000_000_000L,
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = "Frankfurt (Main) Hbf",
                notes = null,
                photoFileName = null,
                isPendingIdentification = false,
            ),
        )

        val vm = SpottingDetailViewModel(
            spottingId = spotId,
            catalogRepository = catalogRepository,
            spottingRepository = repo,
            photoFileStore = photoFileStore,
            imageProcessor = FakeImageProcessor(),
            gamificationRulesProvider = { rules },
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        vm.startEditing()
        advanceUntilIdle()
        vm.selectUnidentifiedInEdit()
        vm.updateNotes("   ")
        vm.saveChanges()
        advanceUntilIdle()

        assertEquals("Unbestimmte Sichtung ohne Foto und ohne Notiz darf nicht gespeichert werden", 0, repo.updates.size)
        val afterRejected = vm.uiState.value as SpottingDetailUiState.Ready
        assertTrue(afterRejected.isEditing)
        assertNotNull(afterRejected.errorMessage)

        // Sobald eine aussagekräftige Notiz ergänzt wird, gelingt die Umstellung auf Unbestimmt
        vm.updateNotes("Sonderlackierung auf Nachbargleis")
        vm.saveChanges()
        advanceUntilIdle()
        assertEquals(1, repo.updates.size)
        assertNull(repo.updates.single().trainCatalogId)
        assertEquals("Sonderlackierung auf Nachbargleis", repo.updates.single().notes)
    }
}
