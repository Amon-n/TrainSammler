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
            if let demoState = DemoLaunchHarness.requestedState {
                let config = ModelConfiguration(schema: schema, isStoredInMemoryOnly: true)
                let store = try ModelContainer(for: schema, configurations: [config])
                try DataSeeder.seedCatalogIfNeeded(context: store.mainContext)
                try DemoLaunchHarness.populate(state: demoState, context: store.mainContext)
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
}

@MainActor
private enum DemoLaunchHarness {
    static var requestedState: DemoLaunchState? {
        let args = ProcessInfo.processInfo.arguments
        guard let flagIndex = args.firstIndex(of: "-demoState"),
              args.indices.contains(flagIndex + 1) else {
            return nil
        }
        return DemoLaunchState(rawValue: args[flagIndex + 1].lowercased())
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
            setAsCover: Bool = false
        ) {
            guard let train = byCatalogID[catalogID] else { return }
            let photo = photoColor.flatMap { makePlaceholderJPEG(color: $0, title: train.seriesCode) }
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
            addSampleSpot(catalogID: "ice_3neo", hoursAgo: 2, station: "Köln Hbf, Gleis 4", tz: "Tz 8012", notes: "Pünktliche Einfahrt bei Sonnenschein.", photoColor: .systemRed, setAsCover: true)
            addSampleSpot(catalogID: "ice_4", hoursAgo: 26, station: "Berlin Hbf", tz: "Tz 9024", notes: "Doppeltraktion Richtung München.")
            addSampleSpot(catalogID: "ice_regenbogen", hoursAgo: 72, station: "Frankfurt (Main) Hbf", tz: "Tz 304", notes: "Sonderlackierung wunderbar sichtbar!", photoColor: .systemPurple)
            addSampleSpot(catalogID: "desiro_hc", hoursAgo: 18, station: "Düsseldorf Hbf", tz: "462 083", notes: "RRX auf dem RE 1.")
            addSampleSpot(catalogID: "coradia_lint", hoursAgo: 48, station: "Trier Hbf", tz: "622 015", notes: "Regionalbahn auf der Eifelstrecke.")
            addSampleSpot(catalogID: "coradia_ilint", hoursAgo: 96, station: "Bremervörde", tz: "654 102", notes: "Wasserstoffzug im Regelbetrieb.")
            addSampleSpot(catalogID: "s_bahn_br423", hoursAgo: 6, station: "München Ost", tz: "423 114", notes: "S3 nach Mammendorf.")
            addSampleSpot(catalogID: "s_bahn_br481", hoursAgo: 30, station: "Berlin Alexanderplatz", tz: "481 207", notes: "Ringbahn im Berufsverkehr.")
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
                photoData: makePlaceholderJPEG(color: .darkGray, title: "Unbekannt #1"),
                notes: "Schnappschuss vom Nachbargleis",
                trainModel: nil
            )
            let unknown2 = SpottedTrain(
                spottedAt: now.addingTimeInterval(-7200),
                stationOrLocationName: "Hamburg Hbf",
                photoData: makePlaceholderJPEG(color: .systemBlue, title: "Unbekannt #2"),
                notes: "Welcher S-Bahn-Typ ist das?",
                trainModel: nil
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
