package de.amon.trainsammler.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import de.amon.trainsammler.data.local.entity.BingoCellEntity
import de.amon.trainsammler.data.local.entity.BingoGameEntity
import de.amon.trainsammler.data.local.entity.BingoGameWithCells
import kotlinx.coroutines.flow.Flow

@Dao
interface BingoDao {
    @Transaction
    @Query(
        """
        SELECT * FROM bingo_games
        WHERE is_archived = 0
        ORDER BY started_at_epoch_ms DESC, LOWER(id) ASC
        LIMIT 1
        """,
    )
    fun observeActiveGame(): Flow<BingoGameWithCells?>

    @Transaction
    @Query(
        """
        SELECT * FROM bingo_games
        WHERE is_archived = 0
        ORDER BY started_at_epoch_ms DESC, LOWER(id) ASC
        LIMIT 1
        """,
    )
    suspend fun getActiveGame(): BingoGameWithCells?

    @Transaction
    @Query(
        """
        SELECT * FROM bingo_games
        WHERE is_archived = 0
        ORDER BY started_at_epoch_ms DESC, LOWER(id) ASC
        """,
    )
    suspend fun getDraftGames(): List<BingoGameWithCells>

    @Transaction
    @Query(
        """
        SELECT * FROM bingo_games
        WHERE is_archived = 1
        ORDER BY COALESCE(completed_at_epoch_ms, started_at_epoch_ms) DESC, LOWER(id) ASC
        """,
    )
    fun observeArchivedGames(): Flow<List<BingoGameWithCells>>

    @Transaction
    @Query(
        """
        SELECT * FROM bingo_games
        WHERE is_archived = 1
        ORDER BY COALESCE(completed_at_epoch_ms, started_at_epoch_ms) DESC, LOWER(id) ASC
        """,
    )
    suspend fun getArchivedGames(): List<BingoGameWithCells>

    @Transaction
    @Query("SELECT * FROM bingo_games WHERE LOWER(id) = LOWER(:gameId) LIMIT 1")
    suspend fun getGameById(gameId: String): BingoGameWithCells?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGame(game: BingoGameEntity)

    @Update
    suspend fun updateGame(game: BingoGameEntity): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCells(cells: List<BingoCellEntity>)

    @Query("DELETE FROM bingo_cells WHERE LOWER(game_id) = LOWER(:gameId)")
    suspend fun deleteCellsForGame(gameId: String): Int

    @Query("DELETE FROM bingo_games WHERE is_archived = 0")
    suspend fun deleteAllDraftGames(): Int

    @Query("DELETE FROM bingo_games WHERE is_archived = 0 AND LOWER(id) != LOWER(:keepGameId)")
    suspend fun deleteDraftGamesExcept(keepGameId: String): Int

    @Query("DELETE FROM bingo_games WHERE LOWER(id) = LOWER(:gameId)")
    suspend fun deleteGameById(gameId: String): Int

    @Transaction
    suspend fun upsertGameWithCells(game: BingoGameEntity, cells: List<BingoCellEntity>) {
        val updatedRows = updateGame(game)
        if (updatedRows == 0) {
            insertGame(game)
        }
        deleteCellsForGame(game.id)
        if (cells.isNotEmpty()) {
            insertCells(cells)
        }
    }
}
