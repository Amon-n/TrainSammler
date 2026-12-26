package de.amon.trainsammler.domain.backup

import de.amon.trainsammler.domain.spotting.SpottingRecord
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// MARK: - Wire DTOs (matching shared/schemas/backup-v2.schema.json & BackupService.swift)

@Serializable
data class TrainSammlerBackupDto(
    val schemaVersion: Int,
    val exportedAt: String,
    val appVersion: String,
    val spottings: List<SpottingBackupDto>,
    val bingoGames: List<BingoGameBackupDto>,
    val customCovers: List<CustomCoverBackupDto>? = null,
)

@Serializable
data class SpottingBackupDto(
    val id: String,
    val spottedAt: String,
    val tzNumber: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val stationOrLocationName: String? = null,
    val notes: String? = null,
    val trainSeriesCode: String? = null,
    @SerialName("trainCatalogID")
    val trainCatalogId: String? = null,
    val photoBase64: String? = null,
    val isPendingIdentification: Boolean? = null,
)

@Serializable
data class CustomCoverBackupDto(
    @SerialName("trainCatalogID")
    val trainCatalogId: String,
    val trainSeriesCode: String,
    @SerialName("spottingID")
    val spottingId: String,
)

@Serializable
data class BingoGameBackupDto(
    val id: String,
    val startedAt: String,
    val completedAt: String? = null,
    val gridSize: Int,
    val travelTitle: String? = null,
    val isBingoAchieved: Boolean,
    val cells: List<BingoCellBackupDto>,
)

@Serializable
data class BingoCellBackupDto(
    val id: String,
    val text: String,
    val iconName: String,
    val rarityRaw: String,
    val isChecked: Boolean,
    val isJoker: Boolean,
    val positionIndex: Int,
    val likelihoodPercent: Int,
    @SerialName("catalogID")
    val catalogId: String? = null,
    val rule: String? = null,
    val category: String,
)

// MARK: - Validated Import Plan Models

data class ExistingSpottingRef(
    val id: String,
    val trainCatalogId: String?,
    val hasPhoto: Boolean,
)

data class MappedBackupSpotting(
    val record: SpottingRecord,
    val photoBytes: ByteArray?,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MappedBackupSpotting) return false
        return record == other.record && photoBytes.contentEquals(other.photoBytes)
    }

    override fun hashCode(): Int {
        var result = record.hashCode()
        result = 31 * result + (photoBytes?.contentHashCode() ?: 0)
        return result
    }
}

data class MappedBackupBingoCell(
    val id: String,
    val text: String,
    val iconName: String,
    val rarityRaw: String,
    val isChecked: Boolean,
    val isJoker: Boolean,
    val positionIndex: Int,
    val likelihoodPercent: Int,
    val catalogId: String?,
    val rule: String?,
    val category: String,
)

data class MappedBackupBingoGame(
    val id: String,
    val startedAtEpochMs: Long,
    val completedAtEpochMs: Long,
    val gridSize: Int,
    val travelTitle: String?,
    val isBingoAchieved: Boolean,
    val isArchived: Boolean = true,
    val cells: List<MappedBackupBingoCell>,
)

data class MappedCustomCover(
    val trainCatalogId: String,
    val spottingId: String,
)

data class BackupImportSummary(
    val importedSpottings: Int,
    val importedBingos: Int,
    val restoredCustomCovers: Int,
)

data class BackupImportPlan(
    val schemaVersion: Int,
    val exportedAtEpochMs: Long,
    val appVersion: String,
    val spottingsToImport: List<MappedBackupSpotting>,
    val bingoGamesToImport: List<MappedBackupBingoGame>,
    val customCoversToRestore: List<MappedCustomCover>,
    val needsLegacyPlaceholderTrain: Boolean,
    val skippedDuplicateSpottingCount: Int,
    val skippedDuplicateBingoCount: Int,
    val ignoredCustomCoverCount: Int,
) {
    val summary: BackupImportSummary
        get() = BackupImportSummary(
            importedSpottings = spottingsToImport.size,
            importedBingos = bingoGamesToImport.size,
            restoredCustomCovers = customCoversToRestore.size,
        )
}

sealed class BackupCompatibilityError(override val message: String, cause: Throwable? = null) :
    Exception(message, cause) {
    class InvalidJson(detail: String, cause: Throwable? = null) :
        BackupCompatibilityError("Backup-Datei konnte nicht gelesen werden: $detail", cause)

    class UnsupportedSchemaVersion(val version: Int) :
        BackupCompatibilityError("Diese Backup-Version wird noch nicht unterstützt: $version")

    class InvalidUuid(val field: String, val raw: String, cause: Throwable? = null) :
        BackupCompatibilityError("Ungültige UUID im Feld '$field': '$raw'", cause)

    class InvalidTimestamp(val field: String, val raw: String, cause: Throwable? = null) :
        BackupCompatibilityError("Ungültiger ISO-8601-Zeitstempel im Feld '$field': '$raw'", cause)

    class InvalidBase64Photo(val spottingId: String, cause: Throwable? = null) :
        BackupCompatibilityError("Ein Foto im Backup konnte nicht gelesen werden (Sichtung $spottingId).", cause)

    class InvalidBingoGrid(val gameId: String, val detail: String) :
        BackupCompatibilityError("Eine Bingo-Karte in der Datei hat ein ungültiges Raster ($gameId): $detail")
}
