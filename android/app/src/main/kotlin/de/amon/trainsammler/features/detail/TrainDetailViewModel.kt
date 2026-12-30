package de.amon.trainsammler.features.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.TrainPhoto
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.domain.spotting.TzNormalizer
import de.amon.trainsammler.domain.spotting.UuidNormalizer
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.Locale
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface DetailGalleryItem {
    val id: String

    data class UserPhoto(
        val spottingId: String,
        val file: File,
        val station: String?,
        val spottedAtEpochMs: Long,
        val isCustomCover: Boolean,
    ) : DetailGalleryItem {
        override val id: String = "user_$spottingId"
    }

    data class CatalogPhoto(
        val photo: TrainPhoto,
    ) : DetailGalleryItem {
        override val id: String = "cat_${photo.assetName}"
    }
}

data class DetailSpottingItem(
    val id: String,
    val spottedAtEpochMs: Long,
    val stationOrLocationName: String?,
    val normalizedTz: String?,
    val notes: String?,
    val earnedXp: Int,
    val photoFile: File?,
    val isCustomCover: Boolean,
)

sealed interface TrainDetailUiState {
    data object Loading : TrainDetailUiState

    data class Ready(
        val train: CatalogTrain,
        val galleryItems: List<DetailGalleryItem>,
        val isSpotted: Boolean,
        val spotCount: Int,
        val uniqueTzUnits: List<String>,
        val spottings: List<DetailSpottingItem>,
        val customCoverSpottingId: String?,
    ) : TrainDetailUiState

    data class Error(val message: String) : TrainDetailUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class TrainDetailViewModel(
    private val catalogId: String,
    private val catalogRepository: SharedCatalogRepository,
    private val spottingRepository: SpottingRepositoryContract,
    private val photoFileStore: PhotoFileStore,
    private val gamificationRulesProvider: suspend () -> GamificationRulesDto,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val reloadTrigger = MutableStateFlow(0)
    private val _uiState = MutableStateFlow<TrainDetailUiState>(TrainDetailUiState.Loading)
    val uiState: StateFlow<TrainDetailUiState> = _uiState.asStateFlow()

    init {
        observeDetail()
    }

    fun retry() {
        reloadTrigger.value += 1
    }

    fun toggleCustomCover(spottingId: String) {
        val targetTrainId = catalogId.trim()
        if (targetTrainId.isEmpty()) return
        val currentCoverId = (_uiState.value as? TrainDetailUiState.Ready)?.customCoverSpottingId
        val isCurrentCover = UuidNormalizer.normalizeOrNull(currentCoverId) != null &&
            UuidNormalizer.normalizeOrNull(currentCoverId) == UuidNormalizer.normalizeOrNull(spottingId)
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                if (isCurrentCover) {
                    spottingRepository.clearCustomCover(targetTrainId)
                } else {
                    spottingRepository.setCustomCover(targetTrainId, spottingId)
                }
            }
        }
    }

    private fun observeDetail() {
        viewModelScope.launch {
            reloadTrigger
                .flatMapLatest { buildDetailFlow() }
                .collect { state -> _uiState.value = state }
        }
    }

    private fun buildDetailFlow() = flow {
        emit(TrainDetailUiState.Loading)

        val trimmedId = catalogId.trim()
        if (trimmedId.isEmpty()) {
            emit(TrainDetailUiState.Error("Ungültige Baureihen-ID."))
            return@flow
        }

        val snapshot: CatalogSnapshot
        val rules: GamificationRulesDto
        try {
            snapshot = catalogRepository.loadCatalogSnapshot()
            rules = gamificationRulesProvider()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            emit(
                TrainDetailUiState.Error(
                    e.message ?: "Zugdetails konnten nicht geladen werden.",
                ),
            )
            return@flow
        }

        val legacyId = snapshot.legacy423430CatalogId
        if (trimmedId == legacyId || trimmedId == CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID) {
            emit(
                TrainDetailUiState.Error(
                    "Der Altbestand-Platzhalter (BR 423 / 430) hat keine aktive Detailansicht im Train-Dex.",
                ),
            )
            return@flow
        }

        val train = snapshot.trains.firstOrNull { it.catalogId == trimmedId }
        if (train == null) {
            emit(
                TrainDetailUiState.Error(
                    "Diese Baureihe wurde im Katalog nicht gefunden.",
                ),
            )
            return@flow
        }

        val rarityByCatalogId = snapshot.trains.associate { it.catalogId to it.rarity }

        combine(
            spottingRepository.observeAllSpottings(),
            spottingRepository.observeTrainStates(),
        ) { allSpottings, trainStates ->
            allSpottings to trainStates
        }
            .map { (allSpottings, trainStates) ->
                val stateForTrain = trainStates.firstOrNull { it.catalogId == train.catalogId }
                withContext(ioDispatcher) {
                    buildReadyState(
                        train = train,
                        rarityByCatalogId = rarityByCatalogId,
                        rules = rules,
                        allSpottings = allSpottings,
                        persistedState = stateForTrain,
                    )
                }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(
                    TrainDetailUiState.Error(
                        error.message ?: "Sichtungen konnten nicht geladen werden.",
                    ),
                )
            }
            .collect { readyOrError ->
                emit(readyOrError)
            }
    }.flowOn(ioDispatcher)

    private fun buildReadyState(
        train: CatalogTrain,
        rarityByCatalogId: Map<String, de.amon.trainsammler.domain.model.RarityTier>,
        rules: GamificationRulesDto,
        allSpottings: List<SpottingRecord>,
        persistedState: PersistedTrainState?,
    ): TrainDetailUiState.Ready {
        val spottingsForTrain = allSpottings
            .filter { !it.isUnidentified && it.trainCatalogId == train.catalogId }
            .sortedWith(SPOTTING_NEWEST_FIRST_COMPARATOR)

        val pointsById = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = spottingsForTrain,
            rarityByCatalogId = rarityByCatalogId,
            rules = rules,
        )

        val normalizedCustomCoverId = UuidNormalizer.normalizeOrNull(persistedState?.customCoverSpottingId)

        val spottingItems = spottingsForTrain.map { spot ->
            val spotKey = canonicalKey(spot.id)
            val resolvedFile = resolveValidPhotoFile(spot.photoFileName)
            val isCover = normalizedCustomCoverId != null &&
                resolvedFile != null &&
                UuidNormalizer.normalizeOrNull(spot.id) == normalizedCustomCoverId

            DetailSpottingItem(
                id = spot.id,
                spottedAtEpochMs = spot.spottedAtEpochMs,
                stationOrLocationName = TzNormalizer.normalizeOptionalText(spot.stationOrLocationName),
                normalizedTz = TzNormalizer.normalize(spot.tzNumber),
                notes = TzNormalizer.normalizeOptionalText(spot.notes),
                earnedXp = pointsById[spotKey] ?: 0,
                photoFile = resolvedFile,
                isCustomCover = isCover,
            )
        }

        val activeCustomCoverId = spottingItems.firstOrNull { it.isCustomCover }?.id

        val userGalleryItems = spottingItems.mapNotNull { item ->
            val file = item.photoFile ?: return@mapNotNull null
            DetailGalleryItem.UserPhoto(
                spottingId = item.id,
                file = file,
                station = item.stationOrLocationName,
                spottedAtEpochMs = item.spottedAtEpochMs,
                isCustomCover = item.isCustomCover,
            )
        }

        val catalogPhotos = train.galleryPhotos.ifEmpty { listOf(train.primaryPhoto) }
        val catalogGalleryItems = catalogPhotos.map { photo ->
            DetailGalleryItem.CatalogPhoto(photo = photo)
        }

        val seenTz = linkedSetOf<String>()
        for (item in spottingItems) {
            item.normalizedTz?.let { seenTz.add(it) }
        }

        return TrainDetailUiState.Ready(
            train = train,
            galleryItems = userGalleryItems + catalogGalleryItems,
            isSpotted = spottingItems.isNotEmpty(),
            spotCount = spottingItems.size,
            uniqueTzUnits = seenTz.toList(),
            spottings = spottingItems,
            customCoverSpottingId = activeCustomCoverId,
        )
    }

    private fun resolveValidPhotoFile(fileName: String?): File? {
        if (fileName.isNullOrBlank()) return null
        val file = try {
            photoFileStore.photoFile(fileName)
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (!file.isFile || !file.canRead() || file.length() < 3L) {
            return null
        }
        val header = ByteArray(3)
        val bytesRead = try {
            FileInputStream(file).use { stream -> stream.read(header) }
        } catch (_: IOException) {
            return null
        }
        if (bytesRead < 3 || !PhotoFileStore.hasValidJpegHeader(header)) {
            return null
        }
        return file
    }

    private fun canonicalKey(id: String): String =
        UuidNormalizer.normalizeOrNull(id) ?: id.trim().lowercase(Locale.ROOT)

    companion object {
        private val SPOTTING_NEWEST_FIRST_COMPARATOR = Comparator<SpottingRecord> { a, b ->
            val timeCmp = b.spottedAtEpochMs.compareTo(a.spottedAtEpochMs)
            if (timeCmp != 0) {
                timeCmp
            } else {
                val keyA = UuidNormalizer.normalizeOrNull(a.id) ?: a.id.trim().lowercase(Locale.ROOT)
                val keyB = UuidNormalizer.normalizeOrNull(b.id) ?: b.id.trim().lowercase(Locale.ROOT)
                keyB.compareTo(keyA)
            }
        }

        fun factory(
            catalogId: String,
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
                require(modelClass.isAssignableFrom(TrainDetailViewModel::class.java)) {
                    "Unbekannte ViewModel-Klasse: ${modelClass.name}"
                }
                return TrainDetailViewModel(
                    catalogId = catalogId,
                    catalogRepository = catalogRepository,
                    spottingRepository = spottingRepository,
                    photoFileStore = photoFileStore,
                    gamificationRulesProvider = gamificationRulesProvider,
                ) as T
            }
        }
    }
}
