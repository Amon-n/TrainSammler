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
    case invalidFocalPoint(assetName: String)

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
        case .invalidFocalPoint(let assetName):
            return "Ungültiger Fokuspunkt für Foto-Asset „\(assetName)“."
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

    private static let cachedTrainCatalogResult: Result<TrainCatalogDTO, Error> = {
        do {
            return .success(try decodeTrainCatalog())
        } catch {
            return .failure(error)
        }
    }()

    private static let cachedPhotoCatalogResult: Result<PhotoCatalogDTO, Error> = {
        do {
            return .success(try decodePhotoCatalog())
        } catch {
            return .failure(error)
        }
    }()

    private static let cachedGamificationRules: GamificationRulesDTO = {
        guard let data = NSDataAsset(name: "GamificationRules")?.data,
              let decoded = try? JSONDecoder().decode(GamificationRulesDTO.self, from: data),
              decoded.schemaVersion == expectedSchemaVersion else {
            return fallbackGamificationRules
        }
        return decoded
    }()

    private static let cachedDesignTokens: DesignTokensDTO = {
        guard let data = NSDataAsset(name: "DesignTokens")?.data,
              let decoded = try? JSONDecoder().decode(DesignTokensDTO.self, from: data),
              decoded.schemaVersion == expectedSchemaVersion else {
            return fallbackDesignTokens
        }
        return decoded
    }()

    // MARK: Public Loading API

    public static func loadTrainCatalog() throws -> TrainCatalogDTO {
        try cachedTrainCatalogResult.get()
    }

    public static func loadPhotoCatalog() throws -> PhotoCatalogDTO {
        try cachedPhotoCatalogResult.get()
    }

    public static func loadGamificationRules() -> GamificationRulesDTO {
        cachedGamificationRules
    }

    public static func loadDesignTokens() -> DesignTokensDTO {
        cachedDesignTokens
    }

    // MARK: Private Decoders & Validation

    private static func decodeTrainCatalog() throws -> TrainCatalogDTO {
        let assetName = "TrainCatalog"
        guard let data = NSDataAsset(name: assetName)?.data else {
            throw CatalogLoadError.missingAsset(name: assetName)
        }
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
        var seenIDs = Set<String>()
        for train in dto.trains {
            if train.catalogID == dto.legacy423430CatalogID {
                throw CatalogLoadError.legacyIDPresentInActiveTrains(id: train.catalogID)
            }
            if !seenIDs.insert(train.catalogID).inserted {
                throw CatalogLoadError.duplicateCatalogID(id: train.catalogID)
            }
        }
        return dto
    }

    private static func decodePhotoCatalog() throws -> PhotoCatalogDTO {
        let assetName = "PhotoCatalog"
        guard let data = NSDataAsset(name: assetName)?.data else {
            throw CatalogLoadError.missingAsset(name: assetName)
        }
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
        for photo in dto.photos {
            let x = photo.focalPoint.x
            let y = photo.focalPoint.y
            if !(0.0...1.0).contains(x) || !(0.0...1.0).contains(y) {
                throw CatalogLoadError.invalidFocalPoint(assetName: photo.assetName)
            }
        }
        return dto
    }

    // MARK: Preview-only compile-time fallbacks (exact v2.1 parity)

    private static let fallbackGamificationRules = GamificationRulesDTO(
        schemaVersion: 1,
        spotting: SpottingRulesDTO(
            firstCatchMultiplier: 2,
            uniqueTzBonusPoints: 25,
            pendingIdentificationPoints: 0,
            legacyUnlinkedFallbackPoints: 50,
            rarityPoints: RarityPointsDTO(common: 100, uncommon: 250, rare: 500, legendary: 1500)
        ),
        progression: ProgressionRulesDTO(
            levelStepXP: 1000,
            minLevel: 1,
            ranks: [
                RankRuleDTO(id: "beginner", title: "Bahnsteig-Neuling", minScore: 0, iconKey: "walk_boarding"),
                RankRuleDTO(id: "scout", title: "Gleis-Scout", minScore: 500, iconKey: "binoculars"),
                RankRuleDTO(id: "enthusiast", title: "Zug-Enthusiast", minScore: 1500, iconKey: "train_solid"),
                RankRuleDTO(id: "master", title: "Hauptbahnhof-Meister", minScore: 3000, iconKey: "star_circle"),
                RankRuleDTO(id: "legend", title: "ICE-Legende", minScore: 6000, iconKey: "crown")
            ]
        ),
        bingo: BingoRulesDTO(
            eligibleTrainScope: "ICE_IC_ONLY",
            bingoBonusXP: 150,
            recentBoardsHistoryCount: 3,
            gridSizes: [3, 4, 5],
            jokerPositionByGridSize: ["5": 12],
            minDistinctThemesOffset: 1,
            rarityXP: BingoRarityXPDTO(everyday: 15, common: 25, uncommon: 45, rare: 90),
            quotas: [
                "3": BingoQuotaPairDTO(realistic: [3, 3, 2, 1], chaos: [2, 3, 3, 1]),
                "4": BingoQuotaPairDTO(realistic: [6, 6, 3, 1], chaos: [4, 6, 4, 2]),
                "5": BingoQuotaPairDTO(realistic: [8, 9, 5, 2], chaos: [6, 8, 7, 3])
            ]
        ),
        achievements: [
            AchievementRuleDTO(id: "first_spot", title: "Erster Halt", description: "Erste Zugsichtung erfasst", iconKey: "train_solid", colorKey: "blue", metric: "total_spottings", targetValue: 1, dynamicTarget: nil),
            AchievementRuleDTO(id: "tz_hunter", title: "Triebzug-Jäger", description: "5 verschiedene Tz-Nummern", iconKey: "number_badge", colorKey: "teal", metric: "unique_tz_count", targetValue: 5, dynamicTarget: nil),
            AchievementRuleDTO(id: "ice_expert", title: "Fernverkehrs-Profi", description: "5 Fernverkehrs-Baureihen", iconKey: "electric_circle", colorKey: "red", metric: "spotted_high_speed_models", targetValue: 5, dynamicTarget: nil),
            AchievementRuleDTO(id: "regio_commuter", title: "Regio-Pendler", description: "5 Nahverkehrs-Baureihen", iconKey: "map", colorKey: "green", metric: "spotted_local_transit_models_with_legacy_423_430", targetValue: 5, dynamicTarget: nil),
            AchievementRuleDTO(id: "special_luck", title: "Sonderzug-Glück", description: "Legendären Zug gesichtet", iconKey: "crown", colorKey: "orange", metric: "spotted_legendary_models", targetValue: 1, dynamicTarget: nil),
            AchievementRuleDTO(id: "photo_spotter", title: "Foto-Spotter", description: "5 Sichtungen mit eigenem Foto", iconKey: "camera_aperture", colorKey: "purple", metric: "photo_spottings", targetValue: 5, dynamicTarget: nil),
            AchievementRuleDTO(id: "station_hopper", title: "Bahnhofs-Hopper", description: "5 verschiedene Orte besucht", iconKey: "location_pin", colorKey: "indigo", metric: "unique_locations", targetValue: 5, dynamicTarget: nil),
            AchievementRuleDTO(id: "bingo_champ", title: "Bingo-Champion", description: "Ein DB-Bingo gewonnen", iconKey: "trophy", colorKey: "yellow", metric: "achieved_bingos", targetValue: 1, dynamicTarget: nil),
            AchievementRuleDTO(id: "pendler", title: "Pendler", description: "10 Nahverkehrssichtungen erfasst", iconKey: "ticket", colorKey: "green", metric: "local_transit_spottings", targetValue: 10, dynamicTarget: nil),
            AchievementRuleDTO(id: "deutschlandticket_ultra", title: "Deutschlandticket-Ultra", description: "50 Nahverkehrssichtungen erfasst", iconKey: "train_circle", colorKey: "mint", metric: "local_transit_spottings", targetValue: 50, dynamicTarget: nil),
            AchievementRuleDTO(id: "grossstadtkind", title: "Großstadtkind", description: "3 verschiedene S-Bahn-Baureihen", iconKey: "s_bahn_circle", colorKey: "teal", metric: "spotted_s_bahn_models", targetValue: 3, dynamicTarget: nil),
            AchievementRuleDTO(id: "auf_dem_land", title: "Auf dem Land", description: "3 verschiedene Dieseltriebwagen", iconKey: "fuel_pump", colorKey: "brown", metric: "spotted_diesel_multiple_unit_models", targetValue: 3, dynamicTarget: nil),
            AchievementRuleDTO(id: "zukunft_der_schiene", title: "Zukunft der Schiene", description: "Batterie- oder Wasserstoffzug gesichtet", iconKey: "battery_block", colorKey: "cyan", metric: "spotted_alternative_clean_propulsion_models", targetValue: 1, dynamicTarget: nil),
            AchievementRuleDTO(id: "nahverkehrsexperte", title: "Nahverkehrsexperte", description: "Alle Regionalverkehr-Einträge gesichtet", iconKey: "verified_seal", colorKey: "green", metric: "spotted_regional_models", targetValue: nil, dynamicTarget: "active_regional_count")
        ]
    )

    private static let fallbackDesignTokens = DesignTokensDTO(
        schemaVersion: 1,
        colors: ColorsTokensDTO(
            adaptive: [:],
            solid: [:],
            gradients: [:],
            bingoRarity: [:]
        ),
        spacing: ["xxs": 4, "xs": 8, "sm": 12, "md": 16, "lg": 20, "xl": 24, "xxl": 32],
        radius: ["chip": 10, "tile": 12, "card": 16, "hero": 20, "modal": 24],
        shadow: [:],
        motion: [
            "snappy": SpringMotionDTO(response: 0.30, dampingFraction: 0.84),
            "gentle": SpringMotionDTO(response: 0.44, dampingFraction: 0.86)
        ]
    )
}

// MARK: - Convenience Singletons

public enum SharedGamificationRules {
    public static let current: SharedResourceLoader.GamificationRulesDTO = SharedResourceLoader.loadGamificationRules()
}

public enum SharedDesignTokens {
    public static let current: SharedResourceLoader.DesignTokensDTO = SharedResourceLoader.loadDesignTokens()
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
