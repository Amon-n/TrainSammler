import XCTest
import SwiftData
@testable import trainSammler

@MainActor
final class SpottingServiceAndCoverTests: XCTestCase {
    func testCustomCoverValidationAndFallbacks() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        let ice = try XCTUnwrap(trains.first { $0.catalogID == "ice_3neo" })
        let regio = try XCTUnwrap(trains.first { $0.catalogID == "desiro_hc" })
        let photo = TestSupport.makeTestPhotoData(color: .systemGreen)

        let (noPhotoSpot, _) = try SpottingService.saveSpotting(for: ice, photoData: nil, context: context)
        let (photoSpot, _) = try SpottingService.saveSpotting(for: ice, photoData: photo, context: context)

        // Cannot assign spotting without photo or belonging to a different train
        XCTAssertThrowsError(try SpottingService.setCustomCover(noPhotoSpot, for: ice, context: context))
        XCTAssertThrowsError(try SpottingService.setCustomCover(photoSpot, for: regio, context: context))

        try SpottingService.setCustomCover(photoSpot, for: ice, context: context)
        XCTAssertTrue(ice.hasCustomCover)
        XCTAssertEqual(ice.customCoverSpotting?.id, photoSpot.id)

        // Removing photo clears customCoverSpottingID
        try SpottingService.updateSpotting(
            photoSpot,
            trainModel: ice,
            stationOrLocationName: "Köln Hbf",
            tzNumber: "Tz 8001",
            notes: nil,
            spottedAt: photoSpot.spottedAt,
            photoData: nil,
            context: context
        )
        XCTAssertNil(ice.customCoverSpottingID)
        XCTAssertFalse(ice.hasCustomCover)

        // Re-add photo, set cover, then reassign train -> clears cover on previous train
        try SpottingService.updateSpotting(
            photoSpot,
            trainModel: ice,
            stationOrLocationName: "Köln Hbf",
            tzNumber: "Tz 8001",
            notes: nil,
            spottedAt: photoSpot.spottedAt,
            photoData: photo,
            context: context
        )
        try SpottingService.setCustomCover(photoSpot, for: ice, context: context)
        try SpottingService.updateSpotting(
            photoSpot,
            trainModel: regio,
            stationOrLocationName: "Köln Hbf",
            tzNumber: nil,
            notes: nil,
            spottedAt: photoSpot.spottedAt,
            photoData: photo,
            context: context
        )
        XCTAssertNil(ice.customCoverSpottingID)

        // Set cover on regio, then delete spotting -> clears cover on regio
        try SpottingService.setCustomCover(photoSpot, for: regio, context: context)
        XCTAssertTrue(regio.hasCustomCover)
        try SpottingService.deleteSpotting(photoSpot, context: context)
        XCTAssertNil(regio.customCoverSpottingID)
        XCTAssertFalse(regio.hasCustomCover)
    }

    func testUnidentifiedSpottingHasZeroXPAndIdentificationPreservesMetadata() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        let ice = try XCTUnwrap(trains.first { $0.catalogID == "ice_3neo" }) // rare = 500 base
        let capturedDate = Date(timeIntervalSince1970: 1_760_000_000)
        let photo = TestSupport.makeTestPhotoData(color: .systemPurple)

        let unknown = try SpottingService.saveUnidentifiedSpotting(
            spottedAt: capturedDate,
            latitude: 50.1071,
            longitude: 8.6638,
            stationOrLocationName: "Frankfurt Hbf",
            notes: "Schwieriges Licht",
            photoData: photo,
            context: context
        )

        XCTAssertTrue(unknown.isUnidentified)
        XCTAssertEqual(unknown.pointsEarned, 0)

        let statsBefore = StatsCalculator.computeStats(allTrains: trains, allSpottings: [unknown])
        XCTAssertEqual(statsBefore.totalScore, 0)
        XCTAssertEqual(statsBefore.totalSpottings, 0)
        XCTAssertEqual(statsBefore.unidentifiedSpottingCount, 1)
        XCTAssertNil(statsBefore.rarestSpot)
        XCTAssertTrue(statsBefore.achievements.allSatisfy { !$0.isUnlocked })
        XCTAssertEqual(statsBefore.achievements.first(where: { $0.id == "photo_spotter" })?.currentValue, 0)
        XCTAssertEqual(statsBefore.achievements.first(where: { $0.id == "station_hopper" })?.currentValue, 0)

        // Identify as ICE 3neo (first catch: 2 * 500 = 1000 + new Tz 25 = 1025 XP)
        let result = try SpottingService.identify(
            spot: unknown,
            as: ice,
            tzNumber: "Tz 8012",
            context: context
        )
        XCTAssertTrue(result.isFirstCatch)
        XCTAssertTrue(result.isNewTzUnit)
        XCTAssertEqual(result.earnedPoints, 1025)

        XCTAssertFalse(unknown.isUnidentified)
        XCTAssertEqual(unknown.trainModel?.id, ice.id)
        XCTAssertEqual(unknown.spottedAt, capturedDate)
        XCTAssertEqual(unknown.latitude, 50.1071)
        XCTAssertEqual(unknown.longitude, 8.6638)
        XCTAssertEqual(unknown.stationOrLocationName, "Frankfurt Hbf")
        XCTAssertEqual(unknown.notes, "Schwieriges Licht")
        XCTAssertEqual(unknown.photoData, photo)
        XCTAssertEqual(unknown.pointsEarned, 1025)

        // Cannot identify an already identified spotting again
        XCTAssertThrowsError(try SpottingService.identify(spot: unknown, as: ice, context: context))

        let statsAfter = StatsCalculator.computeStats(allTrains: trains, allSpottings: [unknown])
        XCTAssertEqual(statsAfter.totalScore, 1025)
        XCTAssertEqual(statsAfter.totalSpottings, 1)
        XCTAssertEqual(statsAfter.unidentifiedSpottingCount, 0)
        XCTAssertEqual(statsAfter.rarestSpot?.id, unknown.id)
        XCTAssertEqual(statsAfter.achievements.first(where: { $0.id == "photo_spotter" })?.currentValue, 1)
        XCTAssertEqual(statsAfter.achievements.first(where: { $0.id == "station_hopper" })?.currentValue, 1)
    }

    func testLegacyClarificationRemovesEmptyLegacyEntryOnlyAfterLastSpotting() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let legacy = TrainModel(
            seriesCode: "BR 423 / 430",
            commercialName: "S-Bahn Triebzug (Altbestand)",
            rarity: .common,
            category: .sBahn,
            assetName: "s_bahn_br423",
            catalogID: TrainCatalogData.legacy423430CatalogID,
            isLegacyEntry: true
        )
        context.insert(legacy)
        let s1 = SpottedTrain(spottedAt: Date(timeIntervalSince1970: 1_700_000_000), trainModel: legacy)
        let s2 = SpottedTrain(spottedAt: Date(timeIntervalSince1970: 1_700_003_600), trainModel: legacy)
        context.insert(s1)
        context.insert(s2)
        try context.save()

        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        let br423 = try XCTUnwrap(trains.first { $0.catalogID == "s_bahn_br423" })
        let br430 = try XCTUnwrap(trains.first { $0.catalogID == "s_bahn_br430" })

        XCTAssertTrue(s1.isLegacyAmbiguousSeries)
        try SpottingService.identify(spot: s1, as: br423, context: context)
        XCTAssertNotNil(try context.fetch(FetchDescriptor<TrainModel>()).first { $0.isLegacyEntry })

        try SpottingService.identify(spot: s2, as: br430, context: context)
        XCTAssertNil(try context.fetch(FetchDescriptor<TrainModel>()).first { $0.isLegacyEntry })
        XCTAssertEqual(br423.spotCount, 1)
        XCTAssertEqual(br430.spotCount, 1)
    }

    func testXPFirstCatchAndNormalizedTzBonusConsistency() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        let ice4 = try XCTUnwrap(trains.first { $0.catalogID == "ice_4" }) // common = 100 base
        let t0 = Date(timeIntervalSince1970: 1_700_000_000)

        let (s1, r1) = try SpottingService.saveSpotting(for: ice4, spottedAt: t0, tzNumber: "tz 9001", context: context)
        let (s2, r2) = try SpottingService.saveSpotting(for: ice4, spottedAt: t0.addingTimeInterval(60), tzNumber: "9001", context: context)
        let (s3, r3) = try SpottingService.saveSpotting(for: ice4, spottedAt: t0.addingTimeInterval(120), tzNumber: "TZ. 9002", context: context)

        XCTAssertEqual(r1, .init(isFirstCatch: true, isNewTzUnit: true, earnedPoints: 225))
        XCTAssertEqual(r2, .init(isFirstCatch: false, isNewTzUnit: false, earnedPoints: 100))
        XCTAssertEqual(r3, .init(isFirstCatch: false, isNewTzUnit: true, earnedPoints: 125))

        XCTAssertEqual(s1.pointsEarned, 225)
        XCTAssertEqual(s2.pointsEarned, 100)
        XCTAssertEqual(s3.pointsEarned, 125)

        let stats = StatsCalculator.computeStats(allTrains: trains, allSpottings: [s1, s2, s3])
        XCTAssertEqual(stats.spottingScore, 450)
        XCTAssertEqual(stats.uniqueTzCount, 2)
    }

    func testUpdateSpottingUnassignsToPendingAndPreservesLegacyUnlinkedXP() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let ice = try XCTUnwrap(try context.fetch(FetchDescriptor<TrainModel>()).first { $0.catalogID == "ice_3neo" })
        let photo = TestSupport.makeTestPhotoData(color: .systemBlue)
        let (spot, _) = try SpottingService.saveSpotting(for: ice, photoData: photo, context: context)
        try SpottingService.setCustomCover(spot, for: ice, context: context)

        // Setting trainModel = nil on an identified spotting turns it back into pending (0 XP) and clears custom cover
        try SpottingService.updateSpotting(
            spot,
            trainModel: nil,
            stationOrLocationName: "Köln Hbf",
            tzNumber: nil,
            notes: "Unklar",
            spottedAt: spot.spottedAt,
            photoData: photo,
            context: context
        )
        XCTAssertTrue(spot.isUnidentified)
        XCTAssertTrue(spot.isPendingIdentification)
        XCTAssertEqual(spot.pointsEarned, 0)
        XCTAssertNil(ice.customCoverSpottingID)

        // Editing metadata on a v2.0 legacy unlinked spotting preserves isPendingIdentification == false and 50 XP
        let legacyOrphan = SpottedTrain(trainModel: nil, isPendingIdentification: false)
        context.insert(legacyOrphan)
        try context.save()

        try SpottingService.updateSpotting(
            legacyOrphan,
            trainModel: nil,
            stationOrLocationName: "Bremen Hbf",
            tzNumber: nil,
            notes: "Aktualisierte Notiz",
            spottedAt: legacyOrphan.spottedAt,
            photoData: nil,
            context: context
        )
        XCTAssertTrue(legacyOrphan.isLegacyUnlinked)
        XCTAssertFalse(legacyOrphan.isPendingIdentification)
        XCTAssertEqual(legacyOrphan.pointsEarned, 50)
    }

    func testImageCompressorInvalidatesNewThumbnailSizes() throws {
        let id = UUID()
        let redData = TestSupport.makeTestPhotoData(color: .red)
        let blueData = TestSupport.makeTestPhotoData(color: .blue)

        for size: CGFloat in [320, 600, 1200] {
            let initial = try XCTUnwrap(ImageCompressor.thumbnail(id: id, data: redData, maxPixelSize: size))
            let cached = try XCTUnwrap(ImageCompressor.thumbnail(id: id, data: blueData, maxPixelSize: size))
            XCTAssertTrue(initial === cached, "Expected cache hit for size \(size) before invalidation")
        }

        ImageCompressor.invalidateThumbnail(id: id)

        for size: CGFloat in [320, 600, 1200] {
            let refreshed = try XCTUnwrap(ImageCompressor.thumbnail(id: id, data: blueData, maxPixelSize: size))
            // Compare average redness vs blueness of returned thumbnail
            let cgImage = try XCTUnwrap(refreshed.cgImage)
            var pixel = [UInt8](repeating: 0, count: 4)
            let colorSpace = CGColorSpaceCreateDeviceRGB()
            let ctx = CGContext(
                data: &pixel,
                width: 1,
                height: 1,
                bitsPerComponent: 8,
                bytesPerRow: 4,
                space: colorSpace,
                bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            )
            ctx?.draw(cgImage, in: CGRect(x: 0, y: 0, width: 1, height: 1))
            XCTAssertGreaterThan(pixel[2], pixel[0], "Expected refreshed blue thumbnail for size \(size) after invalidation")
        }
        ImageCompressor.invalidateThumbnail(id: id)
    }
}
