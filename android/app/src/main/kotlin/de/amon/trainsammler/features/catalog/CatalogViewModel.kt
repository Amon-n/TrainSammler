package de.amon.trainsammler.features.catalog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import de.amon.trainsammler.data.preferences.TrainDexPreferencesContract
import de.amon.trainsammler.data.preferences.TrainDexViewMode
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.search.TrainCatalogSearch
import de.amon.trainsammler.domain.search.TrainSortOption
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import de.amon.trainsammler.domain.stats.CollectionProgress
import de.amon.trainsammler.domain.stats.CollectionProgressCalculator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TrainDexItemUiModel(
    val train: CatalogTrain,
    val isSpotted: Boolean,
    val spotCount: Int,
    val coverSource: TrainCoverSource,
) {
    val catalogId: String
        get() = train.catalogId
}

sealed interface CatalogUiState {
    data object Loading : CatalogUiState

    data class Ready(
        val allTrains: List<CatalogTrain>,
        val summary: SharedResourceSummary,
        val progress: CollectionProgress,
        val visibleItems: List<TrainDexItemUiModel>,
        val selectedCategory: TrainCategory? = null,
        val onlyUnspotted: Boolean = false,
        val isSearchExpanded: Boolean = false,
        val searchQuery: String = "",
        val sortOption: TrainSortOption = TrainSortOption.SERIES,
        val viewMode: TrainDexViewMode = TrainDexViewMode.GRID,
    ) : CatalogUiState {
        val visibleTrains: List<CatalogTrain>
            get() = visibleItems.map { it.train }

        val hasActiveFilters: Boolean
            get() = selectedCategory != null || onlyUnspotted || searchQuery.isNotBlank()
    }

    data class Error(val message: String) : CatalogUiState
}

private data class CatalogFilterState(
    val selectedCategory: TrainCategory? = null,
    val onlyUnspotted: Boolean = false,
    val isSearchExpanded: Boolean = false,
    val searchQuery: String = "",
    val sortOption: TrainSortOption = TrainSortOption.SERIES,
)

private data class CatalogBaseData(
    val snapshot: CatalogSnapshot,
    val activeTrains: List<CatalogTrain>,
    val spottedCatalogIds: Set<String>,
    val itemByCatalogId: Map<String, TrainDexItemUiModel>,
)

class CatalogViewModel(
    private val catalogRepository: SharedCatalogRepository,
    private val spottingRepository: SpottingRepositoryContract,
    private val trainDexPreferencesStore: TrainDexPreferencesContract,
    private val photoFileStore: PhotoFileStore,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val filterState = MutableStateFlow(restoreFilterState(savedStateHandle))
    private val catalogSnapshotState = MutableStateFlow<Result<CatalogSnapshot>?>(null)

    private val _uiState = MutableStateFlow<CatalogUiState>(CatalogUiState.Loading)
    val uiState: StateFlow<CatalogUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        observeCatalogState()
        loadCatalog()
    }

    fun selectCategory(category: TrainCategory?) {
        savedStateHandle[KEY_SELECTED_CATEGORY] = category?.jsonValue
        filterState.update { it.copy(selectedCategory = category) }
    }

    fun toggleOnlyUnspotted() {
        filterState.update { current ->
            val next = !current.onlyUnspotted
            savedStateHandle[KEY_ONLY_UNSPOTTED] = next
            current.copy(onlyUnspotted = next)
        }
    }

    fun setSearchExpanded(expanded: Boolean) {
        savedStateHandle[KEY_SEARCH_EXPANDED] = expanded
        filterState.update { it.copy(isSearchExpanded = expanded) }
    }

    fun updateSearchQuery(query: String) {
        savedStateHandle[KEY_SEARCH_QUERY] = query
        filterState.update { it.copy(searchQuery = query) }
    }

    fun selectSortOption(option: TrainSortOption) {
        savedStateHandle[KEY_SORT_OPTION] = option.name
        filterState.update { it.copy(sortOption = option) }
    }

    fun selectViewMode(mode: TrainDexViewMode) {
        viewModelScope.launch {
            trainDexPreferencesStore.setViewMode(mode)
        }
    }

    fun resetFilters() {
        savedStateHandle[KEY_SELECTED_CATEGORY] = null
        savedStateHandle[KEY_ONLY_UNSPOTTED] = false
        savedStateHandle[KEY_SEARCH_EXPANDED] = false
        savedStateHandle[KEY_SEARCH_QUERY] = ""
        filterState.update { current ->
            current.copy(
                selectedCategory = null,
                onlyUnspotted = false,
                isSearchExpanded = false,
                searchQuery = "",
            )
        }
    }

    fun retry() {
        _uiState.value = CatalogUiState.Loading
        loadCatalog()
    }

    private fun loadCatalog() {
        loadJob?.cancel()
        catalogSnapshotState.value = null
        loadJob = viewModelScope.launch {
            try {
                val snapshot = catalogRepository.loadCatalogSnapshot()
                catalogSnapshotState.value = Result.success(snapshot)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                catalogSnapshotState.value = Result.failure(error)
            }
        }
    }

    private fun observeCatalogState() {
        val baseDataFlow = combine(
            catalogSnapshotState,
            spottingRepository.observeAllSpottings().distinctUntilChanged(),
            spottingRepository.observeTrainStates().distinctUntilChanged(),
        ) { snapshotResult, spottings, trainStates ->
            buildBaseData(snapshotResult, spottings, trainStates)
        }.flowOn(ioDispatcher)

        val viewModeFlow = trainDexPreferencesStore.observeViewMode().distinctUntilChanged()

        viewModelScope.launch {
            combine(
                baseDataFlow,
                filterState,
                viewModeFlow,
            ) { baseResult, filters, viewMode ->
                mapToUiState(baseResult, filters, viewMode)
            }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(
                        CatalogUiState.Error(
                            error.message ?: "Katalogdaten konnten nicht geladen werden.",
                        ),
                    )
                }
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    private fun buildBaseData(
        snapshotResult: Result<CatalogSnapshot>?,
        spottings: List<SpottingRecord>,
        trainStates: List<PersistedTrainState>,
    ): Result<CatalogBaseData>? {
        val result = snapshotResult ?: return null
        return result.map { snapshot ->
            val legacyId = snapshot.legacy423430CatalogId
            val activeTrains = snapshot.trains.filter { it.catalogId != legacyId }
            val stateByCatalogId = trainStates.associateBy { it.catalogId }
            val spottingsByCatalogId = spottings
                .filter { !it.isUnidentified && it.trainCatalogId != null && it.trainCatalogId != legacyId }
                .groupBy { it.trainCatalogId!! }

            val itemByCatalogId = activeTrains.associate { train ->
                val spottingsForTrain = spottingsByCatalogId[train.catalogId].orEmpty()
                val persistedState = stateByCatalogId[train.catalogId]
                val coverSource = TrainCoverResolver.resolveCover(
                    train = train,
                    persistedState = persistedState,
                    spottingsForTrain = spottingsForTrain,
                    photoFileStore = photoFileStore,
                )
                train.catalogId to TrainDexItemUiModel(
                    train = train,
                    isSpotted = spottingsForTrain.isNotEmpty(),
                    spotCount = spottingsForTrain.size,
                    coverSource = coverSource,
                )
            }

            CatalogBaseData(
                snapshot = snapshot,
                activeTrains = activeTrains,
                spottedCatalogIds = spottingsByCatalogId.keys,
                itemByCatalogId = itemByCatalogId,
            )
        }
    }

    private fun mapToUiState(
        baseResult: Result<CatalogBaseData>?,
        filters: CatalogFilterState,
        viewMode: TrainDexViewMode,
    ): CatalogUiState {
        val result = baseResult ?: return CatalogUiState.Loading
        val base = result.getOrElse { error ->
            return CatalogUiState.Error(
                error.message ?: "Katalog konnte nicht aus shared/ geladen werden.",
            )
        }

        val legacyId = base.snapshot.legacy423430CatalogId
        // Suche und „Fehlt mir“ beeinflussen den Fortschritt bewusst nicht.
        val progress = CollectionProgressCalculator.calculate(
            activeTrains = base.activeTrains,
            spottedCatalogIds = base.spottedCatalogIds,
            category = filters.selectedCategory,
            legacy423430CatalogId = legacyId,
        )

        val filteredTrains = TrainCatalogSearch.filterAndSort(
            activeTrains = base.activeTrains,
            spottedCatalogIds = base.spottedCatalogIds,
            category = filters.selectedCategory,
            onlyUnspotted = filters.onlyUnspotted,
            searchQuery = filters.searchQuery,
            sortOption = filters.sortOption,
            legacy423430CatalogId = legacyId,
        )

        val visibleItems = filteredTrains.mapNotNull { train ->
            base.itemByCatalogId[train.catalogId]
        }

        return CatalogUiState.Ready(
            allTrains = base.activeTrains,
            summary = base.snapshot.summary,
            progress = progress,
            visibleItems = visibleItems,
            selectedCategory = filters.selectedCategory,
            onlyUnspotted = filters.onlyUnspotted,
            isSearchExpanded = filters.isSearchExpanded,
            searchQuery = filters.searchQuery,
            sortOption = filters.sortOption,
            viewMode = viewMode,
        )
    }

    private fun restoreFilterState(handle: SavedStateHandle): CatalogFilterState {
        val selectedCategory = handle.get<String>(KEY_SELECTED_CATEGORY)
            ?.let { stored -> TrainCategory.entries.firstOrNull { it.jsonValue == stored } }
        val onlyUnspotted = handle.get<Boolean>(KEY_ONLY_UNSPOTTED) ?: false
        val isSearchExpanded = handle.get<Boolean>(KEY_SEARCH_EXPANDED) ?: false
        val searchQuery = handle.get<String>(KEY_SEARCH_QUERY) ?: ""
        val sortOption = handle.get<String>(KEY_SORT_OPTION)
            ?.let { stored -> TrainSortOption.entries.firstOrNull { it.name == stored } }
            ?: TrainSortOption.SERIES
        return CatalogFilterState(
            selectedCategory = selectedCategory,
            onlyUnspotted = onlyUnspotted,
            isSearchExpanded = isSearchExpanded,
            searchQuery = searchQuery,
            sortOption = sortOption,
        )
    }

    companion object {
        const val KEY_SELECTED_CATEGORY = "selected_category"
        const val KEY_ONLY_UNSPOTTED = "only_unspotted"
        const val KEY_SEARCH_EXPANDED = "search_expanded"
        const val KEY_SEARCH_QUERY = "search_query"
        const val KEY_SORT_OPTION = "sort_option"

        fun factory(
            catalogRepository: SharedCatalogRepository,
            spottingRepository: SpottingRepositoryContract,
            trainDexPreferencesStore: TrainDexPreferencesContract,
            photoFileStore: PhotoFileStore,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(
                    modelClass: Class<T>,
                    extras: CreationExtras,
                ): T {
                    require(modelClass.isAssignableFrom(CatalogViewModel::class.java)) {
                        "Unbekannte ViewModel-Klasse: ${modelClass.name}"
                    }
                    return CatalogViewModel(
                        catalogRepository = catalogRepository,
                        spottingRepository = spottingRepository,
                        trainDexPreferencesStore = trainDexPreferencesStore,
                        photoFileStore = photoFileStore,
                        savedStateHandle = extras.createSavedStateHandle(),
                    ) as T
                }
            }
    }
}
