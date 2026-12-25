import XCTest
import SwiftData
@testable import trainSammler

@MainActor
final class BackupServiceTests: XCTestCase {
    func testImportV1BackupMapsLegacy423430AndUnidentifiedAndDeduplicates() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let idIce = UUID()
        let idSBahn = UUID()
        let idUnknown = UUID()

        let v1JSON = """
        {
          "appVersion": "2.0",
          "bingoGames": [],
          "exportedAt": "2026-06-01T10:00:00Z",
          "schemaVersion": 1,
          "spottings": [
            {
              "id": "\(idIce.uuidString)",
              "latitude": 50.9429,
              "longitude": 6.9589,
              "notes": "V1 ICE",
              "photoBase64": null,
              "spottedAt": "2026-06-01T08:00:00Z",
              "stationOrLocationName": "Köln Hbf",
              "trainSeriesCode": "BR 408",
              "tzNumber": "Tz 8010"
            },
            {
              "id": "\(idSBahn.uuidString)",
              "latitude": null,
              "longitude": null,
              "notes": "Alte S-Bahn",
              "photoBase64": null,
              "spottedAt": "2026-06-01T09:00:00Z",
              "stationOrLocationName": "Stuttgart Hbf",
              "trainSeriesCode": "BR 423 / 430",
              "tzNumber": null
            },
            {
              "id": "\(idUnknown.uuidString)",
              "latitude": null,
              "longitude": null,
              "notes": "Noch offen",
              "photoBase64": null,
              "spottedAt": "2026-06-01T09:30:00Z",
              "stationOrLocationName": "Hamburg Hbf",
              "trainSeriesCode": null,
              "tzNumber": null
            }
          ]
        }
        """.data(using: .utf8)!

        let summary1 = try BackupService.importBackup(from: v1JSON, context: context)
        XCTAssertEqual(summary1.importedSpottings, 3)
        XCTAssertEqual(summary1.importedBingos, 0)

        let spottings = try context.fetch(FetchDescriptor<SpottedTrain>())
        XCTAssertEqual(spottings.count, 3)

        let importedIce = try XCTUnwrap(spottings.first { $0.id == idIce })
        XCTAssertEqual(importedIce.trainModel?.catalogID, "ice_3neo")

        let importedLegacy = try XCTUnwrap(spottings.first { $0.id == idSBahn })
        XCTAssertEqual(importedLegacy.trainModel?.catalogID, TrainCatalogData.legacy423430CatalogID)
        XCTAssertTrue(importedLegacy.trainModel?.isLegacyEntry == true)
        XCTAssertEqual(importedLegacy.trainModel?.category, .sBahn)

        let importedLegacyUnlinked = try XCTUnwrap(spottings.first { $0.id == idUnknown })
        XCTAssertTrue(importedLegacyUnlinked.isLegacyUnlinked)
        XCTAssertFalse(importedLegacyUnlinked.isUnidentified)
        XCTAssertEqual(importedLegacyUnlinked.pointsEarned, 50)

        // Ensure neither BR 423 nor BR 430 was guessed
        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        XCTAssertFalse(trains.first(where: { $0.catalogID == "s_bahn_br423" })?.isSpotted ?? true)
        XCTAssertFalse(trains.first(where: { $0.catalogID == "s_bahn_br430" })?.isSpotted ?? true)

        // Re-importing same backup creates 0 duplicates
        let summary2 = try BackupService.importBackup(from: v1JSON, context: context)
        XCTAssertEqual(summary2.importedSpottings, 0)
        XCTAssertEqual(try context.fetch(FetchDescriptor<SpottedTrain>()).count, 3)
    }

    func testV2BackupRoundtripPreservesUnidentifiedAndCustomCovers() throws {
        let sourceContainer = try TestSupport.makeInMemoryContainer()
        let sourceContext = sourceContainer.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: sourceContext)

        let sourceTrains = try sourceContext.fetch(FetchDescriptor<TrainModel>())
        let ice = try XCTUnwrap(sourceTrains.first { $0.catalogID == "ice_3neo" })
        let photo = TestSupport.makeTestPhotoData(color: .systemOrange)

        let (coverSpot, _) = try SpottingService.saveSpotting(
            for: ice,
            spottedAt: Date(timeIntervalSince1970: 1_750_000_000),
            tzNumber: "Tz 8008",
            latitude: 52.5251,
            longitude: 13.3694,
            stationOrLocationName: "Berlin Hbf",
            notes: "Titelbild-Kandidat",
            photoData: photo,
            context: sourceContext
        )
        try SpottingService.setCustomCover(coverSpot, for: ice, context: sourceContext)

        let unknownSpot = try SpottingService.saveUnidentifiedSpotting(
            spottedAt: Date(timeIntervalSince1970: 1_750_003_600),
            stationOrLocationName: "München Hbf",
            notes: "Später bestimmen",
            photoData: TestSupport.makeTestPhotoData(color: .darkGray),
            context: sourceContext
        )

        let backupData = try BackupService.createBackupData(
            spottings: [coverSpot, unknownSpot],
            archivedBingos: [],
            trains: sourceTrains
        )

        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        let decoded = try decoder.decode(TrainSammlerBackup.self, from: backupData)
        XCTAssertEqual(decoded.schemaVersion, 2)
        XCTAssertEqual(decoded.customCovers?.count, 1)
        XCTAssertEqual(decoded.customCovers?.first?.trainCatalogID, "ice_3neo")
        XCTAssertEqual(decoded.customCovers?.first?.spottingID, coverSpot.id)
        XCTAssertNil(decoded.spottings.first(where: { $0.id == unknownSpot.id })?.trainCatalogID)

        // Restore into a fresh container
        let targetContainer = try TestSupport.makeInMemoryContainer()
        let targetContext = targetContainer.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: targetContext)

        let summary = try BackupService.importBackup(from: backupData, context: targetContext)
        XCTAssertEqual(summary.importedSpottings, 2)
        XCTAssertEqual(summary.restoredCustomCovers, 1)

        let restoredTrains = try targetContext.fetch(FetchDescriptor<TrainModel>())
        let restoredIce = try XCTUnwrap(restoredTrains.first { $0.catalogID == "ice_3neo" })
        XCTAssertEqual(restoredIce.customCoverSpotting?.id, coverSpot.id)
        XCTAssertNotNil(restoredIce.customCoverSpotting?.photoData)

        let restoredSpottings = try targetContext.fetch(FetchDescriptor<SpottedTrain>())
        let restoredUnknown = try XCTUnwrap(restoredSpottings.first { $0.id == unknownSpot.id })
        XCTAssertTrue(restoredUnknown.isUnidentified)
        XCTAssertEqual(restoredUnknown.pointsEarned, 0)
        XCTAssertEqual(restoredUnknown.notes, "Später bestimmen")
        XCTAssertNotNil(restoredUnknown.photoData)
    }

    func testShareCardPNGRenderOutputsValidPNG() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        let ice = try XCTUnwrap(trains.first { $0.catalogID == "ice_3neo" })
        let photo = TestSupport.makeTestPhotoData(color: .systemRed)
        let (spot, _) = try SpottingService.saveSpotting(
            for: ice,
            tzNumber: "Tz 8012",
            stationOrLocationName: "Köln Hbf",
            notes: "Test Export",
            photoData: photo,
            context: context
        )

        let renderedSpot = try XCTUnwrap(ShareCardRenderer.renderSpottingCard(spot: spot))
        let spotPNG = try XCTUnwrap(renderedSpot.uiImage.pngData())
        XCTAssertGreaterThan(spotPNG.count, 10_000)
        XCTAssertEqual(spotPNG.prefix(8), Data([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]))

        let cell = BingoCell(text: "Verspätung", iconName: "clock", rarityRaw: BingoRarity.common.rawValue, isChecked: true, positionIndex: 0)
        let game = BingoGame(gridSize: 3, travelTitle: "Testfahrt", cells: (0..<9).map { i in
            i == 0 ? cell : BingoCell(text: "Feld \(i)", iconName: "tram.fill", rarityRaw: BingoRarity.everyday.rawValue, positionIndex: i)
        })
        let renderedBingo = try XCTUnwrap(ShareCardRenderer.renderBingoCard(game: game))
        let bingoPNG = try XCTUnwrap(renderedBingo.uiImage.pngData())
        XCTAssertGreaterThan(bingoPNG.count, 10_000)
    }

    func testImportWithCorruptPhotoRollsBackAtomically() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let corruptJSON = """
        {
          "appVersion": "2.1",
          "bingoGames": [],
          "exportedAt": "2026-06-01T10:00:00Z",
          "schemaVersion": 2,
          "spottings": [
            {
              "id": "\(UUID().uuidString)",
              "spottedAt": "2026-06-01T08:00:00Z",
              "trainCatalogID": "ice_4",
              "trainSeriesCode": "BR 412",
              "photoBase64": null
            },
            {
              "id": "\(UUID().uuidString)",
              "spottedAt": "2026-06-01T09:00:00Z",
              "trainCatalogID": "ice_3neo",
              "trainSeriesCode": "BR 408",
              "photoBase64": "%%%NOT_VALID_BASE64%%%"
            }
          ]
        }
        """.data(using: .utf8)!

        XCTAssertThrowsError(try BackupService.importBackup(from: corruptJSON, context: context))
        XCTAssertEqual(try context.fetch(FetchDescriptor<SpottedTrain>()).count, 0)
    }

    func testImportDanglingLegacyCoverEmptyBase64AndDuplicateUUIDs() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let dupID = UUID()
        let missingSpotID = UUID()
        let json = """
        {
          "appVersion": "2.1",
          "bingoGames": [],
          "customCovers": [
            {
              "spottingID": "\(missingSpotID.uuidString)",
              "trainCatalogID": "\(TrainCatalogData.legacy423430CatalogID)",
              "trainSeriesCode": "BR 423 / 430"
            }
          ],
          "exportedAt": "2026-06-01T10:00:00Z",
          "schemaVersion": 2,
          "spottings": [
            {
              "id": "\(dupID.uuidString)",
              "spottedAt": "2026-06-01T08:00:00Z",
              "trainCatalogID": "ice_4",
              "trainSeriesCode": "BR 412",
              "photoBase64": ""
            },
            {
              "id": "\(dupID.uuidString)",
              "spottedAt": "2026-06-01T08:05:00Z",
              "trainCatalogID": "ice_4",
              "trainSeriesCode": "BR 412",
              "photoBase64": null
            }
          ]
        }
        """.data(using: .utf8)!

        let summary = try BackupService.importBackup(from: json, context: context)
        XCTAssertEqual(summary.importedSpottings, 1)
        XCTAssertEqual(summary.restoredCustomCovers, 0)

        let spottings = try context.fetch(FetchDescriptor<SpottedTrain>())
        XCTAssertEqual(spottings.count, 1)
        XCTAssertNil(spottings.first?.photoData)

        // Dangling custom cover must NOT create an orphan legacy BR 423 / 430 TrainModel
        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        XCTAssertTrue(trains.filter(\.isLegacyEntry).isEmpty)
    }

    func testImportFailureDoesNotModifyExistingSpottings() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let ice = try XCTUnwrap(try context.fetch(FetchDescriptor<TrainModel>()).first { $0.catalogID == "ice_3neo" })
        let (existingSpot, _) = try SpottingService.saveSpotting(for: ice, notes: "Bestand", context: context)

        let badJSON = """
        {
          "appVersion": "2.1",
          "bingoGames": [],
          "exportedAt": "2026-06-01T10:00:00Z",
          "schemaVersion": 2,
          "spottings": [
            {
              "id": "\(UUID().uuidString)",
              "spottedAt": "2026-06-01T08:00:00Z",
              "trainCatalogID": "ice_4",
              "trainSeriesCode": "BR 412",
              "photoBase64": null
            },
            {
              "id": "\(UUID().uuidString)",
              "spottedAt": "2026-06-01T09:00:00Z",
              "trainCatalogID": "ice_3neo",
              "trainSeriesCode": "BR 408",
              "photoBase64": "NOT_VALID_BASE64!!!"
            }
          ]
        }
        """.data(using: .utf8)!

        XCTAssertThrowsError(try BackupService.importBackup(from: badJSON, context: context))
        let remaining = try context.fetch(FetchDescriptor<SpottedTrain>())
        XCTAssertEqual(remaining.count, 1)
        XCTAssertEqual(remaining.first?.id, existingSpot.id)
        XCTAssertEqual(remaining.first?.notes, "Bestand")
    }
}
