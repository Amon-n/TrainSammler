package de.amon.trainsammler.domain.search

import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.TrainCategory
import java.math.BigInteger
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

enum class TrainSortOption {
    SERIES,
    RARITY,
    NAME,
    UNSPOTTED_FIRST,
}

/**
 * Exakte Kotlin-Portierung von `TrainModel.matches(searchQuery:)` und Katalog-Filterung/-Sortierung.
 * Eine aktive Suche verändert niemals `CollectionProgress`.
 */
object TrainCatalogSearch {
    private val COMBINING_MARKS_REGEX = Regex("\\p{M}+")
    private val NATURAL_CHUNK_REGEX = Regex("\\d+|\\D+")

    /**
     * Case- und diakritik-insensitives Folding analog iOS
     * `folding(options: [.caseInsensitive, .diacriticInsensitive], locale: Locale(identifier: "de_DE"))`.
     */
    fun fold(text: String): String {
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return COMBINING_MARKS_REGEX
            .replace(decomposed, "")
            .lowercase(Locale.GERMAN)
            .replace("ß", "ss")
    }

    /**
     * Tokenisierte AND-Suche über alle 11 iOS-Felder:
     * seriesCode, commercialName, category.displayName, category.shortLabel, designation,
     * regions, operators, searchKeywords, propulsion.fullLabel, propulsion.shortLabel, manufacturer.
     */
    fun matches(train: CatalogTrain, searchQuery: String): Boolean {
        val tokens = searchQuery
            .split(Regex("\\s+"))
            .map { fold(it) }
            .filter { it.isNotEmpty() }

        if (tokens.isEmpty()) return true

        val parts = buildList {
            add(train.seriesCode)
            add(train.commercialName)
            add(train.category.displayName)
            add(train.category.shortLabel)
            train.designation?.let { add(it) }
            addAll(train.regions)
            addAll(train.operators)
            addAll(train.searchKeywords)
            add(train.propulsion.fullLabel)
            add(train.propulsion.shortLabel)
            add(train.manufacturer)
        }

        val haystack = fold(parts.joinToString(separator = " "))
        return tokens.all { token -> haystack.contains(token) }
    }

    fun compareSeriesCodeNatural(a: String, b: String): Int {
        val chunksA = NATURAL_CHUNK_REGEX.findAll(a).map { it.value }.toList()
        val chunksB = NATURAL_CHUNK_REGEX.findAll(b).map { it.value }.toList()
        val count = minOf(chunksA.size, chunksB.size)

        for (i in 0 until count) {
            val ca = chunksA[i]
            val cb = chunksB[i]
            val aIsNum = ca[0].isDigit()
            val bIsNum = cb[0].isDigit()
            val cmp = if (aIsNum && bIsNum) {
                val numCmp = BigInteger(ca).compareTo(BigInteger(cb))
                if (numCmp != 0) numCmp else ca.length.compareTo(cb.length)
            } else {
                ca.lowercase(Locale.GERMAN).compareTo(cb.lowercase(Locale.GERMAN))
            }
            if (cmp != 0) return cmp
        }
        return chunksA.size.compareTo(chunksB.size)
    }

    fun filterAndSort(
        activeTrains: List<CatalogTrain>,
        spottedCatalogIds: Set<String> = emptySet(),
        category: TrainCategory? = null,
        onlyUnspotted: Boolean = false,
        searchQuery: String = "",
        sortOption: TrainSortOption = TrainSortOption.SERIES,
        legacy423430CatalogId: String = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID,
    ): List<CatalogTrain> {
        val trimmedQuery = searchQuery.trim()
        val filtered = activeTrains.filter { train ->
            if (train.catalogId == legacy423430CatalogId) return@filter false
            if (category != null && train.category != category) return@filter false
            if (onlyUnspotted && train.catalogId in spottedCatalogIds) return@filter false
            if (trimmedQuery.isNotEmpty() && !matches(train, trimmedQuery)) return@filter false
            true
        }

        val germanCollator = Collator.getInstance(Locale.GERMAN).apply {
            strength = Collator.SECONDARY
        }

        val seriesTiebreak = Comparator<CatalogTrain> { a, b ->
            val cmp = compareSeriesCodeNatural(a.seriesCode, b.seriesCode)
            if (cmp != 0) cmp else a.catalogId.compareTo(b.catalogId)
        }

        val comparator = when (sortOption) {
            TrainSortOption.SERIES -> seriesTiebreak
            TrainSortOption.RARITY -> Comparator { a, b ->
                val rarityCmp = b.rarity.ordinal.compareTo(a.rarity.ordinal)
                if (rarityCmp != 0) rarityCmp else seriesTiebreak.compare(a, b)
            }
            TrainSortOption.NAME -> Comparator { a, b ->
                val nameCmp = germanCollator.compare(a.displayTitle, b.displayTitle)
                if (nameCmp != 0) nameCmp else seriesTiebreak.compare(a, b)
            }
            TrainSortOption.UNSPOTTED_FIRST -> Comparator { a, b ->
                val aSpotted = a.catalogId in spottedCatalogIds
                val bSpotted = b.catalogId in spottedCatalogIds
                if (aSpotted != bSpotted) {
                    if (!aSpotted) -1 else 1
                } else {
                    seriesTiebreak.compare(a, b)
                }
            }
        }

        return filtered.sortedWith(comparator)
    }
}
