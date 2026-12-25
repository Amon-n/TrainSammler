import XCTest
import SwiftData
@testable import trainSammler

@MainActor
final class StatsAndSearchTests: XCTestCase {
    func testAll14AchievementsAndBR605NotCountedAsDMU() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        let byID = Dictionary(trains.map { ($0.catalogID, $0) }, uniquingKeysWith: { first, _ in first })

        // Verify all 8 legacy + 6 new achievement IDs exist
        let initialStats = StatsCalculator.computeStats(allTrains: trains, allSpottings: [])
        let achievementIDs = Set(initialStats.achievements.map(\.id))
        let expectedIDs: Set<String> = [
            "first_spot", "tz_hunter", "ice_expert", "regio_commuter",
            "special_luck", "photo_spotter", "station_hopper", "bingo_champ",
            "pendler", "deutschlandticket_ultra", "grossstadtkind",
            "auf_dem_land", "zukunft_der_schiene", "nahverkehrsexperte"
        ]
        XCTAssertEqual(achievementIDs, expectedIDs)

        var spottings: [SpottedTrain] = []
        func spot(_ id: String, count: Int = 1) throws {
            let train = try XCTUnwrap(byID[id])
            for i in 0..<count {
                let (s, _) = try SpottingService.saveSpotting(
                    for: train,
                    spottedAt: Date(timeIntervalSince1970: 1_700_000_000 + Double(spottings.count + i) * 60),
                    context: context
                )
                spottings.append(s)
            }
        }

        // BR 605 (advanced TrainLab) is .special and must NOT count toward "Auf dem Land"
        try spot("advanced_trainlab")
        try spot("coradia_lint")
        try spot("desiro_classic_642")

        var stats = StatsCalculator.computeStats(allTrains: trains, allSpottings: spottings)
        XCTAssertEqual(stats.achievements.first(where: { $0.id == "auf_dem_land" })?.currentValue, 2)
        XCTAssertFalse(stats.achievements.first(where: { $0.id == "auf_dem_land" })?.isUnlocked ?? true)

        // Third real regional DMU unlocks "Auf dem Land"
        try spot("regio_shuttle_650")
        stats = StatsCalculator.computeStats(allTrains: trains, allSpottings: spottings)
        XCTAssertEqual(stats.achievements.first(where: { $0.id == "auf_dem_land" })?.currentValue, 3)
        XCTAssertTrue(stats.achievements.first(where: { $0.id == "auf_dem_land" })?.isUnlocked ?? false)

        // Hydrogen/battery unlocks "Zukunft der Schiene"
        try spot("coradia_ilint")
        stats = StatsCalculator.computeStats(allTrains: trains, allSpottings: spottings)
        XCTAssertTrue(stats.achievements.first(where: { $0.id == "zukunft_der_schiene" })?.isUnlocked ?? false)

        // 3 active S-Bahn entries unlock "Großstadtkind" (legacy entry does NOT count)
        let legacy = TrainModel(
            seriesCode: "BR 423 / 430",
            commercialName: "Altbestand",
            rarity: .common,
            category: .sBahn,
            assetName: "s_bahn_br423",
            catalogID: TrainCatalogData.legacy423430CatalogID,
            isLegacyEntry: true
        )
        context.insert(legacy)
        let legacySpot = SpottedTrain(spottedAt: Date(), trainModel: legacy)
        context.insert(legacySpot)
        try context.save()
        spottings.append(legacySpot)

        try spot("s_bahn_br423")
        try spot("s_bahn_br430")
        let allTrainsWithLegacy = try context.fetch(FetchDescriptor<TrainModel>())
        stats = StatsCalculator.computeStats(allTrains: allTrainsWithLegacy, allSpottings: spottings)
        XCTAssertEqual(stats.totalTrainsInCatalog, 50)
        XCTAssertEqual(stats.achievements.first(where: { $0.id == "grossstadtkind" })?.currentValue, 2)
        XCTAssertFalse(stats.achievements.first(where: { $0.id == "grossstadtkind" })?.isUnlocked ?? true)

        try spot("s_bahn_br481")
        stats = StatsCalculator.computeStats(allTrains: allTrainsWithLegacy, allSpottings: spottings)
        XCTAssertEqual(stats.achievements.first(where: { $0.id == "grossstadtkind" })?.currentValue, 3)
        XCTAssertTrue(stats.achievements.first(where: { $0.id == "grossstadtkind" })?.isUnlocked ?? false)

        // Local transit spottings (incl. legacy .sBahn) unlock "Pendler" at 10
        try spot("s_bahn_br423", count: 2)
        stats = StatsCalculator.computeStats(allTrains: allTrainsWithLegacy, allSpottings: spottings)
        XCTAssertEqual(stats.achievements.first(where: { $0.id == "pendler" })?.currentValue, 10)
        XCTAssertTrue(stats.achievements.first(where: { $0.id == "pendler" })?.isUnlocked ?? false)
        XCTAssertFalse(stats.achievements.first(where: { $0.id == "deutschlandticket_ultra" })?.isUnlocked ?? true)

        // Regional expert requires all 18 regional entries
        let regionalIDs = TrainCatalogData.entries.filter { $0.category == .regional }.map(\.id)
        for id in regionalIDs where byID[id]?.isSpotted == false {
            try spot(id)
        }
        stats = StatsCalculator.computeStats(allTrains: allTrainsWithLegacy, allSpottings: spottings)
        XCTAssertEqual(stats.achievements.first(where: { $0.id == "nahverkehrsexperte" })?.targetValue, 18)
        XCTAssertTrue(stats.achievements.first(where: { $0.id == "nahverkehrsexperte" })?.isUnlocked ?? false)

        // Extra regional spots bring local transit to >= 50 -> "Deutschlandticket-Ultra"
        try spot("desiro_hc", count: 30)
        stats = StatsCalculator.computeStats(allTrains: allTrainsWithLegacy, allSpottings: spottings)
        XCTAssertTrue(stats.achievements.first(where: { $0.id == "deutschlandticket_ultra" })?.isUnlocked ?? false)
    }

    func testCollectionProgressAndCategoryFiltering() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let active = SpottingService.activeCatalogTrains(from: try context.fetch(FetchDescriptor<TrainModel>()))
        let emptyProgress = SpottingService.collectionProgress(activeTrains: active)
        XCTAssertEqual(emptyProgress.totalCount, 50)
        XCTAssertEqual(emptyProgress.spottedCount, 0)
        XCTAssertEqual(emptyProgress.percentageInt, 0)
        XCTAssertFalse(emptyProgress.isComplete)

        let sBahnTrains = active.filter { $0.category == .sBahn }
        XCTAssertEqual(sBahnTrains.count, 7)
        for train in sBahnTrains {
            try SpottingService.saveSpotting(for: train, context: context)
        }

        let sBahnProgress = SpottingService.collectionProgress(activeTrains: active, category: .sBahn)
        XCTAssertEqual(sBahnProgress.spottedCount, 7)
        XCTAssertEqual(sBahnProgress.percentageInt, 100)
        XCTAssertTrue(sBahnProgress.isComplete)

        let unspottedSBahn = SpottingService.filteredTrains(activeTrains: active, category: .sBahn, onlyUnspotted: true)
        XCTAssertTrue(unspottedSBahn.isEmpty)
    }

    func testExtendedSearchOverOperatorsRegionsKeywordsAndPropulsion() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let active = SpottingService.activeCatalogTrains(from: try context.fetch(FetchDescriptor<TrainModel>()))

        let hydrogen = SpottingService.filteredTrains(activeTrains: active, searchText: "Wasserstoff")
        XCTAssertTrue(hydrogen.contains { $0.catalogID == "coradia_ilint" })

        let alias554 = SpottingService.filteredTrains(activeTrains: active, searchText: "554")
        XCTAssertTrue(alias554.contains { $0.catalogID == "coradia_ilint" })

        let br554 = SpottingService.filteredTrains(activeTrains: active, searchText: "BR 554")
        XCTAssertEqual(br554.first(where: { $0.catalogID == "coradia_ilint" })?.seriesCode, "BR 554")

        // Former incorrect BR 654 code must NOT match Coradia iLint
        let old654 = SpottingService.filteredTrains(activeTrains: active, searchText: "654")
        XCTAssertFalse(old654.contains { $0.catalogID == "coradia_ilint" })

        let akku = SpottingService.filteredTrains(activeTrains: active, searchText: "Akku")
        XCTAssertTrue(akku.contains { $0.catalogID == "mireo_plus_b" })
        XCTAssertTrue(akku.contains { $0.catalogID == "flirt_akku" })

        let doppelstock = SpottingService.filteredTrains(activeTrains: active, searchText: "Doppelstock")
        XCTAssertTrue(doppelstock.contains { $0.catalogID == "dosto_br146" })
        XCTAssertTrue(doppelstock.contains { $0.catalogID == "stadler_kiss_regio" })

        let operatorSearch = SpottingService.filteredTrains(activeTrains: active, searchText: "Trans Regio")
        XCTAssertTrue(operatorSearch.contains { $0.catalogID == "desiro_ml_460" })

        let diacriticInsensitive = SpottingService.filteredTrains(activeTrains: active, searchText: "Munchen S-Bahn")
        XCTAssertTrue(diacriticInsensitive.contains { $0.catalogID == "s_bahn_br423" })
        XCTAssertTrue(diacriticInsensitive.contains { $0.catalogID == "s_bahn_br420" })
    }

    func testLegacyV20OrphanKeeps50XPWhileNewUnidentifiedGets0XP() throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)

        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        let legacyOrphan = SpottedTrain(
            spottedAt: Date(timeIntervalSince1970: 1_700_000_000),
            stationOrLocationName: "Alte Sicherung",
            trainModel: nil,
            isPendingIdentification: false
        )
        context.insert(legacyOrphan)
        let pending = try SpottingService.saveUnidentifiedSpotting(
            spottedAt: Date(timeIntervalSince1970: 1_750_000_000),
            stationOrLocationName: "Neues Foto",
            photoData: TestSupport.makeTestPhotoData(color: .gray),
            context: context
        )
        try context.save()

        XCTAssertTrue(legacyOrphan.isLegacyUnlinked)
        XCTAssertEqual(legacyOrphan.pointsEarned, 50)
        XCTAssertTrue(pending.isUnidentified)
        XCTAssertEqual(pending.pointsEarned, 0)

        let stats = StatsCalculator.computeStats(allTrains: trains, allSpottings: [legacyOrphan, pending])
        XCTAssertEqual(stats.totalScore, 50)
        XCTAssertEqual(stats.totalSpottings, 1)
        XCTAssertEqual(stats.unidentifiedSpottingCount, 1)
    }

    func testV20RegioCommuterAchievementPreservedAcrossBR423430MigrationAndClarification() throws {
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
        let sLegacy = SpottedTrain(spottedAt: Date(timeIntervalSince1970: 1_700_000_000), trainModel: legacy)
        context.insert(sLegacy)

        let trainsBefore = try context.fetch(FetchDescriptor<TrainModel>())
        let byID = Dictionary(trainsBefore.map { ($0.resolvedCatalogID, $0) }, uniquingKeysWith: { first, _ in first })
        var allSpots: [SpottedTrain] = [sLegacy]
        for id in ["desiro_hc", "talent_2", "flirt_3", "mireo"] {
            let (s, _) = try SpottingService.saveSpotting(for: try XCTUnwrap(byID[id]), context: context)
            allSpots.append(s)
        }
        try context.save()

        let statsAfterUpgrade = StatsCalculator.computeStats(allTrains: trainsBefore, allSpottings: allSpots)
        let xpBeforeClarify = statsAfterUpgrade.totalScore
        let rankBeforeClarify = statsAfterUpgrade.userRank
        XCTAssertEqual(statsAfterUpgrade.achievements.first(where: { $0.id == "regio_commuter" })?.currentValue, 5)
        XCTAssertTrue(statsAfterUpgrade.achievements.first(where: { $0.id == "regio_commuter" })?.isUnlocked ?? false)

        // Clarify legacy BR 423/430 spotting as BR 423 -> XP, rank, and regio_commuter must stay identical (no double XP!)
        let br423 = try XCTUnwrap(byID["s_bahn_br423"])
        try SpottingService.identify(spot: sLegacy, as: br423, context: context)
        let trainsAfter = try context.fetch(FetchDescriptor<TrainModel>())
        let statsAfterClarify = StatsCalculator.computeStats(allTrains: trainsAfter, allSpottings: allSpots)

        XCTAssertEqual(statsAfterClarify.totalScore, xpBeforeClarify)
        XCTAssertEqual(statsAfterClarify.userRank, rankBeforeClarify)
        XCTAssertEqual(statsAfterClarify.achievements.first(where: { $0.id == "regio_commuter" })?.currentValue, 5)
        XCTAssertTrue(statsAfterClarify.achievements.first(where: { $0.id == "regio_commuter" })?.isUnlocked ?? false)
    }
}
