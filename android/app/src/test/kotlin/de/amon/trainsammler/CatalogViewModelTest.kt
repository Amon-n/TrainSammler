package de.amon.trainsammler

import androidx.lifecycle.SavedStateHandle
import de.amon.trainsammler.data.preferences.InMemoryTrainDexPreferencesStore
import de.amon.trainsammler.data.preferences.TrainDexViewMode
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.storage.OrphanCleanupResult
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.search.TrainCatalogSearch
import de.amon.trainsammler.domain.search.TrainSortOption
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.CreateUnidentifiedSpottingRequest
import de.amon.trainsammler.domain.spotting.IdentificationResult
import de.amon.trainsammler.domain.spotting.IdentifySpottingRequest
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.SavedSpottingResult
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import de.amon.trainsammler.domain.spotting.UpdateSpottingRequest
import de.amon.trainsammler.features.catalog.CatalogUiState
import de.amon.trainsammler.features.catalog.CatalogViewModel
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()

    private class FakeCatalogSpottingRepository : SpottingRepositoryContract {
        val spottingsFlow = MutableStateFlow<List<SpottingRecord>>(emptyList())
        val trainStatesFlow = MutableStateFlow<List<PersistedTrainState>>(emptyList())
        val spottingsSubscriptions = AtomicInteger(0)
        val spottingsEmissions = AtomicInteger(0)
        val trainStatesSubscriptions = AtomicInteger(0)
        val trainStatesEmissions = AtomicInteger(0)

        override fun observeAllSpottings(): Flow<List<SpottingRecord>> =
            spottingsFlow
                .onStart { spottingsSubscriptions.incrementAndGet() }
                .onEach { spottingsEmissions.incrementAndGet() }

        override fun observeTrainStates(): Flow<List<PersistedTrainState>> =
            trainStatesFlow
                .onStart { trainStatesSubscriptions.incrementAndGet() }
                .onEach { trainStatesEmissions.incrementAndGet() }

        override suspend fun ensureSeeded() = Unit
        override suspend fun reconcileOrphanPhotos(minTempAgeMs: Long): OrphanCleanupResult =
            OrphanCleanupResult(emptyList(), emptyList())

        override suspend fun saveSpotting(request: CreateSpottingRequest): SavedSpottingResult =
            error("Not used in CatalogViewModelTest")

        override suspend fun saveUnidentifiedSpotting(request: CreateUnidentifiedSpottingRequest): SpottingRecord =
            error("Not used in CatalogViewModelTest")

        override suspend fun identifySpotting(request: IdentifySpottingRequest): IdentificationResult =
            error("Not used in CatalogViewModelTest")

        override suspend fun updateSpotting(request: UpdateSpottingRequest): SpottingRecord =
            error("Not used in CatalogViewModelTest")

        override suspend fun deleteSpotting(spottingId: String) =
            error("Not used in CatalogViewModelTest")

        override suspend fun setCustomCover(trainCatalogId: String, spottingId: String) =
            error("Not used in CatalogViewModelTest")

        override suspend fun clearCustomCover(trainCatalogId: String) =
            error("Not used in CatalogViewModelTest")
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createRepository(): SharedCatalogRepository {
        val loader = SharedResourceLoader(FileSystemSharedAssetSource(generatedSharedAssetsDir()))
        return SharedCatalogRepository(loader = loader, ioDispatcher = testDispatcher)
    }

    private fun createViewModel(
        spottingRepository: FakeCatalogSpottingRepository = FakeCatalogSpottingRepository(),
        preferencesStore: InMemoryTrainDexPreferencesStore = InMemoryTrainDexPreferencesStore(),
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ): CatalogViewModel = CatalogViewModel(
        catalogRepository = createRepository(),
        spottingRepository = spottingRepository,
        trainDexPreferencesStore = preferencesStore,
        photoFileStore = PhotoFileStore(tempFolder.root, ioDispatcher = testDispatcher),
        savedStateHandle = savedStateHandle,
        ioDispatcher = testDispatcher,
    )

    private fun spotting(
        id: String,
        catalogId: String?,
        spottedAtEpochMs: Long = 1_700_000_000_000L,
        isPending: Boolean = false,
    ): SpottingRecord = SpottingRecord(
        id = id,
        trainCatalogId = catalogId,
        spottedAtEpochMs = spottedAtEpochMs,
        tzNumber = null,
        latitude = null,
        longitude = null,
        stationOrLocationName = "Berlin Hbf",
        notes = null,
        photoFileName = null,
        isPendingIdentification = isPending,
    )

    @Test
    fun loads50ActiveTrainsAndExcludesLegacyPlaceholder() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val ready = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(50, ready.allTrains.size)
        assertEquals(50, ready.visibleItems.size)
        assertFalse(
            ready.allTrains.any {
                it.catalogId == CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID
            },
        )
        assertEquals(0, ready.progress.spottedCount)
        assertEquals(50, ready.progress.totalCount)
        assertEquals(TrainDexViewMode.GRID, ready.viewMode)
    }

    @Test
    fun selectCategory_filtersTrainsAndPersistsInSavedStateHandle() = runTest {
        val handle = SavedStateHandle()
        val viewModel = createViewModel(savedStateHandle = handle)
        advanceUntilIdle()

        val initial = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(null, initial.selectedCategory)
        assertEquals(initial.allTrains.size, initial.visibleTrains.size)

        viewModel.selectCategory(TrainCategory.HIGH_SPEED)
        advanceUntilIdle()
        val filtered = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(TrainCategory.HIGH_SPEED, filtered.selectedCategory)
        assertEquals(TrainCategory.HIGH_SPEED.jsonValue, handle.get<String>(CatalogViewModel.KEY_SELECTED_CATEGORY))
        assertTrue(filtered.visibleTrains.isNotEmpty())
        assertTrue(filtered.visibleTrains.all { it.category == TrainCategory.HIGH_SPEED })

        viewModel.selectCategory(null)
        advanceUntilIdle()
        assertEquals(null, handle.get<String>(CatalogViewModel.KEY_SELECTED_CATEGORY))
    }

    @Test
    fun savedStateHandle_restoresFiltersAndSortAfterProcessDeath() = runTest {
        val restoredHandle = SavedStateHandle(
            mapOf(
                CatalogViewModel.KEY_SELECTED_CATEGORY to TrainCategory.S_BAHN.jsonValue,
                CatalogViewModel.KEY_ONLY_UNSPOTTED to true,
                CatalogViewModel.KEY_SEARCH_EXPANDED to true,
                CatalogViewModel.KEY_SEARCH_QUERY to "423",
                CatalogViewModel.KEY_SORT_OPTION to TrainSortOption.NAME.name,
            ),
        )
        val viewModel = createViewModel(savedStateHandle = restoredHandle)
        advanceUntilIdle()

        val ready = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(TrainCategory.S_BAHN, ready.selectedCategory)
        assertTrue(ready.onlyUnspotted)
        assertTrue(ready.isSearchExpanded)
        assertEquals("423", ready.searchQuery)
        assertEquals(TrainSortOption.NAME, ready.sortOption)
        assertTrue(ready.visibleTrains.all { it.category == TrainCategory.S_BAHN })
    }

    @Test
    fun combinedSearchCategoryOnlyUnspottedAndAllFourSortOptions_matchDomainSearch() = runTest {
        val fakeRepo = FakeCatalogSpottingRepository()
        fakeRepo.spottingsFlow.value = listOf(
            spotting("11111111-1111-4111-8111-111111111111", "ice_3neo"),
            spotting("22222222-2222-4222-8222-222222222222", "ice_4"),
            // Altbestand darf Fortschritt/Sichtbarkeit nicht beeinflussen
            spotting("33333333-3333-4333-8333-333333333333", CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID),
        )
        val viewModel = createViewModel(spottingRepository = fakeRepo)
        advanceUntilIdle()

        val baseline = viewModel.uiState.value as CatalogUiState.Ready
        val spottedIds = setOf("ice_3neo", "ice_4")

        for (sortOption in TrainSortOption.entries) {
            viewModel.selectSortOption(sortOption)
            advanceUntilIdle()
            val sorted = viewModel.uiState.value as CatalogUiState.Ready
            val expectedIds = TrainCatalogSearch.filterAndSort(
                activeTrains = baseline.allTrains,
                spottedCatalogIds = spottedIds,
                sortOption = sortOption,
            ).map { it.catalogId }
            assertEquals("Sortierung $sortOption weicht ab", expectedIds, sorted.visibleTrains.map { it.catalogId })
        }

        // Kombinierter Filter: Kategorie + Suche + Fehlt mir + Sortierung
        viewModel.selectCategory(TrainCategory.HIGH_SPEED)
        viewModel.updateSearchQuery("ICE")
        viewModel.toggleOnlyUnspotted()
        viewModel.selectSortOption(TrainSortOption.RARITY)
        advanceUntilIdle()

        val combined = viewModel.uiState.value as CatalogUiState.Ready
        val expectedCombined = TrainCatalogSearch.filterAndSort(
            activeTrains = baseline.allTrains,
            spottedCatalogIds = spottedIds,
            category = TrainCategory.HIGH_SPEED,
            onlyUnspotted = true,
            searchQuery = "ICE",
            sortOption = TrainSortOption.RARITY,
        ).map { it.catalogId }
        assertEquals(expectedCombined, combined.visibleTrains.map { it.catalogId })
        assertFalse(combined.visibleTrains.any { it.catalogId in spottedIds })
    }

    @Test
    fun collectionProgress_isInvariantUnderSearchAndOnlyUnspotted_butTracksCategory() = runTest {
        val fakeRepo = FakeCatalogSpottingRepository()
        fakeRepo.spottingsFlow.value = listOf(
            spotting("11111111-1111-4111-8111-111111111111", "ice_3neo"),
            spotting("22222222-2222-4222-8222-222222222222", "ice_3neo", spottedAtEpochMs = 1_700_000_010_000L),
            spotting("33333333-3333-4333-8333-333333333333", null, isPending = true),
        )
        val viewModel = createViewModel(spottingRepository = fakeRepo)
        advanceUntilIdle()

        val initial = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(1, initial.progress.spottedCount)
        assertEquals(50, initial.progress.totalCount)

        viewModel.updateSearchQuery("ZZZ_KEIN_TREFFER")
        viewModel.toggleOnlyUnspotted()
        advanceUntilIdle()

        val filtered = viewModel.uiState.value as CatalogUiState.Ready
        assertTrue(filtered.visibleItems.isEmpty())
        assertEquals(initial.progress, filtered.progress)

        // Kategorie darf Progress auf die gewählte Kategorie eingrenzen
        viewModel.selectCategory(TrainCategory.HIGH_SPEED)
        advanceUntilIdle()
        val categoryScoped = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(1, categoryScoped.progress.spottedCount)
        assertTrue(categoryScoped.progress.totalCount in 1 until 50)
    }

    @Test
    fun specialCategoryEmptyState_reportsCategoryScopedProgressNotFullCatalog50() = runTest {
        val fakeRepo = FakeCatalogSpottingRepository()
        fakeRepo.spottingsFlow.value = listOf(
            // 2 Fernverkehrs-Züge + 1 Spezialzug entdeckt
            spotting("11111111-1111-4111-8111-111111111111", "ice_3neo"),
            spotting("22222222-2222-4222-8222-222222222222", "ice_1"),
            spotting("33333333-3333-4333-8333-333333333333", "ice_regenbogen"),
        )
        val viewModel = createViewModel(spottingRepository = fakeRepo)
        advanceUntilIdle()

        val allState = viewModel.uiState.value as CatalogUiState.Ready
        val expectedSpecialTotal = allState.allTrains.count { it.category == TrainCategory.SPECIAL }
        assertEquals(6, expectedSpecialTotal)
        assertEquals(3, allState.progress.spottedCount)
        assertEquals(50, allState.progress.totalCount)

        // Spezial + Suche ohne Treffer + „Fehlt mir“ -> Leerzustand muss Kategorie-Fortschritt (1/6) zeigen
        viewModel.selectCategory(TrainCategory.SPECIAL)
        viewModel.toggleOnlyUnspotted()
        viewModel.updateSearchQuery("TGV_KEIN_TREFFER")
        advanceUntilIdle()

        val specialEmpty = viewModel.uiState.value as CatalogUiState.Ready
        assertTrue(specialEmpty.visibleItems.isEmpty())
        assertEquals(TrainCategory.SPECIAL, specialEmpty.selectedCategory)
        assertEquals(1, specialEmpty.progress.spottedCount)
        assertEquals(expectedSpecialTotal, specialEmpty.progress.totalCount)
    }

    @Test
    fun selectViewMode_persistsPreferenceWithoutRequeryingSpottingRepository() = runTest {
        val fakeRepo = FakeCatalogSpottingRepository()
        val prefs = InMemoryTrainDexPreferencesStore()
        val viewModel = createViewModel(spottingRepository = fakeRepo, preferencesStore = prefs)
        advanceUntilIdle()

        val initialSpottingsSubs = fakeRepo.spottingsSubscriptions.get()
        val initialTrainSubs = fakeRepo.trainStatesSubscriptions.get()
        val initialSpottingsEmissions = fakeRepo.spottingsEmissions.get()
        val initialTrainEmissions = fakeRepo.trainStatesEmissions.get()

        viewModel.selectViewMode(TrainDexViewMode.TICKET_LIST)
        advanceUntilIdle()

        val listState = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(TrainDexViewMode.TICKET_LIST, listState.viewMode)
        assertEquals(TrainDexViewMode.TICKET_LIST, prefs.getViewMode())

        viewModel.selectViewMode(TrainDexViewMode.GRID)
        advanceUntilIdle()

        val gridState = viewModel.uiState.value as CatalogUiState.Ready
        assertEquals(TrainDexViewMode.GRID, gridState.viewMode)
        assertEquals(TrainDexViewMode.GRID, prefs.getViewMode())

        assertEquals(initialSpottingsSubs, fakeRepo.spottingsSubscriptions.get())
        assertEquals(initialTrainSubs, fakeRepo.trainStatesSubscriptions.get())
        assertEquals(initialSpottingsEmissions, fakeRepo.spottingsEmissions.get())
        assertEquals(initialTrainEmissions, fakeRepo.trainStatesEmissions.get())
    }

    @Test
    fun resetFilters_clearsCategoryOnlyUnspottedAndSearch_whilePreservingSortAndViewMode() = runTest {
        val prefs = InMemoryTrainDexPreferencesStore(initialViewMode = TrainDexViewMode.TICKET_LIST)
        val viewModel = createViewModel(preferencesStore = prefs)
        advanceUntilIdle()

        viewModel.selectCategory(TrainCategory.REGIONAL)
        viewModel.toggleOnlyUnspotted()
        viewModel.setSearchExpanded(true)
        viewModel.updateSearchQuery("nicht_existent")
        viewModel.selectSortOption(TrainSortOption.NAME)
        advanceUntilIdle()

        val filtered = viewModel.uiState.value as CatalogUiState.Ready
        assertTrue(filtered.hasActiveFilters)
        assertTrue(filtered.visibleItems.isEmpty())

        viewModel.resetFilters()
        advanceUntilIdle()

        val reset = viewModel.uiState.value as CatalogUiState.Ready
        assertFalse(reset.hasActiveFilters)
        assertEquals(null, reset.selectedCategory)
        assertFalse(reset.onlyUnspotted)
        assertFalse(reset.isSearchExpanded)
        assertEquals("", reset.searchQuery)
        assertEquals(50, reset.visibleItems.size)
        assertEquals(TrainSortOption.NAME, reset.sortOption)
        assertEquals(TrainDexViewMode.TICKET_LIST, reset.viewMode)
    }

    @Test
    fun liveUpdatesFromSpottingRepository_updateItemCountsAndProgress() = runTest {
        val fakeRepo = FakeCatalogSpottingRepository()
        val viewModel = createViewModel(spottingRepository = fakeRepo)
        advanceUntilIdle()

        val before = viewModel.uiState.value as CatalogUiState.Ready
        val targetBefore = before.visibleItems.firstOrNull { it.catalogId == "ice_3neo" }
        assertNotNull(targetBefore)
        assertFalse(targetBefore!!.isSpotted)
        assertEquals(0, targetBefore.spotCount)

        fakeRepo.spottingsFlow.value = listOf(
            spotting("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", "ice_3neo", 1_700_000_000_000L),
            spotting("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb", "ice_3neo", 1_700_000_060_000L),
        )
        advanceUntilIdle()

        val after = viewModel.uiState.value as CatalogUiState.Ready
        val targetAfter = after.visibleItems.first { it.catalogId == "ice_3neo" }
        assertTrue(targetAfter.isSpotted)
        assertEquals(2, targetAfter.spotCount)
        assertEquals(1, after.progress.spottedCount)
    }
}
