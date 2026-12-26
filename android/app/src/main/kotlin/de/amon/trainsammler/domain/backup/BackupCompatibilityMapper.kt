package de.amon.trainsammler.domain.backup

import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.storage.PhotoFileStore
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.UuidNormalizer
import java.time.OffsetDateTime
import java.util.Base64
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * WP5-Fundament für Backup-Kompatibilität (G12: v1 & v2 JSON-Parsing und Validierung).
 * Bewusst ohne SAF-UI und ohne produktiven Datei-Export (folgt in WP7).
 *
 * Alle Prüfungen laufen vollständig vor einer späteren DB-Transaktion, sodass ungültige
 * Backups (z. B. korruptes Base64, falsche Raster) zu 0 Änderungen am Bestand führen.
 */
object BackupCompatibilityMapper {
    const val CURRENT_SCHEMA_VERSION = 2

    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun decodeBackup(rawJson: String): TrainSammlerBackupDto {
        return try {
            json.decodeFromString(TrainSammlerBackupDto.serializer(), rawJson)
        } catch (e: SerializationException) {
            throw BackupCompatibilityError.InvalidJson(e.message ?: "Schemafehler", e)
        } catch (e: IllegalArgumentException) {
            throw BackupCompatibilityError.InvalidJson(e.message ?: "Ungültiges JSON", e)
        }
    }

    fun mapForImport(
        rawJson: String,
        catalogSnapshot: CatalogSnapshot,
        existingSpottings: List<ExistingSpottingRef> = emptyList(),
        existingBingoIds: Set<String> = emptySet(),
        existingCustomCoverByTrainId: Map<String, String> = emptyMap(),
    ): BackupImportPlan = mapForImport(
        backup = decodeBackup(rawJson),
        catalogSnapshot = catalogSnapshot,
        existingSpottings = existingSpottings,
        existingBingoIds = existingBingoIds,
        existingCustomCoverByTrainId = existingCustomCoverByTrainId,
    )

    fun mapForImport(
        backup: TrainSammlerBackupDto,
        catalogSnapshot: CatalogSnapshot,
        existingSpottings: List<ExistingSpottingRef> = emptyList(),
        existingBingoIds: Set<String> = emptySet(),
        existingCustomCoverByTrainId: Map<String, String> = emptyMap(),
    ): BackupImportPlan {
        if (backup.schemaVersion != 1 && backup.schemaVersion != 2) {
            throw BackupCompatibilityError.UnsupportedSchemaVersion(backup.schemaVersion)
        }

        val exportedAtEpochMs = parseIso8601("exportedAt", backup.exportedAt)

        // Validate ALL bingo grids upfront before mapping anything
        for (game in backup.bingoGames) {
            validateBingoGrid(game)
        }

        val legacyCatalogId = catalogSnapshot.legacy423430CatalogId
        val activeCatalogIds = catalogSnapshot.trains.map { it.catalogId }.toSet()
        val seriesCodeToCatalogId = catalogSnapshot.trains.associate { it.seriesCode to it.catalogId }
        val legacySeriesMap = catalogSnapshot.legacySeriesCodeToCatalogId

        val knownSpottingsById = mutableMapOf<String, ExistingSpottingRef>()
        for (existing in existingSpottings) {
            val normId = normalizeUuid("existingSpottings.id", existing.id)
            knownSpottingsById.putIfAbsent(normId, existing.copy(id = normId))
        }

        var needsLegacyPlaceholderTrain = knownSpottingsById.values.any { it.trainCatalogId == legacyCatalogId }

        fun resolveTrainCatalogId(
            catalogId: String?,
            seriesCode: String?,
            allowLegacyCreation: Boolean,
        ): String? {
            if (catalogId.isNullOrEmpty() && seriesCode.isNullOrEmpty()) {
                return null
            }
            if (!catalogId.isNullOrEmpty()) {
                if (catalogId == legacyCatalogId) {
                    if (allowLegacyCreation) {
                        needsLegacyPlaceholderTrain = true
                        return legacyCatalogId
                    }
                    return if (needsLegacyPlaceholderTrain) legacyCatalogId else null
                }
                if (catalogId in activeCatalogIds) {
                    return catalogId
                }
            }
            if (!seriesCode.isNullOrEmpty()) {
                if (seriesCode == CatalogSnapshot.LEGACY_423_430_SERIES_CODE) {
                    if (allowLegacyCreation) {
                        needsLegacyPlaceholderTrain = true
                        return legacyCatalogId
                    }
                    return if (needsLegacyPlaceholderTrain) legacyCatalogId else null
                }
                seriesCodeToCatalogId[seriesCode]?.let { return it }
                legacySeriesMap[seriesCode]?.let { mappedId ->
                    if (mappedId in activeCatalogIds) return mappedId
                }
            }
            return null
        }

        val spottingsToImport = mutableListOf<MappedBackupSpotting>()
        var skippedDuplicateSpottingCount = 0

        for (dto in backup.spottings) {
            val normId = normalizeUuid("spottings.id", dto.id)
            if (normId in knownSpottingsById) {
                skippedDuplicateSpottingCount += 1
                continue
            }

            val spottedAtEpochMs = parseIso8601("spottings.spottedAt", dto.spottedAt)
            val photoBytes = decodeStrictBase64Photo(normId, dto.photoBase64)
            val (lat, lon) = validateCoordinates(dto.latitude, dto.longitude)

            val resolvedCatalogId = resolveTrainCatalogId(
                catalogId = dto.trainCatalogId,
                seriesCode = dto.trainSeriesCode,
                allowLegacyCreation = true,
            )

            val isPending = when {
                resolvedCatalogId != null -> false
                backup.schemaVersion == 1 -> false // v2.0 backups had no pending identification (preserve 50 XP)
                else -> dto.isPendingIdentification ?: true
            }

            val photoFileName = if (photoBytes != null) "$normId.jpg" else null
            val record = SpottingRecord(
                id = normId,
                trainCatalogId = resolvedCatalogId,
                spottedAtEpochMs = spottedAtEpochMs,
                tzNumber = dto.tzNumber,
                latitude = lat,
                longitude = lon,
                stationOrLocationName = dto.stationOrLocationName,
                notes = dto.notes,
                photoFileName = photoFileName,
                isPendingIdentification = isPending,
            )
            spottingsToImport += MappedBackupSpotting(record = record, photoBytes = photoBytes)
            knownSpottingsById[normId] = ExistingSpottingRef(
                id = normId,
                trainCatalogId = resolvedCatalogId,
                hasPhoto = photoBytes != null,
            )
        }

        val customCoversToRestore = mutableListOf<MappedCustomCover>()
        var ignoredCustomCoverCount = 0
        val effectiveCovers = existingCustomCoverByTrainId
            .mapValues { (_, spottingId) -> UuidNormalizer.normalizeOrNull(spottingId) ?: spottingId.lowercase() }
            .toMutableMap()

        for (coverDto in backup.customCovers.orEmpty()) {
            val spottingNormId = UuidNormalizer.normalizeOrNull(coverDto.spottingId)
            val trainCatalogId = resolveTrainCatalogId(
                catalogId = coverDto.trainCatalogId,
                seriesCode = coverDto.trainSeriesCode,
                allowLegacyCreation = false,
            )
            val spotRef = spottingNormId?.let { knownSpottingsById[it] }
            if (trainCatalogId == null ||
                spotRef == null ||
                spotRef.trainCatalogId != trainCatalogId ||
                !spotRef.hasPhoto
            ) {
                ignoredCustomCoverCount += 1
                continue
            }
            if (effectiveCovers[trainCatalogId] != spotRef.id) {
                effectiveCovers[trainCatalogId] = spotRef.id
                customCoversToRestore += MappedCustomCover(
                    trainCatalogId = trainCatalogId,
                    spottingId = spotRef.id,
                )
            }
        }

        val seenBingoIds = existingBingoIds
            .map { normalizeUuid("existingBingoIds", it) }
            .toMutableSet()
        val bingoGamesToImport = mutableListOf<MappedBackupBingoGame>()
        var skippedDuplicateBingoCount = 0

        for (dto in backup.bingoGames) {
            val gameId = normalizeUuid("bingoGames.id", dto.id)
            if (!seenBingoIds.add(gameId)) {
                skippedDuplicateBingoCount += 1
                continue
            }

            val startedAtEpochMs = parseIso8601("bingoGames.startedAt", dto.startedAt)
            val completedAtEpochMs = dto.completedAt
                ?.let { parseIso8601("bingoGames.completedAt", it) }
                ?: startedAtEpochMs

            val mappedCells = dto.cells
                .map { cell ->
                    MappedBackupBingoCell(
                        id = normalizeUuid("bingoGames.cells.id", cell.id),
                        text = cell.text,
                        iconName = cell.iconName,
                        rarityRaw = cell.rarityRaw,
                        isChecked = cell.isChecked,
                        isJoker = cell.isJoker,
                        positionIndex = cell.positionIndex,
                        likelihoodPercent = cell.likelihoodPercent,
                        catalogId = cell.catalogId,
                        rule = cell.rule,
                        category = cell.category,
                    )
                }
                .sortedBy { it.positionIndex }

            bingoGamesToImport += MappedBackupBingoGame(
                id = gameId,
                startedAtEpochMs = startedAtEpochMs,
                completedAtEpochMs = completedAtEpochMs,
                gridSize = dto.gridSize,
                travelTitle = dto.travelTitle,
                isBingoAchieved = dto.isBingoAchieved,
                isArchived = true,
                cells = mappedCells,
            )
        }

        return BackupImportPlan(
            schemaVersion = backup.schemaVersion,
            exportedAtEpochMs = exportedAtEpochMs,
            appVersion = backup.appVersion,
            spottingsToImport = spottingsToImport,
            bingoGamesToImport = bingoGamesToImport,
            customCoversToRestore = customCoversToRestore,
            needsLegacyPlaceholderTrain = needsLegacyPlaceholderTrain,
            skippedDuplicateSpottingCount = skippedDuplicateSpottingCount,
            skippedDuplicateBingoCount = skippedDuplicateBingoCount,
            ignoredCustomCoverCount = ignoredCustomCoverCount,
        )
    }

    private fun normalizeUuid(field: String, raw: String): String = try {
        UuidNormalizer.normalize(raw)
    } catch (e: IllegalArgumentException) {
        throw BackupCompatibilityError.InvalidUuid(field, raw, e)
    }

    private fun parseIso8601(field: String, raw: String): Long = try {
        OffsetDateTime.parse(raw.trim()).toInstant().toEpochMilli()
    } catch (e: RuntimeException) {
        throw BackupCompatibilityError.InvalidTimestamp(field, raw, e)
    }

    private fun decodeStrictBase64Photo(spottingId: String, rawBase64: String?): ByteArray? {
        if (rawBase64 == null) return null
        val trimmed = rawBase64.trim()
        if (trimmed.isEmpty()) return null
        val decoded = try {
            Base64.getDecoder().decode(trimmed)
        } catch (e: IllegalArgumentException) {
            throw BackupCompatibilityError.InvalidBase64Photo(spottingId, e)
        }
        if (decoded.isEmpty() || !PhotoFileStore.hasValidJpegHeader(decoded)) {
            throw BackupCompatibilityError.InvalidBase64Photo(spottingId)
        }
        return decoded
    }

    private fun validateCoordinates(latitude: Double?, longitude: Double?): Pair<Double?, Double?> {
        if (latitude == null || longitude == null) return null to null
        if (!latitude.isFinite() || !longitude.isFinite()) return null to null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null to null
        return latitude to longitude
    }

    private fun validateBingoGrid(game: BingoGameBackupDto) {
        if (game.gridSize !in 3..5) {
            throw BackupCompatibilityError.InvalidBingoGrid(game.id, "gridSize=${game.gridSize} (erwartet 3..5)")
        }
        val expectedCells = game.gridSize * game.gridSize
        if (game.cells.size != expectedCells) {
            throw BackupCompatibilityError.InvalidBingoGrid(
                game.id,
                "${game.cells.size} Zellen statt $expectedCells",
            )
        }
        val indices = game.cells.map { it.positionIndex }
        if (indices.any { it !in 0 until expectedCells }) {
            throw BackupCompatibilityError.InvalidBingoGrid(game.id, "positionIndex außerhalb 0..<${expectedCells}")
        }
        if (indices.toSet().size != expectedCells) {
            throw BackupCompatibilityError.InvalidBingoGrid(game.id, "doppelte positionIndex-Werte")
        }
    }
}
