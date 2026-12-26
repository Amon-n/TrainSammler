package de.amon.trainsammler.domain.stats

import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.spotting.SpottingRecord

/**
 * Entkoppelte Bingo-Zusammenfassung, damit `domain/stats` keine zirkuläre Abhängigkeit
 * zu `domain/bingo` besitzt.
 */
data class BingoStatsInput(
    val completedTrips: Int = 0,
    val achievedBingos: Int = 0,
    val totalIncidents: Int = 0,
    val totalBingoXP: Int = 0,
)

data class CategoryProgress(
    val category: TrainCategory,
    val spottedCount: Int,
    val totalCount: Int,
) {
    val percentage: Double
        get() = if (totalCount > 0) (spottedCount.toDouble() / totalCount.toDouble()) * 100.0 else 0.0
}

data class RarityCount(
    val rarity: RarityTier,
    val count: Int,
)

data class SpotterAchievement(
    val id: String,
    val title: String,
    val description: String,
    val iconKey: String,
    val colorKey: String,
    val currentValue: Int,
    val targetValue: Int,
) {
    val isUnlocked: Boolean
        get() = currentValue >= targetValue

    val progress: Double
        get() = if (targetValue > 0) {
            minOf(1.0, currentValue.toDouble() / targetValue.toDouble())
        } else {
            1.0
        }
}

data class RankInfo(
    val id: String,
    val title: String,
    val minScore: Int,
    val iconKey: String,
)

data class TrainStats(
    val totalSpottings: Int,
    val unidentifiedSpottingCount: Int,
    val uniqueTrainsSpotted: Int,
    val uniqueTzCount: Int,
    val totalTrainsInCatalog: Int,
    val totalScore: Int,
    val spottingScore: Int,
    val bingoScore: Int,
    val completedBingoTrips: Int,
    val achievedBingos: Int,
    val totalBingoIncidents: Int,
    val completionPercentage: Double,
    val categoryProgress: List<CategoryProgress>,
    val rarityCounts: List<RarityCount>,
    val rarestSpot: SpottingRecord?,
    val achievements: List<SpotterAchievement>,
    val userRank: RankInfo,
    val nextRank: RankInfo?,
    val level: Int,
    val rankProgress: Double,
    val pointsToNextRank: Int?,
) {
    val remainingTrains: Int
        get() = maxOf(0, totalTrainsInCatalog - uniqueTrainsSpotted)
}
