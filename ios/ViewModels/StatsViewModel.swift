import Foundation
import SwiftData
import SwiftUI

public struct CategoryProgress: Identifiable {
    public var id: String { category.rawValue }
    public let category: TrainCategory
    public let spottedCount: Int
    public let totalCount: Int

    public var percentage: Double {
        guard totalCount > 0 else { return 0 }
        return (Double(spottedCount) / Double(totalCount)) * 100.0
    }
}

public struct RarityCount: Identifiable {
    public var id: String { rarity.rawValue }
    public let rarity: RarityTier
    public let count: Int
}

public struct SpotterAchievement: Identifiable {
    public let id: String
    public let title: String
    public let description: String
    public let icon: String
    public let color: Color
    public let currentValue: Int
    public let targetValue: Int

    public var isUnlocked: Bool {
        currentValue >= targetValue
    }

    public var progress: Double {
        guard targetValue > 0 else { return 1.0 }
        return min(1.0, Double(currentValue) / Double(targetValue))
    }
}

public enum UserRank: String, CaseIterable {
    case beginner = "Bahnsteig-Neuling"
    case scout = "Gleis-Scout"
    case enthusiast = "Zug-Enthusiast"
    case master = "Hauptbahnhof-Meister"
    case legend = "ICE-Legende"

    private var ruleID: String {
        switch self {
        case .beginner: return "beginner"
        case .scout: return "scout"
        case .enthusiast: return "enthusiast"
        case .master: return "master"
        case .legend: return "legend"
        }
    }

    public var displayName: String {
        SharedGamificationRules.current.rank(forID: ruleID)?.title ?? rawValue
    }

    public var icon: String {
        if let rule = SharedGamificationRules.current.rank(forID: ruleID) {
            return SharedIconResolver.gamificationSymbol(for: rule.iconKey)
        }
        switch self {
        case .beginner: return "figure.walk"
        case .scout: return "binoculars.fill"
        case .enthusiast: return "tram.fill"
        case .master: return "star.circle.fill"
        case .legend: return "crown.fill"
        }
    }

    public var minScore: Int {
        if let rule = SharedGamificationRules.current.rank(forID: ruleID) {
            return rule.minScore
        }
        switch self {
        case .beginner: return 0
        case .scout: return 500
        case .enthusiast: return 1500
        case .master: return 3000
        case .legend: return 6000
        }
    }

    public var nextRank: UserRank? {
        switch self {
        case .beginner: return .scout
        case .scout: return .enthusiast
        case .enthusiast: return .master
        case .master: return .legend
        case .legend: return nil
        }
    }

    public static func rank(for score: Int) -> UserRank {
        let ordered = UserRank.allCases.sorted { $0.minScore < $1.minScore }
        return ordered.reversed().first { score >= $0.minScore } ?? .beginner
    }
}

public struct TrainStats {
    public let totalSpottings: Int
    public let unidentifiedSpottingCount: Int
    public let uniqueTrainsSpotted: Int
    public let uniqueTzCount: Int
    public let totalTrainsInCatalog: Int
    public let totalScore: Int
    public let spottingScore: Int
    public let bingoScore: Int
    public let completedBingoTrips: Int
    public let achievedBingos: Int
    public let totalBingoIncidents: Int
    public let completionPercentage: Double
    public let categoryProgress: [CategoryProgress]
    public let rarityCounts: [RarityCount]
    public let rarestSpot: SpottedTrain?
    public let achievements: [SpotterAchievement]

    public init(
        totalSpottings: Int,
        unidentifiedSpottingCount: Int = 0,
        uniqueTrainsSpotted: Int,
        uniqueTzCount: Int,
        totalTrainsInCatalog: Int,
        totalScore: Int,
        spottingScore: Int,
        bingoScore: Int,
        completedBingoTrips: Int,
        achievedBingos: Int,
        totalBingoIncidents: Int,
        completionPercentage: Double,
        categoryProgress: [CategoryProgress],
        rarityCounts: [RarityCount],
        rarestSpot: SpottedTrain?,
        achievements: [SpotterAchievement]
    ) {
        self.totalSpottings = totalSpottings
        self.unidentifiedSpottingCount = unidentifiedSpottingCount
        self.uniqueTrainsSpotted = uniqueTrainsSpotted
        self.uniqueTzCount = uniqueTzCount
        self.totalTrainsInCatalog = totalTrainsInCatalog
        self.totalScore = totalScore
        self.spottingScore = spottingScore
        self.bingoScore = bingoScore
        self.completedBingoTrips = completedBingoTrips
        self.achievedBingos = achievedBingos
        self.totalBingoIncidents = totalBingoIncidents
        self.completionPercentage = completionPercentage
        self.categoryProgress = categoryProgress
        self.rarityCounts = rarityCounts
        self.rarestSpot = rarestSpot
        self.achievements = achievements
    }

    public var userRank: UserRank {
        UserRank.rank(for: totalScore)
    }

    public var level: Int {
        let progression = SharedGamificationRules.current.progression
        let step = max(1, progression.levelStepXP)
        return max(progression.minLevel, totalScore / step + 1)
    }

    public var remainingTrains: Int {
        max(0, totalTrainsInCatalog - uniqueTrainsSpotted)
    }

    public var rankProgress: Double {
        let current = userRank
        guard let next = current.nextRank else { return 1.0 }
        let span = max(1, next.minScore - current.minScore)
        let progress = Double(totalScore - current.minScore) / Double(span)
        return min(1.0, max(0.0, progress))
    }

    public var pointsToNextRank: Int? {
        guard let next = userRank.nextRank else { return nil }
        return max(0, next.minScore - totalScore)
    }
}

@MainActor
public final class StatsCalculator {
    nonisolated public static let uniqueTzBonusPoints: Int = SharedGamificationRules.current.spotting.uniqueTzBonusPoints

    public static func computeStats(
        allTrains: [TrainModel],
        allSpottings: [SpottedTrain],
        bingoGames: [BingoGame] = []
    ) -> TrainStats {
        // Neue unbestimmte Sichtungen (isPendingIdentification == true) erzeugen bewusst keine XP und zählen nicht in Statistiken/Achievements.
        // Etwaige v2.0-Altbestand-Waisen (trainModel == nil && !isPendingIdentification) behalten ihre historischen 50 XP.
        let countedSpottings = allSpottings.filter { !$0.isUnidentified }
        let unidentifiedSpottingCount = allSpottings.count - countedSpottings.count
        let activeTrains = allTrains.filter { !$0.isLegacyEntry }

        let totalSpottings = countedSpottings.count
        let totalTrainsInCatalog = activeTrains.count
        let uniqueTrainsSpotted = activeTrains.filter { $0.isSpotted }.count

        let completionPercentage: Double = totalTrainsInCatalog > 0
            ? (Double(uniqueTrainsSpotted) / Double(totalTrainsInCatalog)) * 100.0
            : 0.0

        // 1. Zugsichtungs-Score berechnen (Erstfund verdoppelt Punkte, neue Tz-Nummer Bonus-XP)
        let spottingRules = SharedGamificationRules.current.spotting
        var spottingScore = 0
        var creditedModels = Set<UUID>()
        var seenTzPerModel: [UUID: Set<String>] = [:]
        var uniqueTzCount = 0

        let sortedSpottings = countedSpottings.sorted {
            $0.spottedAt < $1.spottedAt || ($0.spottedAt == $1.spottedAt && $0.id.uuidString < $1.id.uuidString)
        }
        for spot in sortedSpottings {
            guard let model = spot.trainModel else {
                // v2.0-Altbestand-Waise: historische 50 XP erhalten
                spottingScore += spottingRules.legacyUnlinkedFallbackPoints
                continue
            }
            let basePoints = model.rarity.points
            if !creditedModels.contains(model.id) {
                spottingScore += basePoints * spottingRules.firstCatchMultiplier
                creditedModels.insert(model.id)
            } else {
                spottingScore += basePoints
            }

            if let normTz = SpottedTrain.normalizedTz(spot.tzNumber),
               !seenTzPerModel[model.id, default: []].contains(normTz) {
                spottingScore += uniqueTzBonusPoints
                seenTzPerModel[model.id, default: []].insert(normTz)
                uniqueTzCount += 1
            }
        }

        // 2. DB-Bingo-Score berechnen
        let archivedBingos = bingoGames.filter(\.isArchived)
        let bingoScore = archivedBingos.reduce(0) { $0 + $1.earnedXP }
        let completedBingoTrips = archivedBingos.count
        let achievedBingos = archivedBingos.filter(\.isBingoAchieved).count
        let totalBingoIncidents = archivedBingos.reduce(0) { $0 + $1.checkedIncidentsCount }

        let totalScore = spottingScore + bingoScore

        // 3. Kategorie-Fortschritt (nur aktive Katalog-Einträge)
        let categoryProgress: [CategoryProgress] = TrainCategory.allCases.map { category in
            let trainsInCat = activeTrains.filter { $0.category == category }
            let spottedInCat = trainsInCat.filter { $0.isSpotted }.count
            return CategoryProgress(category: category, spottedCount: spottedInCat, totalCount: trainsInCat.count)
        }

        // 4. Rarity Verteilung der gezählten Sichtungen
        let rarityCounts: [RarityCount] = RarityTier.allCases.map { rarity in
            let count = countedSpottings.filter { $0.trainModel?.rarity == rarity }.count
            return RarityCount(rarity: rarity, count: count)
        }

        // 5. Seltenster Fund (bevorzugt seltener Zug -> eigenes Foto -> neuestes Datum)
        let rarestSpot = countedSpottings.filter { $0.trainModel != nil }.sorted { lhs, rhs in
            let lhsRarity = lhs.trainModel?.rarity ?? .common
            let rhsRarity = rhs.trainModel?.rarity ?? .common
            if lhsRarity != rhsRarity {
                return lhsRarity > rhsRarity
            }
            let lhsHasPhoto = lhs.photoData != nil
            let rhsHasPhoto = rhs.photoData != nil
            if lhsHasPhoto != rhsHasPhoto {
                return lhsHasPhoto && !rhsHasPhoto
            }
            return lhs.spottedAt > rhs.spottedAt
        }.first

        // 6. Meilensteine / Achievements
        let spottedHighSpeed = activeTrains.filter { $0.category == .highSpeed && $0.isSpotted }.count
        let regionalTrains = activeTrains.filter { $0.category == .regional }
        let spottedRegional = regionalTrains.filter { $0.isSpotted }.count
        let spottedSBahn = activeTrains.filter { $0.category == .sBahn && $0.isSpotted }.count
        let spottedLegendary = activeTrains.filter { $0.rarity == .legendary && $0.isSpotted }.count
        let spottedDieselMultipleUnits = activeTrains.filter { $0.isDieselMultipleUnit && $0.isSpotted }.count
        let spottedAlternativeClean = activeTrains.filter {
            ($0.propulsion?.isAlternativeCleanPropulsion == true) && $0.isSpotted
        }.count
        let localTransitSpottingCount = countedSpottings.filter {
            $0.trainModel?.category.isLocalTransit == true
        }.count
        // Abwärtskompatibilität für „Regio-Pendler“: In v2.0 lag BR 423 / 430 in .regional;
        // damit bestehende Nutzer beim Upgrade keinen Fortschritt verlieren, zählt Nahverkehr (inkl. Altbestand ohne Doppelzählung).
        let spottedLocalTransitActive = activeTrains.filter { $0.category.isLocalTransit && $0.isSpotted }.count
        let hasSpottedLegacy423430 = allTrains.contains { $0.isLegacyEntry && $0.catalogID == TrainCatalogData.legacy423430CatalogID && $0.isSpotted }
        let isBR423Or430Spotted = activeTrains.contains { ($0.catalogID == "s_bahn_br423" || $0.catalogID == "s_bahn_br430") && $0.isSpotted }
        let regioCommuterProgress = spottedLocalTransitActive + ((hasSpottedLegacy423430 && !isBR423Or430Spotted) ? 1 : 0)
        let photoSpotCount = countedSpottings.filter { $0.photoData != nil }.count
        let uniqueStations = Set(countedSpottings.compactMap { spot -> String? in
            let s = spot.stationOrLocationName?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            return s.isEmpty ? nil : s.lowercased()
        }).count

        let metricValues: [String: Int] = [
            "total_spottings": totalSpottings,
            "unique_tz_count": uniqueTzCount,
            "spotted_high_speed_models": spottedHighSpeed,
            "spotted_local_transit_models_with_legacy_423_430": regioCommuterProgress,
            "spotted_legendary_models": spottedLegendary,
            "photo_spottings": photoSpotCount,
            "unique_locations": uniqueStations,
            "achieved_bingos": achievedBingos,
            "local_transit_spottings": localTransitSpottingCount,
            "spotted_s_bahn_models": spottedSBahn,
            "spotted_diesel_multiple_unit_models": spottedDieselMultipleUnits,
            "spotted_alternative_clean_propulsion_models": spottedAlternativeClean,
            "spotted_regional_models": spottedRegional
        ]

        let achievements: [SpotterAchievement] = SharedGamificationRules.current.achievements.map { rule in
            let currentValue = metricValues[rule.metric] ?? 0
            let targetValue: Int
            if let explicit = rule.targetValue {
                targetValue = explicit
            } else if rule.dynamicTarget == "active_regional_count" {
                targetValue = regionalTrains.isEmpty ? 1 : regionalTrains.count
            } else {
                targetValue = 1
            }
            return SpotterAchievement(
                id: rule.id,
                title: rule.title,
                description: rule.description,
                icon: SharedIconResolver.gamificationSymbol(for: rule.iconKey),
                color: SharedColorResolver.color(for: rule.colorKey),
                currentValue: currentValue,
                targetValue: targetValue
            )
        }

        return TrainStats(
            totalSpottings: totalSpottings,
            unidentifiedSpottingCount: unidentifiedSpottingCount,
            uniqueTrainsSpotted: uniqueTrainsSpotted,
            uniqueTzCount: uniqueTzCount,
            totalTrainsInCatalog: totalTrainsInCatalog,
            totalScore: totalScore,
            spottingScore: spottingScore,
            bingoScore: bingoScore,
            completedBingoTrips: completedBingoTrips,
            achievedBingos: achievedBingos,
            totalBingoIncidents: totalBingoIncidents,
            completionPercentage: completionPercentage,
            categoryProgress: categoryProgress,
            rarityCounts: rarityCounts,
            rarestSpot: rarestSpot,
            achievements: achievements
        )
    }
}
