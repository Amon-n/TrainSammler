package de.amon.trainsammler.data.shared

import kotlinx.serialization.json.Json

sealed class SharedResourceLoadException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause) {
    class MissingAsset(path: String) :
        SharedResourceLoadException("Shared-Asset '$path' fehlt.")

    class DecodeFailed(path: String, cause: Throwable) :
        SharedResourceLoadException("Shared-Asset '$path' konnte nicht decodiert werden: ${cause.message}", cause)

    class UnsupportedSchemaVersion(path: String, found: Int, expected: Int) :
        SharedResourceLoadException(
            "Shared-Asset '$path' hat schemaVersion $found (erwartet: $expected).",
        )

    class InvalidCatalogData(detail: String) :
        SharedResourceLoadException("Ungültige Shared-Katalogdaten: $detail")

    class InvalidRuleData(detail: String) :
        SharedResourceLoadException("Ungültige Shared-Regeldaten: $detail")

    class InvalidDesignTokenData(detail: String) :
        SharedResourceLoadException("Ungültige Design-Tokens: $detail")
}

/**
 * Strikt validierender Loader für alle fünf aus `shared/` eingebundenen Produktressourcen.
 * Entspricht fachlich `ios/Models/SharedResourceLoader.swift`.
 */
class SharedResourceLoader(
    private val source: SharedAssetSource,
) {
    private val json = Json {
        ignoreUnknownKeys = false
        isLenient = false
        explicitNulls = false
    }

    private fun readRequiredText(relativePath: String): String {
        if (!source.exists(relativePath)) {
            throw SharedResourceLoadException.MissingAsset(relativePath)
        }
        return source.readText(relativePath)
    }

    fun loadPhotoCatalog(): PhotoCatalogDto {
        val raw = readRequiredText(PHOTOS_PATH)
        val dto = try {
            json.decodeFromString<PhotoCatalogDto>(raw)
        } catch (e: Exception) {
            throw SharedResourceLoadException.DecodeFailed(PHOTOS_PATH, e)
        }
        validatePhotoCatalog(dto)
        return dto
    }

    fun loadTrainCatalog(photoCatalog: PhotoCatalogDto? = null): TrainCatalogDto {
        val raw = readRequiredText(TRAINS_PATH)
        val dto = try {
            json.decodeFromString<TrainCatalogDto>(raw)
        } catch (e: Exception) {
            throw SharedResourceLoadException.DecodeFailed(TRAINS_PATH, e)
        }
        validateTrainCatalog(dto, photoCatalog)
        return dto
    }

    fun loadBingoCatalog(): BingoCatalogDto {
        val raw = readRequiredText(BINGO_PATH)
        val dto = try {
            json.decodeFromString<BingoCatalogDto>(raw)
        } catch (e: Exception) {
            throw SharedResourceLoadException.DecodeFailed(BINGO_PATH, e)
        }
        validateBingoCatalog(dto)
        return dto
    }

    fun loadGamificationRules(): GamificationRulesDto {
        val raw = readRequiredText(GAMIFICATION_PATH)
        val dto = try {
            json.decodeFromString<GamificationRulesDto>(raw)
        } catch (e: Exception) {
            throw SharedResourceLoadException.DecodeFailed(GAMIFICATION_PATH, e)
        }
        validateGamificationRules(dto)
        return dto
    }

    fun loadDesignTokens(): DesignTokensDto {
        val raw = readRequiredText(TOKENS_PATH)
        val dto = try {
            json.decodeFromString<DesignTokensDto>(raw)
        } catch (e: Exception) {
            throw SharedResourceLoadException.DecodeFailed(TOKENS_PATH, e)
        }
        validateDesignTokens(dto)
        return dto
    }

    fun validateAllResources(): ValidatedSharedBundle {
        val photos = loadPhotoCatalog()
        val trains = loadTrainCatalog(photos)
        val bingo = loadBingoCatalog()
        val rules = loadGamificationRules()
        val tokens = loadDesignTokens()
        return ValidatedSharedBundle(
            trainCatalog = trains,
            photoCatalog = photos,
            bingoCatalog = bingo,
            gamificationRules = rules,
            designTokens = tokens,
        )
    }

    private fun validatePhotoCatalog(dto: PhotoCatalogDto) {
        if (dto.schemaVersion != EXPECTED_SCHEMA_VERSION) {
            throw SharedResourceLoadException.UnsupportedSchemaVersion(
                PHOTOS_PATH,
                dto.schemaVersion,
                EXPECTED_SCHEMA_VERSION,
            )
        }
        if (dto.photos.isEmpty()) {
            throw SharedResourceLoadException.InvalidCatalogData("PhotoCatalog ist leer.")
        }
        val seenAssets = HashSet<String>(dto.photos.size)
        for (photo in dto.photos) {
            if (!seenAssets.add(photo.assetName)) {
                throw SharedResourceLoadException.InvalidCatalogData(
                    "Doppelter assetName '${photo.assetName}'.",
                )
            }
            if (!photo.focalPoint.x.isFinite() || photo.focalPoint.x !in 0.0..1.0 ||
                !photo.focalPoint.y.isFinite() || photo.focalPoint.y !in 0.0..1.0
            ) {
                throw SharedResourceLoadException.InvalidCatalogData(
                    "Ungültiger focalPoint für '${photo.assetName}'.",
                )
            }
            if (photo.license !in dto.allowedLicenses) {
                throw SharedResourceLoadException.InvalidCatalogData(
                    "Nicht zugelassene Lizenz '${photo.license}' bei '${photo.assetName}'.",
                )
            }
        }
    }

    private fun validateTrainCatalog(dto: TrainCatalogDto, photoCatalog: PhotoCatalogDto?) {
        if (dto.schemaVersion != EXPECTED_SCHEMA_VERSION) {
            throw SharedResourceLoadException.UnsupportedSchemaVersion(
                TRAINS_PATH,
                dto.schemaVersion,
                EXPECTED_SCHEMA_VERSION,
            )
        }
        if (dto.legacy423430CatalogId != CANONICAL_LEGACY_ID ||
            dto.legacyPlaceholder.id != CANONICAL_LEGACY_ID
        ) {
            throw SharedResourceLoadException.InvalidCatalogData(
                "Ungültige legacy423430CatalogID '${dto.legacy423430CatalogId}'.",
            )
        }
        if (dto.trains.isEmpty()) {
            throw SharedResourceLoadException.InvalidCatalogData("TrainCatalog ist leer.")
        }

        val photosByName = photoCatalog?.photos?.associateBy { it.assetName }
        val seenCatalogIds = HashSet<String>(dto.trains.size)

        for (train in dto.trains) {
            if (train.catalogId == CANONICAL_LEGACY_ID) {
                throw SharedResourceLoadException.InvalidCatalogData(
                    "Altbestand-ID '$CANONICAL_LEGACY_ID' darf nicht in trains[] vorkommen.",
                )
            }
            if (!seenCatalogIds.add(train.catalogId)) {
                throw SharedResourceLoadException.InvalidCatalogData(
                    "Doppelte catalogID '${train.catalogId}'.",
                )
            }
            if (photosByName != null) {
                val allRefs = listOf(train.assetName) + train.galleryAssetNames
                for (ref in allRefs) {
                    val photo = photosByName[ref]
                        ?: throw SharedResourceLoadException.InvalidCatalogData(
                            "Fehlende Foto-Referenz '$ref' in Zug '${train.catalogId}'.",
                        )
                    if (photo.isLegacyAsset) {
                        throw SharedResourceLoadException.InvalidCatalogData(
                            "Legacy-Foto '$ref' darf nicht von aktivem Zug '${train.catalogId}' referenziert werden.",
                        )
                    }
                    val imagePath = "$TRAIN_IMAGES_DIR/${photo.filename}"
                    if (!source.exists(imagePath)) {
                        throw SharedResourceLoadException.MissingAsset(imagePath)
                    }
                }
            }
        }
    }

    private fun validateBingoCatalog(dto: BingoCatalogDto) {
        if (dto.schemaVersion != EXPECTED_SCHEMA_VERSION) {
            throw SharedResourceLoadException.UnsupportedSchemaVersion(
                BINGO_PATH,
                dto.schemaVersion,
                EXPECTED_SCHEMA_VERSION,
            )
        }
        if (dto.eligibleTrainScope != EXPECTED_BINGO_SCOPE) {
            throw SharedResourceLoadException.InvalidRuleData(
                "Unerwarteter Bingo-Scope '${dto.eligibleTrainScope}' (erwartet: '$EXPECTED_BINGO_SCOPE').",
            )
        }
        if (dto.incidents.isEmpty()) {
            throw SharedResourceLoadException.InvalidRuleData("Bingo-Katalog enthält keine Ereignisse.")
        }
        val seenIds = HashSet<String>(dto.incidents.size)
        for (incident in dto.incidents) {
            if (!seenIds.add(incident.id)) {
                throw SharedResourceLoadException.InvalidRuleData(
                    "Doppelte Bingo-Ereignis-ID '${incident.id}'.",
                )
            }
        }
    }

    private fun validateGamificationRules(dto: GamificationRulesDto) {
        if (dto.schemaVersion != EXPECTED_SCHEMA_VERSION) {
            throw SharedResourceLoadException.UnsupportedSchemaVersion(
                GAMIFICATION_PATH,
                dto.schemaVersion,
                EXPECTED_SCHEMA_VERSION,
            )
        }
        if (dto.spotting.pendingIdentificationPoints != 0) {
            throw SharedResourceLoadException.InvalidRuleData(
                "pendingIdentificationPoints muss 0 sein (gefunden: ${dto.spotting.pendingIdentificationPoints}).",
            )
        }
        if (dto.spotting.legacyUnlinkedFallbackPoints != 50) {
            throw SharedResourceLoadException.InvalidRuleData(
                "legacyUnlinkedFallbackPoints muss 50 sein (gefunden: ${dto.spotting.legacyUnlinkedFallbackPoints}).",
            )
        }
        if (dto.spotting.firstCatchMultiplier != 2) {
            throw SharedResourceLoadException.InvalidRuleData(
                "firstCatchMultiplier muss 2 sein (gefunden: ${dto.spotting.firstCatchMultiplier}).",
            )
        }
        if (dto.spotting.uniqueTzBonusPoints != 25) {
            throw SharedResourceLoadException.InvalidRuleData(
                "uniqueTzBonusPoints muss 25 sein (gefunden: ${dto.spotting.uniqueTzBonusPoints}).",
            )
        }
        if (dto.bingo.eligibleTrainScope != EXPECTED_BINGO_SCOPE) {
            throw SharedResourceLoadException.InvalidRuleData(
                "bingo.eligibleTrainScope muss '$EXPECTED_BINGO_SCOPE' sein.",
            )
        }
        if (dto.bingo.bingoBonusXP != 150) {
            throw SharedResourceLoadException.InvalidRuleData(
                "bingo.bingoBonusXP muss 150 sein (gefunden: ${dto.bingo.bingoBonusXP}).",
            )
        }
        if (dto.progression.ranks.isEmpty() || dto.achievements.isEmpty()) {
            throw SharedResourceLoadException.InvalidRuleData(
                "Ränge oder Achievements dürfen nicht leer sein.",
            )
        }
    }

    private fun validateDesignTokens(dto: DesignTokensDto) {
        if (dto.schemaVersion != EXPECTED_SCHEMA_VERSION) {
            throw SharedResourceLoadException.UnsupportedSchemaVersion(
                TOKENS_PATH,
                dto.schemaVersion,
                EXPECTED_SCHEMA_VERSION,
            )
        }
        val requiredAdaptive = listOf(
            "brandFill", "brandText", "success", "gold", "legendaryGlow",
            "uncommon", "rare", "warning", "canvas", "surface", "surfaceElevated",
            "tileBackground", "chipBackground", "progressTrack", "borderSubtle", "borderStrong",
        )
        for (key in requiredAdaptive) {
            val token = dto.colors.adaptive[key]
                ?: throw SharedResourceLoadException.InvalidDesignTokenData(
                    "Adaptiver Farb-Token '$key' fehlt.",
                )
            if (token.light.rgba.size != 4 || token.dark.rgba.size != 4) {
                throw SharedResourceLoadException.InvalidDesignTokenData(
                    "Adaptiver Farb-Token '$key' benötigt genau 4 RGBA-Komponenten.",
                )
            }
        }
        if (dto.colors.solid["signalRed"]?.rgba?.size != 4) {
            throw SharedResourceLoadException.InvalidDesignTokenData("Solid-Token 'signalRed' fehlt.")
        }
        val requiredGradients = listOf("brandHeroGradient", "legendaryBorderGradient", "cardPhotoScrim")
        for (key in requiredGradients) {
            val grad = dto.colors.gradients[key]
                ?: throw SharedResourceLoadException.InvalidDesignTokenData("Gradient '$key' fehlt.")
            if (grad.stops.size < 2) {
                throw SharedResourceLoadException.InvalidDesignTokenData(
                    "Gradient '$key' benötigt mindestens 2 Stops.",
                )
            }
        }
    }

    companion object {
        const val EXPECTED_SCHEMA_VERSION = 1
        const val CANONICAL_LEGACY_ID = "legacy_s_bahn_423_430"
        const val EXPECTED_BINGO_SCOPE = "ICE_IC_ONLY"

        const val TRAINS_PATH = "catalog/trains.json"
        const val PHOTOS_PATH = "catalog/photos.json"
        const val BINGO_PATH = "bingo/incidents.json"
        const val GAMIFICATION_PATH = "rules/gamification.json"
        const val TOKENS_PATH = "design/tokens.json"
        const val TRAIN_IMAGES_DIR = "assets/trains"
    }
}

data class ValidatedSharedBundle(
    val trainCatalog: TrainCatalogDto,
    val photoCatalog: PhotoCatalogDto,
    val bingoCatalog: BingoCatalogDto,
    val gamificationRules: GamificationRulesDto,
    val designTokens: DesignTokensDto,
)
