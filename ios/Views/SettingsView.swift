import SwiftUI
import SwiftData
import UniformTypeIdentifiers

@MainActor
public struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var modelContext
    @Query private var spottings: [SpottedTrain]
    @Query private var allTrains: [TrainModel]
    @Query(filter: #Predicate<BingoGame> { $0.isArchived }) private var archivedBingos: [BingoGame]

    @State private var showDeleteAllAlert = false
    @State private var showDeleteBingoAlert = false
    @State private var showAttributionSheet = false

    // Backup-Zustände
    @State private var backupDocument = BackupFileDocument()
    @State private var showingExporter = false
    @State private var showingImporter = false
    @State private var backupStatusTitle = ""
    @State private var backupStatusMessage: String?

    public init() {}

    private var unidentifiedCount: Int {
        spottings.filter(\.isUnidentified).count
    }

    private var customCoverCount: Int {
        allTrains.filter(\.hasCustomCover).count
    }

    private var defaultBackupFilename: String {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        return "TrainSammler-Backup-\(formatter.string(from: Date()))"
    }

    public var body: some View {
        NavigationStack {
            List {
                // 1. App Info Header
                Section {
                    HStack(spacing: 16) {
                        Image(systemName: "tram.fill")
                            .font(.system(size: 32))
                            .foregroundStyle(.white)
                            .frame(width: 64, height: 64)
                            .background(AppTheme.brandHeroGradient)
                            .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous))
                            .shadow(color: AppTheme.brand.opacity(0.24), radius: 8, y: 4)

                        VStack(alignment: .leading, spacing: 4) {
                            Text("TrainSammler")
                                .font(.title3.weight(.bold))

                            Text(appVersionString)
                                .font(AppTheme.Typography.technicalCaption)
                                .foregroundStyle(.secondary)

                            Text("Offenes Trainspotting für iOS")
                                .font(.caption2.weight(.medium))
                                .foregroundStyle(AppTheme.brandText)
                        }
                    }
                    .padding(.vertical, 4)
                }

                // 2. Datenschutz & Privatsphäre
                Section(header: Text("Datenschutz & Privatsphäre")) {
                    HStack(spacing: 12) {
                        Image(systemName: "hand.raised.fill")
                            .foregroundStyle(AppTheme.success)
                            .frame(width: 24)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("100% Offline & Privat")
                                .font(.subheadline.weight(.semibold))
                            Text("Alle Fotos, GPS-Standorte und Sichtungsdaten verbleiben ausschließlich lokal auf deinem Gerät.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 4)

                    HStack(spacing: 12) {
                        Image(systemName: "network.slash")
                            .foregroundStyle(.secondary)
                            .frame(width: 24)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Kein Tracking & keine Accounts")
                                .font(.subheadline.weight(.semibold))
                            Text("Keine Analyse-Tools, keine Werbetracker, keine Registrierung.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 4)
                }

                // 3. Open Source & Lizenzen
                Section(header: Text("Open Source & Lizenzen")) {
                    Link(destination: URL(string: "https://github.com/Amon-n/TrainSammler")!) {
                        HStack {
                            Image(systemName: "chevron.left.forwardslash.chevron.right")
                                .foregroundStyle(.primary)
                                .frame(width: 24)
                            Text("Quellcode auf GitHub")
                                .font(.subheadline)
                                .foregroundStyle(.primary)
                            Spacer()
                            Image(systemName: "arrow.up.right")
                                .font(.caption)
                                .foregroundStyle(.tertiary)
                        }
                    }

                    Button {
                        showAttributionSheet = true
                    } label: {
                        HStack {
                            Image(systemName: "photo.stack")
                                .foregroundStyle(AppTheme.brandText)
                                .frame(width: 24)
                            Text("Bildnachweise (Wikimedia Commons)")
                                .font(.subheadline)
                                .foregroundStyle(.primary)
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.caption)
                                .foregroundStyle(.tertiary)
                        }
                    }

                    HStack {
                        Image(systemName: "doc.plaintext")
                            .foregroundStyle(.secondary)
                            .frame(width: 24)
                        Text("Lizenz: MIT License")
                            .font(.subheadline)
                        Spacer()
                    }
                }

                // 4. Lokales Backup & Wiederherstellung
                Section(
                    header: Text("Lokales Backup (v2)"),
                    footer: Text("Exportiert alle Sichtungen (inkl. Fotos, offener Sichtungen und persönlicher Titelbilder) sowie gespeicherte Bingo-Fahrten als lokale JSON-Datei. Backups aus Version 2.0 bleiben kompatibel.")
                ) {
                    VStack(alignment: .leading, spacing: 4) {
                        HStack(spacing: 12) {
                            Image(systemName: "internaldrive.fill")
                                .foregroundStyle(AppTheme.success)
                                .frame(width: 24)
                            Text("\(spottings.count) Sichtungen · \(archivedBingos.count) Bingo-Fahrten")
                                .font(.caption.weight(.medium))
                                .monospacedDigit()
                                .foregroundStyle(.secondary)
                        }

                        if unidentifiedCount > 0 || customCoverCount > 0 {
                            let details = [
                                unidentifiedCount > 0 ? "\(unidentifiedCount) noch unbestimmt" : nil,
                                customCoverCount > 0 ? "\(customCoverCount) Titelbilder" : nil
                            ].compactMap { $0 }.joined(separator: " · ")

                            Text("Enthalten: \(details)")
                                .font(.caption2)
                                .foregroundStyle(.tertiary)
                                .padding(.leading, 36)
                        }
                    }

                    Button {
                        exportBackup()
                    } label: {
                        HStack {
                            Image(systemName: "square.and.arrow.up")
                                .foregroundStyle(AppTheme.brandText)
                                .frame(width: 24)
                            Text("Backup exportieren (.json)")
                                .font(.subheadline)
                                .foregroundStyle(.primary)
                        }
                    }
                    .disabled(spottings.isEmpty && archivedBingos.isEmpty)
                    .fileExporter(
                        isPresented: $showingExporter,
                        document: backupDocument,
                        contentType: .json,
                        defaultFilename: defaultBackupFilename
                    ) { result in
                        switch result {
                        case .success:
                            backupStatusTitle = "Backup exportiert"
                            var detail = "\(spottings.count) Sichtungen und \(archivedBingos.count) Bingo-Fahrten wurden lokal gesichert."
                            if unidentifiedCount > 0 {
                                detail += " Darin enthalten: \(unidentifiedCount) unbestimmte Sichtungen."
                            }
                            backupStatusMessage = detail
                        case .failure(let error):
                            guard (error as NSError).code != NSUserCancelledError else { return }
                            backupStatusTitle = "Export fehlgeschlagen"
                            backupStatusMessage = error.localizedDescription
                        }
                    }

                    Button {
                        showingImporter = true
                    } label: {
                        HStack {
                            Image(systemName: "square.and.arrow.down")
                                .foregroundStyle(AppTheme.brandText)
                                .frame(width: 24)
                            Text("Backup importieren…")
                                .font(.subheadline)
                                .foregroundStyle(.primary)
                        }
                    }
                    .fileImporter(
                        isPresented: $showingImporter,
                        allowedContentTypes: [.json]
                    ) { result in
                        handleImportResult(result)
                    }
                }

                // 5. Datenverwaltung
                Section(header: Text("Datenverwaltung")) {
                    Button(role: .destructive) {
                        showDeleteAllAlert = true
                    } label: {
                        HStack {
                            Image(systemName: "trash")
                            Text("Alle Zugsichtungen löschen (\(spottings.count))")
                        }
                        .font(.subheadline)
                    }
                    .disabled(spottings.isEmpty)

                    Button(role: .destructive) {
                        showDeleteBingoAlert = true
                    } label: {
                        HStack {
                            Image(systemName: "checkerboard.rectangle")
                            Text("Bingo-Logbuch leeren (\(archivedBingos.count))")
                        }
                        .font(.subheadline)
                    }
                    .disabled(archivedBingos.isEmpty)
                }

                // 6. Footer / Credits
                Section {
                    VStack(alignment: .center, spacing: 6) {
                        Text("Entwickelt für alle Bahn-Fans.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        Text("Nicht offiziell mit der Deutschen Bahn AG verbunden.")
                            .font(.caption2)
                            .foregroundStyle(.tertiary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 6)
                }
                .listRowBackground(Color.clear)
            }
            .navigationTitle("Einstellungen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Fertig") { dismiss() }
                }
            }
            .alert("Alle Sichtungen löschen?", isPresented: $showDeleteAllAlert) {
                Button("Abbrechen", role: .cancel) {}
                Button("Löschen", role: .destructive) { deleteAllSpottings() }
            } message: {
                Text("Bist du sicher? Alle deine gesammelten Zugsichtungen und Fotos werden unwiderruflich gelöscht.")
            }
            .alert("Bingo-Logbuch leeren?", isPresented: $showDeleteBingoAlert) {
                Button("Abbrechen", role: .cancel) {}
                Button("Löschen", role: .destructive) { deleteAllArchivedBingos() }
            } message: {
                Text("Möchtest du alle gespeicherten DB-Bingo-Fahrten aus dem Logbuch löschen?")
            }
            .alert(backupStatusTitle, isPresented: Binding(
                get: { backupStatusMessage != nil },
                set: { if !$0 { backupStatusMessage = nil } }
            )) {
                Button("OK") { backupStatusMessage = nil }
            } message: {
                Text(backupStatusMessage ?? "")
            }
            .sheet(isPresented: $showAttributionSheet) {
                AttributionSheetView()
            }
        }
    }

    private var appVersionString: String {
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "2.1"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"
        return "Version \(version) (Build \(build))"
    }

    private func exportBackup() {
        do {
            let data = try BackupService.createBackupData(
                spottings: spottings,
                archivedBingos: archivedBingos,
                trains: allTrains
            )
            backupDocument = BackupFileDocument(data: data)
            showingExporter = true
        } catch {
            backupStatusTitle = "Export fehlgeschlagen"
            backupStatusMessage = error.localizedDescription
        }
    }

    private func handleImportResult(_ result: Result<URL, Error>) {
        switch result {
        case .success(let url):
            let accessing = url.startAccessingSecurityScopedResource()
            defer {
                if accessing {
                    url.stopAccessingSecurityScopedResource()
                }
            }
            do {
                let data = try Data(contentsOf: url)
                let summary = try BackupService.importBackup(from: data, context: modelContext)
                UINotificationFeedbackGenerator().notificationOccurred(.success)
                backupStatusTitle = "Backup importiert"
                var message = "\(summary.importedSpottings) neue Sichtungen und \(summary.importedBingos) Bingo-Fahrten wiederhergestellt (Duplikate übersprungen)."
                if summary.restoredCustomCovers > 0 {
                    message += " \(summary.restoredCustomCovers) Titelbilder übernommen."
                }
                backupStatusMessage = message
            } catch {
                backupStatusTitle = "Import fehlgeschlagen"
                backupStatusMessage = "Die ausgewählte Datei konnte nicht eingelesen werden: \(error.localizedDescription)"
            }
        case .failure(let error):
            guard (error as NSError).code != NSUserCancelledError else { return }
            backupStatusTitle = "Import fehlgeschlagen"
            backupStatusMessage = error.localizedDescription
        }
    }

    private func deleteAllSpottings() {
        UINotificationFeedbackGenerator().notificationOccurred(.warning)
        for train in allTrains where train.customCoverSpottingID != nil {
            train.customCoverSpottingID = nil
        }
        for spot in spottings {
            ImageCompressor.invalidateThumbnail(id: spot.id)
            modelContext.delete(spot)
        }
        for legacyTrain in allTrains where legacyTrain.isLegacyEntry {
            modelContext.delete(legacyTrain)
        }
        do {
            try modelContext.save()
        } catch {
            modelContext.rollback()
            backupStatusTitle = "Löschen fehlgeschlagen"
            backupStatusMessage = error.localizedDescription
        }
    }

    private func deleteAllArchivedBingos() {
        UINotificationFeedbackGenerator().notificationOccurred(.warning)
        for game in archivedBingos {
            modelContext.delete(game)
        }
        do {
            try modelContext.save()
        } catch {
            modelContext.rollback()
            backupStatusTitle = "Löschen fehlgeschlagen"
            backupStatusMessage = error.localizedDescription
        }
    }
}

// MARK: - Bildnachweise (Dynamisch aus aktiven Katalog-Einträgen, alle 4 Kategorien)

private struct TrainImageAttribution: Identifiable {
    let id: String
    let category: String
    let train: String
    let perspective: String
    let author: String
    let license: String
    let commonsUrl: String?
}

struct AttributionSheetView: View {
    @Environment(\.dismiss) private var dismiss
    @Query(sort: \TrainModel.seriesCode) private var allTrains: [TrainModel]
    @State private var searchText = ""

    private var activeTrains: [TrainModel] {
        SpottingService.activeCatalogTrains(from: allTrains)
    }

    private var attributions: [TrainImageAttribution] {
        var entries: [TrainImageAttribution] = []
        var seen = Set<String>()

        for train in activeTrains {
            let categoryTitle = train.category.displayName
            let trainTitle = "\(train.displayTitle) (\(train.seriesCode))"
            for photo in train.galleryPhotos where photo.assetName != "et_423" {
                let uniqueKey = "\(train.resolvedCatalogID)_\(photo.assetName)"
                guard !seen.contains(uniqueKey) else { continue }
                seen.insert(uniqueKey)

                entries.append(
                    TrainImageAttribution(
                        id: uniqueKey,
                        category: categoryTitle,
                        train: trainTitle,
                        perspective: photo.label,
                        author: photo.photographer,
                        license: photo.license,
                        commonsUrl: photo.commonsUrl
                    )
                )
            }
        }

        if entries.isEmpty {
            for photo in TrainCatalogData.photoCatalog.values
                .filter({ $0.assetName != "et_423" })
                .sorted(by: { $0.assetName < $1.assetName }) {
                entries.append(
                    TrainImageAttribution(
                        id: photo.assetName,
                        category: "Gesamtkatalog",
                        train: photo.label,
                        perspective: photo.characteristicDescription,
                        author: photo.photographer,
                        license: photo.license,
                        commonsUrl: photo.commonsUrl
                    )
                )
            }
        }

        return entries
    }

    private var filteredAttributions: [TrainImageAttribution] {
        let query = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty else { return attributions }
        return attributions.filter {
            $0.train.localizedCaseInsensitiveContains(query) ||
            $0.perspective.localizedCaseInsensitiveContains(query) ||
            $0.author.localizedCaseInsensitiveContains(query) ||
            $0.category.localizedCaseInsensitiveContains(query)
        }
    }

    private var groupedAttributions: [String: [TrainImageAttribution]] {
        Dictionary(grouping: filteredAttributions, by: \.category)
    }

    private var orderedCategories: [String] {
        let preferred = TrainCategory.allCases.map(\.displayName) + ["Gesamtkatalog"]
        return preferred.filter { (groupedAttributions[$0]?.isEmpty == false) }
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 8) {
                            Image(systemName: "info.circle.fill")
                                .foregroundStyle(AppTheme.brandText)
                            Text("Open-Content Bildnachweise")
                                .font(.subheadline.weight(.semibold))
                        }
                        Text("Alle Modell- und Galeriebilder stammen aus Wikimedia Commons und stehen unter freien Lizenzen (CC BY / CC BY-SA / CC0). Sie werden in Übereinstimmung mit den jeweiligen Urheber- und Lizenzbestimmungen genutzt.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    .padding(.vertical, 4)
                }

                ForEach(orderedCategories, id: \.self) { cat in
                    if let items = groupedAttributions[cat], !items.isEmpty {
                        Section(header: Text(cat)) {
                            ForEach(items) { item in
                                VStack(alignment: .leading, spacing: 5) {
                                    Text(item.train)
                                        .font(.subheadline.weight(.semibold))

                                    HStack {
                                        Text(item.perspective)
                                            .font(.caption2)
                                            .foregroundStyle(.secondary)
                                        Spacer()
                                        Text(item.license)
                                            .font(AppTheme.Typography.technicalCaption.weight(.bold))
                                            .foregroundStyle(AppTheme.brandText)
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 2)
                                            .background(AppTheme.brandText.opacity(0.12), in: Capsule())
                                    }

                                    HStack {
                                        Text("Foto: \(item.author)")
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                        Spacer()
                                        if let urlStr = item.commonsUrl, let url = URL(string: urlStr) {
                                            Link(destination: url) {
                                                Image(systemName: "arrow.up.right.square")
                                                    .font(.caption)
                                                    .foregroundStyle(AppTheme.brandText)
                                            }
                                            .accessibilityLabel("Quelle auf Wikimedia Commons öffnen")
                                        }
                                    }
                                }
                                .padding(.vertical, 3)
                            }
                        }
                    }
                }
            }
            .searchable(text: $searchText, prompt: "Nachweise suchen")
            .navigationTitle("Bildnachweise (\(attributions.count))")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Fertig") { dismiss() }
                }
            }
        }
    }
}
