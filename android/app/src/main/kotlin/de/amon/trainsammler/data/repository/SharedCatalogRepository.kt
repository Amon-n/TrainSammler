package de.amon.trainsammler.data.repository

import de.amon.trainsammler.data.shared.PhotoEntryDto
import de.amon.trainsammler.data.shared.SharedResourceLoader
import de.amon.trainsammler.data.shared.ValidatedSharedBundle
import de.amon.trainsammler.domain.model.CatalogTrain
import de.amon.trainsammler.domain.model.FocalPoint
import de.amon.trainsammler.domain.model.LegacyTrainPlaceholder
import de.amon.trainsammler.domain.model.PropulsionType
import de.amon.trainsammler.domain.model.RarityTier
import de.amon.trainsammler.domain.model.SharedResourceSummary
import de.amon.trainsammler.domain.model.SpotterFeature
import de.amon.trainsammler.domain.model.TrainCategory
import de.amon.trainsammler.domain.model.TrainPhoto
import de.amon.trainsammler.domain.search.TrainCatalogSearch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CatalogSnapshot(
    val trains: List<CatalogTrain>,
    val summary: SharedResourceSummary,
    val legacyPlaceholder: LegacyTrainPlaceholder? = null,
    val legacySeriesCodeToCatalogId: Map<String, String> = emptyMap(),
    val legacy423430CatalogId: String = DEFAULT_LEGACY_423_430_CATALOG_ID,
) {
    companion object {
        const val DEFAULT_LEGACY_423_430_CATALOG_ID = "legacy_s_bahn_423_430"
        const val LEGACY_423_430_SERIES_CODE = "BR 423 / 430"
    }
}

fun ValidatedSharedBundle.toSummary(): SharedResourceSummary = SharedResourceSummary(
    catalogVersion = trainCatalog.catalogVersion,
    activeTrainCount = trainCatalog.trains.size,
    photoCount = photoCatalog.photos.size,
    bingoIncidentCount = bingoCatalog.incidents.size,
    rankCount = gamificationRules.progression.ranks.size,
    achievementCount = gamificationRules.achievements.size,
)

private val NATURAL_CATALOG_TRAIN_COMPARATOR = Comparator<CatalogTrain> { a, b ->
    val seriesCmp = TrainCatalogSearch.compareSeriesCodeNatural(a.seriesCode, b.seriesCode)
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
                val photo = photosByName.getValue(entry.assetName).toTrainPhoto()
                val galleryPhotos = entry.galleryAssetNames
                    .mapNotNull { assetName -> photosByName[assetName]?.toTrainPhoto() }
                    .ifEmpty { listOf(photo) }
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
                    regions = entry.regions,
                    operators = entry.operators,
                    searchKeywords = entry.searchKeywords,
                    galleryAssetNames = entry.galleryAssetNames,
                    spotterFeatures = entry.spotterFeatures.map { feature ->
                        SpotterFeature(
                            iconKey = feature.iconKey,
                            title = feature.title,
                            description = feature.description,
                        )
                    },
                    galleryPhotos = galleryPhotos,
                )
            }
            .sortedWith(NATURAL_CATALOG_TRAIN_COMPARATOR)

        val legacyDto = bundle.trainCatalog.legacyPlaceholder
        val legacyPlaceholder = LegacyTrainPlaceholder(
            catalogId = legacyDto.id,
            seriesCode = legacyDto.seriesCode,
            commercialName = legacyDto.commercialName,
            displayTitle = legacyDto.displayTitle,
            designation = legacyDto.designation,
            rarity = RarityTier.fromJsonValue(legacyDto.rarity),
            category = TrainCategory.fromJsonValue(legacyDto.category),
            overviewDescription = legacyDto.overviewDescription,
            assetName = legacyDto.assetName,
            maxSpeedKmH = legacyDto.maxSpeedKmH,
            galleryAssetNames = legacyDto.galleryAssetNames,
            spotterFeatures = legacyDto.spotterFeatures.map { feature ->
                SpotterFeature(
                    iconKey = feature.iconKey,
                    title = feature.title,
                    description = feature.description,
                )
            },
        )

        return CatalogSnapshot(
            trains = mappedTrains,
            summary = bundle.toSummary(),
            legacyPlaceholder = legacyPlaceholder,
            legacySeriesCodeToCatalogId = bundle.trainCatalog.legacySeriesCodeToCatalogId,
            legacy423430CatalogId = bundle.trainCatalog.legacy423430CatalogId,
        )
    }

    private fun PhotoEntryDto.toTrainPhoto(): TrainPhoto = TrainPhoto(
        assetName = assetName,
        filename = filename,
        assetPath = "file:///android_asset/shared/${SharedResourceLoader.TRAIN_IMAGES_DIR}/$filename",
        focalPoint = FocalPoint(
            x = focalPoint.x.toFloat(),
            y = focalPoint.y.toFloat(),
        ),
        label = label,
        photographer = photographer,
        license = license,
        characteristicDescription = characteristicDescription,
        licenseUrl = licenseUrl,
        commonsUrl = commonsUrl,
    )
}
