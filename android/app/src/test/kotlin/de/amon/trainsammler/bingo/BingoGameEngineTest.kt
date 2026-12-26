package de.amon.trainsammler.bingo

import de.amon.trainsammler.data.shared.BingoCatalogDto
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.domain.bingo.BingoActionOutcome
import de.amon.trainsammler.domain.bingo.BingoBoardGenerator
import de.amon.trainsammler.domain.bingo.BingoDifficultyMode
import de.amon.trainsammler.domain.bingo.BingoGameEngine
import de.amon.trainsammler.domain.bingo.BingoGameEvaluator
import de.amon.trainsammler.domain.bingo.BingoGameRecord
import de.amon.trainsammler.domain.bingo.BingoIncident
import de.amon.trainsammler.domain.bingo.BingoPreferencesContract
import de.amon.trainsammler.domain.bingo.BingoRarity
import de.amon.trainsammler.domain.bingo.BingoRepositoryContract
import de.amon.trainsammler.sharedRepoDir
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.random.Random

class BingoGameEngineTest {

    private val json = Json {
        ignoreUnknownKeys = false
        isLenient = false
        explicitNulls = false
    }

    private fun loadCatalog(): List<BingoIncident> {
        val dto: BingoCatalogDto = json.decodeFromString(
            sharedRepoDir().resolve("bingo/incidents.json").readText(Charsets.UTF_8),
        )
        return BingoBoardGenerator.decodeCatalog(dto)
    }

    private fun loadRules(): GamificationRulesDto = json.decodeFromString(
        sharedRepoDir().resolve("rules/gamification.json").readText(Charsets.UTF_8),
    )

    private class FakeBingoRepository : BingoRepositoryContract {
        val games = MutableStateFlow<List<BingoGameRecord>>(emptyList())
        val deletedExtraDrafts = mutableListOf<String>()
        var archiveAtomicCalls = 0
        var failNextUpdate: Throwable? = null

        override fun observeActiveGame(): Flow<BingoGameRecord?> =
            games.map { list -> list.filter { !it.isArchived }.maxByOrNull { it.startedAtEpochMs } }

        override fun observeArchivedGames(): Flow<List<BingoGameRecord>> =
            games.map { list -> list.filter { it.isArchived }.sortedByDescending { it.completedAtEpochMs ?: 0L } }

        override suspend fun getActiveGame(): BingoGameRecord? =
            games.value.filter { !it.isArchived }.maxByOrNull { it.startedAtEpochMs }

        override suspend fun getDraftGames(): List<BingoGameRecord> =
            games.value.filter { !it.isArchived }.sortedByDescending { it.startedAtEpochMs }

        override suspend fun replaceActiveGame(game: BingoGameRecord) {
            games.value = games.value.filter { it.isArchived } + game
        }

        override suspend fun updateGame(game: BingoGameRecord) {
            failNextUpdate?.let {
                failNextUpdate = null
                throw it
            }
            games.value = games.value.map { if (it.id == game.id) game else it }
        }

        override suspend fun archiveAndStartNew(
            archivedGame: BingoGameRecord,
            newActiveGame: BingoGameRecord,
        ) {
            archiveAtomicCalls++
            games.value = games.value
                .filter { it.isArchived && it.id != archivedGame.id } +
                archivedGame +
                newActiveGame
        }

        override suspend fun deleteExtraDraftGames(keepGameId: String) {
            val extras = games.value.filter { !it.isArchived && it.id != keepGameId }
            deletedExtraDrafts.addAll(extras.map { it.id })
            games.value = games.value.filter { it.isArchived || it.id == keepGameId }
        }
    }

    private class FakeBingoPreferences(
        initialSize: Int = 3,
        initialMode: BingoDifficultyMode = BingoDifficultyMode.REALISTIC,
        initialRecent: List<List<String>> = emptyList(),
    ) : BingoPreferencesContract {
        private val size = MutableStateFlow(initialSize)
        private val mode = MutableStateFlow(initialMode)
        private val recent = MutableStateFlow(initialRecent)

        override fun observeSelectedGridSize(): Flow<Int> = size
        override suspend fun getSelectedGridSize(): Int = size.value
        override suspend fun setSelectedGridSize(size: Int) {
            this.size.value = size
        }

        override fun observeDifficultyMode(): Flow<BingoDifficultyMode> = mode
        override suspend fun getDifficultyMode(): BingoDifficultyMode = mode.value
        override suspend fun setDifficultyMode(mode: BingoDifficultyMode) {
            this.mode.value = mode
        }

        override fun observeRecentBoards(): Flow<List<List<String>>> = recent
        override suspend fun getRecentBoards(): List<List<String>> = recent.value
        override suspend fun setRecentBoards(boards: List<List<String>>) {
            recent.value = boards
        }
    }

    private fun createEngine(
        repo: FakeBingoRepository = FakeBingoRepository(),
        prefs: FakeBingoPreferences = FakeBingoPreferences(),
        clock: () -> Long = { 1_750_000_000_000L },
        seed: Long = 1234L,
    ): BingoGameEngine {
        var counter = 0
        return BingoGameEngine(
            catalog = loadCatalog(),
            rules = loadRules(),
            repository = repo,
            preferences = prefs,
            clock = clock,
            random = Random(seed),
            uuidProvider = { String.format(Locale.ROOT, "00000000-0000-4000-8000-%012d", ++counter) },
            dateFormatter = { "15.05.2026" },
        )
    }

    @Test
    fun loadOrCreateGameCreatesFreshBoardWhenNoneExists() = runTest {
        val repo = FakeBingoRepository()
        val prefs = FakeBingoPreferences(initialSize = 4, initialMode = BingoDifficultyMode.CLASSIC)
        val engine = createEngine(repo = repo, prefs = prefs)

        val outcome = engine.loadOrCreateGame() as BingoActionOutcome.Loaded
        assertTrue(outcome.createdNew)
        assertEquals(0, outcome.discardedDraftCount)
        assertEquals(4, outcome.game.gridSize)
        assertEquals(16, outcome.game.cells.size)
        assertEquals(1, prefs.getRecentBoards().size)
        assertEquals(16, prefs.getRecentBoards().first().size)
        assertEquals(outcome.game.id, engine.state.value.activeGame?.id)
    }

    @Test
    fun loadOrCreateGameDiscardsExtraDraftsWithoutArchiving() = runTest {
        val repo = FakeBingoRepository()
        val older = BingoGameRecord(
            id = "older-draft",
            startedAtEpochMs = 1_000L,
            gridSize = 3,
            isArchived = false,
            cells = emptyList(),
        )
        val newest = BingoGameRecord(
            id = "newest-draft",
            startedAtEpochMs = 2_000L,
            gridSize = 5,
            travelTitle = "ICE 512",
            isArchived = false,
            cells = emptyList(),
        )
        repo.games.value = listOf(older, newest)

        val prefs = FakeBingoPreferences(initialSize = 3)
        val engine = createEngine(repo = repo, prefs = prefs)

        val outcome = engine.loadOrCreateGame() as BingoActionOutcome.Loaded
        assertFalse(outcome.createdNew)
        assertEquals(1, outcome.discardedDraftCount)
        assertEquals("newest-draft", outcome.game.id)
        assertEquals(listOf("older-draft"), repo.deletedExtraDrafts)
        assertTrue(repo.games.value.none { it.isArchived })
        assertEquals(5, prefs.getSelectedGridSize())
        assertEquals("ICE 512", engine.state.value.tripName)
    }

    @Test
    fun toggleCellIgnoresJokerAndCelebratesRareOnlyOnce() = runTest {
        val repo = FakeBingoRepository()
        val engine = createEngine(repo = repo)
        val loaded = engine.startNewGame(size = 5, mode = BingoDifficultyMode.REALISTIC) as BingoActionOutcome.NewGameStarted

        val joker = loaded.game.cells.first { it.isJoker }
        val jokerOutcome = engine.toggleCell(joker.id)
        assertTrue(jokerOutcome is BingoActionOutcome.Ignored)

        val rareCell = loaded.game.cells.first { it.rarity == BingoRarity.RARE }
        val firstHit = engine.toggleCell(rareCell.id) as BingoActionOutcome.CellToggled
        assertTrue(firstHit.isChecked)
        assertTrue(firstHit.triggeredRareCelebration)
        assertEquals(rareCell.text, firstHit.rareTitle)
        assertEquals(90, firstHit.rareXp)

        val undo = engine.toggleCell(rareCell.id) as BingoActionOutcome.CellToggled
        assertFalse(undo.isChecked)
        assertFalse(undo.triggeredRareCelebration)

        val secondHit = engine.toggleCell(rareCell.id) as BingoActionOutcome.CellToggled
        assertTrue(secondHit.isChecked)
        assertFalse(secondHit.triggeredRareCelebration)
        assertEquals(0, secondHit.rareXp)
    }

    @Test
    fun completingAndUndoingWinLineUpdatesBingoStateAndCompletedTimestamp() = runTest {
        var now = 10_000L
        val repo = FakeBingoRepository()
        val engine = createEngine(repo = repo, clock = { now })
        val started = engine.startNewGame(size = 3) as BingoActionOutcome.NewGameStarted

        val firstRow = started.game.sortedCells.take(3)
        now = 11_000L
        engine.toggleCell(firstRow[0].id)
        now = 12_000L
        engine.toggleCell(firstRow[1].id)
        now = 13_000L
        val winOutcome = engine.toggleCell(firstRow[2].id) as BingoActionOutcome.CellToggled

        assertTrue(winOutcome.bingoJustAchieved)
        assertFalse(winOutcome.bingoJustLost)
        assertTrue(winOutcome.game.isBingoAchieved)
        assertEquals(13_000L, winOutcome.game.completedAtEpochMs)
        assertEquals("Reihe 1 komplett!", winOutcome.winningLineLabel)
        assertEquals(setOf(0, 1, 2), engine.state.value.winningCellIndices)

        // Untoggle bricht das Bingo wieder auf
        now = 14_000L
        val undoOutcome = engine.toggleCell(firstRow[1].id) as BingoActionOutcome.CellToggled
        assertFalse(undoOutcome.bingoJustAchieved)
        assertTrue(undoOutcome.bingoJustLost)
        assertFalse(undoOutcome.game.isBingoAchieved)
        assertNull(undoOutcome.game.completedAtEpochMs)
        assertNull(undoOutcome.winningLineLabel)
        assertEquals(emptySet<Int>(), engine.state.value.winningCellIndices)
    }

    @Test
    fun replaceSingleCellResetsCheckAndCelebrationAndRecomputesWin() = runTest {
        val repo = FakeBingoRepository()
        val engine = createEngine(repo = repo)
        val started = engine.startNewGame(size = 3) as BingoActionOutcome.NewGameStarted

        // Ein seltenes Feld separat abhaken (didCelebrateRare = true) und tauschen -> Reset auf false
        val rareTarget = started.game.cells.first { it.rarity == BingoRarity.RARE }
        val rareHit = engine.toggleCell(rareTarget.id) as BingoActionOutcome.CellToggled
        assertTrue(rareHit.triggeredRareCelebration)
        val replacedRare = engine.replaceSingleCell(rareTarget.id) as BingoActionOutcome.CellReplaced
        val updatedRare = replacedRare.game.cells.first { it.id == rareTarget.id }
        assertNotEquals(rareTarget.catalogId, updatedRare.catalogId)
        assertEquals(BingoRarity.RARE, updatedRare.rarity)
        assertFalse(updatedRare.isChecked)
        assertFalse(updatedRare.didCelebrateRare)

        // Erste Reihe komplett abhaken -> Bingo
        val freshFirstRow = engine.state.value.activeGame!!.sortedCells.take(3)
        freshFirstRow.forEach { engine.toggleCell(it.id) }
        assertTrue(engine.state.value.activeGame!!.isBingoAchieved)

        val target = freshFirstRow[1]
        val replaced = engine.replaceSingleCell(target.id) as BingoActionOutcome.CellReplaced
        val updatedCell = replaced.game.cells.first { it.id == target.id }

        assertNotEquals(target.catalogId, updatedCell.catalogId)
        assertEquals(target.rarity, updatedCell.rarity)
        assertFalse(updatedCell.isChecked)
        assertFalse(updatedCell.didCelebrateRare)
        assertTrue(replaced.bingoJustLost)
        assertFalse(replaced.game.isBingoAchieved)
        assertNull(replaced.game.completedAtEpochMs)
        assertNull(replaced.winningLineLabel)

        // Joker darf nicht ersetzt werden
        val bigGame = engine.startNewGame(size = 5) as BingoActionOutcome.NewGameStarted
        val joker = bigGame.game.cells.first { it.isJoker }
        assertTrue(engine.replaceSingleCell(joker.id) is BingoActionOutcome.Ignored)
    }

    @Test
    fun finishCurrentTripRejectsEmptyRoundEvenWith5x5Joker() = runTest {
        val repo = FakeBingoRepository()
        val engine = createEngine(repo = repo)
        engine.startNewGame(size = 5)

        val outcome = engine.finishCurrentTrip("Leere Fahrt")
        assertTrue(outcome is BingoActionOutcome.Ignored)
        assertTrue(repo.games.value.none { it.isArchived })
        assertEquals(0, repo.archiveAtomicCalls)
    }

    @Test
    fun finishCurrentTripArchivesAtomicallyWithFallbackTitleAndStartsFreshBoard() = runTest {
        val rules = loadRules()
        var now = 20_000L
        val repo = FakeBingoRepository()
        val engine = createEngine(repo = repo, clock = { now })
        val started = engine.startNewGame(size = 3) as BingoActionOutcome.NewGameStarted

        val firstCell = started.game.sortedCells.first()
        engine.toggleCell(firstCell.id)
        val expectedXp = firstCell.rarity.xpPoints(rules)

        now = 25_000L
        val finished = engine.finishCurrentTrip("  ") as BingoActionOutcome.TripFinished
        assertEquals(1, repo.archiveAtomicCalls)
        assertTrue(finished.archivedGame.isArchived)
        assertEquals("Fahrt am 15.05.2026", finished.finalTitle)
        assertEquals("Fahrt am 15.05.2026", finished.archivedGame.travelTitle)
        assertEquals(25_000L, finished.archivedGame.completedAtEpochMs)
        assertEquals(expectedXp, finished.earnedXp)
        assertEquals(expectedXp, BingoGameEvaluator.earnedXP(finished.archivedGame, rules))
        assertFalse(finished.newActiveGame.isArchived)
        assertNotEquals(finished.archivedGame.id, finished.newActiveGame.id)
        assertEquals("", engine.state.value.tripName)
        assertEquals(1, repo.games.value.count { it.isArchived })
        assertEquals(1, repo.games.value.count { !it.isArchived })
    }

    @Test
    fun discardCurrentRoundNeverArchivesAndRecentBoardsCappedToThree() = runTest {
        val repo = FakeBingoRepository()
        val prefs = FakeBingoPreferences()
        val engine = createEngine(repo = repo, prefs = prefs)

        engine.startNewGame(size = 3)
        val firstCell = engine.state.value.activeGame!!.sortedCells.first()
        engine.toggleCell(firstCell.id)

        val discarded = engine.discardCurrentRound() as BingoActionOutcome.RoundDiscarded
        assertFalse(discarded.newActiveGame.isArchived)
        assertTrue(repo.games.value.none { it.isArchived })
        assertEquals(2, prefs.getRecentBoards().size)

        // 2 weitere Bretter starten -> Historie bleibt auf 3 begrenzt
        engine.startNewGame(size = 3)
        val fourth = engine.startNewGame(size = 3) as BingoActionOutcome.NewGameStarted
        assertEquals(3, prefs.getRecentBoards().size)
        assertEquals(
            fourth.game.cells.mapNotNull { it.catalogId }.toSet(),
            prefs.getRecentBoards().last().toSet(),
        )
    }

    @Test
    fun updateTripTitleNormalizesWhitespaceAndEmptyString() = runTest {
        val repo = FakeBingoRepository()
        val engine = createEngine(repo = repo)
        engine.startNewGame(size = 3)

        val updated = engine.updateTripTitle("  ICE 618 nach München  ") as BingoActionOutcome.TripTitleUpdated
        assertEquals("ICE 618 nach München", updated.game.travelTitle)
        assertEquals("ICE 618 nach München", engine.state.value.tripName)

        val cleared = engine.updateTripTitle("   ") as BingoActionOutcome.TripTitleUpdated
        assertNull(cleared.game.travelTitle)
        assertEquals("", engine.state.value.tripName)
    }

    @Test
    fun repositoryFailureReturnsErrorOutcomeAndSetsLastError() = runTest {
        val repo = FakeBingoRepository()
        val engine = createEngine(repo = repo)
        val started = engine.startNewGame(size = 3) as BingoActionOutcome.NewGameStarted

        repo.failNextUpdate = IllegalStateException("SQLite disk full")
        val outcome = engine.toggleCell(started.game.sortedCells.first().id)
        assertTrue(outcome is BingoActionOutcome.Error)
        assertEquals("SQLite disk full", (outcome as BingoActionOutcome.Error).message)
        assertEquals("SQLite disk full", engine.state.value.lastError)
    }
}
