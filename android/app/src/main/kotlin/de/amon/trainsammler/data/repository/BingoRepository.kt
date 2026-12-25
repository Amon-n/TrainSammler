package de.amon.trainsammler.data.repository

import androidx.room.withTransaction
import de.amon.trainsammler.data.local.TrainSammlerDatabase
import de.amon.trainsammler.data.local.entity.BingoCellEntity
import de.amon.trainsammler.data.local.entity.BingoGameEntity
import de.amon.trainsammler.data.local.entity.BingoGameWithCells
import de.amon.trainsammler.domain.bingo.BingoCellRecord
import de.amon.trainsammler.domain.bingo.BingoGameRecord
import de.amon.trainsammler.domain.bingo.BingoRarity
import de.amon.trainsammler.domain.bingo.BingoRepositoryContract
import de.amon.trainsammler.domain.spotting.UuidNormalizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Room-gestützte Implementierung von [BingoRepositoryContract].
 */
class BingoRepository(
    private val database: TrainSammlerDatabase,
) : BingoRepositoryContract {
    private val bingoDao = database.bingoDao()

    override fun observeActiveGame(): Flow<BingoGameRecord?> =
        bingoDao.observeActiveGame().map { it?.toDomainRecord() }

    override fun observeArchivedGames(): Flow<List<BingoGameRecord>> =
        bingoDao.observeArchivedGames().map { games -> games.map { it.toDomainRecord() } }

    override suspend fun getActiveGame(): BingoGameRecord? =
        bingoDao.getActiveGame()?.toDomainRecord()

    override suspend fun getDraftGames(): List<BingoGameRecord> =
        bingoDao.getDraftGames().map { it.toDomainRecord() }

    override suspend fun replaceActiveGame(game: BingoGameRecord) {
        val activeGame = game.copy(isArchived = false)
        val (gameEntity, cellEntities) = activeGame.toEntities()
        database.withTransaction {
            bingoDao.deleteAllDraftGames()
            bingoDao.insertGame(gameEntity)
            if (cellEntities.isNotEmpty()) {
                bingoDao.insertCells(cellEntities)
            }
        }
    }

    override suspend fun updateGame(game: BingoGameRecord) {
        val (gameEntity, cellEntities) = game.toEntities()
        database.withTransaction {
            bingoDao.upsertGameWithCells(gameEntity, cellEntities)
        }
    }

    override suspend fun archiveAndStartNew(
        archivedGame: BingoGameRecord,
        newActiveGame: BingoGameRecord,
    ) {
        val (archivedEntity, archivedCells) = archivedGame.copy(isArchived = true).toEntities()
        val (newEntity, newCells) = newActiveGame.copy(isArchived = false).toEntities()
        database.withTransaction {
            bingoDao.upsertGameWithCells(archivedEntity, archivedCells)
            bingoDao.deleteAllDraftGames()
            bingoDao.insertGame(newEntity)
            if (newCells.isNotEmpty()) {
                bingoDao.insertCells(newCells)
            }
        }
    }

    override suspend fun deleteExtraDraftGames(keepGameId: String) {
        val canonicalKeepId = UuidNormalizer.normalize(keepGameId)
        database.withTransaction {
            bingoDao.deleteDraftGamesExcept(canonicalKeepId)
        }
    }

    private fun BingoGameWithCells.toDomainRecord(): BingoGameRecord = BingoGameRecord(
        id = UuidNormalizer.normalize(game.id),
        startedAtEpochMs = game.startedAtEpochMs,
        completedAtEpochMs = game.completedAtEpochMs,
        gridSize = game.gridSize,
        travelTitle = game.travelTitle,
        isBingoAchieved = game.isBingoAchieved,
        isArchived = game.isArchived,
        cells = cells
            .sortedBy { it.positionIndex }
            .map { cell ->
                BingoCellRecord(
                    id = UuidNormalizer.normalize(cell.id),
                    catalogId = cell.catalogId,
                    text = cell.text,
                    rule = cell.rule,
                    iconKey = cell.iconKey,
                    iconName = cell.iconName,
                    rarity = BingoRarity.fromJsonValue(cell.rarityRaw),
                    category = cell.category,
                    isChecked = cell.isChecked,
                    isJoker = cell.isJoker,
                    positionIndex = cell.positionIndex,
                    didCelebrateRare = cell.didCelebrateRare,
                    likelihoodPercent = cell.likelihoodPercent,
                )
            },
    )

    private fun BingoGameRecord.toEntities(): Pair<BingoGameEntity, List<BingoCellEntity>> {
        val canonicalGameId = UuidNormalizer.normalize(id)
        val gameEntity = BingoGameEntity(
            id = canonicalGameId,
            startedAtEpochMs = startedAtEpochMs,
            completedAtEpochMs = completedAtEpochMs,
            gridSize = gridSize,
            travelTitle = travelTitle,
            isBingoAchieved = isBingoAchieved,
            isArchived = isArchived,
        )
        val cellEntities = cells.map { cell ->
            BingoCellEntity(
                id = UuidNormalizer.normalize(cell.id),
                gameId = canonicalGameId,
                positionIndex = cell.positionIndex,
                catalogId = cell.catalogId,
                text = cell.text,
                rule = cell.rule,
                iconKey = cell.iconKey,
                iconName = cell.iconName,
                rarityRaw = cell.rarity.jsonValue,
                category = cell.category,
                isChecked = cell.isChecked,
                isJoker = cell.isJoker,
                didCelebrateRare = cell.didCelebrateRare,
                likelihoodPercent = cell.likelihoodPercent,
            )
        }
        return gameEntity to cellEntities
    }
}
