package de.amon.trainsammler.data.repository

import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CatalogSnapshot(
    val trains: List<CatalogTrain>,
    val summary: SharedResourceSummary,
)

/**
 * WP4 Read-Only Repository als technischer Nachweis der deterministischen `shared/`-Pipeline.
 * Ab WP5 wird diese Schicht um Room-Persistenz und `PhotoFileStore` ergänzt.
 */
class SharedCatalogRepository(
    private val loader: SharedResourceLoader,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutex = Mutex()
    private var cachedSnapshot: CatalogSnapshot? = null

    suspend fun loadCatalogSnapshot(): CatalogSnapshot = withContext(ioDispatcher) {
        mutex.withLock {
            cachedSnapshot ?: buildSnapshot().also { cachedSnapshot = it }
        }
    }

    private fun buildSnapshot(): CatalogSnapshot {
        val bundle = loader.validateAllResources()
        val photosByName = bundle.photoCatalog.photos.associateBy { it.assetName }

        val mappedTrains = bundle.trainCatalog.trains
            .map { entry ->
                val photoDto = photosByName.getValue(entry.assetName)
                val photo = TrainPhoto(
                    assetName = photoDto.assetName,
                    filename = photoDto.filename,
                    assetPath = "file:///android_asset/shared/${SharedResourceLoader.TRAIN_IMAGES_DIR}/${photoDto.filename}",
                    focalPoint = FocalPoint(
                        x = photoDto.focalPoint.x.toFloat(),
                        y = photoDto.focalPoint.y.toFloat(),
                    ),
                    label = photoDto.label,
                    photographer = photoDto.photographer,
                    license = photoDto.license,
                )
                CatalogTrain(
                    catalogId = entry.catalogId,
                    seriesCode = entry.seriesCode,
                    commercialName = entry.commercialName,
                    displayTitle = entry.displayTitle,
                    designation = entry.designation,
                    rarity = RarityTier.fromJsonValue(entry.rarity),
                    category = TrainCategory.fromJsonValue(entry.category),
                    propulsion = PropulsionType.fromJsonValue(entry.propulsion),
                    isDieselMultipleUnit = entry.isDieselMultipleUnit,
                    maxSpeedKmH = entry.maxSpeedKmH,
                    manufacturer = entry.manufacturer,
                    builtFromYear = entry.builtFromYear,
                    overviewDescription = entry.overviewDescription,
                    primaryPhoto = photo,
                )
            }
            .sortedBy { it.seriesCode.lowercase() }

        val summary = SharedResourceSummary(
            catalogVersion = bundle.trainCatalog.catalogVersion,
            activeTrainCount = mappedTrains.size,
            photoCount = bundle.photoCatalog.photos.size,
            bingoIncidentCount = bundle.bingoCatalog.incidents.size,
            rankCount = bundle.gamificationRules.progression.ranks.size,
            achievementCount = bundle.gamificationRules.achievements.size,
        )

        return CatalogSnapshot(
            trains = mappedTrains,
            summary = summary,
        )
    }
}
