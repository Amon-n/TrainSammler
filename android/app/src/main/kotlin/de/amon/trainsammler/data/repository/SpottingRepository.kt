package de.amon.trainsammler.data.repository

import androidx.room.withTransaction
import de.amon.trainsammler.data.local.TrainSammlerDatabase
import de.amon.trainsammler.data.local.entity.SpottingEntity
import de.amon.trainsammler.data.local.entity.TrainEntity
import de.amon.trainsammler.data.seed.CatalogDataSeeder
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.TrainCatalogDto
import de.amon.trainsammler.data.storage.OrphanCleanupResult
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.data.storage.PreparedPhoto
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.spotting.CreateSpottingRequest
import de.amon.trainsammler.domain.spotting.CreateUnidentifiedSpottingRequest
import de.amon.trainsammler.domain.spotting.IdentificationResult
import de.amon.trainsammler.domain.spotting.IdentifySpottingRequest
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.PhotoUpdate
import de.amon.trainsammler.domain.spotting.SavedSpottingResult
import de.amon.trainsammler.domain.spotting.SpottingError
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingRepositoryContract
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.domain.spotting.TzNormalizer
import de.amon.trainsammler.domain.spotting.UpdateSpottingRequest
import de.amon.trainsammler.domain.spotting.UuidNormalizer
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Room- und [PhotoFileStore]-gestützte Implementierung von [SpottingRepositoryContract].
 * Spiegelt die transaktionale Fachlogik von `ios/Services/SpottingService.swift`.
 */
class SpottingRepository(
    private val database: TrainSammlerDatabase,
    private val seeder: CatalogDataSeeder,
    private val photoFileStore: PhotoFileStore,
    private val trainCatalogProvider: suspend () -> TrainCatalogDto,
    private val gamificationRulesProvider: suspend () -> GamificationRulesDto,
) : SpottingRepositoryContract {
    private val trainDao = database.trainDao()
    private val spottingDao = database.spottingDao()
    private val writeMutex = Mutex()

    override fun observeAllSpottings(): Flow<List<SpottingRecord>> =
        spottingDao.observeAllSpottings().map { list -> list.map { it.toDomainRecord() } }

    override fun observeTrainStates(): Flow<List<PersistedTrainState>> =
        trainDao.observeAllTrains().map { list -> list.map { it.toDomainState() } }

    override suspend fun ensureSeeded() {
        val catalog = trainCatalogProvider()
        seeder.seed(catalog)
    }

    override suspend fun saveSpotting(request: CreateSpottingRequest): SavedSpottingResult {
        if (request.trainCatalogId == SharedResourceLoader.CANONICAL_LEGACY_ID) {
            throw SpottingError.CannotAssignLegacyEntry
        }

        val rules = gamificationRulesProvider()
        val canonicalId = UUID.randomUUID().toString().lowercase()
        val cleanedTz = TzNormalizer.normalizeOptionalText(request.tzNumber)
        val cleanedStation = TzNormalizer.normalizeOptionalText(request.stationOrLocationName)
        val cleanedNotes = TzNormalizer.normalizeOptionalText(request.notes)
        val (sanitizedLat, sanitizedLon) = sanitizeCoordinates(request.latitude, request.longitude)

        return writeMutex.withLock {
            val preparedPhoto = request.photoBytes?.let { bytes ->
                val fileName = photoFileStore.allocateUniquePhotoFileName(canonicalId)
                photoFileStore.preparePhotoForTransaction(fileName, bytes)
            }

            executeCommitSafePhotoTransaction(preparedPhoto) {
                val train = trainDao.getTrainById(request.trainCatalogId)
                    ?: throw SpottingError.TrainNotFound(request.trainCatalogId)
                if (train.isLegacyEntry) {
                    throw SpottingError.CannotAssignLegacyEntry
                }

                val existingForTrain = spottingDao.getSpottingsForTrain(train.catalogId)
                    .map { it.toDomainRecord() }
                val reward = SpottingXpCalculator.calculateRewardForCandidate(
                    rarity = RarityTier.fromJsonValue(train.rarity),
                    tzNumber = cleanedTz,
                    existingSpottingsForTrain = existingForTrain,
                    rules = rules,
                )

                val entity = SpottingEntity(
                    id = canonicalId,
                    trainCatalogId = train.catalogId,
                    spottedAtEpochMs = request.spottedAtEpochMs,
                    tzNumber = cleanedTz,
                    latitude = sanitizedLat,
                    longitude = sanitizedLon,
                    stationOrLocationName = cleanedStation,
                    notes = cleanedNotes,
                    photoFileName = preparedPhoto?.fileName,
                    isPendingIdentification = false,
                )
                spottingDao.insert(entity)
                SavedSpottingResult(entity.toDomainRecord(), reward)
            }
        }
    }

    override suspend fun saveUnidentifiedSpotting(
        request: CreateUnidentifiedSpottingRequest,
    ): SpottingRecord {
        val canonicalId = UUID.randomUUID().toString().lowercase()
        val (sanitizedLat, sanitizedLon) = sanitizeCoordinates(request.latitude, request.longitude)
        val cleanedStation = TzNormalizer.normalizeOptionalText(request.stationOrLocationName)
        val cleanedNotes = TzNormalizer.normalizeOptionalText(request.notes)

        return writeMutex.withLock {
            val preparedPhoto = request.photoBytes?.let { bytes ->
                val fileName = photoFileStore.allocateUniquePhotoFileName(canonicalId)
                photoFileStore.preparePhotoForTransaction(fileName, bytes)
            }

            val entity = SpottingEntity(
                id = canonicalId,
                trainCatalogId = null,
                spottedAtEpochMs = request.spottedAtEpochMs,
                tzNumber = null,
                latitude = sanitizedLat,
                longitude = sanitizedLon,
                stationOrLocationName = cleanedStation,
                notes = cleanedNotes,
                photoFileName = preparedPhoto?.fileName,
                isPendingIdentification = true,
            )

            executeCommitSafePhotoTransaction(preparedPhoto) {
                spottingDao.insert(entity)
                entity.toDomainRecord()
            }
        }
    }

    override suspend fun identifySpotting(request: IdentifySpottingRequest): IdentificationResult {
        val canonicalSpotId = UuidNormalizer.normalize(request.spottingId)
        if (request.targetTrainCatalogId == SharedResourceLoader.CANONICAL_LEGACY_ID) {
            throw SpottingError.CannotAssignLegacyEntry
        }

        val rules = gamificationRulesProvider()

        return writeMutex.withLock {
            database.withTransaction {
                val spot = spottingDao.getSpottingById(canonicalSpotId)
                    ?: throw SpottingError.SpottingNotFound(request.spottingId)
                val previousTrain = spot.trainCatalogId?.let { trainDao.getTrainById(it) }

                val spotRecord = spot.toDomainRecord()
                val isEligible = spotRecord.isUnidentified ||
                    spotRecord.isLegacyUnlinked ||
                    (previousTrain?.isLegacyEntry == true)
                if (!isEligible) {
                    throw SpottingError.AlreadyIdentified
                }

                val targetTrain = trainDao.getTrainById(request.targetTrainCatalogId)
                    ?: throw SpottingError.TrainNotFound(request.targetTrainCatalogId)
                if (targetTrain.isLegacyEntry) {
                    throw SpottingError.CannotAssignLegacyEntry
                }

                val effectiveTz = TzNormalizer.normalizeOptionalText(request.tzNumber)
                    ?: TzNormalizer.normalizeOptionalText(spot.tzNumber)
                val effectiveNotes = TzNormalizer.normalizeOptionalText(request.notes)
                    ?: TzNormalizer.normalizeOptionalText(spot.notes)
                val effectiveStation = TzNormalizer.normalizeOptionalText(request.stationOrLocationName)
                    ?: TzNormalizer.normalizeOptionalText(spot.stationOrLocationName)

                val existingForTarget = spottingDao.getSpottingsForTrain(targetTrain.catalogId)
                    .map { it.toDomainRecord() }
                val reward = SpottingXpCalculator.calculateRewardForCandidate(
                    rarity = RarityTier.fromJsonValue(targetTrain.rarity),
                    tzNumber = effectiveTz,
                    existingSpottingsForTrain = existingForTarget,
                    rules = rules,
                    excludingSpottingId = spot.id,
                )

                if (previousTrain != null &&
                    previousTrain.customCoverSpottingId?.equals(spot.id, ignoreCase = true) == true
                ) {
                    trainDao.clearCustomCoverIfMatches(previousTrain.catalogId, previousTrain.customCoverSpottingId)
                }

                val updatedSpot = spot.copy(
                    trainCatalogId = targetTrain.catalogId,
                    tzNumber = effectiveTz,
                    notes = effectiveNotes,
                    stationOrLocationName = effectiveStation,
                    isPendingIdentification = false,
                )
                spottingDao.update(updatedSpot)

                // Leeren Altbestand-Eintrag entfernen, sobald dessen letzte Sichtung geklärt wurde.
                if (previousTrain != null && previousTrain.isLegacyEntry) {
                    trainDao.deleteLegacyIfUnreferenced(previousTrain.catalogId)
                }

                reward
            }
        }
    }

    override suspend fun updateSpotting(request: UpdateSpottingRequest): SpottingRecord {
        val canonicalSpotId = UuidNormalizer.normalize(request.spottingId)

        return writeMutex.withLock {
            val preparedReplacement: PreparedPhoto? = when (val photoUpdate = request.photoUpdate) {
                is PhotoUpdate.Replace -> {
                    val fileName = photoFileStore.allocateUniquePhotoFileName(canonicalSpotId)
                    photoFileStore.preparePhotoForTransaction(fileName, photoUpdate.bytes)
                }
                PhotoUpdate.Keep, PhotoUpdate.Remove -> null
            }

            val (updatedRecord, fileToDeleteAfterCommit) = executeCommitSafePhotoTransaction(preparedReplacement) {
                val existing = spottingDao.getSpottingById(canonicalSpotId)
                    ?: throw SpottingError.SpottingNotFound(request.spottingId)
                val previousTrain = existing.trainCatalogId?.let { trainDao.getTrainById(it) }

                val newTrain = request.trainCatalogId?.let { targetId ->
                    val resolved = trainDao.getTrainById(targetId)
                        ?: throw SpottingError.TrainNotFound(targetId)
                    if (resolved.isLegacyEntry && previousTrain?.catalogId != resolved.catalogId) {
                        throw SpottingError.CannotAssignLegacyEntry
                    }
                    resolved
                }

                val oldPhotoFileName = existing.photoFileName
                val (newPhotoFileName, obsoleteFile) = when (request.photoUpdate) {
                    PhotoUpdate.Keep -> oldPhotoFileName to null
                    PhotoUpdate.Remove -> null to oldPhotoFileName
                    is PhotoUpdate.Replace -> {
                        val targetName = preparedReplacement!!.fileName
                        val oldIfDifferent = oldPhotoFileName?.takeIf { it != targetName }
                        targetName to oldIfDifferent
                    }
                }

                val trainChanged = previousTrain?.catalogId != newTrain?.catalogId
                if (previousTrain != null &&
                    previousTrain.customCoverSpottingId?.equals(existing.id, ignoreCase = true) == true &&
                    (trainChanged || newPhotoFileName == null)
                ) {
                    trainDao.clearCustomCoverIfMatches(
                        previousTrain.catalogId,
                        previousTrain.customCoverSpottingId,
                    )
                }

                val newPendingFlag = when {
                    newTrain != null -> false
                    previousTrain != null -> true
                    else -> existing.isPendingIdentification // v2.0-Waise bleibt false!
                }

                val updatedEntity = existing.copy(
                    trainCatalogId = newTrain?.catalogId,
                    stationOrLocationName = TzNormalizer.normalizeOptionalText(request.stationOrLocationName),
                    tzNumber = TzNormalizer.normalizeOptionalText(request.tzNumber),
                    notes = TzNormalizer.normalizeOptionalText(request.notes),
                    spottedAtEpochMs = request.spottedAtEpochMs,
                    photoFileName = newPhotoFileName,
                    isPendingIdentification = newPendingFlag,
                )
                spottingDao.update(updatedEntity)

                if (previousTrain != null && trainChanged && previousTrain.isLegacyEntry) {
                    trainDao.deleteLegacyIfUnreferenced(previousTrain.catalogId)
                }

                updatedEntity.toDomainRecord() to obsoleteFile
            }

            // Erst NACH zweifelsfrei erfolgreichem DB-Commit nicht mehr referenzierte Altdatei löschen.
            fileToDeleteAfterCommit?.let { obsolete ->
                withContext(NonCancellable) {
                    photoFileStore.deletePhoto(obsolete)
                }
            }
            updatedRecord
        }
    }

    override suspend fun deleteSpotting(spottingId: String) {
        val canonicalSpotId = UuidNormalizer.normalize(spottingId)
        writeMutex.withLock {
            val photoFileToDelete: String? = database.withTransaction {
                val existing = spottingDao.getSpottingById(canonicalSpotId)
                    ?: throw SpottingError.SpottingNotFound(spottingId)
                val associatedTrain = existing.trainCatalogId?.let { trainDao.getTrainById(it) }

                trainDao.clearCustomCoverBySpottingId(existing.id)

                spottingDao.deleteById(existing.id)

                if (associatedTrain != null && associatedTrain.isLegacyEntry) {
                    trainDao.deleteLegacyIfUnreferenced(associatedTrain.catalogId)
                }

                existing.photoFileName
            }

            // Fotodatei erst NACH erfolgreichem DB-Commit cancellationssicher löschen.
            photoFileToDelete?.let { obsolete ->
                withContext(NonCancellable) {
                    photoFileStore.deletePhoto(obsolete)
                }
            }
        }
    }

    override suspend fun setCustomCover(trainCatalogId: String, spottingId: String) {
        val canonicalSpotId = UuidNormalizer.normalize(spottingId)
        writeMutex.withLock {
            database.withTransaction {
                val train = trainDao.getTrainById(trainCatalogId)
                    ?: throw SpottingError.TrainNotFound(trainCatalogId)
                val spot = spottingDao.getSpottingById(canonicalSpotId)
                    ?: throw SpottingError.SpottingNotFound(spottingId)

                if (spot.trainCatalogId != train.catalogId) {
                    throw SpottingError.SpottingDoesNotBelongToTrain
                }
                if (spot.photoFileName.isNullOrBlank()) {
                    throw SpottingError.SpottingHasNoPhoto
                }

                trainDao.setCustomCover(train.catalogId, spot.id)
            }
        }
    }

    override suspend fun clearCustomCover(trainCatalogId: String) {
        writeMutex.withLock {
            database.withTransaction {
                val train = trainDao.getTrainById(trainCatalogId)
                    ?: throw SpottingError.TrainNotFound(trainCatalogId)
                trainDao.setCustomCover(train.catalogId, null)
            }
        }
    }

    override suspend fun reconcileOrphanPhotos(minTempAgeMs: Long): OrphanCleanupResult =
        writeMutex.withLock {
            val referenced = spottingDao.getAllReferencedPhotoFileNames().toSet()
            photoFileStore.reconcileOrphans(
                referencedFileNames = referenced,
                minTempAgeMs = minTempAgeMs,
            )
        }

    /**
     * Führt eine Room-Transaktion mit optional vorbereitetem Foto commitsicher aus:
     *
     * - Vor Eintritt in die Transaktion wird kooperativ auf Coroutine-Cancellation geprüft;
     *   ist der Job bereits abgebrochen, hat SQLite die Datei nie gesehen und [preparedPhoto]
     *   wird sofort über [PhotoFileStore.rollbackPreparedPhoto] bereinigt.
     * - Die lokale SQLite-Transaktion läuft unter [NonCancellable], damit Rooms
     *   `transactionExecutor` niemals asynchron über das Mutex-Ende hinaus weiterläuft und
     *   kein `CancellationException`-Abbruch beim Dispatcher-Rückwechsel nach bereits erfolgtem
     *   SQLite-`COMMIT` ausgelöst wird.
     * - `enteredCommitPhase` wird erst unmittelbar nach erfolgreichem Abschluss aller
     *   Fachprüfungen und DAO-Operationen gesetzt (direkt vor `setTransactionSuccessful()` /
     *   `endTransaction()`). Nur bei Fehlern *vor* diesem Punkt (`!enteredCommitPhase.get()`)
     *   ist garantiert, dass SQLite nicht committet hat, sodass [preparedPhoto] sofort gelöscht
     *   werden darf. Tritt ein Fehler nach Eintritt in die Commit-Phase auf (Commit erfolgt oder
     *   Commit-Status unbekannt), wird [preparedPhoto] niemals gelöscht, sondern nur die
     *   In-Memory-Reservierung freigegeben.
     */
    private suspend fun <T> executeCommitSafePhotoTransaction(
        preparedPhoto: PreparedPhoto?,
        block: suspend () -> T,
    ): T {
        try {
            currentCoroutineContext().ensureActive()
        } catch (c: CancellationException) {
            preparedPhoto?.let { photoFileStore.rollbackPreparedPhoto(it) }
            throw c
        }

        val enteredCommitPhase = AtomicBoolean(false)
        return withContext(NonCancellable) {
            val outcome = try {
                database.withTransaction {
                    val value = block()
                    enteredCommitPhase.set(true)
                    value
                }
            } catch (t: Throwable) {
                if (preparedPhoto != null) {
                    if (!enteredCommitPhase.get()) {
                        photoFileStore.rollbackPreparedPhoto(preparedPhoto)
                    } else {
                        photoFileStore.releasePreparedPhotoReservation(preparedPhoto)
                    }
                }
                throw t
            }
            preparedPhoto?.let { photoFileStore.releasePreparedPhotoReservation(it) }
            outcome
        }
    }

    private fun sanitizeCoordinates(latitude: Double?, longitude: Double?): Pair<Double?, Double?> {
        if (latitude == null || longitude == null) return null to null
        if (!latitude.isFinite() || !longitude.isFinite()) return null to null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null to null
        return latitude to longitude
    }

    private fun SpottingEntity.toDomainRecord(): SpottingRecord = SpottingRecord(
        id = UuidNormalizer.normalize(id),
        trainCatalogId = trainCatalogId,
        spottedAtEpochMs = spottedAtEpochMs,
        tzNumber = tzNumber,
        latitude = latitude,
        longitude = longitude,
        stationOrLocationName = stationOrLocationName,
        notes = notes,
        photoFileName = photoFileName,
        isPendingIdentification = isPendingIdentification,
    )

    private fun TrainEntity.toDomainState(): PersistedTrainState = PersistedTrainState(
        catalogId = catalogId,
        seriesCode = seriesCode,
        commercialName = commercialName,
        rarity = RarityTier.fromJsonValue(rarity),
        category = TrainCategory.fromJsonValue(category),
        isLegacyEntry = isLegacyEntry,
        customCoverSpottingId = customCoverSpottingId?.let { UuidNormalizer.normalize(it) },
    )
}
