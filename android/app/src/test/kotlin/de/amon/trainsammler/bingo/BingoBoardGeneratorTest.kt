package de.amon.trainsammler.bingo

import de.amon.trainsammler.data.shared.BingoCatalogDto
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.domain.bingo.BingoBoardGenerator
import de.amon.trainsammler.domain.bingo.BingoCellRecord
import de.amon.trainsammler.domain.bingo.BingoGameEvaluator
import de.amon.trainsammler.domain.bingo.BingoGameRecord
import de.amon.trainsammler.domain.bingo.BingoIconMapper
import de.amon.trainsammler.domain.bingo.BingoIncident
import de.amon.trainsammler.domain.bingo.BingoRarity
import de.amon.trainsammler.sharedRepoDir
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BingoBoardGeneratorTest {

    private val json = Json {
        ignoreUnknownKeys = false
        isLenient = false
        explicitNulls = false
    }

    private fun loadCatalogDto(): BingoCatalogDto =
        json.decodeFromString(sharedRepoDir().resolve("bingo/incidents.json").readText(Charsets.UTF_8))

    private fun loadRulesDto(): GamificationRulesDto =
        json.decodeFromString(sharedRepoDir().resolve("rules/gamification.json").readText(Charsets.UTF_8))

    private fun loadCatalog(): List<BingoIncident> =
        BingoBoardGenerator.decodeCatalog(loadCatalogDto())

    @Test
    fun sameSeedProducesIdenticalBoard() {
        val catalog = loadCatalog()
        val rules = loadRulesDto()
        val board1 = BingoBoardGenerator(catalog, rules, random = Random(42L)).board(size = 5, chaos = true)
        val board2 = BingoBoardGenerator(catalog, rules, random = Random(42L)).board(size = 5, chaos = true)

        assertEquals(board1.map { it?.id }, board2.map { it?.id })
    }

    @Test
    fun recentIdsExclusionAvoidsLastThreeBoardsWhenCandidatesRemain() {
        val catalog = loadCatalog()
        val rules = loadRulesDto()
        val history = ArrayDeque<Set<String>>()

        repeat(3) { seed ->
            val generator = BingoBoardGenerator(
                catalog = catalog,
                rules = rules,
                recentIds = history.flatten().toSet(),
                random = Random(100L + seed),
            )
            val boardIds = generator.board(size = 3, chaos = false).mapNotNull { it?.id }.toSet()
            assertTrue(boardIds.intersect(history.flatten().toSet()).isEmpty())
            history.addLast(boardIds)
        }

        // 4. Brett darf keine der letzten 3 Bretter wiederholen, da 240 Ereignisse verfügbar sind
        val recentThree = history.flatten().toSet()
        val fourthIds = BingoBoardGenerator(
            catalog = catalog,
            rules = rules,
            recentIds = recentThree,
            random = Random(103L),
        ).board(size = 3, chaos = false).mapNotNull { it?.id }.toSet()

        assertTrue(
            "4. Brett wiederholte IDs aus den letzten 3 Brettern: ${fourthIds.intersect(recentThree)}",
            fourthIds.intersect(recentThree).isEmpty(),
        )
    }

    @Test
    fun chooseFallsBackToFullPoolWhenAllCandidatesAreRecent() {
        val catalog = loadCatalog().take(3)
        val rules = loadRulesDto()
        val recentIds = catalog.map { it.id }.toSet()
        val generator = BingoBoardGenerator(catalog, rules, recentIds = recentIds, random = Random(7L))

        val picked = generator.choose(catalog)
        assertNotNull(picked)
        assertTrue(picked!!.id in recentIds)
    }

    @Test
    fun replacementPrefersMissingCategoryAndRespectsExclusivityGroups() {
        val catalog = loadCatalog()
        val rules = loadRulesDto()
        val rareWithGroup = catalog.first { it.rarity == BingoRarity.RARE && it.exclusivityGroup != null }
        val sameGroupOther = catalog.firstOrNull {
            it.id != rareWithGroup.id && it.exclusivityGroup == rareWithGroup.exclusivityGroup
        }
        val otherThemes = catalog.map { it.category }.distinct().drop(1).toSet()
        val missingTheme = catalog.map { it.category }.distinct().first()

        val generator = BingoBoardGenerator(catalog, rules, random = Random(123L))
        val candidate = generator.replacement(
            rarity = BingoRarity.COMMON,
            excludingIds = setOf(rareWithGroup.id),
            titles = setOf(rareWithGroup.text),
            groups = setOf(rareWithGroup.exclusivityGroup!!),
            otherThemes = otherThemes,
            size = 7, // erzwingt minThemes > otherThemes.size, damit fehlende Kategorie bevorzugt wird
        )

        assertNotNull(candidate)
        assertEquals(BingoRarity.COMMON, candidate!!.rarity)
        assertTrue(candidate.id != rareWithGroup.id)
        if (sameGroupOther != null) {
            assertTrue(candidate.id != sameGroupOther.id)
        }
        // Wenn es ein common-Ereignis in missingTheme gibt, muss dieses bevorzugt worden sein
        val hasCommonInMissing = catalog.any {
            it.rarity == BingoRarity.COMMON &&
                it.category == missingTheme &&
                it.exclusivityGroup != rareWithGroup.exclusivityGroup
        }
        if (hasCommonInMissing) {
            assertEquals(missingTheme, candidate.category)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidTrainScopeInCatalogDto() {
        val invalid = loadCatalogDto().copy(eligibleTrainScope = "ALL_TRAINS")
        BingoBoardGenerator.fromCatalogDto(invalid, loadRulesDto())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidTrainScopeInRulesDto() {
        val base = loadRulesDto()
        val invalid = base.copy(bingo = base.bingo.copy(eligibleTrainScope = "ALL_TRAINS"))
        BingoBoardGenerator(loadCatalog(), invalid)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnsupportedCatalogSchemaVersion() {
        val invalid = loadCatalogDto().copy(schemaVersion = 2)
        BingoBoardGenerator.decodeCatalog(invalid)
    }

    @Test
    fun iconMapperIsBijectiveAndSeparatesJoker() {
        assertEquals(8, BingoIconMapper.iconKeyToSfSymbol.size)
        assertEquals(8, BingoIconMapper.sfSymbolToIconKey.size)
        assertFalse(BingoIconMapper.isValidIncidentIconKey(BingoIconMapper.JOKER_ICON_KEY))
        assertFalse(BingoIconMapper.isValidIncidentSfSymbol(BingoIconMapper.JOKER_SF_SYMBOL))
        assertEquals("star.fill", BingoIconMapper.sfSymbolForIconKey(BingoIconMapper.JOKER_ICON_KEY))
        assertEquals(BingoIconMapper.JOKER_ICON_KEY, BingoIconMapper.iconKeyForSfSymbol("star.fill"))
        assertNull(BingoIconMapper.sfSymbolForIconKeyOrNull("nonexistent"))
        assertNull(BingoIconMapper.iconKeyForSfSymbolOrNull("questionmark"))
    }

    @Test
    fun rarityDisplayNamesAndXpMatchSpecification() {
        val rules = loadRulesDto()
        assertEquals("Alltag", BingoRarity.EVERYDAY.displayName)
        assertEquals("Häufig", BingoRarity.COMMON.displayName)
        assertEquals("Gelegentlich", BingoRarity.UNCOMMON.displayName)
        assertEquals("Selten", BingoRarity.RARE.displayName)
        assertEquals(15, BingoRarity.EVERYDAY.xpPoints(rules))
        assertEquals(25, BingoRarity.COMMON.xpPoints(rules))
        assertEquals(45, BingoRarity.UNCOMMON.xpPoints(rules))
        assertEquals(90, BingoRarity.RARE.xpPoints(rules))
    }

    @Test
    fun evaluatorChecksRowsColumnsDiagonalsJokerAndXp() {
        val rules = loadRulesDto()
        assertEquals(8, BingoGameEvaluator.bingoLines(3).size)
        assertEquals(10, BingoGameEvaluator.bingoLines(4).size)
        assertEquals(12, BingoGameEvaluator.bingoLines(5).size)

        // 5x5 Brett mit Joker an Index 12, komplette Spalte 3 (2, 7, 12, 17, 22)
        val cells = (0 until 25).map { idx ->
            if (idx == 12) {
                BingoCellRecord.joker(positionIndex = idx)
            } else {
                BingoCellRecord(
                    id = "cell-$idx",
                    catalogId = "cat-$idx",
                    text = "Ereignis $idx",
                    rule = "Regel",
                    iconKey = "train",
                    iconName = "tram",
                    rarity = when (idx) {
                        2 -> BingoRarity.EVERYDAY
                        7 -> BingoRarity.COMMON
                        17 -> BingoRarity.UNCOMMON
                        22 -> BingoRarity.RARE
                        else -> BingoRarity.EVERYDAY
                    },
                    category = "Bahnsteig und Einstieg",
                    isChecked = idx in setOf(2, 7, 17, 22),
                    isJoker = false,
                    positionIndex = idx,
                )
            }
        }
        val game = BingoGameRecord(
            id = "game-5x5",
            startedAtEpochMs = 1_700_000_000_000L,
            gridSize = 5,
            isBingoAchieved = true,
            cells = cells,
        )

        assertEquals("Spalte 3 komplett!", BingoGameEvaluator.winningLineLabel(game))
        assertEquals(setOf(2, 7, 12, 17, 22), BingoGameEvaluator.winningCellIndices(game))
        assertEquals(5, BingoGameEvaluator.bestLineCheckedCount(game))
        assertEquals(0, BingoGameEvaluator.remainingForBingo(game))
        assertEquals(4, BingoGameEvaluator.checkedIncidentsCount(game)) // Joker ausgeschlossen!
        // XP: 15 + 25 + 45 + 90 + 150 Bonus = 325 (Joker zählt 0 XP)
        assertEquals(325, BingoGameEvaluator.earnedXP(game, rules))

        // Diagonale (oben-rechts nach unten-links) auf 3x3
        val diagGame = BingoGameRecord(
            id = "game-3x3",
            startedAtEpochMs = 1_700_000_000_000L,
            gridSize = 3,
            isBingoAchieved = false,
            cells = (0 until 9).map { idx ->
                BingoCellRecord(
                    id = "d-$idx",
                    catalogId = "dc-$idx",
                    text = "D $idx",
                    rule = "R",
                    iconKey = "time",
                    iconName = "clock",
                    rarity = BingoRarity.COMMON,
                    category = "Fahrt und Anschlüsse",
                    isChecked = idx in setOf(2, 4, 6),
                    positionIndex = idx,
                )
            },
        )
        assertEquals("Diagonale komplett!", BingoGameEvaluator.winningLineLabel(diagGame))
        assertEquals(setOf(2, 4, 6), BingoGameEvaluator.winningCellIndices(diagGame))
        assertEquals(75, BingoGameEvaluator.earnedXP(diagGame, rules)) // noch kein Bonus, weil Flag false
        assertEquals(225, BingoGameEvaluator.earnedXP(diagGame.copy(isBingoAchieved = true), rules))

        // Fast-Bingo: 2 von 3 in einer Reihe
        val almostGame = diagGame.copy(
            cells = diagGame.cells.map { it.copy(isChecked = it.positionIndex in setOf(0, 1)) },
        )
        assertNull(BingoGameEvaluator.winningLineLabel(almostGame))
        assertEquals(emptySet<Int>(), BingoGameEvaluator.winningCellIndices(almostGame))
        assertEquals(2, BingoGameEvaluator.bestLineCheckedCount(almostGame))
        assertEquals(1, BingoGameEvaluator.remainingForBingo(almostGame))
    }
}
