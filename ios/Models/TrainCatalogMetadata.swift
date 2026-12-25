import Foundation
import SwiftUI

/// Metadaten zu einem kuratierten Foto mit Erkennungsmerkmal und Lizenznachweis.
public struct TrainPhotoDetail: Identifiable, Hashable, Sendable {
    public let id: String
    public let assetName: String
    public let label: String
    public let characteristicDescription: String
    public let photographer: String
    public let license: String
    public let commonsUrl: String?

    public init(
        assetName: String,
        label: String,
        characteristicDescription: String,
        photographer: String,
        license: String,
        commonsUrl: String? = nil
    ) {
        self.id = assetName
        self.assetName = assetName
        self.label = label
        self.characteristicDescription = characteristicDescription
        self.photographer = photographer
        self.license = license
        self.commonsUrl = commonsUrl
    }
}

/// Visuelles Erkennungsmerkmal für den Spotter-Guide.
public struct SpotterFeature: Identifiable, Sendable {
    public let id: String
    public let icon: String
    public let title: String
    public let description: String

    public init(icon: String, title: String, description: String) {
        self.id = title
        self.icon = icon
        self.title = title
        self.description = description
    }
}

/// Altbestand-Platzhalter für zusammengelegte v2.0-Einträge (`legacy_s_bahn_423_430`).
public struct TrainLegacyPlaceholder: Identifiable, Sendable {
    public let id: String
    public let seriesCode: String
    public let commercialName: String
    public let displayTitle: String
    public let designation: String?
    public let rarity: RarityTier
    public let category: TrainCategory
    public let overviewDescription: String
    public let assetName: String
    public let maxSpeedKmH: Int?
    public let galleryAssetNames: [String]
    public let spotterFeatures: [SpotterFeature]

    public init(
        id: String,
        seriesCode: String,
        commercialName: String,
        displayTitle: String,
        designation: String?,
        rarity: RarityTier,
        category: TrainCategory,
        overviewDescription: String,
        assetName: String,
        maxSpeedKmH: Int?,
        galleryAssetNames: [String],
        spotterFeatures: [SpotterFeature]
    ) {
        self.id = id
        self.seriesCode = seriesCode
        self.commercialName = commercialName
        self.displayTitle = displayTitle
        self.designation = designation
        self.rarity = rarity
        self.category = category
        self.overviewDescription = overviewDescription
        self.assetName = assetName
        self.maxSpeedKmH = maxSpeedKmH
        self.galleryAssetNames = galleryAssetNames
        self.spotterFeatures = spotterFeatures
    }
}

/// Verbindlicher Katalog-Eintrag für TrainSammler (Quelle: `shared/catalog/trains.json`).
public struct TrainCatalogEntry: Identifiable, Sendable {
    public let id: String
    public let seriesCode: String
    public let commercialName: String
    public let displayTitle: String
    public let designation: String?
    public let rarity: RarityTier
    public let category: TrainCategory
    public let overviewDescription: String
    public let assetName: String
    public let maxSpeedKmH: Int?
    public let propulsion: PropulsionType
    public let isDieselMultipleUnit: Bool
    public let manufacturer: String
    public let builtFromYear: Int?
    public let regions: [String]
    public let operators: [String]
    public let searchKeywords: [String]
    public let galleryAssetNames: [String]
    public let spotterFeatures: [SpotterFeature]

    public init(
        id: String,
        seriesCode: String,
        commercialName: String,
        displayTitle: String? = nil,
        designation: String? = nil,
        rarity: RarityTier,
        category: TrainCategory,
        overviewDescription: String,
        assetName: String,
        maxSpeedKmH: Int? = nil,
        propulsion: PropulsionType,
        isDieselMultipleUnit: Bool = false,
        manufacturer: String,
        builtFromYear: Int? = nil,
        regions: [String],
        operators: [String],
        searchKeywords: [String],
        galleryAssetNames: [String],
        spotterFeatures: [SpotterFeature]
    ) {
        self.id = id
        self.seriesCode = seriesCode
        self.commercialName = commercialName
        self.displayTitle = displayTitle ?? commercialName
        self.designation = designation
        self.rarity = rarity
        self.category = category
        self.overviewDescription = overviewDescription
        self.assetName = assetName
        self.maxSpeedKmH = maxSpeedKmH
        self.propulsion = propulsion
        self.isDieselMultipleUnit = isDieselMultipleUnit
        self.manufacturer = manufacturer
        self.builtFromYear = builtFromYear
        self.regions = regions
        self.operators = operators
        self.searchKeywords = searchKeywords
        self.galleryAssetNames = galleryAssetNames
        self.spotterFeatures = spotterFeatures
    }
}

/// Zentraler Zugkatalog, Alt-ID-Mapping und Fotometadaten (geladen aus `SharedResourceLoader`).
public enum TrainCatalogData {
    // MARK: Cached DTOs & Validation

    private static let trainCatalogResult: Result<SharedResourceLoader.TrainCatalogDTO, Error> = {
        do {
            return .success(try SharedResourceLoader.loadTrainCatalog())
        } catch {
            return .failure(error)
        }
    }()

    private static let photoCatalogResult: Result<SharedResourceLoader.PhotoCatalogDTO, Error> = {
        do {
            return .success(try SharedResourceLoader.loadPhotoCatalog())
        } catch {
            return .failure(error)
        }
    }()

    /// Erster Lade- oder Validierungsfehler aus `TrainCatalog` / `PhotoCatalog` (nil = alles gültig).
    public static let validationError: Error? = {
        if case .failure(let error) = trainCatalogResult { return error }
        if case .failure(let error) = photoCatalogResult { return error }
        return nil
    }()

    /// Prüft beide Katalog-Assets strikt und wirft `CatalogLoadError`, bevor Datenbank-Schreibzugriffe erfolgen.
    @discardableResult
    public static func requireValidCatalog() throws -> SharedResourceLoader.TrainCatalogDTO {
        let trainDTO = try trainCatalogResult.get()
        _ = try photoCatalogResult.get()
        return trainDTO
    }

    // MARK: Public Catalog Accessors

    /// Alt-Katalog-ID für zusammengelegte Einträge vom Typ "BR 423 / 430" vor Version 2.1.
    public static let legacy423430CatalogID: String = {
        switch trainCatalogResult {
        case .success(let dto): return dto.legacy423430CatalogID
        case .failure: return SharedResourceLoader.canonicalLegacy423430ID
        }
    }()

    /// Metadaten des Altbestand-Platzhalters (`legacy_s_bahn_423_430`).
    public static let legacyPlaceholder: TrainLegacyPlaceholder = {
        guard case .success(let dto) = trainCatalogResult else {
            return TrainLegacyPlaceholder(
                id: SharedResourceLoader.canonicalLegacy423430ID,
                seriesCode: "BR 423 / 430",
                commercialName: "S-Bahn Triebzug (Altbestand)",
                displayTitle: "S-Bahn Triebzug (Altbestand)",
                designation: "BR 423 oder BR 430 – bitte zuordnen",
                rarity: .common,
                category: .sBahn,
                overviewDescription: "Altbestand-Eintrag aus einer früheren Version. Öffne deine Sichtungen, um sie eindeutig der Baureihe 423 oder 430 zuzuordnen.",
                assetName: "s_bahn_br423",
                maxSpeedKmH: 140,
                galleryAssetNames: [],
                spotterFeatures: []
            )
        }
        let legacy = dto.legacyPlaceholder
        return TrainLegacyPlaceholder(
            id: legacy.id,
            seriesCode: legacy.seriesCode,
            commercialName: legacy.commercialName,
            displayTitle: legacy.displayTitle,
            designation: legacy.designation,
            rarity: mapRarity(legacy.rarity),
            category: mapCategory(legacy.category),
            overviewDescription: legacy.overviewDescription,
            assetName: legacy.assetName,
            maxSpeedKmH: legacy.maxSpeedKmH,
            galleryAssetNames: legacy.galleryAssetNames,
            spotterFeatures: legacy.spotterFeatures.map {
                SpotterFeature(
                    icon: SharedIconResolver.spotterSymbol(for: $0.iconKey),
                    title: $0.title,
                    description: $0.description
                )
            }
        )
    }()

    /// Unveränderte Alt-Baureihencodes aus v2.0 -> stabile `catalogID`.
    public static let legacySeriesCodeToCatalogID: [String: String] = {
        guard case .success(let dto) = trainCatalogResult else { return [:] }
        return dto.legacySeriesCodeToCatalogID
    }()

    /// Alle aktiven Katalog-Einträge in kanonischer Reihenfolge.
    public static let entries: [TrainCatalogEntry] = {
        guard case .success(let dto) = trainCatalogResult else { return [] }
        return dto.trains.map { train in
            TrainCatalogEntry(
                id: train.catalogID,
                seriesCode: train.seriesCode,
                commercialName: train.commercialName,
                displayTitle: train.displayTitle,
                designation: train.designation,
                rarity: mapRarity(train.rarity),
                category: mapCategory(train.category),
                overviewDescription: train.overviewDescription,
                assetName: train.assetName,
                maxSpeedKmH: train.maxSpeedKmH,
                propulsion: mapPropulsion(train.propulsion),
                isDieselMultipleUnit: train.isDieselMultipleUnit,
                manufacturer: train.manufacturer,
                builtFromYear: train.builtFromYear,
                regions: train.regions,
                operators: train.operators,
                searchKeywords: train.searchKeywords,
                galleryAssetNames: train.galleryAssetNames,
                spotterFeatures: train.spotterFeatures.map {
                    SpotterFeature(
                        icon: SharedIconResolver.spotterSymbol(for: $0.iconKey),
                        title: $0.title,
                        description: $0.description
                    )
                }
            )
        }
    }()

    public static let entriesByID: [String: TrainCatalogEntry] = Dictionary(
        uniqueKeysWithValues: entries.map { ($0.id, $0) }
    )

    /// Globaler Katalog aller kuratierten Fotos mit Bildrechten & Merkmalen.
    public static let photoCatalog: [String: TrainPhotoDetail] = {
        guard case .success(let dto) = photoCatalogResult else { return [:] }
        var map: [String: TrainPhotoDetail] = [:]
        map.reserveCapacity(dto.photos.count)
        for photo in dto.photos {
            map[photo.assetName] = TrainPhotoDetail(
                assetName: photo.assetName,
                label: photo.label,
                characteristicDescription: photo.characteristicDescription,
                photographer: photo.photographer,
                license: photo.license,
                commonsUrl: photo.commonsUrl
            )
        }
        return map
    }()

    /// Kuratierte Bild-Fokuspunkte je Asset-Name (normiert 0...1).
    public static let photoFocalPoints: [String: (x: Double, y: Double)] = {
        guard case .success(let dto) = photoCatalogResult else { return [:] }
        var map: [String: (x: Double, y: Double)] = [:]
        map.reserveCapacity(dto.photos.count)
        for photo in dto.photos {
            map[photo.assetName] = (x: photo.focalPoint.x, y: photo.focalPoint.y)
        }
        return map
    }()

    public static let defaultFocalPoint: (x: Double, y: Double) = {
        guard case .success(let dto) = photoCatalogResult else { return (x: 0.5, y: 0.5) }
        return (x: dto.defaultFocalPoint.x, y: dto.defaultFocalPoint.y)
    }()

    /// SwiftUI-Fokuspunkt für ein Katalogbild (ohne JSON-Parsing pro Render).
    public static func focalPoint(for assetName: String) -> UnitPoint {
        if let point = photoFocalPoints[assetName] {
            return UnitPoint(x: point.x, y: point.y)
        }
        return UnitPoint(x: defaultFocalPoint.x, y: defaultFocalPoint.y)
    }

    // MARK: Enum Mappers

    private static func mapRarity(_ raw: String) -> RarityTier {
        switch raw {
        case "common": return .common
        case "uncommon": return .uncommon
        case "rare": return .rare
        case "legendary": return .legendary
        default: return .common
        }
    }

    private static func mapCategory(_ raw: String) -> TrainCategory {
        switch raw {
        case "high_speed": return .highSpeed
        case "regional": return .regional
        case "s_bahn": return .sBahn
        case "special": return .special
        default: return .regional
        }
    }

    private static func mapPropulsion(_ raw: String) -> PropulsionType {
        switch raw {
        case "electric": return .electric
        case "third_rail": return .thirdRail
        case "diesel": return .diesel
        case "battery": return .battery
        case "hydrogen": return .hydrogen
        case "dual_mode": return .dualMode
        default: return .electric
        }
    }
}
