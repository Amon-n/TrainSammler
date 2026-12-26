package de.amon.trainsammler.domain.spotting

import java.util.Locale

/**
 * Exakte Kotlin-Portierung von `SpottedTrain.normalizedTz(_:)` aus iOS 2.1.
 * Normalisiert eingegebene Triebzugnummern (z. B. "tz 8012" -> "8012", "TZ. 9002" -> "9002"),
 * damit Sammlerboni plattformübergreifend identisch berechnet werden.
 */
object TzNormalizer {
    fun normalize(raw: String?): String? {
        if (raw == null) return null
        var cleaned = raw.trim()
        if (cleaned.isEmpty()) return null

        val lower = cleaned.lowercase(Locale.ROOT)
        cleaned = when {
            lower.startsWith("tz.") -> cleaned.drop(3).trim()
            lower.startsWith("tz") -> cleaned.drop(2).trim()
            else -> cleaned
        }

        return cleaned.ifEmpty { null }?.uppercase(Locale.ROOT)
    }

    /**
     * Bereinigt optionale Freitexteingaben (trim; leer -> null).
     * Entspricht `SpottingService.normalizedOptional(_:)` auf iOS.
     */
    fun normalizeOptionalText(raw: String?): String? {
        if (raw == null) return null
        val trimmed = raw.trim()
        return trimmed.ifEmpty { null }
    }
}
