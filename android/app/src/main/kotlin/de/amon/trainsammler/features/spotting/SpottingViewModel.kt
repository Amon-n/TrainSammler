package de.amon.trainsammler.features.spotting

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import de.amon.trainsammler.data.location.LocationFetchResult
import de.amon.trainsammler.data.location.SpottingLocationProviderContract
import de.amon.trainsammler.data.media.ImageProcessingError
import de.amon.trainsammler.data.media.ImageProcessingResult
import de.amon.trainsammler.data.media.SpottingImageProcessorContract
import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.repository.SharedCatalogRepository
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.CreateUnidentifiedSpottingRequest
import de.amon.trainsammler.domain.spotting.IdentificationResult
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.domain.spotting.TzNormalizer
import de.amon.trainsammler.navigation.SpottingLaunchAction
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LocationStatusKind {
    IDLE,
    LOCATING,
    SUCCESS,
    APPROXIMATE,
    PERMISSION_DENIED,
    SERVICE_DISABLED,
    UNAVAILABLE,
}

data class SpottingSaveFeedback(
    val earnedPoints: Int,
    val isFirstCatch: Boolean,
    val isNewTzUnit: Boolean,
    val isUnidentified: Boolean,
    val trainDisplayTitle: String?,
)

sealed interface SpottingUiEvent {
    data object LaunchCamera : SpottingUiEvent
    data object LaunchGalleryPicker : SpottingUiEvent
    data object RequestLocationPermission : SpottingUiEvent
    data object ShowCameraUnavailable : SpottingUiEvent
    data object NavigateBack : SpottingUiEvent
    data class SaveSucceeded(val feedback: SpottingSaveFeedback) : SpottingUiEvent
}

data class SpottingUiState(
    val isLoadingCatalog: Boolean = true,
    val catalogLoadError: String? = null,
    val activeTrains: List<CatalogTrain> = emptyList(),
    val isCameraAvailable: Boolean = false,
    val draftPhotoPath: String? = null,
    val isProcessingPhoto: Boolean = false,
    val photoCameFromGallery: Boolean = false,
    val selectedTrain: CatalogTrain? = null,
    val isUnidentified: Boolean = false,
    val spottedAtEpochMs: Long = System.currentTimeMillis(),
    val dateWasManuallyChanged: Boolean = false,
    val stationName: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isApproximateLocation: Boolean = false,
    val locationStatus: LocationStatusKind = LocationStatusKind.IDLE,
    val tzNumber: String = "",
    val notes: String = "",
    val expectedReward: IdentificationResult? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val showTrainPicker: Boolean = false,
    val showUnsavedChangesDialog: Boolean = false,
    val saveFeedback: SpottingSaveFeedback? = null,
    val canSave: Boolean = false,
    val hasUnsavedChanges: Boolean = false,
)

/**
 * SavedStateHandle-gestützter ViewModel für die Sichtungserfassung.
 * Speichert im [SavedStateHandle] ausschließlich primitive Werte und den Temp-Dateipfad
 * (`draftPhotoPath`), niemals Bitmaps oder ByteArrays.
 */
class SpottingViewModel(
    private val savedStateHandle: SavedStateHandle,
    preselectedCatalogId: String?,
    private val launchAction: SpottingLaunchAction,
    private val catalogRepository: SharedCatalogRepository,
    private val spottingRepository: SpottingRepositoryContract,
    private val imageProcessor: SpottingImageProcessorContract,
    private val locationProvider: SpottingLocationProviderContract,
    private val gamificationRulesProvider: suspend () -> GamificationRulesDto,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val normalizedPreselectedCatalogId: String? = preselectedCatalogId
        ?.trim()
        ?.takeIf { it.isNotEmpty() && it != CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID }

    private val _uiState = MutableStateFlow(buildInitialUiState())
    val uiState: StateFlow<SpottingUiState> = _uiState.asStateFlow()

    private val _events = Channel<SpottingUiEvent>(Channel.BUFFERED)
    val events: Flow<SpottingUiEvent> = _events.receiveAsFlow()

    private var cachedTrains: List<CatalogTrain> = emptyList()
    private var cachedSpottings: List<SpottingRecord> = emptyList()
    private var cachedRules: GamificationRulesDto? = null
    private var legacyCatalogId: String = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID

    private var locationFetchJob: Job? = null
    private var locationRequestGeneration: Long = 0L
    private var draftSessionGeneration: Long = 0L
    private var pendingPermissionIsExplicitUserClick: Boolean = false

    init {
        val protectedPaths = buildSet {
            savedStateHandle.get<String>(KEY_DRAFT_PHOTO_PATH)?.let(::add)
            savedStateHandle.get<String>(KEY_PENDING_CAMERA_CAPTURE_PATH)?.let(::add)
        }
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                imageProcessor.cleanupStaleCameraCaptures(excludedPaths = protectedPaths)
            }
        }
        loadCatalogAndRewards()
        observeSpottingsForXpPreview()
        handleInitialLaunchActionIfNeeded()
        maybeAutoFetchLocationOnStart()
    }

    override fun onCleared() {
        super.onCleared()
        // Wird nur aufgerufen, wenn der NavBackStackEntry dauerhaft entfernt wird (nicht bei Rotation/Process-Death).
        val draftPath = savedStateHandle.get<String>(KEY_DRAFT_PHOTO_PATH)
        val pendingPath = savedStateHandle.get<String>(KEY_PENDING_CAMERA_CAPTURE_PATH)
        draftPath?.let { runCatching { imageProcessor.deleteTemporaryCapture(File(it)) } }
        if (pendingPath != null && pendingPath != draftPath) {
            runCatching { imageProcessor.deleteTemporaryCapture(File(pendingPath)) }
        }
    }

    private fun buildInitialUiState(): SpottingUiState {
        val hasDraftInitialized = savedStateHandle.get<Boolean>(KEY_DRAFT_INITIALIZED) == true
        if (!hasDraftInitialized) {
            savedStateHandle[KEY_DRAFT_INITIALIZED] = true
            savedStateHandle[KEY_SPOTTED_AT_EPOCH_MS] = nowProvider()
            savedStateHandle[KEY_SELECTED_CATALOG_ID] = if (launchAction == SpottingLaunchAction.UNIDENTIFIED) {
                null
            } else {
                normalizedPreselectedCatalogId
            }
            savedStateHandle[KEY_IS_UNIDENTIFIED] = launchAction == SpottingLaunchAction.UNIDENTIFIED
            savedStateHandle[KEY_DATE_WAS_MANUALLY_CHANGED] = false
            savedStateHandle[KEY_LOCATION_WAS_MANUALLY_SET] = false
            savedStateHandle[KEY_PHOTO_CAME_FROM_GALLERY] = false
            savedStateHandle[KEY_IS_APPROXIMATE_LOCATION] = false
            savedStateHandle[KEY_STATION_NAME] = ""
            savedStateHandle[KEY_TZ_NUMBER] = ""
            savedStateHandle[KEY_NOTES] = ""
        }

        val cameraAvailable = runCatching { imageProcessor.isCameraAppAvailable() }.getOrDefault(false)
        val photoPath = savedStateHandle.get<String>(KEY_DRAFT_PHOTO_PATH)?.takeIf { File(it).isFile }
        val isUnidentified = savedStateHandle.get<Boolean>(KEY_IS_UNIDENTIFIED) == true
        val spottedAt = savedStateHandle.get<Long>(KEY_SPOTTED_AT_EPOCH_MS) ?: nowProvider()
        val dateManual = savedStateHandle.get<Boolean>(KEY_DATE_WAS_MANUALLY_CHANGED) == true
        val stationName = savedStateHandle.get<String>(KEY_STATION_NAME).orEmpty()
        val lat = savedStateHandle.get<Double>(KEY_LATITUDE)
        val lon = savedStateHandle.get<Double>(KEY_LONGITUDE)
        val isApprox = savedStateHandle.get<Boolean>(KEY_IS_APPROXIMATE_LOCATION) == true
        val tzNumber = savedStateHandle.get<String>(KEY_TZ_NUMBER).orEmpty()
        val notes = savedStateHandle.get<String>(KEY_NOTES).orEmpty()
        val fromGallery = savedStateHandle.get<Boolean>(KEY_PHOTO_CAME_FROM_GALLERY) == true

        val state = SpottingUiState(
            isLoadingCatalog = true,
            isCameraAvailable = cameraAvailable,
            draftPhotoPath = photoPath,
            photoCameFromGallery = fromGallery,
            isUnidentified = isUnidentified,
            spottedAtEpochMs = spottedAt,
            dateWasManuallyChanged = dateManual,
            stationName = stationName,
            latitude = lat,
            longitude = lon,
            isApproximateLocation = isApprox,
            locationStatus = when {
                lat != null && lon != null && isApprox -> LocationStatusKind.APPROXIMATE
                lat != null && lon != null -> LocationStatusKind.SUCCESS
                else -> LocationStatusKind.IDLE
            },
            tzNumber = tzNumber,
            notes = notes,
        )
        return state.withDerivedFlags()
    }

    private fun handleInitialLaunchActionIfNeeded() {
        if (savedStateHandle.get<Boolean>(KEY_LAUNCH_ACTION_HANDLED) == true) return
        savedStateHandle[KEY_LAUNCH_ACTION_HANDLED] = true

        viewModelScope.launch {
            when (launchAction) {
                SpottingLaunchAction.CAMERA -> {
                    if (_uiState.value.isCameraAvailable) {
                        _events.send(SpottingUiEvent.LaunchCamera)
                    } else {
                        _events.send(SpottingUiEvent.ShowCameraUnavailable)
                    }
                }
                SpottingLaunchAction.GALLERY -> {
                    _events.send(SpottingUiEvent.LaunchGalleryPicker)
                }
                SpottingLaunchAction.TRAIN_PICKER -> {
                    _uiState.update { it.copy(showTrainPicker = true) }
                }
                SpottingLaunchAction.UNIDENTIFIED,
                SpottingLaunchAction.FORM,
                -> Unit
            }
        }
    }

    private fun isAutoLocationStillEligible(): Boolean {
        val current = _uiState.value
        val isManualLocation = savedStateHandle.get<Boolean>(KEY_LOCATION_WAS_MANUALLY_SET) == true
        return !current.isSaving &&
            !current.photoCameFromGallery &&
            !current.dateWasManuallyChanged &&
            !isManualLocation &&
            current.latitude == null &&
            current.longitude == null &&
            current.stationName.isBlank()
    }

    private fun cancelInFlightLocationRequest() {
        locationRequestGeneration += 1L
        pendingPermissionIsExplicitUserClick = false
        locationFetchJob?.cancel()
        locationFetchJob = null
        if (_uiState.value.locationStatus == LocationStatusKind.LOCATING) {
            _uiState.update { state ->
                val fallbackStatus = when {
                    state.latitude != null && state.longitude != null && state.isApproximateLocation ->
                        LocationStatusKind.APPROXIMATE
                    state.latitude != null && state.longitude != null ->
                        LocationStatusKind.SUCCESS
                    else ->
                        LocationStatusKind.IDLE
                }
                state.copy(locationStatus = fallbackStatus)
            }
        }
    }

    private fun maybeAutoFetchLocationOnStart() {
        if (savedStateHandle.get<Boolean>(KEY_AUTO_LOCATION_ATTEMPTED) == true) return
        if (!isAutoLocationStillEligible()) return

        // Bei direktem Kamera- oder Galerie-Start nicht sofort einen Berechtigungsdialog
        // vor die Medienaktion legen; erst wenn bereits eine Berechtigung vorliegt.
        if (launchAction == SpottingLaunchAction.GALLERY) return

        savedStateHandle[KEY_AUTO_LOCATION_ATTEMPTED] = true
        if (locationProvider.hasLocationPermission()) {
            fetchCurrentLocation(isExplicitUserAction = false)
        } else if (launchAction != SpottingLaunchAction.CAMERA) {
            pendingPermissionIsExplicitUserClick = false
            viewModelScope.launch {
                _events.send(SpottingUiEvent.RequestLocationPermission)
            }
        }
    }

    private fun loadCatalogAndRewards() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCatalog = true, catalogLoadError = null) }
            try {
                val (snapshot, rules) = withContext(ioDispatcher) {
                    catalogRepository.loadCatalogSnapshot() to gamificationRulesProvider()
                }
                legacyCatalogId = snapshot.legacy423430CatalogId
                cachedTrains = snapshot.trains.filter {
                    it.catalogId != legacyCatalogId &&
                        it.catalogId != CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID
                }
                cachedRules = rules

                val selectedId = savedStateHandle.get<String>(KEY_SELECTED_CATALOG_ID)
                val selectedTrain = cachedTrains.firstOrNull { it.catalogId == selectedId }
                if (selectedId != null && selectedTrain == null) {
                    savedStateHandle[KEY_SELECTED_CATALOG_ID] = null
                }

                _uiState.update { state ->
                    state.copy(
                        isLoadingCatalog = false,
                        catalogLoadError = null,
                        activeTrains = cachedTrains,
                        selectedTrain = selectedTrain,
                        expectedReward = computeExpectedReward(selectedTrain, state.tzNumber),
                    ).withDerivedFlags()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingCatalog = false,
                        catalogLoadError = e.message ?: "Der Katalog konnte nicht geladen werden.",
                    ).withDerivedFlags()
                }
            }
        }
    }

    private fun observeSpottingsForXpPreview() {
        viewModelScope.launch {
            runCatching {
                spottingRepository.observeAllSpottings().collect { spottings ->
                    cachedSpottings = spottings
                    _uiState.update { state ->
                        state.copy(
                            expectedReward = computeExpectedReward(state.selectedTrain, state.tzNumber),
                        )
                    }
                }
            }
        }
    }

    fun retryLoadCatalog() {
        loadCatalogAndRewards()
    }

    fun openTrainPicker() {
        _uiState.update { it.copy(showTrainPicker = true) }
    }

    fun dismissTrainPicker() {
        _uiState.update { it.copy(showTrainPicker = false) }
    }

    fun selectTrain(train: CatalogTrain) {
        if (train.catalogId == legacyCatalogId ||
            train.catalogId == CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID
        ) {
            return
        }
        savedStateHandle[KEY_SELECTED_CATALOG_ID] = train.catalogId
        savedStateHandle[KEY_IS_UNIDENTIFIED] = false
        _uiState.update { state ->
            state.copy(
                selectedTrain = train,
                isUnidentified = false,
                showTrainPicker = false,
                errorMessage = null,
                expectedReward = computeExpectedReward(train, state.tzNumber),
            ).withDerivedFlags()
        }
    }

    fun selectUnidentified() {
        savedStateHandle[KEY_SELECTED_CATALOG_ID] = null
        savedStateHandle[KEY_IS_UNIDENTIFIED] = true
        _uiState.update { state ->
            state.copy(
                selectedTrain = null,
                isUnidentified = true,
                showTrainPicker = false,
                errorMessage = null,
                expectedReward = null,
            ).withDerivedFlags()
        }
    }

    fun requestCameraCapture() {
        viewModelScope.launch {
            if (_uiState.value.isCameraAvailable) {
                _events.send(SpottingUiEvent.LaunchCamera)
            } else {
                _events.send(SpottingUiEvent.ShowCameraUnavailable)
            }
        }
    }

    fun requestGalleryPicker() {
        viewModelScope.launch {
            _events.send(SpottingUiEvent.LaunchGalleryPicker)
        }
    }

    fun createCameraCaptureUri(): Uri? {
        return try {
            val file = imageProcessor.createTemporaryCameraCaptureFile()
            savedStateHandle[KEY_PENDING_CAMERA_CAPTURE_PATH] = file.absolutePath
            imageProcessor.getUriForCameraCapture(file)
        } catch (_: Exception) {
            _uiState.update {
                it.copy(errorMessage = "Die Kamera konnte nicht vorbereitet werden.")
            }
            null
        }
    }

    fun onCameraCaptureResult(success: Boolean) {
        val pendingPath = savedStateHandle.get<String>(KEY_PENDING_CAMERA_CAPTURE_PATH)
        savedStateHandle[KEY_PENDING_CAMERA_CAPTURE_PATH] = null
        val rawFile = pendingPath?.let(::File)

        if (!success) {
            if (rawFile != null) {
                viewModelScope.launch(ioDispatcher) {
                    imageProcessor.deleteTemporaryCapture(rawFile)
                }
            }
            val current = _uiState.value
            if (launchAction == SpottingLaunchAction.CAMERA && !current.hasUnsavedChanges) {
                viewModelScope.launch {
                    _events.send(SpottingUiEvent.NavigateBack)
                }
            }
            return
        }

        if (rawFile == null || !rawFile.isFile) {
            _uiState.update {
                it.copy(errorMessage = "Das aufgenommene Foto konnte nicht gelesen werden.")
            }
            return
        }

        processCapturedOrPickedPhoto(
            fromGallery = false,
            rawCameraFile = rawFile,
            processorCall = { imageProcessor.processImageFile(rawFile) },
        )
    }

    fun onGalleryImagePicked(uri: Uri?) {
        if (uri == null) return
        cancelInFlightLocationRequest()
        processCapturedOrPickedPhoto(
            fromGallery = true,
            rawCameraFile = null,
            processorCall = { imageProcessor.processImageUri(uri) },
        )
    }

    private fun processCapturedOrPickedPhoto(
        fromGallery: Boolean,
        rawCameraFile: File?,
        processorCall: suspend () -> ImageProcessingResult,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingPhoto = true, errorMessage = null) }
            try {
                val result = withContext(ioDispatcher) { processorCall() }
                when (result) {
                    is ImageProcessingResult.Success -> {
                        val newTempFile = withContext(ioDispatcher) {
                            val file = imageProcessor.createTemporaryCameraCaptureFile()
                            try {
                                file.writeBytes(result.jpegBytes)
                                file
                            } catch (e: IOException) {
                                imageProcessor.deleteTemporaryCapture(file)
                                throw e
                            }
                        }

                        val previousPath = savedStateHandle.get<String>(KEY_DRAFT_PHOTO_PATH)
                        savedStateHandle[KEY_DRAFT_PHOTO_PATH] = newTempFile.absolutePath
                        savedStateHandle[KEY_PHOTO_CAME_FROM_GALLERY] = fromGallery

                        if (fromGallery) {
                            // Bei Galerie-Import niemals still den aktuellen GPS-Standort zuweisen.
                            val isManualLocation = savedStateHandle.get<Boolean>(KEY_LOCATION_WAS_MANUALLY_SET) == true
                            if (!isManualLocation) {
                                savedStateHandle[KEY_LATITUDE] = null
                                savedStateHandle[KEY_LONGITUDE] = null
                                savedStateHandle[KEY_IS_APPROXIMATE_LOCATION] = false
                            }
                        }

                        withContext(ioDispatcher) {
                            if (previousPath != null && previousPath != newTempFile.absolutePath) {
                                imageProcessor.deleteTemporaryCapture(File(previousPath))
                            }
                            if (rawCameraFile != null && rawCameraFile.absolutePath != newTempFile.absolutePath) {
                                imageProcessor.deleteTemporaryCapture(rawCameraFile)
                            }
                        }

                        _uiState.update { state ->
                            val keepManualLocation = savedStateHandle.get<Boolean>(KEY_LOCATION_WAS_MANUALLY_SET) == true
                            state.copy(
                                isProcessingPhoto = false,
                                draftPhotoPath = newTempFile.absolutePath,
                                photoCameFromGallery = fromGallery,
                                latitude = if (fromGallery && !keepManualLocation) null else state.latitude,
                                longitude = if (fromGallery && !keepManualLocation) null else state.longitude,
                                isApproximateLocation = if (fromGallery && !keepManualLocation) false else state.isApproximateLocation,
                                locationStatus = if (fromGallery && !keepManualLocation) LocationStatusKind.IDLE else state.locationStatus,
                                errorMessage = null,
                            ).withDerivedFlags()
                        }

                        // Bei direktem Kamera-Start nach erfolgreichem Foto GPS nur holen, falls bereits erlaubt.
                        if (!fromGallery &&
                            isAutoLocationStillEligible() &&
                            locationProvider.hasLocationPermission()
                        ) {
                            fetchCurrentLocation(isExplicitUserAction = false)
                        }
                    }

                    is ImageProcessingResult.Failure -> {
                        if (rawCameraFile != null) {
                            withContext(ioDispatcher) {
                                imageProcessor.deleteTemporaryCapture(rawCameraFile)
                            }
                        }
                        _uiState.update {
                            it.copy(
                                isProcessingPhoto = false,
                                errorMessage = mapImageError(result.reason),
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                if (rawCameraFile != null) {
                    withContext(ioDispatcher) {
                        imageProcessor.deleteTemporaryCapture(rawCameraFile)
                    }
                }
                _uiState.update {
                    it.copy(
                        isProcessingPhoto = false,
                        errorMessage = "Das Foto konnte nicht verarbeitet werden.",
                    )
                }
            }
        }
    }

    fun removePhoto() {
        val oldPath = savedStateHandle.get<String>(KEY_DRAFT_PHOTO_PATH)
        savedStateHandle[KEY_DRAFT_PHOTO_PATH] = null
        savedStateHandle[KEY_PHOTO_CAME_FROM_GALLERY] = false
        if (oldPath != null) {
            viewModelScope.launch(ioDispatcher) {
                imageProcessor.deleteTemporaryCapture(File(oldPath))
            }
        }
        _uiState.update { state ->
            state.copy(
                draftPhotoPath = null,
                photoCameFromGallery = false,
            ).withDerivedFlags()
        }
    }

    fun onStationNameChanged(newName: String) {
        cancelInFlightLocationRequest()
        savedStateHandle[KEY_STATION_NAME] = newName
        savedStateHandle[KEY_LOCATION_WAS_MANUALLY_SET] = newName.isNotBlank()
        if (newName.isNotBlank()) {
            savedStateHandle[KEY_LATITUDE] = null
            savedStateHandle[KEY_LONGITUDE] = null
            savedStateHandle[KEY_IS_APPROXIMATE_LOCATION] = false
        }
        _uiState.update { state ->
            state.copy(
                stationName = newName,
                latitude = if (newName.isNotBlank()) null else state.latitude,
                longitude = if (newName.isNotBlank()) null else state.longitude,
                isApproximateLocation = if (newName.isNotBlank()) false else state.isApproximateLocation,
                locationStatus = if (newName.isNotBlank()) LocationStatusKind.IDLE else state.locationStatus,
            ).withDerivedFlags()
        }
    }

    fun onTzNumberChanged(newTz: String) {
        savedStateHandle[KEY_TZ_NUMBER] = newTz
        _uiState.update { state ->
            state.copy(
                tzNumber = newTz,
                expectedReward = computeExpectedReward(state.selectedTrain, newTz),
            ).withDerivedFlags()
        }
    }

    fun onNotesChanged(newNotes: String) {
        savedStateHandle[KEY_NOTES] = newNotes
        _uiState.update { state ->
            state.copy(notes = newNotes).withDerivedFlags()
        }
    }

    fun onSpottedAtChanged(newEpochMs: Long) {
        cancelInFlightLocationRequest()
        savedStateHandle[KEY_SPOTTED_AT_EPOCH_MS] = newEpochMs
        savedStateHandle[KEY_DATE_WAS_MANUALLY_CHANGED] = true
        _uiState.update { state ->
            state.copy(
                spottedAtEpochMs = newEpochMs,
                dateWasManuallyChanged = true,
            ).withDerivedFlags()
        }
    }

    fun onGpsButtonClicked() {
        if (_uiState.value.isSaving) return
        if (locationProvider.hasLocationPermission()) {
            pendingPermissionIsExplicitUserClick = false
            fetchCurrentLocation(isExplicitUserAction = true)
        } else {
            pendingPermissionIsExplicitUserClick = true
            viewModelScope.launch {
                _events.send(SpottingUiEvent.RequestLocationPermission)
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        val explicit = pendingPermissionIsExplicitUserClick
        pendingPermissionIsExplicitUserClick = false
        if (_uiState.value.isSaving) return

        if (granted) {
            if (!explicit && !isAutoLocationStillEligible()) {
                return
            }
            fetchCurrentLocation(isExplicitUserAction = explicit)
        } else {
            val isManualLocation = savedStateHandle.get<Boolean>(KEY_LOCATION_WAS_MANUALLY_SET) == true
            if (!isManualLocation || explicit) {
                _uiState.update {
                    it.copy(locationStatus = LocationStatusKind.PERMISSION_DENIED)
                }
            }
        }
    }

    private fun fetchCurrentLocation(isExplicitUserAction: Boolean) {
        locationFetchJob?.cancel()
        val requestGeneration = ++locationRequestGeneration
        val sessionGeneration = draftSessionGeneration
        val stationSnapshotAtStart = _uiState.value.stationName
        val manualSnapshotAtStart = savedStateHandle.get<Boolean>(KEY_LOCATION_WAS_MANUALLY_SET) == true

        locationFetchJob = viewModelScope.launch {
            _uiState.update { it.copy(locationStatus = LocationStatusKind.LOCATING) }
            val result = withContext(ioDispatcher) {
                locationProvider.fetchCurrentLocation()
            }

            // Verspätete Antworten nach Nutzeränderungen, Galerie-Import, Datumsänderung,
            // neuen Standortanfragen oder Abschluss/Abbruch der Erfassung strikt verwerfen.
            if (requestGeneration != locationRequestGeneration ||
                sessionGeneration != draftSessionGeneration ||
                _uiState.value.isSaving
            ) {
                return@launch
            }

            val isManualNow = savedStateHandle.get<Boolean>(KEY_LOCATION_WAS_MANUALLY_SET) == true
            val manualChangedDuringFlight = isManualNow &&
                (!isExplicitUserAction || !manualSnapshotAtStart || _uiState.value.stationName != stationSnapshotAtStart)
            if (manualChangedDuringFlight) {
                return@launch
            }
            if (!isExplicitUserAction && !isAutoLocationStillEligible()) {
                _uiState.update { it.copy(locationStatus = LocationStatusKind.IDLE) }
                return@launch
            }

            when (result) {
                is LocationFetchResult.Success -> {
                    val sanitizedPlace = result.placeName?.let { locationProvider.sanitizeStationName(it) }
                    savedStateHandle[KEY_LATITUDE] = result.latitude
                    savedStateHandle[KEY_LONGITUDE] = result.longitude
                    savedStateHandle[KEY_IS_APPROXIMATE_LOCATION] = result.isApproximate
                    // Manuell eingetragener Bahnhof bleibt erhalten; Koordinaten ergänzen nur auf expliziten Klick.
                    val keepExistingStationText = _uiState.value.stationName.isNotBlank()
                    if (!keepExistingStationText && sanitizedPlace != null) {
                        savedStateHandle[KEY_STATION_NAME] = sanitizedPlace
                        savedStateHandle[KEY_LOCATION_WAS_MANUALLY_SET] = false
                    } else if (!keepExistingStationText) {
                        savedStateHandle[KEY_LOCATION_WAS_MANUALLY_SET] = false
                    }
                    _uiState.update { state ->
                        val resolvedStation = if (state.stationName.isNotBlank()) {
                            state.stationName
                        } else {
                            sanitizedPlace.orEmpty()
                        }
                        state.copy(
                            latitude = result.latitude,
                            longitude = result.longitude,
                            isApproximateLocation = result.isApproximate,
                            stationName = resolvedStation,
                            locationStatus = if (result.isApproximate) {
                                LocationStatusKind.APPROXIMATE
                            } else {
                                LocationStatusKind.SUCCESS
                            },
                        ).withDerivedFlags()
                    }
                }
                LocationFetchResult.PermissionDenied -> {
                    _uiState.update { it.copy(locationStatus = LocationStatusKind.PERMISSION_DENIED) }
                }
                LocationFetchResult.ServiceDisabled -> {
                    _uiState.update { it.copy(locationStatus = LocationStatusKind.SERVICE_DISABLED) }
                }
                LocationFetchResult.StaleOrUnavailable,
                LocationFetchResult.Timeout,
                -> {
                    _uiState.update { it.copy(locationStatus = LocationStatusKind.UNAVAILABLE) }
                }
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun onBackRequested() {
        if (_uiState.value.isSaving) return
        if (_uiState.value.saveFeedback != null) {
            onSaveFeedbackConsumed()
            return
        }
        if (_uiState.value.hasUnsavedChanges) {
            _uiState.update { it.copy(showUnsavedChangesDialog = true) }
        } else {
            discardDraftAndNavigateBack()
        }
    }

    fun onSaveFeedbackConsumed() {
        var hadFeedback = false
        _uiState.update { current ->
            if (current.saveFeedback != null) {
                hadFeedback = true
                current.copy(saveFeedback = null)
            } else {
                current
            }
        }
        if (hadFeedback) {
            viewModelScope.launch {
                _events.send(SpottingUiEvent.NavigateBack)
            }
        }
    }

    fun dismissUnsavedChangesDialog() {
        _uiState.update { it.copy(showUnsavedChangesDialog = false) }
    }

    fun discardDraftAndNavigateBack() {
        val photoPath = savedStateHandle.get<String>(KEY_DRAFT_PHOTO_PATH)
        val pendingPath = savedStateHandle.get<String>(KEY_PENDING_CAMERA_CAPTURE_PATH)
        clearDraftState()
        viewModelScope.launch {
            withContext(ioDispatcher) {
                photoPath?.let { imageProcessor.deleteTemporaryCapture(File(it)) }
                pendingPath?.let { imageProcessor.deleteTemporaryCapture(File(it)) }
            }
            _uiState.update { it.copy(showUnsavedChangesDialog = false) }
            _events.send(SpottingUiEvent.NavigateBack)
        }
    }

    fun save() {
        val current = _uiState.value
        if (current.isSaving || current.isProcessingPhoto) return

        val selectedTrain = current.selectedTrain
        if (selectedTrain == null && !current.isUnidentified) {
            _uiState.update {
                it.copy(errorMessage = "Bitte wähle eine Baureihe oder „Später bestimmen“.")
            }
            return
        }

        val notesToSave = TzNormalizer.normalizeOptionalText(current.notes)
        val photoPath = current.draftPhotoPath
        if (selectedTrain == null && photoPath == null && notesToSave == null) {
            _uiState.update {
                it.copy(
                    errorMessage = "Für eine unbestimmte Sichtung wird ein Foto oder eine aussagekräftige Notiz benötigt.",
                )
            }
            return
        }

        cancelInFlightLocationRequest()
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }

        viewModelScope.launch {
            try {
                val photoBytes: ByteArray? = if (photoPath != null) {
                    val loadedBytes = withContext(ioDispatcher) {
                        runCatching {
                            val file = File(photoPath)
                            if (file.isFile && file.canRead()) {
                                file.readBytes().takeIf { hasJpegHeader(it) }
                            } else {
                                null
                            }
                        }.getOrNull()
                    }
                    if (loadedBytes == null) {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                errorMessage = "Das ausgewählte Foto ist nicht mehr verfügbar oder konnte nicht gelesen werden. Bitte nimm es erneut auf oder entferne das Foto bewusst.",
                            )
                        }
                        return@launch
                    }
                    loadedBytes
                } else {
                    null
                }

                if (selectedTrain == null && photoBytes == null && notesToSave == null) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = "Für eine unbestimmte Sichtung wird ein Foto oder eine aussagekräftige Notiz benötigt.",
                        )
                    }
                    return@launch
                }

                val stationToSave = TzNormalizer.normalizeOptionalText(current.stationName)
                val latToSave = if (stationToSave != null &&
                    savedStateHandle.get<Boolean>(KEY_LOCATION_WAS_MANUALLY_SET) == true &&
                    current.latitude == null
                ) {
                    null
                } else {
                    current.latitude
                }
                val lonToSave = if (latToSave == null) null else current.longitude

                val feedback = if (selectedTrain != null) {
                    val tzToSave = TzNormalizer.normalize(current.tzNumber)
                    val saved = withContext(ioDispatcher) {
                        spottingRepository.saveSpotting(
                            CreateSpottingRequest(
                                trainCatalogId = selectedTrain.catalogId,
                                spottedAtEpochMs = current.spottedAtEpochMs,
                                tzNumber = tzToSave,
                                latitude = latToSave,
                                longitude = lonToSave,
                                stationOrLocationName = stationToSave,
                                notes = notesToSave,
                                photoBytes = photoBytes,
                            ),
                        )
                    }
                    SpottingSaveFeedback(
                        earnedPoints = saved.reward.earnedPoints,
                        isFirstCatch = saved.reward.isFirstCatch,
                        isNewTzUnit = saved.reward.isNewTzUnit,
                        isUnidentified = false,
                        trainDisplayTitle = selectedTrain.displayTitle,
                    )
                } else {
                    withContext(ioDispatcher) {
                        spottingRepository.saveUnidentifiedSpotting(
                            CreateUnidentifiedSpottingRequest(
                                spottedAtEpochMs = current.spottedAtEpochMs,
                                latitude = latToSave,
                                longitude = lonToSave,
                                stationOrLocationName = stationToSave,
                                notes = notesToSave,
                                photoBytes = photoBytes,
                            ),
                        )
                    }
                    SpottingSaveFeedback(
                        earnedPoints = 0,
                        isFirstCatch = false,
                        isNewTzUnit = false,
                        isUnidentified = true,
                        trainDisplayTitle = null,
                    )
                }

                // Temp-Dateien erst nach erfolgreichem DB-Commit bereinigen.
                withContext(ioDispatcher) {
                    photoPath?.let { imageProcessor.deleteTemporaryCapture(File(it)) }
                }
                clearDraftState()
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        saveFeedback = feedback,
                    ).withDerivedFlags()
                }
                _events.send(SpottingUiEvent.SaveSucceeded(feedback))
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.message ?: "Die Sichtung konnte nicht gespeichert werden.",
                    )
                }
            }
        }
    }

    private fun hasJpegHeader(bytes: ByteArray): Boolean {
        return bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
    }

    private fun clearDraftState() {
        draftSessionGeneration += 1L
        cancelInFlightLocationRequest()
        savedStateHandle[KEY_DRAFT_PHOTO_PATH] = null
        savedStateHandle[KEY_PENDING_CAMERA_CAPTURE_PATH] = null
        savedStateHandle[KEY_SELECTED_CATALOG_ID] = null
        savedStateHandle[KEY_IS_UNIDENTIFIED] = false
        savedStateHandle[KEY_DATE_WAS_MANUALLY_CHANGED] = false
        savedStateHandle[KEY_LOCATION_WAS_MANUALLY_SET] = false
        savedStateHandle[KEY_PHOTO_CAME_FROM_GALLERY] = false
        savedStateHandle[KEY_LATITUDE] = null
        savedStateHandle[KEY_LONGITUDE] = null
        savedStateHandle[KEY_IS_APPROXIMATE_LOCATION] = false
        savedStateHandle[KEY_STATION_NAME] = ""
        savedStateHandle[KEY_TZ_NUMBER] = ""
        savedStateHandle[KEY_NOTES] = ""
    }

    private fun computeExpectedReward(
        selectedTrain: CatalogTrain?,
        tzNumber: String,
    ): IdentificationResult? {
        val train = selectedTrain ?: return null
        val rules = cachedRules ?: return null
        val existingForTrain = cachedSpottings.filter {
            !it.isUnidentified && it.trainCatalogId == train.catalogId
        }
        return SpottingXpCalculator.calculateRewardForCandidate(
            rarity = train.rarity,
            tzNumber = tzNumber,
            existingSpottingsForTrain = existingForTrain,
            rules = rules,
        )
    }

    private fun SpottingUiState.withDerivedFlags(): SpottingUiState {
        // iOS-Parität (`QuickSpotView.swift`): Unbestimmte Sichtungen erfordern Foto ODER nicht leere Notiz.
        val hasContentForUnidentified = draftPhotoPath != null || notes.isNotBlank()
        val canSubmit = !isSaving && !isProcessingPhoto && (
            selectedTrain != null || (isUnidentified && hasContentForUnidentified)
        )
        val hasChanges = draftPhotoPath != null ||
            notes.isNotBlank() ||
            tzNumber.isNotBlank() ||
            stationName.isNotBlank() ||
            dateWasManuallyChanged ||
            (savedStateHandle.get<Boolean>(KEY_LOCATION_WAS_MANUALLY_SET) == true) ||
            (selectedTrain != null && selectedTrain.catalogId != normalizedPreselectedCatalogId) ||
            (isUnidentified && launchAction != SpottingLaunchAction.UNIDENTIFIED && hasContentForUnidentified)
        return copy(
            canSave = canSubmit,
            hasUnsavedChanges = hasChanges,
        )
    }

    private fun mapImageError(error: ImageProcessingError): String = when (error) {
        ImageProcessingError.FILE_NOT_FOUND -> "Die ausgewählte Bilddatei wurde nicht gefunden."
        ImageProcessingError.UNSUPPORTED_OR_CORRUPTED -> "Dieses Bildformat wird nicht unterstützt oder die Datei ist beschädigt."
        ImageProcessingError.OUT_OF_MEMORY -> "Das Bild ist zu groß für den verfügbaren Speicher."
        ImageProcessingError.IO_ERROR -> "Das Foto konnte nicht gelesen werden."
    }

    companion object {
        private const val KEY_DRAFT_INITIALIZED = "spotting_draft_initialized"
        private const val KEY_DRAFT_PHOTO_PATH = "spotting_draft_photo_path"
        private const val KEY_PENDING_CAMERA_CAPTURE_PATH = "spotting_pending_camera_capture_path"
        private const val KEY_SELECTED_CATALOG_ID = "spotting_selected_catalog_id"
        private const val KEY_IS_UNIDENTIFIED = "spotting_is_unidentified"
        private const val KEY_SPOTTED_AT_EPOCH_MS = "spotting_spotted_at_epoch_ms"
        private const val KEY_STATION_NAME = "spotting_station_name"
        private const val KEY_LATITUDE = "spotting_latitude"
        private const val KEY_LONGITUDE = "spotting_longitude"
        private const val KEY_IS_APPROXIMATE_LOCATION = "spotting_is_approximate_location"
        private const val KEY_TZ_NUMBER = "spotting_tz_number"
        private const val KEY_NOTES = "spotting_notes"
        private const val KEY_DATE_WAS_MANUALLY_CHANGED = "spotting_date_was_manually_changed"
        private const val KEY_LOCATION_WAS_MANUALLY_SET = "spotting_location_was_manually_set"
        private const val KEY_PHOTO_CAME_FROM_GALLERY = "spotting_photo_came_from_gallery"
        private const val KEY_LAUNCH_ACTION_HANDLED = "spotting_launch_action_handled"
        private const val KEY_AUTO_LOCATION_ATTEMPTED = "spotting_auto_location_attempted"

        fun factory(
            preselectedCatalogId: String?,
            launchAction: SpottingLaunchAction,
            catalogRepository: SharedCatalogRepository,
            spottingRepository: SpottingRepositoryContract,
            imageProcessor: SpottingImageProcessorContract,
            locationProvider: SpottingLocationProviderContract,
            gamificationRulesProvider: suspend () -> GamificationRulesDto,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(
                modelClass: Class<T>,
                extras: CreationExtras,
            ): T {
                require(modelClass.isAssignableFrom(SpottingViewModel::class.java)) {
                    "Unbekannte ViewModel-Klasse: ${modelClass.name}"
                }
                return SpottingViewModel(
                    savedStateHandle = extras.createSavedStateHandle(),
                    preselectedCatalogId = preselectedCatalogId,
                    launchAction = launchAction,
                    catalogRepository = catalogRepository,
                    spottingRepository = spottingRepository,
                    imageProcessor = imageProcessor,
                    locationProvider = locationProvider,
                    gamificationRulesProvider = gamificationRulesProvider,
                ) as T
            }
        }
    }
}
