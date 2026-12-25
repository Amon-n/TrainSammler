import Foundation
import SwiftData

@MainActor
public enum SpottingService {
    public struct IdentificationResult: Equatable, Sendable {
        public let isFirstCatch: Bool
        public let isNewTzUnit: Bool
        public let earnedPoints: Int

        public init(isFirstCatch: Bool, isNewTzUnit: Bool, earnedPoints: Int) {
            self.isFirstCatch = isFirstCatch
            self.isNewTzUnit = isNewTzUnit
            self.earnedPoints = earnedPoints
        }
    }

    public struct CollectionProgress: Equatable, Sendable {
        public let spottedCount: Int
        public let totalCount: Int
        public let percentage: Double
        public let percentageInt: Int
        public let remainingCount: Int
        public let isComplete: Bool

        public init(
            spottedCount: Int,
            totalCount: Int,
            percentage: Double,
            percentageInt: Int,
            remainingCount: Int,
            isComplete: Bool
        ) {
            self.spottedCount = spottedCount
            self.totalCount = totalCount
            self.percentage = percentage
            self.percentageInt = percentageInt
            self.remainingCount = remainingCount
            self.isComplete = isComplete
        }
    }

    public enum SpottingError: LocalizedError, Equatable {
        case alreadyIdentified
        case cannotAssignLegacyEntry
        case spottingDoesNotBelongToTrain
        case spottingHasNoPhoto

        public var errorDescription: String? {
            switch self {
            case .alreadyIdentified:
                return "Diese Sichtung ist bereits eindeutig einer Baureihe zugeordnet."
            case .cannotAssignLegacyEntry:
                return "Eine Sichtung kann nicht einem Altbestand-Platzhalter zugeordnet werden."
            case .spottingDoesNotBelongToTrain:
                return "Diese Sichtung gehört nicht zu der gewählten Baureihe."
            case .spottingHasNoPhoto:
                return "Nur Sichtungen mit eigenem Foto können als Titelbild festgelegt werden."
            }
        }
    }

    // MARK: - Reward Calculation

    public static func calculateReward(
        for train: TrainModel,
        tzNumber: String?,
        excluding spottingID: UUID? = nil
    ) -> IdentificationResult {
        let existingSpottings = train.spottings.filter { $0.id != spottingID }
        let isFirstCatch = existingSpottings.isEmpty

        let normalizedInputTz = SpottedTrain.normalizedTz(tzNumber)
        let existingTzNumbers = Set(existingSpottings.compactMap { SpottedTrain.normalizedTz($0.tzNumber) })
        let isNewTzUnit = normalizedInputTz.map { !existingTzNumbers.contains($0) } ?? false

        let basePoints = train.rarity.points
        let catchPoints = isFirstCatch ? (basePoints * 2) : basePoints
        let tzBonus = isNewTzUnit ? StatsCalculator.uniqueTzBonusPoints : 0
        return IdentificationResult(
            isFirstCatch: isFirstCatch,
            isNewTzUnit: isNewTzUnit,
            earnedPoints: catchPoints + tzBonus
        )
    }

    // MARK: - Create Spottings

    @discardableResult
    public static func saveUnidentifiedSpotting(
        spottedAt: Date = Date(),
        latitude: Double? = nil,
        longitude: Double? = nil,
        stationOrLocationName: String? = nil,
        notes: String? = nil,
        photoData: Data?,
        context: ModelContext
    ) throws -> SpottedTrain {
        let newSpot = SpottedTrain(
            spottedAt: spottedAt,
            tzNumber: nil,
            latitude: latitude,
            longitude: longitude,
            stationOrLocationName: normalizedOptional(stationOrLocationName),
            photoData: photoData,
            notes: normalizedOptional(notes),
            trainModel: nil,
            isPendingIdentification: true
        )

        context.insert(newSpot)
        do {
            try context.save()
            return newSpot
        } catch {
            context.rollback()
            throw error
        }
    }

    @discardableResult
    public static func saveSpotting(
        for train: TrainModel,
        spottedAt: Date = Date(),
        tzNumber: String? = nil,
        latitude: Double? = nil,
        longitude: Double? = nil,
        stationOrLocationName: String? = nil,
        notes: String? = nil,
        photoData: Data? = nil,
        context: ModelContext
    ) throws -> (SpottedTrain, IdentificationResult) {
        guard !train.isLegacyEntry else {
            throw SpottingError.cannotAssignLegacyEntry
        }

        let cleanedTz = normalizedOptional(tzNumber)
        let reward = calculateReward(for: train, tzNumber: cleanedTz)

        let newSpot = SpottedTrain(
            spottedAt: spottedAt,
            tzNumber: cleanedTz,
            latitude: latitude,
            longitude: longitude,
            stationOrLocationName: normalizedOptional(stationOrLocationName),
            photoData: photoData,
            notes: normalizedOptional(notes),
            trainModel: train
        )

        context.insert(newSpot)
        do {
            try context.save()
            return (newSpot, reward)
        } catch {
            context.rollback()
            throw error
        }
    }

    // MARK: - Identify / Clarify Legacy

    @discardableResult
    public static func identify(
        spot: SpottedTrain,
        as targetTrain: TrainModel,
        tzNumber: String? = nil,
        notes: String? = nil,
        stationOrLocationName: String? = nil,
        context: ModelContext
    ) throws -> IdentificationResult {
        guard spot.isUnidentified || spot.isLegacyUnlinked || spot.isLegacyAmbiguousSeries else {
            throw SpottingError.alreadyIdentified
        }
        guard !targetTrain.isLegacyEntry else {
            throw SpottingError.cannotAssignLegacyEntry
        }

        let previousTrain = spot.trainModel
        let spotID = spot.id

        let effectiveTz = tzNumber.map(normalizedOptional) ?? normalizedOptional(spot.tzNumber)
        let effectiveNotes = notes.map(normalizedOptional) ?? normalizedOptional(spot.notes)
        let effectiveStation = stationOrLocationName.map(normalizedOptional) ?? normalizedOptional(spot.stationOrLocationName)

        let reward = calculateReward(for: targetTrain, tzNumber: effectiveTz, excluding: spotID)

        if let previousTrain, previousTrain.customCoverSpottingID == spotID {
            previousTrain.customCoverSpottingID = nil
        }

        spot.tzNumber = effectiveTz
        spot.notes = effectiveNotes
        spot.stationOrLocationName = effectiveStation
        spot.trainModel = targetTrain
        spot.isPendingIdentification = false

        // Leeren Altbestand-Eintrag entfernen, sobald dessen letzte Sichtung eindeutig geklärt wurde.
        if let previousTrain,
           previousTrain.isLegacyEntry,
           previousTrain.spottings.allSatisfy({ $0.id == spotID }) {
            context.delete(previousTrain)
        }

        do {
            try context.save()
            return reward
        } catch {
            context.rollback()
            throw error
        }
    }

    // MARK: - Custom Cover Management

    public static func setCustomCover(
        _ spot: SpottedTrain,
        for train: TrainModel,
        context: ModelContext
    ) throws {
        guard spot.trainModel?.id == train.id else {
            throw SpottingError.spottingDoesNotBelongToTrain
        }
        guard spot.photoData != nil else {
            throw SpottingError.spottingHasNoPhoto
        }

        train.customCoverSpottingID = spot.id
        do {
            try context.save()
        } catch {
            context.rollback()
            throw error
        }
    }

    public static func clearCustomCover(
        for train: TrainModel,
        context: ModelContext
    ) throws {
        train.customCoverSpottingID = nil
        do {
            try context.save()
        } catch {
            context.rollback()
            throw error
        }
    }

    // MARK: - Update & Delete

    public static func deleteSpotting(
        _ spot: SpottedTrain,
        context: ModelContext
    ) throws {
        let spotID = spot.id
        let associatedTrain = spot.trainModel

        if let train = associatedTrain, train.customCoverSpottingID == spotID {
            train.customCoverSpottingID = nil
        }

        spot.trainModel = nil
        context.delete(spot)

        if let train = associatedTrain,
           train.isLegacyEntry,
           train.spottings.allSatisfy({ $0.id == spotID }) {
            context.delete(train)
        }

        do {
            try context.save()
            ImageCompressor.invalidateThumbnail(id: spotID)
        } catch {
            context.rollback()
            throw error
        }
    }

    public static func updateSpotting(
        _ spot: SpottedTrain,
        trainModel: TrainModel?,
        stationOrLocationName: String?,
        tzNumber: String?,
        notes: String?,
        spottedAt: Date,
        photoData: Data?,
        context: ModelContext
    ) throws {
        let spotID = spot.id
        let previousTrain = spot.trainModel

        if let trainModel, trainModel.isLegacyEntry, previousTrain?.id != trainModel.id {
            throw SpottingError.cannotAssignLegacyEntry
        }

        let trainChanged = previousTrain?.id != trainModel?.id
        if let previousTrain,
           previousTrain.customCoverSpottingID == spotID,
           (trainChanged || photoData == nil) {
            previousTrain.customCoverSpottingID = nil
        }

        spot.trainModel = trainModel
        if trainModel != nil {
            spot.isPendingIdentification = false
        } else if previousTrain != nil {
            spot.isPendingIdentification = true
        }
        spot.stationOrLocationName = normalizedOptional(stationOrLocationName)
        spot.tzNumber = normalizedOptional(tzNumber)
        spot.notes = normalizedOptional(notes)
        spot.spottedAt = spottedAt
        spot.photoData = photoData

        if let previousTrain,
           trainChanged,
           previousTrain.isLegacyEntry,
           previousTrain.spottings.allSatisfy({ $0.id == spotID }) {
            context.delete(previousTrain)
        }

        do {
            try context.save()
            ImageCompressor.invalidateThumbnail(id: spotID)
        } catch {
            context.rollback()
            throw error
        }
    }

    // MARK: - Catalog Filtering & Progress

    public static func activeCatalogTrains(from allTrains: [TrainModel]) -> [TrainModel] {
        allTrains.filter { !$0.isLegacyEntry }
    }

    public static func collectionProgress(
        activeTrains: [TrainModel],
        category: TrainCategory? = nil
    ) -> CollectionProgress {
        let scoped = activeTrains.filter { train in
            guard !train.isLegacyEntry else { return false }
            if let category {
                return train.category == category
            }
            return true
        }
        let totalCount = scoped.count
        let spottedCount = scoped.filter(\.isSpotted).count
        let percentage = totalCount > 0 ? (Double(spottedCount) / Double(totalCount)) * 100.0 : 0.0
        let percentageInt: Int
        if totalCount == 0 {
            percentageInt = 0
        } else if spottedCount == totalCount {
            percentageInt = 100
        } else {
            percentageInt = min(99, Int(percentage.rounded()))
        }
        return CollectionProgress(
            spottedCount: spottedCount,
            totalCount: totalCount,
            percentage: percentage,
            percentageInt: percentageInt,
            remainingCount: max(0, totalCount - spottedCount),
            isComplete: totalCount > 0 && spottedCount == totalCount
        )
    }

    public static func filteredTrains(
        activeTrains: [TrainModel],
        category: TrainCategory? = nil,
        onlyUnspotted: Bool = false,
        searchText: String = ""
    ) -> [TrainModel] {
        let trimmedQuery = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
        return activeTrains.filter { train in
            guard !train.isLegacyEntry else { return false }
            if let category, train.category != category {
                return false
            }
            if onlyUnspotted && train.isSpotted {
                return false
            }
            if !trimmedQuery.isEmpty && !train.matches(searchQuery: trimmedQuery) {
                return false
            }
            return true
        }
    }

    // MARK: - Helpers

    private static func normalizedOptional(_ raw: String?) -> String? {
        guard let raw else { return nil }
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }
}
