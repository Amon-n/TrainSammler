import XCTest
import SwiftData
import SwiftUI
@testable import trainSammler

@MainActor
final class GoldenFixturesTests: XCTestCase {
    private var retainedContainers: [ModelContainer] = []

    override func tearDown() {
        retainedContainers.removeAll()
        super.tearDown()
    }

    // MARK: - Fixture Loading Helpers (bundled into trainSammlerTests.xctest)

    private static var testBundle: Bundle {
        Bundle(for: GoldenFixturesTests.self)
    }

    private static func loadData(_ relativePath: String) throws -> Data {
        let trimmed = relativePath.hasPrefix("shared/")
            ? String(relativePath.dropFirst("shared/".count))
            : relativePath
        let nsPath = trimmed as NSString
        let subdirectory = nsPath.deletingLastPathComponent
        let fileWithExt = nsPath.lastPathComponent as NSString
        let resourceName = fileWithExt.deletingPathExtension
        let ext = fileWithExt.pathExtension

        guard let url = testBundle.url(
            forResource: resourceName,
            withExtension: ext.isEmpty ? nil : ext,
            subdirectory: subdirectory.isEmpty ? nil : subdirectory
        ) else {
            throw NSError(
                domain: "GoldenFixturesTests",
                code: 1,
                userInfo: [
                    NSLocalizedDescriptionKey: "Missing bundled test resource: \(relativePath) (sub: '\(subdirectory)', name: '\(resourceName)', ext: '\(ext)')"
                ]
            )
        }
        return try Data(contentsOf: url)
    }

    private static func loadJSON<T: Decodable>(_ relativePath: String, as type: T.Type) throws -> T {
        let data = try loadData(relativePath)
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return try decoder.decode(T.self, from: data)
    }

    private func seededContext() throws -> (ModelContainer, ModelContext, [String: TrainModel]) {
        let container = try TestSupport.makeInMemoryContainer()
        retainedContainers.append(container)
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)
        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        let byID = Dictionary(trains.map { ($0.resolvedCatalogID, $0) }, uniquingKeysWith: { first, _ in first })
        return (container, context, byID)
    }

    private static func rankID(for rank: UserRank) -> String {
        switch rank {
        case .beginner: return "beginner"
        case .scout: return "scout"
        case .enthusiast: return "enthusiast"
        case .master: return "master"
        case .legend: return "legend"
        }
    }

    private static func category(for raw: String) -> TrainCategory? {
        switch raw {
        case "high_speed": return .highSpeed
        case "regional": return .regional
        case "s_bahn": return .sBahn
        case "special": return .special
        default: return nil
        }
    }

    private static func rarity(for raw: String) -> RarityTier? {
        switch raw {
        case "common": return .common
        case "uncommon": return .uncommon
        case "rare": return .rare
        case "legendary": return .legendary
        default: return nil
        }
    }

    private static func parseUUID(_ string: String, file: StaticString = #filePath, line: UInt = #line) throws -> UUID {
        try XCTUnwrap(UUID(uuidString: string), "Invalid UUID string: \(string)", file: file, line: line)
    }

    // MARK: - G01: First Catch & Tz Bonus

    func testG01FirstCatchAndTzBonus() throws {
        struct Fixture: Decodable {
            struct Input: Decodable {
                struct Spotting: Decodable {
                    let id: String
                    let spottedAt: Date
                    let tzNumber: String?
                    let stationOrLocationName: String?
                }
                let trainCatalogID: String
                let rarity: String
                let basePoints: Int
                let existingSpottings: [Spotting]
                let newSpotting: Spotting
            }
            struct Expected: Decodable {
                let normalizedTz: String
                let isFirstCatch: Bool
                let isNewTzUnit: Bool
                let earnedPoints: Int
                let spottingScore: Int
                let uniqueTzCount: Int
                let uniqueTrainsSpotted: Int
                let totalSpottings: Int
                let userRank: String
                let level: Int
            }
            let fixtureId: String
            let input: Input
            let expected: Expected
        }

        let fixture = try Self.loadJSON("shared/fixtures/gamification/g01_first_catch_tz_bonus.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G01")
        XCTAssertTrue(fixture.input.existingSpottings.isEmpty)

        let (_, context, byID) = try seededContext()
        let train = try XCTUnwrap(byID[fixture.input.trainCatalogID])
        XCTAssertEqual(train.rarity, Self.rarity(for: fixture.input.rarity))
        XCTAssertEqual(train.rarity.points, fixture.input.basePoints)

        let normalizedTz = SpottedTrain.normalizedTz(fixture.input.newSpotting.tzNumber)
        XCTAssertEqual(normalizedTz, fixture.expected.normalizedTz)

        let reward = SpottingService.calculateReward(for: train, tzNumber: fixture.input.newSpotting.tzNumber)
        XCTAssertEqual(reward.isFirstCatch, fixture.expected.isFirstCatch)
        XCTAssertEqual(reward.isNewTzUnit, fixture.expected.isNewTzUnit)
        XCTAssertEqual(reward.earnedPoints, fixture.expected.earnedPoints)

        let spot = SpottedTrain(
            id: try Self.parseUUID(fixture.input.newSpotting.id),
            spottedAt: fixture.input.newSpotting.spottedAt,
            tzNumber: fixture.input.newSpotting.tzNumber,
            stationOrLocationName: fixture.input.newSpotting.stationOrLocationName,
            trainModel: train
        )
        context.insert(spot)
        try context.save()

        XCTAssertEqual(spot.pointsEarned, fixture.expected.earnedPoints)

        let allTrains = try context.fetch(FetchDescriptor<TrainModel>())
        let stats = StatsCalculator.computeStats(allTrains: allTrains, allSpottings: [spot])
        XCTAssertEqual(stats.spottingScore, fixture.expected.spottingScore)
        XCTAssertEqual(stats.uniqueTzCount, fixture.expected.uniqueTzCount)
        XCTAssertEqual(stats.uniqueTrainsSpotted, fixture.expected.uniqueTrainsSpotted)
        XCTAssertEqual(stats.totalSpottings, fixture.expected.totalSpottings)
        XCTAssertEqual(Self.rankID(for: stats.userRank), fixture.expected.userRank)
        XCTAssertEqual(stats.level, fixture.expected.level)
    }

    // MARK: - G02: Repeat Catch & Tz Normalization

    func testG02RepeatAndTzNormalization() throws {
        struct Fixture: Decodable {
            struct Input: Decodable {
                struct Spotting: Decodable {
                    let id: String
                    let spottedAt: Date
                    let tzNumber: String?
                }
                let trainCatalogID: String
                let rarity: String
                let basePoints: Int
                let spottings: [Spotting]
            }
            struct Expected: Decodable {
                struct PerSpotting: Decodable {
                    let id: String
                    let normalizedTz: String
                    let isFirstCatch: Bool
                    let isNewTzUnit: Bool
                    let earnedPoints: Int
                }
                let perSpotting: [PerSpotting]
                let spottingScore: Int
                let uniqueTzCount: Int
                let uniqueTrainsSpotted: Int
                let totalSpottings: Int
                let userRank: String
                let level: Int
            }
            let fixtureId: String
            let input: Input
            let expected: Expected
        }

        let fixture = try Self.loadJSON("shared/fixtures/gamification/g02_repeat_and_tz_normalization.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G02")

        let (_, context, byID) = try seededContext()
        let train = try XCTUnwrap(byID[fixture.input.trainCatalogID])
        XCTAssertEqual(train.rarity, Self.rarity(for: fixture.input.rarity))
        XCTAssertEqual(train.rarity.points, fixture.input.basePoints)

        var created: [SpottedTrain] = []
        for (inputSpot, expectedSpot) in zip(fixture.input.spottings, fixture.expected.perSpotting) {
            XCTAssertEqual(inputSpot.id, expectedSpot.id)
            XCTAssertEqual(SpottedTrain.normalizedTz(inputSpot.tzNumber), expectedSpot.normalizedTz)

            let reward = SpottingService.calculateReward(for: train, tzNumber: inputSpot.tzNumber)
            XCTAssertEqual(reward.isFirstCatch, expectedSpot.isFirstCatch)
            XCTAssertEqual(reward.isNewTzUnit, expectedSpot.isNewTzUnit)
            XCTAssertEqual(reward.earnedPoints, expectedSpot.earnedPoints)

            let spot = SpottedTrain(
                id: try Self.parseUUID(inputSpot.id),
                spottedAt: inputSpot.spottedAt,
                tzNumber: inputSpot.tzNumber,
                trainModel: train
            )
            context.insert(spot)
            try context.save()
            created.append(spot)
        }

        for expectedSpot in fixture.expected.perSpotting {
            let uuid = try Self.parseUUID(expectedSpot.id)
            let spot = try XCTUnwrap(created.first { $0.id == uuid })
            XCTAssertEqual(spot.pointsEarned, expectedSpot.earnedPoints)
        }

        let allTrains = try context.fetch(FetchDescriptor<TrainModel>())
        let stats = StatsCalculator.computeStats(allTrains: allTrains, allSpottings: created)
        XCTAssertEqual(stats.spottingScore, fixture.expected.spottingScore)
        XCTAssertEqual(stats.uniqueTzCount, fixture.expected.uniqueTzCount)
        XCTAssertEqual(stats.uniqueTrainsSpotted, fixture.expected.uniqueTrainsSpotted)
        XCTAssertEqual(stats.totalSpottings, fixture.expected.totalSpottings)
        XCTAssertEqual(Self.rankID(for: stats.userRank), fixture.expected.userRank)
        XCTAssertEqual(stats.level, fixture.expected.level)
    }

    // MARK: - G03: Same-Timestamp Tie-Break

    func testG03SameTimestampTieBreak() throws {
        struct Fixture: Decodable {
            struct Input: Decodable {
                struct Spotting: Decodable {
                    let id: String
                    let spottedAt: Date
                    let tzNumber: String?
                }
                let trainCatalogID: String
                let rarity: String
                let basePoints: Int
                let spottingsUnsorted: [Spotting]
            }
            struct Expected: Decodable {
                struct PerSpotting: Decodable {
                    let id: String
                    let isFirstCatch: Bool
                    let isNewTzUnit: Bool
                    let earnedPoints: Int
                }
                let sortedOrderIDsCaseInsensitive: [String]
                let perSpotting: [PerSpotting]
                let spottingScore: Int
                let uniqueTzCount: Int
            }
            let fixtureId: String
            let input: Input
            let expected: Expected
        }

        let fixture = try Self.loadJSON("shared/fixtures/gamification/g03_same_timestamp_tiebreak.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G03")

        let (_, context, byID) = try seededContext()
        let train = try XCTUnwrap(byID[fixture.input.trainCatalogID])
        XCTAssertEqual(train.rarity, Self.rarity(for: fixture.input.rarity))
        XCTAssertEqual(train.rarity.points, fixture.input.basePoints)

        var spots: [SpottedTrain] = []
        for s in fixture.input.spottingsUnsorted {
            let spot = SpottedTrain(
                id: try Self.parseUUID(s.id),
                spottedAt: s.spottedAt,
                tzNumber: s.tzNumber,
                trainModel: train
            )
            context.insert(spot)
            spots.append(spot)
        }
        try context.save()

        // Mirror SpottedTrain.swift & StatsViewModel.swift sort rule
        let sorted = spots.sorted {
            $0.spottedAt < $1.spottedAt || ($0.spottedAt == $1.spottedAt && $0.id.uuidString < $1.id.uuidString)
        }
        let expectedUUIDs = try fixture.expected.sortedOrderIDsCaseInsensitive.map { try Self.parseUUID($0) }
        XCTAssertEqual(sorted.map(\.id), expectedUUIDs)

        for expectedItem in fixture.expected.perSpotting {
            let uuid = try Self.parseUUID(expectedItem.id)
            let spot = try XCTUnwrap(spots.first { $0.id == uuid })
            XCTAssertEqual(spot.pointsEarned, expectedItem.earnedPoints, "Tiebreak XP mismatch for \(expectedItem.id)")
        }

        let allTrains = try context.fetch(FetchDescriptor<TrainModel>())
        let stats = StatsCalculator.computeStats(allTrains: allTrains, allSpottings: spots)
        XCTAssertEqual(stats.spottingScore, fixture.expected.spottingScore)
        XCTAssertEqual(stats.uniqueTzCount, fixture.expected.uniqueTzCount)
    }

    // MARK: - G04: Unidentified Spotting 0 XP

    func testG04UnidentifiedSpottingZeroXP() throws {
        struct Fixture: Decodable {
            struct Input: Decodable {
                struct Spotting: Decodable {
                    let id: String
                    let spottedAt: Date
                    let trainCatalogID: String?
                    let isPendingIdentification: Bool
                    let latitude: Double?
                    let longitude: Double?
                    let stationOrLocationName: String?
                    let notes: String?
                    let hasPhoto: Bool
                }
                let spottings: [Spotting]
            }
            struct Expected: Decodable {
                let isUnidentified: Bool
                let isLegacyUnlinked: Bool
                let pointsEarned: Int
                let totalScore: Int
                let spottingScore: Int
                let totalSpottings: Int
                let unidentifiedSpottingCount: Int
                let uniqueTrainsSpotted: Int
                let rarestSpotID: String?
                let unlockedAchievementIDs: [String]
                let achievementValues: [String: Int]
            }
            let fixtureId: String
            let input: Input
            let expected: Expected
        }

        let fixture = try Self.loadJSON("shared/fixtures/gamification/g04_unidentified_zero_xp.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G04")

        let (_, context, _) = try seededContext()
        var spottings: [SpottedTrain] = []
        for s in fixture.input.spottings {
            XCTAssertNil(s.trainCatalogID)
            XCTAssertTrue(s.isPendingIdentification)
            let spot = SpottedTrain(
                id: try Self.parseUUID(s.id),
                spottedAt: s.spottedAt,
                latitude: s.latitude,
                longitude: s.longitude,
                stationOrLocationName: s.stationOrLocationName,
                photoData: s.hasPhoto ? TestSupport.makeTestPhotoData(color: .gray) : nil,
                notes: s.notes,
                trainModel: nil,
                isPendingIdentification: s.isPendingIdentification
            )
            context.insert(spot)
            spottings.append(spot)
        }
        try context.save()

        let single = try XCTUnwrap(spottings.first)
        XCTAssertEqual(single.isUnidentified, fixture.expected.isUnidentified)
        XCTAssertEqual(single.isLegacyUnlinked, fixture.expected.isLegacyUnlinked)
        XCTAssertEqual(single.pointsEarned, fixture.expected.pointsEarned)

        let allTrains = try context.fetch(FetchDescriptor<TrainModel>())
        let stats = StatsCalculator.computeStats(allTrains: allTrains, allSpottings: spottings)
        XCTAssertEqual(stats.totalScore, fixture.expected.totalScore)
        XCTAssertEqual(stats.spottingScore, fixture.expected.spottingScore)
        XCTAssertEqual(stats.totalSpottings, fixture.expected.totalSpottings)
        XCTAssertEqual(stats.unidentifiedSpottingCount, fixture.expected.unidentifiedSpottingCount)
        XCTAssertEqual(stats.uniqueTrainsSpotted, fixture.expected.uniqueTrainsSpotted)
        XCTAssertEqual(stats.rarestSpot?.id.uuidString, fixture.expected.rarestSpotID)
        XCTAssertEqual(stats.achievements.filter(\.isUnlocked).map(\.id), fixture.expected.unlockedAchievementIDs)
        for (achID, value) in fixture.expected.achievementValues {
            XCTAssertEqual(stats.achievements.first(where: { $0.id == achID })?.currentValue, value, "Achievement \(achID)")
        }
    }

    // MARK: - G05: Delayed Identification

    func testG05DelayedIdentificationPreservesMetadataAndAwardsXP() throws {
        struct Fixture: Decodable {
            struct Input: Decodable {
                struct Initial: Decodable {
                    let id: String
                    let spottedAt: Date
                    let trainCatalogID: String?
                    let isPendingIdentification: Bool
                    let latitude: Double?
                    let longitude: Double?
                    let stationOrLocationName: String?
                    let notes: String?
                    let hasPhoto: Bool
                }
                struct Action: Decodable {
                    let targetCatalogID: String
                    let tzNumber: String?
                    let notes: String?
                    let stationOrLocationName: String?
                }
                let initialSpotting: Initial
                let identifyAction: Action
            }
            struct Expected: Decodable {
                struct Reward: Decodable {
                    let isFirstCatch: Bool
                    let isNewTzUnit: Bool
                    let earnedPoints: Int
                }
                struct Resulting: Decodable {
                    let id: String
                    let trainCatalogID: String
                    let isPendingIdentification: Bool
                    let isUnidentified: Bool
                    let spottedAt: Date
                    let latitude: Double?
                    let longitude: Double?
                    let stationOrLocationName: String?
                    let notes: String?
                    let tzNumber: String?
                    let hasPhoto: Bool
                    let pointsEarned: Int
                }
                struct StatsAfter: Decodable {
                    let totalScore: Int
                    let totalSpottings: Int
                    let unidentifiedSpottingCount: Int
                    let rarestSpotID: String?
                    let achievementValues: [String: Int]
                }
                let identifyReward: Reward
                let resultingSpotting: Resulting
                let statsAfter: StatsAfter
                let secondIdentifyError: String
            }
            let fixtureId: String
            let input: Input
            let expected: Expected
        }

        let fixture = try Self.loadJSON("shared/fixtures/gamification/g05_delayed_identification.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G05")

        let (_, context, byID) = try seededContext()
        let initial = fixture.input.initialSpotting
        let photo = initial.hasPhoto ? TestSupport.makeTestPhotoData(color: .blue) : nil
        let spot = SpottedTrain(
            id: try Self.parseUUID(initial.id),
            spottedAt: initial.spottedAt,
            latitude: initial.latitude,
            longitude: initial.longitude,
            stationOrLocationName: initial.stationOrLocationName,
            photoData: photo,
            notes: initial.notes,
            trainModel: nil,
            isPendingIdentification: initial.isPendingIdentification
        )
        context.insert(spot)
        try context.save()

        let targetTrain = try XCTUnwrap(byID[fixture.input.identifyAction.targetCatalogID])
        let reward = try SpottingService.identify(
            spot: spot,
            as: targetTrain,
            tzNumber: fixture.input.identifyAction.tzNumber,
            notes: fixture.input.identifyAction.notes,
            stationOrLocationName: fixture.input.identifyAction.stationOrLocationName,
            context: context
        )
        XCTAssertEqual(reward.isFirstCatch, fixture.expected.identifyReward.isFirstCatch)
        XCTAssertEqual(reward.isNewTzUnit, fixture.expected.identifyReward.isNewTzUnit)
        XCTAssertEqual(reward.earnedPoints, fixture.expected.identifyReward.earnedPoints)

        let res = fixture.expected.resultingSpotting
        XCTAssertEqual(spot.id, try Self.parseUUID(res.id))
        XCTAssertEqual(spot.trainModel?.catalogID, res.trainCatalogID)
        XCTAssertEqual(spot.isPendingIdentification, res.isPendingIdentification)
        XCTAssertEqual(spot.isUnidentified, res.isUnidentified)
        XCTAssertEqual(spot.spottedAt, res.spottedAt)
        XCTAssertEqual(spot.latitude, res.latitude)
        XCTAssertEqual(spot.longitude, res.longitude)
        XCTAssertEqual(spot.stationOrLocationName, res.stationOrLocationName)
        XCTAssertEqual(spot.notes, res.notes)
        XCTAssertEqual(spot.tzNumber, res.tzNumber)
        XCTAssertEqual(spot.photoData != nil, res.hasPhoto)
        XCTAssertEqual(spot.pointsEarned, res.pointsEarned)

        let allTrains = try context.fetch(FetchDescriptor<TrainModel>())
        let stats = StatsCalculator.computeStats(allTrains: allTrains, allSpottings: [spot])
        XCTAssertEqual(stats.totalScore, fixture.expected.statsAfter.totalScore)
        XCTAssertEqual(stats.totalSpottings, fixture.expected.statsAfter.totalSpottings)
        XCTAssertEqual(stats.unidentifiedSpottingCount, fixture.expected.statsAfter.unidentifiedSpottingCount)
        XCTAssertEqual(stats.rarestSpot?.id, try fixture.expected.statsAfter.rarestSpotID.map { try Self.parseUUID($0) })
        for (achID, value) in fixture.expected.statsAfter.achievementValues {
            XCTAssertEqual(stats.achievements.first(where: { $0.id == achID })?.currentValue, value, "Achievement \(achID)")
        }

        XCTAssertEqual(fixture.expected.secondIdentifyError, "alreadyIdentified")
        XCTAssertThrowsError(try SpottingService.identify(spot: spot, as: targetTrain, context: context)) { error in
            XCTAssertEqual(error as? SpottingService.SpottingError, .alreadyIdentified)
        }
    }

    // MARK: - G06: Unassign Spotting

    func testG06UnassignSpottingTransitionsToPendingAndClearsCover() throws {
        struct Fixture: Decodable {
            struct Input: Decodable {
                struct Initial: Decodable {
                    let id: String
                    let trainCatalogID: String
                    let spottedAt: Date
                    let hasPhoto: Bool
                    let isCustomCoverForTrain: Bool
                }
                struct Update: Decodable {
                    let trainCatalogID: String?
                    let stationOrLocationName: String?
                    let tzNumber: String?
                    let notes: String?
                    let hasPhoto: Bool
                }
                let initialSpotting: Initial
                let updateAction: Update
            }
            struct Expected: Decodable {
                let isUnidentified: Bool
                let isPendingIdentification: Bool
                let pointsEarned: Int
                let previousTrainCustomCoverCleared: Bool
                let previousTrainCustomCoverSpottingID: String?
                let totalScore: Int
                let totalSpottings: Int
                let unidentifiedSpottingCount: Int
            }
            let fixtureId: String
            let input: Input
            let expected: Expected
        }

        let fixture = try Self.loadJSON("shared/fixtures/gamification/g06_unassign_spotting.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G06")

        let (_, context, byID) = try seededContext()
        let train = try XCTUnwrap(byID[fixture.input.initialSpotting.trainCatalogID])
        let photo = fixture.input.initialSpotting.hasPhoto ? TestSupport.makeTestPhotoData(color: .red) : nil
        let spot = SpottedTrain(
            id: try Self.parseUUID(fixture.input.initialSpotting.id),
            spottedAt: fixture.input.initialSpotting.spottedAt,
            photoData: photo,
            trainModel: train
        )
        context.insert(spot)
        try context.save()

        if fixture.input.initialSpotting.isCustomCoverForTrain {
            try SpottingService.setCustomCover(spot, for: train, context: context)
            XCTAssertEqual(train.customCoverSpottingID, spot.id)
        }

        let nextTrain = fixture.input.updateAction.trainCatalogID.flatMap { byID[$0] }
        try SpottingService.updateSpotting(
            spot,
            trainModel: nextTrain,
            stationOrLocationName: fixture.input.updateAction.stationOrLocationName,
            tzNumber: fixture.input.updateAction.tzNumber,
            notes: fixture.input.updateAction.notes,
            spottedAt: fixture.input.initialSpotting.spottedAt,
            photoData: fixture.input.updateAction.hasPhoto ? photo : nil,
            context: context
        )

        XCTAssertEqual(spot.isUnidentified, fixture.expected.isUnidentified)
        XCTAssertEqual(spot.isPendingIdentification, fixture.expected.isPendingIdentification)
        XCTAssertEqual(spot.pointsEarned, fixture.expected.pointsEarned)
        XCTAssertEqual(train.customCoverSpottingID == nil, fixture.expected.previousTrainCustomCoverCleared)
        XCTAssertEqual(train.customCoverSpottingID?.uuidString, fixture.expected.previousTrainCustomCoverSpottingID)

        let allTrains = try context.fetch(FetchDescriptor<TrainModel>())
        let stats = StatsCalculator.computeStats(allTrains: allTrains, allSpottings: [spot])
        XCTAssertEqual(stats.totalScore, fixture.expected.totalScore)
        XCTAssertEqual(stats.totalSpottings, fixture.expected.totalSpottings)
        XCTAssertEqual(stats.unidentifiedSpottingCount, fixture.expected.unidentifiedSpottingCount)
    }

    // MARK: - G07: Legacy v2.0 Orphan

    func testG07LegacyV20OrphanKeeps50XPAfterEdit() throws {
        struct Fixture: Decodable {
            struct Input: Decodable {
                struct Initial: Decodable {
                    let id: String
                    let trainCatalogID: String?
                    let isPendingIdentification: Bool
                    let spottedAt: Date
                    let stationOrLocationName: String?
                    let notes: String?
                    let hasPhoto: Bool
                }
                struct Edit: Decodable {
                    let trainCatalogID: String?
                    let stationOrLocationName: String?
                    let tzNumber: String?
                    let notes: String?
                    let hasPhoto: Bool
                }
                let initialSpotting: Initial
                let editMetadataAction: Edit
            }
            struct Expected: Decodable {
                struct Before: Decodable {
                    let isLegacyUnlinked: Bool
                    let isUnidentified: Bool
                    let pointsEarned: Int
                    let totalScore: Int
                    let totalSpottings: Int
                    let unidentifiedSpottingCount: Int
                }
                struct After: Decodable {
                    let isLegacyUnlinked: Bool
                    let isUnidentified: Bool
                    let isPendingIdentification: Bool
                    let pointsEarned: Int
                    let stationOrLocationName: String?
                    let notes: String?
                }
                let beforeEdit: Before
                let afterEdit: After
            }
            let fixtureId: String
            let input: Input
            let expected: Expected
        }

        let fixture = try Self.loadJSON("shared/fixtures/gamification/g07_legacy_v20_orphan.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G07")

        let (_, context, byID) = try seededContext()
        let initial = fixture.input.initialSpotting
        let orphan = SpottedTrain(
            id: try Self.parseUUID(initial.id),
            spottedAt: initial.spottedAt,
            stationOrLocationName: initial.stationOrLocationName,
            photoData: initial.hasPhoto ? TestSupport.makeTestPhotoData(color: .gray) : nil,
            notes: initial.notes,
            trainModel: nil,
            isPendingIdentification: initial.isPendingIdentification
        )
        context.insert(orphan)
        try context.save()

        let allTrains = try context.fetch(FetchDescriptor<TrainModel>())
        let statsBefore = StatsCalculator.computeStats(allTrains: allTrains, allSpottings: [orphan])
        XCTAssertEqual(orphan.isLegacyUnlinked, fixture.expected.beforeEdit.isLegacyUnlinked)
        XCTAssertEqual(orphan.isUnidentified, fixture.expected.beforeEdit.isUnidentified)
        XCTAssertEqual(orphan.pointsEarned, fixture.expected.beforeEdit.pointsEarned)
        XCTAssertEqual(statsBefore.totalScore, fixture.expected.beforeEdit.totalScore)
        XCTAssertEqual(statsBefore.totalSpottings, fixture.expected.beforeEdit.totalSpottings)
        XCTAssertEqual(statsBefore.unidentifiedSpottingCount, fixture.expected.beforeEdit.unidentifiedSpottingCount)

        let edit = fixture.input.editMetadataAction
        let editTrain = edit.trainCatalogID.flatMap { byID[$0] }
        try SpottingService.updateSpotting(
            orphan,
            trainModel: editTrain,
            stationOrLocationName: edit.stationOrLocationName,
            tzNumber: edit.tzNumber,
            notes: edit.notes,
            spottedAt: initial.spottedAt,
            photoData: edit.hasPhoto ? TestSupport.makeTestPhotoData(color: .gray) : nil,
            context: context
        )

        XCTAssertEqual(orphan.isLegacyUnlinked, fixture.expected.afterEdit.isLegacyUnlinked)
        XCTAssertEqual(orphan.isUnidentified, fixture.expected.afterEdit.isUnidentified)
        XCTAssertEqual(orphan.isPendingIdentification, fixture.expected.afterEdit.isPendingIdentification)
        XCTAssertEqual(orphan.pointsEarned, fixture.expected.afterEdit.pointsEarned)
        XCTAssertEqual(orphan.stationOrLocationName, fixture.expected.afterEdit.stationOrLocationName)
        XCTAssertEqual(orphan.notes, fixture.expected.afterEdit.notes)
    }

    // MARK: - G08: Legacy BR 423 / 430 Migration & Step-by-Step Clarification

    func testG08Legacy423430StepByStepMigration() throws {
        struct Fixture: Decodable {
            struct Setup: Decodable {
                struct LegacyTrain: Decodable {
                    let catalogID: String
                    let seriesCode: String
                    let category: String
                    let rarity: String
                    let isLegacyEntry: Bool
                }
                struct Spotting: Decodable {
                    let id: String
                    let trainCatalogID: String
                    let rarity: String?
                    let spottedAt: Date
                    let tzNumber: String?
                    let stationOrLocationName: String?
                    let expectedPoints: Int?
                }
                let legacyTrain: LegacyTrain
                let otherSpottedLocalTransit: [Spotting]
                let legacySpottings: [Spotting]
            }
            struct Step: Decodable {
                struct Action: Decodable {
                    let type: String
                    let spottingID: String
                    let targetCatalogID: String
                }
                struct AchievementState: Decodable {
                    let currentValue: Int
                    let targetValue: Int
                    let isUnlocked: Bool
                }
                struct Expected: Decodable {
                    struct Reward: Decodable {
                        let isFirstCatch: Bool
                        let isNewTzUnit: Bool
                        let earnedPoints: Int
                    }
                    let identifyReward: Reward?
                    let legacyEntryExists: Bool
                    let legacySpotCount: Int
                    let br423SpotCount: Int
                    let br430SpotCount: Int
                    let totalTrainsInCatalog: Int
                    let uniqueTrainsSpotted: Int
                    let totalSpottings: Int
                    let spottingScore: Int
                    let legacySpottingPoints: [String: Int]?
                    let regioCommuter: AchievementState
                    let grossstadtkind: AchievementState
                    let userRank: String
                }
                let step: String
                let action: Action?
                let expected: Expected
            }
            let fixtureId: String
            let setup: Setup
            let steps: [Step]
        }

        let fixture = try Self.loadJSON("shared/fixtures/catalog/g08_legacy_423_430_migration.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G08")

        let (_, context, byID) = try seededContext()
        let legacySpec = fixture.setup.legacyTrain
        let legacy = TrainModel(
            seriesCode: legacySpec.seriesCode,
            commercialName: TrainCatalogData.legacyPlaceholder.commercialName,
            designation: TrainCatalogData.legacyPlaceholder.designation,
            rarity: try XCTUnwrap(Self.rarity(for: legacySpec.rarity)),
            category: try XCTUnwrap(Self.category(for: legacySpec.category)),
            overviewDescription: TrainCatalogData.legacyPlaceholder.overviewDescription,
            assetName: TrainCatalogData.legacyPlaceholder.assetName,
            maxSpeedKmH: TrainCatalogData.legacyPlaceholder.maxSpeedKmH,
            catalogID: legacySpec.catalogID,
            isLegacyEntry: legacySpec.isLegacyEntry
        )
        context.insert(legacy)

        var spottingsByID: [String: SpottedTrain] = [:]
        var allSpottings: [SpottedTrain] = []

        for s in fixture.setup.otherSpottedLocalTransit {
            let train = try XCTUnwrap(byID[s.trainCatalogID])
            if let rarityRaw = s.rarity {
                XCTAssertEqual(train.rarity, Self.rarity(for: rarityRaw))
            }
            let spot = SpottedTrain(
                id: try Self.parseUUID(s.id),
                spottedAt: s.spottedAt,
                tzNumber: s.tzNumber,
                stationOrLocationName: s.stationOrLocationName,
                trainModel: train
            )
            context.insert(spot)
            spottingsByID[s.id] = spot
            allSpottings.append(spot)
        }

        for s in fixture.setup.legacySpottings {
            let spot = SpottedTrain(
                id: try Self.parseUUID(s.id),
                spottedAt: s.spottedAt,
                tzNumber: s.tzNumber,
                stationOrLocationName: s.stationOrLocationName,
                trainModel: legacy
            )
            context.insert(spot)
            spottingsByID[s.id] = spot
            allSpottings.append(spot)
        }
        try context.save()

        for s in fixture.setup.otherSpottedLocalTransit {
            if let expectedPoints = s.expectedPoints {
                XCTAssertEqual(spottingsByID[s.id]?.pointsEarned, expectedPoints, "Expected points for \(s.trainCatalogID)")
            }
        }

        for step in fixture.steps {
            if let action = step.action {
                XCTAssertEqual(action.type, "identify")
                let spot = try XCTUnwrap(spottingsByID[action.spottingID])
                let targetTrain = try XCTUnwrap(byID[action.targetCatalogID])
                let reward = try SpottingService.identify(spot: spot, as: targetTrain, context: context)
                if let expectedReward = step.expected.identifyReward {
                    XCTAssertEqual(reward.isFirstCatch, expectedReward.isFirstCatch, "Step \(step.step)")
                    XCTAssertEqual(reward.isNewTzUnit, expectedReward.isNewTzUnit, "Step \(step.step)")
                    XCTAssertEqual(reward.earnedPoints, expectedReward.earnedPoints, "Step \(step.step)")
                }
            }

            let trains = try context.fetch(FetchDescriptor<TrainModel>())
            let legacyInStore = trains.first { $0.catalogID == legacySpec.catalogID }
            XCTAssertEqual(legacyInStore != nil, step.expected.legacyEntryExists, "Step \(step.step): legacyEntryExists")
            XCTAssertEqual(legacyInStore?.spottings.count ?? 0, step.expected.legacySpotCount, "Step \(step.step): legacySpotCount")
            XCTAssertEqual(trains.first(where: { $0.catalogID == "s_bahn_br423" })?.spotCount ?? 0, step.expected.br423SpotCount, "Step \(step.step): br423SpotCount")
            XCTAssertEqual(trains.first(where: { $0.catalogID == "s_bahn_br430" })?.spotCount ?? 0, step.expected.br430SpotCount, "Step \(step.step): br430SpotCount")

            if let legacyPoints = step.expected.legacySpottingPoints {
                for (id, expectedPts) in legacyPoints {
                    XCTAssertEqual(spottingsByID[id]?.pointsEarned, expectedPts, "Step \(step.step): legacy spot \(id)")
                }
            }

            let stats = StatsCalculator.computeStats(allTrains: trains, allSpottings: allSpottings)
            XCTAssertEqual(stats.totalTrainsInCatalog, step.expected.totalTrainsInCatalog, "Step \(step.step)")
            XCTAssertEqual(stats.uniqueTrainsSpotted, step.expected.uniqueTrainsSpotted, "Step \(step.step)")
            XCTAssertEqual(stats.totalSpottings, step.expected.totalSpottings, "Step \(step.step)")
            XCTAssertEqual(stats.spottingScore, step.expected.spottingScore, "Step \(step.step)")
            XCTAssertEqual(Self.rankID(for: stats.userRank), step.expected.userRank, "Step \(step.step)")

            let regio = try XCTUnwrap(stats.achievements.first { $0.id == "regio_commuter" })
            XCTAssertEqual(regio.currentValue, step.expected.regioCommuter.currentValue, "Step \(step.step): regio_commuter.currentValue")
            XCTAssertEqual(regio.targetValue, step.expected.regioCommuter.targetValue, "Step \(step.step): regio_commuter.targetValue")
            XCTAssertEqual(regio.isUnlocked, step.expected.regioCommuter.isUnlocked, "Step \(step.step): regio_commuter.isUnlocked")

            let stadt = try XCTUnwrap(stats.achievements.first { $0.id == "grossstadtkind" })
            XCTAssertEqual(stadt.currentValue, step.expected.grossstadtkind.currentValue, "Step \(step.step): grossstadtkind.currentValue")
            XCTAssertEqual(stadt.targetValue, step.expected.grossstadtkind.targetValue, "Step \(step.step): grossstadtkind.targetValue")
            XCTAssertEqual(stadt.isUnlocked, step.expected.grossstadtkind.isUnlocked, "Step \(step.step): grossstadtkind.isUnlocked")
        }
    }

    // MARK: - G09: BR 605 DMU Classification

    func testG09BR605NotCountedAsDMU() throws {
        struct Fixture: Decodable {
            struct Spotting: Decodable {
                let id: String
                let trainCatalogID: String
                let spottedAt: Date
                let expectedIsDMU: Bool
            }
            struct Input: Decodable {
                let spottingsStep1: [Spotting]
                let additionalSpottingStep2: Spotting
            }
            struct Expected: Decodable {
                struct Step1: Decodable {
                    let aufDemLandCurrentValue: Int
                    let aufDemLandUnlocked: Bool
                    let specialLuckUnlocked: Bool
                }
                struct Step2: Decodable {
                    let aufDemLandCurrentValue: Int
                    let aufDemLandUnlocked: Bool
                }
                let afterStep1: Step1
                let afterStep2: Step2
                let allCatalogDMUTrainIDs: [String]
            }
            let fixtureId: String
            let input: Input
            let expected: Expected
        }

        let fixture = try Self.loadJSON("shared/fixtures/gamification/g09_br605_dmu_classification.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G09")

        let (_, context, byID) = try seededContext()
        let actualDMUs = Set(TrainCatalogData.entries.filter(\.isDieselMultipleUnit).map(\.id))
        XCTAssertEqual(actualDMUs, Set(fixture.expected.allCatalogDMUTrainIDs))

        var spottings: [SpottedTrain] = []
        for s in fixture.input.spottingsStep1 {
            let train = try XCTUnwrap(byID[s.trainCatalogID])
            XCTAssertEqual(train.isDieselMultipleUnit, s.expectedIsDMU, "DMU flag for \(s.trainCatalogID)")
            let spot = SpottedTrain(id: try Self.parseUUID(s.id), spottedAt: s.spottedAt, trainModel: train)
            context.insert(spot)
            spottings.append(spot)
        }
        try context.save()

        let allTrains = try context.fetch(FetchDescriptor<TrainModel>())
        let stats1 = StatsCalculator.computeStats(allTrains: allTrains, allSpottings: spottings)
        let dmu1 = try XCTUnwrap(stats1.achievements.first { $0.id == "auf_dem_land" })
        let special1 = try XCTUnwrap(stats1.achievements.first { $0.id == "special_luck" })
        XCTAssertEqual(dmu1.currentValue, fixture.expected.afterStep1.aufDemLandCurrentValue)
        XCTAssertEqual(dmu1.isUnlocked, fixture.expected.afterStep1.aufDemLandUnlocked)
        XCTAssertEqual(special1.isUnlocked, fixture.expected.afterStep1.specialLuckUnlocked)

        let s2 = fixture.input.additionalSpottingStep2
        let train2 = try XCTUnwrap(byID[s2.trainCatalogID])
        XCTAssertEqual(train2.isDieselMultipleUnit, s2.expectedIsDMU)
        let spot2 = SpottedTrain(id: try Self.parseUUID(s2.id), spottedAt: s2.spottedAt, trainModel: train2)
        context.insert(spot2)
        try context.save()
        spottings.append(spot2)

        let stats2 = StatsCalculator.computeStats(allTrains: allTrains, allSpottings: spottings)
        let dmu2 = try XCTUnwrap(stats2.achievements.first { $0.id == "auf_dem_land" })
        XCTAssertEqual(dmu2.currentValue, fixture.expected.afterStep2.aufDemLandCurrentValue)
        XCTAssertEqual(dmu2.isUnlocked, fixture.expected.afterStep2.aufDemLandUnlocked)
    }

    // MARK: - G10: Achievements, Ranks & Level Boundaries

    func testG10AchievementsRanksAndLevelBoundaries() throws {
        struct Fixture: Decodable {
            struct LevelFormula: Decodable {
                struct Case: Decodable {
                    let totalScore: Int
                    let expectedLevel: Int
                }
                let levelStepXP: Int
                let minLevel: Int
                let testCases: [Case]
            }
            struct RankBoundary: Decodable {
                let totalScore: Int
                let expectedRankID: String
                let expectedRankTitle: String
                let expectedPointsToNextRank: Int?
            }
            struct RankDef: Decodable {
                let id: String
                let title: String
                let minScore: Int
                let iconSfSymbol: String
            }
            struct AchievementDef: Decodable {
                let id: String
                let title: String
                let description: String
                let targetValue: Int
                let dynamicTarget: String?
            }
            let fixtureId: String
            let levelFormula: LevelFormula
            let rankBoundaries: [RankBoundary]
            let ranks: [RankDef]
            let achievements: [AchievementDef]
        }

        let fixture = try Self.loadJSON("shared/fixtures/gamification/g10_achievements_and_ranks.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G10")

        let rules = SharedGamificationRules.current
        XCTAssertEqual(rules.progression.levelStepXP, fixture.levelFormula.levelStepXP)
        XCTAssertEqual(rules.progression.minLevel, fixture.levelFormula.minLevel)

        func makeStats(score: Int) -> TrainStats {
            TrainStats(
                totalSpottings: 0,
                uniqueTrainsSpotted: 0,
                uniqueTzCount: 0,
                totalTrainsInCatalog: 50,
                totalScore: score,
                spottingScore: score,
                bingoScore: 0,
                completedBingoTrips: 0,
                achievedBingos: 0,
                totalBingoIncidents: 0,
                completionPercentage: 0,
                categoryProgress: [],
                rarityCounts: [],
                rarestSpot: nil,
                achievements: []
            )
        }

        for tc in fixture.levelFormula.testCases {
            XCTAssertEqual(makeStats(score: tc.totalScore).level, tc.expectedLevel, "Level for score \(tc.totalScore)")
        }

        for boundary in fixture.rankBoundaries {
            let stats = makeStats(score: boundary.totalScore)
            XCTAssertEqual(Self.rankID(for: stats.userRank), boundary.expectedRankID, "Rank ID for score \(boundary.totalScore)")
            XCTAssertEqual(stats.userRank.displayName, boundary.expectedRankTitle, "Rank title for score \(boundary.totalScore)")
            XCTAssertEqual(stats.pointsToNextRank, boundary.expectedPointsToNextRank, "pointsToNextRank for score \(boundary.totalScore)")
        }

        XCTAssertEqual(UserRank.allCases.count, fixture.ranks.count)
        for (rankCase, expectedRank) in zip(UserRank.allCases, fixture.ranks) {
            XCTAssertEqual(Self.rankID(for: rankCase), expectedRank.id)
            XCTAssertEqual(rankCase.displayName, expectedRank.title)
            XCTAssertEqual(rankCase.minScore, expectedRank.minScore)
            XCTAssertEqual(rankCase.icon, expectedRank.iconSfSymbol)
        }

        let (_, context, _) = try seededContext()
        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        let stats = StatsCalculator.computeStats(allTrains: trains, allSpottings: [])
        XCTAssertEqual(stats.achievements.count, fixture.achievements.count)
        for (actual, expected) in zip(stats.achievements, fixture.achievements) {
            XCTAssertEqual(actual.id, expected.id)
            XCTAssertEqual(actual.title, expected.title)
            XCTAssertEqual(actual.description, expected.description)
            XCTAssertEqual(actual.targetValue, expected.targetValue, "Target for \(expected.id)")
            let rule = rules.achievement(forID: expected.id)
            XCTAssertEqual(rule?.dynamicTarget, expected.dynamicTarget, "dynamicTarget for \(expected.id)")
        }
    }

    // MARK: - G11: Tokenized Search (de_DE)

    func testG11TokenizedSearchDeDE() throws {
        struct Fixture: Decodable {
            struct SearchCase: Decodable {
                let id: String
                let query: String
                let mustInclude: [String]
                let mustExclude: [String]
            }
            let fixtureId: String
            let locale: String
            let cases: [SearchCase]
        }

        let fixture = try Self.loadJSON("shared/fixtures/search/g11_tokenized_search.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "G11")
        XCTAssertEqual(fixture.locale, "de_DE")

        let (_, context, _) = try seededContext()
        let active = SpottingService.activeCatalogTrains(from: try context.fetch(FetchDescriptor<TrainModel>()))
        XCTAssertEqual(active.count, 50)

        for tc in fixture.cases {
            let matchedIDs = Set(SpottingService.filteredTrains(activeTrains: active, searchText: tc.query).map(\.catalogID))
            for requiredID in tc.mustInclude {
                XCTAssertTrue(matchedIDs.contains(requiredID), "Case \(tc.id) ('\(tc.query)') must include \(requiredID)")
            }
            for excludedID in tc.mustExclude {
                XCTAssertFalse(matchedIDs.contains(excludedID), "Case \(tc.id) ('\(tc.query)') must exclude \(excludedID)")
            }
        }
    }

    // MARK: - Bingo Invariants & Board Generation

    func testBingoInvariantsAndBoardGeneration() throws {
        struct Fixture: Decodable {
            struct CatalogCounts: Decodable {
                let total: Int
                let byRarityArray: [Int]
                let byRarity: [String: Int]
                let categoryCount: Int
                let minItemsPerCategory: Int
                let categories: [String]
                let exclusivityGroupCount: Int
                let exclusivityGroups: [String]
                let rareHttpsSourceCount: Int
                let allowedSourceKinds: [String]
            }
            struct BoardConfig: Decodable {
                let gridSize: Int
                let chaos: Bool
                let totalCells: Int
                let jokerIndex: Int?
                let quotas: [Int]
                let minDistinctCategories: Int
            }
            let fixtureId: String
            let eligibleTrainScope: String
            let recentBoardsHistoryCount: Int
            let bingoBonusXP: Int
            let rarityOrder: [String]
            let rarityXP: [String: Int]
            let catalogCounts: CatalogCounts
            let iconBijectiveMap: [String: String]
            let validIncidentSfSymbols: [String]
            let jokerSfSymbol: String
            let boardConfigs: [BoardConfig]
        }

        let fixture = try Self.loadJSON("shared/fixtures/bingo/bingo_invariants.json", as: Fixture.self)
        XCTAssertEqual(fixture.fixtureId, "BINGO_INVARIANTS")
        XCTAssertEqual(BingoCatalog.expectedTrainScope, fixture.eligibleTrainScope)
        XCTAssertEqual(BingoCatalog.recentBoardsHistoryCount, fixture.recentBoardsHistoryCount)
        XCTAssertEqual(BingoCatalog.bingoBonusXP, fixture.bingoBonusXP)
        XCTAssertEqual(BingoCatalog.jokerPosition(for: 5), 12)
        XCTAssertEqual(BingoCatalog.jokerPosition(for: 3), -1)
        XCTAssertEqual(BingoCatalog.jokerPosition(for: 4), -1)

        // Rarity XP parity
        for rarity in BingoRarity.allCases {
            XCTAssertEqual(rarity.xpPoints, fixture.rarityXP[rarity.rawValue], "XP mismatch for \(rarity.rawValue)")
        }

        // Catalog counts
        let catalog = BingoCatalog.incidents
        XCTAssertEqual(catalog.count, fixture.catalogCounts.total)
        let rarityCounts = BingoRarity.allCases.map { r in catalog.filter { $0.rarity == r }.count }
        XCTAssertEqual(rarityCounts, fixture.catalogCounts.byRarityArray)
        for (rarityRaw, count) in fixture.catalogCounts.byRarity {
            XCTAssertEqual(catalog.filter { $0.rarity.rawValue == rarityRaw }.count, count)
        }

        let categories = Set(catalog.map(\.category))
        XCTAssertEqual(categories.count, fixture.catalogCounts.categoryCount)
        XCTAssertEqual(categories, Set(fixture.catalogCounts.categories))
        for cat in categories {
            XCTAssertGreaterThanOrEqual(catalog.filter { $0.category == cat }.count, fixture.catalogCounts.minItemsPerCategory, "Category \(cat)")
        }

        let groups = Set(catalog.compactMap(\.exclusivityGroup))
        XCTAssertEqual(groups.count, fixture.catalogCounts.exclusivityGroupCount)
        XCTAssertEqual(groups, Set(fixture.catalogCounts.exclusivityGroups))

        let rareItems = catalog.filter { $0.rarity == .rare }
        let validSources = rareItems.filter { item in
            guard let src = item.source else { return false }
            return src.url.scheme?.lowercased() == "https" && fixture.catalogCounts.allowedSourceKinds.contains(src.kind)
        }
        XCTAssertEqual(validSources.count, fixture.catalogCounts.rareHttpsSourceCount)

        // Bijective 8-icon map
        XCTAssertEqual(BingoCatalog.iconKeyToSfSymbol, fixture.iconBijectiveMap)
        XCTAssertEqual(SharedIconResolver.bingoSymbolMap, fixture.iconBijectiveMap)
        XCTAssertEqual(Set(BingoCatalog.iconKeyToSfSymbol.values).count, fixture.iconBijectiveMap.count)
        XCTAssertEqual(Set(BingoCatalog.iconKeyToSfSymbol.values), Set(fixture.validIncidentSfSymbols))
        for item in catalog {
            XCTAssertNotNil(BingoCatalog.iconKeyToSfSymbol[item.iconKey])
            XCTAssertEqual(item.iconName, BingoCatalog.iconKeyToSfSymbol[item.iconKey])
            XCTAssertEqual(item.legacySfSymbol, item.iconName)
        }

        // Board generation & replacement invariants (100 iterations per config to keep XCTest fast; bingo-check runs 1000)
        let iterationsPerConfig = 100
        let emptyGenerator = BingoBoardGenerator(catalog: catalog, recentIDs: [])
        let validSymbols = Set(fixture.validIncidentSfSymbols)

        func lines(for size: Int) -> [[Int]] {
            let rows = (0..<size).map { row in (0..<size).map { row * size + $0 } }
            let cols = (0..<size).map { col in (0..<size).map { $0 * size + col } }
            let d1 = (0..<size).map { $0 * (size + 1) }
            let d2 = (1...size).map { $0 * (size - 1) }
            return rows + cols + [d1, d2]
        }

        func assertBoardInvariants(_ board: [BingoIncident?], config: Fixture.BoardConfig, context: String) {
            XCTAssertEqual(board.count, config.totalCells, context)
            if let joker = config.jokerIndex {
                XCTAssertNil(board[joker], "\(context): expected joker nil slot at \(joker)")
            }
            let items = board.compactMap { $0 }
            XCTAssertEqual(items.count, config.jokerIndex == nil ? config.totalCells : config.totalCells - 1, context)
            XCTAssertEqual(Set(items.map(\.id)).count, items.count, "\(context): duplicate catalogID")
            XCTAssertEqual(Set(items.map(\.text)).count, items.count, "\(context): duplicate text")
            XCTAssertGreaterThanOrEqual(Set(items.map(\.category)).count, config.minDistinctCategories, "\(context): distinct categories")
            let usedGroups = items.compactMap(\.exclusivityGroup)
            XCTAssertEqual(Set(usedGroups).count, usedGroups.count, "\(context): duplicate exclusivityGroup")
            let counts = BingoRarity.allCases.map { r in items.filter { $0.rarity == r }.count }
            XCTAssertEqual(counts, config.quotas, "\(context): rarity quotas")
            XCTAssertTrue(items.allSatisfy { validSymbols.contains($0.iconName) }, "\(context): invalid iconName")

            let hasEasyLine = lines(for: config.gridSize).contains { line in
                line.allSatisfy { idx in
                    if idx == config.jokerIndex { return true }
                    guard let item = board[idx] else { return false }
                    return item.rarity == .everyday || item.rarity == .common
                }
            }
            XCTAssertTrue(hasEasyLine, "\(context): missing complete easy line")
        }

        for config in fixture.boardConfigs {
            XCTAssertEqual(emptyGenerator.quotas(size: config.gridSize, chaos: config.chaos), config.quotas)
            let boardLines = lines(for: config.gridSize)

            for i in 0..<iterationsPerConfig {
                var board = emptyGenerator.board(size: config.gridSize, chaos: config.chaos)
                assertBoardInvariants(board, config: config, context: "\(config.gridSize)x\(config.gridSize) chaos=\(config.chaos) iter=\(i)")

                // Also check single-cell replacement on every 10th board (preserving the easy line check & all other invariants)
                if i % 10 == 0 {
                    let replaceableIndices = board.indices.filter { idx in
                        guard idx != config.jokerIndex, let item = board[idx] else { return false }
                        let otherEasyLine = boardLines.contains { line in
                            !line.contains(idx) && line.allSatisfy { j in
                                j == config.jokerIndex || board[j]?.rarity == .everyday || board[j]?.rarity == .common
                            }
                        }
                        return otherEasyLine || item.rarity == .uncommon || item.rarity == .rare
                    }
                    if let targetIdx = replaceableIndices.first, let targetItem = board[targetIdx] {
                        let others = board.enumerated().compactMap { $0.offset == targetIdx ? nil : $0.element }
                        let replacement = emptyGenerator.replacement(
                            for: targetItem.rarity,
                            excluding: Set(board.compactMap { $0?.id }),
                            titles: Set(board.compactMap { $0?.text }),
                            groups: Set(others.compactMap(\.exclusivityGroup)),
                            otherThemes: Set(others.map(\.category)),
                            size: config.gridSize
                        )
                        let newItem = try XCTUnwrap(replacement, "Replacement failed for \(targetItem.id)")
                        board[targetIdx] = newItem
                        assertBoardInvariants(board, config: config, context: "After replacement \(config.gridSize)x\(config.gridSize) iter=\(i)")
                    }
                }
            }
        }

        // Verify recentBoardsHistoryCount == 3 exclusion window when enough candidates remain (3x3 realistic)
        var recentHistory: [[String]] = []
        for _ in 0..<fixture.recentBoardsHistoryCount {
            let gen = BingoBoardGenerator(catalog: catalog, recentIDs: Set(recentHistory.joined()))
            let board = gen.board(size: 3, chaos: false)
            let ids = board.compactMap { $0?.id }
            XCTAssertTrue(Set(ids).isDisjoint(with: Set(recentHistory.joined())), "Recent board IDs must not repeat when candidates suffice")
            recentHistory.append(ids)
        }
        XCTAssertEqual(recentHistory.count, 3)

        // Verify joker cell exclusion from XP & checkedIncidentsCount
        let jokerGame = BingoGame(
            gridSize: 5,
            isBingoAchieved: true,
            cells: [
                BingoCell(text: "FREIFELD", iconName: fixture.jokerSfSymbol, rarityRaw: BingoRarity.everyday.rawValue, isChecked: true, isJoker: true, positionIndex: 12)
            ]
        )
        XCTAssertEqual(jokerGame.checkedIncidentsCount, 0)
        XCTAssertEqual(jokerGame.earnedXP, fixture.bingoBonusXP)
    }

    // MARK: - G12: Backup Fixtures (v1, v2 roundtrip, rollback, dangling/duplicates)

    func testG12BackupFixtures() throws {
        struct ExpectedFile: Decodable {
            struct Summary: Decodable {
                let importedSpottings: Int
                let importedBingos: Int
                let restoredCustomCovers: Int
            }
            struct SpottingExpectation: Decodable {
                let id: String
                let resolvedCatalogID: String?
                let isLegacyEntry: Bool?
                let category: String?
                let isPendingIdentification: Bool?
                let isLegacyUnlinked: Bool?
                let isUnidentified: Bool?
                let hasPhoto: Bool?
                let isCustomCoverForTrain: Bool?
                let pointsEarned: Int
            }
            struct BingoExpectation: Decodable {
                let id: String
                let gridSize: Int
                let isArchived: Bool
                let isBingoAchieved: Bool
                let checkedIncidentsCount: Int
                let earnedXP: Int
            }
            struct Entry: Decodable {
                let schemaVersion: Int
                let shouldSucceed: Bool
                let firstImportSummary: Summary?
                let reimportSummary: Summary?
                let spottingExpectations: [SpottingExpectation]?
                let bingoExpectations: [BingoExpectation]?
                let spottingScore: Int?
                let bingoScore: Int?
                let totalScore: Int?
                let br423MustRemainUnspotted: Bool?
                let br430MustRemainUnspotted: Bool?
                let orphanLegacyEntryCount: Int?
                let expectedBehavior: String?
                let importedSpottingsAfterError: Int?
                let importedBingosAfterError: Int?
                let existingDataMustBeUnchanged: Bool?
            }
            let fixtureId: String
            let files: [String: Entry]
        }

        let expected = try Self.loadJSON("shared/fixtures/backups/g12_expected.json", as: ExpectedFile.self)
        XCTAssertEqual(expected.fixtureId, "G12")
        XCTAssertEqual(expected.files.count, 4)

        for filename in expected.files.keys.sorted() {
            let spec = try XCTUnwrap(expected.files[filename])
            let data = try Self.loadData("shared/fixtures/backups/\(filename)")
            let (_, context, byID) = try seededContext()

            if spec.shouldSucceed {
                let summary1 = try BackupService.importBackup(from: data, context: context)
                if let expSum1 = spec.firstImportSummary {
                    XCTAssertEqual(summary1.importedSpottings, expSum1.importedSpottings, filename)
                    XCTAssertEqual(summary1.importedBingos, expSum1.importedBingos, filename)
                    XCTAssertEqual(summary1.restoredCustomCovers, expSum1.restoredCustomCovers, filename)
                }

                let trains = try context.fetch(FetchDescriptor<TrainModel>())
                let spottings = try context.fetch(FetchDescriptor<SpottedTrain>())
                let bingos = try context.fetch(FetchDescriptor<BingoGame>())

                if let spottingExps = spec.spottingExpectations {
                    for sExp in spottingExps {
                        let uuid = try Self.parseUUID(sExp.id)
                        let spot = try XCTUnwrap(spottings.first { $0.id == uuid }, "\(filename): missing spotting \(sExp.id)")
                        XCTAssertEqual(spot.trainModel?.catalogID, sExp.resolvedCatalogID, "\(filename): \(sExp.id) catalogID")
                        if let isLegacy = sExp.isLegacyEntry {
                            XCTAssertEqual(spot.trainModel?.isLegacyEntry, isLegacy, "\(filename): \(sExp.id) isLegacyEntry")
                        }
                        if let catRaw = sExp.category {
                            XCTAssertEqual(spot.trainModel?.category, Self.category(for: catRaw), "\(filename): \(sExp.id) category")
                        }
                        if let pending = sExp.isPendingIdentification {
                            XCTAssertEqual(spot.isPendingIdentification, pending, "\(filename): \(sExp.id) isPendingIdentification")
                        }
                        if let orphan = sExp.isLegacyUnlinked {
                            XCTAssertEqual(spot.isLegacyUnlinked, orphan, "\(filename): \(sExp.id) isLegacyUnlinked")
                        }
                        if let unid = sExp.isUnidentified {
                            XCTAssertEqual(spot.isUnidentified, unid, "\(filename): \(sExp.id) isUnidentified")
                        }
                        if let hasPhoto = sExp.hasPhoto {
                            XCTAssertEqual(spot.photoData != nil, hasPhoto, "\(filename): \(sExp.id) hasPhoto")
                        }
                        if let isCover = sExp.isCustomCoverForTrain {
                            XCTAssertEqual(spot.trainModel?.customCoverSpottingID == spot.id, isCover, "\(filename): \(sExp.id) isCustomCover")
                        }
                        XCTAssertEqual(spot.pointsEarned, sExp.pointsEarned, "\(filename): \(sExp.id) pointsEarned")
                    }
                }

                if let bingoExps = spec.bingoExpectations {
                    for bExp in bingoExps {
                        let uuid = try Self.parseUUID(bExp.id)
                        let game = try XCTUnwrap(bingos.first { $0.id == uuid }, "\(filename): missing bingo \(bExp.id)")
                        XCTAssertEqual(game.gridSize, bExp.gridSize, filename)
                        XCTAssertEqual(game.isArchived, bExp.isArchived, filename)
                        XCTAssertEqual(game.isBingoAchieved, bExp.isBingoAchieved, filename)
                        XCTAssertEqual(game.checkedIncidentsCount, bExp.checkedIncidentsCount, filename)
                        XCTAssertEqual(game.earnedXP, bExp.earnedXP, filename)
                    }
                }

                let stats = StatsCalculator.computeStats(allTrains: trains, allSpottings: spottings, bingoGames: bingos)
                if let expSpotScore = spec.spottingScore {
                    XCTAssertEqual(stats.spottingScore, expSpotScore, "\(filename): spottingScore")
                }
                if let expBingoScore = spec.bingoScore {
                    XCTAssertEqual(stats.bingoScore, expBingoScore, "\(filename): bingoScore")
                }
                if let expTotalScore = spec.totalScore {
                    XCTAssertEqual(stats.totalScore, expTotalScore, "\(filename): totalScore")
                }

                if spec.br423MustRemainUnspotted == true {
                    XCTAssertFalse(trains.first(where: { $0.catalogID == "s_bahn_br423" })?.isSpotted ?? true, filename)
                }
                if spec.br430MustRemainUnspotted == true {
                    XCTAssertFalse(trains.first(where: { $0.catalogID == "s_bahn_br430" })?.isSpotted ?? true, filename)
                }
                if let expOrphanLegacy = spec.orphanLegacyEntryCount {
                    XCTAssertEqual(trains.filter(\.isLegacyEntry).count, expOrphanLegacy, "\(filename): orphanLegacyEntryCount")
                }

                if let expReimport = spec.reimportSummary {
                    let summary2 = try BackupService.importBackup(from: data, context: context)
                    XCTAssertEqual(summary2.importedSpottings, expReimport.importedSpottings, "\(filename): reimport spottings")
                    XCTAssertEqual(summary2.importedBingos, expReimport.importedBingos, "\(filename): reimport bingos")
                    XCTAssertEqual(summary2.restoredCustomCovers, expReimport.restoredCustomCovers, "\(filename): reimport covers")
                }
            } else {
                XCTAssertEqual(spec.expectedBehavior, "atomic_rollback", filename)
                // Seed an existing spotting to prove failed import leaves existing data untouched
                let ice = try XCTUnwrap(byID["ice_3neo"])
                let (existingSpot, _) = try SpottingService.saveSpotting(for: ice, notes: "Bestand", context: context)

                XCTAssertThrowsError(try BackupService.importBackup(from: data, context: context), filename)

                let remainingSpottings = try context.fetch(FetchDescriptor<SpottedTrain>())
                let remainingBingos = try context.fetch(FetchDescriptor<BingoGame>())
                XCTAssertEqual(remainingBingos.count, spec.importedBingosAfterError ?? 0, filename)
                if spec.existingDataMustBeUnchanged == true {
                    XCTAssertEqual(remainingSpottings.count, 1 + (spec.importedSpottingsAfterError ?? 0), filename)
                    XCTAssertEqual(remainingSpottings.first?.id, existingSpot.id, filename)
                    XCTAssertEqual(remainingSpottings.first?.notes, "Bestand", filename)
                }
            }
        }
    }

    // MARK: - Extra Phase-B Safety Test

    func testPhaseBResourceValidationSafety() throws {
        // 1. Live bundled catalog and all shared resources pass strict validation cleanly
        XCTAssertNil(TrainCatalogData.validationError)
        XCTAssertNoThrow(try SharedResourceLoader.validateAllResources())
        let validCatalog = try TrainCatalogData.requireValidCatalog()
        XCTAssertEqual(validCatalog.schemaVersion, SharedResourceLoader.expectedSchemaVersion)
        XCTAssertFalse(validCatalog.trains.isEmpty)
        XCTAssertFalse(validCatalog.trains.contains { $0.catalogID == validCatalog.legacy423430CatalogID })
        XCTAssertEqual(validCatalog.trains.count, 50)

        // 2. Real production BingoCatalog.decode(from:) rejects corrupt JSON, wrong schemaVersion,
        //    invalid eligibleTrainScope, unknown iconKey, and mismatched legacySfSymbol
        let validBingoData = try Self.loadData("shared/bingo/incidents.json")
        let decodedBingo = try BingoCatalog.decode(from: validBingoData)
        XCTAssertEqual(decodedBingo.count, 240)

        XCTAssertThrowsError(try BingoCatalog.decode(from: Data("{not-json".utf8)))

        func mutateJSON(_ data: Data, _ transform: (inout [String: Any]) -> Void) throws -> Data {
            var dict = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
            transform(&dict)
            return try JSONSerialization.data(withJSONObject: dict)
        }

        let wrongVersionBingo = try mutateJSON(validBingoData) { $0["schemaVersion"] = 99 }
        XCTAssertThrowsError(try BingoCatalog.decode(from: wrongVersionBingo))

        let wrongScopeBingo = try mutateJSON(validBingoData) { $0["eligibleTrainScope"] = "ALL_TRAINS" }
        XCTAssertThrowsError(try BingoCatalog.decode(from: wrongScopeBingo))

        let unknownIconBingo = try mutateJSON(validBingoData) { dict in
            if var items = dict["incidents"] as? [[String: Any]], !items.isEmpty {
                items[0]["iconKey"] = "nonexistent_icon_key"
                dict["incidents"] = items
            }
        }
        XCTAssertThrowsError(try BingoCatalog.decode(from: unknownIconBingo))

        let mismatchedSymbolBingo = try mutateJSON(validBingoData) { dict in
            if var items = dict["incidents"] as? [[String: Any]], !items.isEmpty {
                items[0]["legacySfSymbol"] = "wrong.symbol"
                dict["incidents"] = items
            }
        }
        XCTAssertThrowsError(try BingoCatalog.decode(from: mismatchedSymbolBingo))

        // 3. Direct negative tests of production SharedResourceLoader.decodeTrainCatalog(from:validAssetNames:legacyAssetNames:)
        let validPhotoData = try Self.loadData("shared/catalog/photos.json")
        let validPhotos = try SharedResourceLoader.decodePhotoCatalog(from: validPhotoData)
        let validAssetNames = Set(validPhotos.photos.map(\.assetName))
        let legacyAssetNames = Set(validPhotos.photos.filter(\.isLegacyAsset).map(\.assetName))
        XCTAssertTrue(legacyAssetNames.contains("et_423"))

        let validTrainData = try Self.loadData("shared/catalog/trains.json")
        let decodedTrain = try SharedResourceLoader.decodeTrainCatalog(
            from: validTrainData,
            validAssetNames: validAssetNames,
            legacyAssetNames: legacyAssetNames
        )
        XCTAssertEqual(decodedTrain.trains.count, 50)

        // Corrupt JSON
        XCTAssertThrowsError(try SharedResourceLoader.decodeTrainCatalog(from: Data("{not-json".utf8))) { error in
            guard case CatalogLoadError.decodeFailed = error else {
                return XCTFail("Expected decodeFailed, got \(error)")
            }
        }

        // Wrong schemaVersion
        let wrongVersionTrainData = try mutateJSON(validTrainData) { $0["schemaVersion"] = 2 }
        XCTAssertThrowsError(try SharedResourceLoader.decodeTrainCatalog(from: wrongVersionTrainData)) { error in
            guard case CatalogLoadError.unsupportedSchemaVersion(_, let found, let expected) = error else {
                return XCTFail("Expected unsupportedSchemaVersion, got \(error)")
            }
            XCTAssertEqual(found, 2)
            XCTAssertEqual(expected, SharedResourceLoader.expectedSchemaVersion)
        }

        // Empty catalog
        let emptyTrainsData = try mutateJSON(validTrainData) { $0["trains"] = [] }
        XCTAssertThrowsError(try SharedResourceLoader.decodeTrainCatalog(from: emptyTrainsData)) { error in
            guard case CatalogLoadError.emptyCatalog = error else {
                return XCTFail("Expected emptyCatalog, got \(error)")
            }
        }

        // Duplicate catalogID
        let dupTrainData = try mutateJSON(validTrainData) { dict in
            if var trains = dict["trains"] as? [[String: Any]], let first = trains.first {
                trains.append(first)
                dict["trains"] = trains
            }
        }
        XCTAssertThrowsError(try SharedResourceLoader.decodeTrainCatalog(from: dupTrainData)) { error in
            guard case CatalogLoadError.duplicateCatalogID = error else {
                return XCTFail("Expected duplicateCatalogID, got \(error)")
            }
        }

        // Legacy placeholder ID inside active trains
        let legacyInjectedData = try mutateJSON(validTrainData) { dict in
            if var trains = dict["trains"] as? [[String: Any]], var sample = trains.first {
                sample["catalogID"] = SharedResourceLoader.canonicalLegacy423430ID
                trains.append(sample)
                dict["trains"] = trains
            }
        }
        XCTAssertThrowsError(try SharedResourceLoader.decodeTrainCatalog(from: legacyInjectedData)) { error in
            guard case CatalogLoadError.legacyIDPresentInActiveTrains = error else {
                return XCTFail("Expected legacyIDPresentInActiveTrains, got \(error)")
            }
        }

        // Broken legacySeriesCodeToCatalogID reference
        let brokenLegacyRefData = try mutateJSON(validTrainData) { dict in
            if var legacyMap = dict["legacySeriesCodeToCatalogID"] as? [String: String] {
                legacyMap["BR 999"] = "nonexistent_catalog_id"
                dict["legacySeriesCodeToCatalogID"] = legacyMap
            }
        }
        XCTAssertThrowsError(try SharedResourceLoader.decodeTrainCatalog(from: brokenLegacyRefData)) { error in
            guard case CatalogLoadError.invalidReference = error else {
                return XCTFail("Expected invalidReference, got \(error)")
            }
        }

        // Missing photo asset reference
        let missingAssetRefData = try mutateJSON(validTrainData) { dict in
            if var trains = dict["trains"] as? [[String: Any]], !trains.isEmpty {
                trains[0]["assetName"] = "nonexistent_photo_asset"
                dict["trains"] = trains
            }
        }
        XCTAssertThrowsError(
            try SharedResourceLoader.decodeTrainCatalog(
                from: missingAssetRefData,
                validAssetNames: validAssetNames,
                legacyAssetNames: legacyAssetNames
            )
        ) { error in
            guard case CatalogLoadError.invalidReference = error else {
                return XCTFail("Expected invalidReference, got \(error)")
            }
        }

        // Active train referencing legacy photo asset (et_423)
        let legacyAssetRefData = try mutateJSON(validTrainData) { dict in
            if var trains = dict["trains"] as? [[String: Any]], !trains.isEmpty {
                trains[0]["galleryAssetNames"] = ["et_423"]
                dict["trains"] = trains
            }
        }
        XCTAssertThrowsError(
            try SharedResourceLoader.decodeTrainCatalog(
                from: legacyAssetRefData,
                validAssetNames: validAssetNames,
                legacyAssetNames: legacyAssetNames
            )
        ) { error in
            guard case CatalogLoadError.invalidReference = error else {
                return XCTFail("Expected invalidReference, got \(error)")
            }
        }

        // 4. Direct negative tests of decodePhotoCatalog(from:)
        XCTAssertThrowsError(try SharedResourceLoader.decodePhotoCatalog(from: Data("{bad".utf8)))
        let wrongVersionPhoto = try mutateJSON(validPhotoData) { $0["schemaVersion"] = 7 }
        XCTAssertThrowsError(try SharedResourceLoader.decodePhotoCatalog(from: wrongVersionPhoto))
        let dupPhoto = try mutateJSON(validPhotoData) { dict in
            if var photos = dict["photos"] as? [[String: Any]], let first = photos.first {
                photos.append(first)
                dict["photos"] = photos
            }
        }
        XCTAssertThrowsError(try SharedResourceLoader.decodePhotoCatalog(from: dupPhoto)) { error in
            guard case CatalogLoadError.duplicateAssetName = error else {
                return XCTFail("Expected duplicateAssetName, got \(error)")
            }
        }
        let badFocalPhoto = try mutateJSON(validPhotoData) { dict in
            if var photos = dict["photos"] as? [[String: Any]], !photos.isEmpty {
                photos[0]["focalPoint"] = ["x": 1.5, "y": 0.5]
                dict["photos"] = photos
            }
        }
        XCTAssertThrowsError(try SharedResourceLoader.decodePhotoCatalog(from: badFocalPhoto)) { error in
            guard case CatalogLoadError.invalidFocalPoint = error else {
                return XCTFail("Expected invalidFocalPoint, got \(error)")
            }
        }

        // 5. Direct negative tests of decodeGamificationRules(from:)
        let validGamData = try Self.loadData("shared/rules/gamification.json")
        XCTAssertNoThrow(try SharedResourceLoader.decodeGamificationRules(from: validGamData))
        XCTAssertThrowsError(try SharedResourceLoader.decodeGamificationRules(from: Data("{bad".utf8)))
        let wrongVersionGam = try mutateJSON(validGamData) { $0["schemaVersion"] = 99 }
        XCTAssertThrowsError(try SharedResourceLoader.decodeGamificationRules(from: wrongVersionGam))
        let badScopeGam = try mutateJSON(validGamData) { dict in
            if var bingo = dict["bingo"] as? [String: Any] {
                bingo["eligibleTrainScope"] = "ALL"
                dict["bingo"] = bingo
            }
        }
        XCTAssertThrowsError(try SharedResourceLoader.decodeGamificationRules(from: badScopeGam))
        let badQuotaGam = try mutateJSON(validGamData) { dict in
            if var bingo = dict["bingo"] as? [String: Any],
               var quotas = bingo["quotas"] as? [String: Any],
               var q3 = quotas["3"] as? [String: Any] {
                q3["realistic"] = [1, 1, 1, 1]
                quotas["3"] = q3
                bingo["quotas"] = quotas
                dict["bingo"] = bingo
            }
        }
        XCTAssertThrowsError(try SharedResourceLoader.decodeGamificationRules(from: badQuotaGam))

        // 6. Direct negative tests of decodeDesignTokens(from:)
        let validTokensData = try Self.loadData("shared/design/tokens.json")
        XCTAssertNoThrow(try SharedResourceLoader.decodeDesignTokens(from: validTokensData))
        XCTAssertThrowsError(try SharedResourceLoader.decodeDesignTokens(from: Data("{bad".utf8)))
        let wrongVersionTokens = try mutateJSON(validTokensData) { $0["schemaVersion"] = 5 }
        XCTAssertThrowsError(try SharedResourceLoader.decodeDesignTokens(from: wrongVersionTokens))
        let badRGBATokens = try mutateJSON(validTokensData) { dict in
            if var colors = dict["colors"] as? [String: Any],
               var solid = colors["solid"] as? [String: Any],
               var sig = solid["signalRed"] as? [String: Any] {
                sig["rgba"] = [1.5, 0.0, 0.0, 1.0]
                solid["signalRed"] = sig
                colors["solid"] = solid
                dict["colors"] = colors
            }
        }
        XCTAssertThrowsError(try SharedResourceLoader.decodeDesignTokens(from: badRGBATokens))

        // Verify DataSeeder succeeds with live valid catalog and is idempotent
        let (_, context, _) = try seededContext()
        try DataSeeder.seedCatalogIfNeeded(context: context)
        let active = SpottingService.activeCatalogTrains(from: try context.fetch(FetchDescriptor<TrainModel>()))
        XCTAssertEqual(active.count, 50)
        XCTAssertFalse(active.contains { $0.catalogID == SharedResourceLoader.canonicalLegacy423430ID })
    }

    // MARK: - Extra Asset / Resolver Parity Test

    func testFocalPointAndIconColorResolverParity() throws {
        // 1. Focal point parity against shared/catalog/photos.json (107 photos, 34 non-center overrides)
        let photoCatalog = try Self.loadJSON("shared/catalog/photos.json", as: SharedResourceLoader.PhotoCatalogDTO.self)
        XCTAssertEqual(photoCatalog.photos.count, 107)

        let nonCenterPhotos = photoCatalog.photos.filter { $0.focalPoint.x != 0.5 || $0.focalPoint.y != 0.5 }
        XCTAssertEqual(nonCenterPhotos.count, 34)

        for photo in photoCatalog.photos {
            let actual = TrainCatalogData.focalPoint(for: photo.assetName)
            XCTAssertEqual(actual.x, photo.focalPoint.x, accuracy: 1e-9, "focalPoint.x for \(photo.assetName)")
            XCTAssertEqual(actual.y, photo.focalPoint.y, accuracy: 1e-9, "focalPoint.y for \(photo.assetName)")
            XCTAssertNotNil(TrainCatalogData.photoCatalog[photo.assetName], "Missing photoCatalog entry \(photo.assetName)")
        }

        // Unknown asset falls back to .center
        let fallback = TrainCatalogData.focalPoint(for: "__unknown_nonexistent_asset__")
        XCTAssertEqual(fallback.x, UnitPoint.center.x, accuracy: 1e-9)
        XCTAssertEqual(fallback.y, UnitPoint.center.y, accuracy: 1e-9)

        // 2. Schema x-sf-symbol-map helper
        struct SchemaSymbolMap: Decodable {
            let symbolMap: [String: String]
            enum CodingKeys: String, CodingKey {
                case symbolMap = "x-sf-symbol-map"
            }
        }

        // 2a. Spotter feature iconKeys (shared/catalog/trains.json & shared/schemas/train.schema.json)
        let trainSchema = try Self.loadJSON("shared/schemas/train.schema.json", as: SchemaSymbolMap.self)
        XCTAssertEqual(SharedIconResolver.spotterSymbolMap, trainSchema.symbolMap)

        let trainCatalog = try Self.loadJSON("shared/catalog/trains.json", as: SharedResourceLoader.TrainCatalogDTO.self)
        let trainIconKeys = Set(
            trainCatalog.legacyPlaceholder.spotterFeatures.map(\.iconKey) +
            trainCatalog.trains.flatMap { $0.spotterFeatures.map(\.iconKey) }
        )
        XCTAssertFalse(trainIconKeys.isEmpty)
        for key in trainIconKeys {
            let mapped = try XCTUnwrap(SharedIconResolver.spotterSymbolMap[key], "Unknown spotter iconKey: \(key)")
            XCTAssertEqual(SharedIconResolver.spotterSymbol(for: key), mapped)
        }

        // 2b. Bingo incident iconKeys (shared/bingo/incidents.json & shared/schemas/bingo.schema.json)
        let bingoSchema = try Self.loadJSON("shared/schemas/bingo.schema.json", as: SchemaSymbolMap.self)
        XCTAssertEqual(SharedIconResolver.bingoSymbolMap, bingoSchema.symbolMap)
        XCTAssertEqual(BingoCatalog.iconKeyToSfSymbol, bingoSchema.symbolMap)

        let bingoPayload = try Self.loadJSON("shared/bingo/incidents.json", as: BingoCatalogPayload.self)
        for incident in bingoPayload.incidents {
            let mapped = try XCTUnwrap(SharedIconResolver.bingoSymbolMap[incident.iconKey], "Unknown bingo iconKey: \(incident.iconKey)")
            XCTAssertEqual(SharedIconResolver.bingoSymbol(for: incident.iconKey), mapped)
            XCTAssertEqual(BingoCatalog.symbol(for: incident.iconKey), mapped)
            XCTAssertEqual(incident.legacySfSymbol, mapped)
        }

        // 2c. Gamification rank & achievement iconKeys + achievement colorKeys
        let gamSchema = try Self.loadJSON("shared/schemas/gamification.schema.json", as: SchemaSymbolMap.self)
        XCTAssertEqual(SharedIconResolver.gamificationSymbolMap, gamSchema.symbolMap)

        let gamRules = try Self.loadJSON("shared/rules/gamification.json", as: SharedResourceLoader.GamificationRulesDTO.self)
        let gamIconKeys = Set(gamRules.progression.ranks.map(\.iconKey) + gamRules.achievements.map(\.iconKey))
        XCTAssertFalse(gamIconKeys.isEmpty)
        for key in gamIconKeys {
            let mapped = try XCTUnwrap(SharedIconResolver.gamificationSymbolMap[key], "Unknown gamification iconKey: \(key)")
            XCTAssertEqual(SharedIconResolver.gamificationSymbol(for: key), mapped)
        }

        let canonicalColorKeys: Set<String> = [
            "blue", "teal", "red", "green", "orange", "purple", "indigo", "yellow", "mint", "brown", "cyan"
        ]
        for ach in gamRules.achievements {
            XCTAssertTrue(canonicalColorKeys.contains(ach.colorKey), "Unknown achievement colorKey: \(ach.colorKey) for \(ach.id)")
            // Exercise resolver directly so it cannot crash or return unexpectedly empty
            _ = SharedColorResolver.color(for: ach.colorKey)
        }
    }
}
