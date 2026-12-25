package de.amon.trainsammler.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import de.amon.trainsammler.data.local.entity.SpottingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SpottingDao {
    @Query("SELECT * FROM spottings ORDER BY spotted_at_epoch_ms ASC, LOWER(id) ASC")
    fun observeAllSpottings(): Flow<List<SpottingEntity>>

    @Query("SELECT * FROM spottings ORDER BY spotted_at_epoch_ms ASC, LOWER(id) ASC")
    suspend fun getAllSpottings(): List<SpottingEntity>

    @Query("SELECT * FROM spottings WHERE LOWER(id) = LOWER(:id) LIMIT 1")
    suspend fun getSpottingById(id: String): SpottingEntity?

    @Query(
        """
        SELECT * FROM spottings
        WHERE train_catalog_id = :catalogId
        ORDER BY spotted_at_epoch_ms ASC, LOWER(id) ASC
        """,
    )
    suspend fun getSpottingsForTrain(catalogId: String): List<SpottingEntity>

    @Query("SELECT COUNT(*) FROM spottings WHERE train_catalog_id = :catalogId")
    suspend fun countSpottingsForTrain(catalogId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(spotting: SpottingEntity)

    @Update
    suspend fun update(spotting: SpottingEntity): Int

    @Query("DELETE FROM spottings WHERE LOWER(id) = LOWER(:id)")
    suspend fun deleteById(id: String): Int

    @Query("SELECT photo_file_name FROM spottings WHERE photo_file_name IS NOT NULL")
    suspend fun getAllReferencedPhotoFileNames(): List<String>
}
