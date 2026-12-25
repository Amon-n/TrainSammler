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

    func testFullV20PersistentStoreUpgradeAndBingoPreservationAndBackupRoundtrip() throws {
        let storeURL = FileManager.default.temporaryDirectory
            .appendingPathComponent("trainSammler-v20-full-upgrade-\(UUID().uuidString).store")
        defer {
            let base = storeURL.path
            for suffix in ["", "-shm", "-wal"] {
                try? FileManager.default.removeItem(atPath: base + suffix)
            }
        }

        let baseDate = Date(timeIntervalSince1970: 1_750_000_000)
        let photoICE = TestSupport.makeTestPhotoData(color: .systemRed)
        let photoSBahn = TestSupport.makeTestPhotoData(color: .systemGreen)

        // Step 1: Populate a representative persistent v2.0 SQLite store
        let expectedTrainIDs: [String: UUID]
        let preservedSpotIDs: Set<UUID>
        let expectedBingoIDs: Set<UUID>
        do {
            let v20Schema = Schema([
                V20MigrationFixture.TrainModel.self,
                V20MigrationFixture.SpottedTrain.self,
                V20MigrationFixture.BingoGame.self,
                V20MigrationFixture.BingoCell.self
            ])
            let v20Container = try ModelContainer(for: v20Schema, configurations: [ModelConfiguration(schema: v20Schema, url: storeURL)])
            let ctx = v20Container.mainContext

            func makeTrain(_ code: String, _ name: String, _ rarity: RarityTier, _ cat: TrainCategory, _ asset: String, _ vmax: Int) -> V20MigrationFixture.TrainModel {
                let t = V20MigrationFixture.TrainModel(seriesCode: code, commercialName: name, rarityRaw: rarity.rawValue, categoryRaw: cat.rawValue, overviewDescription: "v2.0", assetName: asset, maxSpeedKmH: vmax)
                ctx.insert(t)
                return t
            }

            let br408 = makeTrain("BR 408", "ICE 3neo", .rare, .highSpeed, "ice_3neo", 320)
            let br412 = makeTrain("BR 412", "ICE 4", .common, .highSpeed, "ice_4", 265)
            let br462 = makeTrain("BR 462", "Desiro HC", .uncommon, .regional, "desiro_hc", 160)
            let br442 = makeTrain("BR 442", "Talent 2", .common, .regional, "talent_2", 160)
            let br1428 = makeTrain("BR 1428 / 1429", "FLIRT 3", .common, .regional, "flirt_3", 160)
            let br425 = makeTrain("BR 425", "ET 425", .common, .regional, "et_425", 160)
            let br423430 = makeTrain("BR 423 / 430", "S-Bahn Triebzug", .common, .regional, "et_423", 140)

            expectedTrainIDs = [
                "BR 408": br408.id,
                "BR 412": br412.id,
                "BR 462": br462.id
            ]
            let s408 = V20MigrationFixture.SpottedTrain(spottedAt: baseDate.addingTimeInterval(3600), tzNumber: "Tz 8012", latitude: 50.9429, longitude: 6.9589, stationOrLocationName: "Köln Hbf", photoData: photoICE, notes: "ICE 3neo", trainModel: br408)
            let sSBahn1 = V20MigrationFixture.SpottedTrain(spottedAt: baseDate.addingTimeInterval(28800), tzNumber: "423/430 Test", latitude: 50.1071, longitude: 8.6638, stationOrLocationName: "Frankfurt Hbf", photoData: photoSBahn, notes: "v2.0 S-Bahn Foto", trainModel: br423430)
            let sSBahn2 = V20MigrationFixture.SpottedTrain(spottedAt: baseDate.addingTimeInterval(32400), tzNumber: "423/430 Zwei", latitude: 48.1402, longitude: 11.5599, stationOrLocationName: "München Hbf", notes: "v2.0 S-Bahn Zweite", trainModel: br423430)
            let sOrphan = V20MigrationFixture.SpottedTrain(spottedAt: baseDate.addingTimeInterval(36000), tzNumber: nil, latitude: 53.5527, longitude: 10.0067, stationOrLocationName: "Hamburg Hbf", notes: "v2.0 ohne Zuordnung", trainModel: nil)

            let spots: [V20MigrationFixture.SpottedTrain] = [
                s408,
                .init(spottedAt: baseDate.addingTimeInterval(7200), tzNumber: "462 083", latitude: 51.2199, longitude: 6.7943, stationOrLocationName: "Düsseldorf Hbf", notes: "RRX", trainModel: br462),
                .init(spottedAt: baseDate.addingTimeInterval(10800), tzNumber: "442 101", latitude: 51.3455, longitude: 12.3822, stationOrLocationName: "Leipzig Hbf", notes: "Talent 2", trainModel: br442),
                .init(spottedAt: baseDate.addingTimeInterval(14400), tzNumber: "1428 005", latitude: 49.4793, longitude: 8.4696, stationOrLocationName: "Mannheim Hbf", notes: "FLIRT 3", trainModel: br1428),
                .init(spottedAt: baseDate.addingTimeInterval(18000), tzNumber: "425 818", latitude: 49.5535, longitude: 8.6634, stationOrLocationName: "Weinheim", notes: "Quietschie", trainModel: br425),
                // Mehrfachsichtungen
                .init(spottedAt: baseDate.addingTimeInterval(21600), tzNumber: "Tz 9001", latitude: 52.5251, longitude: 13.3694, stationOrLocationName: "Berlin Hbf", notes: "Erste ICE 4", trainModel: br412),
                .init(spottedAt: baseDate.addingTimeInterval(25200), tzNumber: "Tz 9002", latitude: 52.5251, longitude: 13.3694, stationOrLocationName: "Berlin Hbf", notes: "Zweite ICE 4", trainModel: br412),
                // Zwei BR 423 / 430 Sichtungen (eine mit Foto) & eine verwaiste v2.0-Sichtung
                sSBahn1,
                sSBahn2,
                sOrphan
            ]
            for s in spots { ctx.insert(s) }
            preservedSpotIDs = Set(spots.map(\.id))

            var collectedBingoIDs = Set<UUID>()
            func insertGame(title: String, archived: Bool, bingoWon: Bool, checkedCount: Int) {
                let g = V20MigrationFixture.BingoGame(startedAt: baseDate, gridSize: 3)
                g.travelTitle = title
                g.isArchived = archived
                g.isBingoAchieved = bingoWon
                g.completedAt = archived ? baseDate.addingTimeInterval(3600) : nil
                var cells: [V20MigrationFixture.BingoCell] = []
                for i in 0..<9 {
                    let c = V20MigrationFixture.BingoCell(text: "Ereignis \(i + 1)", positionIndex: i)
                    c.rarityRaw = i < 3 ? BingoRarity.common.rawValue : BingoRarity.everyday.rawValue
                    c.isChecked = i < checkedCount
                    c.didCelebrateRare = (i == 0 && checkedCount > 0)
                    ctx.insert(c)
                    cells.append(c)
                }
                g.cells = cells
                ctx.insert(g)
                collectedBingoIDs.insert(g.id)
            }
            insertGame(title: "v2.0 Sieg", archived: true, bingoWon: true, checkedCount: 3)
            insertGame(title: "v2.0 Fahrt", archived: true, bingoWon: false, checkedCount: 2)
            insertGame(title: "v2.0 Aktiv", archived: false, bingoWon: false, checkedCount: 3)
            try ctx.save()
            expectedBingoIDs = collectedBingoIDs
        }

        // Step 2: Reopen persistent store with live v2.1 schema & seed twice (idempotency check)
        let v21Schema = Schema([TrainModel.self, SpottedTrain.self, BingoGame.self, BingoCell.self])
        let v21Container = try ModelContainer(for: v21Schema, configurations: [ModelConfiguration(schema: v21Schema, url: storeURL)])
        let ctx = v21Container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: ctx)
        try DataSeeder.seedCatalogIfNeeded(context: ctx)

        let trains = try ctx.fetch(FetchDescriptor<TrainModel>())
        let spottings = try ctx.fetch(FetchDescriptor<SpottedTrain>())
        let bingos = try ctx.fetch(FetchDescriptor<BingoGame>())
        let active = SpottingService.activeCatalogTrains(from: trains)

        XCTAssertEqual(active.count, 50)
        XCTAssertEqual(trains.count, 51)
        XCTAssertEqual(spottings.count, 10)
        for (seriesCode, oldID) in expectedTrainIDs {
            XCTAssertEqual(trains.first(where: { $0.seriesCode == seriesCode })?.id, oldID)
        }
        XCTAssertEqual(Set(spottings.map(\.id)), preservedSpotIDs)
        XCTAssertEqual(Set(bingos.map(\.id)), expectedBingoIDs)
        XCTAssertEqual(spottings.filter { $0.photoData != nil }.count, 2)
        XCTAssertEqual(spottings.filter { $0.notes?.isEmpty == false }.count, 10)
        XCTAssertEqual(spottings.filter { $0.tzNumber?.isEmpty == false }.count, 9)
        XCTAssertEqual(spottings.filter { $0.latitude != nil && $0.longitude != nil }.count, 10)
        XCTAssertEqual(bingos.filter(\.isArchived).count, 2)
        XCTAssertEqual(bingos.filter { !$0.isArchived }.count, 1)
        XCTAssertEqual(bingos.first(where: { !$0.isArchived })?.checkedIncidentsCount, 3)
        XCTAssertEqual(bingos.first(where: { !$0.isArchived })?.cells.first(where: { $0.positionIndex == 0 })?.didCelebrateRare, true)

        // Ensure v2.0 orphan spotting preserves legacy 50 XP and is NOT treated as pending v2.1 identification
        let orphan = try XCTUnwrap(spottings.first { $0.notes == "v2.0 ohne Zuordnung" })
        XCTAssertTrue(orphan.isLegacyUnlinked)
        XCTAssertFalse(orphan.isUnidentified)
        XCTAssertEqual(orphan.pointsEarned, 50)

        // Ensure BR 423 / 430 moved safely to legacy without guessing (2 spottings)
        let legacy = try XCTUnwrap(trains.first { $0.catalogID == TrainCatalogData.legacy423430CatalogID })
        XCTAssertTrue(legacy.isLegacyEntry)
        XCTAssertEqual(legacy.spottings.count, 2)
        XCTAssertFalse(active.first(where: { $0.catalogID == "s_bahn_br423" })?.isSpotted ?? true)
        XCTAssertFalse(active.first(where: { $0.catalogID == "s_bahn_br430" })?.isSpotted ?? true)

        // Verify XP, Rank & Regio-Pendler achievement preserved cleanly
        // Expected spotting XP: 408(1025) + 462(525) + 442(225) + 1428(225) + 425(225) + 412#1(225) + 412#2(125) + legacy#1(225) + legacy#2(125) + orphan(50) = 2975
        // Expected Bingo XP: Sieg(3*25 + 150 = 225) + Fahrt(2*25 = 50) = 275; Total = 3250
        let stats = StatsCalculator.computeStats(allTrains: trains, allSpottings: spottings, bingoGames: bingos)
        XCTAssertEqual(stats.spottingScore, 2975)
        XCTAssertEqual(stats.bingoScore, 275)
        XCTAssertEqual(stats.totalScore, 3250)
        XCTAssertEqual(stats.userRank, .master)
        XCTAssertTrue(stats.achievements.first(where: { $0.id == "regio_commuter" })?.isUnlocked ?? false)
        XCTAssertTrue(stats.achievements.first(where: { $0.id == "bingo_champ" })?.isUnlocked ?? false)
        XCTAssertEqual(stats.unidentifiedSpottingCount, 0)

        // Step 3: Step-by-step manual clarification of both BR 423 / 430 spottings
        let br423 = try XCTUnwrap(active.first { $0.catalogID == "s_bahn_br423" })
        let br430 = try XCTUnwrap(active.first { $0.catalogID == "s_bahn_br430" })
        let legacySpot1 = try XCTUnwrap(spottings.first { $0.notes == "v2.0 S-Bahn Foto" })
        let legacySpot2 = try XCTUnwrap(spottings.first { $0.notes == "v2.0 S-Bahn Zweite" })
        try SpottingService.identify(spot: legacySpot1, as: br423, context: ctx)
        XCTAssertEqual(try ctx.fetch(FetchDescriptor<TrainModel>()).filter(\.isLegacyEntry).count, 1)
        XCTAssertEqual(legacy.spottings.count, 1)
        try SpottingService.identify(spot: legacySpot2, as: br430, context: ctx)
        XCTAssertEqual(try ctx.fetch(FetchDescriptor<TrainModel>()).filter(\.isLegacyEntry).count, 0)
        XCTAssertEqual(br423.spotCount, 1)
        XCTAssertEqual(br430.spotCount, 1)

        // Step 4: Export v2 backup including a custom cover & pending spotting and roundtrip cleanly
        let ice = try XCTUnwrap(active.first { $0.catalogID == "ice_3neo" })
        let coverSpot = try XCTUnwrap(ice.spottings.first)
        try SpottingService.setCustomCover(coverSpot, for: ice, context: ctx)
        let pending = try SpottingService.saveUnidentifiedSpotting(stationOrLocationName: "Hamm", notes: "Offen", photoData: photoICE, context: ctx)

        let v2Data = try BackupService.createBackupData(
            spottings: try ctx.fetch(FetchDescriptor<SpottedTrain>()),
            archivedBingos: bingos.filter(\.isArchived),
            trains: try ctx.fetch(FetchDescriptor<TrainModel>())
        )
        let rtContainer = try TestSupport.makeInMemoryContainer()
        let rtCtx = rtContainer.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: rtCtx)
        let summary = try BackupService.importBackup(from: v2Data, context: rtCtx)
        XCTAssertEqual(summary.importedSpottings, 11)
        XCTAssertEqual(summary.importedBingos, 2)
        XCTAssertEqual(summary.restoredCustomCovers, 1)

        let rtTrains = try rtCtx.fetch(FetchDescriptor<TrainModel>())
        let rtSpots = try rtCtx.fetch(FetchDescriptor<SpottedTrain>())
        XCTAssertEqual(rtTrains.first(where: { $0.catalogID == "ice_3neo" })?.customCoverSpotting?.id, coverSpot.id)
        XCTAssertEqual(rtSpots.first(where: { $0.id == pending.id })?.isUnidentified, true)
        XCTAssertEqual(rtSpots.first(where: { $0.id == pending.id })?.pointsEarned, 0)
        XCTAssertEqual(rtSpots.first(where: { $0.id == orphan.id })?.isLegacyUnlinked, true)
        XCTAssertEqual(rtSpots.first(where: { $0.id == orphan.id })?.pointsEarned, 50)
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
        var isArchived: Bool = false
        @Relationship(deleteRule: .cascade)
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
        var catalogID: String?
        var rule: String?
        var didCelebrateRare: Bool = false
        var text: String
        var iconName: String
        var rarityRaw: String
        var isChecked: Bool
        var isJoker: Bool
        var positionIndex: Int
        var likelihoodPercent: Int = 50
        var category: String = "Allgemein"

        init(id: UUID = UUID(), text: String = "", positionIndex: Int = 0) {
            self.id = id
            self.text = text
            self.iconName = "tram.fill"
            self.rarityRaw = "Common"
            self.isChecked = false
            self.isJoker = false
            self.positionIndex = positionIndex
            self.likelihoodPercent = 50
            self.category = "Allgemein"
        }
    }
}
