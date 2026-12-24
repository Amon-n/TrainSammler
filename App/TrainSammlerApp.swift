import SwiftUI
import SwiftData
#if DEBUG
import UIKit
#endif

@main
struct TrainSammlerApp: App {
    var body: some Scene {
        WindowGroup {
            LibraryRootView()
        }
    }
}

private struct LibraryRootView: View {
    @State private var container: ModelContainer?
    @State private var loadError: String?

    var body: some View {
        Group {
            if let container {
                ContentView().modelContainer(container)
            } else if let loadError {
                ContentUnavailableView {
                    Label("Sammlung konnte nicht geöffnet werden", systemImage: "externaldrive.badge.exclamationmark")
                } description: {
                    Text(loadError)
                } actions: {
                    Button("Erneut versuchen", action: openLibrary)
                }
            } else {
                ProgressView("Sammlung wird geöffnet …")
            }
        }
        .task {
            if container == nil && loadError == nil { openLibrary() }
        }
    }

    @MainActor
    private func openLibrary() {
        do {
            let schema = Schema([TrainModel.self, SpottedTrain.self, BingoGame.self, BingoCell.self])

            #if DEBUG
            if let upgradeDir = DemoLaunchHarness.requestedUpgradeReportDirectory {
                let storeURL = upgradeDir.appendingPathComponent("trainsammler.store")
                let config = ModelConfiguration(schema: schema, url: storeURL)
                let store = try ModelContainer(for: schema, configurations: [config])
                try DataSeeder.seedCatalogIfNeeded(context: store.mainContext)
                try DemoLaunchHarness.writeUpgradeVerificationReport(context: store.mainContext, outputDirectory: upgradeDir)
                exit(0)
            }
            if ProcessInfo.processInfo.arguments.contains("-verifyUpgradeReport") {
                let config = ModelConfiguration(schema: schema)
                let store = try ModelContainer(for: schema, configurations: [config])
                try DataSeeder.seedCatalogIfNeeded(context: store.mainContext)
                try DemoLaunchHarness.writeUpgradeVerificationReport(context: store.mainContext)
                exit(0)
            }
            if let demoState = DemoLaunchHarness.requestedState {
                let config = ModelConfiguration(schema: schema, isStoredInMemoryOnly: true)
                let store = try ModelContainer(for: schema, configurations: [config])
                try DataSeeder.seedCatalogIfNeeded(context: store.mainContext)
                try DemoLaunchHarness.populate(state: demoState, context: store.mainContext)
                if let exportName = DemoLaunchHarness.requestedExportShareCardFilename {
                    try DemoLaunchHarness.exportShareCardPNG(filename: exportName, context: store.mainContext)
                }
                container = store
                loadError = nil
                return
            }
            #endif

            let config = ModelConfiguration(schema: schema)
            let store = try ModelContainer(for: schema, configurations: [config])
            try DataSeeder.seedCatalogIfNeeded(context: store.mainContext)
            container = store
            loadError = nil
        } catch {
            loadError = error.localizedDescription
        }
    }
}

extension View {
    func operationError(_ message: Binding<String?>) -> some View {
        alert("Aktion fehlgeschlagen", isPresented: Binding(
            get: { message.wrappedValue != nil },
            set: { if !$0 { message.wrappedValue = nil } }
        )) {
            Button("OK") { message.wrappedValue = nil }
        } message: {
            Text(message.wrappedValue ?? "")
        }
    }
}

#if DEBUG
private enum DemoLaunchState: String {
    case empty
    case partial
    case full
    case unidentified
    case customCoverReal
}

@MainActor
private enum DemoLaunchHarness {
    static var requestedState: DemoLaunchState? {
        let args = ProcessInfo.processInfo.arguments
        guard let flagIndex = args.firstIndex(of: "-demoState"),
              args.indices.contains(flagIndex + 1) else {
            return nil
        }
        return DemoLaunchState(rawValue: args[flagIndex + 1]) ?? DemoLaunchState(rawValue: args[flagIndex + 1].lowercased())
    }

    static var requestedUpgradeReportDirectory: URL? {
        let args = ProcessInfo.processInfo.arguments
        guard let flagIndex = args.firstIndex(of: "-verifyUpgradeReport"),
              args.indices.contains(flagIndex + 1),
              !args[flagIndex + 1].hasPrefix("-") else {
            return nil
        }
        return URL(fileURLWithPath: args[flagIndex + 1], isDirectory: true)
    }

    static var requestedExportShareCardFilename: String? {
        let args = ProcessInfo.processInfo.arguments
        guard let flagIndex = args.firstIndex(of: "-exportShareCardPath"),
              args.indices.contains(flagIndex + 1) else {
            return nil
        }
        return args[flagIndex + 1]
    }

    static func populate(state: DemoLaunchState, context: ModelContext) throws {
        guard state != .empty else { return }

        let allTrains = try context.fetch(FetchDescriptor<TrainModel>())
        let activeTrains = SpottingService.activeCatalogTrains(from: allTrains)
        let byCatalogID = Dictionary(activeTrains.map { ($0.resolvedCatalogID, $0) }, uniquingKeysWith: { first, _ in first })
        let now = Date()

        func addSampleSpot(
            catalogID: String,
            hoursAgo: Double,
            station: String,
            tz: String?,
            notes: String?,
            photoColor: UIColor? = nil,
            bundleAssetName: String? = nil,
            setAsCover: Bool = false
        ) {
            guard let train = byCatalogID[catalogID] else { return }
            let photo: Data?
            if let bundleAssetName, let img = UIImage(named: bundleAssetName) {
                photo = ImageCompressor.compress(image: img, maxDimension: 1200, quality: 0.85)
            } else {
                photo = photoColor.flatMap { makePlaceholderJPEG(color: $0, title: train.seriesCode) }
            }
            let spot = SpottedTrain(
                spottedAt: now.addingTimeInterval(-hoursAgo * 3600),
                tzNumber: tz,
                latitude: 50.9429,
                longitude: 6.9589,
                stationOrLocationName: station,
                photoData: photo,
                notes: notes,
                trainModel: train
            )
            context.insert(spot)
            if setAsCover && photo != nil {
                train.customCoverSpottingID = spot.id
            }
        }

        switch state {
        case .empty:
            break
        case .partial:
            addSampleSpot(catalogID: "ice_3neo", hoursAgo: 2, station: "Köln Hbf, Gleis 4", tz: "Tz 8012", notes: "Pünktliche Einfahrt bei Sonnenschein.", bundleAssetName: "ice_3neo_interior", setAsCover: false)
            addSampleSpot(catalogID: "ice_4", hoursAgo: 26, station: "Berlin Hbf", tz: "Tz 9024", notes: "Doppeltraktion Richtung München.")
            addSampleSpot(catalogID: "ice_regenbogen", hoursAgo: 72, station: "Frankfurt (Main) Hbf", tz: "Tz 304", notes: "Sonderlackierung wunderbar sichtbar!", bundleAssetName: "ice_regenbogen_detail")
            addSampleSpot(catalogID: "desiro_hc", hoursAgo: 18, station: "Düsseldorf Hbf", tz: "462 083", notes: "RRX auf dem RE 1.")
            addSampleSpot(catalogID: "coradia_continental", hoursAgo: 10, station: "Hagen Hbf", tz: "1440 020", notes: "Frisch aktualisiertes Bild im Train-Dex!")
            addSampleSpot(catalogID: "coradia_lint", hoursAgo: 48, station: "Trier Hbf", tz: "622 015", notes: "Regionalbahn auf der Eifelstrecke.")
            addSampleSpot(catalogID: "coradia_ilint", hoursAgo: 96, station: "Bremervörde", tz: "554 102", notes: "Wasserstoffzug im Regelbetrieb.")
            addSampleSpot(catalogID: "s_bahn_br423", hoursAgo: 6, station: "München Ost", tz: "423 114", notes: "S3 nach Mammendorf.")
            addSampleSpot(catalogID: "s_bahn_br481", hoursAgo: 30, station: "Berlin Alexanderplatz", tz: "481 207", notes: "Ringbahn im Berufsverkehr.")
            try context.save()
        case .customCoverReal:
            addSampleSpot(catalogID: "ice_3neo", hoursAgo: 2, station: "Köln Hbf, Gleis 4", tz: "Tz 8012", notes: "Persönliches Titelbild (Eigenaufnahme-Test).", bundleAssetName: "ice_3neo_interior", setAsCover: true)
            addSampleSpot(catalogID: "s_bahn_br481", hoursAgo: 8, station: "Berlin Hbf", tz: "481 215", notes: "Persönliches Titelbild S-Bahn Berlin.", bundleAssetName: "s_bahn_br481_mod", setAsCover: true)
            addSampleSpot(catalogID: "coradia_continental", hoursAgo: 14, station: "Aachen Hbf", tz: "1440 020", notes: "BR 1440 im Sonnenlicht.", bundleAssetName: "coradia_continental_front", setAsCover: true)
            addSampleSpot(catalogID: "ice_regenbogen", hoursAgo: 72, station: "Stuttgart Hbf", tz: "Tz 304", notes: "Regenbogen-ICE Sonderzug.")
            addSampleSpot(catalogID: "coradia_ilint", hoursAgo: 96, station: "Frankfurt (Main) Hbf", tz: "554 609", notes: "Wasserstoffzug BR 554.")
            addSampleSpot(catalogID: "desiro_hc", hoursAgo: 18, station: "Düsseldorf Hbf", tz: "462 083", notes: "RRX auf dem RE 1.")
            try context.save()
        case .full:
            for (index, train) in activeTrains.enumerated() {
                let spot = SpottedTrain(
                    spottedAt: now.addingTimeInterval(-Double(index + 1) * 3600),
                    tzNumber: "Tz \(1000 + index)",
                    latitude: 52.5251,
                    longitude: 13.3694,
                    stationOrLocationName: index.isMultiple(of: 2) ? "Berlin Hbf" : "Köln Hbf",
                    photoData: index < 3 ? makePlaceholderJPEG(color: .systemIndigo, title: train.seriesCode) : nil,
                    notes: "Vollständige Demo-Sammlung",
                    trainModel: train
                )
                context.insert(spot)
            }
            try context.save()
        case .unidentified:
            addSampleSpot(catalogID: "ice_3neo", hoursAgo: 5, station: "Köln Hbf", tz: "Tz 8005", notes: "Erkannte Sichtung.")
            addSampleSpot(catalogID: "s_bahn_br423", hoursAgo: 12, station: "München Hbf", tz: "423 055", notes: "Erkannte S-Bahn.")

            // 2 unbestimmte Fotosichtungen (0 XP)
            let unknown1 = SpottedTrain(
                spottedAt: now.addingTimeInterval(-3600),
                stationOrLocationName: "Stuttgart Hbf",
                photoData: UIImage(named: "s_bahn_br430").flatMap { ImageCompressor.compress(image: $0, maxDimension: 1000, quality: 0.8) } ?? makePlaceholderJPEG(color: .darkGray, title: "Unbekannt #1"),
                notes: "Schnappschuss vom Nachbargleis",
                trainModel: nil,
                isPendingIdentification: true
            )
            let unknown2 = SpottedTrain(
                spottedAt: now.addingTimeInterval(-7200),
                stationOrLocationName: "Hamburg Hbf",
                photoData: UIImage(named: "s_bahn_br490").flatMap { ImageCompressor.compress(image: $0, maxDimension: 1000, quality: 0.8) } ?? makePlaceholderJPEG(color: .systemBlue, title: "Unbekannt #2"),
                notes: "Welcher S-Bahn-Typ ist das?",
                trainModel: nil,
                isPendingIdentification: true
            )
            context.insert(unknown1)
            context.insert(unknown2)

            // 1 Altbestand BR 423 / 430 mit Sichtung zum Testen der Klärung
            let legacy = TrainModel(
                seriesCode: "BR 423 / 430",
                commercialName: "S-Bahn Triebzug (Altbestand)",
                designation: "BR 423 oder BR 430 – bitte zuordnen",
                rarity: .common,
                category: .sBahn,
                overviewDescription: "Altbestand-Eintrag aus einer früheren Version.",
                assetName: "s_bahn_br423",
                maxSpeedKmH: 140,
                catalogID: TrainCatalogData.legacy423430CatalogID,
                isLegacyEntry: true
            )
            context.insert(legacy)
            let legacySpot = SpottedTrain(
                spottedAt: now.addingTimeInterval(-172800),
                tzNumber: "423 / 430",
                stationOrLocationName: "Frankfurt (Main) Hbf",
                notes: "Aus v2.0 übernommen – bitte klären.",
                trainModel: legacy
            )
            context.insert(legacySpot)
            try context.save()
        }
    }

    static func exportShareCardPNG(filename: String, context: ModelContext) throws {
        let spots = try context.fetch(FetchDescriptor<SpottedTrain>(sortBy: [SortDescriptor(\.spottedAt, order: .reverse)]))
        guard let targetSpot = spots.first(where: { $0.trainModel?.catalogID == "ice_3neo" && $0.photoData != nil })
                ?? spots.first(where: { $0.photoData != nil }) else {
            return
        }
        guard let rendered = ShareCardRenderer.renderSpottingCard(spot: targetSpot),
              let png = rendered.uiImage.pngData() else {
            return
        }
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let outURL = docs.appendingPathComponent(filename)
        try png.write(to: outURL, options: .atomic)
    }

    static func writeUpgradeVerificationReport(context: ModelContext, outputDirectory: URL? = nil) throws {
        let docs = outputDirectory ?? FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let trains = try context.fetch(FetchDescriptor<TrainModel>())
        let spottings = try context.fetch(FetchDescriptor<SpottedTrain>())
        let bingos = try context.fetch(FetchDescriptor<BingoGame>())
        let activeTrains = SpottingService.activeCatalogTrains(from: trains)
        let stats = StatsCalculator.computeStats(allTrains: trains, allSpottings: spottings, bingoGames: bingos)

        let report: [String: Any] = [
            "catalogTotal": trains.count,
            "activeCatalogCount": activeTrains.count,
            "legacyEntries": trains.filter(\.isLegacyEntry).map {
                ["catalogID": $0.catalogID, "seriesCode": $0.seriesCode, "spotCount": $0.spottings.count, "category": $0.category.rawValue]
            },
            "br423IsSpotted": activeTrains.first(where: { $0.catalogID == "s_bahn_br423" })?.isSpotted ?? false,
            "br430IsSpotted": activeTrains.first(where: { $0.catalogID == "s_bahn_br430" })?.isSpotted ?? false,
            "coradiaILintSeriesCode": activeTrains.first(where: { $0.catalogID == "coradia_ilint" })?.seriesCode ?? "",
            "totalSpottings": spottings.count,
            "statsTotalSpottings": stats.totalSpottings,
            "unidentifiedSpottingCount": stats.unidentifiedSpottingCount,
            "spottingsWithPhoto": spottings.filter { $0.photoData != nil }.count,
            "spottingsWithNotes": spottings.filter { ($0.notes?.isEmpty == false) }.count,
            "spottingsWithTz": spottings.filter { ($0.tzNumber?.isEmpty == false) }.count,
            "spottingsWithCoords": spottings.filter { $0.latitude != nil && $0.longitude != nil }.count,
            "archivedBingoCount": bingos.filter(\.isArchived).count,
            "activeBingoCount": bingos.filter { !$0.isArchived }.count,
            "activeBingoCheckedCells": bingos.first(where: { !$0.isArchived })?.checkedIncidentsCount ?? 0,
            "totalScore": stats.totalScore,
            "spottingScore": stats.spottingScore,
            "bingoScore": stats.bingoScore,
            "userRank": stats.userRank.rawValue,
            "unlockedAchievements": stats.achievements.filter(\.isUnlocked).map(\.id).sorted()
        ]
        let reportData = try JSONSerialization.data(withJSONObject: report, options: [.prettyPrinted, .sortedKeys])
        try reportData.write(to: docs.appendingPathComponent("v21_after_stats.json"), options: .atomic)

        // Backup-Prüfungen (echtes v1-Backup aus v2.0 + v2-Roundtrip)
        var backupReport: [String: Any] = [:]
        let v1URL = docs.appendingPathComponent("v20_backup.json")
        if let v1Data = try? Data(contentsOf: v1URL) {
            let schema = Schema([TrainModel.self, SpottedTrain.self, BingoGame.self, BingoCell.self])
            let memContainer = try ModelContainer(for: schema, configurations: [ModelConfiguration(schema: schema, isStoredInMemoryOnly: true)])
            let memCtx = memContainer.mainContext
            try DataSeeder.seedCatalogIfNeeded(context: memCtx)
            let v1Summary = try BackupService.importBackup(from: v1Data, context: memCtx)
            let impTrains = try memCtx.fetch(FetchDescriptor<TrainModel>())
            let impSpots = try memCtx.fetch(FetchDescriptor<SpottedTrain>())
            let impBingos = try memCtx.fetch(FetchDescriptor<BingoGame>())
            let impStats = StatsCalculator.computeStats(allTrains: impTrains, allSpottings: impSpots, bingoGames: impBingos)
            backupReport["v1Import"] = [
                "importedSpottings": v1Summary.importedSpottings,
                "importedBingos": v1Summary.importedBingos,
                "spottingsWithPhoto": impSpots.filter { $0.photoData != nil }.count,
                "legacy423430Count": impTrains.filter { $0.catalogID == TrainCatalogData.legacy423430CatalogID }.count,
                "br423IsSpotted": impTrains.first(where: { $0.catalogID == "s_bahn_br423" })?.isSpotted ?? false,
                "br430IsSpotted": impTrains.first(where: { $0.catalogID == "s_bahn_br430" })?.isSpotted ?? false,
                "totalScore": impStats.totalScore
            ]

            // v2-Roundtrip inkl. Custom Cover & unbestimmter Sichtung
            if let ice = impTrains.first(where: { $0.catalogID == "ice_3neo" }),
               let photo = UIImage(named: "ice_3neo").flatMap({ ImageCompressor.compress(image: $0, maxDimension: 600, quality: 0.7) }) {
                let (coverSpot, _) = try SpottingService.saveSpotting(for: ice, tzNumber: "Tz 8099", stationOrLocationName: "Köln Hbf", photoData: photo, context: memCtx)
                try SpottingService.setCustomCover(coverSpot, for: ice, context: memCtx)
                let pendingSpot = try SpottingService.saveUnidentifiedSpotting(stationOrLocationName: "Hamm", notes: "Roundtrip offen", photoData: photo, context: memCtx)

                let allMemSpots = try memCtx.fetch(FetchDescriptor<SpottedTrain>())
                let v2Data = try BackupService.createBackupData(spottings: allMemSpots, archivedBingos: impBingos.filter(\.isArchived), trains: impTrains)
                let rtContainer = try ModelContainer(for: schema, configurations: [ModelConfiguration(schema: schema, isStoredInMemoryOnly: true)])
                let rtCtx = rtContainer.mainContext
                try DataSeeder.seedCatalogIfNeeded(context: rtCtx)
                let rtSummary = try BackupService.importBackup(from: v2Data, context: rtCtx)
                let rtTrains = try rtCtx.fetch(FetchDescriptor<TrainModel>())
                let rtSpots = try rtCtx.fetch(FetchDescriptor<SpottedTrain>())
                backupReport["v2Roundtrip"] = [
                    "importedSpottings": rtSummary.importedSpottings,
                    "importedBingos": rtSummary.importedBingos,
                    "restoredCustomCovers": rtSummary.restoredCustomCovers,
                    "coverRestoredCorrectly": rtTrains.first(where: { $0.catalogID == "ice_3neo" })?.customCoverSpotting?.id == coverSpot.id,
                    "pendingRestoredUnidentified": rtSpots.first(where: { $0.id == pendingSpot.id })?.isUnidentified ?? false,
                    "pendingPointsEarned": rtSpots.first(where: { $0.id == pendingSpot.id })?.pointsEarned ?? -1
                ]
            }
        }
        let backupData = try JSONSerialization.data(withJSONObject: backupReport, options: [.prettyPrinted, .sortedKeys])
        try backupData.write(to: docs.appendingPathComponent("v21_backup_verification.json"), options: .atomic)
    }

    private static func makePlaceholderJPEG(color: UIColor, title: String) -> Data? {
        let size = CGSize(width: 640, height: 400)
        let renderer = UIGraphicsImageRenderer(size: size)
        let image = renderer.image { ctx in
            color.setFill()
            ctx.fill(CGRect(origin: .zero, size: size))
            let attrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.monospacedSystemFont(ofSize: 36, weight: .bold),
                .foregroundColor: UIColor.white
            ]
            let textSize = (title as NSString).size(withAttributes: attrs)
            let origin = CGPoint(
                x: (size.width - textSize.width) / 2,
                y: (size.height - textSize.height) / 2
            )
            (title as NSString).draw(at: origin, withAttributes: attrs)
        }
        return image.jpegData(compressionQuality: 0.75)
    }
}
#endif
