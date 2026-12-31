package de.amon.trainsammler.features.logbook

import androidx.lifecycle.SavedStateHandle
import de.amon.trainsammler.FileSystemSharedAssetSource
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.storage.OrphanCleanupResult
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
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
import java.time.LocalDate
import java.time.ZoneId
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class LogbookViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()
    private val zoneId = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 12, 30)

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

    private fun epochAt(date: LocalDate, hour: Int, minute: Int = 0): Long =
        date.atTime(hour, minute).atZone(zoneId).toInstant().toEpochMilli()

    private inner class FakeLogbookRepository : SpottingRepositoryContract {
        val spottingsFlow = MutableStateFlow<List<SpottingRecord>>(emptyList())
        val trainStatesFlow = MutableStateFlow<List<PersistedTrainState>>(emptyList())
        val identifiedRequests = mutableListOf<IdentifySpottingRequest>()

        override fun observeAllSpottings(): Flow<List<SpottingRecord>> = spottingsFlow
        override fun observeTrainStates(): Flow<List<PersistedTrainState>> = trainStatesFlow
        override suspend fun ensureSeeded() = Unit
        override suspend fun reconcileOrphanPhotos(minTempAgeMs: Long): OrphanCleanupResult =
            OrphanCleanupResult(emptyList(), emptyList())

        override suspend fun identifySpotting(request: IdentifySpottingRequest): IdentificationResult {
            identifiedRequests.add(request)
            val train = snapshot.trains.first { it.catalogId == request.targetTrainCatalogId }
            val existing = spottingsFlow.value.filter {
                !it.isUnidentified && it.trainCatalogId == request.targetTrainCatalogId && it.id != request.spottingId
            }
            val reward = SpottingXpCalculator.calculateRewardForCandidate(
                rarity = train.rarity,
                tzNumber = request.tzNumber,
                existingSpottingsForTrain = existing,
                rules = rules,
            )
            spottingsFlow.value = spottingsFlow.value.map { spot ->
                if (spot.id == request.spottingId) {
                    spot.copy(
                        trainCatalogId = request.targetTrainCatalogId,
                        isPendingIdentification = false,
                    )
                } else {
                    spot
                }
            }
            return reward
        }

        override suspend fun saveSpotting(request: CreateSpottingRequest): SavedSpottingResult = error("Unused")
        override suspend fun saveUnidentifiedSpotting(request: CreateUnidentifiedSpottingRequest): SpottingRecord = error("Unused")
        override suspend fun updateSpotting(request: UpdateSpottingRequest): SpottingRecord = error("Unused")
        override suspend fun deleteSpotting(spottingId: String) = error("Unused")
        override suspend fun setCustomCover(trainCatalogId: String, spottingId: String) = error("Unused")
        override suspend fun clearCustomCover(trainCatalogId: String) = error("Unused")
    }

    private fun createViewModel(
        repo: FakeLogbookRepository,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ): LogbookViewModel =
        LogbookViewModel(
            catalogRepository = catalogRepository,
            spottingRepository = repo,
            photoFileStore = photoFileStore,
            gamificationRulesProvider = { rules },
            ioDispatcher = testDispatcher,
            zoneId = zoneId,
            todayProvider = { today },
            savedStateHandle = savedStateHandle,
        )

    @Test
    fun groupsByDay_sortsNewestFirstWithUuidTiebreak_filtersAndSearches() = runTest {
        val repo = FakeLogbookRepository()
        val idTodayTieB = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"
        val idTodayTieA = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
        val idYesterdayUnidentified = "cccccccc-cccc-4ccc-8ccc-cccccccccccc"
        val idOlderLegacy = "dddddddd-dddd-4ddd-8ddd-dddddddddddd"

        repo.spottingsFlow.value = listOf(
            SpottingRecord(
                id = idTodayTieB,
                trainCatalogId = "ice_3neo",
                spottedAtEpochMs = epochAt(today, 14, 30),
                tzNumber = "8012",
                latitude = null,
                longitude = null,
                stationOrLocationName = "Frankfurt Hbf",
                notes = "Sonniges Gleis 7",
                photoFileName = null,
                isPendingIdentification = false,
            ),
            SpottingRecord(
                id = idTodayTieA,
                trainCatalogId = "ice_4",
                spottedAtEpochMs = epochAt(today, 14, 30),
                tzNumber = "9001",
                latitude = null,
                longitude = null,
                stationOrLocationName = "Berlin Hbf",
                notes = null,
                photoFileName = null,
                isPendingIdentification = false,
            ),
            SpottingRecord(
                id = idYesterdayUnidentified,
                trainCatalogId = null,
                spottedAtEpochMs = epochAt(today.minusDays(1), 9, 15),
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = "Köln Messe/Deutz",
                notes = "Schnelle Vorbeifahrt",
                photoFileName = null,
                isPendingIdentification = true,
            ),
            SpottingRecord(
                id = idOlderLegacy,
                trainCatalogId = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID,
                spottedAtEpochMs = epochAt(today.minusDays(5), 18, 0),
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = "München Ost",
                notes = "S-Bahn Altbestand",
                photoFileName = null,
                isPendingIdentification = false,
            ),
        )
        repo.trainStatesFlow.value = listOf(
            PersistedTrainState(
                catalogId = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID,
                seriesCode = CatalogSnapshot.LEGACY_423_430_SERIES_CODE,
                commercialName = "S-Bahn BR 423/430",
                rarity = RarityTier.COMMON,
                category = TrainCategory.S_BAHN,
                isLegacyEntry = true,
                customCoverSpottingId = null,
            ),
        )

        val vm = createViewModel(repo)
        advanceUntilIdle()

        val ready = vm.uiState.value as LogbookUiState.Ready
        assertEquals(4, ready.totalCount)
        assertEquals(1, ready.unidentifiedCount)
        assertEquals(1, ready.legacyCount)

        // Tagesgruppierung: Heute, Gestern, älteres deutsches Datum
        assertEquals(3, ready.sections.size)
        assertEquals("Heute", ready.sections[0].label)
        assertEquals("Gestern", ready.sections[1].label)
        assertTrue(ready.sections[2].label.contains("Dezember"))

        // Tiebreak bei gleichem Zeitstempel: UUID lowercase aufsteigend
        assertEquals(listOf(idTodayTieA, idTodayTieB), ready.sections[0].entries.map { it.id })

        // Statusprüfung
        assertEquals(LogbookEntryStatus.UNIDENTIFIED, ready.sections[1].entries.first().status)
        assertEquals(LogbookEntryStatus.LEGACY_AMBIGUOUS, ready.sections[2].entries.first().status)

        // Filter „Unbestimmt“
        vm.selectFilter(LogbookFilter.UNIDENTIFIED)
        advanceUntilIdle()
        val filtered = vm.uiState.value as LogbookUiState.Ready
        assertEquals(1, filtered.filteredCount)
        assertEquals(idYesterdayUnidentified, filtered.sections.first().entries.first().id)

        // Filter zurücksetzen + Suche über Altbestand/423
        vm.resetFilters()
        vm.updateSearchQuery("423")
        advanceUntilIdle()
        val searchLegacy = vm.uiState.value as LogbookUiState.Ready
        assertEquals(1, searchLegacy.filteredCount)
        assertEquals(idOlderLegacy, searchLegacy.sections.first().entries.first().id)

        // Suche über „unbestimmt“
        vm.updateSearchQuery("offen")
        advanceUntilIdle()
        val searchOpen = vm.uiState.value as LogbookUiState.Ready
        assertEquals(1, searchOpen.filteredCount)
        assertEquals(idYesterdayUnidentified, searchOpen.sections.first().entries.first().id)

        // Suche über Tz-Nummer
        vm.updateSearchQuery("8012")
        advanceUntilIdle()
        val searchTz = vm.uiState.value as LogbookUiState.Ready
        assertEquals(1, searchTz.filteredCount)
        assertEquals(idTodayTieB, searchTz.sections.first().entries.first().id)
    }

    @Test
    fun identifySpotting_resolvesUnidentifiedWithFirstCatchToast_andRejectsLegacyTarget() = runTest {
        val repo = FakeLogbookRepository()
        val unidentifiedId = "11111111-1111-4111-8111-111111111111"
        repo.spottingsFlow.value = listOf(
            SpottingRecord(
                id = unidentifiedId,
                trainCatalogId = null,
                spottedAtEpochMs = epochAt(today, 10, 0),
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = "Hamburg Hbf",
                notes = null,
                photoFileName = null,
                isPendingIdentification = true,
            ),
        )

        val vm = createViewModel(repo)
        advanceUntilIdle()

        // Legacy als Ziel ablehnen
        val legacyTrain = snapshot.trains.first { it.catalogId == "s_bahn_br423" }.copy(
            catalogId = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID,
            seriesCode = CatalogSnapshot.LEGACY_423_430_SERIES_CODE,
            commercialName = "S-Bahn BR 423/430",
            displayTitle = "S-Bahn BR 423/430",
        )
        vm.identifySpotting(unidentifiedId, legacyTrain)
        advanceUntilIdle()
        val afterRejected = vm.uiState.value as LogbookUiState.Ready
        assertNotNull(afterRejected.errorMessage)
        assertEquals(0, repo.identifiedRequests.size)

        // Reguläre Baureihe zuordnen -> Erstfund-Toast
        val ice3Neo = snapshot.trains.first { it.catalogId == "ice_3neo" }
        vm.identifySpotting(unidentifiedId, ice3Neo)
        advanceUntilIdle()

        assertEquals(1, repo.identifiedRequests.size)
        val afterIdentify = vm.uiState.value as LogbookUiState.Ready
        assertEquals(0, afterIdentify.unidentifiedCount)
        assertNull(afterIdentify.errorMessage)
        assertNotNull(afterIdentify.toastBanner)
        assertTrue(afterIdentify.toastBanner!!.isFirstCatch)
        assertEquals("ERSTFUND", afterIdentify.toastBanner!!.badge)
    }

    @Test
    fun legacyFilter_persistsInSavedState_andFallsBackToAllWhenLastLegacyResolved() = runTest {
        val repo = FakeLogbookRepository()
        val regularId = "11111111-1111-4111-8111-111111111111"
        val legacyId = "22222222-2222-4222-8222-222222222222"
        repo.spottingsFlow.value = listOf(
            SpottingRecord(
                id = regularId,
                trainCatalogId = "ice_4",
                spottedAtEpochMs = epochAt(today, 12, 0),
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = "Berlin Hbf",
                notes = null,
                photoFileName = null,
                isPendingIdentification = false,
            ),
            SpottingRecord(
                id = legacyId,
                trainCatalogId = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID,
                spottedAtEpochMs = epochAt(today.minusDays(20), 8, 30),
                tzNumber = null,
                latitude = null,
                longitude = null,
                stationOrLocationName = "München Hbf",
                notes = null,
                photoFileName = null,
                isPendingIdentification = false,
            ),
        )
        repo.trainStatesFlow.value = listOf(
            PersistedTrainState(
                catalogId = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID,
                seriesCode = CatalogSnapshot.LEGACY_423_430_SERIES_CODE,
                commercialName = "S-Bahn BR 423/430",
                rarity = RarityTier.COMMON,
                category = TrainCategory.S_BAHN,
                isLegacyEntry = true,
                customCoverSpottingId = null,
            ),
        )

        val sharedHandle = SavedStateHandle()
        val vm1 = createViewModel(repo, sharedHandle)
        advanceUntilIdle()

        vm1.selectFilter(LogbookFilter.LEGACY)
        advanceUntilIdle()
        val filteredLegacy = vm1.uiState.value as LogbookUiState.Ready
        assertEquals(LogbookFilter.LEGACY, filteredLegacy.selectedFilter)
        assertEquals(1, filteredLegacy.filteredCount)
        assertEquals(legacyId, filteredLegacy.sections.single().entries.single().id)

        // Prozess-Tod-Wiederherstellung erhält Filter & Suchzustand
        val vm2 = createViewModel(repo, sharedHandle)
        advanceUntilIdle()
        val restored = vm2.uiState.value as LogbookUiState.Ready
        assertEquals(LogbookFilter.LEGACY, restored.selectedFilter)
        assertEquals(1, restored.filteredCount)

        // Sobald der letzte Altbestand-Eintrag geklärt wird, fällt der aktive Filter sauber auf ALL zurück
        val br423 = snapshot.trains.first { it.catalogId == "s_bahn_br423" }
        vm2.identifySpotting(legacyId, br423)
        advanceUntilIdle()

        val afterResolved = vm2.uiState.value as LogbookUiState.Ready
        assertEquals(0, afterResolved.legacyCount)
        assertEquals(LogbookFilter.ALL, afterResolved.selectedFilter)
        assertEquals(2, afterResolved.filteredCount)
    }
}
