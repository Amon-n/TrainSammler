import Foundation
import SwiftUI
#if canImport(UIKit)
import UIKit
#else
import AppKit
#endif

// MARK: - Internal Self-Contained Bingo Rules Loader (no dependency on SharedResourceLoader)

private struct BingoRulesEnvelope: Decodable, Sendable {
    let schemaVersion: Int
    let bingo: BingoRulesConfig
}

private struct BingoRulesConfig: Decodable, Sendable {
    struct RarityXP: Decodable, Sendable {
        let everyday: Int
        let common: Int
        let uncommon: Int
        let rare: Int
    }

    struct QuotaPair: Decodable, Sendable {
        let realistic: [Int]
        let chaos: [Int]
    }

    let eligibleTrainScope: String
    let bingoBonusXP: Int
    let recentBoardsHistoryCount: Int
    let gridSizes: [Int]
    let jokerPositionByGridSize: [String: Int]
    let minDistinctThemesOffset: Int
    let rarityXP: RarityXP
    let quotas: [String: QuotaPair]

    static let fallback = BingoRulesConfig(
        eligibleTrainScope: "ICE_IC_ONLY",
        bingoBonusXP: 150,
        recentBoardsHistoryCount: 3,
        gridSizes: [3, 4, 5],
        jokerPositionByGridSize: ["5": 12],
        minDistinctThemesOffset: 1,
        rarityXP: RarityXP(everyday: 15, common: 25, uncommon: 45, rare: 90),
        quotas: [
            "3": QuotaPair(realistic: [3, 3, 2, 1], chaos: [2, 3, 3, 1]),
            "4": QuotaPair(realistic: [6, 6, 3, 1], chaos: [4, 6, 4, 2]),
            "5": QuotaPair(realistic: [8, 9, 5, 2], chaos: [6, 8, 7, 3])
        ]
    )

    private static var configuredRules: BingoRulesConfig?

    static func decode(from data: Data) throws -> BingoRulesConfig {
        let envelope = try JSONDecoder().decode(BingoRulesEnvelope.self, from: data)
        guard envelope.schemaVersion == BingoCatalog.expectedSchemaVersion else {
            throw BingoCatalogError.unsupportedSchemaVersion(
                found: envelope.schemaVersion,
                expected: BingoCatalog.expectedSchemaVersion
            )
        }
        guard envelope.bingo.eligibleTrainScope == BingoCatalog.expectedTrainScope else {
            throw BingoCatalogError.invalidEligibleTrainScope(
                found: envelope.bingo.eligibleTrainScope,
                expected: BingoCatalog.expectedTrainScope
            )
        }
        return envelope.bingo
    }

    static func configure(from data: Data) throws {
        configuredRules = try decode(from: data)
    }

    static var current: BingoRulesConfig {
        if let configuredRules {
            return configuredRules
        }
        guard let data = NSDataAsset(name: "GamificationRules")?.data else {
            // Standalone CLI (e.g. swiftc bingo-check without .xcassets bundle) uses configure(from:).
            return fallback
        }
        do {
            let decoded = try decode(from: data)
            configuredRules = decoded
            return decoded
        } catch {
            preconditionFailure("Ungültige GamificationRules für DB-Bingo: \(error)")
        }
    }
}

// MARK: - Bingo Rarity

public enum BingoRarity: String, Codable, CaseIterable, Sendable {
    case everyday
    case common
    case uncommon
    case rare

    public var displayName: String {
        switch self {
        case .everyday: return "Alltag"
        case .common: return "Häufig"
        case .uncommon: return "Gelegentlich"
        case .rare: return "Selten"
        }
    }

    public var shortLabel: String {
        displayName
    }

    public var badgeColor: Color {
        switch self {
        case .everyday: return .secondary
        case .common:
            #if canImport(UIKit)
            return Color(uiColor: UIColor {
                $0.userInterfaceStyle == .dark
                    ? UIColor(red: 0.34, green: 0.74, blue: 0.85, alpha: 1.0)
                    : UIColor(red: 0.12, green: 0.45, blue: 0.56, alpha: 1.0)
            })
            #else
            return Color(red: 0.12, green: 0.45, blue: 0.56)
            #endif
        case .uncommon:
            #if canImport(UIKit)
            return Color(uiColor: UIColor {
                $0.userInterfaceStyle == .dark
                    ? UIColor(red: 0.58, green: 0.57, blue: 0.96, alpha: 1.0)
                    : UIColor(red: 0.34, green: 0.33, blue: 0.78, alpha: 1.0)
            })
            #else
            return Color(red: 0.34, green: 0.33, blue: 0.78)
            #endif
        case .rare:
            #if canImport(UIKit)
            return Color(uiColor: UIColor {
                $0.userInterfaceStyle == .dark
                    ? UIColor(red: 0.94, green: 0.72, blue: 0.20, alpha: 1.0)
                    : UIColor(red: 0.60, green: 0.38, blue: 0.00, alpha: 1.0)
            })
            #else
            return Color(red: 0.60, green: 0.38, blue: 0.00)
            #endif
        }
    }

    public var xpPoints: Int {
        let xp = BingoRulesConfig.current.rarityXP
        switch self {
        case .everyday: return xp.everyday
        case .common: return xp.common
        case .uncommon: return xp.uncommon
        case .rare: return xp.rare
        }
    }
}

// MARK: - Bingo Incident & Catalog

public struct BingoIncident: Identifiable, Decodable, Sendable {
    public struct Source: Decodable, Sendable {
        public let kind: String
        public let url: URL
    }

    public let id: String
    public let text: String
    public let rule: String
    public let iconKey: String
    public let legacySfSymbol: String
    public let rarity: BingoRarity
    public let category: String
    public let exclusivityGroup: String?
    public let source: Source?

    /// Kanonischer SF-Symbol-Name für UI & Backup-v2-Kompatibilität.
    public var iconName: String {
        BingoCatalog.symbol(for: iconKey)
    }
}

public struct BingoCatalogPayload: Decodable, Sendable {
    public let schemaVersion: Int
    public let eligibleTrainScope: String
    public let incidents: [BingoIncident]
}

public enum BingoCatalogError: LocalizedError, Sendable {
    case missingAsset(name: String)
    case emptyCatalog
    case unsupportedSchemaVersion(found: Int, expected: Int)
    case invalidEligibleTrainScope(found: String, expected: String)
    case unknownIconKey(id: String, iconKey: String)
    case mismatchedLegacySfSymbol(id: String, iconKey: String, expected: String, found: String)

    public var errorDescription: String? {
        switch self {
        case .missingAsset(let name):
            return "Shared-Asset „\(name)“ fehlt im Asset-Katalog."
        case .emptyCatalog:
            return "BingoCatalog enthält keine Ereignisse."
        case .unsupportedSchemaVersion(let found, let expected):
            return "BingoCatalog hat nicht unterstützte schemaVersion \(found) (erwartet: \(expected))."
        case .invalidEligibleTrainScope(let found, let expected):
            return "BingoCatalog hat ungültigen eligibleTrainScope „\(found)“ (erwartet: „\(expected)“)."
        case .unknownIconKey(let id, let iconKey):
            return "Unbekannter Bingo iconKey „\(iconKey)“ bei Vorfall „\(id)“."
        case .mismatchedLegacySfSymbol(let id, let iconKey, let expected, let found):
            return "Abweichendes legacySfSymbol bei Vorfall „\(id)“ (\(iconKey)): gefunden „\(found)“, erwartet „\(expected)“."
        }
    }
}

public enum BingoCatalog {
    public static let expectedSchemaVersion = 1
    public static let expectedTrainScope = "ICE_IC_ONLY"

    /// Exaktes bijektives Mapping gemäß `shared/schemas/bingo.schema.json` (`x-sf-symbol-map`, 8 Keys).
    public static let iconKeyToSfSymbol: [String: String] = [
        "announcement": "speaker.wave.2",
        "bistro": "cup.and.saucer",
        "luggage": "suitcase",
        "observation": "binoculars",
        "passengers": "person.2",
        "tech": "gearshape",
        "time": "clock",
        "train": "tram"
    ]

    public static func symbol(for iconKey: String) -> String {
        iconKeyToSfSymbol[iconKey] ?? "tram"
    }

    public static var bingoBonusXP: Int {
        BingoRulesConfig.current.bingoBonusXP
    }

    public static var recentBoardsHistoryCount: Int {
        BingoRulesConfig.current.recentBoardsHistoryCount
    }

    public static func jokerPosition(for gridSize: Int) -> Int {
        BingoRulesConfig.current.jokerPositionByGridSize["\(gridSize)"] ?? -1
    }

    public static func decode(from data: Data) throws -> [BingoIncident] {
        let payload = try JSONDecoder().decode(BingoCatalogPayload.self, from: data)
        guard payload.schemaVersion == expectedSchemaVersion else {
            throw BingoCatalogError.unsupportedSchemaVersion(
                found: payload.schemaVersion,
                expected: expectedSchemaVersion
            )
        }
        guard payload.eligibleTrainScope == expectedTrainScope else {
            throw BingoCatalogError.invalidEligibleTrainScope(
                found: payload.eligibleTrainScope,
                expected: expectedTrainScope
            )
        }
        for incident in payload.incidents {
            guard let expectedSymbol = iconKeyToSfSymbol[incident.iconKey] else {
                throw BingoCatalogError.unknownIconKey(id: incident.id, iconKey: incident.iconKey)
            }
            guard incident.legacySfSymbol == expectedSymbol else {
                throw BingoCatalogError.mismatchedLegacySfSymbol(
                    id: incident.id,
                    iconKey: incident.iconKey,
                    expected: expectedSymbol,
                    found: incident.legacySfSymbol
                )
            }
        }
        return payload.incidents
    }

    public static func configureRules(from data: Data) throws {
        try BingoRulesConfig.configure(from: data)
    }

    public static func validateBundledCatalog() throws {
        guard let data = NSDataAsset(name: "BingoCatalog")?.data else {
            throw BingoCatalogError.missingAsset(name: "BingoCatalog")
        }
        let decoded = try decode(from: data)
        guard !decoded.isEmpty else {
            throw BingoCatalogError.emptyCatalog
        }
        guard let rulesData = NSDataAsset(name: "GamificationRules")?.data else {
            throw BingoCatalogError.missingAsset(name: "GamificationRules")
        }
        _ = try BingoRulesConfig.decode(from: rulesData)
    }

    public static let incidents: [BingoIncident] = {
        guard let data = NSDataAsset(name: "BingoCatalog")?.data else {
            preconditionFailure("BingoCatalog fehlt im Asset-Katalog")
        }
        do {
            return try decode(from: data)
        } catch {
            preconditionFailure("Ungültiger Bingo-Katalog: \(error)")
        }
    }()
}

struct BingoBoardGenerator {
    let catalog: [BingoIncident]
    let recentIDs: Set<String>

    func quotas(size: Int, chaos: Bool) -> [Int] {
        guard let pair = BingoRulesConfig.current.quotas["\(size)"] else {
            preconditionFailure("Unbekannte Brettgröße")
        }
        return chaos ? pair.chaos : pair.realistic
    }

    func choose(from candidates: [BingoIncident]) -> BingoIncident? {
        candidates.filter { !recentIDs.contains($0.id) }.randomElement() ?? candidates.randomElement()
    }

    func replacement(for rarity: BingoRarity, excluding ids: Set<String>, titles: Set<String>,
                     groups: Set<String>, otherThemes: Set<String>, size: Int) -> BingoIncident? {
        let allowed = catalog.filter { item in
            item.rarity == rarity && !ids.contains(item.id) && !titles.contains(item.text)
                && item.exclusivityGroup.map(groups.contains) != true
        }
        let minThemes = size + BingoRulesConfig.current.minDistinctThemesOffset
        let diverse = otherThemes.count < minThemes ? allowed.filter { !otherThemes.contains($0.category) } : []
        return choose(from: diverse.isEmpty ? allowed : diverse)
    }

    func board(size: Int, chaos: Bool) -> [BingoIncident?] {
        var selected: [BingoIncident] = []
        var themes = Set<String>()
        var groups = Set<String>()
        let minThemes = size + BingoRulesConfig.current.minDistinctThemesOffset
        // Draw the smallest pool first. Reserve distinct themes while building the board.
        for (rarity, count) in zip(BingoRarity.allCases, quotas(size: size, chaos: chaos)).reversed() {
            var pool = catalog.filter { $0.rarity == rarity }
            for _ in 0..<count {
                let allowed = pool.filter { $0.exclusivityGroup.map(groups.contains) != true }
                let diverse = themes.count < minThemes ? allowed.filter { !themes.contains($0.category) } : []
                guard let next = choose(from: diverse.isEmpty ? allowed : diverse) else {
                    preconditionFailure("Nicht genügend Felder für \(rarity)")
                }
                selected.append(next)
                themes.insert(next.category)
                if let group = next.exclusivityGroup { groups.insert(group) }
                pool.removeAll { $0.id == next.id }
            }
        }

        // Reserve a randomly oriented easy line before filling the remaining squares.
        let rows = (0..<size).map { row in (0..<size).map { row * size + $0 } }
        let columns = (0..<size).map { col in (0..<size).map { $0 * size + col } }
        let diagonals = [(0..<size).map { $0 * (size + 1) }, (1...size).map { $0 * (size - 1) }]
        let line = (rows + columns + diagonals).randomElement()!
        let joker = BingoCatalog.jokerPosition(for: size)
        var slots = Array<BingoIncident?>(repeating: nil, count: size * size)
        let easy = selected.filter { $0.rarity == .everyday || $0.rarity == .common }.shuffled()
        for (index, item) in zip(line.filter { $0 != joker }, easy) { slots[index] = item }
        let placed = Set(slots.compactMap { $0?.id })
        var remaining = selected.filter { !placed.contains($0.id) }.shuffled().makeIterator()
        for i in slots.indices where i != joker && slots[i] == nil { slots[i] = remaining.next() }
        return slots
    }
}
