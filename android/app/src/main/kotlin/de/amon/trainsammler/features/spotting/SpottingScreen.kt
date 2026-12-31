package de.amon.trainsammler.features.spotting

import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.components.RarityBadge
import de.amon.trainsammler.designsystem.components.TrainPhotoImage
import de.amon.trainsammler.designsystem.components.TrainSammlerErrorState
import de.amon.trainsammler.designsystem.components.TrainSammlerLoadingState
import de.amon.trainsammler.designsystem.icons.TrainSammlerIcons
import de.amon.trainsammler.designsystem.theme.TrainSammlerTheme
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import de.amon.trainsammler.domain.spotting.IdentificationResult
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun SpottingScreen(
    viewModel: SpottingViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val hapticFeedback = LocalHapticFeedback.current

    var showCameraUnavailableDialog by remember { mutableStateOf(false) }
    var didNavigateBack by remember { mutableStateOf(false) }
    val triggerNavigateBackOnce = {
        if (!didNavigateBack) {
            didNavigateBack = true
            onNavigateBack()
        }
    }
    val saveFeedback = uiState.saveFeedback

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        viewModel.onCameraCaptureResult(success)
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        viewModel.onGalleryImagePicked(uri)
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SpottingUiEvent.LaunchCamera -> {
                    val uri = viewModel.createCameraCaptureUri()
                    if (uri != null) {
                        cameraLauncher.launch(uri)
                    }
                }
                SpottingUiEvent.LaunchGalleryPicker -> {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                }
                SpottingUiEvent.RequestLocationPermission -> {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION,
                        ),
                    )
                }
                SpottingUiEvent.ShowCameraUnavailable -> {
                    showCameraUnavailableDialog = true
                }
                SpottingUiEvent.NavigateBack -> {
                    triggerNavigateBackOnce()
                }
                is SpottingUiEvent.SaveSucceeded -> {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        }
    }

    LaunchedEffect(saveFeedback) {
        if (saveFeedback != null) {
            delay(2_400L)
            viewModel.onSaveFeedbackConsumed()
        }
    }

    BackHandler(enabled = !uiState.isSaving) {
        viewModel.onBackRequested()
    }

    Box(modifier = modifier.fillMaxSize()) {
        SpottingScreenContent(
            state = uiState,
            onNavigateBack = viewModel::onBackRequested,
            onTakePhoto = viewModel::requestCameraCapture,
            onPickFromGallery = viewModel::requestGalleryPicker,
            onRemovePhoto = viewModel::removePhoto,
            onOpenTrainPicker = viewModel::openTrainPicker,
            onSelectUnidentified = viewModel::selectUnidentified,
            onStationNameChanged = viewModel::onStationNameChanged,
            onRequestGps = viewModel::onGpsButtonClicked,
            onSpottedAtChanged = viewModel::onSpottedAtChanged,
            onTzNumberChanged = viewModel::onTzNumberChanged,
            onNotesChanged = viewModel::onNotesChanged,
            onSave = viewModel::save,
            onRetryLoadCatalog = viewModel::retryLoadCatalog,
        )

        AnimatedVisibility(
            visible = saveFeedback != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            saveFeedback?.let { feedback ->
                SaveSuccessOverlay(
                    feedback = feedback,
                    onDone = viewModel::onSaveFeedbackConsumed,
                )
            }
        }
    }

    if (uiState.showTrainPicker) {
        TrainPickerBottomSheet(
            trains = uiState.activeTrains,
            selectedCatalogId = uiState.selectedTrain?.catalogId,
            title = stringResource(R.string.spotting_picker_title),
            onSelectTrain = viewModel::selectTrain,
            onDismiss = viewModel::dismissTrainPicker,
            allowUnidentifiedOption = true,
            onSelectUnidentified = viewModel::selectUnidentified,
        )
    }

    if (uiState.showUnsavedChangesDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissUnsavedChangesDialog,
            title = { Text(stringResource(R.string.spotting_unsaved_title)) },
            text = { Text(stringResource(R.string.spotting_unsaved_message)) },
            confirmButton = {
                TextButton(onClick = viewModel::discardDraftAndNavigateBack) {
                    Text(
                        text = stringResource(R.string.spotting_discard),
                        color = TrainSammlerTheme.colors.brandText,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissUnsavedChangesDialog) {
                    Text(stringResource(R.string.spotting_keep_editing))
                }
            },
        )
    }

    if (showCameraUnavailableDialog) {
        AlertDialog(
            onDismissRequest = { showCameraUnavailableDialog = false },
            title = { Text(stringResource(R.string.spotting_camera_unavailable_title)) },
            text = { Text(stringResource(R.string.spotting_camera_unavailable_message)) },
            confirmButton = {
                TextButton(onClick = { showCameraUnavailableDialog = false }) {
                    Text(stringResource(R.string.spotting_action_ok))
                }
            },
        )
    }

    uiState.errorMessage?.let { errorMsg ->
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            title = { Text(stringResource(R.string.spotting_title)) },
            text = { Text(errorMsg) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissError) {
                    Text(stringResource(R.string.spotting_action_ok))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpottingScreenContent(
    state: SpottingUiState,
    onNavigateBack: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
    onRemovePhoto: () -> Unit,
    onOpenTrainPicker: () -> Unit,
    onSelectUnidentified: () -> Unit,
    onStationNameChanged: (String) -> Unit,
    onRequestGps: () -> Unit,
    onSpottedAtChanged: (Long) -> Unit,
    onTzNumberChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onSave: () -> Unit,
    onRetryLoadCatalog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pendingPickedDate by remember { mutableStateOf<LocalDate?>(null) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        containerColor = colors.canvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.spotting_title),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        enabled = !state.isSaving,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.canvas,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        bottomBar = {
            if (!state.isLoadingCatalog && state.catalogLoadError == null) {
                SpottingSubmitBar(
                    state = state,
                    onSave = onSave,
                )
            }
        },
    ) { innerPadding ->
        when {
            state.isLoadingCatalog -> {
                TrainSammlerLoadingState(
                    message = stringResource(R.string.status_loading),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            state.catalogLoadError != null -> {
                TrainSammlerErrorState(
                    title = stringResource(R.string.spotting_title),
                    message = state.catalogLoadError,
                    retryLabel = stringResource(R.string.action_retry),
                    onRetry = onRetryLoadCatalog,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(
                        start = spacing.md,
                        end = spacing.md,
                        top = spacing.xs,
                        bottom = spacing.xl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    item(key = "photo_section") {
                        PhotoSection(
                            draftPhotoPath = state.draftPhotoPath,
                            isProcessingPhoto = state.isProcessingPhoto,
                            isCameraAvailable = state.isCameraAvailable,
                            onTakePhoto = onTakePhoto,
                            onPickFromGallery = onPickFromGallery,
                            onRemovePhoto = onRemovePhoto,
                        )
                    }

                    item(key = "train_section") {
                        TrainSelectionSection(
                            selectedTrain = state.selectedTrain,
                            isUnidentified = state.isUnidentified,
                            expectedReward = state.expectedReward,
                            onOpenTrainPicker = onOpenTrainPicker,
                            onSelectUnidentified = onSelectUnidentified,
                        )
                    }

                    item(key = "location_time_section") {
                        LocationAndTimeSection(
                            stationName = state.stationName,
                            latitude = state.latitude,
                            longitude = state.longitude,
                            locationStatus = state.locationStatus,
                            spottedAtEpochMs = state.spottedAtEpochMs,
                            onStationNameChanged = onStationNameChanged,
                            onRequestGps = onRequestGps,
                            onChangeDateTimeClick = { showDatePicker = true },
                        )
                    }

                    item(key = "details_section") {
                        DetailsSection(
                            tzNumber = state.tzNumber,
                            notes = state.notes,
                            showTzField = !state.isUnidentified,
                            onTzNumberChanged = onTzNumberChanged,
                            onNotesChanged = onNotesChanged,
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val currentLocalDate = remember(state.spottedAtEpochMs) {
            Instant.ofEpochMilli(state.spottedAtEpochMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
        }
        val initialMillis = remember(currentLocalDate) {
            currentLocalDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            pendingPickedDate = Instant.ofEpochMilli(selectedMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            showDatePicker = false
                            showTimePicker = true
                        } else {
                            showDatePicker = false
                        }
                    },
                ) {
                    Text(stringResource(R.string.spotting_action_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.spotting_action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val currentLocalTime = remember(state.spottedAtEpochMs) {
            Instant.ofEpochMilli(state.spottedAtEpochMs)
                .atZone(ZoneId.systemDefault())
                .toLocalTime()
        }
        val timePickerState = rememberTimePickerState(
            initialHour = currentLocalTime.hour,
            initialMinute = currentLocalTime.minute,
            is24Hour = true,
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.spotting_time_picker_title)) },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val date = pendingPickedDate ?: Instant.ofEpochMilli(state.spottedAtEpochMs)
                            .atZone(ZoneId.systemDefault())
                            .toLocalDate()
                        val time = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        val updatedEpochMs = LocalDateTime.of(date, time)
                            .atZone(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                        onSpottedAtChanged(updatedEpochMs)
                        showTimePicker = false
                    },
                ) {
                    Text(stringResource(R.string.spotting_action_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.spotting_action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(bottom = 2.dp),
    )
}

@Composable
private fun PhotoSection(
    draftPhotoPath: String?,
    isProcessingPhoto: Boolean,
    isCameraAvailable: Boolean,
    onTakePhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
    onRemovePhoto: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current

    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        SectionHeader(title = stringResource(R.string.spotting_section_photo))

        when {
            isProcessingPhoto -> {
                Surface(
                    shape = RoundedCornerShape(radii.hero),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(
                            color = colors.brandFill,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Text(
                            text = stringResource(R.string.spotting_photo_processing),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            draftPhotoPath != null -> {
                val photoShape = RoundedCornerShape(radii.hero)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(photoShape)
                        .background(colors.surfaceElevated),
                ) {
                    if (isPreview) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = TrainSammlerIcons.Photo,
                                contentDescription = stringResource(R.string.spotting_section_photo),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp),
                            )
                        }
                    } else {
                        val file = remember(draftPhotoPath) { File(draftPhotoPath) }
                        val request = remember(context, draftPhotoPath) {
                            ImageRequest.Builder(context)
                                .data(file)
                                .size(1200)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = stringResource(R.string.spotting_section_photo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    IconButton(
                        onClick = onRemovePhoto,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(48.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.68f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = TrainSammlerIcons.Close,
                                contentDescription = stringResource(R.string.spotting_remove_photo),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    OutlinedButton(
                        onClick = onTakePhoto,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(radii.tile),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Camera,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.spotting_replace_photo),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onPickFromGallery,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(radii.tile),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Photo,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.spotting_pick_gallery),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    Button(
                        onClick = onTakePhoto,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(radii.tile),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.brandFill,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Camera,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        Text(
                            text = stringResource(R.string.spotting_take_photo),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = onPickFromGallery,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(radii.tile),
                        border = BorderStroke(1.dp, colors.borderStrong),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.AddPhoto,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                        Text(
                            text = stringResource(R.string.spotting_pick_gallery),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!isCameraAvailable) {
                    Text(
                        text = stringResource(R.string.quick_spot_camera_unavailable_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrainSelectionSection(
    selectedTrain: CatalogTrain?,
    isUnidentified: Boolean,
    expectedReward: IdentificationResult?,
    onOpenTrainPicker: () -> Unit,
    onSelectUnidentified: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val cardShape = RoundedCornerShape(radii.card)

    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        SectionHeader(title = stringResource(R.string.spotting_section_train))

        when {
            selectedTrain != null -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .clickable(role = Role.Button, onClick = onOpenTrainPicker),
                    shape = cardShape,
                    color = colors.surface,
                    border = BorderStroke(1.5.dp, colors.brandFill.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrainPhotoImage(
                            photo = selectedTrain.primaryPhoto,
                            contentDescription = null,
                            maxSizePx = 260,
                            modifier = Modifier
                                .size(width = 76.dp, height = 56.dp)
                                .clip(RoundedCornerShape(radii.chip)),
                        )
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            ) {
                                Text(
                                    text = selectedTrain.seriesCode,
                                    style = TrainSammlerTheme.typography.seriesCode,
                                    color = colors.brandText,
                                )
                                RarityBadge(rarity = selectedTrain.rarity)
                            }
                            Text(
                                text = selectedTrain.displayTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            expectedReward?.let { reward ->
                                val firstCatchLabel = stringResource(R.string.spotting_first_catch_tag)
                                val tag = if (reward.isFirstCatch) " · $firstCatchLabel" else ""
                                Text(
                                    text = "+${reward.earnedPoints} XP$tag",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.success,
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.spotting_change_train),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.brandText,
                            modifier = Modifier.padding(start = spacing.xs),
                        )
                    }
                }
            }

            isUnidentified -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .clickable(role = Role.Button, onClick = onOpenTrainPicker),
                    shape = cardShape,
                    color = colors.warning.copy(alpha = 0.10f),
                    border = BorderStroke(1.2.dp, colors.warning.copy(alpha = 0.50f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.warning.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = TrainSammlerIcons.HelpOutline,
                                contentDescription = null,
                                tint = colors.warning,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.spotting_unidentified_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.spotting_unidentified_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = TrainSammlerIcons.ChevronRight,
                            contentDescription = stringResource(R.string.spotting_change_train),
                            tint = colors.warning,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    OutlinedButton(
                        onClick = onOpenTrainPicker,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        shape = RoundedCornerShape(radii.tile),
                        border = BorderStroke(1.dp, colors.brandFill.copy(alpha = 0.6f)),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.TrainDex,
                            contentDescription = null,
                            tint = colors.brandText,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.spotting_select_train),
                            color = colors.brandText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onSelectUnidentified,
                        modifier = Modifier.heightIn(min = 52.dp),
                        shape = RoundedCornerShape(radii.tile),
                        border = BorderStroke(1.dp, colors.borderStrong),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.HelpOutline,
                            contentDescription = null,
                            tint = colors.warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.spotting_unidentified_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocationAndTimeSection(
    stationName: String,
    latitude: Double?,
    longitude: Double?,
    locationStatus: LocationStatusKind,
    spottedAtEpochMs: Long,
    onStationNameChanged: (String) -> Unit,
    onRequestGps: () -> Unit,
    onChangeDateTimeClick: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val cardShape = RoundedCornerShape(radii.card)

    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        SectionHeader(title = stringResource(R.string.spotting_section_location))

        Surface(
            shape = cardShape,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                OutlinedTextField(
                    value = stationName,
                    onValueChange = onStationNameChanged,
                    label = { Text(stringResource(R.string.spotting_station_label)) },
                    placeholder = { Text(stringResource(R.string.spotting_station_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = TrainSammlerIcons.MapPin,
                            contentDescription = null,
                            tint = colors.brandText,
                            modifier = Modifier.size(19.dp),
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = onRequestGps) {
                            if (locationStatus == LocationStatusKind.LOCATING) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = colors.brandFill,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = TrainSammlerIcons.Location,
                                    contentDescription = stringResource(
                                        if (latitude != null && longitude != null) {
                                            R.string.spotting_gps_refresh
                                        } else {
                                            R.string.spotting_use_gps
                                        },
                                    ),
                                    tint = colors.brandText,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(radii.tile),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.brandFill,
                        unfocusedBorderColor = colors.borderSubtle,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                val statusText = when (locationStatus) {
                    LocationStatusKind.LOCATING -> stringResource(R.string.spotting_gps_locating)
                    LocationStatusKind.APPROXIMATE -> {
                        val coordText = formatCoords(latitude, longitude)
                        if (coordText != null) {
                            "${stringResource(R.string.spotting_gps_approximate)} · $coordText"
                        } else {
                            stringResource(R.string.spotting_gps_approximate)
                        }
                    }
                    LocationStatusKind.SUCCESS -> formatCoords(latitude, longitude)
                    LocationStatusKind.PERMISSION_DENIED -> stringResource(R.string.spotting_gps_permission_denied)
                    LocationStatusKind.SERVICE_DISABLED -> stringResource(R.string.spotting_gps_disabled)
                    LocationStatusKind.UNAVAILABLE -> stringResource(R.string.spotting_gps_unavailable)
                    LocationStatusKind.IDLE -> null
                }

                if (statusText != null) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (locationStatus) {
                            LocationStatusKind.PERMISSION_DENIED,
                            LocationStatusKind.SERVICE_DISABLED,
                            LocationStatusKind.UNAVAILABLE,
                            -> colors.warning
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(radii.chip))
                        .clickable(role = Role.Button, onClick = onChangeDateTimeClick)
                        .padding(horizontal = spacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.Calendar,
                        contentDescription = null,
                        tint = colors.brandText,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(modifier = Modifier.width(spacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.spotting_date_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatDateTimeGerman(spottedAtEpochMs),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = stringResource(R.string.spotting_date_change),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.brandText,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailsSection(
    tzNumber: String,
    notes: String,
    showTzField: Boolean,
    onTzNumberChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii

    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        SectionHeader(title = stringResource(R.string.spotting_section_details))

        Surface(
            shape = RoundedCornerShape(radii.card),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.borderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                if (showTzField) {
                    OutlinedTextField(
                        value = tzNumber,
                        onValueChange = onTzNumberChanged,
                        label = { Text(stringResource(R.string.spotting_tz_label)) },
                        placeholder = { Text(stringResource(R.string.spotting_tz_placeholder)) },
                        supportingText = { Text(stringResource(R.string.spotting_tz_helper)) },
                        leadingIcon = {
                            Icon(
                                imageVector = TrainSammlerIcons.Tag,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(radii.tile),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.brandFill,
                            unfocusedBorderColor = colors.borderSubtle,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = onNotesChanged,
                    label = { Text(stringResource(R.string.spotting_notes_label)) },
                    placeholder = { Text(stringResource(R.string.spotting_notes_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = TrainSammlerIcons.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(radii.tile),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.brandFill,
                        unfocusedBorderColor = colors.borderSubtle,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SpottingSubmitBar(
    state: SpottingUiState,
    onSave: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii

    val buttonLabel = when {
        state.isSaving -> stringResource(R.string.spotting_saving)
        state.isUnidentified -> stringResource(R.string.spotting_save_unidentified)
        state.expectedReward != null -> "${stringResource(R.string.spotting_save)} (+${state.expectedReward.earnedPoints} XP)"
        else -> stringResource(R.string.spotting_save)
    }

    Surface(
        color = colors.surface,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md, vertical = spacing.sm),
            ) {
                Button(
                    onClick = onSave,
                    enabled = state.canSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                    shape = RoundedCornerShape(radii.tile),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isUnidentified) colors.warningFill else colors.brandFill,
                        contentColor = Color.White,
                    ),
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                    } else {
                        Icon(
                            imageVector = TrainSammlerIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                    }
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SaveSuccessOverlay(
    feedback: SpottingSaveFeedback,
    onDone: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val accentColor = if (feedback.isUnidentified) colors.warning else colors.success

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onDone)
            .semantics(mergeDescendants = true) {
                contentDescription = if (feedback.isUnidentified) {
                    "Sichtung offen gespeichert mit 0 XP"
                } else {
                    "Sichtung gespeichert, plus ${feedback.earnedPoints} XP"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(radii.modal),
            color = colors.surface,
            border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xl),
        ) {
            Column(
                modifier = Modifier.padding(spacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (feedback.isUnidentified) {
                            TrainSammlerIcons.Clock
                        } else {
                            TrainSammlerIcons.Check
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(32.dp),
                    )
                }

                if (feedback.isUnidentified) {
                    Text(
                        text = stringResource(R.string.spotting_unidentified_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.spotting_saved_unidentified_banner),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text(
                        text = "+${feedback.earnedPoints} XP",
                        style = MaterialTheme.typography.headlineMedium,
                        color = accentColor,
                        textAlign = TextAlign.Center,
                    )
                    feedback.trainDisplayTitle?.let { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }
                    val firstCatchLabel = stringResource(R.string.spotting_first_catch_tag)
                    val badges = buildList {
                        if (feedback.isFirstCatch) add(firstCatchLabel)
                        if (feedback.isNewTzUnit) add("Neue Tz-Nummer!")
                    }
                    if (badges.isNotEmpty()) {
                        Text(
                            text = badges.joinToString(" · "),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.gold,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(spacing.xxs))

                TextButton(onClick = onDone) {
                    Text(
                        text = stringResource(R.string.spotting_action_ok),
                        color = accentColor,
                    )
                }
            }
        }
    }
}

private fun formatDateTimeGerman(epochMs: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm 'Uhr'", Locale.GERMAN)
    return Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}

private fun formatCoords(lat: Double?, lon: Double?): String? {
    if (lat == null || lon == null) return null
    return String.format(Locale.GERMAN, "%.4f, %.4f", lat, lon)
}

private fun previewIce3Neo(): CatalogTrain = CatalogTrain(
    catalogId = "ice_3neo",
    seriesCode = "BR 408",
    commercialName = "ICE 3neo",
    displayTitle = "ICE 3neo",
    designation = "Velaro MS",
    rarity = RarityTier.RARE,
    category = TrainCategory.HIGH_SPEED,
    propulsion = PropulsionType.ELECTRIC,
    isDieselMultipleUnit = false,
    maxSpeedKmH = 320,
    manufacturer = "Siemens Mobility",
    builtFromYear = 2022,
    overviewDescription = "Moderner Mehrsystem-Hochgeschwindigkeitszug.",
    primaryPhoto = TrainPhoto(
        assetName = "ice_3neo",
        filename = "ice_3neo.jpg",
        assetPath = "file:///android_asset/shared/assets/trains/ice_3neo.jpg",
        focalPoint = FocalPoint.Center,
        label = "ICE 3neo",
        photographer = "Preview",
        license = "CC BY-SA 4.0",
    ),
    operators = listOf("DB Fernverkehr"),
)

@Preview(name = "Spotting Mit Foto Light", showBackground = true)
@Preview(
    name = "Spotting Mit Foto Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SpottingWithPhotoPreview() {
    val isDark = (LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    TrainSammlerTheme(darkTheme = isDark) {
        SpottingScreenContent(
            state = SpottingUiState(
                isLoadingCatalog = false,
                isCameraAvailable = true,
                draftPhotoPath = "/tmp/preview.jpg",
                selectedTrain = previewIce3Neo(),
                stationName = "Frankfurt (Main) Hbf",
                latitude = 50.1071,
                longitude = 8.6638,
                locationStatus = LocationStatusKind.SUCCESS,
                tzNumber = "8012",
                notes = "Abendlicht am Bahnsteig 9.",
                spottedAtEpochMs = 1_760_000_000_000L,
                expectedReward = IdentificationResult(
                    isFirstCatch = true,
                    isNewTzUnit = true,
                    earnedPoints = 225,
                ),
                canSave = true,
            ),
            onNavigateBack = {},
            onTakePhoto = {},
            onPickFromGallery = {},
            onRemovePhoto = {},
            onOpenTrainPicker = {},
            onSelectUnidentified = {},
            onStationNameChanged = {},
            onRequestGps = {},
            onSpottedAtChanged = {},
            onTzNumberChanged = {},
            onNotesChanged = {},
            onSave = {},
            onRetryLoadCatalog = {},
        )
    }
}

@Preview(name = "Spotting Ohne Foto Light", showBackground = true)
@Composable
private fun SpottingWithoutPhotoPreview() {
    TrainSammlerTheme(darkTheme = false) {
        SpottingScreenContent(
            state = SpottingUiState(
                isLoadingCatalog = false,
                isCameraAvailable = true,
                selectedTrain = previewIce3Neo(),
                stationName = "München Hbf",
                spottedAtEpochMs = 1_760_000_000_000L,
                expectedReward = IdentificationResult(
                    isFirstCatch = false,
                    isNewTzUnit = false,
                    earnedPoints = 100,
                ),
                canSave = true,
            ),
            onNavigateBack = {},
            onTakePhoto = {},
            onPickFromGallery = {},
            onRemovePhoto = {},
            onOpenTrainPicker = {},
            onSelectUnidentified = {},
            onStationNameChanged = {},
            onRequestGps = {},
            onSpottedAtChanged = {},
            onTzNumberChanged = {},
            onNotesChanged = {},
            onSave = {},
            onRetryLoadCatalog = {},
        )
    }
}

@Preview(name = "Spotting Unbestimmt Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SpottingUnidentifiedDarkPreview() {
    TrainSammlerTheme(darkTheme = true) {
        SpottingScreenContent(
            state = SpottingUiState(
                isLoadingCatalog = false,
                isCameraAvailable = true,
                draftPhotoPath = "/tmp/preview.jpg",
                isUnidentified = true,
                stationName = "Köln Hbf",
                notes = "Schnelle Vorbeifahrt auf Gleis 3.",
                spottedAtEpochMs = 1_760_000_000_000L,
                canSave = true,
            ),
            onNavigateBack = {},
            onTakePhoto = {},
            onPickFromGallery = {},
            onRemovePhoto = {},
            onOpenTrainPicker = {},
            onSelectUnidentified = {},
            onStationNameChanged = {},
            onRequestGps = {},
            onSpottedAtChanged = {},
            onTzNumberChanged = {},
            onNotesChanged = {},
            onSave = {},
            onRetryLoadCatalog = {},
        )
    }
}
