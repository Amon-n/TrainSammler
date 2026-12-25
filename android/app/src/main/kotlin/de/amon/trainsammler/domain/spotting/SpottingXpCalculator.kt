package de.amon.trainsammler.domain.spotting

import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.data.shared.RarityPointsDto
import de.amon.trainsammler.domain.model.RarityTier
import java.util.Locale

/**
 * Einzige maßgebliche XP-Berechnungsquelle für Sichtungen.
 * Sämtliche Multiplikatoren, Boni und Basiswerte stammen ausschließlich aus [GamificationRulesDto].
 */
object SpottingXpCalculator {
    fun basePointsFor(rarity: RarityTier, rarityPoints: RarityPointsDto): Int = when (rarity) {
        RarityTier.COMMON -> rarityPoints.common
        RarityTier.UNCOMMON -> rarityPoints.uncommon
        RarityTier.RARE -> rarityPoints.rare
        RarityTier.LEGENDARY -> rarityPoints.legendary
    }

    /**
     * Deterministische Sortierreihenfolge gemäß G03:
     * `spottedAtEpochMs` aufsteigend, danach UUID case-insensitive aufsteigend.
     */
    val DETERMINISTIC_SPOTTING_COMPARATOR: Comparator<SpottingRecord> = Comparator { a, b ->
        val timeCmp = a.spottedAtEpochMs.compareTo(b.spottedAtEpochMs)
        if (timeCmp != 0) timeCmp else compareUuidKey(a.id, b.id)
    }

    /**
     * Berechnet die Belohnung für eine neue oder nachträglich zugeordnete Sichtung.
     * Entspricht `SpottingService.calculateReward(for:tzNumber:excluding:)` auf iOS.
     */
    fun calculateRewardForCandidate(
        rarity: RarityTier,
        tzNumber: String?,
        existingSpottingsForTrain: List<SpottingRecord>,
        rules: GamificationRulesDto,
        excludingSpottingId: String? = null,
    ): IdentificationResult {
        val excludedKey = excludingSpottingId?.let(::canonicalComparisonKey)
        val existing = existingSpottingsForTrain.filter { spot ->
            excludedKey == null || canonicalComparisonKey(spot.id) != excludedKey
        }
        val isFirstCatch = existing.isEmpty()

        val normalizedInputTz = TzNormalizer.normalize(tzNumber)
        val existingTzNumbers = existing.mapNotNull { TzNormalizer.normalize(it.tzNumber) }.toSet()
        val isNewTzUnit = normalizedInputTz != null && normalizedInputTz !in existingTzNumbers

        val spottingRules = rules.spotting
        val basePoints = basePointsFor(rarity, spottingRules.rarityPoints)
        val catchPoints = if (isFirstCatch) basePoints * spottingRules.firstCatchMultiplier else basePoints
        val tzBonus = if (isNewTzUnit) spottingRules.uniqueTzBonusPoints else 0

        return IdentificationResult(
            isFirstCatch = isFirstCatch,
            isNewTzUnit = isNewTzUnit,
            earnedPoints = catchPoints + tzBonus,
        )
    }

    /**
     * Berechnet für jede Sichtung ihre exakten XP in deterministischer Reihenfolge.
     * Die Map-Keys sind die normalisierten Kleinbuchstaben-UUIDs (oder lowercase Fallback).
     */
    fun calculateSpottingPointsMap(
        spottings: List<SpottingRecord>,
        rarityByCatalogId: Map<String, RarityTier>,
        rules: GamificationRulesDto,
    ): Map<String, Int> {
        val spottingRules = rules.spotting
        val sorted = spottings.sortedWith(DETERMINISTIC_SPOTTING_COMPARATOR)
        val result = LinkedHashMap<String, Int>(sorted.size)
        val creditedCatalogIds = mutableSetOf<String>()
        val seenTzPerCatalogId = mutableMapOf<String, MutableSet<String>>()

        for (spot in sorted) {
            val idKey = canonicalComparisonKey(spot.id)
            val catalogId = spot.trainCatalogId
            if (catalogId == null) {
                result[idKey] = if (spot.isPendingIdentification) {
                    spottingRules.pendingIdentificationPoints
                } else {
                    spottingRules.legacyUnlinkedFallbackPoints
                }
                continue
            }

            val rarity = rarityByCatalogId[catalogId]
            if (rarity == null) {
                // Sicherheitsnetz falls eine veraltete catalogId nicht im Katalog steht: Altbestand-Fallback
                result[idKey] = if (spot.isPendingIdentification) {
                    spottingRules.pendingIdentificationPoints
                } else {
                    spottingRules.legacyUnlinkedFallbackPoints
                }
                continue
            }

            val basePoints = basePointsFor(rarity, spottingRules.rarityPoints)
            val isFirstCatch = creditedCatalogIds.add(catalogId)
            val catchPoints = if (isFirstCatch) basePoints * spottingRules.firstCatchMultiplier else basePoints

            val normalizedTz = TzNormalizer.normalize(spot.tzNumber)
            val tzSet = seenTzPerCatalogId.getOrPut(catalogId) { mutableSetOf() }
            val tzBonus = if (normalizedTz != null && tzSet.add(normalizedTz)) {
                spottingRules.uniqueTzBonusPoints
            } else {
                0
            }

            result[idKey] = catchPoints + tzBonus
        }

        return result
    }

    internal fun canonicalComparisonKey(id: String): String =
        UuidNormalizer.normalizeOrNull(id) ?: id.trim().lowercase(Locale.ROOT)

    internal fun compareUuidKey(a: String, b: String): Int =
        canonicalComparisonKey(a).compareTo(canonicalComparisonKey(b))
}
