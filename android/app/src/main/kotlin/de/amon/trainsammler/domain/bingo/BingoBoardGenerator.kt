package de.amon.trainsammler.domain.bingo

import de.amon.trainsammler.data.shared.BingoCatalogDto
import de.amon.trainsammler.data.shared.GamificationRulesDto
import kotlin.random.Random

/**
 * Portierung des iOS `BingoBoardGenerator` mit injizierbarem [Random] und
 * externer Konfiguration über [GamificationRulesDto] (keine fest codierten Quoten/Joker/Boni).
 */
class BingoBoardGenerator(
    val catalog: List<BingoIncident>,
    val rules: GamificationRulesDto,
    val recentIds: Set<String> = emptySet(),
    private val random: Random = Random.Default,
) {
    init {
        require(rules.bingo.eligibleTrainScope == EXPECTED_TRAIN_SCOPE) {
            "Ungültiger eligibleTrainScope '${rules.bingo.eligibleTrainScope}' " +
                "(erwartet: '$EXPECTED_TRAIN_SCOPE')."
        }
        require(catalog.isNotEmpty()) {
            "Bingo-Katalog darf nicht leer sein."
        }
    }

    fun quotas(size: Int, chaos: Boolean): List<Int> {
        val pair = rules.bingo.quotas[size.toString()]
            ?: throw IllegalArgumentException("Unbekannte Brettgröße: $size.")
        return if (chaos) pair.chaos else pair.realistic
    }

    fun jokerPosition(size: Int): Int =
        rules.bingo.jokerPositionByGridSize[size.toString()] ?: -1

    fun choose(candidates: List<BingoIncident>): BingoIncident? {
        if (candidates.isEmpty()) return null
        val fresh = candidates.filter { it.id !in recentIds }
        val pool = fresh.ifEmpty { candidates }
        return pool[random.nextInt(pool.size)]
    }

    fun replacement(
        rarity: BingoRarity,
        excludingIds: Set<String>,
        titles: Set<String>,
        groups: Set<String>,
        otherThemes: Set<String>,
        size: Int,
    ): BingoIncident? {
        val allowed = catalog.filter { item ->
            item.rarity == rarity &&
                item.id !in excludingIds &&
                item.text !in titles &&
                (item.exclusivityGroup == null || item.exclusivityGroup !in groups)
        }
        val minThemes = size + rules.bingo.minDistinctThemesOffset
        val diverse = if (otherThemes.size < minThemes) {
            allowed.filter { it.category !in otherThemes }
        } else {
            emptyList()
        }
        return choose(diverse.ifEmpty { allowed })
    }

    fun board(size: Int, chaos: Boolean): List<BingoIncident?> {
        val tierQuotas = quotas(size = size, chaos = chaos)
        require(tierQuotas.size == BingoRarity.entries.size) {
            "Erwartet ${BingoRarity.entries.size} Quoten-Einträge für Größe $size, gefunden ${tierQuotas.size}."
        }

        val selected = mutableListOf<BingoIncident>()
        val themes = mutableSetOf<String>()
        val groups = mutableSetOf<String>()
        val minThemes = size + rules.bingo.minDistinctThemesOffset

        // Kleinsten Pool zuerst ziehen (RARE -> UNCOMMON -> COMMON -> EVERYDAY),
        // damit Themenvielfalt und Exklusivgruppen garantiert eingehalten werden.
        val drawOrder = BingoRarity.entries.zip(tierQuotas).reversed()
        for ((rarity, count) in drawOrder) {
            val pool = catalog.filter { it.rarity == rarity }.toMutableList()
            repeat(count) {
                val allowed = pool.filter { it.exclusivityGroup == null || it.exclusivityGroup !in groups }
                val diverse = if (themes.size < minThemes) {
                    allowed.filter { it.category !in themes }
                } else {
                    emptyList()
                }
                val next = choose(diverse.ifEmpty { allowed })
                    ?: throw IllegalStateException("Nicht genügend Felder für Seltenheit $rarity.")
                selected.add(next)
                themes.add(next.category)
                next.exclusivityGroup?.let { groups.add(it) }
                pool.removeAll { it.id == next.id }
            }
        }

        // Zufällige leichte Gewinnlinie reservieren (ausschließlich everyday/common + ggf. Joker).
        val rows = (0 until size).map { row -> (0 until size).map { col -> row * size + col } }
        val columns = (0 until size).map { col -> (0 until size).map { row -> row * size + col } }
        val diagonals = listOf(
            (0 until size).map { it * (size + 1) },
            (1..size).map { it * (size - 1) },
        )
        val allLines = rows + columns + diagonals
        val line = allLines[random.nextInt(allLines.size)]
        val joker = jokerPosition(size)

        val slots = MutableList<BingoIncident?>(size * size) { null }
        val easy = selected
            .filter { it.rarity == BingoRarity.EVERYDAY || it.rarity == BingoRarity.COMMON }
            .shuffled(random)
        for ((index, item) in line.filter { it != joker }.zip(easy)) {
            slots[index] = item
        }

        val placedIds = slots.mapNotNull { it?.id }.toSet()
        val remaining = selected
            .filter { it.id !in placedIds }
            .shuffled(random)
            .iterator()
        for (i in slots.indices) {
            if (i != joker && slots[i] == null) {
                check(remaining.hasNext()) { "Nicht genügend übrige Felder beim Befüllen des Bretts." }
                slots[i] = remaining.next()
            }
        }
        return slots.toList()
    }

    companion object {
        const val EXPECTED_SCHEMA_VERSION: Int = 1
        const val EXPECTED_TRAIN_SCOPE: String = "ICE_IC_ONLY"

        fun decodeCatalog(dto: BingoCatalogDto): List<BingoIncident> {
            require(dto.schemaVersion == EXPECTED_SCHEMA_VERSION) {
                "Nicht unterstützte BingoCatalog schemaVersion ${dto.schemaVersion} " +
                    "(erwartet: $EXPECTED_SCHEMA_VERSION)."
            }
            require(dto.eligibleTrainScope == EXPECTED_TRAIN_SCOPE) {
                "Ungültiger eligibleTrainScope '${dto.eligibleTrainScope}' " +
                    "(erwartet: '$EXPECTED_TRAIN_SCOPE')."
            }
            require(dto.incidents.isNotEmpty()) {
                "BingoCatalog enthält keine Ereignisse."
            }
            return dto.incidents.map { BingoIncident.fromDto(it) }
        }

        fun fromCatalogDto(
            catalogDto: BingoCatalogDto,
            rules: GamificationRulesDto,
            recentIds: Set<String> = emptySet(),
            random: Random = Random.Default,
        ): BingoBoardGenerator = BingoBoardGenerator(
            catalog = decodeCatalog(catalogDto),
            rules = rules,
            recentIds = recentIds,
            random = random,
        )
    }
}
