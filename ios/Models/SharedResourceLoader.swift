import Foundation
import SwiftUI
#if canImport(UIKit)
import UIKit
#else
import AppKit
#endif

// MARK: - Load Errors

public enum CatalogLoadError: LocalizedError, Sendable {
    case missingAsset(name: String)
    case decodeFailed(name: String, underlying: String)
    case unsupportedSchemaVersion(name: String, found: Int, expected: Int)
    case emptyCatalog(name: String)
    case invalidLegacyID(expected: String, found: String)
    case legacyIDPresentInActiveTrains(id: String)
    case duplicateCatalogID(id: String)
    case duplicateAssetName(name: String)
    case invalidFocalPoint(assetName: String)
    case invalidReference(context: String, detail: String)
    case invalidRule(name: String, detail: String)
    case invalidDesignToken(name: String, detail: String)

    public var errorDescription: String? {
        switch self {
        case .missingAsset(let name):
            return "Shared-Asset „\(name)“ fehlt im Asset-Katalog."
        case .decodeFailed(let name, let underlying):
            return "Shared-Asset „\(name)“ konnte nicht decodiert werden: \(underlying)"
        case .unsupportedSchemaVersion(let name, let found, let expected):
            return "Shared-Asset „\(name)“ hat nicht unterstützte schemaVersion \(found) (erwartet: \(expected))."
        case .emptyCatalog(let name):
            return "Shared-Asset „\(name)“ enthält keine Einträge."
        case .invalidLegacyID(let expected, let found):
            return "Ungültige legacy423430CatalogID: „\(found)“ (erwartet: „\(expected)“)."
        case .legacyIDPresentInActiveTrains(let id):
            return "Altbestand-ID „\(id)“ darf nicht im aktiven Zugkatalog enthalten sein."
        case .duplicateCatalogID(let id):
            return "Doppelte catalogID im Zugkatalog: „\(id)“."
        case .duplicateAssetName(let name):
            return "Doppelter assetName im Fotokatalog: „\(name)“."
        case .invalidFocalPoint(let assetName):
            return "Ungültiger Fokuspunkt für Foto-Asset „\(assetName)“."
        case .invalidReference(let context, let detail):
            return "Ungültige Referenz in „\(context)“: \(detail)"
        case .invalidRule(let name, let detail):
            return "Ungültige Regelkonfiguration in „\(name)“: \(detail)"
        case .invalidDesignToken(let name, let detail):
            return "Ungültiges Design-Token in „\(name)“: \(detail)"
        }
    }
}

// MARK: - Shared Resource Loader

public enum SharedResourceLoader {
    public static let expectedSchemaVersion = 1
    public static let canonicalLegacy423430ID = "legacy_s_bahn_423_430"

    // MARK: Train Catalog DTOs

    public struct SpotterFeatureDTO: Decodable, Sendable {
        public let iconKey: String
        public let title: String
        public let description: String
    }

    public struct LegacyPlaceholderDTO: Decodable, Sendable {
        public let id: String
        public let seriesCode: String
        public let commercialName: String
        public let displayTitle: String
        public let designation: String?
        public let rarity: String
        public let category: String
        public let overviewDescription: String
        public let assetName: String
        public let maxSpeedKmH: Int?
        public let galleryAssetNames: [String]
        public let spotterFeatures: [SpotterFeatureDTO]
    }

    public struct TrainEntryDTO: Decodable, Sendable {
        public let catalogID: String
        public let seriesCode: String
        public let commercialName: String
        public let displayTitle: String
        public let designation: String?
        public let rarity: String
        public let category: String
        public let overviewDescription: String
        public let assetName: String
        public let maxSpeedKmH: Int?
        public let propulsion: String
        public let isDieselMultipleUnit: Bool
        public let manufacturer: String
        public let builtFromYear: Int?
        public let regions: [String]
        public let operators: [String]
        public let searchKeywords: [String]
        public let galleryAssetNames: [String]
        public let spotterFeatures: [SpotterFeatureDTO]
    }

    public struct TrainCatalogDTO: Decodable, Sendable {
        public let schemaVersion: Int
        public let catalogVersion: String
        public let legacy423430CatalogID: String
        public let legacyPlaceholder: LegacyPlaceholderDTO
        public let legacySeriesCodeToCatalogID: [String: String]
        public let trains: [TrainEntryDTO]
    }

    // MARK: Photo Catalog DTOs

    public struct FocalPointDTO: Decodable, Sendable {
        public let x: Double
        public let y: Double
    }

    public struct PhotoEntryDTO: Decodable, Sendable {
        public let assetName: String
        public let filename: String
        public let attributionSection: String
        public let isLegacyAsset: Bool
        public let label: String
        public let characteristicDescription: String
        public let photographer: String
        public let license: String
        public let licenseUrl: String
        public let commonsUrl: String
        public let focalPoint: FocalPointDTO
        public let sha256: String
    }

    public struct PhotoCatalogDTO: Decodable, Sendable {
        public let schemaVersion: Int
        public let defaultFocalPoint: FocalPointDTO
        public let allowedLicenses: [String: String]
        public let photos: [PhotoEntryDTO]
    }

    // MARK: Gamification Rules DTOs

    public struct RarityPointsDTO: Decodable, Sendable {
        public let common: Int
        public let uncommon: Int
        public let rare: Int
        public let legendary: Int

        public func points(for tier: RarityTier) -> Int {
            switch tier {
            case .common: return common
            case .uncommon: return uncommon
            case .rare: return rare
            case .legendary: return legendary
            }
        }
    }

    public struct SpottingRulesDTO: Decodable, Sendable {
        public let firstCatchMultiplier: Int
        public let uniqueTzBonusPoints: Int
        public let pendingIdentificationPoints: Int
        public let legacyUnlinkedFallbackPoints: Int
        public let rarityPoints: RarityPointsDTO
    }

    public struct RankRuleDTO: Decodable, Sendable {
        public let id: String
        public let title: String
        public let minScore: Int
        public let iconKey: String
    }

    public struct ProgressionRulesDTO: Decodable, Sendable {
        public let levelStepXP: Int
        public let minLevel: Int
        public let ranks: [RankRuleDTO]
    }

    public struct BingoQuotaPairDTO: Decodable, Sendable {
        public let realistic: [Int]
        public let chaos: [Int]
    }

    public struct BingoRarityXPDTO: Decodable, Sendable {
        public let everyday: Int
        public let common: Int
        public let uncommon: Int
        public let rare: Int
    }

    public struct BingoRulesDTO: Decodable, Sendable {
        public let eligibleTrainScope: String
        public let bingoBonusXP: Int
        public let recentBoardsHistoryCount: Int
        public let gridSizes: [Int]
        public let jokerPositionByGridSize: [String: Int]
        public let minDistinctThemesOffset: Int
        public let rarityXP: BingoRarityXPDTO
        public let quotas: [String: BingoQuotaPairDTO]
    }

    public struct AchievementRuleDTO: Decodable, Sendable {
        public let id: String
        public let title: String
        public let description: String
        public let iconKey: String
        public let colorKey: String
        public let metric: String
        public let targetValue: Int?
        public let dynamicTarget: String?
    }

    public struct GamificationRulesDTO: Decodable, Sendable {
        public let schemaVersion: Int
        public let spotting: SpottingRulesDTO
        public let progression: ProgressionRulesDTO
        public let bingo: BingoRulesDTO
        public let achievements: [AchievementRuleDTO]

        public func rank(forID id: String) -> RankRuleDTO? {
            progression.ranks.first { $0.id == id }
        }

        public func achievement(forID id: String) -> AchievementRuleDTO? {
            achievements.first { $0.id == id }
        }
    }

    // MARK: Design Tokens DTOs

    public struct ColorValueDTO: Decodable, Sendable {
        public let hex: String
        public let rgba: [Double]
    }

    public struct AdaptiveColorDTO: Decodable, Sendable {
        public let light: ColorValueDTO
        public let dark: ColorValueDTO
    }

    public struct GradientStopDTO: Decodable, Sendable {
        public let location: Double
        public let hex: String
        public let rgba: [Double]
    }

    public struct GradientDTO: Decodable, Sendable {
        public let startPoint: String
        public let endPoint: String
        public let stops: [GradientStopDTO]
    }

    public struct ShadowTokenDTO: Decodable, Sendable {
        public let light: ColorValueDTO
        public let dark: ColorValueDTO
        public let radius: Double
        public let y: Double
    }

    public struct SpringMotionDTO: Decodable, Sendable {
        public let response: Double
        public let dampingFraction: Double
    }

    public struct ColorsTokensDTO: Decodable, Sendable {
        public let adaptive: [String: AdaptiveColorDTO]
        public let solid: [String: ColorValueDTO]
        public let gradients: [String: GradientDTO]
        public let bingoRarity: [String: AdaptiveColorDTO]
    }

    public struct DesignTokensDTO: Decodable, Sendable {
        public let schemaVersion: Int
        public let colors: ColorsTokensDTO
        public let spacing: [String: Double]
        public let radius: [String: Double]
        public let shadow: [String: ShadowTokenDTO]
        public let motion: [String: SpringMotionDTO]
    }

    // MARK: Cached Results (decoded once)

    private static let cachedPhotoCatalogResult: Result<PhotoCatalogDTO, Error> = {
        do {
            let assetName = "PhotoCatalog"
            guard let data = NSDataAsset(name: assetName)?.data else {
                throw CatalogLoadError.missingAsset(name: assetName)
            }
            return .success(try decodePhotoCatalog(from: data))
        } catch {
            return .failure(error)
        }
    }()

    private static let cachedTrainCatalogResult: Result<TrainCatalogDTO, Error> = {
        do {
            let assetName = "TrainCatalog"
            guard let data = NSDataAsset(name: assetName)?.data else {
                throw CatalogLoadError.missingAsset(name: assetName)
            }
            let validAssets: Set<String>?
            let legacyAssets: Set<String>
            if case .success(let photos) = cachedPhotoCatalogResult {
                validAssets = Set(photos.photos.map(\.assetName))
                legacyAssets = Set(photos.photos.filter(\.isLegacyAsset).map(\.assetName))
            } else {
                validAssets = nil
                legacyAssets = []
            }
            return .success(
                try decodeTrainCatalog(
                    from: data,
                    validAssetNames: validAssets,
                    legacyAssetNames: legacyAssets
                )
            )
        } catch {
            return .failure(error)
        }
    }()

    private static let cachedGamificationRulesResult: Result<GamificationRulesDTO, Error> = {
        do {
            let assetName = "GamificationRules"
            guard let data = NSDataAsset(name: assetName)?.data else {
                throw CatalogLoadError.missingAsset(name: assetName)
            }
            return .success(try decodeGamificationRules(from: data))
        } catch {
            return .failure(error)
        }
    }()

    private static let cachedDesignTokensResult: Result<DesignTokensDTO, Error> = {
        do {
            let assetName = "DesignTokens"
            guard let data = NSDataAsset(name: assetName)?.data else {
                throw CatalogLoadError.missingAsset(name: assetName)
            }
            return .success(try decodeDesignTokens(from: data))
        } catch {
            return .failure(error)
        }
    }()

    // MARK: Public Loading & Validation API

    public static func loadTrainCatalog() throws -> TrainCatalogDTO {
        try cachedTrainCatalogResult.get()
    }

    public static func loadPhotoCatalog() throws -> PhotoCatalogDTO {
        try cachedPhotoCatalogResult.get()
    }

    public static func loadGamificationRules() throws -> GamificationRulesDTO {
        try cachedGamificationRulesResult.get()
    }

    public static func loadDesignTokens() throws -> DesignTokensDTO {
        try cachedDesignTokensResult.get()
    }

    /// Prüft alle fünf gebündelten Shared-Ressourcen strikt, bevor Datenbank-Schreibzugriffe erfolgen.
    public static func validateAllResources() throws {
        _ = try cachedPhotoCatalogResult.get()
        _ = try cachedTrainCatalogResult.get()
        _ = try cachedGamificationRulesResult.get()
        _ = try cachedDesignTokensResult.get()
        try BingoCatalog.validateBundledCatalog()
    }

    // MARK: Public Decoders & Validators (directly unit-testable)

    public static func decodeTrainCatalog(
        from data: Data,
        validAssetNames: Set<String>? = nil,
        legacyAssetNames: Set<String> = []
    ) throws -> TrainCatalogDTO {
        let assetName = "TrainCatalog"
        let dto: TrainCatalogDTO
        do {
            dto = try JSONDecoder().decode(TrainCatalogDTO.self, from: data)
        } catch {
            throw CatalogLoadError.decodeFailed(name: assetName, underlying: error.localizedDescription)
        }
        guard dto.schemaVersion == expectedSchemaVersion else {
            throw CatalogLoadError.unsupportedSchemaVersion(
                name: assetName,
                found: dto.schemaVersion,
                expected: expectedSchemaVersion
            )
        }
        guard dto.legacy423430CatalogID == canonicalLegacy423430ID,
              dto.legacyPlaceholder.id == canonicalLegacy423430ID else {
            throw CatalogLoadError.invalidLegacyID(
                expected: canonicalLegacy423430ID,
                found: dto.legacy423430CatalogID
            )
        }
        guard !dto.trains.isEmpty else {
            throw CatalogLoadError.emptyCatalog(name: assetName)
        }
        if let validAssetNames {
            if !validAssetNames.contains(dto.legacyPlaceholder.assetName) {
                throw CatalogLoadError.invalidReference(
                    context: "legacyPlaceholder",
                    detail: "assetName '\(dto.legacyPlaceholder.assetName)' fehlt in PhotoCatalog."
                )
            }
            for gName in dto.legacyPlaceholder.galleryAssetNames where !validAssetNames.contains(gName) {
                throw CatalogLoadError.invalidReference(
                    context: "legacyPlaceholder",
                    detail: "galleryAsset '\(gName)' fehlt in PhotoCatalog."
                )
            }
        }
        var seenIDs = Set<String>()
        for train in dto.trains {
            if train.catalogID == dto.legacy423430CatalogID {
                throw CatalogLoadError.legacyIDPresentInActiveTrains(id: train.catalogID)
            }
            if !seenIDs.insert(train.catalogID).inserted {
                throw CatalogLoadError.duplicateCatalogID(id: train.catalogID)
            }
            if train.assetName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                throw CatalogLoadError.invalidReference(
                    context: train.catalogID,
                    detail: "assetName darf nicht leer sein."
                )
            }
            if let validAssetNames {
                if !validAssetNames.contains(train.assetName) {
                    throw CatalogLoadError.invalidReference(
                        context: train.catalogID,
                        detail: "assetName '\(train.assetName)' fehlt in PhotoCatalog."
                    )
                }
                if legacyAssetNames.contains(train.assetName) {
                    throw CatalogLoadError.invalidReference(
                        context: train.catalogID,
                        detail: "Legacy-Asset '\(train.assetName)' darf nicht von aktivem Zug genutzt werden."
                    )
                }
                for gName in train.galleryAssetNames {
                    if !validAssetNames.contains(gName) {
                        throw CatalogLoadError.invalidReference(
                            context: train.catalogID,
                            detail: "galleryAsset '\(gName)' fehlt in PhotoCatalog."
                        )
                    }
                    if legacyAssetNames.contains(gName) {
                        throw CatalogLoadError.invalidReference(
                            context: train.catalogID,
                            detail: "Legacy-Asset '\(gName)' darf nicht in Galerie eines aktiven Zugs genutzt werden."
                        )
                    }
                }
            }
        }
        for (seriesCode, targetID) in dto.legacySeriesCodeToCatalogID where !seenIDs.contains(targetID) {
            throw CatalogLoadError.invalidReference(
                context: "legacySeriesCodeToCatalogID[\(seriesCode)]",
                detail: "Ziel-catalogID '\(targetID)' existiert nicht in aktiven Zügen."
            )
        }
        return dto
    }

    public static func decodePhotoCatalog(from data: Data) throws -> PhotoCatalogDTO {
        let assetName = "PhotoCatalog"
        let dto: PhotoCatalogDTO
        do {
            dto = try JSONDecoder().decode(PhotoCatalogDTO.self, from: data)
        } catch {
            throw CatalogLoadError.decodeFailed(name: assetName, underlying: error.localizedDescription)
        }
        guard dto.schemaVersion == expectedSchemaVersion else {
            throw CatalogLoadError.unsupportedSchemaVersion(
                name: assetName,
                found: dto.schemaVersion,
                expected: expectedSchemaVersion
            )
        }
        guard !dto.photos.isEmpty else {
            throw CatalogLoadError.emptyCatalog(name: assetName)
        }
        let dx = dto.defaultFocalPoint.x
        let dy = dto.defaultFocalPoint.y
        if !dx.isFinite || !dy.isFinite || !(0.0...1.0).contains(dx) || !(0.0...1.0).contains(dy) {
            throw CatalogLoadError.invalidFocalPoint(assetName: "defaultFocalPoint")
        }
        var seenAssets = Set<String>()
        for photo in dto.photos {
            if !seenAssets.insert(photo.assetName).inserted {
                throw CatalogLoadError.duplicateAssetName(name: photo.assetName)
            }
            let x = photo.focalPoint.x
            let y = photo.focalPoint.y
            if !x.isFinite || !y.isFinite || !(0.0...1.0).contains(x) || !(0.0...1.0).contains(y) {
                throw CatalogLoadError.invalidFocalPoint(assetName: photo.assetName)
            }
        }
        return dto
    }

    public static func decodeGamificationRules(from data: Data) throws -> GamificationRulesDTO {
        let assetName = "GamificationRules"
        let dto: GamificationRulesDTO
        do {
            dto = try JSONDecoder().decode(GamificationRulesDTO.self, from: data)
        } catch {
            throw CatalogLoadError.decodeFailed(name: assetName, underlying: error.localizedDescription)
        }
        guard dto.schemaVersion == expectedSchemaVersion else {
            throw CatalogLoadError.unsupportedSchemaVersion(
                name: assetName,
                found: dto.schemaVersion,
                expected: expectedSchemaVersion
            )
        }
        guard dto.spotting.firstCatchMultiplier >= 1 else {
            throw CatalogLoadError.invalidRule(name: assetName, detail: "firstCatchMultiplier muss >= 1 sein.")
        }
        guard dto.spotting.uniqueTzBonusPoints >= 0 else {
            throw CatalogLoadError.invalidRule(name: assetName, detail: "uniqueTzBonusPoints muss >= 0 sein.")
        }
        guard dto.progression.levelStepXP >= 1, dto.progression.minLevel >= 1 else {
            throw CatalogLoadError.invalidRule(name: assetName, detail: "levelStepXP und minLevel müssen >= 1 sein.")
        }
        let requiredRanks: Set<String> = ["beginner", "scout", "enthusiast", "master", "legend"]
        let rankIDs = Set(dto.progression.ranks.map(\.id))
        guard requiredRanks.isSubset(of: rankIDs) else {
            throw CatalogLoadError.invalidRule(name: assetName, detail: "Pflicht-Ränge fehlen in progression.ranks.")
        }
        var prevScore = -1
        for rank in dto.progression.ranks {
            if rank.minScore < prevScore {
                throw CatalogLoadError.invalidRule(name: assetName, detail: "progression.ranks ist nicht aufsteigend nach minScore sortiert.")
            }
            prevScore = rank.minScore
        }
        guard dto.bingo.eligibleTrainScope == "ICE_IC_ONLY" else {
            throw CatalogLoadError.invalidRule(name: assetName, detail: "bingo.eligibleTrainScope muss 'ICE_IC_ONLY' sein.")
        }
        for size in [3, 4, 5] {
            let key = "\(size)"
            guard let pair = dto.bingo.quotas[key] else {
                throw CatalogLoadError.invalidRule(name: assetName, detail: "bingo.quotas['\(key)'] fehlt.")
            }
            let expectedCells = size * size - (dto.bingo.jokerPositionByGridSize[key] != nil ? 1 : 0)
            for (modeName, values) in [("realistic", pair.realistic), ("chaos", pair.chaos)] {
                guard values.count == 4, values.allSatisfy({ $0 >= 0 }), values.reduce(0, +) == expectedCells else {
                    throw CatalogLoadError.invalidRule(
                        name: assetName,
                        detail: "bingo.quotas['\(key)'].\(modeName) muss 4 nicht-negative Werte mit Summe \(expectedCells) enthalten."
                    )
                }
            }
        }
        guard !dto.achievements.isEmpty else {
            throw CatalogLoadError.invalidRule(name: assetName, detail: "achievements darf nicht leer sein.")
        }
        var seenAchievementIDs = Set<String>()
        for ach in dto.achievements {
            if ach.id.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
                !seenAchievementIDs.insert(ach.id).inserted {
                throw CatalogLoadError.invalidRule(name: assetName, detail: "Leere oder doppelte Achievement-ID '\(ach.id)'.")
            }
            if ach.metric.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                throw CatalogLoadError.invalidRule(name: assetName, detail: "Leere metric bei Achievement '\(ach.id)'.")
            }
        }
        return dto
    }

    public static func decodeDesignTokens(from data: Data) throws -> DesignTokensDTO {
        let assetName = "DesignTokens"
        let dto: DesignTokensDTO
        do {
            dto = try JSONDecoder().decode(DesignTokensDTO.self, from: data)
        } catch {
            throw CatalogLoadError.decodeFailed(name: assetName, underlying: error.localizedDescription)
        }
        guard dto.schemaVersion == expectedSchemaVersion else {
            throw CatalogLoadError.unsupportedSchemaVersion(
                name: assetName,
                found: dto.schemaVersion,
                expected: expectedSchemaVersion
            )
        }
        guard !dto.colors.adaptive.isEmpty,
              !dto.colors.solid.isEmpty,
              !dto.colors.gradients.isEmpty,
              !dto.colors.bingoRarity.isEmpty,
              !dto.spacing.isEmpty,
              !dto.radius.isEmpty,
              !dto.shadow.isEmpty,
              !dto.motion.isEmpty else {
            throw CatalogLoadError.invalidDesignToken(name: assetName, detail: "Mindestens eine Pflicht-Token-Gruppe ist leer.")
        }
        func checkRGBA(_ rgba: [Double], token: String) throws {
            guard rgba.count == 4, rgba.allSatisfy({ $0.isFinite && (0.0...1.0).contains($0) }) else {
                throw CatalogLoadError.invalidDesignToken(name: assetName, detail: "Ungültiger RGBA-Wert bei '\(token)'.")
            }
        }
        for (key, value) in dto.colors.adaptive {
            try checkRGBA(value.light.rgba, token: "colors.adaptive.\(key).light")
            try checkRGBA(value.dark.rgba, token: "colors.adaptive.\(key).dark")
        }
        for (key, value) in dto.colors.solid {
            try checkRGBA(value.rgba, token: "colors.solid.\(key)")
        }
        for (key, value) in dto.colors.bingoRarity {
            try checkRGBA(value.light.rgba, token: "colors.bingoRarity.\(key).light")
            try checkRGBA(value.dark.rgba, token: "colors.bingoRarity.\(key).dark")
        }
        for (key, gradient) in dto.colors.gradients {
            guard !gradient.stops.isEmpty else {
                throw CatalogLoadError.invalidDesignToken(name: assetName, detail: "Leere stops bei gradient '\(key)'.")
            }
            for (idx, stop) in gradient.stops.enumerated() {
                try checkRGBA(stop.rgba, token: "colors.gradients.\(key).stops[\(idx)]")
            }
        }
        for (key, shadow) in dto.shadow {
            try checkRGBA(shadow.light.rgba, token: "shadow.\(key).light")
            try checkRGBA(shadow.dark.rgba, token: "shadow.\(key).dark")
        }
        return dto
    }

    #if DEBUG
    fileprivate static var isRunningInXcodePreviews: Bool {
        ProcessInfo.processInfo.environment["XCODE_RUNNING_FOR_PREVIEWS"] == "1"
    }

    /// Minimaler neutraler Platzhalter ausschließlich für Xcode Previews (ohne doppelte Fachregeln).
    fileprivate static let previewOnlyEmptyGamificationRules = GamificationRulesDTO(
        schemaVersion: expectedSchemaVersion,
        spotting: SpottingRulesDTO(
            firstCatchMultiplier: 1,
            uniqueTzBonusPoints: 0,
            pendingIdentificationPoints: 0,
            legacyUnlinkedFallbackPoints: 0,
            rarityPoints: RarityPointsDTO(common: 0, uncommon: 0, rare: 0, legendary: 0)
        ),
        progression: ProgressionRulesDTO(levelStepXP: 1000, minLevel: 1, ranks: []),
        bingo: BingoRulesDTO(
            eligibleTrainScope: "ICE_IC_ONLY",
            bingoBonusXP: 0,
            recentBoardsHistoryCount: 0,
            gridSizes: [3, 4, 5],
            jokerPositionByGridSize: ["5": 12],
            minDistinctThemesOffset: 1,
            rarityXP: BingoRarityXPDTO(everyday: 0, common: 0, uncommon: 0, rare: 0),
            quotas: [:]
        ),
        achievements: []
    )

    fileprivate static let previewOnlyEmptyDesignTokens = DesignTokensDTO(
        schemaVersion: expectedSchemaVersion,
        colors: ColorsTokensDTO(adaptive: [:], solid: [:], gradients: [:], bingoRarity: [:]),
        spacing: [:],
        radius: [:],
        shadow: [:],
        motion: [:]
    )
    #endif
}

// MARK: - Convenience Singletons

public enum SharedGamificationRules {
    public static let current: SharedResourceLoader.GamificationRulesDTO = {
        do {
            return try SharedResourceLoader.loadGamificationRules()
        } catch {
            #if DEBUG
            if SharedResourceLoader.isRunningInXcodePreviews {
                return SharedResourceLoader.previewOnlyEmptyGamificationRules
            }
            #endif
            preconditionFailure("Ungültige oder fehlende GamificationRules: \(error.localizedDescription)")
        }
    }()
}

public enum SharedDesignTokens {
    public static let current: SharedResourceLoader.DesignTokensDTO = {
        do {
            return try SharedResourceLoader.loadDesignTokens()
        } catch {
            #if DEBUG
            if SharedResourceLoader.isRunningInXcodePreviews {
                return SharedResourceLoader.previewOnlyEmptyDesignTokens
            }
            #endif
            preconditionFailure("Ungültige oder fehlende DesignTokens: \(error.localizedDescription)")
        }
    }()
}

// MARK: - Canonical Icon Resolver

public enum SharedIconResolver {
    /// Exaktes Mapping gemäß `shared/schemas/train.schema.json` (`x-sf-symbol-map`, 75 Keys).
    public static let spotterSymbolMap: [String: String] = [
        "aero_wind": "wind",
        "align_bottom": "arrow.down.to.line",
        "battery_block": "bolt.batteryblock.fill",
        "battery_full": "battery.100.bolt",
        "bed_double": "bed.double.fill",
        "bogie_pair_outline": "circle.grid.2x1",
        "bogie_pair_solid": "circle.grid.2x1.fill",
        "cab_window": "window.ceiling",
        "carriage_side": "car.side.fill",
        "check_verified": "checkmark.circle.fill",
        "circle_solid": "circle.fill",
        "color_palette": "paintpalette.fill",
        "couple_direction": "arrow.triangle.pull",
        "coupler_link": "link",
        "crown": "crown.fill",
        "diamond_solid": "diamond.fill",
        "diesel_engine": "engine.combustion",
        "door_open": "door.left.hand.open",
        "door_sliding_open": "door.sliding.left.hand.open",
        "door_split_double": "rectangle.portrait.split.2x1",
        "double_deck": "arrow.up.and.down",
        "electric_bolt": "bolt.fill",
        "electric_dual_system": "bolt.badge.a.fill",
        "end_to_end": "arrow.forward.to.line",
        "eye_view": "eye.fill",
        "face_smile": "face.smiling",
        "face_smile_filled": "face.smiling.inverse",
        "fast_accel": "hare.fill",
        "flag": "flag.fill",
        "flags_crossed": "flag.2.crossed",
        "front_grid": "square.grid.2x2",
        "gap_bridge": "rectangle.compress.vertical",
        "gears_testing": "gearshape.2.fill",
        "headlight_bulb": "lightbulb.fill",
        "headlight_led": "lightbulb.led.fill",
        "heritage_cycle": "clock.arrow.circlepath",
        "hybrid_deck": "arrow.up.arrow.down.square",
        "hydrogen_drop": "drop.fill",
        "leaf_efficiency": "leaf.fill",
        "led_strip": "light.strip.2",
        "length_measure_outline": "ruler",
        "length_measure_solid": "ruler.fill",
        "locomotive_box": "cube.fill",
        "locomotive_tunnel": "tram.tunnel.fill",
        "louvers_horizontal": "line.3.horizontal",
        "music_note": "music.note",
        "name_tag": "tag.fill",
        "network_multi_system": "network",
        "night_stars": "moon.stars.fill",
        "number_hash": "number",
        "oval_nose": "oval.fill",
        "paintbrush": "paintbrush.fill",
        "panorama_zoom": "arrow.up.left.and.down.right.magnifyingglass",
        "people_group": "person.3.fill",
        "people_two": "person.2.fill",
        "radio_waves": "antenna.radiowaves.left.and.right",
        "raised_roof": "building.2.crop.none",
        "roof_mounted": "arrow.up.to.line",
        "sensor_waveform": "waveform.path.ecg",
        "shield_half": "shield.lefthalf.filled",
        "sound_wave": "speaker.wave.3.fill",
        "sparkles": "sparkles",
        "speedometer": "speedometer",
        "split_wing_train": "scissors",
        "square_solid": "square.fill",
        "swiss_cross_square": "plus.square.fill",
        "third_rail_power": "bolt.horizontal.fill",
        "tilt_horizontal": "arrow.left.and.right",
        "train_solid": "tram.fill",
        "trapezoid_windows": "rectangle.on.rectangle.angled",
        "walk_boarding": "figure.walk",
        "warning": "exclamationmark.triangle.fill",
        "wheelchair_accessible": "figure.roll",
        "window_laser": "window.shade.closed",
        "windshield_curved": "windshield.front.and.heat.waves"
    ]

    /// Exaktes Mapping gemäß `shared/schemas/bingo.schema.json` (`x-sf-symbol-map`, 8 Keys).
    public static let bingoSymbolMap: [String: String] = [
        "announcement": "speaker.wave.2",
        "bistro": "cup.and.saucer",
        "luggage": "suitcase",
        "observation": "binoculars",
        "passengers": "person.2",
        "tech": "gearshape",
        "time": "clock",
        "train": "tram"
    ]

    /// Exaktes Mapping gemäß `shared/schemas/gamification.schema.json` (`x-sf-symbol-map`, 17 Keys).
    public static let gamificationSymbolMap: [String: String] = [
        "battery_block": "bolt.batteryblock.fill",
        "binoculars": "binoculars.fill",
        "camera_aperture": "camera.aperture",
        "crown": "crown.fill",
        "electric_circle": "bolt.horizontal.circle.fill",
        "fuel_pump": "fuelpump.fill",
        "location_pin": "mappin.and.ellipse",
        "map": "map.fill",
        "number_badge": "number.square.fill",
        "s_bahn_circle": "s.circle.fill",
        "star_circle": "star.circle.fill",
        "ticket": "ticket.fill",
        "train_circle": "tram.circle.fill",
        "train_solid": "tram.fill",
        "trophy": "trophy.fill",
        "verified_seal": "checkmark.seal.fill",
        "walk_boarding": "figure.walk"
    ]

    public static func spotterSymbol(for iconKey: String) -> String {
        spotterSymbolMap[iconKey] ?? "tram.fill"
    }

    public static func bingoSymbol(for iconKey: String) -> String {
        bingoSymbolMap[iconKey] ?? "tram"
    }

    public static func gamificationSymbol(for iconKey: String) -> String {
        gamificationSymbolMap[iconKey] ?? "tram.fill"
    }
}

// MARK: - Canonical Color Resolver

public enum SharedColorResolver {
    public static func color(for colorKey: String) -> Color {
        switch colorKey {
        case "blue": return .blue
        case "teal": return .teal
        case "red": return .red
        case "green": return .green
        case "orange": return .orange
        case "purple": return .purple
        case "indigo": return .indigo
        case "yellow": return .yellow
        case "mint": return .mint
        case "brown": return .brown
        case "cyan": return .cyan
        default: return .blue
        }
    }
}
