package de.amon.trainsammler.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import de.amon.trainsammler.data.local.entity.TrainEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrainDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrIgnore(train: TrainEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllOrIgnore(trains: List<TrainEntity>): List<Long>

    @Query(
        """
        UPDATE trains
        SET series_code = :seriesCode,
            commercial_name = :commercialName,
            rarity = :rarity,
            category = :category,
            is_legacy_entry = :isLegacyEntry
        WHERE catalog_id = :catalogId
          AND (
              series_code != :seriesCode OR
              commercial_name != :commercialName OR
              rarity != :rarity OR
              category != :category OR
              is_legacy_entry != :isLegacyEntry
          )
        """,
    )
    suspend fun updateCatalogFields(
        catalogId: String,
        seriesCode: String,
        commercialName: String,
        rarity: String,
        category: String,
        isLegacyEntry: Boolean,
    ): Int

    @Query("SELECT * FROM trains ORDER BY catalog_id ASC")
    fun observeAllTrains(): Flow<List<TrainEntity>>

    @Query("SELECT * FROM trains ORDER BY catalog_id ASC")
    suspend fun getAllTrains(): List<TrainEntity>

    @Query("SELECT * FROM trains WHERE catalog_id = :catalogId LIMIT 1")
    suspend fun getTrainById(catalogId: String): TrainEntity?

    @Query("UPDATE trains SET custom_cover_spotting_id = :spottingId WHERE catalog_id = :catalogId")
    suspend fun setCustomCover(catalogId: String, spottingId: String?): Int

    @Query(
        """
        UPDATE trains
        SET custom_cover_spotting_id = NULL
        WHERE catalog_id = :catalogId AND custom_cover_spotting_id = :spottingId
        """,
    )
    suspend fun clearCustomCoverIfMatches(catalogId: String, spottingId: String): Int

    @Query(
        """
        UPDATE trains
        SET custom_cover_spotting_id = NULL
        WHERE custom_cover_spotting_id = :spottingId
           OR LOWER(custom_cover_spotting_id) = LOWER(:spottingId)
        """,
    )
    suspend fun clearCustomCoverBySpottingId(spottingId: String): Int

    @Query("DELETE FROM trains WHERE catalog_id = :catalogId")
    suspend fun deleteById(catalogId: String): Int

    @Query(
        """
        DELETE FROM trains
        WHERE catalog_id = :legacyCatalogId
          AND is_legacy_entry = 1
          AND NOT EXISTS (
              SELECT 1 FROM spottings WHERE train_catalog_id = :legacyCatalogId
          )
        """,
    )
    suspend fun deleteLegacyIfUnreferenced(legacyCatalogId: String): Int
}
