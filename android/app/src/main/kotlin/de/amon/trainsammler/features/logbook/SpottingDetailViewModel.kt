package de.amon.trainsammler.features.logbook

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import de.amon.trainsammler.data.media.ImageProcessingError
import de.amon.trainsammler.data.media.ImageProcessingResult
import de.amon.trainsammler.data.media.SpottingImageProcessorContract
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.spotting.IdentifySpottingRequest
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.PhotoUpdate
import de.amon.trainsammler.domain.spotting.SpottingError
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.domain.spotting.TzNormalizer
import de.amon.trainsammler.domain.spotting.UpdateSpottingRequest
import de.amon.trainsammler.domain.spotting.UuidNormalizer
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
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

sealed interface DraftPhotoState {
    data object Keep : DraftPhotoState
    data object Remove : DraftPhotoState
    data class Replace(
        val tempFilePath: String,
        val width: Int,
        val height: Int,
    ) : DraftPhotoState
}

data class SpottingEditDraft(
    val selectedCatalogId: String?,
    val spottedAtEpochMs: Long,
    val stationOrLocationName: String,
    val tzNumber: String,
    val notes: String,
    val photoState: DraftPhotoState = DraftPhotoState.Keep,
) {
    fun hasChangesComparedTo(original: SpottingRecord): Boolean {
        val originalStation = TzNormalizer.normalizeOptionalText(original.stationOrLocationName).orEmpty()
        val originalTz = TzNormalizer.normalizeOptionalText(original.tzNumber).orEmpty()
        val originalNotes = TzNormalizer.normalizeOptionalText(original.notes).orEmpty()

        val stationChanged = TzNormalizer.normalizeOptionalText(stationOrLocationName).orEmpty() != originalStation
        val tzChanged = if (selectedCatalogId != null || original.isLegacyUnlinked) {
            TzNormalizer.normalizeOptionalText(tzNumber).orEmpty() != originalTz
        } else {
            false
        }
        val notesChanged = TzNormalizer.normalizeOptionalText(notes).orEmpty() != originalNotes

        return selectedCatalogId != original.trainCatalogId ||
            spottedAtEpochMs != original.spottedAtEpochMs ||
            stationChanged ||
            tzChanged ||
            notesChanged ||
            photoState !is DraftPhotoState.Keep
    }
}

sealed interface SpottingDetailUiState {
    data object Loading : SpottingDetailUiState

    data class Ready(
        val spotting: SpottingRecord,
        val train: CatalogTrain?,
        val activeTrains: List<CatalogTrain>,
        val status: LogbookEntryStatus,
        val title: String,
        val seriesCode: String?,
        val earnedXp: Int,
        val photoFile: File?,
        val hasMissingOrInvalidPhoto: Boolean,
        val isCustomCover: Boolean,
        val isCustomCoverReferenceOnTrain: Boolean,
        val canSetAsCustomCover: Boolean,
        val isCameraAvailable: Boolean,
        val editDraft: SpottingEditDraft? = null,
        val isSaving: Boolean = false,
        val isDeleting: Boolean = false,
        val isUpdatingCover: Boolean = false,
        val isProcessingPhoto: Boolean = false,
        val isDeleteDialogVisible: Boolean = false,
        val isUnsavedChangesDialogVisible: Boolean = false,
        val isTrainPickerVisible: Boolean = false,
        val isDeleted: Boolean = false,
        val feedbackMessage: String? = null,
        val errorMessage: String? = null,
    ) : SpottingDetailUiState {
        val isEditing: Boolean
            get() = editDraft != null

        val isBusy: Boolean
            get() = isSaving || isDeleting || isUpdatingCover || isProcessingPhoto

        val isLegacyEntry: Boolean
            get() = status == LogbookEntryStatus.LEGACY_AMBIGUOUS ||
                status == LogbookEntryStatus.LEGACY_UNLINKED

        val isUnidentified: Boolean
            get() = status == LogbookEntryStatus.UNIDENTIFIED

        val draftSelectedTrain: CatalogTrain?
            get() = editDraft?.selectedCatalogId?.let { id ->
                activeTrains.firstOrNull { it.catalogId == id }
            }

        val hasUnsavedChanges: Boolean
            get() = editDraft?.hasChangesComparedTo(spotting) == true
    }

    data class Error(val message: String) : SpottingDetailUiState
}

private data class SpottingDetailInteractionState(
    val editDraft: SpottingEditDraft? = null,
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val isUpdatingCover: Boolean = false,
    val isProcessingPhoto: Boolean = false,
    val isDeleteDialogVisible: Boolean = false,
    val isUnsavedChangesDialogVisible: Boolean = false,
    val isTrainPickerVisible: Boolean = false,
    val isDeleted: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null,
)

private data class SpottingDetailDataPayload(
    val spotting: SpottingRecord,
    val train: CatalogTrain?,
    val activeTrains: List<CatalogTrain>,
    val status: LogbookEntryStatus,
    val title: String,
    val seriesCode: String?,
    val earnedXp: Int,
    val photoFile: File?,
    val hasMissingOrInvalidPhoto: Boolean,
    val isCustomCover: Boolean,
    val isCustomCoverReferenceOnTrain: Boolean,
    val canSetAsCustomCover: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SpottingDetailViewModel(
    private val spottingId: String,
    private val catalogRepository: SharedCatalogRepository,
    private val spottingRepository: SpottingRepositoryContract,
    private val photoFileStore: PhotoFileStore,
    private val imageProcessor: SpottingImageProcessorContract,
    private val gamificationRulesProvider: suspend () -> GamificationRulesDto,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val reloadTrigger = MutableStateFlow(0)
    private val interactionState = MutableStateFlow(buildInitialInteractionState())
    private val saveInFlight = AtomicBoolean(false)
    private val deleteInFlight = AtomicBoolean(false)
    private val coverInFlight = AtomicBoolean(false)

    @Volatile
    private var legacyCatalogId: String = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID

    private val canonicalTargetId: String? = UuidNormalizer.normalizeOrNull(spottingId)
        ?: spottingId.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }

    private val _uiState = MutableStateFlow<SpottingDetailUiState>(SpottingDetailUiState.Loading)
    val uiState: StateFlow<SpottingDetailUiState> = _uiState.asStateFlow()

    init {
        val protectedPaths = buildSet {
            savedStateHandle.get<String>(KEY_EDIT_REPLACE_PHOTO_PATH)?.let(::add)
            savedStateHandle.get<String>(KEY_PENDING_CAMERA_CAPTURE_PATH)?.let(::add)
        }
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                imageProcessor.cleanupStaleCameraCaptures(excludedPaths = protectedPaths)
            }
        }
        observeSpottingDetail()
    }

    override fun onCleared() {
        super.onCleared()
        // Wird nur aufgerufen, wenn der NavBackStackEntry endgültig vom Backstack entfernt wird.
        cleanupAllDraftTemporaryFiles()
    }

    private fun buildInitialInteractionState(): SpottingDetailInteractionState {
        if (savedStateHandle.get<Boolean>(KEY_EDIT_ACTIVE) != true) {
            return SpottingDetailInteractionState()
        }
        val photoMode = savedStateHandle.get<String>(KEY_EDIT_PHOTO_MODE) ?: PHOTO_MODE_KEEP
        val replacePath = savedStateHandle.get<String>(KEY_EDIT_REPLACE_PHOTO_PATH)
        val restoredPhotoState = when (photoMode) {
            PHOTO_MODE_REMOVE -> DraftPhotoState.Remove
            PHOTO_MODE_REPLACE -> {
                if (!replacePath.isNullOrBlank()) {
                    DraftPhotoState.Replace(
                        tempFilePath = replacePath,
                        width = savedStateHandle.get<Int>(KEY_EDIT_REPLACE_WIDTH) ?: 0,
                        height = savedStateHandle.get<Int>(KEY_EDIT_REPLACE_HEIGHT) ?: 0,
                    )
                } else {
                    DraftPhotoState.Keep
                }
            }
            else -> DraftPhotoState.Keep
        }
        return SpottingDetailInteractionState(
            editDraft = SpottingEditDraft(
                selectedCatalogId = savedStateHandle.get<String>(KEY_EDIT_SELECTED_CATALOG_ID),
                spottedAtEpochMs = savedStateHandle.get<Long>(KEY_EDIT_SPOTTED_AT_EPOCH_MS) ?: 0L,
                stationOrLocationName = savedStateHandle.get<String>(KEY_EDIT_STATION).orEmpty(),
                tzNumber = savedStateHandle.get<String>(KEY_EDIT_TZ).orEmpty(),
                notes = savedStateHandle.get<String>(KEY_EDIT_NOTES).orEmpty(),
                photoState = restoredPhotoState,
            ),
        )
    }

    private fun persistEditDraftToSavedState(draft: SpottingEditDraft?) {
        if (draft == null) {
            savedStateHandle[KEY_EDIT_ACTIVE] = false
            savedStateHandle[KEY_EDIT_SELECTED_CATALOG_ID] = null
            savedStateHandle[KEY_EDIT_SPOTTED_AT_EPOCH_MS] = null
            savedStateHandle[KEY_EDIT_STATION] = null
            savedStateHandle[KEY_EDIT_TZ] = null
            savedStateHandle[KEY_EDIT_NOTES] = null
            savedStateHandle[KEY_EDIT_PHOTO_MODE] = null
            savedStateHandle[KEY_EDIT_REPLACE_PHOTO_PATH] = null
            savedStateHandle[KEY_EDIT_REPLACE_WIDTH] = null
            savedStateHandle[KEY_EDIT_REPLACE_HEIGHT] = null
            return
        }
        savedStateHandle[KEY_EDIT_ACTIVE] = true
        savedStateHandle[KEY_EDIT_SELECTED_CATALOG_ID] = draft.selectedCatalogId
        savedStateHandle[KEY_EDIT_SPOTTED_AT_EPOCH_MS] = draft.spottedAtEpochMs
        savedStateHandle[KEY_EDIT_STATION] = draft.stationOrLocationName
        savedStateHandle[KEY_EDIT_TZ] = draft.tzNumber
        savedStateHandle[KEY_EDIT_NOTES] = draft.notes
        when (val photo = draft.photoState) {
            DraftPhotoState.Keep -> {
                savedStateHandle[KEY_EDIT_PHOTO_MODE] = PHOTO_MODE_KEEP
                savedStateHandle[KEY_EDIT_REPLACE_PHOTO_PATH] = null
                savedStateHandle[KEY_EDIT_REPLACE_WIDTH] = null
                savedStateHandle[KEY_EDIT_REPLACE_HEIGHT] = null
            }
            DraftPhotoState.Remove -> {
                savedStateHandle[KEY_EDIT_PHOTO_MODE] = PHOTO_MODE_REMOVE
                savedStateHandle[KEY_EDIT_REPLACE_PHOTO_PATH] = null
                savedStateHandle[KEY_EDIT_REPLACE_WIDTH] = null
                savedStateHandle[KEY_EDIT_REPLACE_HEIGHT] = null
            }
            is DraftPhotoState.Replace -> {
                savedStateHandle[KEY_EDIT_PHOTO_MODE] = PHOTO_MODE_REPLACE
                savedStateHandle[KEY_EDIT_REPLACE_PHOTO_PATH] = photo.tempFilePath
                savedStateHandle[KEY_EDIT_REPLACE_WIDTH] = photo.width
                savedStateHandle[KEY_EDIT_REPLACE_HEIGHT] = photo.height
            }
        }
    }

    fun retry() {
        reloadTrigger.update { it + 1 }
    }

    fun startEditing() {
        val current = _uiState.value as? SpottingDetailUiState.Ready ?: return
        if (current.isBusy || current.isDeleted) return

        cleanupAllDraftTemporaryFiles()
        val spot = current.spotting
        val newDraft = SpottingEditDraft(
            selectedCatalogId = spot.trainCatalogId,
            spottedAtEpochMs = spot.spottedAtEpochMs,
            stationOrLocationName = TzNormalizer.normalizeOptionalText(spot.stationOrLocationName).orEmpty(),
            tzNumber = TzNormalizer.normalizeOptionalText(spot.tzNumber).orEmpty(),
            notes = TzNormalizer.normalizeOptionalText(spot.notes).orEmpty(),
            photoState = DraftPhotoState.Keep,
        )
        persistEditDraftToSavedState(newDraft)
        interactionState.update {
            it.copy(
                editDraft = newDraft,
                errorMessage = null,
                feedbackMessage = null,
                isUnsavedChangesDialogVisible = false,
            )
        }
    }

    fun requestCancelEditing() {
        val current = _uiState.value as? SpottingDetailUiState.Ready ?: return
        val latest = interactionState.value
        if (latest.isSaving || latest.isDeleting || current.isSaving || current.isDeleting) return
        val latestDraft = latest.editDraft ?: return
        if (latestDraft.hasChangesComparedTo(current.spotting)) {
            interactionState.update {
                it.copy(isUnsavedChangesDialogVisible = true)
            }
        } else {
            exitEditMode()
        }
    }

    fun dismissUnsavedChangesDialog() {
        interactionState.update {
            it.copy(isUnsavedChangesDialogVisible = false)
        }
    }

    fun confirmDiscardChanges() {
        exitEditMode()
    }

    private fun exitEditMode() {
        cleanupAllDraftTemporaryFiles()
        persistEditDraftToSavedState(null)
        interactionState.update {
            it.copy(
                editDraft = null,
                isUnsavedChangesDialogVisible = false,
                isTrainPickerVisible = false,
                errorMessage = null,
            )
        }
    }

    fun openTrainPicker() {
        val current = _uiState.value as? SpottingDetailUiState.Ready ?: return
        if (current.isBusy) return
        interactionState.update {
            it.copy(
                isTrainPickerVisible = true,
                errorMessage = null,
            )
        }
    }

    fun dismissTrainPicker() {
        interactionState.update { it.copy(isTrainPickerVisible = false) }
    }

    fun selectTrain(train: CatalogTrain) {
        if (train.catalogId == legacyCatalogId ||
            train.catalogId == CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID
        ) {
            interactionState.update {
                it.copy(
                    isTrainPickerVisible = false,
                    errorMessage = "Der Altbestand-Platzhalter (BR 423 / 430) kann nicht neu ausgewählt werden.",
                )
            }
            return
        }

        val draft = interactionState.value.editDraft
        if (draft != null) {
            var updatedDraft: SpottingEditDraft? = null
            interactionState.update { current ->
                val latest = current.editDraft
                if (latest != null) {
                    val next = latest.copy(selectedCatalogId = train.catalogId)
                    updatedDraft = next
                    current.copy(
                        editDraft = next,
                        isTrainPickerVisible = false,
                        errorMessage = null,
                    )
                } else {
                    current.copy(isTrainPickerVisible = false)
                }
            }
            updatedDraft?.let(::persistEditDraftToSavedState)
            return
        }

        // Direkte Zuordnung aus der Detailansicht („Jetzt bestimmen“) für unbestimmte oder Altbestand-Sichtungen.
        identifyDirectly(train)
    }

    fun selectUnidentifiedInEdit() {
        val preserveLegacyTz = (_uiState.value as? SpottingDetailUiState.Ready)
            ?.spotting
            ?.isLegacyUnlinked == true
        var updatedDraft: SpottingEditDraft? = null
        interactionState.update { current ->
            val draft = current.editDraft ?: return@update current
            val next = draft.copy(
                selectedCatalogId = null,
                tzNumber = if (preserveLegacyTz) draft.tzNumber else "",
            )
            updatedDraft = next
            current.copy(
                editDraft = next,
                isTrainPickerVisible = false,
                errorMessage = null,
            )
        }
        updatedDraft?.let(::persistEditDraftToSavedState)
    }

    fun updateSpottedAt(epochMs: Long) {
        var updatedDraft: SpottingEditDraft? = null
        interactionState.update { current ->
            val draft = current.editDraft ?: return@update current
            val next = draft.copy(spottedAtEpochMs = epochMs)
            updatedDraft = next
            current.copy(editDraft = next)
        }
        updatedDraft?.let(::persistEditDraftToSavedState)
    }

    fun updateStationName(stationName: String) {
        var updatedDraft: SpottingEditDraft? = null
        interactionState.update { current ->
            val draft = current.editDraft ?: return@update current
            val next = draft.copy(stationOrLocationName = stationName)
            updatedDraft = next
            current.copy(editDraft = next)
        }
        updatedDraft?.let(::persistEditDraftToSavedState)
    }

    fun updateTzNumber(tzNumber: String) {
        var updatedDraft: SpottingEditDraft? = null
        interactionState.update { current ->
            val draft = current.editDraft ?: return@update current
            val next = draft.copy(tzNumber = tzNumber)
            updatedDraft = next
            current.copy(editDraft = next)
        }
        updatedDraft?.let(::persistEditDraftToSavedState)
    }

    fun updateNotes(notes: String) {
        var updatedDraft: SpottingEditDraft? = null
        interactionState.update { current ->
            val draft = current.editDraft ?: return@update current
            val next = draft.copy(notes = notes)
            updatedDraft = next
            current.copy(editDraft = next)
        }
        updatedDraft?.let(::persistEditDraftToSavedState)
    }

    fun prepareCameraCapture(): Uri? {
        if (!imageProcessor.isCameraAppAvailable()) {
            interactionState.update {
                it.copy(errorMessage = "Auf diesem Gerät ist keine Kamera-App verfügbar.")
            }
            return null
        }

        cleanupPendingCameraCapture()
        return try {
            val file = imageProcessor.createTemporaryCameraCaptureFile()
            savedStateHandle[KEY_PENDING_CAMERA_CAPTURE_PATH] = file.absolutePath
            imageProcessor.getUriForCameraCapture(file)
        } catch (e: Exception) {
            cleanupPendingCameraCapture()
            interactionState.update {
                it.copy(errorMessage = e.message ?: "Kamera konnte nicht gestartet werden.")
            }
            null
        }
    }

    fun onCameraCaptureResult(success: Boolean) {
        val pendingPath = savedStateHandle.get<String>(KEY_PENDING_CAMERA_CAPTURE_PATH)
        savedStateHandle[KEY_PENDING_CAMERA_CAPTURE_PATH] = null
        if (pendingPath.isNullOrBlank()) return
        val captureFile = File(pendingPath)

        if (!success) {
            imageProcessor.deleteTemporaryCapture(captureFile)
            return
        }

        if (interactionState.value.editDraft == null) {
            imageProcessor.deleteTemporaryCapture(captureFile)
            return
        }

        processReplacementPhotoAsync(
            rawCameraFile = captureFile,
            processorCall = { imageProcessor.processImageFile(captureFile) },
        )
    }

    fun onPhotoPicked(uri: Uri?) {
        if (uri == null) return
        if (interactionState.value.editDraft == null) return

        processReplacementPhotoAsync(
            rawCameraFile = null,
            processorCall = { imageProcessor.processImageUri(uri) },
        )
    }

    private fun processReplacementPhotoAsync(
        rawCameraFile: File?,
        processorCall: suspend () -> ImageProcessingResult,
    ) {
        interactionState.update {
            it.copy(
                isProcessingPhoto = true,
                errorMessage = null,
            )
        }

        viewModelScope.launch(ioDispatcher) {
            try {
                when (val result = processorCall()) {
                    is ImageProcessingResult.Success -> {
                        val replacementTempFile = run {
                            val file = imageProcessor.createTemporaryCameraCaptureFile()
                            try {
                                file.writeBytes(result.jpegBytes)
                                file
                            } catch (e: IOException) {
                                imageProcessor.deleteTemporaryCapture(file)
                                throw e
                            }
                        }

                        var previousReplacePath: String? = null
                        var updatedDraft: SpottingEditDraft? = null
                        interactionState.update { current ->
                            val latestDraft = current.editDraft
                            if (latestDraft != null) {
                                previousReplacePath = (latestDraft.photoState as? DraftPhotoState.Replace)?.tempFilePath
                                val next = latestDraft.copy(
                                    photoState = DraftPhotoState.Replace(
                                        tempFilePath = replacementTempFile.absolutePath,
                                        width = result.width,
                                        height = result.height,
                                    ),
                                )
                                updatedDraft = next
                                current.copy(
                                    editDraft = next,
                                    isProcessingPhoto = false,
                                )
                            } else {
                                current.copy(isProcessingPhoto = false)
                            }
                        }

                        val committedDraft = updatedDraft
                        if (committedDraft != null) {
                            persistEditDraftToSavedState(committedDraft)
                            if (previousReplacePath != null && previousReplacePath != replacementTempFile.absolutePath) {
                                imageProcessor.deleteTemporaryCapture(File(previousReplacePath!!))
                            }
                        } else {
                            imageProcessor.deleteTemporaryCapture(replacementTempFile)
                        }
                    }

                    is ImageProcessingResult.Failure -> {
                        interactionState.update {
                            it.copy(
                                isProcessingPhoto = false,
                                errorMessage = result.reason.toGermanMessage(),
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                interactionState.update {
                    it.copy(
                        isProcessingPhoto = false,
                        errorMessage = e.message ?: "Beim Laden des Fotos ist ein Fehler aufgetreten.",
                    )
                }
            } finally {
                if (rawCameraFile != null) {
                    val activeReplacePath = (interactionState.value.editDraft?.photoState as? DraftPhotoState.Replace)
                        ?.tempFilePath
                    if (rawCameraFile.absolutePath != activeReplacePath) {
                        imageProcessor.deleteTemporaryCapture(rawCameraFile)
                    }
                }
            }
        }
    }

    fun removeDraftPhoto() {
        var previousReplacePath: String? = null
        var updatedDraft: SpottingEditDraft? = null
        interactionState.update { current ->
            val draft = current.editDraft ?: return@update current
            previousReplacePath = (draft.photoState as? DraftPhotoState.Replace)?.tempFilePath
            val next = draft.copy(photoState = DraftPhotoState.Remove)
            updatedDraft = next
            current.copy(editDraft = next)
        }
        updatedDraft?.let(::persistEditDraftToSavedState)
        if (previousReplacePath != null) {
            viewModelScope.launch(ioDispatcher) {
                imageProcessor.deleteTemporaryCapture(File(previousReplacePath!!))
            }
        }
    }

    fun saveChanges() {
        val current = _uiState.value as? SpottingDetailUiState.Ready ?: return
        val latest = interactionState.value
        val draft = latest.editDraft ?: return
        if (latest.isProcessingPhoto || latest.isDeleting || current.isProcessingPhoto || current.isDeleting) return
        if (!saveInFlight.compareAndSet(false, true)) return

        val original = current.spotting
        val targetCatalogId = draft.selectedCatalogId
        val targetIsLegacy = targetCatalogId != null && (
            targetCatalogId == legacyCatalogId ||
                targetCatalogId == CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID
            )
        val unchangedLegacy = targetIsLegacy && targetCatalogId == original.trainCatalogId
        if (targetIsLegacy && !unchangedLegacy) {
            saveInFlight.set(false)
            interactionState.update {
                it.copy(
                    errorMessage = "Der Altbestand-Platzhalter (BR 423 / 430) kann nicht neu ausgewählt werden.",
                )
            }
            return
        }

        val cleanedStation = TzNormalizer.normalizeOptionalText(draft.stationOrLocationName)
        val cleanedNotes = TzNormalizer.normalizeOptionalText(draft.notes)
        val cleanedTz = if (targetCatalogId != null || original.isLegacyUnlinked) {
            TzNormalizer.normalizeOptionalText(draft.tzNumber)
        } else {
            null
        }

        val resultingIsPendingUnidentified = targetCatalogId == null && !original.isLegacyUnlinked
        val resultingHasValidPhoto = when (draft.photoState) {
            is DraftPhotoState.Replace -> true
            DraftPhotoState.Remove -> false
            DraftPhotoState.Keep -> current.photoFile != null
        }
        if (resultingIsPendingUnidentified && !resultingHasValidPhoto && cleanedNotes == null) {
            saveInFlight.set(false)
            interactionState.update {
                it.copy(
                    errorMessage = "Für eine unbestimmte Sichtung wird ein Foto oder eine aussagekräftige Notiz benötigt.",
                )
            }
            return
        }

        val isEligibleToIdentify = current.isUnidentified || current.isLegacyEntry
        val pickedNewActiveTrain = targetCatalogId != null && !targetIsLegacy
        val clearedAnyField =
            (cleanedStation == null && !original.stationOrLocationName.isNullOrBlank()) ||
                (cleanedNotes == null && !original.notes.isNullOrBlank()) ||
                (cleanedTz == null && !original.tzNumber.isNullOrBlank())
        val canUseIdentifyOnly = isEligibleToIdentify &&
            pickedNewActiveTrain &&
            draft.photoState is DraftPhotoState.Keep &&
            draft.spottedAtEpochMs == original.spottedAtEpochMs &&
            !clearedAnyField

        interactionState.update {
            it.copy(
                isSaving = true,
                errorMessage = null,
                feedbackMessage = null,
            )
        }

        viewModelScope.launch(ioDispatcher) {
            try {
                val replaceTempPath: String?
                val photoUpdate: PhotoUpdate = when (val photo = draft.photoState) {
                    DraftPhotoState.Keep -> {
                        replaceTempPath = null
                        PhotoUpdate.Keep
                    }
                    DraftPhotoState.Remove -> {
                        replaceTempPath = null
                        PhotoUpdate.Remove
                    }
                    is DraftPhotoState.Replace -> {
                        replaceTempPath = photo.tempFilePath
                        val loadedBytes = runCatching {
                            val file = File(photo.tempFilePath)
                            if (file.isFile && file.canRead()) {
                                file.readBytes().takeIf { PhotoFileStore.hasValidJpegHeader(it) }
                            } else {
                                null
                            }
                        }.getOrNull()
                        if (loadedBytes == null) {
                            interactionState.update {
                                it.copy(
                                    isSaving = false,
                                    errorMessage = "Das ausgewählte Foto ist nicht mehr verfügbar oder konnte nicht gelesen werden. Bitte nimm es erneut auf oder entferne das Foto bewusst.",
                                )
                            }
                            return@launch
                        }
                        PhotoUpdate.Replace(loadedBytes)
                    }
                }

                val feedback = if (canUseIdentifyOnly) {
                    val reward = spottingRepository.identifySpotting(
                        IdentifySpottingRequest(
                            spottingId = original.id,
                            targetTrainCatalogId = targetCatalogId,
                            tzNumber = cleanedTz,
                            notes = cleanedNotes,
                            stationOrLocationName = cleanedStation,
                        ),
                    )
                    val seriesLabel = current.activeTrains
                        .firstOrNull { it.catalogId == targetCatalogId }
                        ?.seriesCode
                        ?: targetCatalogId
                    if (reward.isFirstCatch) {
                        "Erstfund $seriesLabel: +${reward.earnedPoints} XP (inkl. 2× Bonus)."
                    } else {
                        "Zugeordnet zu $seriesLabel: +${reward.earnedPoints} XP."
                    }
                } else {
                    spottingRepository.updateSpotting(
                        UpdateSpottingRequest(
                            spottingId = original.id,
                            trainCatalogId = targetCatalogId,
                            stationOrLocationName = cleanedStation,
                            tzNumber = cleanedTz,
                            notes = cleanedNotes,
                            spottedAtEpochMs = draft.spottedAtEpochMs,
                            photoUpdate = photoUpdate,
                        ),
                    )
                    "Änderungen gespeichert."
                }

                replaceTempPath?.let { imageProcessor.deleteTemporaryCapture(File(it)) }
                cleanupPendingCameraCapture()
                persistEditDraftToSavedState(null)
                interactionState.update {
                    it.copy(
                        editDraft = null,
                        isSaving = false,
                        isTrainPickerVisible = false,
                        isUnsavedChangesDialogVisible = false,
                        feedbackMessage = feedback,
                        errorMessage = null,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: SpottingError) {
                interactionState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = error.message,
                    )
                }
            } catch (error: Exception) {
                interactionState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = error.message ?: "Änderungen konnten nicht gespeichert werden.",
                    )
                }
            } finally {
                saveInFlight.set(false)
            }
        }
    }

    private fun identifyDirectly(targetTrain: CatalogTrain) {
        val current = _uiState.value as? SpottingDetailUiState.Ready ?: return
        if (!(current.isUnidentified || current.isLegacyEntry)) return
        if (!saveInFlight.compareAndSet(false, true)) return

        interactionState.update {
            it.copy(
                isSaving = true,
                isTrainPickerVisible = false,
                errorMessage = null,
                feedbackMessage = null,
            )
        }

        viewModelScope.launch(ioDispatcher) {
            try {
                val reward = spottingRepository.identifySpotting(
                    IdentifySpottingRequest(
                        spottingId = current.spotting.id,
                        targetTrainCatalogId = targetTrain.catalogId,
                    ),
                )
                val feedback = if (reward.isFirstCatch) {
                    "Erstfund ${targetTrain.seriesCode}: +${reward.earnedPoints} XP (inkl. 2× Bonus)."
                } else {
                    "Zugeordnet zu ${targetTrain.seriesCode}: +${reward.earnedPoints} XP."
                }
                interactionState.update {
                    it.copy(
                        isSaving = false,
                        feedbackMessage = feedback,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: SpottingError) {
                interactionState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = error.message,
                    )
                }
            } catch (error: Exception) {
                interactionState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = error.message ?: "Die Sichtung konnte nicht zugeordnet werden.",
                    )
                }
            } finally {
                saveInFlight.set(false)
            }
        }
    }

    fun toggleCustomCover() {
        val current = _uiState.value as? SpottingDetailUiState.Ready ?: return
        val train = current.train ?: return
        if (current.isSaving || current.isDeleting || current.isProcessingPhoto) return
        if (!current.canSetAsCustomCover && !current.isCustomCoverReferenceOnTrain) return
        if (!coverInFlight.compareAndSet(false, true)) return

        val shouldClear = current.isCustomCover || current.isCustomCoverReferenceOnTrain
        interactionState.update {
            it.copy(
                isUpdatingCover = true,
                errorMessage = null,
                feedbackMessage = null,
            )
        }

        viewModelScope.launch(ioDispatcher) {
            try {
                if (shouldClear) {
                    spottingRepository.clearCustomCover(train.catalogId)
                    interactionState.update {
                        it.copy(
                            isUpdatingCover = false,
                            feedbackMessage = "Titelbild auf Katalogfoto zurückgesetzt.",
                        )
                    }
                } else {
                    spottingRepository.setCustomCover(train.catalogId, current.spotting.id)
                    interactionState.update {
                        it.copy(
                            isUpdatingCover = false,
                            feedbackMessage = "Als Titelbild festgelegt.",
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: SpottingError) {
                interactionState.update {
                    it.copy(
                        isUpdatingCover = false,
                        errorMessage = error.message,
                    )
                }
            } catch (error: Exception) {
                interactionState.update {
                    it.copy(
                        isUpdatingCover = false,
                        errorMessage = error.message ?: "Das Titelbild konnte nicht aktualisiert werden.",
                    )
                }
            } finally {
                coverInFlight.set(false)
            }
        }
    }

    fun requestDelete() {
        val current = _uiState.value as? SpottingDetailUiState.Ready ?: return
        if (current.isBusy || current.isDeleted) return
        interactionState.update {
            it.copy(
                isDeleteDialogVisible = true,
                errorMessage = null,
            )
        }
    }

    fun dismissDeleteDialog() {
        if (interactionState.value.isDeleting) return
        interactionState.update { it.copy(isDeleteDialogVisible = false) }
    }

    fun confirmDelete() {
        val current = _uiState.value as? SpottingDetailUiState.Ready ?: return
        if (current.isSaving || current.isProcessingPhoto) return
        if (!deleteInFlight.compareAndSet(false, true)) return

        interactionState.update {
            it.copy(
                isDeleting = true,
                errorMessage = null,
            )
        }

        viewModelScope.launch(ioDispatcher) {
            try {
                spottingRepository.deleteSpotting(current.spotting.id)
                cleanupAllDraftTemporaryFiles()
                persistEditDraftToSavedState(null)
                interactionState.update {
                    it.copy(
                        editDraft = null,
                        isDeleting = false,
                        isDeleteDialogVisible = false,
                        isDeleted = true,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (error: SpottingError) {
                interactionState.update {
                    it.copy(
                        isDeleting = false,
                        isDeleteDialogVisible = false,
                        errorMessage = error.message,
                    )
                }
            } catch (error: Exception) {
                interactionState.update {
                    it.copy(
                        isDeleting = false,
                        isDeleteDialogVisible = false,
                        errorMessage = error.message ?: "Die Sichtung konnte nicht gelöscht werden.",
                    )
                }
            } finally {
                deleteInFlight.set(false)
            }
        }
    }

    fun dismissFeedback() {
        interactionState.update { it.copy(feedbackMessage = null) }
    }

    fun dismissError() {
        interactionState.update { it.copy(errorMessage = null) }
    }

    private fun cleanupPendingCameraCapture() {
        val pendingPath = savedStateHandle.get<String>(KEY_PENDING_CAMERA_CAPTURE_PATH)
        savedStateHandle[KEY_PENDING_CAMERA_CAPTURE_PATH] = null
        if (!pendingPath.isNullOrBlank()) {
            runCatching { imageProcessor.deleteTemporaryCapture(File(pendingPath)) }
        }
    }

    private fun cleanupAllDraftTemporaryFiles() {
        cleanupPendingCameraCapture()
        val replacePath = savedStateHandle.get<String>(KEY_EDIT_REPLACE_PHOTO_PATH)
            ?: (interactionState.value.editDraft?.photoState as? DraftPhotoState.Replace)?.tempFilePath
        savedStateHandle[KEY_EDIT_REPLACE_PHOTO_PATH] = null
        if (!replacePath.isNullOrBlank()) {
            runCatching { imageProcessor.deleteTemporaryCapture(File(replacePath)) }
        }
    }

    private fun observeSpottingDetail() {
        viewModelScope.launch {
            reloadTrigger
                .flatMapLatest { buildDetailFlow() }
                .collect { state -> _uiState.value = state }
        }
    }

    private fun buildDetailFlow() = flow {
        emit(SpottingDetailUiState.Loading)

        val targetId = canonicalTargetId
        if (targetId == null) {
            emit(SpottingDetailUiState.Error("Ungültige Sichtungs-ID."))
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
                SpottingDetailUiState.Error(
                    e.message ?: "Sichtungsdetails konnten nicht geladen werden.",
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
                buildPayload(
                    targetId = targetId,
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
            if (payload == null) {
                if (interaction.isDeleted) {
                    val lastReady = _uiState.value as? SpottingDetailUiState.Ready
                    lastReady?.copy(isDeleted = true, isDeleting = false, isDeleteDialogVisible = false)
                        ?: SpottingDetailUiState.Error("Diese Sichtung wurde gelöscht.")
                } else {
                    SpottingDetailUiState.Error(
                        "Diese Sichtung wurde nicht gefunden oder bereits gelöscht.",
                    )
                }
            } else {
                SpottingDetailUiState.Ready(
                    spotting = payload.spotting,
                    train = payload.train,
                    activeTrains = payload.activeTrains,
                    status = payload.status,
                    title = payload.title,
                    seriesCode = payload.seriesCode,
                    earnedXp = payload.earnedXp,
                    photoFile = payload.photoFile,
                    hasMissingOrInvalidPhoto = payload.hasMissingOrInvalidPhoto,
                    isCustomCover = payload.isCustomCover,
                    isCustomCoverReferenceOnTrain = payload.isCustomCoverReferenceOnTrain,
                    canSetAsCustomCover = payload.canSetAsCustomCover,
                    isCameraAvailable = imageProcessor.isCameraAppAvailable(),
                    editDraft = interaction.editDraft,
                    isSaving = interaction.isSaving,
                    isDeleting = interaction.isDeleting,
                    isUpdatingCover = interaction.isUpdatingCover,
                    isProcessingPhoto = interaction.isProcessingPhoto,
                    isDeleteDialogVisible = interaction.isDeleteDialogVisible,
                    isUnsavedChangesDialogVisible = interaction.isUnsavedChangesDialogVisible,
                    isTrainPickerVisible = interaction.isTrainPickerVisible,
                    isDeleted = interaction.isDeleted,
                    feedbackMessage = interaction.feedbackMessage,
                    errorMessage = interaction.errorMessage,
                )
            }
        }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(
                    SpottingDetailUiState.Error(
                        error.message ?: "Sichtungsdetails konnten nicht geladen werden.",
                    ),
                )
            }
            .collect { state -> emit(state) }
    }.flowOn(ioDispatcher)

    private fun buildPayload(
        targetId: String,
        spottings: List<SpottingRecord>,
        trainStates: List<PersistedTrainState>,
        snapshot: CatalogSnapshot,
        activeTrains: List<CatalogTrain>,
        trainsByCatalogId: Map<String, CatalogTrain>,
        rarityByCatalogId: Map<String, de.amon.trainsammler.domain.model.RarityTier>,
        rules: GamificationRulesDto,
    ): SpottingDetailDataPayload? {
        val spot = spottings.firstOrNull { canonicalKey(it.id) == targetId } ?: return null
        val stateByCatalogId = trainStates.associateBy { it.catalogId }
        val pointsById = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = spottings,
            rarityByCatalogId = rarityByCatalogId,
            rules = rules,
        )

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

        val validPhotoFile = SpottingPhotoFileValidator.resolveValidPhotoFile(
            fileName = spot.photoFileName,
            photoFileStore = photoFileStore,
        )
        val hasMissingOrInvalidPhoto = spot.hasPhoto && validPhotoFile == null
        val coverSpottingId = UuidNormalizer.normalizeOrNull(persistedTrain?.customCoverSpottingId)
        val isCustomCoverRef = coverSpottingId != null &&
            UuidNormalizer.normalizeOrNull(spot.id) == coverSpottingId
        val isCustomCover = status == LogbookEntryStatus.REGULAR &&
            validPhotoFile != null &&
            isCustomCoverRef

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

        return SpottingDetailDataPayload(
            spotting = spot,
            train = catalogTrain,
            activeTrains = activeTrains,
            status = status,
            title = title,
            seriesCode = seriesCode,
            earnedXp = pointsById[canonicalKey(spot.id)] ?: 0,
            photoFile = validPhotoFile,
            hasMissingOrInvalidPhoto = hasMissingOrInvalidPhoto,
            isCustomCover = isCustomCover,
            isCustomCoverReferenceOnTrain = isCustomCoverRef,
            canSetAsCustomCover = status == LogbookEntryStatus.REGULAR &&
                catalogTrain != null &&
                validPhotoFile != null,
        )
    }

    private fun ImageProcessingError.toGermanMessage(): String = when (this) {
        ImageProcessingError.FILE_NOT_FOUND -> "Die ausgewählte Bilddatei wurde nicht gefunden."
        ImageProcessingError.UNSUPPORTED_OR_CORRUPTED ->
            "Das Bild konnte nicht gelesen werden oder ist beschädigt."

        ImageProcessingError.OUT_OF_MEMORY -> "Nicht genügend Speicher, um das Foto zu verarbeiten."
        ImageProcessingError.IO_ERROR -> "Beim Laden des Fotos ist ein Fehler aufgetreten."
    }

    private fun canonicalKey(id: String): String =
        UuidNormalizer.normalizeOrNull(id) ?: id.trim().lowercase(Locale.ROOT)

    companion object {
        private const val KEY_EDIT_ACTIVE = "spotting_detail_edit_active"
        private const val KEY_EDIT_SELECTED_CATALOG_ID = "spotting_detail_edit_selected_catalog_id"
        private const val KEY_EDIT_SPOTTED_AT_EPOCH_MS = "spotting_detail_edit_spotted_at_epoch_ms"
        private const val KEY_EDIT_STATION = "spotting_detail_edit_station"
        private const val KEY_EDIT_TZ = "spotting_detail_edit_tz"
        private const val KEY_EDIT_NOTES = "spotting_detail_edit_notes"
        private const val KEY_EDIT_PHOTO_MODE = "spotting_detail_edit_photo_mode"
        private const val KEY_EDIT_REPLACE_PHOTO_PATH = "spotting_detail_edit_replace_photo_path"
        private const val KEY_EDIT_REPLACE_WIDTH = "spotting_detail_edit_replace_width"
        private const val KEY_EDIT_REPLACE_HEIGHT = "spotting_detail_edit_replace_height"
        private const val KEY_PENDING_CAMERA_CAPTURE_PATH = "spotting_detail_pending_camera_capture_path"

        private const val PHOTO_MODE_KEEP = "KEEP"
        private const val PHOTO_MODE_REMOVE = "REMOVE"
        private const val PHOTO_MODE_REPLACE = "REPLACE"

        fun factory(
            spottingId: String,
            catalogRepository: SharedCatalogRepository,
            spottingRepository: SpottingRepositoryContract,
            photoFileStore: PhotoFileStore,
            imageProcessor: SpottingImageProcessorContract,
            gamificationRulesProvider: suspend () -> GamificationRulesDto,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(
                modelClass: Class<T>,
                extras: CreationExtras,
            ): T {
                require(modelClass.isAssignableFrom(SpottingDetailViewModel::class.java)) {
                    "Unbekannte ViewModel-Klasse: ${modelClass.name}"
                }
                return SpottingDetailViewModel(
                    spottingId = spottingId,
                    catalogRepository = catalogRepository,
                    spottingRepository = spottingRepository,
                    photoFileStore = photoFileStore,
                    imageProcessor = imageProcessor,
                    gamificationRulesProvider = gamificationRulesProvider,
                    savedStateHandle = extras.createSavedStateHandle(),
                ) as T
            }
        }
    }
}
