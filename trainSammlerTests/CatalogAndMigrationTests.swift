import XCTest
import SwiftData
@testable import trainSammler

@MainActor
final class CatalogAndMigrationTests: XCTestCase {
    func testCatalogHas50UniqueActiveEntriesAndValidBreakdown() throws {
        let entries = TrainCatalogData.entries
        XCTAssertEqual(entries.count, 50)
        XCTAssertEqual(Set(entries.map(\.id)).count, 50)
        XCTAssertEqual(TrainCatalogData.entriesByID.count, 50)

        XCTAssertEqual(entries.filter { $0.category == .special }.count, 6)
        XCTAssertEqual(entries.filter { $0.category == .highSpeed }.count, 19)
        XCTAssertEqual(entries.filter { $0.category == .regional }.count, 18)
        XCTAssertEqual(entries.filter { $0.category == .sBahn }.count, 7)

        // Broken legacy et_423 asset must never be used for s_bahn_br423
        let br423 = try XCTUnwrap(TrainCatalogData.entriesByID["s_bahn_br423"])
        XCTAssertEqual(br423.assetName, "s_bahn_br423")
        XCTAssertFalse(br423.galleryAssetNames.contains("et_423"))

        // Every gallery asset must exist in photoCatalog
        for entry in entries {
            XCTAssertFalse(entry.galleryAssetNames.isEmpty, "Gallery empty for \(entry.id)")
            for asset in entry.galleryAssetNames {
                XCTAssertNotNil(TrainCatalogData.photoCatalog[asset], "Missing photoCatalog entry \(asset) for \(entry.id)")
            }
            XCTAssertFalse(entry.spotterFeatures.isEmpty, "SpotterFeatures empty for \(entry.id)")
        }
    }

    func testRepeatedSeedingIsIdempotent() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext

        try DataSeeder.seedCatalogIfNeeded(context: context)
        let firstFetch = try context.fetch(FetchDescriptor<TrainModel>())
        XCTAssertEqual(firstFetch.count, 50)
        XCTAssertEqual(SpottingService.activeCatalogTrains(from: firstFetch).count, 50)

        try DataSeeder.seedCatalogIfNeeded(context: context)
        let secondFetch = try context.fetch(FetchDescriptor<TrainModel>())
        XCTAssertEqual(secondFetch.count, 50)
        XCTAssertEqual(Set(secondFetch.map(\.catalogID)).count, 50)
    }

    func testSeedingUpdatesExistingV20EntryAndPreservesSpottingsAndCover() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext

        let legacyIce = TrainModel(
            seriesCode: "BR 408",
            commercialName: "Alter Name",
            designation: "Alte Bezeichnung",
            rarity: .common,
            category: .highSpeed,
            overviewDescription: "Alt",
            assetName: "old_asset",
            maxSpeedKmH: 250,
            catalogID: "",
            isLegacyEntry: false
        )
        context.insert(legacyIce)

        let photo = TestSupport.makeTestPhotoData(color: .systemBlue)
        let spot = SpottedTrain(
            spottedAt: Date(timeIntervalSince1970: 1_700_000_000),
            tzNumber: "Tz 8012",
            stationOrLocationName: "Köln Hbf",
            photoData: photo,
            notes: "Behalten",
            trainModel: legacyIce
        )
        context.insert(spot)
        legacyIce.customCoverSpottingID = spot.id
        try context.save()

        try DataSeeder.seedCatalogIfNeeded(context: context)

        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        XCTAssertEqual(trains.count, 50)

        let migrated = try XCTUnwrap(trains.first { $0.catalogID == "ice_3neo" })
        XCTAssertEqual(migrated.id, legacyIce.id)
        XCTAssertEqual(migrated.commercialName, "ICE 3neo")
        XCTAssertEqual(migrated.rarity, .rare)
        XCTAssertEqual(migrated.maxSpeedKmH, 320)
        XCTAssertEqual(migrated.spottings.count, 1)
        XCTAssertEqual(migrated.customCoverSpotting?.id, spot.id)
        XCTAssertEqual(migrated.spottings.first?.notes, "Behalten")
    }

    func testBR423430MigrationWithoutSpottingsConvertsInPlace() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext

        let combined = TrainModel(
            seriesCode: "BR 423 / 430",
            commercialName: "S-Bahn Triebzug",
            designation: "Metropolen-S-Bahn",
            rarity: .common,
            category: .regional,
            overviewDescription: "v2.0 Eintrag",
            assetName: "et_423",
            maxSpeedKmH: 140,
            catalogID: ""
        )
        context.insert(combined)
        try context.save()
        let originalID = combined.id

        try DataSeeder.seedCatalogIfNeeded(context: context)

        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        XCTAssertEqual(trains.count, 50)
        XCTAssertEqual(trains.filter(\.isLegacyEntry).count, 0)

        let br423 = try XCTUnwrap(trains.first { $0.catalogID == "s_bahn_br423" })
        let br430 = try XCTUnwrap(trains.first { $0.catalogID == "s_bahn_br430" })
        XCTAssertEqual(br423.id, originalID)
        XCTAssertEqual(br423.category, .sBahn)
        XCTAssertEqual(br430.category, .sBahn)
        XCTAssertFalse(br423.isSpotted)
        XCTAssertFalse(br430.isSpotted)
    }

    func testBR423430MigrationWithSpottingsCreatesLegacyEntryWithoutGuessing() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext

        let combined = TrainModel(
            seriesCode: "BR 423 / 430",
            commercialName: "S-Bahn Triebzug",
            rarity: .common,
            category: .regional,
            assetName: "et_423",
            maxSpeedKmH: 140,
            catalogID: ""
        )
        context.insert(combined)
        let spot = SpottedTrain(
            spottedAt: Date(timeIntervalSince1970: 1_700_000_000),
            stationOrLocationName: "Frankfurt Hbf",
            notes: "Unklar ob 423 oder 430",
            trainModel: combined
        )
        context.insert(spot)
        try context.save()

        try DataSeeder.seedCatalogIfNeeded(context: context)

        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        XCTAssertEqual(trains.count, 51)
        XCTAssertEqual(SpottingService.activeCatalogTrains(from: trains).count, 50)

        let legacy = try XCTUnwrap(trains.first { $0.catalogID == TrainCatalogData.legacy423430CatalogID })
        XCTAssertTrue(legacy.isLegacyEntry)
        XCTAssertEqual(legacy.category, .sBahn)
        XCTAssertEqual(legacy.assetName, "s_bahn_br423")
        XCTAssertEqual(legacy.spottings.count, 1)
        XCTAssertEqual(legacy.spottings.first?.notes, "Unklar ob 423 oder 430")
        XCTAssertEqual(legacy.galleryPhotos.first?.assetName, "s_bahn_br423")
        XCTAssertFalse(legacy.spotterFeatures.isEmpty)

        let br423 = try XCTUnwrap(trains.first { $0.catalogID == "s_bahn_br423" })
        let br430 = try XCTUnwrap(trains.first { $0.catalogID == "s_bahn_br430" })
        XCTAssertFalse(br423.isSpotted)
        XCTAssertFalse(br430.isSpotted)

        // Repeated seeding preserves the legacy entry while it still has spottings
        try DataSeeder.seedCatalogIfNeeded(context: context)
        let trainsAfterReseed = try context.fetch(FetchDescriptor<TrainModel>())
        XCTAssertEqual(trainsAfterReseed.count, 51)
    }

    func testSimulatedV20SQLiteLightweightMigrationToV21() throws {
        let storeURL = FileManager.default.temporaryDirectory
            .appendingPathComponent("trainSammler-v20-migration-\(UUID().uuidString).store")
        defer {
            let base = storeURL.path
            for suffix in ["", "-shm", "-wal"] {
                try? FileManager.default.removeItem(atPath: base + suffix)
            }
        }

        // Step 1: Create and populate a v2.0 SQLite store lacking catalogID/isLegacyEntry/customCoverSpottingID
        do {
            let v20Schema = Schema([
                V20MigrationFixture.TrainModel.self,
                V20MigrationFixture.SpottedTrain.self,
                V20MigrationFixture.BingoGame.self,
                V20MigrationFixture.BingoCell.self
            ])
            let v20Config = ModelConfiguration(schema: v20Schema, url: storeURL)
            let v20Container = try ModelContainer(for: v20Schema, configurations: [v20Config])
            let ctx = v20Container.mainContext

            let ice = V20MigrationFixture.TrainModel(
                seriesCode: "BR 408",
                commercialName: "ICE 3neo",
                rarityRaw: RarityTier.rare.rawValue,
                categoryRaw: TrainCategory.highSpeed.rawValue,
                overviewDescription: "Alt",
                assetName: "ice_3neo",
                maxSpeedKmH: 320
            )
            let combinedSBahn = V20MigrationFixture.TrainModel(
                seriesCode: "BR 423 / 430",
                commercialName: "S-Bahn Triebzug",
                rarityRaw: RarityTier.common.rawValue,
                categoryRaw: TrainCategory.regional.rawValue,
                overviewDescription: "Alt",
                assetName: "et_423",
                maxSpeedKmH: 140
            )
            ctx.insert(ice)
            ctx.insert(combinedSBahn)

            let s1 = V20MigrationFixture.SpottedTrain(
                spottedAt: Date(timeIntervalSince1970: 1_700_000_000),
                tzNumber: "Tz 8001",
                stationOrLocationName: "Köln Hbf",
                trainModel: ice
            )
            let s2 = V20MigrationFixture.SpottedTrain(
                spottedAt: Date(timeIntervalSince1970: 1_700_003_600),
                stationOrLocationName: "Stuttgart Hbf",
                notes: "v2.0 S-Bahn",
                trainModel: combinedSBahn
            )
            ctx.insert(s1)
            ctx.insert(s2)
            try ctx.save()
        }

        // Step 2: Reopen store with live v2.1 schema (Lightweight Migration) and run DataSeeder
        let v21Schema = Schema([TrainModel.self, SpottedTrain.self, BingoGame.self, BingoCell.self])
        let v21Config = ModelConfiguration(schema: v21Schema, url: storeURL)
        let v21Container = try ModelContainer(for: v21Schema, configurations: [v21Config])
        let v21Context = v21Container.mainContext

        try DataSeeder.seedCatalogIfNeeded(context: v21Context)

        let trains = try v21Context.fetch(FetchDescriptor<TrainModel>())
        XCTAssertEqual(SpottingService.activeCatalogTrains(from: trains).count, 50)
        XCTAssertEqual(trains.count, 51)

        let ice = try XCTUnwrap(trains.first { $0.catalogID == "ice_3neo" })
        XCTAssertEqual(ice.spottings.count, 1)
        XCTAssertEqual(ice.spottings.first?.tzNumber, "Tz 8001")
        XCTAssertNil(ice.customCoverSpottingID)

        let legacy = try XCTUnwrap(trains.first { $0.catalogID == TrainCatalogData.legacy423430CatalogID })
        XCTAssertTrue(legacy.isLegacyEntry)
        XCTAssertEqual(legacy.category, .sBahn)
        XCTAssertEqual(legacy.spottings.count, 1)
        XCTAssertEqual(legacy.spottings.first?.notes, "v2.0 S-Bahn")
    }
}

private enum V20MigrationFixture {
    @Model
    final class TrainModel {
        var id: UUID
        var seriesCode: String
        var commercialName: String
        var designation: String?
        var rarity: RarityTier
        var category: TrainCategory
        var overviewDescription: String
        var assetName: String
        var maxSpeedKmH: Int?
        @Relationship(deleteRule: .cascade, inverse: \SpottedTrain.trainModel)
        var spottings: [SpottedTrain] = []

        init(
            id: UUID = UUID(),
            seriesCode: String,
            commercialName: String,
            designation: String? = nil,
            rarityRaw: String,
            categoryRaw: String,
            overviewDescription: String,
            assetName: String,
            maxSpeedKmH: Int?
        ) {
            self.id = id
            self.seriesCode = seriesCode
            self.commercialName = commercialName
            self.designation = designation
            self.rarity = RarityTier(rawValue: rarityRaw) ?? .common
            self.category = TrainCategory(rawValue: categoryRaw) ?? .highSpeed
            self.overviewDescription = overviewDescription
            self.assetName = assetName
            self.maxSpeedKmH = maxSpeedKmH
        }
    }

    @Model
    final class SpottedTrain {
        var id: UUID
        var spottedAt: Date
        var tzNumber: String?
        var latitude: Double?
        var longitude: Double?
        var stationOrLocationName: String?
        @Attribute(.externalStorage) var photoData: Data?
        var notes: String?
        var trainModel: TrainModel?

        init(
            id: UUID = UUID(),
            spottedAt: Date = Date(),
            tzNumber: String? = nil,
            latitude: Double? = nil,
            longitude: Double? = nil,
            stationOrLocationName: String? = nil,
            photoData: Data? = nil,
            notes: String? = nil,
            trainModel: TrainModel? = nil
        ) {
            self.id = id
            self.spottedAt = spottedAt
            self.tzNumber = tzNumber
            self.latitude = latitude
            self.longitude = longitude
            self.stationOrLocationName = stationOrLocationName
            self.photoData = photoData
            self.notes = notes
            self.trainModel = trainModel
        }
    }

    @Model
    final class BingoGame {
        var id: UUID
        var startedAt: Date
        var completedAt: Date?
        var gridSize: Int
        var travelTitle: String?
        var isBingoAchieved: Bool
        var isArchived: Bool
        @Relationship(deleteRule: .cascade, inverse: \BingoCell.game)
        var cells: [BingoCell] = []

        init(id: UUID = UUID(), startedAt: Date = Date(), gridSize: Int = 3) {
            self.id = id
            self.startedAt = startedAt
            self.gridSize = gridSize
            self.isBingoAchieved = false
            self.isArchived = false
        }
    }

    @Model
    final class BingoCell {
        var id: UUID
        var text: String
        var iconName: String
        var rarityRaw: String
        var isChecked: Bool
        var isJoker: Bool
        var positionIndex: Int
        var likelihoodPercent: Int
        var category: String
        var catalogID: String?
        var rule: String?
        var game: BingoGame?

        init(id: UUID = UUID(), text: String = "", positionIndex: Int = 0) {
            self.id = id
            self.text = text
            self.iconName = "tram.fill"
            self.rarityRaw = "Common"
            self.isChecked = false
            self.isJoker = false
            self.positionIndex = positionIndex
            self.likelihoodPercent = 50
            self.category = "Standard"
        }
    }
}
