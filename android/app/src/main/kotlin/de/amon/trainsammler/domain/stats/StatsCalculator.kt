package de.amon.trainsammler.domain.stats

import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.data.shared.GamificationRulesDto
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.spotting.PersistedTrainState
import de.amon.trainsammler.domain.spotting.SpottingRecord
import de.amon.trainsammler.domain.spotting.SpottingXpCalculator
import de.amon.trainsammler.domain.spotting.TzNormalizer
import de.amon.trainsammler.domain.spotting.UuidNormalizer
import java.util.Locale

/**
 * Exakte Kotlin-Portierung von `StatsCalculator.computeStats(...)` aus iOS 2.1 (`StatsViewModel.swift`).
 * Sämtliche Ränge, Schwellenwerte, XP-Multiplikatoren und alle 14 Achievements stammen aus [GamificationRulesDto].
 */
object StatsCalculator {
    private data class TrainMeta(
        val rarity: RarityTier,
        val category: TrainCategory,
        val isLegacyEntry: Boolean,
    )

    fun computeStats(
        activeTrains: List<CatalogTrain>,
        allSpottings: List<SpottingRecord>,
        rules: GamificationRulesDto,
        bingoStats: BingoStatsInput = BingoStatsInput(),
        trainStates: List<PersistedTrainState> = emptyList(),
        legacy423430CatalogId: String = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID,
    ): TrainStats {
        // Neue unbestimmte Sichtungen (isPendingIdentification == true) ergeben 0 XP und zählen nicht in Statistiken.
        // Verwaiste v2.0-Altbestand-Einträge (trainCatalogId == null && !isPendingIdentification) behalten 50 XP.
        val countedSpottings = allSpottings.filter { !it.isUnidentified }
        val unidentifiedSpottingCount = allSpottings.size - countedSpottings.size
        val filteredActiveTrains = activeTrains.filter { it.catalogId != legacy423430CatalogId }

        val trainStateById = trainStates.associateBy { it.catalogId }
        val metaByCatalogId = mutableMapOf<String, TrainMeta>()
        for (train in filteredActiveTrains) {
            metaByCatalogId[train.catalogId] = TrainMeta(
                rarity = train.rarity,
                category = train.category,
                isLegacyEntry = false,
            )
        }
        for (state in trainStates) {
            if (state.catalogId !in metaByCatalogId) {
                metaByCatalogId[state.catalogId] = TrainMeta(
                    rarity = state.rarity,
                    category = state.category,
                    isLegacyEntry = state.isLegacyEntry,
                )
            }
        }
        // Fallback für Legacy-BR-423/430-Sichtungen, falls `trainStates` nicht separat übergeben wurde.
        if (legacy423430CatalogId !in metaByCatalogId &&
            countedSpottings.any { it.trainCatalogId == legacy423430CatalogId }
        ) {
            metaByCatalogId[legacy423430CatalogId] = TrainMeta(
                rarity = RarityTier.COMMON,
                category = TrainCategory.S_BAHN,
                isLegacyEntry = true,
            )
        }

        val rarityByCatalogId = metaByCatalogId.mapValues { it.value.rarity }

        val totalSpottings = countedSpottings.size
        val totalTrainsInCatalog = filteredActiveTrains.size
        val spottedCatalogIds = countedSpottings.mapNotNull { it.trainCatalogId }.toSet()
        val uniqueTrainsSpotted = filteredActiveTrains.count { it.catalogId in spottedCatalogIds }

        val completionPercentage = if (totalTrainsInCatalog > 0) {
            (uniqueTrainsSpotted.toDouble() / totalTrainsInCatalog.toDouble()) * 100.0
        } else {
            0.0
        }

        // 1. Sichtungs-XP über die einzige zentrale Berechnungslogik + eindeutige Tz-Nummern je Baureihe
        val pointsMap = SpottingXpCalculator.calculateSpottingPointsMap(
            spottings = countedSpottings,
            rarityByCatalogId = rarityByCatalogId,
            rules = rules,
        )
        val spottingScore = pointsMap.values.sum()

        var uniqueTzCount = 0
        val seenTzPerCatalogId = mutableMapOf<String, MutableSet<String>>()
        for (spot in countedSpottings.sortedWith(SpottingXpCalculator.DETERMINISTIC_SPOTTING_COMPARATOR)) {
            val catalogId = spot.trainCatalogId ?: continue
            if (catalogId !in metaByCatalogId) continue
            val normTz = TzNormalizer.normalize(spot.tzNumber) ?: continue
            val seenForModel = seenTzPerCatalogId.getOrPut(catalogId) { mutableSetOf() }
            if (seenForModel.add(normTz)) {
                uniqueTzCount += 1
            }
        }

        // 2. Bingo-Score & Gesamtscore
        val bingoScore = bingoStats.totalBingoXP
        val completedBingoTrips = bingoStats.completedTrips
        val achievedBingos = bingoStats.achievedBingos
        val totalBingoIncidents = bingoStats.totalIncidents
        val totalScore = spottingScore + bingoScore

        // 3. Kategorie-Fortschritt (ausschließlich aktive Katalogeinträge)
        val categoryProgress = TrainCategory.entries.map { category ->
            val trainsInCategory = filteredActiveTrains.filter { it.category == category }
            val spottedInCategory = trainsInCategory.count { it.catalogId in spottedCatalogIds }
            CategoryProgress(
                category = category,
                spottedCount = spottedInCategory,
                totalCount = trainsInCategory.size,
            )
        }

        // 4. Rarity-Verteilung der gezählten Sichtungen
        val rarityCounts = RarityTier.entries.map { rarity ->
            val count = countedSpottings.count { spot ->
                spot.trainCatalogId?.let { metaByCatalogId[it]?.rarity } == rarity
            }
            RarityCount(rarity = rarity, count = count)
        }

        // 5. Seltenster Fund: Seltenheit desc -> eigenes Foto -> neuestes Datum -> UUID lowercase asc
        val rarestSpot = countedSpottings
            .filter { spot -> spot.trainCatalogId != null && spot.trainCatalogId in metaByCatalogId }
            .sortedWith(
                Comparator { lhs, rhs ->
                    val lhsRarity = lhs.trainCatalogId?.let { metaByCatalogId[it]?.rarity } ?: RarityTier.COMMON
                    val rhsRarity = rhs.trainCatalogId?.let { metaByCatalogId[it]?.rarity } ?: RarityTier.COMMON
                    val lhsPoints = SpottingXpCalculator.basePointsFor(lhsRarity, rules.spotting.rarityPoints)
                    val rhsPoints = SpottingXpCalculator.basePointsFor(rhsRarity, rules.spotting.rarityPoints)
                    if (lhsPoints != rhsPoints) {
                        return@Comparator rhsPoints.compareTo(lhsPoints)
                    }
                    if (lhsRarity != rhsRarity) {
                        return@Comparator rhsRarity.ordinal.compareTo(lhsRarity.ordinal)
                    }
                    val lhsHasPhoto = lhs.hasPhoto
                    val rhsHasPhoto = rhs.hasPhoto
                    if (lhsHasPhoto != rhsHasPhoto) {
                        return@Comparator if (lhsHasPhoto) -1 else 1
                    }
                    val timeCmp = rhs.spottedAtEpochMs.compareTo(lhs.spottedAtEpochMs)
                    if (timeCmp != 0) {
                        return@Comparator timeCmp
                    }
                    val lhsId = UuidNormalizer.normalizeOrNull(lhs.id) ?: lhs.id.trim().lowercase(Locale.ROOT)
                    val rhsId = UuidNormalizer.normalizeOrNull(rhs.id) ?: rhs.id.trim().lowercase(Locale.ROOT)
                    lhsId.compareTo(rhsId)
                },
            )
            .firstOrNull()

        // 6. Alle 14 Achievements in exakter gamification.json-Reihenfolge
        val spottedHighSpeed = filteredActiveTrains.count {
            it.category == TrainCategory.HIGH_SPEED && it.catalogId in spottedCatalogIds
        }
        val regionalTrains = filteredActiveTrains.filter { it.category == TrainCategory.REGIONAL }
        val spottedRegional = regionalTrains.count { it.catalogId in spottedCatalogIds }
        val spottedSBahn = filteredActiveTrains.count {
            it.category == TrainCategory.S_BAHN && it.catalogId in spottedCatalogIds
        }
        val spottedLegendary = filteredActiveTrains.count {
            it.rarity == RarityTier.LEGENDARY && it.catalogId in spottedCatalogIds
        }
        val spottedDieselMultipleUnits = filteredActiveTrains.count {
            it.isDieselMultipleUnit && it.catalogId in spottedCatalogIds
        }
        val spottedAlternativeClean = filteredActiveTrains.count {
            it.propulsion.isAlternativeCleanPropulsion && it.catalogId in spottedCatalogIds
        }
        val localTransitSpottingCount = countedSpottings.count { spot ->
            spot.trainCatalogId?.let { metaByCatalogId[it]?.category?.isLocalTransit } == true
        }

        // Abwärtskompatibilität „Regio-Pendler“: BR 423/430 Altbestand zählt ohne Doppelzählung mit s_bahn_br423/s_bahn_br430.
        val spottedLocalTransitActive = filteredActiveTrains.count {
            it.category.isLocalTransit && it.catalogId in spottedCatalogIds
        }
        val hasSpottedLegacy423430 = countedSpottings.any { spot ->
            val cid = spot.trainCatalogId ?: return@any false
            cid == legacy423430CatalogId && (trainStateById[cid]?.isLegacyEntry ?: true)
        }
        val isBR423Or430Spotted = filteredActiveTrains.any {
            (it.catalogId == "s_bahn_br423" || it.catalogId == "s_bahn_br430") && it.catalogId in spottedCatalogIds
        }
        val regioCommuterProgress = spottedLocalTransitActive +
            if (hasSpottedLegacy423430 && !isBR423Or430Spotted) 1 else 0

        val photoSpotCount = countedSpottings.count { it.hasPhoto }
        val uniqueLocations = countedSpottings.mapNotNull { spot ->
            val trimmed = spot.stationOrLocationName?.trim().orEmpty()
            trimmed.ifEmpty { null }?.lowercase(Locale.ROOT)
        }.toSet().size

        val metricValues = mapOf(
            "total_spottings" to totalSpottings,
            "unique_tz_count" to uniqueTzCount,
            "spotted_high_speed_models" to spottedHighSpeed,
            "spotted_local_transit_models_with_legacy_423_430" to regioCommuterProgress,
            "spotted_legendary_models" to spottedLegendary,
            "photo_spottings" to photoSpotCount,
            "unique_locations" to uniqueLocations,
            "achieved_bingos" to achievedBingos,
            "local_transit_spottings" to localTransitSpottingCount,
            "spotted_s_bahn_models" to spottedSBahn,
            "spotted_diesel_multiple_unit_models" to spottedDieselMultipleUnits,
            "spotted_alternative_clean_propulsion_models" to spottedAlternativeClean,
            "spotted_regional_models" to spottedRegional,
        )

        val achievements = rules.achievements.map { rule ->
            val currentValue = metricValues[rule.metric] ?: 0
            val targetValue = when {
                rule.targetValue != null -> rule.targetValue
                rule.dynamicTarget == "active_regional_count" -> if (regionalTrains.isEmpty()) 1 else regionalTrains.size
                else -> 1
            }
            SpotterAchievement(
                id = rule.id,
                title = rule.title,
                description = rule.description,
                iconKey = rule.iconKey,
                colorKey = rule.colorKey,
                currentValue = currentValue,
                targetValue = targetValue,
            )
        }

        // 7. Rang- & Levelberechnung
        val orderedRanks = rules.progression.ranks
            .sortedBy { it.minScore }
            .map { RankInfo(id = it.id, title = it.title, minScore = it.minScore, iconKey = it.iconKey) }
        require(orderedRanks.isNotEmpty()) { "gamification.json enthält keine Ränge." }

        val userRankIndex = orderedRanks.indexOfLast { totalScore >= it.minScore }.coerceAtLeast(0)
        val userRank = orderedRanks[userRankIndex]
        val nextRank = orderedRanks.getOrNull(userRankIndex + 1)

        val levelStep = maxOf(1, rules.progression.levelStepXP)
        val level = maxOf(rules.progression.minLevel, totalScore / levelStep + 1)

        val rankProgress = if (nextRank == null) {
            1.0
        } else {
            val span = maxOf(1, nextRank.minScore - userRank.minScore)
            ((totalScore - userRank.minScore).toDouble() / span.toDouble()).coerceIn(0.0, 1.0)
        }
        val pointsToNextRank = nextRank?.let { maxOf(0, it.minScore - totalScore) }

        return TrainStats(
            totalSpottings = totalSpottings,
            unidentifiedSpottingCount = unidentifiedSpottingCount,
            uniqueTrainsSpotted = uniqueTrainsSpotted,
            uniqueTzCount = uniqueTzCount,
            totalTrainsInCatalog = totalTrainsInCatalog,
            totalScore = totalScore,
            spottingScore = spottingScore,
            bingoScore = bingoScore,
            completedBingoTrips = completedBingoTrips,
            achievedBingos = achievedBingos,
            totalBingoIncidents = totalBingoIncidents,
            completionPercentage = completionPercentage,
            categoryProgress = categoryProgress,
            rarityCounts = rarityCounts,
            rarestSpot = rarestSpot,
            achievements = achievements,
            userRank = userRank,
            nextRank = nextRank,
            level = level,
            rankProgress = rankProgress,
            pointsToNextRank = pointsToNextRank,
        )
    }
}
