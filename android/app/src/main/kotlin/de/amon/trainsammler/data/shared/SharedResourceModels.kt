package de.amon.trainsammler.data.shared

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// MARK: - Train Catalog DTOs (shared/catalog/trains.json)

@Serializable
data class SpotterFeatureDto(
    val iconKey: String,
    val title: String,
    val description: String,
)

@Serializable
data class LegacyPlaceholderDto(
    val id: String,
    val seriesCode: String,
    val commercialName: String,
    val displayTitle: String,
    val designation: String? = null,
    val rarity: String,
    val category: String,
    val overviewDescription: String,
    val assetName: String,
    val maxSpeedKmH: Int? = null,
    val galleryAssetNames: List<String>,
    val spotterFeatures: List<SpotterFeatureDto>,
)

@Serializable
data class TrainEntryDto(
    @SerialName("catalogID")
    val catalogId: String,
    val seriesCode: String,
    val commercialName: String,
    val displayTitle: String,
    val designation: String? = null,
    val rarity: String,
    val category: String,
    val overviewDescription: String,
    val assetName: String,
    val maxSpeedKmH: Int? = null,
    val propulsion: String,
    val isDieselMultipleUnit: Boolean,
    val manufacturer: String,
    val builtFromYear: Int? = null,
    val regions: List<String>,
    val operators: List<String>,
    val searchKeywords: List<String>,
    val galleryAssetNames: List<String>,
    val spotterFeatures: List<SpotterFeatureDto>,
)

@Serializable
data class TrainCatalogDto(
    val schemaVersion: Int,
    val catalogVersion: String,
    @SerialName("legacy423430CatalogID")
    val legacy423430CatalogId: String,
    val legacyPlaceholder: LegacyPlaceholderDto,
    @SerialName("legacySeriesCodeToCatalogID")
    val legacySeriesCodeToCatalogId: Map<String, String>,
    val trains: List<TrainEntryDto>,
)

// MARK: - Photo Catalog DTOs (shared/catalog/photos.json)

@Serializable
data class FocalPointDto(
    val x: Double,
    val y: Double,
)

@Serializable
data class PhotoEntryDto(
    val assetName: String,
    val filename: String,
    val attributionSection: String,
    val isLegacyAsset: Boolean,
    val label: String,
    val characteristicDescription: String,
    val photographer: String,
    val license: String,
    val licenseUrl: String,
    val commonsUrl: String,
    val focalPoint: FocalPointDto,
    val sha256: String,
)

@Serializable
data class PhotoCatalogDto(
    val schemaVersion: Int,
    val defaultFocalPoint: FocalPointDto,
    val allowedLicenses: Map<String, String>,
    val photos: List<PhotoEntryDto>,
)

// MARK: - DB-Bingo Catalog DTOs (shared/bingo/incidents.json)

@Serializable
data class BingoSourceDto(
    val kind: String,
    val url: String,
)

@Serializable
data class BingoIncidentDto(
    val id: String,
    val text: String,
    val rule: String,
    val category: String,
    val rarity: String,
    val iconKey: String,
    val legacySfSymbol: String,
    val exclusivityGroup: String? = null,
    val source: BingoSourceDto? = null,
)

@Serializable
data class BingoCatalogDto(
    val schemaVersion: Int,
    val eligibleTrainScope: String,
    val incidents: List<BingoIncidentDto>,
)

// MARK: - Gamification Rules DTOs (shared/rules/gamification.json)

@Serializable
data class RarityPointsDto(
    val common: Int,
    val uncommon: Int,
    val rare: Int,
    val legendary: Int,
)

@Serializable
data class SpottingRulesDto(
    val firstCatchMultiplier: Int,
    val uniqueTzBonusPoints: Int,
    val pendingIdentificationPoints: Int,
    val legacyUnlinkedFallbackPoints: Int,
    val rarityPoints: RarityPointsDto,
)

@Serializable
data class RankRuleDto(
    val id: String,
    val title: String,
    val minScore: Int,
    val iconKey: String,
)

@Serializable
data class ProgressionRulesDto(
    val levelStepXP: Int,
    val minLevel: Int,
    val ranks: List<RankRuleDto>,
)

@Serializable
data class BingoQuotaPairDto(
    val realistic: List<Int>,
    val chaos: List<Int>,
)

@Serializable
data class BingoRarityXpDto(
    val everyday: Int,
    val common: Int,
    val uncommon: Int,
    val rare: Int,
)

@Serializable
data class BingoRulesDto(
    val eligibleTrainScope: String,
    val bingoBonusXP: Int,
    val recentBoardsHistoryCount: Int,
    val gridSizes: List<Int>,
    val jokerPositionByGridSize: Map<String, Int>,
    val minDistinctThemesOffset: Int,
    val rarityXP: BingoRarityXpDto,
    val quotas: Map<String, BingoQuotaPairDto>,
)

@Serializable
data class AchievementRuleDto(
    val id: String,
    val title: String,
    val description: String,
    val iconKey: String,
    val colorKey: String,
    val metric: String,
    val targetValue: Int? = null,
    val dynamicTarget: String? = null,
)

@Serializable
data class GamificationRulesDto(
    val schemaVersion: Int,
    val spotting: SpottingRulesDto,
    val progression: ProgressionRulesDto,
    val bingo: BingoRulesDto,
    val achievements: List<AchievementRuleDto>,
)

// MARK: - Design Tokens DTOs (shared/design/tokens.json)

@Serializable
data class ColorValueDto(
    val hex: String,
    val rgba: List<Double>,
)

@Serializable
data class AdaptiveColorDto(
    val light: ColorValueDto,
    val dark: ColorValueDto,
)

@Serializable
data class GradientStopDto(
    val location: Double,
    val hex: String,
    val rgba: List<Double>,
)

@Serializable
data class GradientDto(
    val startPoint: String,
    val endPoint: String,
    val stops: List<GradientStopDto>,
)

@Serializable
data class ShadowTokenDto(
    val light: ColorValueDto,
    val dark: ColorValueDto,
    val radius: Double,
    val y: Double,
)

@Serializable
data class SpringMotionDto(
    val response: Double,
    val dampingFraction: Double,
)

@Serializable
data class ColorsTokensDto(
    val adaptive: Map<String, AdaptiveColorDto>,
    val solid: Map<String, ColorValueDto>,
    val gradients: Map<String, GradientDto>,
    val bingoRarity: Map<String, AdaptiveColorDto>,
)

@Serializable
data class DesignTokensDto(
    val schemaVersion: Int,
    val colors: ColorsTokensDto,
    val spacing: Map<String, Double>,
    val radius: Map<String, Double>,
    val shadow: Map<String, ShadowTokenDto>,
    val motion: Map<String, SpringMotionDto>,
)
