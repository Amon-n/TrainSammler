package de.amon.trainsammler.features.spotting

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.location.LocationFetchResult
import de.amon.trainsammler.data.location.SpottingLocationProviderContract
import de.amon.trainsammler.data.media.ImageProcessingResult
import de.amon.trainsammler.data.media.SpottingImageProcessorContract
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.storage.OrphanCleanupResult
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
import de.amon.trainsammler.navigation.SpottingLaunchAction
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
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
class SpottingViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private val validJpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)
    private lateinit var loader: SharedResourceLoader
    private lateinit var catalogRepository: SharedCatalogRepository
    private lateinit var snapshot: CatalogSnapshot
    private lateinit var rules: GamificationRulesDto

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        loader = SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir()))
        catalogRepository = SharedCatalogRepository(loader = loader, ioDispatcher = testDispatcher)
        val bundle = loader.validateAllResources()
        rules = bundle.gamificationRules
        snapshot = kotlinx.coroutines.runBlocking {
            SharedCatalogRepository(loader = loader, ioDispatcher = Dispatchers.Unconfined).loadCatalogSnapshot()
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private inner class FakeImageProcessor : SpottingImageProcessorContract {
        var cameraAvailable = true
        var nextProcessResult: ImageProcessingResult = ImageProcessingResult.Success(validJpegBytes, 1200, 800)
        val deletedFiles = mutableListOf<File>()
        private var counter = 0

        override fun isCameraAppAvailable(): Boolean = cameraAvailable
        override fun createTemporaryCameraCaptureFile(): File {
            counter += 1
            return File(tempFolder.root, "capture_$counter.jpg").apply {
                parentFile?.mkdirs()
                if (!exists()) createNewFile()
            }
        }

        override fun getUriForCameraCapture(file: File): Uri = Uri.fromFile(file)
        override fun deleteTemporaryCapture(file: File) {
            deletedFiles.add(file)
            file.delete()
        }

        var lastExcludedCleanupPaths: Set<String> = emptySet()
        override fun cleanupStaleCameraCaptures(maxAgeMs: Long, excludedPaths: Set<String>) {
            lastExcludedCleanupPaths = excludedPaths
        }
        override suspend fun processImageUri(uri: Uri, maxDimensionPx: Int, jpegQuality: Int): ImageProcessingResult =
            nextProcessResult

        override suspend fun processImageFile(file: File, maxDimensionPx: Int, jpegQuality: Int): ImageProcessingResult =
            nextProcessResult
    }

    private class FakeLocationProvider : SpottingLocationProviderContract {
        var permissionGranted = false
        var serviceEnabled = true
        var fetchCallCount = 0
        var fetchGate: CompletableDeferred<LocationFetchResult>? = null
        var nextResult: LocationFetchResult = LocationFetchResult.Success(
            latitude = 50.1071,
            longitude = 8.6638,
            placeName = null,
            capturedAtEpochMs = 1_760_000_000_000L,
            isApproximate = false,
        )

        override fun hasLocationPermission(): Boolean = permissionGranted
        override fun isLocationServiceEnabled(): Boolean = serviceEnabled
        override suspend fun fetchCurrentLocation(timeoutMs: Long): LocationFetchResult {
            fetchCallCount += 1
            val gate = fetchGate
            if (gate != null) {
                return gate.await()
            }
            return nextResult
        }

        override fun sanitizeStationName(raw: String): String? =
            de.amon.trainsammler.data.location.AndroidSpottingLocationProvider.sanitizeStationName(raw)
    }

    private inner class FakeSpottingRepository : SpottingRepositoryContract {
        val spottingsFlow = MutableStateFlow<List<SpottingRecord>>(emptyList())
        val savedRequests = mutableListOf<CreateSpottingRequest>()
        val savedUnidentifiedRequests = mutableListOf<CreateUnidentifiedSpottingRequest>()
        var failSaveWith: Exception? = null
        var saveGate: CompletableDeferred<Unit>? = null

        override fun observeAllSpottings(): Flow<List<SpottingRecord>> = spottingsFlow
        override fun observeTrainStates(): Flow<List<PersistedTrainState>> = MutableStateFlow(emptyList())
        override suspend fun ensureSeeded() = Unit
        override suspend fun reconcileOrphanPhotos(minTempAgeMs: Long): OrphanCleanupResult =
            OrphanCleanupResult(emptyList(), emptyList())

        override suspend fun saveSpotting(request: CreateSpottingRequest): SavedSpottingResult {
            saveGate?.await()
            failSaveWith?.let { throw it }
            savedRequests.add(request)
            val train = snapshot.trains.first { it.catalogId == request.trainCatalogId }
            val existing = spottingsFlow.value.filter {
                !it.isUnidentified && it.trainCatalogId == request.trainCatalogId
            }
            val reward = SpottingXpCalculator.calculateRewardForCandidate(
                rarity = train.rarity,
                tzNumber = request.tzNumber,
                existingSpottingsForTrain = existing,
                rules = rules,
            )
            val record = SpottingRecord(
                id = "11111111-1111-4111-8111-${String.format("%012d", savedRequests.size)}",
                trainCatalogId = request.trainCatalogId,
                spottedAtEpochMs = request.spottedAtEpochMs,
                tzNumber = request.tzNumber,
                latitude = request.latitude,
                longitude = request.longitude,
                stationOrLocationName = request.stationOrLocationName,
                notes = request.notes,
                photoFileName = if (request.photoBytes != null) "photo.jpg" else null,
                isPendingIdentification = false,
            )
            spottingsFlow.value = spottingsFlow.value + record
            return SavedSpottingResult(spotting = record, reward = reward)
        }

        override suspend fun saveUnidentifiedSpotting(request: CreateUnidentifiedSpottingRequest): SpottingRecord {
            saveGate?.await()
            failSaveWith?.let { throw it }
            savedUnidentifiedRequests.add(request)
            val record = SpottingRecord(
                id = "22222222-2222-4222-8222-${String.format("%012d", savedUnidentifiedRequests.size)}",
                trainCatalogId = null,
                spottedAtEpochMs = request.spottedAtEpochMs,
                tzNumber = null,
                latitude = request.latitude,
                longitude = request.longitude,
                stationOrLocationName = request.stationOrLocationName,
                notes = request.notes,
                photoFileName = if (request.photoBytes != null) "unidentified.jpg" else null,
                isPendingIdentification = true,
            )
            spottingsFlow.value = spottingsFlow.value + record
            return record
        }

        override suspend fun identifySpotting(request: IdentifySpottingRequest): IdentificationResult =
            error("Unused")

        override suspend fun updateSpotting(request: UpdateSpottingRequest): SpottingRecord =
            error("Unused")

        override suspend fun deleteSpotting(spottingId: String) =
            error("Unused")

        override suspend fun setCustomCover(trainCatalogId: String, spottingId: String) =
            error("Unused")

        override suspend fun clearCustomCover(trainCatalogId: String) =
            error("Unused")
    }

    private fun createViewModel(
        handle: SavedStateHandle = SavedStateHandle(),
        preselectedCatalogId: String? = null,
        launchAction: SpottingLaunchAction = SpottingLaunchAction.FORM,
        repo: FakeSpottingRepository = FakeSpottingRepository(),
        imageProcessor: FakeImageProcessor = FakeImageProcessor(),
        locationProvider: FakeLocationProvider = FakeLocationProvider(),
    ): SpottingViewModel = SpottingViewModel(
        savedStateHandle = handle,
        preselectedCatalogId = preselectedCatalogId,
        launchAction = launchAction,
        catalogRepository = catalogRepository,
        spottingRepository = repo,
        imageProcessor = imageProcessor,
        locationProvider = locationProvider,
        gamificationRulesProvider = { rules },
        ioDispatcher = testDispatcher,
        nowProvider = { 1_760_000_000_000L },
    )

    @Test
    fun saveKnownSpotting_withAndWithoutPhoto_persistsAndEmitsFirstCatchRepeatAndTzBonus() = runTest {
        val repo = FakeSpottingRepository()
        val img = FakeImageProcessor()
        val loc = FakeLocationProvider().apply { permissionGranted = true }
        val handle = SavedStateHandle()
        val vm = createViewModel(handle = handle, preselectedCatalogId = "ice_3neo", repo = repo, imageProcessor = img, locationProvider = loc)
        val events = mutableListOf<SpottingUiEvent>()
        val collectorJob = launch { vm.events.collect { events.add(it) } }
        advanceUntilIdle()

        // Foto aufnehmen
        assertNotNull(vm.createCameraCaptureUri())
        vm.onCameraCaptureResult(success = true)
        advanceUntilIdle()
        val draftPhotoPath = vm.uiState.value.draftPhotoPath
        assertNotNull(draftPhotoPath)
        assertTrue(File(draftPhotoPath!!).exists())

        // Erstfund mit Tz
        vm.onTzNumberChanged("8012")
        vm.onNotesChanged("Erste Sichtung")
        vm.save()
        advanceUntilIdle()

        assertEquals(1, repo.savedRequests.size)
        val req1 = repo.savedRequests.first()
        assertEquals("ice_3neo", req1.trainCatalogId)
        assertEquals("8012", req1.tzNumber)
        assertTrue(req1.photoBytes!!.contentEquals(validJpegBytes))
        assertFalse("Temp-Datei muss nach Commit entfernt werden", File(draftPhotoPath).exists())

        val feedback1 = events.filterIsInstance<SpottingUiEvent.SaveSucceeded>().last().feedback
        assertTrue(feedback1.isFirstCatch)
        assertTrue(feedback1.isNewTzUnit)
        assertFalse(feedback1.isUnidentified)

        // Zweite Sichtung ohne Foto mit derselben Tz -> kein Erstfund, kein neuer Tz-Bonus
        val vm2 = createViewModel(preselectedCatalogId = "ice_3neo", repo = repo, imageProcessor = img, locationProvider = FakeLocationProvider())
        advanceUntilIdle()
        vm2.onTzNumberChanged("8012")
        val events2 = mutableListOf<SpottingUiEvent>()
        val collectorJob2 = launch { vm2.events.collect { events2.add(it) } }
        vm2.save()
        advanceUntilIdle()

        val feedback2 = events2.filterIsInstance<SpottingUiEvent.SaveSucceeded>().last().feedback
        assertFalse(feedback2.isFirstCatch)
        assertFalse(feedback2.isNewTzUnit)
        assertNull(repo.savedRequests[1].photoBytes)

        // Dritte Sichtung mit neuer Tz -> Tz-Bonus
        val vm3 = createViewModel(preselectedCatalogId = "ice_3neo", repo = repo, imageProcessor = img, locationProvider = FakeLocationProvider())
        advanceUntilIdle()
        vm3.onTzNumberChanged("8099")
        val events3 = mutableListOf<SpottingUiEvent>()
        val collectorJob3 = launch { vm3.events.collect { events3.add(it) } }
        vm3.save()
        advanceUntilIdle()

        val feedback3 = events3.filterIsInstance<SpottingUiEvent.SaveSucceeded>().last().feedback
        assertFalse(feedback3.isFirstCatch)
        assertTrue(feedback3.isNewTzUnit)

        collectorJob.cancel()
        collectorJob2.cancel()
        collectorJob3.cancel()
    }

    @Test
    fun saveUnidentifiedSpotting_givesZeroXpAndRejectsLegacySelection() = runTest {
        val repo = FakeSpottingRepository()
        val vm = createViewModel(launchAction = SpottingLaunchAction.UNIDENTIFIED, repo = repo)
        val events = mutableListOf<SpottingUiEvent>()
        val job = launch { vm.events.collect { events.add(it) } }
        advanceUntilIdle()

        val legacyTrain = snapshot.trains.first { it.catalogId == "s_bahn_br423" }.copy(
            catalogId = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID,
            seriesCode = CatalogSnapshot.LEGACY_423_430_SERIES_CODE,
            commercialName = "S-Bahn BR 423/430",
            displayTitle = "S-Bahn BR 423/430",
        )
        vm.selectTrain(legacyTrain)
        assertTrue(vm.uiState.value.isUnidentified)
        assertNull(vm.uiState.value.selectedTrain)

        // Ohne Foto/Ort/Notiz nicht speicherbar
        assertFalse(vm.uiState.value.canSave)

        vm.onNotesChanged("Schneller Güterzug im Gegenlicht")
        assertTrue(vm.uiState.value.canSave)
        vm.save()
        advanceUntilIdle()

        assertEquals(1, repo.savedUnidentifiedRequests.size)
        val feedback = events.filterIsInstance<SpottingUiEvent.SaveSucceeded>().last().feedback
        assertTrue(feedback.isUnidentified)
        assertEquals(0, feedback.earnedPoints)
        job.cancel()
    }

    @Test
    fun cameraCancel_cleansTempFileAndNavigatesBackWhenLaunchedViaCamera() = runTest {
        val img = FakeImageProcessor()
        val vm = createViewModel(launchAction = SpottingLaunchAction.CAMERA, imageProcessor = img)
        val events = mutableListOf<SpottingUiEvent>()
        val job = launch { vm.events.collect { events.add(it) } }
        advanceUntilIdle()

        assertTrue(events.contains(SpottingUiEvent.LaunchCamera))
        assertNotNull(vm.createCameraCaptureUri())
        vm.onCameraCaptureResult(success = false)
        advanceUntilIdle()

        assertTrue(img.deletedFiles.isNotEmpty())
        assertTrue(events.contains(SpottingUiEvent.NavigateBack))
        job.cancel()
    }

    @Test
    fun galleryCancel_doesNothingAndGalleryImport_neverAutoAssignsGps() = runTest {
        val img = FakeImageProcessor()
        val loc = FakeLocationProvider().apply { permissionGranted = true }
        val repo = FakeSpottingRepository()
        val handle = SavedStateHandle()
        val vm = createViewModel(
            handle = handle,
            launchAction = SpottingLaunchAction.GALLERY,
            repo = repo,
            imageProcessor = img,
            locationProvider = loc,
        )
        advanceUntilIdle()

        // Galerie-Abbruch ändert nichts
        vm.onGalleryImagePicked(null)
        advanceUntilIdle()
        assertNull(vm.uiState.value.draftPhotoPath)
        assertEquals(0, loc.fetchCallCount)

        // Galerie-Import setzt photoCameFromGallery und löscht nicht-manuelle GPS-Daten
        handle["spotting_latitude"] = 50.0
        handle["spotting_longitude"] = 8.0
        vm.onGalleryImagePicked(Uri.parse("content://media/external/images/1"))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.photoCameFromGallery)
        assertNull(vm.uiState.value.latitude)
        assertNull(vm.uiState.value.longitude)
        assertEquals("Galerie-Import darf GPS nicht automatisch abrufen", 0, loc.fetchCallCount)
    }

    @Test
    fun saveFailure_keepsDraftAndDoubleSaveIsIgnored() = runTest {
        val repo = FakeSpottingRepository()
        val gate = CompletableDeferred<Unit>()
        repo.saveGate = gate
        val img = FakeImageProcessor()
        val vm = createViewModel(preselectedCatalogId = "ice_4", repo = repo, imageProcessor = img)
        advanceUntilIdle()

        assertNotNull(vm.createCameraCaptureUri())
        vm.onCameraCaptureResult(success = true)
        advanceUntilIdle()
        val draftPath = vm.uiState.value.draftPhotoPath!!

        // Zwei parallele save()-Aufrufe -> nur einer läuft durch
        vm.save()
        vm.save()
        assertTrue(vm.uiState.value.isSaving)

        repo.failSaveWith = IllegalStateException("Speicher voll")
        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSaving)
        assertEquals("Speicher voll", vm.uiState.value.errorMessage)
        assertTrue("Temp-Datei muss bei Fehler erhalten bleiben", File(draftPath).exists())
        assertEquals(0, repo.savedRequests.size)
    }

    @Test
    fun savedStateHandle_neverStoresByteArraysOrBitmaps_andRestoresDraft() = runTest {
        val img = FakeImageProcessor()
        val handle = SavedStateHandle()
        val vm1 = createViewModel(handle = handle, preselectedCatalogId = "ice_3neo", imageProcessor = img)
        advanceUntilIdle()

        assertNotNull(vm1.createCameraCaptureUri())
        vm1.onCameraCaptureResult(success = true)
        vm1.onStationNameChanged("Köln Hbf")
        vm1.onTzNumberChanged("8012")
        vm1.onNotesChanged("Abendlicht")
        advanceUntilIdle()

        for (key in handle.keys()) {
            val value = handle.get<Any?>(key)
            assertFalse("Key '$key' darf kein ByteArray enthalten", value is ByteArray)
            assertFalse("Key '$key' darf kein Bitmap enthalten", value is Bitmap)
        }

        // Neuer ViewModel mit demselben SavedStateHandle stellt Entwurf vollständig wieder her
        val vm2 = createViewModel(handle = handle, preselectedCatalogId = null, imageProcessor = img)
        advanceUntilIdle()
        assertEquals("ice_3neo", vm2.uiState.value.selectedTrain?.catalogId)
        assertEquals("Köln Hbf", vm2.uiState.value.stationName)
        assertEquals("8012", vm2.uiState.value.tzNumber)
        assertEquals("Abendlicht", vm2.uiState.value.notes)
        assertNotNull(vm2.uiState.value.draftPhotoPath)
    }

    @Test
    fun missingOrCorruptedDraftPhoto_neverSavesSilentlyWithoutPhoto_preservesDraftAndAllowsConsciousRemoval() = runTest {
        val repo = FakeSpottingRepository()
        val img = FakeImageProcessor()
        val vm = createViewModel(preselectedCatalogId = "ice_3neo", repo = repo, imageProcessor = img)
        advanceUntilIdle()

        assertNotNull(vm.createCameraCaptureUri())
        vm.onCameraCaptureResult(success = true)
        advanceUntilIdle()
        val draftPath = vm.uiState.value.draftPhotoPath!!
        vm.onStationNameChanged("Frankfurt (Main) Hbf")
        vm.onTzNumberChanged("8012")
        vm.onNotesChanged("Wichtige Aufnahme")

        // Simuliere externen Verlust der Cache-Datei vor dem Speichern
        assertTrue(File(draftPath).delete())
        vm.save()
        advanceUntilIdle()

        assertEquals("Sichtung darf nicht stillschweigend ohne Foto gespeichert werden", 0, repo.savedRequests.size)
        assertFalse(vm.uiState.value.isSaving)
        assertNotNull(vm.uiState.value.errorMessage)
        // Alle übrigen Formulareingaben bleiben vollständig erhalten
        assertEquals("ice_3neo", vm.uiState.value.selectedTrain?.catalogId)
        assertEquals("Frankfurt (Main) Hbf", vm.uiState.value.stationName)
        assertEquals("8012", vm.uiState.value.tzNumber)
        assertEquals("Wichtige Aufnahme", vm.uiState.value.notes)

        // Auch eine beschädigte Nicht-JPEG-Datei darf nicht als null verschluckt werden
        File(draftPath).writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
        vm.dismissError()
        vm.save()
        advanceUntilIdle()
        assertEquals(0, repo.savedRequests.size)
        assertNotNull(vm.uiState.value.errorMessage)

        // Erst nach bewusstem Entfernen des Fotos durch den Nutzer lässt sich ohne Foto speichern
        vm.dismissError()
        vm.removePhoto()
        advanceUntilIdle()
        assertNull(vm.uiState.value.draftPhotoPath)
        vm.save()
        advanceUntilIdle()
        assertEquals(1, repo.savedRequests.size)
        assertNull(repo.savedRequests.single().photoBytes)
        assertEquals("Wichtige Aufnahme", repo.savedRequests.single().notes)
    }

    @Test
    fun unidentifiedSpotting_requiresPhotoOrMeaningfulNote_stationAloneIsRejected() = runTest {
        val repo = FakeSpottingRepository()
        val vm = createViewModel(launchAction = SpottingLaunchAction.UNIDENTIFIED, repo = repo)
        advanceUntilIdle()

        // Bahnhof allein genügt gemäß iOS-Parität NICHT für eine unbestimmte Sichtung
        vm.onStationNameChanged("Frankfurt (Main) Hbf")
        vm.onNotesChanged("   ")
        assertFalse("Nur Bahnhof ohne Foto/Notiz darf canSave nicht aktivieren", vm.uiState.value.canSave)

        // Direkter save()-Aufruf muss ebenfalls validiert und abgewiesen werden
        vm.save()
        advanceUntilIdle()
        assertEquals(0, repo.savedUnidentifiedRequests.size)
        assertNotNull(vm.uiState.value.errorMessage)
        assertEquals("Frankfurt (Main) Hbf", vm.uiState.value.stationName)

        // Mit aussagekräftiger Notiz (ohne Foto) ist Speichern möglich
        vm.dismissError()
        vm.onNotesChanged("Weißer Triebzug mit rotem Streifen auf Gleis 9")
        assertTrue(vm.uiState.value.canSave)
        vm.save()
        advanceUntilIdle()
        assertEquals(1, repo.savedUnidentifiedRequests.size)
        assertEquals("Frankfurt (Main) Hbf", repo.savedUnidentifiedRequests.single().stationOrLocationName)
    }

    @Test
    fun lateLocationAndPermissionResponses_neverOverwriteManualStationGalleryDateOrCompletedDraft() = runTest {
        val img = FakeImageProcessor()
        val lateFix = LocationFetchResult.Success(
            latitude = 50.1071,
            longitude = 8.6638,
            placeName = "GPS-Bahnhof",
            capturedAtEpochMs = 1_760_000_000_000L,
            isApproximate = false,
        )

        // 1. Manuelle Bahnhofseingabe während laufender Standortabfrage
        run {
            val gate = CompletableDeferred<LocationFetchResult>()
            val loc = FakeLocationProvider().apply {
                permissionGranted = true
                fetchGate = gate
            }
            val vm = createViewModel(locationProvider = loc, imageProcessor = img)
            testScheduler.runCurrent()
            assertEquals(LocationStatusKind.LOCATING, vm.uiState.value.locationStatus)

            vm.onStationNameChanged("Berlin Hbf (tief)")
            gate.complete(lateFix)
            advanceUntilIdle()

            assertEquals("Berlin Hbf (tief)", vm.uiState.value.stationName)
            assertNull("Verspätetes Auto-GPS darf manuelle Ortsangabe nicht mit Koordinaten versehen", vm.uiState.value.latitude)
            assertNull(vm.uiState.value.longitude)
        }

        // 2. Galerie-Import während laufender Standortabfrage + verspätete Berechtigungsantwort
        run {
            val loc = FakeLocationProvider().apply { permissionGranted = false }
            val vm = createViewModel(locationProvider = loc, imageProcessor = img)
            advanceUntilIdle()

            vm.onGalleryImagePicked(Uri.parse("content://media/external/images/42"))
            advanceUntilIdle()
            assertTrue(vm.uiState.value.photoCameFromGallery)

            // Verspätete automatische Permission-Zustimmung nach Galerie-Import darf kein GPS abrufen
            loc.permissionGranted = true
            vm.onLocationPermissionResult(granted = true)
            advanceUntilIdle()
            assertEquals(0, loc.fetchCallCount)
            assertNull(vm.uiState.value.latitude)
        }

        // 3. Nachträglich geändertes Sichtungsdatum während laufender Standortabfrage
        run {
            val gate = CompletableDeferred<LocationFetchResult>()
            val loc = FakeLocationProvider().apply {
                permissionGranted = true
                fetchGate = gate
            }
            val vm = createViewModel(locationProvider = loc, imageProcessor = img)
            testScheduler.runCurrent()

            val historicalEpochMs = 1_750_000_000_000L
            vm.onSpottedAtChanged(historicalEpochMs)
            gate.complete(lateFix)
            advanceUntilIdle()

            assertEquals(historicalEpochMs, vm.uiState.value.spottedAtEpochMs)
            assertNull("Verspätetes GPS darf historisches Datum nicht mit Live-Standort überschreiben", vm.uiState.value.latitude)
        }

        // 4. Konkurrierende Standortanfragen & abgeschlossene Erfassung
        run {
            val firstGate = CompletableDeferred<LocationFetchResult>()
            val secondGate = CompletableDeferred<LocationFetchResult>()
            val loc = FakeLocationProvider().apply {
                permissionGranted = true
                fetchGate = firstGate
            }
            val repo = FakeSpottingRepository()
            val vm = createViewModel(preselectedCatalogId = "ice_4", repo = repo, locationProvider = loc, imageProcessor = img)
            testScheduler.runCurrent()

            // Zweite explizite Anfrage ersetzt die erste
            loc.fetchGate = secondGate
            vm.onGpsButtonClicked()
            testScheduler.runCurrent()

            // Erste (veraltete) Anfrage kommt verspätet zurück -> wird ignoriert
            firstGate.complete(lateFix)
            testScheduler.runCurrent()
            assertNull(vm.uiState.value.latitude)

            // Sichtung wird gespeichert, danach kommt zweite Anfrage verspätet zurück -> wird ignoriert
            vm.save()
            advanceUntilIdle()
            assertEquals(1, repo.savedRequests.size)

            secondGate.complete(
                LocationFetchResult.Success(
                    latitude = 48.1402,
                    longitude = 11.5583,
                    placeName = "München Hbf",
                    capturedAtEpochMs = 1_760_000_000_000L,
                    isApproximate = false,
                ),
            )
            advanceUntilIdle()
            assertNull("Abgeschlossener Entwurf darf durch späte GPS-Antwort nicht beschrieben werden", vm.uiState.value.latitude)
            assertEquals("", vm.uiState.value.stationName)
        }
    }

    @Test
    fun restoredDraftPhoto_isExcludedFromInitStaleCleanup_andSaveFeedbackNavigatesBackAtMostOnce() = runTest {
        val repo = FakeSpottingRepository()
        val img = FakeImageProcessor()
        val loc = FakeLocationProvider()

        val initialHandle = SavedStateHandle()
        val vm1 = createViewModel(
            handle = initialHandle,
            preselectedCatalogId = "ice_3neo",
            repo = repo,
            locationProvider = loc,
            imageProcessor = img,
        )
        advanceUntilIdle()
        val uri = vm1.createCameraCaptureUri()
        assertNotNull(uri)
        vm1.onCameraCaptureResult(success = true)
        advanceUntilIdle()

        val activeDraftPath = vm1.uiState.value.draftPhotoPath
        assertNotNull(activeDraftPath)

        // Prozess-Tod simulieren: Neuer ViewModel mit demselben SavedStateHandle muss activeDraftPath schützen
        val imgAfterRestore = FakeImageProcessor()
        val vm2 = createViewModel(
            handle = initialHandle,
            preselectedCatalogId = "ice_3neo",
            repo = repo,
            locationProvider = loc,
            imageProcessor = imgAfterRestore,
        )
        advanceUntilIdle()
        assertTrue(
            "Wiederhergestelltes Entwurfsfoto muss vor init-Stale-Cleanup geschützt werden",
            activeDraftPath in imgAfterRestore.lastExcludedCleanupPaths,
        )

        val observedEvents = mutableListOf<SpottingUiEvent>()
        val collectJob = launch {
            vm2.events.collect { observedEvents.add(it) }
        }
        advanceUntilIdle()

        vm2.save()
        advanceUntilIdle()
        assertNotNull("saveFeedback muss rotationssicher im UiState gehalten werden", vm2.uiState.value.saveFeedback)

        // Gleichzeitiger Ablauf von Timer und OK-Tipp darf NavigateBack höchstens einmal auslösen
        vm2.onSaveFeedbackConsumed()
        vm2.onSaveFeedbackConsumed()
        advanceUntilIdle()

        assertNull(vm2.uiState.value.saveFeedback)
        assertEquals(
            1,
            observedEvents.count { it is SpottingUiEvent.NavigateBack },
        )
        collectJob.cancel()
    }
}
