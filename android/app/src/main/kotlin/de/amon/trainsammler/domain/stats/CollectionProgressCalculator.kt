package de.amon.trainsammler.domain.stats

import de.amon.trainsammler.data.repository.CatalogSnapshot
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.TrainCategory
import kotlin.math.roundToInt

data class CollectionProgress(
    val spottedCount: Int,
    val totalCount: Int,
    val percentage: Double,
    val percentageInt: Int,
    val remainingCount: Int,
    val isComplete: Boolean,
)

/**
 * Exakte Kotlin-Portierung von `SpottingService.collectionProgress(activeTrains:category:)`.
 * Eine aktive Textsuche beeinflusst diesen Fortschritt niemals.
 */
object CollectionProgressCalculator {
    fun calculate(
        activeTrains: List<CatalogTrain>,
        spottedCatalogIds: Set<String>,
        category: TrainCategory? = null,
        legacy423430CatalogId: String = CatalogSnapshot.DEFAULT_LEGACY_423_430_CATALOG_ID,
    ): CollectionProgress {
        val scoped = activeTrains.filter { train ->
            if (train.catalogId == legacy423430CatalogId) return@filter false
            category == null || train.category == category
        }
        val totalCount = scoped.size
        val spottedCount = scoped.count { it.catalogId in spottedCatalogIds }
        val percentage = if (totalCount > 0) {
            (spottedCount.toDouble() / totalCount.toDouble()) * 100.0
        } else {
            0.0
        }
        val percentageInt = when {
            totalCount == 0 -> 0
            spottedCount == totalCount -> 100
            else -> minOf(99, percentage.roundToInt())
        }
        return CollectionProgress(
            spottedCount = spottedCount,
            totalCount = totalCount,
            percentage = percentage,
            percentageInt = percentageInt,
            remainingCount = maxOf(0, totalCount - spottedCount),
            isComplete = totalCount > 0 && spottedCount == totalCount,
        )
    }
}
