package de.amon.trainsammler.domain.spotting

import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory

data class SpottingRecord(
    val id: String,
    val trainCatalogId: String?,
    val spottedAtEpochMs: Long,
    val tzNumber: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val stationOrLocationName: String? = null,
    val notes: String? = null,
    val photoFileName: String? = null,
    val isPendingIdentification: Boolean = false,
) {
    val hasPhoto: Boolean
        get() = !photoFileName.isNullOrBlank()

    /** Neue v2.1+-Sichtung ohne Zuordnung (0 XP bis zur Identifizierung). */
    val isUnidentified: Boolean
        get() = trainCatalogId == null && isPendingIdentification

    /** Verwaiste v2.0-Altsichtung ohne Zugmodell (behält 50 XP). */
    val isLegacyUnlinked: Boolean
        get() = trainCatalogId == null && !isPendingIdentification

    fun isLegacyAmbiguousSeries(trainStateByCatalogId: Map<String, PersistedTrainState>): Boolean =
        trainCatalogId?.let { trainStateByCatalogId[it]?.isLegacyEntry } == true
}

data class PersistedTrainState(
    val catalogId: String,
    val seriesCode: String,
    val commercialName: String,
    val rarity: RarityTier,
    val category: TrainCategory,
    val isLegacyEntry: Boolean = false,
    val customCoverSpottingId: String? = null,
)

data class IdentificationResult(
    val isFirstCatch: Boolean,
    val isNewTzUnit: Boolean,
    val earnedPoints: Int,
)

data class SavedSpottingResult(
    val spotting: SpottingRecord,
    val reward: IdentificationResult,
)

data class CreateSpottingRequest(
    val trainCatalogId: String,
    val spottedAtEpochMs: Long,
    val tzNumber: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val stationOrLocationName: String? = null,
    val notes: String? = null,
    val photoBytes: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CreateSpottingRequest) return false
        return trainCatalogId == other.trainCatalogId &&
            spottedAtEpochMs == other.spottedAtEpochMs &&
            tzNumber == other.tzNumber &&
            latitude == other.latitude &&
            longitude == other.longitude &&
            stationOrLocationName == other.stationOrLocationName &&
            notes == other.notes &&
            photoBytes.contentEquals(other.photoBytes)
    }

    override fun hashCode(): Int {
        var result = trainCatalogId.hashCode()
        result = 31 * result + spottedAtEpochMs.hashCode()
        result = 31 * result + (tzNumber?.hashCode() ?: 0)
        result = 31 * result + (latitude?.hashCode() ?: 0)
        result = 31 * result + (longitude?.hashCode() ?: 0)
        result = 31 * result + (stationOrLocationName?.hashCode() ?: 0)
        result = 31 * result + (notes?.hashCode() ?: 0)
        result = 31 * result + (photoBytes?.contentHashCode() ?: 0)
        return result
    }
}

data class CreateUnidentifiedSpottingRequest(
    val spottedAtEpochMs: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val stationOrLocationName: String? = null,
    val notes: String? = null,
    val photoBytes: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CreateUnidentifiedSpottingRequest) return false
        return spottedAtEpochMs == other.spottedAtEpochMs &&
            latitude == other.latitude &&
            longitude == other.longitude &&
            stationOrLocationName == other.stationOrLocationName &&
            notes == other.notes &&
            photoBytes.contentEquals(other.photoBytes)
    }

    override fun hashCode(): Int {
        var result = spottedAtEpochMs.hashCode()
        result = 31 * result + (latitude?.hashCode() ?: 0)
        result = 31 * result + (longitude?.hashCode() ?: 0)
        result = 31 * result + (stationOrLocationName?.hashCode() ?: 0)
        result = 31 * result + (notes?.hashCode() ?: 0)
        result = 31 * result + (photoBytes?.contentHashCode() ?: 0)
        return result
    }
}

data class IdentifySpottingRequest(
    val spottingId: String,
    val targetTrainCatalogId: String,
    val tzNumber: String? = null,
    val notes: String? = null,
    val stationOrLocationName: String? = null,
)

sealed interface PhotoUpdate {
    data object Keep : PhotoUpdate
    data object Remove : PhotoUpdate
    data class Replace(val bytes: ByteArray) : PhotoUpdate {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Replace) return false
            return bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int = bytes.contentHashCode()
    }
}

data class UpdateSpottingRequest(
    val spottingId: String,
    val trainCatalogId: String?,
    val stationOrLocationName: String? = null,
    val tzNumber: String? = null,
    val notes: String? = null,
    val spottedAtEpochMs: Long,
    val photoUpdate: PhotoUpdate = PhotoUpdate.Keep,
)
