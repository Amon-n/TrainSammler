package de.amon.trainsammler.domain.spotting

import java.util.Locale
import java.util.UUID

/**
 * Validiert und normalisiert UUIDs auf kanonische Kleinbuchstaben für deterministische
 * plattformübergreifende Vergleiche (iOS Foundation gibt Großbuchstaben aus, JVM/Android Kleinbuchstaben).
 */
object UuidNormalizer {
    fun normalize(raw: String): String =
        UUID.fromString(raw.trim()).toString().lowercase(Locale.ROOT)

    fun normalizeOrNull(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return runCatching { normalize(raw) }.getOrNull()
    }

    /**
     * Case-insensitiver Vergleich zweier UUID-Strings nach Normalisierung.
     * Verhindert ASCII-Inversionen bei gemischter Groß-/Kleinschreibung (z. B. "...000F" vs. "...000a").
     */
    fun compareCaseInsensitive(a: String, b: String): Int =
        normalize(a).compareTo(normalize(b))
}
