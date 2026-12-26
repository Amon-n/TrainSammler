package de.amon.trainsammler.domain.bingo

import de.amon.trainsammler.data.shared.BingoIncidentDto
import de.amon.trainsammler.data.shared.GamificationRulesDto
import java.util.Locale
import java.util.UUID

enum class BingoRarity(
    val jsonValue: String,
    val displayName: String,
) {
    EVERYDAY(jsonValue = "everyday", displayName = "Alltag"),
    COMMON(jsonValue = "common", displayName = "Häufig"),
    UNCOMMON(jsonValue = "uncommon", displayName = "Gelegentlich"),
    RARE(jsonValue = "rare", displayName = "Selten"),
    ;

    val shortLabel: String
        get() = displayName

    fun xpPoints(rules: GamificationRulesDto): Int {
        val xp = rules.bingo.rarityXP
        return when (this) {
            EVERYDAY -> xp.everyday
            COMMON -> xp.common
            UNCOMMON -> xp.uncommon
            RARE -> xp.rare
        }
    }

    companion object {
        fun fromJsonValueOrNull(value: String): BingoRarity? =
            entries.firstOrNull { it.jsonValue == value }

        fun fromJsonValue(value: String): BingoRarity =
            fromJsonValueOrNull(value)
                ?: throw IllegalArgumentException("Unbekannte Bingo-Seltenheit: '$value'.")
    }
}

enum class BingoDifficultyMode(
    val storageKey: String,
    val displayTitle: String,
    val shortTitle: String,
    val description: String,
) {
    REALISTIC(
        storageKey = "realistic",
        displayTitle = "Alltag (Realistisch)",
        shortTitle = "Alltagsnah",
        description = "Beobachtungen am Bahnsteig und an Bord, mit einzelnen seltenen Treffern.",
    ),
    CLASSIC(
        storageKey = "classic",
        displayTitle = "Bahn-Chaos (Mehr Kurioses)",
        shortTitle = "Chaos-Mix",
        description = "Noch mehr kuriose DB-Momente, Pannen und seltene Jackpots für ereignisreiche Fernverkehrsreisen.",
    ),
    ;

    val isChaos: Boolean
        get() = this == CLASSIC

    companion object {
        fun fromStorageKeyOrNull(value: String?): BingoDifficultyMode? {
            if (value == null) return null
            return entries.firstOrNull { it.storageKey == value || it.displayTitle == value }
        }

        fun fromStorageKey(value: String?): BingoDifficultyMode =
            fromStorageKeyOrNull(value) ?: REALISTIC
    }
}

data class BingoIncidentSource(
    val kind: String,
    val url: String,
)

data class BingoIncident(
    val id: String,
    val text: String,
    val rule: String,
    val category: String,
    val rarity: BingoRarity,
    val iconKey: String,
    val legacySfSymbol: String,
    val exclusivityGroup: String? = null,
    val source: BingoIncidentSource? = null,
) {
    val iconName: String
        get() = BingoIconMapper.sfSymbolForIconKey(iconKey)

    companion object {
        fun fromDto(dto: BingoIncidentDto): BingoIncident {
            val expectedSymbol = BingoIconMapper.sfSymbolForIconKeyOrNull(dto.iconKey)
                ?: throw IllegalArgumentException(
                    "Unbekannter Bingo iconKey '${dto.iconKey}' bei Vorfall '${dto.id}'.",
                )
            require(dto.legacySfSymbol == expectedSymbol) {
                "Abweichendes legacySfSymbol bei Vorfall '${dto.id}' (${dto.iconKey}): " +
                    "gefunden '${dto.legacySfSymbol}', erwartet '$expectedSymbol'."
            }
            return BingoIncident(
                id = dto.id,
                text = dto.text,
                rule = dto.rule,
                category = dto.category,
                rarity = BingoRarity.fromJsonValue(dto.rarity),
                iconKey = dto.iconKey,
                legacySfSymbol = dto.legacySfSymbol,
                exclusivityGroup = dto.exclusivityGroup,
                source = dto.source?.let { BingoIncidentSource(kind = it.kind, url = it.url) },
            )
        }
    }
}

data class BingoCellRecord(
    val id: String = newCanonicalUuid(),
    val catalogId: String? = null,
    val text: String,
    val rule: String? = null,
    val iconKey: String,
    val iconName: String,
    val rarity: BingoRarity,
    val category: String,
    val isChecked: Boolean = false,
    val isJoker: Boolean = false,
    val positionIndex: Int,
    val didCelebrateRare: Boolean = false,
    val likelihoodPercent: Int = 50,
) {
    companion object {
        fun joker(
            positionIndex: Int,
            id: String = newCanonicalUuid(),
        ): BingoCellRecord = BingoCellRecord(
            id = id.lowercase(Locale.ROOT),
            catalogId = null,
            text = "FREIFELD",
            rule = null,
            iconKey = BingoIconMapper.JOKER_ICON_KEY,
            iconName = BingoIconMapper.JOKER_SF_SYMBOL,
            rarity = BingoRarity.EVERYDAY,
            category = "Joker",
            isChecked = true,
            isJoker = true,
            positionIndex = positionIndex,
            didCelebrateRare = false,
            likelihoodPercent = 100,
        )

        fun fromIncident(
            incident: BingoIncident,
            positionIndex: Int,
            id: String = newCanonicalUuid(),
        ): BingoCellRecord = BingoCellRecord(
            id = id.lowercase(Locale.ROOT),
            catalogId = incident.id,
            text = incident.text,
            rule = incident.rule,
            iconKey = incident.iconKey,
            iconName = incident.iconName,
            rarity = incident.rarity,
            category = incident.category,
            isChecked = false,
            isJoker = false,
            positionIndex = positionIndex,
            didCelebrateRare = false,
            likelihoodPercent = 50,
        )
    }
}

data class BingoGameRecord(
    val id: String = newCanonicalUuid(),
    val startedAtEpochMs: Long,
    val completedAtEpochMs: Long? = null,
    val gridSize: Int,
    val travelTitle: String? = null,
    val isBingoAchieved: Boolean = false,
    val isArchived: Boolean = false,
    val cells: List<BingoCellRecord>,
) {
    val sortedCells: List<BingoCellRecord>
        get() = cells.sortedBy { it.positionIndex }
}

data class BingoEngineState(
    val activeGame: BingoGameRecord? = null,
    val archivedGames: List<BingoGameRecord> = emptyList(),
    val selectedGridSize: Int = 3,
    val difficultyMode: BingoDifficultyMode = BingoDifficultyMode.REALISTIC,
    val tripName: String = "",
    val winningLineLabel: String? = null,
    val winningCellIndices: Set<Int> = emptySet(),
    val lastError: String? = null,
)

sealed interface BingoActionOutcome {
    data class Loaded(
        val game: BingoGameRecord,
        val createdNew: Boolean,
        val discardedDraftCount: Int,
    ) : BingoActionOutcome

    data class NewGameStarted(
        val game: BingoGameRecord,
    ) : BingoActionOutcome

    data class CellToggled(
        val game: BingoGameRecord,
        val cellId: String,
        val isChecked: Boolean,
        val triggeredRareCelebration: Boolean,
        val rareTitle: String? = null,
        val rareXp: Int = 0,
        val bingoJustAchieved: Boolean,
        val bingoJustLost: Boolean,
        val winningLineLabel: String? = null,
    ) : BingoActionOutcome

    data class CellReplaced(
        val game: BingoGameRecord,
        val cellId: String,
        val newIncident: BingoIncident,
        val bingoJustLost: Boolean,
        val winningLineLabel: String? = null,
    ) : BingoActionOutcome

    data class TripFinished(
        val archivedGame: BingoGameRecord,
        val newActiveGame: BingoGameRecord,
        val earnedXp: Int,
        val finalTitle: String,
    ) : BingoActionOutcome

    data class RoundDiscarded(
        val newActiveGame: BingoGameRecord,
    ) : BingoActionOutcome

    data class TripTitleUpdated(
        val game: BingoGameRecord,
    ) : BingoActionOutcome

    data class Ignored(
        val reason: String,
    ) : BingoActionOutcome

    data class Error(
        val message: String,
        val cause: Throwable? = null,
    ) : BingoActionOutcome
}

internal fun newCanonicalUuid(): String = UUID.randomUUID().toString().lowercase(Locale.ROOT)
