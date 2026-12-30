package de.amon.trainsammler.domain.model

enum class RarityTier(
    val jsonValue: String,
    val displayName: String,
) {
    COMMON("common", "Häufig"),
    UNCOMMON("uncommon", "Besonders"),
    RARE("rare", "Selten"),
    LEGENDARY("legendary", "Legendär");

    companion object {
        fun fromJsonValue(value: String): RarityTier =
            entries.firstOrNull { it.jsonValue.equals(value, ignoreCase = true) }
                ?: throw IllegalArgumentException("Unbekannte Seltenheit: '$value'")
    }
}

enum class TrainCategory(
    val jsonValue: String,
    val shortLabel: String,
    val displayName: String,
) {
    HIGH_SPEED("high_speed", "Fernverkehr", "Fernverkehr"),
    REGIONAL("regional", "Regio", "Regionalverkehr"),
    S_BAHN("s_bahn", "S-Bahn", "S-Bahn"),
    SPECIAL("special", "Sonderzüge", "Sonder- & Testzüge");

    val chipLabel: String
        get() = if (this == SPECIAL) "Spezial" else shortLabel

    val isLocalTransit: Boolean
        get() = this == REGIONAL || this == S_BAHN

    companion object {
        fun fromJsonValue(value: String): TrainCategory =
            entries.firstOrNull { it.jsonValue == value }
                ?: throw IllegalArgumentException("Unbekannte Kategorie: '$value'")
    }
}

enum class PropulsionType(
    val jsonValue: String,
    val shortLabel: String,
    val fullLabel: String,
) {
    ELECTRIC("electric", "Elektrisch", "Elektrisch (Oberleitung)"),
    THIRD_RAIL("third_rail", "Stromschiene", "Elektrisch (Stromschiene)"),
    DIESEL("diesel", "Diesel", "Diesel"),
    BATTERY("battery", "Batterie", "Batterie-Hybrid"),
    HYDROGEN("hydrogen", "Wasserstoff", "Wasserstoff"),
    DUAL_MODE("dual_mode", "Zweikraft", "Zweikraft");

    val isAlternativeCleanPropulsion: Boolean
        get() = this == BATTERY || this == HYDROGEN

    companion object {
        fun fromJsonValue(value: String): PropulsionType =
            entries.firstOrNull { it.jsonValue == value }
                ?: throw IllegalArgumentException("Unbekannte Antriebsart: '$value'")
    }
}
