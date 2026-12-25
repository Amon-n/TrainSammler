package de.amon.trainsammler.data.repository

import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.ValidatedSharedBundle
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import java.math.BigInteger
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CatalogSnapshot(
    val trains: List<CatalogTrain>,
    val summary: SharedResourceSummary,
)

fun ValidatedSharedBundle.toSummary(): SharedResourceSummary = SharedResourceSummary(
    catalogVersion = trainCatalog.catalogVersion,
    activeTrainCount = trainCatalog.trains.size,
    photoCount = photoCatalog.photos.size,
    bingoIncidentCount = bingoCatalog.incidents.size,
    rankCount = gamificationRules.progression.ranks.size,
    achievementCount = gamificationRules.achievements.size,
)

private val NATURAL_CHUNK_REGEX = Regex("\\d+|\\D+")

private fun compareSeriesCodeNatural(a: String, b: String): Int {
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

private val NATURAL_CATALOG_TRAIN_COMPARATOR = Comparator<CatalogTrain> { a, b ->
    val seriesCmp = compareSeriesCodeNatural(a.seriesCode, b.seriesCode)
    if (seriesCmp != 0) seriesCmp else a.catalogId.compareTo(b.catalogId)
}

/**
 * WP4 Read-Only Repository als technischer Nachweis der deterministischen `shared/`-Pipeline.
 * Ab WP5 wird diese Schicht um Room-Persistenz und `PhotoFileStore` ergänzt.
 */
class SharedCatalogRepository(
    private val loader: SharedResourceLoader,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val bundleProvider: suspend () -> ValidatedSharedBundle = { loader.validateAllResources() },
) {
    private val mutex = Mutex()
    private var cachedSnapshot: CatalogSnapshot? = null

    suspend fun loadCatalogSnapshot(): CatalogSnapshot = withContext(ioDispatcher) {
        mutex.withLock {
            cachedSnapshot ?: buildSnapshot().also { cachedSnapshot = it }
        }
    }

    private suspend fun buildSnapshot(): CatalogSnapshot {
        val bundle = bundleProvider()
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
            .sortedWith(NATURAL_CATALOG_TRAIN_COMPARATOR)

        return CatalogSnapshot(
            trains = mappedTrains,
            summary = bundle.toSummary(),
        )
    }
}
