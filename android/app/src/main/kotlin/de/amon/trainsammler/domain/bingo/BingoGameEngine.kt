package de.amon.trainsammler.domain.bingo

import de.amon.trainsammler.data.shared.GamificationRulesDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

/**
 * Vollständige DB-Bingo-Lebenszykluslogik gemäß `ios/ViewModels/BingoViewModel.swift`.
 * Plattformfrei für Compose/ViewModel-Anbindung in WP7 und reine JVM-Tests.
 */
class BingoGameEngine(
    private val catalog: List<BingoIncident>,
    private val rules: GamificationRulesDto,
    private val repository: BingoRepositoryContract,
    private val preferences: BingoPreferencesContract,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val random: Random = Random.Default,
    private val uuidProvider: () -> String = { newCanonicalUuid() },
    private val dateFormatter: (Long) -> String = ::defaultGermanDate,
) {
    private val _state = MutableStateFlow(BingoEngineState())
    val state: StateFlow<BingoEngineState> = _state.asStateFlow()

    val archivedGames: Flow<List<BingoGameRecord>>
        get() = repository.observeArchivedGames()

    init {
        require(rules.bingo.eligibleTrainScope == BingoBoardGenerator.EXPECTED_TRAIN_SCOPE) {
            "Ungültiger eligibleTrainScope '${rules.bingo.eligibleTrainScope}' " +
                "(erwartet: '${BingoBoardGenerator.EXPECTED_TRAIN_SCOPE}')."
        }
        require(catalog.isNotEmpty()) { "Bingo-Katalog darf nicht leer sein." }
    }

    suspend fun loadOrCreateGame(): BingoActionOutcome = runGuarded {
        val savedSize = preferences.getSelectedGridSize()
            .takeIf { it in rules.bingo.gridSizes }
            ?: rules.bingo.gridSizes.first()
        val savedMode = preferences.getDifficultyMode()

        val drafts = repository.getDraftGames().sortedByDescending { it.startedAtEpochMs }
        if (drafts.isNotEmpty()) {
            val active = drafts.first()
            val extraCount = drafts.size - 1
            if (extraCount > 0) {
                repository.deleteExtraDraftGames(keepGameId = active.id)
            }
            if (active.gridSize in rules.bingo.gridSizes && active.gridSize != savedSize) {
                preferences.setSelectedGridSize(active.gridSize)
            }
            publishActiveGame(
                game = active,
                selectedGridSize = active.gridSize,
                difficultyMode = savedMode,
            )
            BingoActionOutcome.Loaded(
                game = active,
                createdNew = false,
                discardedDraftCount = extraCount,
            )
        } else {
            val created = createAndPersistNewGame(
                size = savedSize,
                title = null,
                mode = savedMode,
                persistAsReplacement = true,
            )
            BingoActionOutcome.Loaded(
                game = created,
                createdNew = true,
                discardedDraftCount = 0,
            )
        }
    }

    suspend fun startNewGame(
        size: Int,
        title: String? = null,
        mode: BingoDifficultyMode? = null,
    ): BingoActionOutcome = runGuarded {
        if (size !in rules.bingo.gridSizes) {
            return@runGuarded BingoActionOutcome.Ignored("Ungültige Brettgröße: $size.")
        }
        val nextMode = mode ?: preferences.getDifficultyMode()
        val newGame = createAndPersistNewGame(
            size = size,
            title = title,
            mode = nextMode,
            persistAsReplacement = true,
        )
        BingoActionOutcome.NewGameStarted(game = newGame)
    }

    suspend fun toggleCell(cellId: String): BingoActionOutcome = runGuarded {
        val current = currentActiveGame()
            ?: return@runGuarded BingoActionOutcome.Ignored("Kein aktives Bingo-Spiel.")
        val targetIndex = current.cells.indexOfFirst { it.id.equals(cellId, ignoreCase = true) }
        if (targetIndex < 0) {
            return@runGuarded BingoActionOutcome.Ignored("Feld '$cellId' nicht gefunden.")
        }
        val cell = current.cells[targetIndex]
        if (cell.isJoker) {
            return@runGuarded BingoActionOutcome.Ignored("Joker-Feld ist fest abgehakt.")
        }

        val celebrate = cell.rarity == BingoRarity.RARE && !cell.isChecked && !cell.didCelebrateRare
        val updatedCell = cell.copy(
            isChecked = !cell.isChecked,
            didCelebrateRare = cell.didCelebrateRare || celebrate,
        )
        val updatedCells = current.cells.toMutableList().apply { set(targetIndex, updatedCell) }
        val evaluation = evaluateAndApplyWinState(current.copy(cells = updatedCells), previous = current)

        repository.updateGame(evaluation.game)
        publishActiveGame(
            game = evaluation.game,
            selectedGridSize = evaluation.game.gridSize,
            difficultyMode = _state.value.difficultyMode,
        )

        BingoActionOutcome.CellToggled(
            game = evaluation.game,
            cellId = updatedCell.id,
            isChecked = updatedCell.isChecked,
            triggeredRareCelebration = celebrate,
            rareTitle = if (celebrate) updatedCell.text else null,
            rareXp = if (celebrate) updatedCell.rarity.xpPoints(rules) else 0,
            bingoJustAchieved = evaluation.bingoJustAchieved,
            bingoJustLost = evaluation.bingoJustLost,
            winningLineLabel = evaluation.winningLineLabel,
        )
    }

    suspend fun replaceSingleCell(cellId: String): BingoActionOutcome = runGuarded {
        val current = currentActiveGame()
            ?: return@runGuarded BingoActionOutcome.Ignored("Kein aktives Bingo-Spiel.")
        val targetIndex = current.cells.indexOfFirst { it.id.equals(cellId, ignoreCase = true) }
        if (targetIndex < 0) {
            return@runGuarded BingoActionOutcome.Ignored("Feld '$cellId' nicht gefunden.")
        }
        val cell = current.cells[targetIndex]
        if (cell.isJoker) {
            return@runGuarded BingoActionOutcome.Ignored("Joker-Feld kann nicht getauscht werden.")
        }

        val others = current.cells.filter { !it.id.equals(cell.id, ignoreCase = true) && !it.isJoker }
        val ids = current.cells.mapNotNull { it.catalogId }.toSet()
        val titles = current.cells.map { it.text }.toSet()
        val otherIds = others.mapNotNull { it.catalogId }.toSet()
        val otherTitles = others.map { it.text }.toSet()
        val groups = catalog
            .filter { it.id in otherIds || it.text in otherTitles }
            .mapNotNull { it.exclusivityGroup }
            .toSet()
        val otherThemes = others.map { it.category }.toSet()

        val recentIds = preferences.getRecentBoards().flatten().toSet()
        val generator = BingoBoardGenerator(
            catalog = catalog,
            rules = rules,
            recentIds = recentIds,
            random = random,
        )
        val replacement = generator.replacement(
            rarity = cell.rarity,
            excludingIds = ids,
            titles = titles,
            groups = groups,
            otherThemes = otherThemes,
            size = current.gridSize,
        ) ?: return@runGuarded BingoActionOutcome.Ignored("Kein passendes Ersatzfeld verfügbar.")

        val updatedCell = cell.copy(
            catalogId = replacement.id,
            text = replacement.text,
            rule = replacement.rule,
            iconKey = replacement.iconKey,
            iconName = replacement.iconName,
            rarity = replacement.rarity,
            category = replacement.category,
            isChecked = false,
            didCelebrateRare = false,
        )
        val updatedCells = current.cells.toMutableList().apply { set(targetIndex, updatedCell) }
        val evaluation = evaluateAndApplyWinState(current.copy(cells = updatedCells), previous = current)

        repository.updateGame(evaluation.game)
        publishActiveGame(
            game = evaluation.game,
            selectedGridSize = evaluation.game.gridSize,
            difficultyMode = _state.value.difficultyMode,
        )

        BingoActionOutcome.CellReplaced(
            game = evaluation.game,
            cellId = updatedCell.id,
            newIncident = replacement,
            bingoJustLost = evaluation.bingoJustLost,
            winningLineLabel = evaluation.winningLineLabel,
        )
    }

    suspend fun finishCurrentTrip(customTitle: String? = null): BingoActionOutcome = runGuarded {
        val current = currentActiveGame()
            ?: return@runGuarded BingoActionOutcome.Ignored("Kein aktives Bingo-Spiel.")
        if (BingoGameEvaluator.checkedIncidentsCount(current) == 0 && !current.isBingoAchieved) {
            return@runGuarded BingoActionOutcome.Ignored(
                "Leere Bingo-Runde ohne abgehakte Ereignisse wird nicht archiviert.",
            )
        }

        val trimmedCustom = customTitle?.trim().orEmpty()
        val trimmedExisting = current.travelTitle?.trim().orEmpty()
        val finalTitle = when {
            trimmedCustom.isNotEmpty() -> trimmedCustom
            trimmedExisting.isNotEmpty() -> trimmedExisting
            else -> "Fahrt am ${dateFormatter(current.startedAtEpochMs)}"
        }

        val archivedGame = current.copy(
            travelTitle = finalTitle,
            completedAtEpochMs = clock(),
            isArchived = true,
        )
        val earnedXp = BingoGameEvaluator.earnedXP(archivedGame, rules)

        val nextSize = preferences.getSelectedGridSize()
            .takeIf { it in rules.bingo.gridSizes }
            ?: current.gridSize
        val nextMode = preferences.getDifficultyMode()
        val recentBoards = preferences.getRecentBoards()
        val (newActiveGame, boardIds) = buildNewBoardGame(
            size = nextSize,
            title = null,
            mode = nextMode,
            recentBoards = recentBoards,
        )

        repository.archiveAndStartNew(
            archivedGame = archivedGame,
            newActiveGame = newActiveGame,
        )
        appendRecentBoard(recentBoards, boardIds)
        preferences.setSelectedGridSize(nextSize)
        preferences.setDifficultyMode(nextMode)

        publishActiveGame(
            game = newActiveGame,
            selectedGridSize = nextSize,
            difficultyMode = nextMode,
        )

        BingoActionOutcome.TripFinished(
            archivedGame = archivedGame,
            newActiveGame = newActiveGame,
            earnedXp = earnedXp,
            finalTitle = finalTitle,
        )
    }

    suspend fun discardCurrentRound(): BingoActionOutcome = runGuarded {
        val savedSize = preferences.getSelectedGridSize()
            .takeIf { it in rules.bingo.gridSizes }
            ?: _state.value.selectedGridSize.takeIf { it in rules.bingo.gridSizes }
            ?: rules.bingo.gridSizes.first()
        val savedMode = preferences.getDifficultyMode()
        val newActiveGame = createAndPersistNewGame(
            size = savedSize,
            title = null,
            mode = savedMode,
            persistAsReplacement = true,
        )
        BingoActionOutcome.RoundDiscarded(newActiveGame = newActiveGame)
    }

    suspend fun updateTripTitle(title: String?): BingoActionOutcome = runGuarded {
        val current = currentActiveGame()
            ?: return@runGuarded BingoActionOutcome.Ignored("Kein aktives Bingo-Spiel.")
        val normalizedTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val updated = current.copy(travelTitle = normalizedTitle)
        repository.updateGame(updated)
        publishActiveGame(
            game = updated,
            selectedGridSize = updated.gridSize,
            difficultyMode = _state.value.difficultyMode,
        )
        BingoActionOutcome.TripTitleUpdated(game = updated)
    }

    private suspend fun createAndPersistNewGame(
        size: Int,
        title: String?,
        mode: BingoDifficultyMode,
        persistAsReplacement: Boolean,
    ): BingoGameRecord {
        val recentBoards = preferences.getRecentBoards()
        val (newGame, boardIds) = buildNewBoardGame(
            size = size,
            title = title,
            mode = mode,
            recentBoards = recentBoards,
        )
        if (persistAsReplacement) {
            repository.replaceActiveGame(newGame)
        }
        appendRecentBoard(recentBoards, boardIds)
        preferences.setSelectedGridSize(size)
        preferences.setDifficultyMode(mode)
        publishActiveGame(
            game = newGame,
            selectedGridSize = size,
            difficultyMode = mode,
        )
        return newGame
    }

    private fun buildNewBoardGame(
        size: Int,
        title: String?,
        mode: BingoDifficultyMode,
        recentBoards: List<List<String>>,
    ): Pair<BingoGameRecord, List<String>> {
        val generator = BingoBoardGenerator(
            catalog = catalog,
            rules = rules,
            recentIds = recentBoards.flatten().toSet(),
            random = random,
        )
        val slots = generator.board(size = size, chaos = mode.isChaos)
        val cells = slots.mapIndexed { index, item ->
            if (item == null) {
                BingoCellRecord.joker(positionIndex = index, id = nextUuid())
            } else {
                BingoCellRecord.fromIncident(incident = item, positionIndex = index, id = nextUuid())
            }
        }
        val normalizedTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val newGame = BingoGameRecord(
            id = nextUuid(),
            startedAtEpochMs = clock(),
            completedAtEpochMs = null,
            gridSize = size,
            travelTitle = normalizedTitle,
            isBingoAchieved = false,
            isArchived = false,
            cells = cells,
        )
        val boardIds = slots.mapNotNull { it?.id }
        return newGame to boardIds
    }

    private suspend fun appendRecentBoard(
        existing: List<List<String>>,
        boardIds: List<String>,
    ) {
        val historyCount = rules.bingo.recentBoardsHistoryCount.coerceAtLeast(0)
        val updated = if (historyCount == 0) {
            emptyList()
        } else {
            (existing + listOf(boardIds)).takeLast(historyCount)
        }
        preferences.setRecentBoards(updated)
    }

    private fun evaluateAndApplyWinState(
        candidate: BingoGameRecord,
        previous: BingoGameRecord,
    ): WinEvaluation {
        val winLabel = BingoGameEvaluator.winningLineLabel(candidate)
        val won = winLabel != null
        val changed = previous.isBingoAchieved != won
        val completedAt = if (changed) {
            if (won) clock() else null
        } else {
            previous.completedAtEpochMs
        }
        val updated = candidate.copy(
            isBingoAchieved = won,
            completedAtEpochMs = completedAt,
        )
        return WinEvaluation(
            game = updated,
            winningLineLabel = winLabel,
            bingoJustAchieved = changed && won,
            bingoJustLost = changed && !won,
        )
    }

    private suspend fun currentActiveGame(): BingoGameRecord? =
        repository.getActiveGame() ?: _state.value.activeGame

    private fun publishActiveGame(
        game: BingoGameRecord,
        selectedGridSize: Int,
        difficultyMode: BingoDifficultyMode,
    ) {
        _state.value = _state.value.copy(
            activeGame = game,
            selectedGridSize = selectedGridSize,
            difficultyMode = difficultyMode,
            tripName = game.travelTitle.orEmpty(),
            winningLineLabel = BingoGameEvaluator.winningLineLabel(game),
            winningCellIndices = BingoGameEvaluator.winningCellIndices(game),
            lastError = null,
        )
    }

    private fun nextUuid(): String = uuidProvider().lowercase(Locale.ROOT)

    private suspend fun runGuarded(block: suspend () -> BingoActionOutcome): BingoActionOutcome =
        try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val message = e.message ?: "Unbekannter DB-Bingo-Fehler."
            _state.value = _state.value.copy(lastError = message)
            BingoActionOutcome.Error(message = message, cause = e)
        }

    private data class WinEvaluation(
        val game: BingoGameRecord,
        val winningLineLabel: String?,
        val bingoJustAchieved: Boolean,
        val bingoJustLost: Boolean,
    )

    companion object {
        private val germanDateFormatter: DateTimeFormatter =
            DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.GERMAN)

        private fun defaultGermanDate(epochMs: Long): String =
            Instant.ofEpochMilli(epochMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(germanDateFormatter)
    }
}
