import Foundation
import SwiftUI

// MARK: - Rarity Tier
public enum RarityTier: String, Codable, CaseIterable, Comparable, Sendable {
    case common = "Common"
    case uncommon = "Uncommon"
    case rare = "Rare"
    case legendary = "Legendary"
    
    public var displayName: String {
        switch self {
        case .common: return "Häufig"
        case .uncommon: return "Besonders"
        case .rare: return "Selten"
        case .legendary: return "Legendär"
        }
    }

    public var points: Int {
        switch self {
        case .common: return 100
        case .uncommon: return 250
        case .rare: return 500
        case .legendary: return 1500
        }
    }
    
    public var color: Color {
        switch self {
        case .common: return .secondary
        case .uncommon: return AppTheme.uncommon
        case .rare: return AppTheme.rare
        case .legendary: return AppTheme.gold
        }
    }
    
    public var iconName: String {
        switch self {
        case .common: return "circle.fill"
        case .uncommon: return "shield.fill"
        case .rare: return "sparkles"
        case .legendary: return "crown.fill"
        }
    }
    
    public static func < (lhs: RarityTier, rhs: RarityTier) -> Bool {
        lhs.points < rhs.points
    }
}

// MARK: - Train Category
public enum TrainCategory: String, Codable, CaseIterable, Sendable {
    case highSpeed = "Fernverkehr (ICE/IC)"
    case regional = "Regionalverkehr"
    case special = "Sonder- & Testzüge"
    
    public var icon: String {
        switch self {
        case .highSpeed: return "tram.fill"
        case .regional: return "tram"
        case .special: return "star.circle.fill"
        }
    }

    public var shortLabel: String {
        switch self {
        case .highSpeed: return "Fernverkehr"
        case .regional: return "Regional"
        case .special: return "Sonderzüge"
        }
    }
}
