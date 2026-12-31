package de.amon.trainsammler.features.logbook

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import de.amon.trainsammler.R
import de.amon.trainsammler.designsystem.components.RarityBadge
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
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.TzNormalizer
import de.amon.trainsammler.features.detail.DetailGalleryItem
import de.amon.trainsammler.features.detail.PhotoLightboxDialog
import de.amon.trainsammler.features.spotting.TrainPickerBottomSheet
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

@Composable
fun SpottingDetailScreen(
    viewModel: SpottingDetailViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val readyState = uiState as? SpottingDetailUiState.Ready
    var hasNavigatedBackAfterDelete by remember { mutableStateOf(false) }

    LaunchedEffect(readyState?.isDeleted) {
        if (readyState?.isDeleted == true && !hasNavigatedBackAfterDelete) {
            hasNavigatedBackAfterDelete = true
            onNavigateBack()
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        viewModel.onCameraCaptureResult(success)
    }

    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        viewModel.onPhotoPicked(uri)
    }

    BackHandler(enabled = readyState?.isEditing == true) {
        viewModel.requestCancelEditing()
    }

    SpottingDetailScreenContent(
        state = uiState,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
        onStartEditing = viewModel::startEditing,
        onRequestCancelEditing = viewModel::requestCancelEditing,
        onConfirmDiscardChanges = viewModel::confirmDiscardChanges,
        onDismissUnsavedChangesDialog = viewModel::dismissUnsavedChangesDialog,
        onSaveChanges = viewModel::saveChanges,
        onOpenTrainPicker = viewModel::openTrainPicker,
        onDismissTrainPicker = viewModel::dismissTrainPicker,
        onSelectTrain = viewModel::selectTrain,
        onSelectUnidentifiedInEdit = viewModel::selectUnidentifiedInEdit,
        onUpdateSpottedAt = viewModel::updateSpottedAt,
        onUpdateStationName = viewModel::updateStationName,
        onUpdateTzNumber = viewModel::updateTzNumber,
        onUpdateNotes = viewModel::updateNotes,
        onRequestTakePhoto = {
            viewModel.prepareCameraCapture()?.let { uri ->
                takePictureLauncher.launch(uri)
            }
        },
        onRequestPickPhoto = {
            pickVisualMediaLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onRemoveDraftPhoto = viewModel::removeDraftPhoto,
        onToggleCustomCover = viewModel::toggleCustomCover,
        onRequestDelete = viewModel::requestDelete,
        onDismissDeleteDialog = viewModel::dismissDeleteDialog,
        onConfirmDelete = viewModel::confirmDelete,
        onDismissFeedback = viewModel::dismissFeedback,
        onDismissError = viewModel::dismissError,
        onRetry = viewModel::retry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpottingDetailScreenContent(
    state: SpottingDetailUiState,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onStartEditing: () -> Unit = {},
    onRequestCancelEditing: () -> Unit = {},
    onConfirmDiscardChanges: () -> Unit = {},
    onDismissUnsavedChangesDialog: () -> Unit = {},
    onSaveChanges: () -> Unit = {},
    onOpenTrainPicker: () -> Unit = {},
    onDismissTrainPicker: () -> Unit = {},
    onSelectTrain: (CatalogTrain) -> Unit = {},
    onSelectUnidentifiedInEdit: () -> Unit = {},
    onUpdateSpottedAt: (Long) -> Unit = {},
    onUpdateStationName: (String) -> Unit = {},
    onUpdateTzNumber: (String) -> Unit = {},
    onUpdateNotes: (String) -> Unit = {},
    onRequestTakePhoto: () -> Unit = {},
    onRequestPickPhoto: () -> Unit = {},
    onRemoveDraftPhoto: () -> Unit = {},
    onToggleCustomCover: () -> Unit = {},
    onRequestDelete: () -> Unit = {},
    onDismissDeleteDialog: () -> Unit = {},
    onConfirmDelete: () -> Unit = {},
    onDismissFeedback: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val colors = TrainSammlerTheme.colors
    val readyState = state as? SpottingDetailUiState.Ready
    var showLightbox by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(readyState?.feedbackMessage) {
        if (readyState?.feedbackMessage != null) {
            delay(3_200L)
            onDismissFeedback()
        }
    }

    val topBarTitle = when {
        readyState?.isEditing == true -> stringResource(R.string.spotting_detail_edit_title)
        else -> stringResource(R.string.spotting_detail_title)
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        containerColor = colors.canvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = topBarTitle,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (readyState?.isEditing == true) {
                                onRequestCancelEditing()
                            } else {
                                onNavigateBack()
                            }
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = if (readyState?.isEditing == true) {
                                TrainSammlerIcons.Close
                            } else {
                                TrainSammlerIcons.ArrowBack
                            },
                            contentDescription = if (readyState?.isEditing == true) {
                                stringResource(R.string.spotting_detail_action_cancel)
                            } else {
                                stringResource(R.string.cd_back)
                            },
                        )
                    }
                },
                actions = {
                    if (readyState != null && !readyState.isEditing) {
                        IconButton(
                            onClick = onStartEditing,
                            enabled = !readyState.isBusy,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = TrainSammlerIcons.Edit,
                                contentDescription = stringResource(R.string.spotting_detail_action_edit),
                            )
                        }
                        IconButton(
                            onClick = onRequestDelete,
                            enabled = !readyState.isBusy,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = TrainSammlerIcons.Delete,
                                contentDescription = stringResource(R.string.spotting_detail_action_delete),
                                tint = colors.brandText,
                            )
                        }
                    } else if (readyState != null && readyState.isEditing) {
                        TextButton(
                            onClick = onSaveChanges,
                            enabled = !readyState.isBusy,
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            if (readyState.isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.brandText,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.spotting_detail_action_save),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.brandText,
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.canvas,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        when (state) {
            SpottingDetailUiState.Loading -> {
                TrainSammlerLoadingState(
                    message = stringResource(R.string.spotting_detail_loading),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            is SpottingDetailUiState.Error -> {
                TrainSammlerErrorState(
                    title = stringResource(R.string.spotting_detail_error_title),
                    message = state.message,
                    retryLabel = stringResource(R.string.action_retry),
                    onRetry = onRetry,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            is SpottingDetailUiState.Ready -> {
                val draft = state.editDraft
                if (draft != null) {
                    SpottingEditBody(
                        state = state,
                        draft = draft,
                        onOpenTrainPicker = onOpenTrainPicker,
                        onOpenDatePicker = { showDatePicker = true },
                        onOpenTimePicker = { showTimePicker = true },
                        onUpdateStationName = onUpdateStationName,
                        onUpdateTzNumber = onUpdateTzNumber,
                        onUpdateNotes = onUpdateNotes,
                        onRequestTakePhoto = onRequestTakePhoto,
                        onRequestPickPhoto = onRequestPickPhoto,
                        onRemoveDraftPhoto = onRemoveDraftPhoto,
                        onSaveChanges = onSaveChanges,
                        onCancel = onRequestCancelEditing,
                        onDismissError = onDismissError,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    )
                } else {
                    SpottingReadOnlyBody(
                        state = state,
                        onOpenLightbox = {
                            if (state.photoFile != null) showLightbox = true
                        },
                        onStartEditing = onStartEditing,
                        onOpenTrainPicker = onOpenTrainPicker,
                        onToggleCustomCover = onToggleCustomCover,
                        onRequestDelete = onRequestDelete,
                        onDismissFeedback = onDismissFeedback,
                        onDismissError = onDismissError,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    )
                }
            }
        }
    }

    // Vollbild-Lightbox für das persönliche Sichtungsfoto (WP6a-Wiederverwendung)
    if (showLightbox && readyState?.photoFile != null) {
        PhotoLightboxDialog(
            item = DetailGalleryItem.UserPhoto(
                spottingId = readyState.spotting.id,
                file = readyState.photoFile,
                station = TzNormalizer.normalizeOptionalText(readyState.spotting.stationOrLocationName),
                spottedAtEpochMs = readyState.spotting.spottedAtEpochMs,
                isCustomCover = readyState.isCustomCover,
            ),
            onDismiss = { showLightbox = false },
        )
    }

    // Zugauswahl (Legacy BR 423 / 430 ist in activeTrains niemals enthalten!)
    if (readyState?.isTrainPickerVisible == true) {
        val isEditing = readyState.isEditing
        val isLegacyAmbiguous = readyState.status == LogbookEntryStatus.LEGACY_AMBIGUOUS
        TrainPickerBottomSheet(
            trains = readyState.activeTrains,
            selectedCatalogId = if (isEditing) {
                readyState.editDraft?.selectedCatalogId
            } else {
                null
            },
            title = when {
                isEditing -> stringResource(R.string.spotting_detail_action_choose_train)
                isLegacyAmbiguous -> stringResource(R.string.logbook_picker_legacy_title)
                else -> stringResource(R.string.logbook_picker_identify_title)
            },
            onSelectTrain = onSelectTrain,
            onDismiss = onDismissTrainPicker,
            allowUnidentifiedOption = isEditing,
            onSelectUnidentified = if (isEditing) onSelectUnidentifiedInEdit else null,
            unidentifiedOptionLabel = if (isEditing) {
                stringResource(R.string.spotting_detail_unassigned_option)
            } else {
                null
            },
            preferredCatalogIds = if (isLegacyAmbiguous) {
                listOf("s_bahn_br423", "s_bahn_br430")
            } else {
                emptyList()
            },
            preferredSectionTitle = if (isLegacyAmbiguous) {
                stringResource(R.string.logbook_picker_legacy_quick_section)
            } else {
                null
            },
        )
    }

    // Lösch-Bestätigungsdialog inkl. explizitem Titelbild-Hinweis
    if (readyState?.isDeleteDialogVisible == true) {
        AlertDialog(
            onDismissRequest = onDismissDeleteDialog,
            containerColor = colors.surface,
            title = {
                Text(
                    text = stringResource(R.string.spotting_detail_delete_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.spotting_detail_delete_message),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (readyState.isCustomCoverReferenceOnTrain) {
                        Surface(
                            shape = RoundedCornerShape(TrainSammlerTheme.radii.tile),
                            color = colors.warning.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, colors.warning.copy(alpha = 0.45f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = TrainSammlerIcons.Warning,
                                    contentDescription = null,
                                    tint = colors.warning,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .padding(top = 1.dp),
                                )
                                Text(
                                    text = stringResource(R.string.spotting_detail_delete_cover_warning),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDelete,
                    enabled = !readyState.isDeleting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brandFill,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(
                        text = if (readyState.isDeleting) {
                            "Löscht …"
                        } else {
                            stringResource(R.string.spotting_detail_delete_confirm)
                        },
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDeleteDialog,
                    enabled = !readyState.isDeleting,
                ) {
                    Text(text = stringResource(R.string.spotting_detail_action_cancel))
                }
            },
        )
    }

    // Ungespeicherte Änderungen verwerfen
    if (readyState?.isUnsavedChangesDialogVisible == true) {
        AlertDialog(
            onDismissRequest = onDismissUnsavedChangesDialog,
            containerColor = colors.surface,
            title = { Text(text = stringResource(R.string.spotting_detail_unsaved_title)) },
            text = { Text(text = stringResource(R.string.spotting_detail_unsaved_message)) },
            confirmButton = {
                Button(
                    onClick = onConfirmDiscardChanges,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brandFill,
                        contentColor = Color.White,
                    ),
                ) {
                    Text(text = stringResource(R.string.spotting_detail_unsaved_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUnsavedChangesDialog) {
                    Text(text = stringResource(R.string.spotting_detail_unsaved_keep))
                }
            },
        )
    }

    // Datumsauswahl
    if (showDatePicker && readyState?.editDraft != null) {
        val currentDraftMillis = readyState.editDraft.spottedAtEpochMs
        val localZone = ZoneId.systemDefault()
        val initialDateUtcMillis = remember(currentDraftMillis) {
            Instant.ofEpochMilli(currentDraftMillis)
                .atZone(localZone)
                .toLocalDate()
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialDateUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedUtcMillis = datePickerState.selectedDateMillis
                        if (selectedUtcMillis != null) {
                            val newDate = Instant.ofEpochMilli(selectedUtcMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val currentTime = Instant.ofEpochMilli(currentDraftMillis)
                                .atZone(localZone)
                                .toLocalTime()
                            val updatedMillis = ZonedDateTime.of(newDate, currentTime, localZone)
                                .toInstant()
                                .toEpochMilli()
                            onUpdateSpottedAt(updatedMillis)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(text = "Übernehmen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(text = stringResource(R.string.spotting_detail_action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Uhrzeitauswahl
    if (showTimePicker && readyState?.editDraft != null) {
        val currentDraftMillis = readyState.editDraft.spottedAtEpochMs
        val localZone = ZoneId.systemDefault()
        val initialZoned = remember(currentDraftMillis) {
            Instant.ofEpochMilli(currentDraftMillis).atZone(localZone)
        }
        val timePickerState = rememberTimePickerState(
            initialHour = initialZoned.hour,
            initialMinute = initialZoned.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = colors.surface,
            title = { Text(text = stringResource(R.string.spotting_detail_action_change_time)) },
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
                        val newTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        val updatedMillis = ZonedDateTime.of(
                            initialZoned.toLocalDate(),
                            newTime,
                            localZone,
                        ).toInstant().toEpochMilli()
                        onUpdateSpottedAt(updatedMillis)
                        showTimePicker = false
                    },
                ) {
                    Text(text = "Übernehmen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(text = stringResource(R.string.spotting_detail_action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SpottingReadOnlyBody(
    state: SpottingDetailUiState.Ready,
    onOpenLightbox: () -> Unit,
    onStartEditing: () -> Unit,
    onOpenTrainPicker: () -> Unit,
    onToggleCustomCover: () -> Unit,
    onRequestDelete: () -> Unit,
    onDismissFeedback: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val spot = state.spotting

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = spacing.md,
            end = spacing.md,
            top = spacing.xs,
            bottom = spacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        // Feedback / Fehler
        if (state.feedbackMessage != null) {
            item(key = "feedback") {
                DetailFeedbackBanner(
                    message = state.feedbackMessage,
                    isError = false,
                    onDismiss = onDismissFeedback,
                )
            }
        }
        if (state.errorMessage != null) {
            item(key = "error") {
                DetailFeedbackBanner(
                    message = state.errorMessage,
                    isError = true,
                    onDismiss = onDismissError,
                )
            }
        }

        // Foto-Header (nur persönliches Foto oder klar erkennbarer Platzhalter)
        item(key = "photo") {
            DetailPhotoCard(
                photoFile = state.photoFile,
                hasMissingOrInvalidPhoto = state.hasMissingOrInvalidPhoto,
                isCustomCover = state.isCustomCover,
                isUnidentified = state.isUnidentified,
                onClick = onOpenLightbox,
            )
        }

        // Titel, Baureihe, Seltenheit, Status & XP
        item(key = "header") {
            DetailSectionSurface {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        state.seriesCode?.takeIf { it != state.title }?.let { code ->
                            Text(
                                text = code,
                                style = TrainSammlerTheme.typography.seriesCodeLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(spacing.xs))
                    Surface(
                        shape = CircleShape,
                        color = if (state.isUnidentified) {
                            colors.surfaceElevated
                        } else {
                            colors.success.copy(alpha = 0.14f)
                        },
                    ) {
                        Text(
                            text = if (state.isUnidentified) {
                                stringResource(R.string.logbook_xp_pending)
                            } else {
                                stringResource(R.string.logbook_xp_format, state.earnedXp)
                            },
                            style = TrainSammlerTheme.typography.technicalValue,
                            color = if (state.isUnidentified) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                colors.success
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    state.train?.let { train ->
                        RarityBadge(rarity = train.rarity)
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceElevated,
                        ) {
                            Text(
                                text = train.category.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (state.isUnidentified) {
                        DetailWarningChip(stringResource(R.string.logbook_unidentified_title))
                    } else if (state.isLegacyEntry) {
                        DetailWarningChip(stringResource(R.string.logbook_legacy_ambiguous_badge))
                    }
                    if (state.isCustomCover) {
                        Surface(
                            shape = CircleShape,
                            color = colors.gold.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = TrainSammlerIcons.Star,
                                    contentDescription = null,
                                    tint = colors.gold,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = stringResource(R.string.logbook_badge_cover),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = colors.gold,
                                )
                            }
                        }
                    }
                }

                if (state.isUnidentified) {
                    Text(
                        text = stringResource(R.string.spotting_detail_pending_xp_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warning,
                    )
                } else if (state.status == LogbookEntryStatus.LEGACY_UNLINKED) {
                    Text(
                        text = stringResource(R.string.spotting_detail_legacy_xp_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (state.isUnidentified || state.isLegacyEntry) {
                    Button(
                        onClick = onOpenTrainPicker,
                        enabled = !state.isBusy,
                        shape = RoundedCornerShape(radii.tile),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.brandFill,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Sparkles,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.logbook_action_identify_now),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        // Titelbild-Aktion (nur bei identifizierter Sichtung mit gültigem Foto oder aktiver Referenz)
        if (state.canSetAsCustomCover || state.isCustomCoverReferenceOnTrain) {
            item(key = "cover_action") {
                DetailSectionSurface {
                    if (state.isCustomCover) {
                        Text(
                            text = stringResource(R.string.spotting_detail_cover_active_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.gold,
                        )
                    }
                    OutlinedButton(
                        onClick = onToggleCustomCover,
                        enabled = !state.isBusy,
                        shape = RoundedCornerShape(radii.tile),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (state.isCustomCover) {
                                colors.gold.copy(alpha = 0.50f)
                            } else {
                                colors.borderStrong
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Star,
                            contentDescription = null,
                            tint = if (state.isCustomCover) colors.gold else colors.brandText,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (state.isCustomCover || state.isCustomCoverReferenceOnTrain) {
                                stringResource(R.string.spotting_detail_action_clear_cover)
                            } else {
                                stringResource(R.string.spotting_detail_action_set_cover)
                            },
                            color = if (state.isCustomCover) colors.gold else colors.brandText,
                        )
                    }
                }
            }
        }

        // Metadaten: Datum, Uhrzeit, Ort, Koordinaten, Tz
        item(key = "metadata") {
            DetailSectionSurface {
                DetailInfoRow(
                    icon = TrainSammlerIcons.Calendar,
                    label = stringResource(R.string.spotting_detail_section_datetime),
                    value = LogbookDateFormatter.formatDateTime(spot.spottedAtEpochMs) + " Uhr",
                )
                HorizontalDivider(color = colors.borderSubtle)
                DetailInfoRow(
                    icon = TrainSammlerIcons.MapPin,
                    label = stringResource(R.string.spotting_detail_section_location),
                    value = TzNormalizer.normalizeOptionalText(spot.stationOrLocationName)
                        ?: stringResource(R.string.logbook_location_fallback),
                )
                if (spot.latitude != null && spot.longitude != null) {
                    HorizontalDivider(color = colors.borderSubtle)
                    DetailInfoRow(
                        icon = TrainSammlerIcons.Location,
                        label = stringResource(R.string.spotting_detail_label_coordinates),
                        value = LogbookDateFormatter.formatCoordinates(
                            spot.latitude,
                            spot.longitude,
                        ),
                        monospace = true,
                    )
                }
                val normalizedTz = TzNormalizer.normalize(spot.tzNumber)
                if (normalizedTz != null) {
                    HorizontalDivider(color = colors.borderSubtle)
                    DetailInfoRow(
                        icon = TrainSammlerIcons.Tag,
                        label = stringResource(R.string.spotting_detail_section_tz),
                        value = stringResource(R.string.logbook_tz_format, normalizedTz),
                        monospace = true,
                    )
                }
            }
        }

        // Notizen
        item(key = "notes") {
            DetailSectionSurface {
                Text(
                    text = stringResource(R.string.spotting_detail_section_notes),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val notes = TzNormalizer.normalizeOptionalText(spot.notes)
                Text(
                    text = notes ?: stringResource(R.string.spotting_detail_label_no_notes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (notes != null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }

        // Aktionsbuttons unten
        item(key = "actions") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Button(
                    onClick = onStartEditing,
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(radii.card),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brandFill,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp),
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.spotting_detail_action_edit),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                OutlinedButton(
                    onClick = onRequestDelete,
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(radii.card),
                    border = BorderStroke(1.dp, colors.brandText.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.Delete,
                        contentDescription = null,
                        tint = colors.brandText,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.spotting_detail_action_delete),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.brandText,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpottingEditBody(
    state: SpottingDetailUiState.Ready,
    draft: SpottingEditDraft,
    onOpenTrainPicker: () -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenTimePicker: () -> Unit,
    onUpdateStationName: (String) -> Unit,
    onUpdateTzNumber: (String) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onRequestTakePhoto: () -> Unit,
    onRequestPickPhoto: () -> Unit,
    onRemoveDraftPhoto: () -> Unit,
    onSaveChanges: () -> Unit,
    onCancel: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    val radii = TrainSammlerTheme.radii
    val context = LocalContext.current

    val draftSelectedTrain = state.draftSelectedTrain
    val selectedTrainTitle = when {
        draft.selectedCatalogId == null -> stringResource(R.string.logbook_unidentified_title)
        draftSelectedTrain != null ->
            "${draftSelectedTrain.seriesCode} · ${draftSelectedTrain.displayTitle}"

        draft.selectedCatalogId == state.spotting.trainCatalogId && state.isLegacyEntry ->
            state.title

        else -> draft.selectedCatalogId
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = spacing.md,
            end = spacing.md,
            top = spacing.xs,
            bottom = spacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        if (state.errorMessage != null) {
            item(key = "edit_error") {
                DetailFeedbackBanner(
                    message = state.errorMessage,
                    isError = true,
                    onDismiss = onDismissError,
                )
            }
        }

        // Foto bearbeiten
        item(key = "edit_photo") {
            DetailSectionSurface {
                Text(
                    text = stringResource(R.string.spotting_detail_section_photo),
                    style = MaterialTheme.typography.titleMedium,
                )

                val photoBoxModifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(radii.tile))
                    .background(colors.surfaceElevated)

                Box(modifier = photoBoxModifier, contentAlignment = Alignment.Center) {
                    when (val photoState = draft.photoState) {
                        is DraftPhotoState.Replace -> {
                            val replaceFile = remember(photoState.tempFilePath) {
                                File(photoState.tempFilePath)
                            }
                            val request = remember(context, photoState.tempFilePath) {
                                ImageRequest.Builder(context)
                                    .data(replaceFile)
                                    .size(1200)
                                    .build()
                            }
                            AsyncImage(
                                model = request,
                                contentDescription = "Neues Sichtungsfoto",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        DraftPhotoState.Keep -> {
                            if (state.photoFile != null) {
                                val request = remember(context, state.photoFile.absolutePath) {
                                    ImageRequest.Builder(context)
                                        .data(state.photoFile)
                                        .size(1200)
                                        .build()
                                }
                                AsyncImage(
                                    model = request,
                                    contentDescription = "Aktuelles Sichtungsfoto",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                DetailPlaceholderContent(
                                    isMissing = state.hasMissingOrInvalidPhoto,
                                    isUnidentified = state.isUnidentified,
                                )
                            }
                        }

                        DraftPhotoState.Remove -> {
                            DetailPlaceholderContent(
                                isMissing = false,
                                isUnidentified = draft.selectedCatalogId == null,
                            )
                        }
                    }

                    if (state.isProcessingPhoto) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = Color.White)
                        }
                    }
                }

                val hasVisiblePhoto = when (draft.photoState) {
                    is DraftPhotoState.Replace -> true
                    DraftPhotoState.Keep -> state.photoFile != null
                    DraftPhotoState.Remove -> false
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    if (state.isCameraAvailable) {
                        OutlinedButton(
                            onClick = onRequestTakePhoto,
                            enabled = !state.isBusy,
                            shape = RoundedCornerShape(radii.tile),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(
                                imageVector = TrainSammlerIcons.Camera,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.spotting_detail_action_take_photo),
                                maxLines = 1,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onRequestPickPhoto,
                        enabled = !state.isBusy,
                        shape = RoundedCornerShape(radii.tile),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Photo,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.spotting_detail_action_pick_photo),
                            maxLines = 1,
                        )
                    }
                }

                AnimatedVisibility(visible = hasVisiblePhoto) {
                    TextButton(
                        onClick = onRemoveDraftPhoto,
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.brandText),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.spotting_detail_action_remove_photo))
                    }
                }
            }
        }

        // Zugzuordnung ändern / aufheben
        item(key = "edit_train") {
            DetailSectionSurface {
                Text(
                    text = stringResource(R.string.spotting_detail_section_train),
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    onClick = onOpenTrainPicker,
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(radii.tile),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (draft.selectedCatalogId == null) {
                                TrainSammlerIcons.HelpOutline
                            } else {
                                TrainSammlerIcons.TrainDex
                            },
                            contentDescription = null,
                            tint = if (draft.selectedCatalogId == null) {
                                colors.warning
                            } else {
                                colors.brandText
                            },
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = selectedTrainTitle,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = TrainSammlerIcons.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Datum & Uhrzeit
        item(key = "edit_datetime") {
            DetailSectionSurface {
                Text(
                    text = stringResource(R.string.spotting_detail_section_datetime),
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    OutlinedButton(
                        onClick = onOpenDatePicker,
                        enabled = !state.isBusy,
                        shape = RoundedCornerShape(radii.tile),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Calendar,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = LogbookDateFormatter.formatDate(draft.spottedAtEpochMs),
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenTimePicker,
                        enabled = !state.isBusy,
                        shape = RoundedCornerShape(radii.tile),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Clock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = LogbookDateFormatter.formatTime(draft.spottedAtEpochMs) + " Uhr",
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Ort, Tz, Notizen
        item(key = "edit_fields") {
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.brandFill,
                unfocusedBorderColor = colors.borderStrong,
            )
            DetailSectionSurface {
                OutlinedTextField(
                    value = draft.stationOrLocationName,
                    onValueChange = onUpdateStationName,
                    enabled = !state.isBusy,
                    label = { Text(stringResource(R.string.spotting_detail_section_location)) },
                    placeholder = { Text(stringResource(R.string.spotting_detail_label_station_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    colors = fieldColors,
                    shape = RoundedCornerShape(radii.tile),
                    modifier = Modifier.fillMaxWidth(),
                )

                val allowsTz = draft.selectedCatalogId != null || state.spotting.isLegacyUnlinked
                val tzEnabled = allowsTz && !state.isBusy
                OutlinedTextField(
                    value = if (allowsTz) draft.tzNumber else "",
                    onValueChange = onUpdateTzNumber,
                    enabled = tzEnabled,
                    label = { Text(stringResource(R.string.spotting_detail_section_tz)) },
                    placeholder = { Text(stringResource(R.string.spotting_detail_label_tz_hint)) },
                    supportingText = if (!allowsTz) {
                        { Text(stringResource(R.string.spotting_detail_tz_disabled_hint)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(radii.tile),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = draft.notes,
                    onValueChange = onUpdateNotes,
                    enabled = !state.isBusy,
                    label = { Text(stringResource(R.string.spotting_detail_section_notes)) },
                    placeholder = { Text(stringResource(R.string.spotting_detail_label_notes_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = fieldColors,
                    shape = RoundedCornerShape(radii.tile),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Speichern & Abbrechen
        item(key = "edit_buttons") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Button(
                    onClick = onSaveChanges,
                    enabled = !state.isBusy,
                    shape = RoundedCornerShape(radii.card),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brandFill,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.spotting_detail_action_save),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                TextButton(
                    onClick = onCancel,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(text = stringResource(R.string.spotting_detail_action_cancel))
                }
            }
        }
    }
}

@Composable
private fun DetailPhotoCard(
    photoFile: File?,
    hasMissingOrInvalidPhoto: Boolean,
    isCustomCover: Boolean,
    isUnidentified: Boolean,
    onClick: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val radii = TrainSammlerTheme.radii
    var loadFailed by remember(photoFile?.absolutePath) { mutableStateOf(false) }
    val showImage = photoFile != null && !loadFailed

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
            .clip(RoundedCornerShape(radii.hero))
            .background(colors.surfaceElevated)
            .then(
                if (showImage) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.spotting_detail_action_zoom_photo),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!loadFailed && photoFile != null) {
            val context = LocalContext.current
            val request = remember(context, photoFile.absolutePath) {
                ImageRequest.Builder(context)
                    .data(photoFile)
                    .size(1400)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = "Eigenes Sichtungsfoto",
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = TrainSammlerIcons.OpenInNew,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Vergrößern",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                }
            }
            if (isCustomCover) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.66f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = TrainSammlerIcons.Star,
                            contentDescription = null,
                            tint = Color(0xFFF5C442),
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = stringResource(R.string.logbook_badge_cover),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color.White,
                        )
                    }
                }
            }
        } else {
            DetailPlaceholderContent(
                isMissing = hasMissingOrInvalidPhoto || loadFailed,
                isUnidentified = isUnidentified,
            )
        }
    }
}

@Composable
private fun DetailPlaceholderContent(
    isMissing: Boolean,
    isUnidentified: Boolean,
) {
    val colors = TrainSammlerTheme.colors
    val tint = if (isUnidentified) colors.warning else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (isUnidentified) TrainSammlerIcons.HelpOutline else TrainSammlerIcons.Photo,
            contentDescription = null,
            tint = tint.copy(alpha = 0.8f),
            modifier = Modifier.size(40.dp),
        )
        Text(
            text = if (isMissing) {
                stringResource(R.string.spotting_detail_photo_missing_hint)
            } else {
                stringResource(R.string.spotting_detail_photo_empty_hint)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DetailSectionSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val spacing = TrainSammlerTheme.spacing
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(TrainSammlerTheme.radii.card),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            content()
        }
    }
}

@Composable
private fun DetailInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    monospace: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TrainSammlerTheme.colors.brandText,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = if (monospace) {
                    TrainSammlerTheme.typography.technicalValue
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun DetailWarningChip(label: String) {
    val colors = TrainSammlerTheme.colors
    val isDark = colors.canvas.luminance() < 0.5f
    Surface(
        shape = CircleShape,
        color = colors.warning.copy(alpha = if (isDark) 0.22f else 0.14f),
        border = BorderStroke(1.dp, colors.warning.copy(alpha = if (isDark) 0.45f else 0.30f)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colors.warning,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun DetailFeedbackBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = TrainSammlerTheme.colors
    val accent = if (isError) colors.brandText else colors.success
    val bg = if (isError) colors.brandFill.copy(alpha = 0.12f) else colors.success.copy(alpha = 0.12f)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(TrainSammlerTheme.radii.tile),
        color = bg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (isError) TrainSammlerIcons.ErrorOutline else TrainSammlerIcons.Check,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = TrainSammlerIcons.Close,
                    contentDescription = stringResource(R.string.cd_close),
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private fun previewDetailReady(editing: Boolean = false): SpottingDetailUiState.Ready {
    val train = CatalogTrain(
        catalogId = "ice_regenbogen",
        seriesCode = "BR 403",
        commercialName = "Regenbogen-ICE",
        displayTitle = "Regenbogen-ICE",
        designation = "München",
        rarity = RarityTier.LEGENDARY,
        category = TrainCategory.SPECIAL,
        propulsion = PropulsionType.ELECTRIC,
        isDieselMultipleUnit = false,
        maxSpeedKmH = 330,
        manufacturer = "Siemens",
        builtFromYear = 2000,
        overviewDescription = "",
        primaryPhoto = TrainPhoto(
            assetName = "ice_regenbogen",
            filename = "ice_regenbogen.jpg",
            assetPath = "file:///android_asset/shared/assets/trains/ice_regenbogen.jpg",
            focalPoint = FocalPoint.Center,
            label = "Regenbogen-ICE",
            photographer = "Beispiel",
            license = "CC BY-SA 4.0",
        ),
    )
    val spotting = SpottingRecord(
        id = "22222222-2222-2222-2222-222222222222",
        trainCatalogId = train.catalogId,
        spottedAtEpochMs = 1_798_624_800_000L,
        tzNumber = "304",
        latitude = 48.1402,
        longitude = 11.5586,
        stationOrLocationName = "München Hbf",
        notes = "Pünktliche Einfahrt an Gleis 21 im Abendlicht.",
        photoFileName = null,
        isPendingIdentification = false,
    )
    return SpottingDetailUiState.Ready(
        spotting = spotting,
        train = train,
        activeTrains = listOf(train),
        status = LogbookEntryStatus.REGULAR,
        title = train.displayTitle,
        seriesCode = train.seriesCode,
        earnedXp = 225,
        photoFile = null,
        hasMissingOrInvalidPhoto = false,
        isCustomCover = false,
        isCustomCoverReferenceOnTrain = false,
        canSetAsCustomCover = false,
        isCameraAvailable = true,
        editDraft = if (editing) {
            SpottingEditDraft(
                selectedCatalogId = train.catalogId,
                spottedAtEpochMs = spotting.spottedAtEpochMs,
                stationOrLocationName = spotting.stationOrLocationName.orEmpty(),
                tzNumber = spotting.tzNumber.orEmpty(),
                notes = spotting.notes.orEmpty(),
            )
        } else {
            null
        },
    )
}

@Preview(name = "Spotting Detail – Light", showBackground = true)
@Preview(
    name = "Spotting Detail – Dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SpottingDetailPreview() {
    val isDark = (LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    TrainSammlerTheme(darkTheme = isDark) {
        SpottingDetailScreenContent(
            state = previewDetailReady(editing = false),
            onNavigateBack = {},
        )
    }
}

@Preview(name = "Spotting Edit – Light", showBackground = true)
@Composable
private fun SpottingEditPreview() {
    TrainSammlerTheme(darkTheme = false) {
        SpottingDetailScreenContent(
            state = previewDetailReady(editing = true),
            onNavigateBack = {},
        )
    }
}
