import Foundation
import SwiftData

@Model
public final class TrainModel: Identifiable {
    public var id: UUID
    public var seriesCode: String            // z.B. "BR 408"
    public var commercialName: String         // z.B. "ICE 3neo"
    public var designation: String?          // z.B. "Rheinland" (Taufname / Sub-Variante)
    public var rarity: RarityTier
    public var category: TrainCategory
    public var overviewDescription: String
    public var assetName: String             // Name des Bildassets oder SF Symbols
    public var maxSpeedKmH: Int?             // z.B. 320

    // Version 2.1 Erweiterungen (Inline-Defaults zwingend für SwiftData Lightweight Migration)
    public var catalogID: String = ""
    public var isLegacyEntry: Bool = false
    public var customCoverSpottingID: UUID? = nil
    
    // 1-zu-N Beziehung: Ein Zugtyp kann mehrfach gesichtet werden
    @Relationship(deleteRule: .cascade, inverse: \SpottedTrain.trainModel)
    public var spottings: [SpottedTrain] = []
    
    public init(
        id: UUID = UUID(),
        seriesCode: String,
        commercialName: String,
        designation: String? = nil,
        rarity: RarityTier = .common,
        category: TrainCategory = .highSpeed,
        overviewDescription: String = "",
        assetName: String = "tram.fill",
        maxSpeedKmH: Int? = nil,
        catalogID: String = "",
        isLegacyEntry: Bool = false,
        customCoverSpottingID: UUID? = nil
    ) {
        self.id = id
        self.seriesCode = seriesCode
        self.commercialName = commercialName
        self.designation = designation
        self.rarity = rarity
        self.category = category
        self.overviewDescription = overviewDescription
        self.assetName = assetName
        self.maxSpeedKmH = maxSpeedKmH
        self.catalogID = catalogID
        self.isLegacyEntry = isLegacyEntry
        self.customCoverSpottingID = customCoverSpottingID
    }
    
    // Convenience: Wurde dieses Modell jemals gespottet?
    public var isSpotted: Bool {
        !spottings.isEmpty
    }
    
    public var spotCount: Int {
        spottings.count
    }

    /// Stabile Katalog-ID; fällt bei v2.0-Alteinträgen auf das Legacy-Mapping zurück.
    public var resolvedCatalogID: String {
        if !catalogID.isEmpty {
            return catalogID
        }
        if seriesCode == "BR 423 / 430" {
            return TrainCatalogData.legacy423430CatalogID
        }
        if let mapped = TrainCatalogData.legacySeriesCodeToCatalogID[seriesCode] {
            return mapped
        }
        return seriesCode
    }

    /// Statische Katalog-Metadaten (Regionen, Betreiber, Antrieb, Hersteller, Baujahr).
    public var catalogEntry: TrainCatalogEntry? {
        TrainCatalogData.entriesByID[resolvedCatalogID]
    }

    /// Gibt die gewählte Titelbild-Sichtung zurück, sofern sie noch zu diesem Zug gehört und ein Foto besitzt.
    public var customCoverSpotting: SpottedTrain? {
        guard let customCoverSpottingID else { return nil }
        return spottings.first { $0.id == customCoverSpottingID && $0.photoData != nil }
    }

    public var hasCustomCover: Bool {
        customCoverSpotting != nil
    }

    /// Alle eigenen Foto-Sichtungen dieses Zuges (neueste zuerst).
    public var userPhotoSpottings: [SpottedTrain] {
        spottings
            .filter { $0.photoData != nil }
            .sorted { $0.spottedAt > $1.spottedAt }
    }

    public var propulsion: PropulsionType? {
        catalogEntry?.propulsion
    }

    public var isDieselMultipleUnit: Bool {
        catalogEntry?.isDieselMultipleUnit ?? false
    }

    public var manufacturer: String? {
        catalogEntry?.manufacturer
    }

    public var builtFromYear: Int? {
        catalogEntry?.builtFromYear
    }

    public var regions: [String] {
        catalogEntry?.regions ?? []
    }

    public var operators: [String] {
        catalogEntry?.operators ?? []
    }

    public var searchKeywords: [String] {
        catalogEntry?.searchKeywords ?? []
    }

    /// Tokenisierte AND-Suche über Baureihe, Namen, Regionen, Betreiber, Schlagwörter, Antrieb, Hersteller und Kategorie.
    public func matches(searchQuery: String) -> Bool {
        let locale = Locale(identifier: "de_DE")
        let tokens = searchQuery
            .split(whereSeparator: { $0.isWhitespace })
            .map { String($0).folding(options: [.caseInsensitive, .diacriticInsensitive], locale: locale) }
            .filter { !$0.isEmpty }

        guard !tokens.isEmpty else { return true }

        var parts: [String] = [
            seriesCode,
            commercialName,
            category.displayName,
            category.shortLabel
        ]
        if let designation {
            parts.append(designation)
        }
        if let entry = catalogEntry {
            parts.append(contentsOf: entry.regions)
            parts.append(contentsOf: entry.operators)
            parts.append(contentsOf: entry.searchKeywords)
            parts.append(entry.propulsion.rawValue)
            parts.append(entry.propulsion.shortLabel)
            parts.append(entry.manufacturer)
        }

        let haystack = parts
            .joined(separator: " ")
            .folding(options: [.caseInsensitive, .diacriticInsensitive], locale: locale)

        return tokens.allSatisfy { haystack.contains($0) }
    }
}
