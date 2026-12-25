import Foundation
import SwiftUI
#if canImport(UIKit)
import UIKit
#else
import AppKit
#endif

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
        switch self {
        case .everyday: return 15
        case .common: return 25
        case .uncommon: return 45
        case .rare: return 90
        }
    }
}

public struct BingoIncident: Identifiable, Decodable, Sendable {
    public struct Source: Decodable, Sendable {
        public let kind: String
        public let url: URL
    }

    public let id: String
    public let text: String
    public let rule: String
    public let iconName: String
    public let rarity: BingoRarity
    public let category: String
    public let exclusivityGroup: String?
    public let source: Source?
}

public enum BingoCatalog {
    public static let incidents: [BingoIncident] = {
        guard let data = NSDataAsset(name: "BingoCatalog")?.data else {
            preconditionFailure("BingoCatalog fehlt im Asset-Katalog")
        }
        do {
            return try JSONDecoder().decode([BingoIncident].self, from: data)
        } catch {
            preconditionFailure("Ungültiger Bingo-Katalog: \(error)")
        }
    }()
}

struct BingoBoardGenerator {
    let catalog: [BingoIncident]
    let recentIDs: Set<String>

    func quotas(size: Int, chaos: Bool) -> [Int] {
        switch (size, chaos) {
        case (3, false): return [3, 3, 2, 1]
        case (3, true):  return [2, 3, 3, 1]
        case (4, false): return [6, 6, 3, 1]
        case (4, true):  return [4, 6, 4, 2]
        case (5, false): return [8, 9, 5, 2]
        case (5, true):  return [6, 8, 7, 3]
        default: preconditionFailure("Unbekannte Brettgröße")
        }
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
        let diverse = otherThemes.count < size + 1 ? allowed.filter { !otherThemes.contains($0.category) } : []
        return choose(from: diverse.isEmpty ? allowed : diverse)
    }

    func board(size: Int, chaos: Bool) -> [BingoIncident?] {
        var selected: [BingoIncident] = []
        var themes = Set<String>()
        var groups = Set<String>()
        // Draw the smallest pool first. Reserve distinct themes while building the board.
        for (rarity, count) in zip(BingoRarity.allCases, quotas(size: size, chaos: chaos)).reversed() {
            var pool = catalog.filter { $0.rarity == rarity }
            for _ in 0..<count {
                let allowed = pool.filter { $0.exclusivityGroup.map(groups.contains) != true }
                let diverse = themes.count < size + 1 ? allowed.filter { !themes.contains($0.category) } : []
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
        let joker = size == 5 ? 12 : -1
        var slots = Array<BingoIncident?>(repeating: nil, count: size * size)
        let easy = selected.filter { $0.rarity == .everyday || $0.rarity == .common }.shuffled()
        for (index, item) in zip(line.filter { $0 != joker }, easy) { slots[index] = item }
        let placed = Set(slots.compactMap { $0?.id })
        var remaining = selected.filter { !placed.contains($0.id) }.shuffled().makeIterator()
        for i in slots.indices where i != joker && slots[i] == nil { slots[i] = remaining.next() }
        return slots
    }
}
