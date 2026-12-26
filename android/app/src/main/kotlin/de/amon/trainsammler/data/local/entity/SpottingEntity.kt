package de.amon.trainsammler.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Lokale Room-Entität für eine einzelne Zugsichtung (Schema v1).
 * Fotos liegen als Datei unter `filesDir/spotting_photos/<uuid>.jpg`.
 */
@Entity(
    tableName = "spottings",
    foreignKeys = [
        ForeignKey(
            entity = TrainEntity::class,
            parentColumns = ["catalog_id"],
            childColumns = ["train_catalog_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["train_catalog_id"]),
        Index(value = ["spotted_at_epoch_ms"]),
    ],
)
data class SpottingEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "train_catalog_id")
    val trainCatalogId: String?,
    @ColumnInfo(name = "spotted_at_epoch_ms")
    val spottedAtEpochMs: Long,
    @ColumnInfo(name = "tz_number")
    val tzNumber: String?,
    @ColumnInfo(name = "latitude")
    val latitude: Double?,
    @ColumnInfo(name = "longitude")
    val longitude: Double?,
    @ColumnInfo(name = "station_or_location_name")
    val stationOrLocationName: String?,
    @ColumnInfo(name = "notes")
    val notes: String?,
    @ColumnInfo(name = "photo_file_name")
    val photoFileName: String?,
    @ColumnInfo(name = "is_pending_identification")
    val isPendingIdentification: Boolean,
)
