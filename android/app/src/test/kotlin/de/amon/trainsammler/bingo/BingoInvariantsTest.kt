package de.amon.trainsammler.bingo

import de.amon.trainsammler.data.shared.BingoCatalogDto
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.domain.bingo.BingoBoardGenerator
import de.amon.trainsammler.domain.bingo.BingoIconMapper
import de.amon.trainsammler.domain.bingo.BingoIncident
import de.amon.trainsammler.domain.bingo.BingoRarity
import de.amon.trainsammler.sharedRepoDir
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Android-Äquivalent zu `scripts/ios/bingo-check/main.swift`:
 * Lädt `shared/fixtures/bingo/bingo_invariants.json` sowie Katalog & Regeln direkt
 * aus `shared/` und prüft alle Katalog-Invarianten sowie 6 × 1.000 generierte Bretter
 * inklusive Einzelfeld-Tausch.
 */
class BingoInvariantsTest {

    private val strictJson = Json {
        ignoreUnknownKeys = false
        isLenient = false
        explicitNulls = false
    }

    @Serializable
    private data class CatalogCountsFixture(
        val total: Int,
        val byRarityArray: List<Int>,
        val byRarity: Map<String, Int>,
        val categoryCount: Int,
        val minItemsPerCategory: Int,
        val categories: List<String>,
        val exclusivityGroupCount: Int,
        val exclusivityGroups: List<String>,
        val rareHttpsSourceCount: Int,
        val allowedSourceKinds: List<String>,
    )

    @Serializable
    private data class BoardConfigFixture(
        val gridSize: Int,
        val chaos: Boolean,
        val totalCells: Int,
        val jokerIndex: Int? = null,
        val quotas: List<Int>,
        val minDistinctCategories: Int,
    )

    @Serializable
    private data class BingoInvariantsFixture(
        val fixtureId: String,
        val description: String,
        val eligibleTrainScope: String,
        val iterationsPerConfig: Int,
        val recentBoardsHistoryCount: Int,
        val bingoBonusXP: Int,
        val rarityOrder: List<String>,
        val rarityXP: Map<String, Int>,
        val catalogCounts: CatalogCountsFixture,
        val iconBijectiveMap: Map<String, String>,
        val validIncidentSfSymbols: List<String>,
        val jokerSfSymbol: String,
        val boardConfigs: List<BoardConfigFixture>,
        val invariants: List<String>,
    )

    private fun loadFixture(): BingoInvariantsFixture {
        val raw = sharedRepoDir()
            .resolve("fixtures/bingo/bingo_invariants.json")
            .readText(Charsets.UTF_8)
        return strictJson.decodeFromString(raw)
    }

    private fun loadCatalogDto(): BingoCatalogDto {
        val raw = sharedRepoDir()
            .resolve("bingo/incidents.json")
            .readText(Charsets.UTF_8)
        return strictJson.decodeFromString(raw)
    }

    private fun loadRulesDto(): GamificationRulesDto {
        val raw = sharedRepoDir()
            .resolve("rules/gamification.json")
            .readText(Charsets.UTF_8)
        return strictJson.decodeFromString(raw)
    }

    @Test
    fun catalogAndRulesMatchBingoInvariantsFixture() {
        val fixture = loadFixture()
        val catalogDto = loadCatalogDto()
        val rules = loadRulesDto()
        val catalog = BingoBoardGenerator.decodeCatalog(catalogDto)

        // Scope & rule metadata
        assertEquals(fixture.eligibleTrainScope, catalogDto.eligibleTrainScope)
        assertEquals(fixture.eligibleTrainScope, rules.bingo.eligibleTrainScope)
        assertEquals(fixture.recentBoardsHistoryCount, rules.bingo.recentBoardsHistoryCount)
        assertEquals(fixture.bingoBonusXP, rules.bingo.bingoBonusXP)
        assertEquals(fixture.rarityOrder, BingoRarity.entries.map { it.jsonValue })
        for (rarity in BingoRarity.entries) {
            assertEquals(fixture.rarityXP[rarity.jsonValue], rarity.xpPoints(rules))
        }

        // Exact bijective 8-icon map + joker symbol
        assertEquals(fixture.iconBijectiveMap, BingoIconMapper.iconKeyToSfSymbol)
        assertEquals(fixture.iconBijectiveMap.size, BingoIconMapper.sfSymbolToIconKey.size)
        assertEquals(fixture.validIncidentSfSymbols.toSet(), BingoIconMapper.sfSymbolToIconKey.keys)
        assertEquals(fixture.jokerSfSymbol, BingoIconMapper.JOKER_SF_SYMBOL)
        for ((key, symbol) in fixture.iconBijectiveMap) {
            assertEquals(symbol, BingoIconMapper.sfSymbolForIconKey(key))
            assertEquals(key, BingoIconMapper.iconKeyForSfSymbol(symbol))
        }

        // Catalog counts, categories, uniqueness
        val counts = fixture.catalogCounts
        assertEquals(counts.total, catalog.size)
        assertEquals(counts.total, catalog.map { it.id }.toSet().size)
        assertEquals(counts.total, catalog.map { it.text }.toSet().size)

        val byRarityCounts = BingoRarity.entries.map { tier -> catalog.count { it.rarity == tier } }
        assertEquals(counts.byRarityArray, byRarityCounts)
        for (rarity in BingoRarity.entries) {
            assertEquals(counts.byRarity[rarity.jsonValue], catalog.count { it.rarity == rarity })
        }

        val groupedByCategory = catalog.groupBy { it.category }
        assertEquals(counts.categoryCount, groupedByCategory.size)
        assertEquals(counts.categories.toSet(), groupedByCategory.keys)
        assertTrue(groupedByCategory.values.all { it.size >= counts.minItemsPerCategory })

        // Exclusivity groups
        val exclusivityGroups = catalog.mapNotNull { it.exclusivityGroup }.toSet()
        assertEquals(counts.exclusivityGroupCount, exclusivityGroups.size)
        assertEquals(counts.exclusivityGroups.toSet(), exclusivityGroups)

        // Incident fields & rare HTTPS sources
        var rareSourceCount = 0
        val allowedKinds = counts.allowedSourceKinds.toSet()
        for (entry in catalog) {
            assertTrue("Leere rule bei ${entry.id}", entry.rule.isNotBlank())
            assertTrue("Leerer iconKey bei ${entry.id}", entry.iconKey.isNotBlank())
            assertTrue("Leeres legacySfSymbol bei ${entry.id}", entry.legacySfSymbol.isNotBlank())
            assertTrue("Leerer iconName bei ${entry.id}", entry.iconName.isNotBlank())
            assertEquals(fixture.iconBijectiveMap[entry.iconKey], entry.legacySfSymbol)
            assertEquals(entry.legacySfSymbol, entry.iconName)
            if (entry.rarity == BingoRarity.RARE) {
                val src = entry.source
                assertNotNull("Fehlende Quelle bei seltenem Ereignis ${entry.id}", src)
                assertTrue(
                    "Quelle muss HTTPS sein bei ${entry.id}: ${src!!.url}",
                    src.url.startsWith("https://"),
                )
                assertTrue(
                    "Ungültiger Quellentyp '${src.kind}' bei ${entry.id}",
                    src.kind in allowedKinds,
                )
                rareSourceCount++
            }
        }
        assertEquals(counts.rareHttpsSourceCount, rareSourceCount)
    }

    @Test
    fun generatedBoardsAndReplacementsSatisfyAllInvariantsAcrossSixConfigs() {
        val fixture = loadFixture()
        val catalog = BingoBoardGenerator.decodeCatalog(loadCatalogDto())
        val rules = loadRulesDto()
        val random = Random(20260401L)

        assertEquals(6, fixture.boardConfigs.size)

        for (config in fixture.boardConfigs) {
            val checkGenerator = BingoBoardGenerator(catalog = catalog, rules = rules, random = random)
            assertEquals(
                "Quoten-Mismatch für Größe=${config.gridSize}, Chaos=${config.chaos}",
                config.quotas,
                checkGenerator.quotas(size = config.gridSize, chaos = config.chaos),
            )
            if (config.jokerIndex == null) {
                assertNull(rules.bingo.jokerPositionByGridSize[config.gridSize.toString()])
            } else {
                assertEquals(config.jokerIndex, checkGenerator.jokerPosition(config.gridSize))
            }

            val history = ArrayDeque<List<String>>()
            repeat(fixture.iterationsPerConfig) { iteration ->
                val recentIds = history.flatten().toSet()
                val generator = BingoBoardGenerator(
                    catalog = catalog,
                    rules = rules,
                    recentIds = recentIds,
                    random = random,
                )

                val board = generator.board(size = config.gridSize, chaos = config.chaos).toMutableList()
                assertBoardInvariants(
                    board = board,
                    config = config,
                    context = "size=${config.gridSize} chaos=${config.chaos} iter=$iteration",
                )

                // Verify choose() honors recentIds whenever fresh candidates exist
                for (tier in BingoRarity.entries) {
                    val tierItems = catalog.filter { it.rarity == tier }
                    val fresh = tierItems.filter { it.id !in recentIds }
                    if (fresh.isNotEmpty()) {
                        val chosen = generator.choose(fresh + tierItems)
                        assertNotNull(chosen)
                        assertTrue(
                            "choose() ignorierte recentIds bei size=${config.gridSize} tier=$tier",
                            chosen!!.id !in recentIds,
                        )
                    }
                }

                val entries = board.filterNotNull()
                val ids = entries.map { it.id }.toSet()
                history.addLast(ids.toList())
                while (history.size > fixture.recentBoardsHistoryCount) {
                    history.removeFirst()
                }

                // Single-cell replacement must preserve all invariants
                val nonJokerIndices = board.indices.filter { board[it] != null }
                val replaceIndex = nonJokerIndices[random.nextInt(nonJokerIndices.size)]
                val currentItem = board[replaceIndex]!!
                val others = board.filterIndexed { idx, item -> idx != replaceIndex && item != null }.filterNotNull()
                val replacement = generator.replacement(
                    rarity = currentItem.rarity,
                    excludingIds = ids,
                    titles = entries.map { it.text }.toSet(),
                    groups = others.mapNotNull { it.exclusivityGroup }.toSet(),
                    otherThemes = others.map { it.category }.toSet(),
                    size = config.gridSize,
                )
                assertNotNull(
                    "Kein Ersatzfeld für size=${config.gridSize} chaos=${config.chaos} rarity=${currentItem.rarity}",
                    replacement,
                )
                assertTrue("Ersatzfeld war bereits auf dem Brett", replacement!!.id !in ids)
                board[replaceIndex] = replacement
                assertBoardInvariants(
                    board = board,
                    config = config,
                    context = "replacement size=${config.gridSize} chaos=${config.chaos} iter=$iteration",
                )
            }
        }
    }

    private fun assertBoardInvariants(
        board: List<BingoIncident?>,
        config: BoardConfigFixture,
        context: String,
    ) {
        val size = config.gridSize
        assertEquals("Zellanzahl falsch ($context)", config.totalCells, board.size)

        val expectedJokerIndices = if (config.jokerIndex == null) emptyList() else listOf(config.jokerIndex)
        val actualJokerIndices = board.indices.filter { board[it] == null }
        assertEquals("Joker-Position falsch ($context)", expectedJokerIndices, actualJokerIndices)

        val entries = board.filterNotNull()
        assertEquals("Doppelte catalogIDs ($context)", entries.size, entries.map { it.id }.toSet().size)
        assertEquals("Doppelte Texte ($context)", entries.size, entries.map { it.text }.toSet().size)

        val distinctCategories = entries.map { it.category }.toSet()
        assertTrue(
            "Zu wenig Kategorien (${distinctCategories.size} < ${config.minDistinctCategories}) ($context)",
            distinctCategories.size >= config.minDistinctCategories,
        )

        val groups = entries.mapNotNull { it.exclusivityGroup }
        assertEquals("Doppelte Exklusivgruppe ($context)", groups.size, groups.toSet().size)

        val actualQuotas = BingoRarity.entries.map { tier -> entries.count { it.rarity == tier } }
        assertEquals("Seltenheitsquoten falsch ($context)", config.quotas, actualQuotas)

        val rows = (0 until size).map { r -> (0 until size).map { c -> r * size + c } }
        val columns = (0 until size).map { c -> (0 until size).map { r -> r * size + c } }
        val diagonals = listOf(
            (0 until size).map { it * size + it },
            (0 until size).map { (it + 1) * (size - 1) },
        )
        val hasEasyLine = (rows + columns + diagonals).any { line ->
            line.all { idx ->
                val rarity = board[idx]?.rarity
                rarity != BingoRarity.UNCOMMON && rarity != BingoRarity.RARE
            }
        }
        assertTrue("Keine leichte Gewinnlinie garantiert ($context)", hasEasyLine)
    }
}
