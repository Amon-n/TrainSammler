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
        validateFocalPoint(dto.defaultFocalPoint, "defaultFocalPoint")
        val seenAssets = HashSet<String>(dto.photos.size)
        for (photo in dto.photos) {
            if (!seenAssets.add(photo.assetName)) {
                throw SharedResourceLoadException.InvalidCatalogData(
                    "Doppelter assetName '${photo.assetName}'.",
                )
            }
            validateFocalPoint(photo.focalPoint, photo.assetName)
            if (photo.license !in dto.allowedLicenses) {
                throw SharedResourceLoadException.InvalidCatalogData(
                    "Nicht zugelassene Lizenz '${photo.license}' bei '${photo.assetName}'.",
                )
            }
        }
    }

    private fun validateFocalPoint(focalPoint: FocalPointDto, label: String) {
        if (!focalPoint.x.isFinite() || focalPoint.x !in 0.0..1.0 ||
            !focalPoint.y.isFinite() || focalPoint.y !in 0.0..1.0
        ) {
            throw SharedResourceLoadException.InvalidCatalogData(
                "Ungültiger focalPoint für '$label'.",
            )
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
        if (photosByName != null) {
            val legacyRefs = listOf(dto.legacyPlaceholder.assetName) + dto.legacyPlaceholder.galleryAssetNames
            for (ref in legacyRefs) {
                if (ref !in photosByName) {
                    throw SharedResourceLoadException.InvalidCatalogData(
                        "Fehlende Foto-Referenz '$ref' in legacyPlaceholder.",
                    )
                }
            }
        }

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
            if (train.assetName.isBlank()) {
                throw SharedResourceLoadException.InvalidCatalogData(
                    "Leerer assetName bei Zug '${train.catalogId}'.",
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

        for ((seriesCode, targetId) in dto.legacySeriesCodeToCatalogId) {
            if (targetId !in seenCatalogIds) {
                throw SharedResourceLoadException.InvalidCatalogData(
                    "legacySeriesCodeToCatalogID['$seriesCode'] verweist auf unbekannte catalogID '$targetId'.",
                )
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
        if (dto.progression.levelStepXP < 1 || dto.progression.minLevel < 1) {
            throw SharedResourceLoadException.InvalidRuleData(
                "levelStepXP und minLevel müssen >= 1 sein.",
            )
        }
        val requiredRanks = setOf("beginner", "scout", "enthusiast", "master", "legend")
        val rankIds = dto.progression.ranks.map { it.id }.toSet()
        if (!rankIds.containsAll(requiredRanks)) {
            throw SharedResourceLoadException.InvalidRuleData(
                "Pflicht-Ränge fehlen in progression.ranks.",
            )
        }
        var prevScore = -1
        for (rank in dto.progression.ranks) {
            if (rank.minScore < prevScore) {
                throw SharedResourceLoadException.InvalidRuleData(
                    "progression.ranks ist nicht aufsteigend nach minScore sortiert.",
                )
            }
            prevScore = rank.minScore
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
        for (size in listOf(3, 4, 5)) {
            val key = size.toString()
            val pair = dto.bingo.quotas[key]
                ?: throw SharedResourceLoadException.InvalidRuleData(
                    "bingo.quotas['$key'] fehlt.",
                )
            val expectedCells = size * size - (if (dto.bingo.jokerPositionByGridSize[key] != null) 1 else 0)
            for ((modeName, values) in listOf("realistic" to pair.realistic, "chaos" to pair.chaos)) {
                if (values.size != 4 || values.any { it < 0 } || values.sum() != expectedCells) {
                    throw SharedResourceLoadException.InvalidRuleData(
                        "bingo.quotas['$key'].$modeName muss 4 nicht-negative Werte mit Summe $expectedCells enthalten.",
                    )
                }
            }
        }
        if (dto.achievements.isEmpty()) {
            throw SharedResourceLoadException.InvalidRuleData(
                "Achievements dürfen nicht leer sein.",
            )
        }
        val seenAchievementIds = HashSet<String>(dto.achievements.size)
        for (ach in dto.achievements) {
            if (ach.id.isBlank() || !seenAchievementIds.add(ach.id)) {
                throw SharedResourceLoadException.InvalidRuleData(
                    "Leere oder doppelte Achievement-ID '${ach.id}'.",
                )
            }
            if (ach.metric.isBlank()) {
                throw SharedResourceLoadException.InvalidRuleData(
                    "Leere metric bei Achievement '${ach.id}'.",
                )
            }
        }
    }

    private fun validateRgba(rgba: List<Double>, token: String) {
        if (rgba.size != 4 || rgba.any { !it.isFinite() || it !in 0.0..1.0 }) {
            throw SharedResourceLoadException.InvalidDesignTokenData(
                "Token '$token' benötigt genau 4 finite RGBA-Komponenten in [0.0, 1.0].",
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
        if (dto.colors.bingoRarity.isEmpty() ||
            dto.spacing.isEmpty() ||
            dto.radius.isEmpty() ||
            dto.shadow.isEmpty() ||
            dto.motion.isEmpty()
        ) {
            throw SharedResourceLoadException.InvalidDesignTokenData(
                "Mindestens eine Pflicht-Token-Gruppe ist leer.",
            )
        }
        val requiredAdaptive = listOf(
            "brandFill", "brandText", "success", "gold", "legendaryGlow",
            "uncommon", "rare", "warning", "canvas", "surface", "surfaceElevated",
            "tileBackground", "chipBackground", "progressTrack", "borderSubtle", "borderStrong",
        )
        for (key in requiredAdaptive) {
            if (key !in dto.colors.adaptive) {
                throw SharedResourceLoadException.InvalidDesignTokenData(
                    "Adaptiver Farb-Token '$key' fehlt.",
                )
            }
        }
        for ((key, token) in dto.colors.adaptive) {
            validateRgba(token.light.rgba, "colors.adaptive.$key.light")
            validateRgba(token.dark.rgba, "colors.adaptive.$key.dark")
        }
        val requiredSolid = listOf("signalRed", "successFill", "goldFill", "warningFill")
        for (key in requiredSolid) {
            if (key !in dto.colors.solid) {
                throw SharedResourceLoadException.InvalidDesignTokenData(
                    "Solid-Token '$key' fehlt.",
                )
            }
        }
        for ((key, token) in dto.colors.solid) {
            validateRgba(token.rgba, "colors.solid.$key")
        }
        for ((key, token) in dto.colors.bingoRarity) {
            validateRgba(token.light.rgba, "colors.bingoRarity.$key.light")
            validateRgba(token.dark.rgba, "colors.bingoRarity.$key.dark")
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
        for ((key, grad) in dto.colors.gradients) {
            if (grad.stops.isEmpty()) {
                throw SharedResourceLoadException.InvalidDesignTokenData(
                    "Leere Stops bei Gradient '$key'.",
                )
            }
            grad.stops.forEachIndexed { idx, stop ->
                validateRgba(stop.rgba, "colors.gradients.$key.stops[$idx]")
            }
        }
        for ((key, shadow) in dto.shadow) {
            validateRgba(shadow.light.rgba, "shadow.$key.light")
            validateRgba(shadow.dark.rgba, "shadow.$key.dark")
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
