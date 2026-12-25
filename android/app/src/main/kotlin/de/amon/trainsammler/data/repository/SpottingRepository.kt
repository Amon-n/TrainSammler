package de.amon.trainsammler.data.repository

import androidx.room.withTransaction
import de.amon.trainsammler.data.local.TrainSammlerDatabase
import de.amon.trainsammler.data.local.entity.SpottingEntity
import de.amon.trainsammler.data.local.entity.TrainEntity
import de.amon.trainsammler.data.seed.CatalogDataSeeder
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.TrainCatalogDto
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.data.storage.StagedPhoto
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
        val stagedPhoto = request.photoBytes?.let { bytes ->
            val fileName = photoFileStore.photoFileNameForSpotting(canonicalId)
            photoFileStore.stagePhoto(fileName, bytes)
        }

        val cleanedTz = TzNormalizer.normalizeOptionalText(request.tzNumber)
        val cleanedStation = TzNormalizer.normalizeOptionalText(request.stationOrLocationName)
        val cleanedNotes = TzNormalizer.normalizeOptionalText(request.notes)

        val result = try {
            database.withTransaction {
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
                    latitude = request.latitude,
                    longitude = request.longitude,
                    stationOrLocationName = cleanedStation,
                    notes = cleanedNotes,
                    photoFileName = stagedPhoto?.fileName,
                    isPendingIdentification = false,
                )
                spottingDao.insert(entity)
                SavedSpottingResult(entity.toDomainRecord(), reward)
            }
        } catch (t: Throwable) {
            stagedPhoto?.let { photoFileStore.discardStagedPhoto(it) }
            throw t
        }

        stagedPhoto?.let { photoFileStore.commitStagedPhoto(it) }
        return result
    }

    override suspend fun saveUnidentifiedSpotting(
        request: CreateUnidentifiedSpottingRequest,
    ): SpottingRecord {
        val canonicalId = UUID.randomUUID().toString().lowercase()
        val stagedPhoto = request.photoBytes?.let { bytes ->
            val fileName = photoFileStore.photoFileNameForSpotting(canonicalId)
            photoFileStore.stagePhoto(fileName, bytes)
        }

        val entity = SpottingEntity(
            id = canonicalId,
            trainCatalogId = null,
            spottedAtEpochMs = request.spottedAtEpochMs,
            tzNumber = null,
            latitude = request.latitude,
            longitude = request.longitude,
            stationOrLocationName = TzNormalizer.normalizeOptionalText(request.stationOrLocationName),
            notes = TzNormalizer.normalizeOptionalText(request.notes),
            photoFileName = stagedPhoto?.fileName,
            isPendingIdentification = true,
        )

        try {
            database.withTransaction {
                spottingDao.insert(entity)
            }
        } catch (t: Throwable) {
            stagedPhoto?.let { photoFileStore.discardStagedPhoto(it) }
            throw t
        }

        stagedPhoto?.let { photoFileStore.commitStagedPhoto(it) }
        return entity.toDomainRecord()
    }

    override suspend fun identifySpotting(request: IdentifySpottingRequest): IdentificationResult {
        val canonicalSpotId = UuidNormalizer.normalize(request.spottingId)
        if (request.targetTrainCatalogId == SharedResourceLoader.CANONICAL_LEGACY_ID) {
            throw SpottingError.CannotAssignLegacyEntry
        }

        val rules = gamificationRulesProvider()

        return database.withTransaction {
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

    override suspend fun updateSpotting(request: UpdateSpottingRequest): SpottingRecord {
        val canonicalSpotId = UuidNormalizer.normalize(request.spottingId)
        val stagedReplacement: StagedPhoto? = when (val photoUpdate = request.photoUpdate) {
            is PhotoUpdate.Replace -> {
                val fileName = photoFileStore.photoFileNameForSpotting(canonicalSpotId)
                photoFileStore.stagePhoto(fileName, photoUpdate.bytes)
            }
            PhotoUpdate.Keep, PhotoUpdate.Remove -> null
        }

        val (updatedRecord, fileToDeleteAfterCommit) = try {
            database.withTransaction {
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
                        val targetName = stagedReplacement!!.fileName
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
        } catch (t: Throwable) {
            stagedReplacement?.let { photoFileStore.discardStagedPhoto(it) }
            throw t
        }

        // Erst NACH erfolgreichem DB-Commit Dateien auf der Platte ersetzen bzw. löschen.
        stagedReplacement?.let { photoFileStore.commitStagedPhoto(it) }
        fileToDeleteAfterCommit?.let { photoFileStore.deletePhoto(it) }
        return updatedRecord
    }

    override suspend fun deleteSpotting(spottingId: String) {
        val canonicalSpotId = UuidNormalizer.normalize(spottingId)
        val photoFileToDelete: String? = database.withTransaction {
            val existing = spottingDao.getSpottingById(canonicalSpotId)
                ?: throw SpottingError.SpottingNotFound(spottingId)
            val associatedTrain = existing.trainCatalogId?.let { trainDao.getTrainById(it) }

            if (associatedTrain != null &&
                associatedTrain.customCoverSpottingId?.equals(existing.id, ignoreCase = true) == true
            ) {
                trainDao.clearCustomCoverIfMatches(
                    associatedTrain.catalogId,
                    associatedTrain.customCoverSpottingId,
                )
            }

            spottingDao.deleteById(existing.id)

            if (associatedTrain != null && associatedTrain.isLegacyEntry) {
                trainDao.deleteLegacyIfUnreferenced(associatedTrain.catalogId)
            }

            existing.photoFileName
        }

        // Fotodatei erst NACH erfolgreichem DB-Commit löschen.
        photoFileToDelete?.let { photoFileStore.deletePhoto(it) }
    }

    override suspend fun setCustomCover(trainCatalogId: String, spottingId: String) {
        val canonicalSpotId = UuidNormalizer.normalize(spottingId)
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

    override suspend fun clearCustomCover(trainCatalogId: String) {
        database.withTransaction {
            val train = trainDao.getTrainById(trainCatalogId)
                ?: throw SpottingError.TrainNotFound(trainCatalogId)
            trainDao.setCustomCover(train.catalogId, null)
        }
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
