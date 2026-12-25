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
    case sBahn = "S-Bahn"
    case special = "Sonder- & Testzüge"
    
    public var icon: String {
        switch self {
        case .highSpeed: return "tram.fill"
        case .regional: return "tram"
        case .sBahn: return "s.circle.fill"
        case .special: return "star.circle.fill"
        }
    }

    public var shortLabel: String {
        switch self {
        case .highSpeed: return "Fernverkehr"
        case .regional: return "Regio"
        case .sBahn: return "S-Bahn"
        case .special: return "Sonderzüge"
        }
    }

    public var displayName: String {
        switch self {
        case .highSpeed: return "Fernverkehr"
        case .regional: return "Regionalverkehr"
        case .sBahn: return "S-Bahn"
        case .special: return "Sonder- & Testzüge"
        }
    }

    public var isLocalTransit: Bool {
        self == .regional || self == .sBahn
    }
}

// MARK: - Propulsion Type
public enum PropulsionType: String, Codable, CaseIterable, Sendable {
    case electric = "Elektrisch (Oberleitung)"
    case thirdRail = "Elektrisch (Stromschiene)"
    case diesel = "Diesel"
    case battery = "Batterie-Hybrid"
    case hydrogen = "Wasserstoff"
    case dualMode = "Zweikraft"

    public var isAlternativeCleanPropulsion: Bool {
        self == .battery || self == .hydrogen
    }

    public var shortLabel: String {
        switch self {
        case .electric: return "Elektrisch"
        case .thirdRail: return "Stromschiene"
        case .diesel: return "Diesel"
        case .battery: return "Batterie"
        case .hydrogen: return "Wasserstoff"
        case .dualMode: return "Zweikraft"
        }
    }

    public var iconName: String {
        switch self {
        case .electric: return "bolt.fill"
        case .thirdRail: return "bolt.horizontal.fill"
        case .diesel: return "fuelpump.fill"
        case .battery: return "battery.100.bolt"
        case .hydrogen: return "drop.fill"
        case .dualMode: return "arrow.triangle.2.circlepath"
        }
    }
}
