package de.amon.trainsammler.domain.bingo

import kotlinx.coroutines.flow.Flow

interface BingoRepositoryContract {
    fun observeActiveGame(): Flow<BingoGameRecord?>
    fun observeArchivedGames(): Flow<List<BingoGameRecord>>
    suspend fun getActiveGame(): BingoGameRecord?
    suspend fun getDraftGames(): List<BingoGameRecord>
    suspend fun replaceActiveGame(game: BingoGameRecord)
    suspend fun updateGame(game: BingoGameRecord)
    suspend fun archiveAndStartNew(archivedGame: BingoGameRecord, newActiveGame: BingoGameRecord)
    suspend fun deleteExtraDraftGames(keepGameId: String)
}

interface BingoPreferencesContract {
    fun observeSelectedGridSize(): Flow<Int>
    suspend fun getSelectedGridSize(): Int
    suspend fun setSelectedGridSize(size: Int)

    fun observeDifficultyMode(): Flow<BingoDifficultyMode>
    suspend fun getDifficultyMode(): BingoDifficultyMode
    suspend fun setDifficultyMode(mode: BingoDifficultyMode)

    fun observeRecentBoards(): Flow<List<List<String>>>
    suspend fun getRecentBoards(): List<List<String>>
    suspend fun setRecentBoards(boards: List<List<String>>)
}
