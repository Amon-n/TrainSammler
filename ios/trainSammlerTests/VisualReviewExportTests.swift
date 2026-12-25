import XCTest
import SwiftUI
import SwiftData
import UIKit
@testable import trainSammler

@MainActor
final class VisualReviewExportTests: XCTestCase {
    func testExportReviewSnapshotsIfRequested() throws {
        guard ProcessInfo.processInfo.environment["TRAINSAMMLER_EXPORT_REVIEW_PNGS"] == "1" else {
            throw XCTSkip("Set TRAINSAMMLER_EXPORT_REVIEW_PNGS=1 to export visual review PNGs.")
        }

        func attachPNG(_ png: Data, filename: String) {
            let attachment = XCTAttachment(data: png, uniformTypeIdentifier: "public.png")
            attachment.name = filename
            attachment.lifetime = .keepAlways
            add(attachment)
        }

        func render<V: View>(
            _ view: V,
            filename: String,
            size: CGSize = CGSize(width: 430, height: 932),
            style: UIUserInterfaceStyle = .dark,
            dynamicType: DynamicTypeSize = .large,
            container: ModelContainer
        ) throws {
            let root = view
                .modelContainer(container)
                .tint(AppTheme.brandText)
                .environment(\.colorScheme, style == .dark ? .dark : .light)
                .environment(\.dynamicTypeSize, dynamicType)

            let host = UIHostingController(rootView: root)
            host.overrideUserInterfaceStyle = style
            host.view.frame = CGRect(origin: .zero, size: size)
            host.view.backgroundColor = style == .dark ? .black : .systemGroupedBackground

            let window = UIWindow(frame: CGRect(origin: .zero, size: size))
            window.overrideUserInterfaceStyle = style
            window.rootViewController = host
            window.isHidden = false
            window.makeKeyAndVisible()

            host.view.setNeedsLayout()
            host.view.layoutIfNeeded()
            RunLoop.current.run(until: Date().addingTimeInterval(0.35))
            host.view.setNeedsLayout()
            host.view.layoutIfNeeded()

            let format = UIGraphicsImageRendererFormat()
            format.scale = 2.0
            format.opaque = true
            let renderer = UIGraphicsImageRenderer(size: size, format: format)
            let image = renderer.image { _ in
                host.view.drawHierarchy(in: host.view.bounds, afterScreenUpdates: true)
            }
            window.isHidden = true

            guard let png = image.pngData(), png.count > 2_000 else {
                XCTFail("Failed to render \(filename)")
                return
            }
            attachPNG(png, filename: filename)
        }

        func makeBingoGame(size: Int, checkedIndices: Set<Int>, isWin: Bool) -> BingoGame {
            let generator = BingoBoardGenerator(catalog: BingoCatalog.incidents, recentIDs: [])
            let slots = generator.board(size: size, chaos: false)
            let cells = slots.enumerated().map { idx, item -> BingoCell in
                guard let inc = item else {
                    return BingoCell(
                        text: "Joker",
                        iconName: "star.fill",
                        rarityRaw: BingoRarity.everyday.rawValue,
                        isChecked: true,
                        isJoker: true,
                        positionIndex: idx,
                        likelihoodPercent: 100,
                        category: "Freifeld",
                        catalogID: nil,
                        rule: nil
                    )
                }
                return BingoCell(
                    text: inc.text,
                    iconName: inc.iconName,
                    rarityRaw: inc.rarity.rawValue,
                    isChecked: checkedIndices.contains(idx),
                    isJoker: false,
                    positionIndex: idx,
                    likelihoodPercent: 50,
                    category: inc.category,
                    catalogID: inc.id,
                    rule: inc.rule
                )
            }
            return BingoGame(
                startedAt: Date(),
                gridSize: size,
                travelTitle: "ICE Köln → Hamburg",
                isBingoAchieved: isWin,
                isArchived: false,
                cells: cells
            )
        }

        func makeContainer(state: String) throws -> ModelContainer {
            let c = try TestSupport.makeInMemoryContainer()
            let ctx = c.mainContext
            try DataSeeder.seedCatalogIfNeeded(context: ctx)
            let trains = try ctx.fetch(FetchDescriptor<TrainModel>())
            let byID = Dictionary(trains.map { ($0.resolvedCatalogID, $0) }, uniquingKeysWith: { first, _ in first })
            let now = Date()

            func add(_ id: String, hoursAgo: Double, station: String, tz: String?, notes: String?, asset: String? = nil, cover: Bool = false) {
                guard let t = byID[id] else { return }
                let photo = asset.flatMap { UIImage(named: $0) }.flatMap { ImageCompressor.compress(image: $0, maxDimension: 1200, quality: 0.85) }
                let s = SpottedTrain(
                    spottedAt: now.addingTimeInterval(-hoursAgo * 3600),
                    tzNumber: tz,
                    latitude: 50.9429,
                    longitude: 6.9589,
                    stationOrLocationName: station,
                    photoData: photo,
                    notes: notes,
                    trainModel: t
                )
                ctx.insert(s)
                if cover && photo != nil { t.customCoverSpottingID = s.id }
            }

            if state == "partial" || state == "customCoverReal" {
                let useCover = (state == "customCoverReal")
                add("ice_1", hoursAgo: 1, station: "München Hbf", tz: "101", notes: "Klassiker der ersten Stunde.", asset: useCover ? "ice_1_powerhead" : nil, cover: useCover)
                add("ice_3neo", hoursAgo: 2, station: "Köln Hbf, Gleis 4", tz: "8012", notes: "Pünktliche Einfahrt bei Sonnenschein.", asset: "ice_3neo_interior", cover: useCover)
                add("ice_4", hoursAgo: 26, station: "Berlin Hbf", tz: "9024", notes: "Doppeltraktion Richtung München.")
                add("ice_regenbogen", hoursAgo: 72, station: "Frankfurt (Main) Hbf", tz: "304", notes: "Sonderlackierung wunderbar sichtbar!", asset: "ice_regenbogen_detail")
                add("desiro_hc", hoursAgo: 18, station: "Düsseldorf Hbf", tz: "462 083", notes: "RRX auf dem RE 1.")
                add("coradia_continental", hoursAgo: 10, station: "Hagen Hbf", tz: "1440 020", notes: "Frisches Bild im Train-Dex!", asset: useCover ? "coradia_continental_front" : nil, cover: useCover)
                add("coradia_ilint", hoursAgo: 96, station: "Bremervörde", tz: "554 102", notes: "Wasserstoffzug BR 554 im Regelbetrieb.")
                add("s_bahn_br423", hoursAgo: 6, station: "München Ost", tz: "423 114", notes: "S3 nach Mammendorf.")
                add("s_bahn_br481", hoursAgo: 30, station: "Berlin Alexanderplatz", tz: "481 207", notes: "Ringbahn im Berufsverkehr.", asset: useCover ? "s_bahn_br481_mod" : nil, cover: useCover)
                ctx.insert(makeBingoGame(size: 3, checkedIndices: [0, 2, 4], isWin: false))
            } else if state == "bingo4x4" {
                ctx.insert(makeBingoGame(size: 4, checkedIndices: [0, 5, 9, 10], isWin: false))
            } else if state == "bingo5x5" {
                ctx.insert(makeBingoGame(size: 5, checkedIndices: [0, 6, 12, 13, 18], isWin: false))
            } else if state == "bingo3x3Win" {
                ctx.insert(makeBingoGame(size: 3, checkedIndices: [0, 1, 2, 4], isWin: true))
            } else if state == "full" {
                for (i, t) in SpottingService.activeCatalogTrains(from: trains).enumerated() {
                    ctx.insert(SpottedTrain(spottedAt: now.addingTimeInterval(-Double(i) * 3600), tzNumber: "Tz \(1000 + i)", stationOrLocationName: "Berlin Hbf", trainModel: t))
                }
            } else if state == "unidentified" {
                add("ice_3neo", hoursAgo: 5, station: "Köln Hbf", tz: "8005", notes: "Erkannte Sichtung.")
                let p1 = UIImage(named: "s_bahn_br430").flatMap { ImageCompressor.compress(image: $0, maxDimension: 900, quality: 0.8) }
                let p2 = UIImage(named: "s_bahn_br490").flatMap { ImageCompressor.compress(image: $0, maxDimension: 900, quality: 0.8) }
                ctx.insert(SpottedTrain(spottedAt: now.addingTimeInterval(-3600), stationOrLocationName: "Stuttgart Hbf", photoData: p1, notes: "Schnappschuss vom Nachbargleis", trainModel: nil, isPendingIdentification: true))
                ctx.insert(SpottedTrain(spottedAt: now.addingTimeInterval(-7200), stationOrLocationName: "Hamburg Hbf", photoData: p2, notes: "Welcher S-Bahn-Typ ist das?", trainModel: nil, isPendingIdentification: true))
                let leg = TrainModel(seriesCode: "BR 423 / 430", commercialName: "S-Bahn Triebzug (Altbestand)", designation: "BR 423 oder BR 430 – bitte zuordnen", rarity: .common, category: .sBahn, assetName: "s_bahn_br423", maxSpeedKmH: 140, catalogID: TrainCatalogData.legacy423430CatalogID, isLegacyEntry: true)
                ctx.insert(leg)
                ctx.insert(SpottedTrain(spottedAt: now.addingTimeInterval(-86400), tzNumber: "423 / 430", stationOrLocationName: "Frankfurt Hbf", notes: "Aus v2.0 übernommen", trainModel: leg))
            }
            try ctx.save()
            return c
        }

        let partial = try makeContainer(state: "partial")
        let empty = try makeContainer(state: "empty")
        let full = try makeContainer(state: "full")
        let unidentified = try makeContainer(state: "unidentified")
        let customCover = try makeContainer(state: "customCoverReal")
        let bingo4x4 = try makeContainer(state: "bingo4x4")
        let bingo5x5 = try makeContainer(state: "bingo5x5")
        let bingo3x3Win = try makeContainer(state: "bingo3x3Win")

        let partialTrains = try partial.mainContext.fetch(FetchDescriptor<TrainModel>())
        let ice3neo = try XCTUnwrap(partialTrains.first { $0.catalogID == "ice_3neo" })
        let unspottedMireoB = try XCTUnwrap(partialTrains.first { $0.catalogID == "mireo_plus_b" })

        let customCoverTrains = try customCover.mainContext.fetch(FetchDescriptor<TrainModel>())
        let ice3neoCover = try XCTUnwrap(customCoverTrains.first { $0.catalogID == "ice_3neo" })
        XCTAssertNotNil(ice3neoCover.customCoverSpottingID)
        let ice1Cover = try XCTUnwrap(customCoverTrains.first { $0.catalogID == "ice_1" })
        XCTAssertNotNil(ice1Cover.customCoverSpottingID)

        for (style, suffix) in [(UIUserInterfaceStyle.light, "light"), (.dark, "dark")] {
            // Train-Dex & TabView
            try render(TrainCatalogView(), filename: "01_train_dex_partial_\(suffix).png", style: style, container: partial)
            try render(ContentView(initialTabForReview: .catalog), filename: "01b_tabview_train_dex_\(suffix).png", style: style, container: partial)
            try render(TrainCatalogView(initialCategoryForReview: .sBahn), filename: "02_train_dex_sbahn_\(suffix).png", style: style, container: partial)

            // Detail
            try render(NavigationStack { TrainDetailView(train: ice3neo) }, filename: "03_train_detail_spotted_\(suffix).png", style: style, container: partial)
            try render(NavigationStack { TrainDetailView(train: unspottedMireoB) }, filename: "04_train_detail_unspotted_\(suffix).png", style: style, container: partial)

            // Schnell-Sichtung (3 Zustände)
            try render(QuickSpotView(previewStationName: "Köln Hbf, Gleis 4"), filename: "05_quick_spot_empty_\(suffix).png", style: style, container: partial)
            try render(QuickSpotView(previewSelectedCatalogID: "mireo_plus_b", previewStationName: "Köln Hbf, Gleis 4", previewTz: "563 205"), filename: "05b_quick_spot_selected_train_\(suffix).png", style: style, container: partial)
            try render(QuickSpotView(previewPhotoAsset: "s_bahn_br430_rheinmain", previewStationName: "Frankfurt (Main) Hbf"), filename: "05c_quick_spot_photo_only_\(suffix).png", style: style, container: partial)

            // Logbuch & Stats & Settings
            try render(SpottedHistoryView(), filename: "06_logbook_tickets_\(suffix).png", style: style, container: partial)
            try render(SpottedHistoryView(), filename: "07_logbook_unidentified_\(suffix).png", style: style, container: unidentified)
            try render(StatsView(), filename: "08_stats_achievements_\(suffix).png", style: style, container: partial)
            try render(SettingsView(), filename: "10_settings_\(suffix).png", style: style, container: partial)

            // DB-Bingo (3x3, 4x4, 5x5, Gewinnlinie)
            try render(DBBingoView(), filename: "09_db_bingo_3x3_hits_\(suffix).png", style: style, container: partial)
            try render(DBBingoView(), filename: "09b_db_bingo_4x4_\(suffix).png", style: style, container: bingo4x4)
            try render(DBBingoView(), filename: "09c_db_bingo_5x5_\(suffix).png", style: style, container: bingo5x5)
            try render(DBBingoView(), filename: "09d_db_bingo_3x3_win_\(suffix).png", style: style, container: bingo3x3Win)
        }

        try render(TrainCatalogView(), filename: "11_train_dex_empty_dark.png", style: .dark, container: empty)
        try render(TrainCatalogView(), filename: "11_train_dex_empty_light.png", style: .light, container: empty)
        try render(TrainCatalogView(), filename: "12_train_dex_full_dark.png", style: .dark, container: full)
        try render(TrainCatalogView(), filename: "13_train_dex_a11y_large_type.png", style: .dark, dynamicType: .accessibility3, container: partial)
        try render(TrainCatalogView(), filename: "14_train_dex_small_iphone.png", size: CGSize(width: 375, height: 667), style: .dark, container: partial)
        try render(TrainCatalogView(), filename: "15_train_dex_custom_cover_real_photo.png", style: .dark, container: customCover)

        // Export genuine 3x Share-Card PNG
        let coverSpots = try customCover.mainContext.fetch(FetchDescriptor<SpottedTrain>())
        let iceSpot = try XCTUnwrap(coverSpots.first { $0.trainModel?.catalogID == "ice_3neo" && $0.photoData != nil })
        let shareCard = try XCTUnwrap(ShareCardRenderer.renderSpottingCard(spot: iceSpot))
        let sharePNG = try XCTUnwrap(shareCard.uiImage.pngData())
        attachPNG(sharePNG, filename: "16_share_card_spotting_export.png")
    }
}
