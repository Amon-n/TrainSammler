package de.amon.trainsammler.features.logbook

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.search.TrainCatalogSearch
import de.amon.trainsammler.domain.spotting.IdentifySpottingRequest
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.SpottingError
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.domain.spotting.TzNormalizer
import de.amon.trainsammler.domain.spotting.UuidNormalizer
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class LogbookInteractionState(
    val selectedFilter: LogbookFilter = LogbookFilter.ALL,
    val searchQuery: String = "",
    val isSearchExpanded: Boolean = false,
    val identifyingSpottingId: String? = null,
    val isIdentifying: Boolean = false,
    val toastBanner: LogbookToastBanner? = null,
    val errorMessage: String? = null,
)

private data class LogbookDataPayload(
    val entries: List<LogbookEntryItem>,
    val activeTrains: List<CatalogTrain>,
    val legacyCatalogId: String,
    val totalCount: Int,
    val unidentifiedCount: Int,
    val legacyCount: Int,
)

private data class PhotoValidationCacheEntry(
    val lastModifiedMs: Long,
    val lengthBytes: Long,
    val validFile: File?,
)

@OptIn(ExperimentalCoroutinesApi::class)
class LogbookViewModel(
    private val catalogRepository: SharedCatalogRepository,
    private val spottingRepository: SpottingRepositoryContract,
    private val photoFileStore: PhotoFileStore,
    private val gamificationRulesProvider: suspend () -> GamificationRulesDto,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val todayProvider: () -> LocalDate = { LocalDate.now(zoneId) },
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val reloadTrigger = MutableStateFlow(0)
    private val interactionState = MutableStateFlow(buildInitialInteractionState())
    private val identifyInFlight = AtomicBoolean(false)
    private val toastSequence = AtomicLong(1L)

    // Thread-sicherer Metadaten-Cache verhindert wiederholte 3-Byte-Datei-Reads beim Filtern/Tippen (1.000+ Einträge).
    private val photoValidationCache = ConcurrentHashMap<String, PhotoValidationCacheEntry>()

    @Volatile
    private var legacyCatalogId: String = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID

    private val _uiState = MutableStateFlow<LogbookUiState>(LogbookUiState.Loading)
    val uiState: StateFlow<LogbookUiState> = _uiState.asStateFlow()

    init {
        observeLogbook()
    }

    private fun buildInitialInteractionState(): LogbookInteractionState {
        val filterName = savedStateHandle.get<String>(KEY_SELECTED_FILTER)
        val restoredFilter = filterName?.let { name ->
            LogbookFilter.entries.firstOrNull { it.name == name }
        } ?: LogbookFilter.ALL
        val restoredQuery = savedStateHandle.get<String>(KEY_SEARCH_QUERY).orEmpty()
        val restoredExpanded = savedStateHandle.get<Boolean>(KEY_SEARCH_EXPANDED) == true ||
            restoredQuery.isNotEmpty()
        return LogbookInteractionState(
            selectedFilter = restoredFilter,
            searchQuery = restoredQuery,
            isSearchExpanded = restoredExpanded,
        )
    }

    fun retry() {
        reloadTrigger.update { it + 1 }
    }

    fun selectFilter(filter: LogbookFilter) {
        savedStateHandle[KEY_SELECTED_FILTER] = filter.name
        interactionState.update { it.copy(selectedFilter = filter) }
    }

    fun setSearchExpanded(expanded: Boolean) {
        savedStateHandle[KEY_SEARCH_EXPANDED] = expanded
        if (!expanded) {
            savedStateHandle[KEY_SEARCH_QUERY] = ""
        }
        interactionState.update { current ->
            if (expanded) {
                current.copy(isSearchExpanded = true)
            } else {
                current.copy(isSearchExpanded = false, searchQuery = "")
            }
        }
    }

    fun updateSearchQuery(query: String) {
        savedStateHandle[KEY_SEARCH_QUERY] = query
        interactionState.update { it.copy(searchQuery = query) }
    }

    fun resetFilters() {
        savedStateHandle[KEY_SELECTED_FILTER] = LogbookFilter.ALL.name
        savedStateHandle[KEY_SEARCH_QUERY] = ""
        savedStateHandle[KEY_SEARCH_EXPANDED] = false
        interactionState.update {
            it.copy(
                selectedFilter = LogbookFilter.ALL,
                searchQuery = "",
                isSearchExpanded = false,
            )
        }
    }

    fun requestIdentify(spottingId: String) {
        val current = _uiState.value as? LogbookUiState.Ready ?: return
        val entryExists = current.sections.any { section ->
            section.entries.any { it.id == spottingId && it.needsIdentification }
        }
        if (!entryExists && current.totalCount > 0) {
            // Erlaube das Öffnen nur für offene oder Altbestand-Sichtungen.
            return
        }
        interactionState.update {
            it.copy(
                identifyingSpottingId = spottingId,
                errorMessage = null,
            )
        }
    }

    fun dismissIdentifyPicker() {
        if (interactionState.value.isIdentifying) return
        interactionState.update { it.copy(identifyingSpottingId = null) }
    }

    fun identifySpotting(spottingId: String, targetTrain: CatalogTrain) {
        if (!identifyInFlight.compareAndSet(false, true)) return

        if (targetTrain.catalogId == legacyCatalogId ||
            targetTrain.catalogId == CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID
        ) {
            identifyInFlight.set(false)
            interactionState.update {
                it.copy(
                    errorMessage = "Der Altbestand-Platzhalter (BR 423 / 430) kann nicht als Ziel ausgewählt werden.",
                )
            }
            return
        }

        interactionState.update {
            it.copy(
                isIdentifying = true,
                errorMessage = null,
            )
        }

        viewModelScope.launch(ioDispatcher) {
            try {
                val reward = spottingRepository.identifySpotting(
                    IdentifySpottingRequest(
                        spottingId = spottingId,
                        targetTrainCatalogId = targetTrain.catalogId,
                    ),
                )

                val toast = when {
                    reward.isFirstCatch -> LogbookToastBanner(
                        id = toastSequence.getAndIncrement(),
                        title = "Erstfund: ${targetTrain.seriesCode}",
                        subtitle = "+${reward.earnedPoints} XP (inkl. 2× Erstfund-Bonus)",
                        badge = "ERSTFUND",
                        isFirstCatch = true,
                    )

                    reward.isNewTzUnit -> LogbookToastBanner(
                        id = toastSequence.getAndIncrement(),
                        title = "Zugeordnet: ${targetTrain.seriesCode}",
                        subtitle = "+${reward.earnedPoints} XP gutgeschrieben.",
                        badge = "+TZ-BONUS",
                        isFirstCatch = false,
                    )

                    else -> LogbookToastBanner(
                        id = toastSequence.getAndIncrement(),
                        title = "Zugeordnet: ${targetTrain.seriesCode}",
                        subtitle = "+${reward.earnedPoints} XP gutgeschrieben.",
                        badge = null,
                        isFirstCatch = false,
                    )
                }

                interactionState.update {
                    it.copy(
                        isIdentifying = false,
                        identifyingSpottingId = null,
                        toastBanner = toast,
                        errorMessage = null,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: SpottingError) {
                interactionState.update {
                    it.copy(
                        isIdentifying = false,
                        identifyingSpottingId = null,
                        errorMessage = error.message,
                    )
                }
            } catch (error: Exception) {
                interactionState.update {
                    it.copy(
                        isIdentifying = false,
                        identifyingSpottingId = null,
                        errorMessage = error.message ?: "Die Sichtung konnte nicht zugeordnet werden.",
                    )
                }
            } finally {
                identifyInFlight.set(false)
            }
        }
    }

    fun dismissToast() {
        interactionState.update { it.copy(toastBanner = null) }
    }

    fun dismissError() {
        interactionState.update { it.copy(errorMessage = null) }
    }

    private fun observeLogbook() {
        viewModelScope.launch {
            reloadTrigger
                .flatMapLatest { buildLogbookFlow() }
                .collect { state -> _uiState.value = state }
        }
    }

    private fun buildLogbookFlow() = flow {
        emit(LogbookUiState.Loading)

        val snapshot: CatalogSnapshot
        val rules: GamificationRulesDto
        try {
            snapshot = catalogRepository.loadCatalogSnapshot()
            rules = gamificationRulesProvider()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            emit(
                LogbookUiState.Error(
                    e.message ?: "Das Logbuch konnte nicht geladen werden.",
                ),
            )
            return@flow
        }

        legacyCatalogId = snapshot.legacy423430CatalogId
        val activeTrains = snapshot.trains.filter { train ->
            train.catalogId != snapshot.legacy423430CatalogId &&
                train.catalogId != CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID
        }
        val trainsByCatalogId = activeTrains.associateBy { it.catalogId }
        val rarityByCatalogId = activeTrains.associate { it.catalogId to it.rarity }

        val dataFlow = combine(
            spottingRepository.observeAllSpottings(),
            spottingRepository.observeTrainStates(),
        ) { spottings, trainStates ->
            spottings to trainStates
        }.map { (spottings, trainStates) ->
            withContext(ioDispatcher) {
                buildDataPayload(
                    spottings = spottings,
                    trainStates = trainStates,
                    snapshot = snapshot,
                    activeTrains = activeTrains,
                    trainsByCatalogId = trainsByCatalogId,
                    rarityByCatalogId = rarityByCatalogId,
                    rules = rules,
                )
            }
        }

        combine(dataFlow, interactionState) { payload, interaction ->
            buildReadyState(payload, interaction)
        }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(
                    LogbookUiState.Error(
                        error.message ?: "Sichtungen konnten nicht geladen werden.",
                    ),
                )
            }
            .collect { state ->
                emit(state)
            }
    }.flowOn(ioDispatcher)

    private fun buildDataPayload(
        spottings: List<SpottingRecord>,
        trainStates: List<PersistedTrainState>,
        snapshot: CatalogSnapshot,
        activeTrains: List<CatalogTrain>,
        trainsByCatalogId: Map<String, CatalogTrain>,
        rarityByCatalogId: Map<String, de.amon.trainsammler.domain.model.RarityTier>,
        rules: GamificationRulesDto,
    ): LogbookDataPayload {
        val stateByCatalogId = trainStates.associateBy { it.catalogId }
        val pointsById = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = spottings,
            rarityByCatalogId = rarityByCatalogId,
            rules = rules,
        )

        val referencedPhotoNames = spottings.mapNotNullTo(HashSet()) { it.photoFileName }
        photoValidationCache.keys.removeIf { it !in referencedPhotoNames }

        val sortedSpottings = spottings.sortedWith(LOGBOOK_NEWEST_FIRST_COMPARATOR)
        var unidentifiedCount = 0
        var legacyCount = 0

        val entries = sortedSpottings.map { spot ->
            val idKey = canonicalKey(spot.id)
            val catalogId = spot.trainCatalogId
            val persistedTrain = catalogId?.let { stateByCatalogId[it] }
            val catalogTrain = catalogId?.let { trainsByCatalogId[it] }

            val isLegacyAmbiguous = spot.isLegacyAmbiguousSeries(stateByCatalogId) ||
                catalogId == snapshot.legacy423430CatalogId ||
                catalogId == CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID

            val status = when {
                spot.isUnidentified -> LogbookEntryStatus.UNIDENTIFIED
                spot.isLegacyUnlinked -> LogbookEntryStatus.LEGACY_UNLINKED
                isLegacyAmbiguous -> LogbookEntryStatus.LEGACY_AMBIGUOUS
                catalogTrain != null -> LogbookEntryStatus.REGULAR
                else -> LogbookEntryStatus.LEGACY_UNLINKED
            }

            if (status == LogbookEntryStatus.UNIDENTIFIED) {
                unidentifiedCount += 1
            } else if (status == LogbookEntryStatus.LEGACY_AMBIGUOUS ||
                status == LogbookEntryStatus.LEGACY_UNLINKED
            ) {
                legacyCount += 1
            }

            val validPhotoFile = resolveCachedValidPhotoFile(spot.photoFileName)
            val hasMissingOrInvalidPhoto = spot.hasPhoto && validPhotoFile == null
            val coverId = UuidNormalizer.normalizeOrNull(persistedTrain?.customCoverSpottingId)
            val isCustomCover = status == LogbookEntryStatus.REGULAR &&
                validPhotoFile != null &&
                coverId != null &&
                UuidNormalizer.normalizeOrNull(spot.id) == coverId

            val title = when (status) {
                LogbookEntryStatus.UNIDENTIFIED -> "Unbestimmt"
                LogbookEntryStatus.LEGACY_AMBIGUOUS ->
                    snapshot.legacyPlaceholder?.seriesCode
                        ?: CatalogSnapshot.LEGACY_423_430_SERIES_CODE

                LogbookEntryStatus.LEGACY_UNLINKED ->
                    persistedTrain?.commercialName?.takeIf { it.isNotBlank() } ?: "Altsichtung"

                LogbookEntryStatus.REGULAR -> catalogTrain?.displayTitle ?: "Unbekannte Baureihe"
            }

            val seriesCode = when (status) {
                LogbookEntryStatus.UNIDENTIFIED -> null
                LogbookEntryStatus.LEGACY_AMBIGUOUS ->
                    snapshot.legacyPlaceholder?.seriesCode
                        ?: CatalogSnapshot.LEGACY_423_430_SERIES_CODE

                LogbookEntryStatus.LEGACY_UNLINKED ->
                    persistedTrain?.seriesCode?.takeIf { it.isNotBlank() }

                LogbookEntryStatus.REGULAR -> catalogTrain?.seriesCode
            }

            LogbookEntryItem(
                id = spot.id,
                trainCatalogId = catalogId,
                train = catalogTrain,
                status = status,
                title = title,
                seriesCode = seriesCode,
                rarity = catalogTrain?.rarity,
                category = catalogTrain?.category,
                spottedAtEpochMs = spot.spottedAtEpochMs,
                dayKey = LogbookDateFormatter.toLocalDate(spot.spottedAtEpochMs, zoneId),
                stationOrLocationName = TzNormalizer.normalizeOptionalText(spot.stationOrLocationName),
                latitude = spot.latitude,
                longitude = spot.longitude,
                normalizedTz = TzNormalizer.normalize(spot.tzNumber),
                rawTzNumber = TzNormalizer.normalizeOptionalText(spot.tzNumber),
                notes = TzNormalizer.normalizeOptionalText(spot.notes),
                photoFile = validPhotoFile,
                hasMissingOrInvalidPhoto = hasMissingOrInvalidPhoto,
                earnedXp = pointsById[idKey] ?: 0,
                isCustomCover = isCustomCover,
            )
        }

        return LogbookDataPayload(
            entries = entries,
            activeTrains = activeTrains,
            legacyCatalogId = snapshot.legacy423430CatalogId,
            totalCount = entries.size,
            unidentifiedCount = unidentifiedCount,
            legacyCount = legacyCount,
        )
    }

    private fun buildReadyState(
        payload: LogbookDataPayload,
        interaction: LogbookInteractionState,
    ): LogbookUiState.Ready {
        val trimmedQuery = interaction.searchQuery.trim()
        val queryTokens = if (trimmedQuery.isEmpty()) {
            emptyList()
        } else {
            trimmedQuery
                .split(Regex("\\s+"))
                .map(TrainCatalogSearch::fold)
                .filter { it.isNotEmpty() }
        }

        val effectiveFilter = if (
            interaction.selectedFilter == LogbookFilter.LEGACY && payload.legacyCount == 0
        ) {
            LogbookFilter.ALL
        } else {
            interaction.selectedFilter
        }

        val filtered = payload.entries.filter { entry ->
            val matchesFilter = when (effectiveFilter) {
                LogbookFilter.ALL -> true
                LogbookFilter.UNIDENTIFIED -> entry.status == LogbookEntryStatus.UNIDENTIFIED
                LogbookFilter.LEGACY ->
                    entry.status == LogbookEntryStatus.LEGACY_AMBIGUOUS ||
                        entry.status == LogbookEntryStatus.LEGACY_UNLINKED
            }
            if (!matchesFilter) return@filter false
            if (queryTokens.isEmpty()) return@filter true
            matchesSearch(entry, trimmedQuery, queryTokens)
        }

        val today = todayProvider()
        val sections = buildList {
            var currentDate: LocalDate? = null
            var bucket = mutableListOf<LogbookEntryItem>()

            for (entry in filtered) {
                if (currentDate != null && entry.dayKey != currentDate) {
                    add(
                        LogbookDaySection(
                            key = currentDate.toString(),
                            date = currentDate,
                            label = LogbookDateFormatter.formatDayHeader(currentDate, today),
                            entries = bucket,
                        ),
                    )
                    bucket = mutableListOf()
                }
                currentDate = entry.dayKey
                bucket.add(entry)
            }

            if (currentDate != null && bucket.isNotEmpty()) {
                add(
                    LogbookDaySection(
                        key = currentDate.toString(),
                        date = currentDate,
                        label = LogbookDateFormatter.formatDayHeader(currentDate, today),
                        entries = bucket,
                    ),
                )
            }
        }

        return LogbookUiState.Ready(
            sections = sections,
            activeTrains = payload.activeTrains,
            totalCount = payload.totalCount,
            unidentifiedCount = payload.unidentifiedCount,
            legacyCount = payload.legacyCount,
            selectedFilter = effectiveFilter,
            searchQuery = interaction.searchQuery,
            isSearchExpanded = interaction.isSearchExpanded,
            isIdentifying = interaction.isIdentifying,
            identifyingSpottingId = interaction.identifyingSpottingId,
            toastBanner = interaction.toastBanner,
            errorMessage = interaction.errorMessage,
        )
    }

    private fun matchesSearch(
        entry: LogbookEntryItem,
        rawQuery: String,
        foldedTokens: List<String>,
    ): Boolean {
        if (entry.train != null && TrainCatalogSearch.matches(entry.train, rawQuery)) {
            return true
        }

        val searchableParts = buildList {
            add(entry.title)
            entry.seriesCode?.let(::add)
            entry.stationOrLocationName?.let(::add)
            entry.normalizedTz?.let {
                add(it)
                add("tz $it")
            }
            entry.rawTzNumber?.let(::add)
            entry.notes?.let(::add)
            entry.train?.let { train ->
                add(train.seriesCode)
                add(train.commercialName)
                add(train.displayTitle)
                train.designation?.let(::add)
                add(train.category.displayName)
                add(train.category.shortLabel)
                addAll(train.operators)
                addAll(train.regions)
                addAll(train.searchKeywords)
            }
            if (entry.status == LogbookEntryStatus.UNIDENTIFIED) {
                add("unbestimmt")
                add("offen")
                add("später")
            }
            if (entry.status == LogbookEntryStatus.LEGACY_AMBIGUOUS ||
                entry.status == LogbookEntryStatus.LEGACY_UNLINKED
            ) {
                add("altbestand")
                add("legacy")
                if (entry.status == LogbookEntryStatus.LEGACY_AMBIGUOUS) {
                    add("423")
                    add("430")
                    add("br 423")
                    add("br 430")
                    add("s-bahn")
                }
            }
        }

        val haystack = TrainCatalogSearch.fold(searchableParts.joinToString(separator = " "))
        return foldedTokens.all { token -> haystack.contains(token) }
    }

    private fun resolveCachedValidPhotoFile(fileName: String?): File? {
        if (fileName.isNullOrBlank()) return null
        val file = try {
            photoFileStore.photoFile(fileName)
        } catch (_: IllegalArgumentException) {
            return null
        }

        if (!file.isFile) {
            photoValidationCache[fileName] = PhotoValidationCacheEntry(-1L, -1L, null)
            return null
        }

        val lastModified = file.lastModified()
        val length = file.length()
        val cached = photoValidationCache[fileName]
        if (cached != null && cached.lastModifiedMs == lastModified && cached.lengthBytes == length) {
            return cached.validFile
        }

        val validated = SpottingPhotoFileValidator.resolveValidPhotoFile(fileName, photoFileStore)
        photoValidationCache[fileName] = PhotoValidationCacheEntry(lastModified, length, validated)
        return validated
    }

    private fun canonicalKey(id: String): String =
        UuidNormalizer.normalizeOrNull(id) ?: id.trim().lowercase(Locale.ROOT)

    companion object {
        private const val KEY_SELECTED_FILTER = "logbook_selected_filter"
        private const val KEY_SEARCH_QUERY = "logbook_search_query"
        private const val KEY_SEARCH_EXPANDED = "logbook_search_expanded"

        /**
         * Neueste Sichtungen zuerst: `spottedAtEpochMs` absteigend,
         * bei identischem Zeitstempel deterministisch nach kanonischer Kleinbuchstaben-UUID aufsteigend.
         */
        val LOGBOOK_NEWEST_FIRST_COMPARATOR: Comparator<SpottingRecord> = Comparator { a, b ->
            val timeCmp = b.spottedAtEpochMs.compareTo(a.spottedAtEpochMs)
            if (timeCmp != 0) {
                timeCmp
            } else {
                val keyA = UuidNormalizer.normalizeOrNull(a.id) ?: a.id.trim().lowercase(Locale.ROOT)
                val keyB = UuidNormalizer.normalizeOrNull(b.id) ?: b.id.trim().lowercase(Locale.ROOT)
                keyA.compareTo(keyB)
            }
        }

        fun factory(
            catalogRepository: SharedCatalogRepository,
            spottingRepository: SpottingRepositoryContract,
            photoFileStore: PhotoFileStore,
            gamificationRulesProvider: suspend () -> GamificationRulesDto,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(
                modelClass: Class<T>,
                extras: CreationExtras,
            ): T {
                require(modelClass.isAssignableFrom(LogbookViewModel::class.java)) {
                    "Unbekannte ViewModel-Klasse: ${modelClass.name}"
                }
                return LogbookViewModel(
                    catalogRepository = catalogRepository,
                    spottingRepository = spottingRepository,
                    photoFileStore = photoFileStore,
                    gamificationRulesProvider = gamificationRulesProvider,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
