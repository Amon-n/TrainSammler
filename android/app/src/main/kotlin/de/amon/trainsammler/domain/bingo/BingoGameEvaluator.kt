package de.amon.trainsammler.domain.bingo

import de.amon.trainsammler.data.shared.GamificationRulesDto

/**
 * Reine Fachlogik zur Auswertung von DB-Bingo-Brettern gemäß `ios/Models/BingoGame.swift`
 * und `ios/ViewModels/BingoViewModel.swift`.
 */
object BingoGameEvaluator {

    fun bingoLines(gridSize: Int): List<List<Int>> {
        if (gridSize <= 0) return emptyList()
        val rows = (0 until gridSize).map { row ->
            (0 until gridSize).map { col -> row * gridSize + col }
        }
        val columns = (0 until gridSize).map { col ->
            (0 until gridSize).map { row -> row * gridSize + col }
        }
        val diag1 = (0 until gridSize).map { i -> i * gridSize + i }
        val diag2 = (0 until gridSize).map { i -> i * gridSize + (gridSize - 1 - i) }
        return rows + columns + listOf(diag1, diag2)
    }

    fun winningCellIndices(game: BingoGameRecord): Set<Int> {
        val sorted = game.sortedCells
        val expectedSize = game.gridSize * game.gridSize
        if (game.gridSize <= 0 || sorted.size != expectedSize) return emptySet()

        val indices = mutableSetOf<Int>()
        for (line in bingoLines(game.gridSize)) {
            if (line.all { sorted[it].isChecked }) {
                for (pos in line) {
                    indices.add(sorted[pos].positionIndex)
                }
            }
        }
        return indices
    }

    fun winningLineLabel(game: BingoGameRecord): String? {
        val size = game.gridSize
        val sorted = game.sortedCells
        if (size <= 0 || sorted.size != size * size) return null

        // 1. Reihen prüfen
        for (row in 0 until size) {
            val complete = (0 until size).all { col -> sorted[row * size + col].isChecked }
            if (complete) return "Reihe ${row + 1} komplett!"
        }

        // 2. Spalten prüfen
        for (col in 0 until size) {
            val complete = (0 until size).all { row -> sorted[row * size + col].isChecked }
            if (complete) return "Spalte ${col + 1} komplett!"
        }

        // 3. Diagonale 1 (oben-links nach unten-rechts)
        if ((0 until size).all { i -> sorted[i * size + i].isChecked }) {
            return "Diagonale komplett!"
        }

        // 4. Diagonale 2 (oben-rechts nach unten-links)
        if ((0 until size).all { i -> sorted[i * size + (size - 1 - i)].isChecked }) {
            return "Diagonale komplett!"
        }

        return null
    }

    fun isBingoAchieved(game: BingoGameRecord): Boolean = winningLineLabel(game) != null

    fun bestLineCheckedCount(game: BingoGameRecord): Int {
        val size = game.gridSize
        val sorted = game.sortedCells
        if (size <= 0 || sorted.size != size * size) return 0

        return bingoLines(size)
            .maxOfOrNull { line -> line.count { sorted[it].isChecked } }
            ?: 0
    }

    fun remainingForBingo(game: BingoGameRecord): Int =
        maxOf(0, game.gridSize - bestLineCheckedCount(game))

    /** Anzahl der vom Nutzer abgehakten Vorfälle (ohne Gratis-Joker). */
    fun checkedIncidentsCount(game: BingoGameRecord): Int =
        game.cells.count { it.isChecked && !it.isJoker }

    /** Berechnete Bahn-XP für diese Bingo-Fahrt (Zellen ohne Joker + Bonus bei erreichtem Bingo). */
    fun earnedXP(game: BingoGameRecord, rules: GamificationRulesDto): Int {
        val cellXp = game.cells
            .filter { it.isChecked && !it.isJoker }
            .sumOf { it.rarity.xpPoints(rules) }
        val bingoBonus = if (game.isBingoAchieved) rules.bingo.bingoBonusXP else 0
        return cellXp + bingoBonus
    }
}
