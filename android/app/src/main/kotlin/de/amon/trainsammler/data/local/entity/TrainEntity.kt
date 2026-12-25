package de.amon.trainsammler.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Lokale Room-Entität für Katalog-Züge (Schema v1).
 * Statische Katalogmetadaten bleiben in `shared/catalog/trains.json`.
 */
@Entity(tableName = "trains")
data class TrainEntity(
    @PrimaryKey
    @ColumnInfo(name = "catalog_id")
    val catalogId: String,
    @ColumnInfo(name = "series_code")
    val seriesCode: String,
    @ColumnInfo(name = "commercial_name")
    val commercialName: String,
    @ColumnInfo(name = "rarity")
    val rarity: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "is_legacy_entry", defaultValue = "0")
    val isLegacyEntry: Boolean = false,
    @ColumnInfo(name = "custom_cover_spotting_id")
    val customCoverSpottingId: String? = null,
)
