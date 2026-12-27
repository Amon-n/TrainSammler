package de.amon.trainsammler.domain.model

data class FocalPoint(
    val x: Float,
    val y: Float,
) {
    init {
        require(x.isFinite() && x in 0f..1f) { "focalPoint.x außerhalb [0, 1]: $x" }
        require(y.isFinite() && y in 0f..1f) { "focalPoint.y außerhalb [0, 1]: $y" }
    }

    companion object {
        val Center = FocalPoint(0.5f, 0.5f)
    }
}

data class TrainPhoto(
    val assetName: String,
    val filename: String,
    val assetPath: String,
    val focalPoint: FocalPoint,
    val label: String,
    val photographer: String,
    val license: String,
    val characteristicDescription: String = "",
    val licenseUrl: String = "",
    val commonsUrl: String = "",
)

data class SpotterFeature(
    val iconKey: String,
    val title: String,
    val description: String,
)

data class LegacyTrainPlaceholder(
    val catalogId: String,
    val seriesCode: String,
    val commercialName: String,
    val displayTitle: String,
    val designation: String?,
    val rarity: RarityTier,
    val category: TrainCategory,
    val overviewDescription: String,
    val assetName: String,
    val maxSpeedKmH: Int?,
    val galleryAssetNames: List<String> = emptyList(),
    val spotterFeatures: List<SpotterFeature> = emptyList(),
)

data class CatalogTrain(
    val catalogId: String,
    val seriesCode: String,
    val commercialName: String,
    val displayTitle: String,
    val designation: String?,
    val rarity: RarityTier,
    val category: TrainCategory,
    val propulsion: PropulsionType,
    val isDieselMultipleUnit: Boolean,
    val maxSpeedKmH: Int?,
    val manufacturer: String,
    val builtFromYear: Int?,
    val overviewDescription: String,
    val primaryPhoto: TrainPhoto,
    val regions: List<String> = emptyList(),
    val operators: List<String> = emptyList(),
    val searchKeywords: List<String> = emptyList(),
    val galleryAssetNames: List<String> = emptyList(),
    val spotterFeatures: List<SpotterFeature> = emptyList(),
    val galleryPhotos: List<TrainPhoto> = emptyList(),
)

data class SharedResourceSummary(
    val catalogVersion: String,
    val activeTrainCount: Int,
    val photoCount: Int,
    val bingoIncidentCount: Int,
    val rankCount: Int,
    val achievementCount: Int,
)
