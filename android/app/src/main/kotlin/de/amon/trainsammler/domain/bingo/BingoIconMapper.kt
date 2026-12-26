package de.amon.trainsammler.domain.bingo

/**
 * Exaktes bijektives Mapping für die 8 DB-Bingo-Incident-Icons gemäß
 * `shared/schemas/bingo.schema.json` (`x-sf-symbol-map`) und
 * `shared/fixtures/bingo/bingo_invariants.json` sowie separate Joker-Konstanten.
 */
object BingoIconMapper {
    const val JOKER_ICON_KEY: String = "joker"
    const val JOKER_SF_SYMBOL: String = "star.fill"

    val iconKeyToSfSymbol: Map<String, String> = linkedMapOf(
        "observation" to "binoculars",
        "time" to "clock",
        "bistro" to "cup.and.saucer",
        "tech" to "gearshape",
        "passengers" to "person.2",
        "announcement" to "speaker.wave.2",
        "luggage" to "suitcase",
        "train" to "tram",
    )

    val sfSymbolToIconKey: Map<String, String> =
        iconKeyToSfSymbol.entries.associate { (iconKey, sfSymbol) -> sfSymbol to iconKey }

    fun isValidIncidentIconKey(iconKey: String): Boolean = iconKey in iconKeyToSfSymbol

    fun isValidIncidentSfSymbol(symbol: String): Boolean = symbol in sfSymbolToIconKey

    fun sfSymbolForIconKeyOrNull(iconKey: String): String? =
        if (iconKey == JOKER_ICON_KEY) JOKER_SF_SYMBOL else iconKeyToSfSymbol[iconKey]

    fun iconKeyForSfSymbolOrNull(symbol: String): String? =
        if (symbol == JOKER_SF_SYMBOL) JOKER_ICON_KEY else sfSymbolToIconKey[symbol]

    fun sfSymbolForIconKey(iconKey: String): String =
        sfSymbolForIconKeyOrNull(iconKey)
            ?: throw IllegalArgumentException("Unbekannter Bingo iconKey: '$iconKey'.")

    fun iconKeyForSfSymbol(symbol: String): String =
        iconKeyForSfSymbolOrNull(symbol)
            ?: throw IllegalArgumentException("Unbekanntes Bingo SF-Symbol: '$symbol'.")
}
