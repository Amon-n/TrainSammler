import SwiftUI
import SwiftData
import MapKit
import PhotosUI

@MainActor
public struct SpottedHistoryView: View {
    @Environment(\.modelContext) private var modelContext
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Query(sort: \SpottedTrain.spottedAt, order: .reverse) private var spottings: [SpottedTrain]
    @Query(sort: \TrainModel.seriesCode) private var allTrains: [TrainModel]
    @Query(
        filter: #Predicate<BingoGame> { $0.isArchived },
        sort: \BingoGame.startedAt,
        order: .reverse
    ) private var pastBingoGames: [BingoGame]

    @Binding private var selectedSection: LogbookSection
    @State private var viewMode: SpottingViewMode = .list
    @State private var inspectedTrain: TrainModel?
    @State private var inspectedBingoGame: BingoGame?
    @State private var selectedPhotoSpot: SpottedTrain?
    @State private var editingSpot: SpottedTrain?
    @State private var identifyingSpot: SpottedTrain?
    @State private var afterMapDismiss: (() -> Void)?
    @State private var deleteError: String?
    @State private var selectedMapSpot: SpottedTrain?
    @State private var searchText: String = ""

    // Identify-Toast
    @State private var toastInfo: IdentifyToastInfo? = nil

    private struct IdentifyToastInfo: Equatable {
        let icon: String
        let tint: Color
        let title: String
        let subtitle: String
        let badge: String?
    }

    private var activeTrains: [TrainModel] {
        SpottingService.activeCatalogTrains(from: allTrains)
    }

    private var filteredSpottings: [SpottedTrain] {
        let query = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !query.isEmpty else { return spottings }
        return spottings.filter { spot in
            if let model = spot.trainModel, model.matches(searchQuery: query) {
                return true
            }
            if spot.isUnidentified && ("unbestimmt".localizedCaseInsensitiveContains(query) || "offen".localizedCaseInsensitiveContains(query) || "später".localizedCaseInsensitiveContains(query)) {
                return true
            }
            if spot.isLegacyAmbiguousSeries && ("altbestand".localizedCaseInsensitiveContains(query) || "423".localizedCaseInsensitiveContains(query) || "430".localizedCaseInsensitiveContains(query)) {
                return true
            }
            return (spot.stationOrLocationName?.localizedCaseInsensitiveContains(query) ?? false) ||
                (spot.tzNumber?.localizedCaseInsensitiveContains(query) ?? false) ||
                (spot.notes?.localizedCaseInsensitiveContains(query) ?? false)
        }
    }

    private var unidentifiedSpottings: [SpottedTrain] {
        filteredSpottings.filter(\.isUnidentified)
    }

    private var legacySpottings: [SpottedTrain] {
        filteredSpottings.filter(\.isLegacyAmbiguousSeries)
    }

    private var regularSpottings: [SpottedTrain] {
        filteredSpottings.filter { !$0.isUnidentified && !$0.isLegacyAmbiguousSeries }
    }

    private var filteredBingoGames: [BingoGame] {
        let query = searchText.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !query.isEmpty else { return pastBingoGames }
        return pastBingoGames.filter { game in
            (game.travelTitle?.lowercased().contains(query) ?? false) ||
            game.startedAt.formatted(date: .abbreviated, time: .omitted).lowercased().contains(query) ||
            game.cells.contains { $0.isChecked && !$0.isJoker && $0.text.lowercased().contains(query) }
        }
    }

    public enum LogbookSection: String, CaseIterable, Identifiable {
        case spottings = "Sichtungen"
        case bingo = "DB-Bingo"

        public var id: String { rawValue }
    }

    public enum SpottingViewMode: String, CaseIterable {
        case list = "Liste"
        case map = "Karte"
    }

    public init(selectedSection: Binding<LogbookSection>? = nil) {
        if let binding = selectedSection {
            self._selectedSection = binding
        } else {
            self._selectedSection = .constant(.spottings)
        }
    }

    public var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker("Bereich", selection: $selectedSection) {
                    Text("Sichtungen (\(spottings.count))").tag(LogbookSection.spottings)
                    Text("DB-Bingo (\(pastBingoGames.count))").tag(LogbookSection.bingo)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, AppTheme.Spacing.md)
                .padding(.vertical, AppTheme.Spacing.xs)
                .background(AppTheme.canvas)

                Group {
                    if selectedSection == .spottings {
                        spottingsSection
                    } else {
                        bingoHistorySection
                    }
                }
            }
            .navigationTitle("Logbuch")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if selectedSection == .spottings && !spottings.isEmpty {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button {
                            UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                                viewMode = (viewMode == .list) ? .map : .list
                            }
                        } label: {
                            Image(systemName: viewMode == .list ? "map" : "list.bullet")
                        }
                        .accessibilityLabel(viewMode == .list ? "Kartenansicht öffnen" : "Listenansicht öffnen")
                    }
                }
            }
            .searchable(
                text: $searchText,
                prompt: selectedSection == .spottings
                    ? "Baureihe, Ort, Tz, Notiz, offen …"
                    : "Nach Reise oder Vorfall suchen..."
            )
            .background(AppTheme.canvas)
            .sheet(item: $inspectedTrain) { train in
                TrainDetailView(train: train)
            }
            .sheet(item: $inspectedBingoGame) { game in
                BingoArchiveDetailSheet(game: game)
            }
            .sheet(item: $selectedPhotoSpot) { spot in
                PhotoPreviewSheet(spot: spot)
            }
            .sheet(item: $editingSpot) { spot in
                EditSpottingSheet(spot: spot)
            }
            .sheet(item: $identifyingSpot) { spot in
                IdentifySpottingSheet(spot: spot, activeTrains: activeTrains) { train, reward in
                    if reward.isFirstCatch {
                        toastInfo = IdentifyToastInfo(
                            icon: "trophy.fill",
                            tint: AppTheme.gold,
                            title: "Erstfund: \(train.seriesCode)",
                            subtitle: "+\(reward.earnedPoints) XP (inkl. 2× Erstfund-Bonus)",
                            badge: "ERSTFUND"
                        )
                    } else if reward.isNewTzUnit {
                        toastInfo = IdentifyToastInfo(
                            icon: "checkmark.circle.fill",
                            tint: AppTheme.success,
                            title: "Zugeordnet: \(train.seriesCode)",
                            subtitle: "+\(reward.earnedPoints) XP gutgeschrieben.",
                            badge: "+TZ-BONUS"
                        )
                    } else {
                        toastInfo = IdentifyToastInfo(
                            icon: "checkmark.circle.fill",
                            tint: AppTheme.success,
                            title: "Zugeordnet: \(train.seriesCode)",
                            subtitle: "+\(reward.earnedPoints) XP gutgeschrieben.",
                            badge: nil
                        )
                    }
                }
            }
            .overlay(alignment: .top) {
                if let toast = toastInfo {
                    AppToastBanner(
                        icon: toast.icon,
                        tint: toast.tint,
                        title: toast.title,
                        subtitle: toast.subtitle,
                        badge: toast.badge
                    )
                    .transition(.move(edge: .top).combined(with: .opacity))
                }
            }
            .animation(reduceMotion ? nil : AppTheme.Motion.snappy, value: toastInfo)
            .task(id: toastInfo) {
                guard toastInfo != nil else { return }
                try? await Task.sleep(for: .seconds(3.6))
                guard !Task.isCancelled else { return }
                withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                    toastInfo = nil
                }
            }
            .operationError($deleteError)
            .sheet(item: $selectedMapSpot, onDismiss: {
                afterMapDismiss?()
                afterMapDismiss = nil
            }) { spot in
                MapSpotDetailSheet(
                    spot: spot,
                    onEdit: {
                        afterMapDismiss = { editingSpot = spot }
                        selectedMapSpot = nil
                    },
                    onIdentify: {
                        afterMapDismiss = { identifyingSpot = spot }
                        selectedMapSpot = nil
                    },
                    onOpenCatalog: {
                        afterMapDismiss = { inspectedTrain = spot.trainModel }
                        selectedMapSpot = nil
                    },
                    onPreviewPhoto: {
                        afterMapDismiss = { selectedPhotoSpot = spot }
                        selectedMapSpot = nil
                    }
                )
            }
        }
    }

    // MARK: - Zugsichtungen Sektion

    private var spottingsSection: some View {
        Group {
            if spottings.isEmpty {
                ContentUnavailableView(
                    "Noch keine Sichtungen",
                    systemImage: "tram",
                    description: Text("Nutze den Tab „Spotten“, um deinen ersten Zug oder ein Foto zu erfassen.")
                )
            } else if filteredSpottings.isEmpty {
                ContentUnavailableView.search(text: searchText)
            } else if viewMode == .list {
                ScrollView {
                    LazyVStack(spacing: AppTheme.Spacing.md) {
                        // 1. Noch zu bestimmen (unbestimmte Sichtungen)
                        if !unidentifiedSpottings.isEmpty {
                            VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
                                SectionHeaderView(
                                    title: "Noch zu bestimmen",
                                    trailing: "\(unidentifiedSpottings.count)",
                                    systemImage: "clock.badge.questionmark"
                                )
                                .padding(.horizontal, 4)

                                ForEach(unidentifiedSpottings) { spot in
                                    spottingTicketItem(spot: spot, needsAction: true)
                                }
                            }
                        }

                        // 2. Altbestand BR 423 / 430 (Klärung optional)
                        if !legacySpottings.isEmpty {
                            VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
                                SectionHeaderView(
                                    title: "Altbestand BR 423 / 430 klären",
                                    trailing: "\(legacySpottings.count)",
                                    systemImage: "exclamationmark.triangle"
                                )
                                .padding(.horizontal, 4)

                                ForEach(legacySpottings) { spot in
                                    spottingTicketItem(spot: spot, needsAction: true)
                                }
                            }
                        }

                        // 3. Reguläre Sichtungen als B3-Fahrkarten
                        if !regularSpottings.isEmpty {
                            VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
                                if !unidentifiedSpottings.isEmpty || !legacySpottings.isEmpty {
                                    SectionHeaderView(
                                        title: "Bestimmte Sichtungen",
                                        trailing: "\(regularSpottings.count)"
                                    )
                                    .padding(.horizontal, 4)
                                }

                                ForEach(regularSpottings) { spot in
                                    spottingTicketItem(spot: spot, needsAction: false)
                                }
                            }
                        }
                    }
                    .padding(.horizontal, AppTheme.Spacing.md)
                    .padding(.top, AppTheme.Spacing.xs)
                    .padding(.bottom, AppTheme.Spacing.xl)
                }
                .scrollDismissesKeyboard(.interactively)
            } else {
                mapView
            }
        }
    }

    private func spottingTicketItem(spot: SpottedTrain, needsAction: Bool) -> some View {
        Button {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            if needsAction {
                identifyingSpot = spot
            } else if let model = spot.trainModel {
                inspectedTrain = model
            } else {
                editingSpot = spot
            }
        } label: {
            SpottingRow(
                spot: spot,
                onPhotoTap: {
                    selectedPhotoSpot = spot
                },
                onIdentifyTap: needsAction ? {
                    identifyingSpot = spot
                } : nil
            )
        }
        .buttonStyle(ScalePressButtonStyle())
        .contextMenu {
            if spot.isUnidentified || spot.isLegacyUnlinked || spot.isLegacyAmbiguousSeries {
                Button {
                    identifyingSpot = spot
                } label: {
                    Label(
                        (spot.isUnidentified || spot.isLegacyUnlinked) ? "Baureihe bestimmen" : "Zu BR 423 oder 430 zuordnen",
                        systemImage: "sparkle.magnifyingglass"
                    )
                }
            }

            Button {
                editingSpot = spot
            } label: {
                Label("Sichtung bearbeiten", systemImage: "pencil")
            }

            if spot.photoData != nil {
                Button {
                    selectedPhotoSpot = spot
                } label: {
                    Label("Foto ansehen", systemImage: "photo")
                }
            }

            if let model = spot.trainModel {
                Button {
                    inspectedTrain = model
                } label: {
                    Label("Im Train-Dex öffnen", systemImage: "tram.fill")
                }
            }

            if !spot.isUnidentified {
                ShareLink(
                    item: LazySpottingShareCard(spot: spot),
                    subject: Text("\(spot.trainModel?.seriesCode ?? "Zug") gespottet!"),
                    preview: SharePreview(spot.trainModel?.seriesCode ?? "Zugsichtung")
                ) {
                    Label("Als Fahrkarte teilen", systemImage: "square.and.arrow.up")
                }
            }

            Divider()

            Button(role: .destructive) {
                deleteSingleSpotting(spot)
            } label: {
                Label("Löschen", systemImage: "trash")
            }
        }
    }

    private var mapView: some View {
        let spotsWithCoords = filteredSpottings.filter { $0.coordinate != nil }

        return ZStack(alignment: .topTrailing) {
            Map(initialPosition: initialCameraPosition(for: spotsWithCoords)) {
                ForEach(spotsWithCoords) { spot in
                    if let coord = spot.coordinate {
                        Annotation(
                            spot.trainModel?.seriesCode ?? "Offen",
                            coordinate: coord
                        ) {
                            Button {
                                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                selectedMapSpot = spot
                            } label: {
                                Image(systemName: spot.isUnidentified ? "questionmark" : "tram.fill")
                                    .font(.caption.weight(.bold))
                                    .padding(7)
                                    .background(
                                        spot.isUnidentified
                                            ? AppTheme.warning
                                            : (spot.trainModel?.rarity == .common ? AppTheme.brand : (spot.trainModel?.rarity.color ?? AppTheme.brand))
                                    )
                                    .foregroundStyle(.white)
                                    .clipShape(Circle())
                                    .overlay(
                                        Circle()
                                            .strokeBorder(.white, lineWidth: 2)
                                    )
                                    .shadow(color: .black.opacity(0.25), radius: 4, y: 2)
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel("\(spot.trainModel?.seriesCode ?? "Unbestimmte Sichtung") an \(spot.stationOrLocationName ?? "Standort")")
                        }
                    }
                }
            }

            Text(spotsWithCoords.isEmpty
                 ? "Keine GPS-Koordinaten vorhanden"
                 : "\(spotsWithCoords.count) Sichtungen auf Karte")
                .font(AppTheme.Typography.technicalCaption)
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .background(.regularMaterial, in: Capsule())
                .padding(12)
        }
    }

    private func initialCameraPosition(for spots: [SpottedTrain]) -> MapCameraPosition {
        let coords = spots.compactMap(\.coordinate)
        guard !coords.isEmpty else {
            return .region(
                MKCoordinateRegion(
                    center: CLLocationCoordinate2D(latitude: 51.1657, longitude: 10.4515),
                    span: MKCoordinateSpan(latitudeDelta: 6.5, longitudeDelta: 6.5)
                )
            )
        }

        let lats = coords.map(\.latitude)
        let lons = coords.map(\.longitude)
        let minLat = lats.min() ?? 51.1657
        let maxLat = lats.max() ?? 51.1657
        let minLon = lons.min() ?? 10.4515
        let maxLon = lons.max() ?? 10.4515

        let center = CLLocationCoordinate2D(
            latitude: (minLat + maxLat) / 2.0,
            longitude: (minLon + maxLon) / 2.0
        )
        let span = MKCoordinateSpan(
            latitudeDelta: max(0.15, (maxLat - minLat) * 1.4),
            longitudeDelta: max(0.15, (maxLon - minLon) * 1.4)
        )
        return .region(MKCoordinateRegion(center: center, span: span))
    }

    // MARK: - DB-Bingo Logbuch Sektion

    private var bingoHistorySection: some View {
        Group {
            if pastBingoGames.isEmpty {
                ContentUnavailableView(
                    "Keine Bingo-Runden archiviert",
                    systemImage: "checkerboard.rectangle",
                    description: Text("Sobald du eine Fahrt im DB-Bingo über „Fahrt im Logbuch speichern“ sicherst, erscheint sie hier dauerhaft.")
                )
            } else if filteredBingoGames.isEmpty {
                ContentUnavailableView.search(text: searchText)
            } else {
                BingoLogbookContentView(
                    allGames: pastBingoGames,
                    filteredGames: filteredBingoGames,
                    onInspect: { game in
                        inspectedBingoGame = game
                    },
                    onDelete: deleteBingoGames
                )
            }
        }
    }

    private func deleteSingleSpotting(_ spot: SpottedTrain) {
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        do {
            try SpottingService.deleteSpotting(spot, context: modelContext)
        } catch {
            deleteError = error.localizedDescription
        }
    }

    private func deleteBingoGames(at offsets: IndexSet) {
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        for game in offsets.map({ filteredBingoGames[$0] }) {
            modelContext.delete(game)
        }
        do {
            try modelContext.save()
        } catch {
            modelContext.rollback()
            deleteError = error.localizedDescription
        }
    }
}

// MARK: - B3-Fahrkarten-Zeile (SpottingRow)

public struct SpottingRow: View {
    public let spot: SpottedTrain
    public var onPhotoTap: (() -> Void)? = nil
    public var onIdentifyTap: (() -> Void)? = nil

    public init(
        spot: SpottedTrain,
        onPhotoTap: (() -> Void)? = nil,
        onIdentifyTap: (() -> Void)? = nil
    ) {
        self.spot = spot
        self.onPhotoTap = onPhotoTap
        self.onIdentifyTap = onIdentifyTap
    }

    private var borderColor: Color {
        if spot.isUnidentified || spot.isLegacyAmbiguousSeries {
            return AppTheme.warning.opacity(0.45)
        }
        if spot.trainModel?.rarity == .legendary {
            return AppTheme.gold.opacity(0.55)
        }
        return AppTheme.borderSubtle
    }

    public var body: some View {
        RailwayTicketCard(
            cornerRadius: AppTheme.Radius.card,
            notchRadius: 6,
            borderColor: borderColor,
            borderLineWidth: (spot.isUnidentified || spot.isLegacyAmbiguousSeries) ? 1.2 : 1,
            showShadow: true
        ) {
            HStack(spacing: AppTheme.Spacing.sm) {
                if let photoData = spot.photoData,
                   let uiImage = ImageCompressor.thumbnail(id: spot.id, data: photoData, maxPixelSize: 220) {
                    Button {
                        onPhotoTap?()
                    } label: {
                        ZStack(alignment: .bottomTrailing) {
                            Image(uiImage: uiImage)
                                .resizable()
                                .scaledToFill()
                                .frame(width: 72, height: 56)
                                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))

                            Image(systemName: "arrow.up.left.and.down.right.magnifyingglass")
                                .font(.system(size: 8, weight: .bold))
                                .foregroundStyle(.white)
                                .padding(3)
                                .background(Color.black.opacity(0.66), in: Circle())
                                .padding(3)
                        }
                    }
                    .buttonStyle(.borderless)
                    .accessibilityLabel("Foto im Vollbild ansehen")
                } else {
                    TrainImageView(
                        assetName: spot.trainModel?.assetName ?? "tram.fill",
                        fallbackSymbol: spot.isUnidentified ? "questionmark.circle" : "tram.fill"
                    )
                    .frame(width: 72, height: 56)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                }

                VStack(alignment: .leading, spacing: 3) {
                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                        Text(spot.isUnidentified ? "Noch zu bestimmen" : (spot.trainModel?.commercialName ?? "Zugsichtung"))
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.88)

                        Spacer()

                        if spot.isUnidentified {
                            Text("0 XP")
                                .font(AppTheme.Typography.technicalCaption.weight(.bold))
                                .foregroundStyle(AppTheme.warning)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2)
                                .background(AppTheme.warning.opacity(0.14), in: Capsule())
                        } else {
                            XPBadgePill(xp: spot.pointsEarned)
                        }
                    }

                    HStack(spacing: 6) {
                        if let train = spot.trainModel {
                            Text(train.seriesCode)
                                .font(AppTheme.Typography.seriesCode)
                                .foregroundStyle(.secondary)
                        }

                        if let tz = SpottedTrain.normalizedTz(spot.tzNumber) {
                            Text("· Tz \(tz)")
                                .font(AppTheme.Typography.technicalCaption)
                                .foregroundStyle(.secondary)
                        }

                        if spot.isLegacyAmbiguousSeries {
                            Text("Altbestand")
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(AppTheme.warning)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 1)
                                .background(AppTheme.warning.opacity(0.14), in: Capsule())
                        }
                    }

                    if let notes = spot.notes, !notes.isEmpty {
                        Text(notes)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                }
            }
            .padding(AppTheme.Spacing.sm)
        } footer: {
            HStack(spacing: 8) {
                if let location = spot.stationOrLocationName {
                    Label(location, systemImage: "mappin.and.ellipse")
                        .font(AppTheme.Typography.technicalCaption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                } else {
                    Text(spot.spottedAt.formatted(date: .abbreviated, time: .shortened))
                        .font(AppTheme.Typography.technicalCaption)
                        .foregroundStyle(.secondary)
                }

                Spacer()

                if let onIdentifyTap {
                    Button(action: onIdentifyTap) {
                        Label(
                            spot.isUnidentified ? "Bestimmen" : "Zuordnen",
                            systemImage: "sparkle.magnifyingglass"
                        )
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(AppTheme.brand)
                    }
                    .buttonStyle(.borderless)
                } else if spot.stationOrLocationName != nil {
                    Text(spot.spottedAt.formatted(date: .abbreviated, time: .shortened))
                        .font(AppTheme.Typography.technicalCaption)
                        .foregroundStyle(.tertiary)
                }
            }
            .padding(.horizontal, AppTheme.Spacing.sm)
            .padding(.vertical, 8)
        }
    }
}

// MARK: - Sheet: Unbestimmte oder Altbestand-Sichtung zuordnen

@MainActor
struct IdentifySpottingSheet: View {
    let spot: SpottedTrain
    let activeTrains: [TrainModel]
    let onIdentified: (TrainModel, SpottingService.IdentificationResult) -> Void

    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var modelContext

    @State private var selectedTrain: TrainModel? = nil
    @State private var tzInput: String
    @State private var stationInput: String
    @State private var notesInput: String
    @State private var showingPicker = false
    @State private var formError: String? = nil

    init(
        spot: SpottedTrain,
        activeTrains: [TrainModel],
        onIdentified: @escaping (TrainModel, SpottingService.IdentificationResult) -> Void
    ) {
        self.spot = spot
        self.activeTrains = activeTrains
        self.onIdentified = onIdentified
        self._tzInput = State(initialValue: spot.tzNumber ?? "")
        self._stationInput = State(initialValue: spot.stationOrLocationName ?? "")
        self._notesInput = State(initialValue: spot.notes ?? "")
    }

    private var candidateTrains: [TrainModel] {
        if spot.isLegacyAmbiguousSeries {
            let preferred = activeTrains.filter { $0.catalogID == "s_bahn_br423" || $0.catalogID == "s_bahn_br430" }
            if !preferred.isEmpty {
                return preferred
            }
        }
        return activeTrains
    }

    private var previewReward: SpottingService.IdentificationResult? {
        guard let selectedTrain else { return nil }
        return SpottingService.calculateReward(
            for: selectedTrain,
            tzNumber: tzInput,
            excluding: spot.id
        )
    }

    var body: some View {
        NavigationStack {
            Form {
                if let photoData = spot.photoData,
                   let uiImage = ImageCompressor.thumbnail(id: spot.id, data: photoData, maxPixelSize: 1200) ?? UIImage(data: photoData) {
                    Section {
                        Image(uiImage: uiImage)
                            .resizable()
                            .scaledToFill()
                            .frame(maxWidth: .infinity)
                            .frame(height: 220)
                            .clipped()
                            .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
                    }
                    .listRowInsets(EdgeInsets(top: 8, leading: 12, bottom: 8, trailing: 12))
                    .listRowBackground(Color.clear)
                }

                if spot.isLegacyAmbiguousSeries {
                    Section("Schnellauswahl BR 423 / BR 430") {
                        ForEach(candidateTrains) { train in
                            Button {
                                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                selectedTrain = train
                            } label: {
                                HStack(spacing: 12) {
                                    TrainImageView(assetName: train.assetName)
                                        .frame(width: 60, height: 42)
                                        .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))

                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(train.commercialName)
                                            .font(.subheadline.weight(.semibold))
                                            .foregroundStyle(.primary)
                                        Text(train.seriesCode)
                                            .font(AppTheme.Typography.seriesCode)
                                            .foregroundStyle(.secondary)
                                    }

                                    Spacer()

                                    if selectedTrain?.id == train.id {
                                        Image(systemName: "checkmark.circle.fill")
                                            .foregroundStyle(AppTheme.brand)
                                    }
                                }
                            }
                        }
                    }
                }

                Section("Baureihe") {
                    Button {
                        showingPicker = true
                    } label: {
                        HStack(spacing: 12) {
                            if let selected = selectedTrain {
                                TrainImageView(assetName: selected.assetName)
                                    .frame(width: 56, height: 40)
                                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(selected.commercialName)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.primary)
                                    Text(selected.seriesCode)
                                        .font(AppTheme.Typography.seriesCode)
                                        .foregroundStyle(.secondary)
                                }
                            } else {
                                Image(systemName: "magnifyingglass")
                                    .foregroundStyle(AppTheme.brand)
                                Text("Baureihe aus Katalog wählen …")
                                    .foregroundStyle(.primary)
                            }
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.tertiary)
                        }
                    }

                    if let reward = previewReward {
                        HStack {
                            Text(reward.isFirstCatch ? "Erstfund-Bonus inklusive" : "Erwartete XP")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Spacer()
                            XPBadgePill(xp: reward.earnedPoints)
                        }
                    }
                }

                Section("Details (optional)") {
                    TextField("Bahnhof / Ort", text: $stationInput)
                    TextField("Triebzug-Nummer (z. B. 8012)", text: $tzInput)
                        .keyboardType(.numbersAndPunctuation)
                    TextField("Notiz", text: $notesInput, axis: .vertical)
                        .lineLimit(2...4)
                }

                Section {
                    Text("Aufgenommen am \(spot.spottedAt.formatted(date: .abbreviated, time: .shortened))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            .sheet(isPresented: $showingPicker) {
                TrainPickerSheet(
                    trains: activeTrains,
                    selectedTrain: $selectedTrain,
                    title: "Baureihe zuordnen"
                )
            }
            .operationError($formError)
            .navigationTitle(spot.isLegacyAmbiguousSeries ? "BR 423 / 430 klären" : "Sichtung bestimmen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Abbrechen") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Zuordnen") {
                        assignTrain()
                    }
                    .disabled(selectedTrain == nil)
                    .fontWeight(.bold)
                }
            }
        }
    }

    private func assignTrain() {
        guard let target = selectedTrain else { return }
        do {
            let reward = try SpottingService.identify(
                spot: spot,
                as: target,
                tzNumber: tzInput,
                notes: notesInput,
                stationOrLocationName: stationInput,
                context: modelContext
            )
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            onIdentified(target, reward)
            dismiss()
        } catch {
            formError = error.localizedDescription
        }
    }
}

// MARK: - Sheet: Bestehende Sichtung bearbeiten

@MainActor
public struct EditSpottingSheet: View {
    public let spot: SpottedTrain

    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var modelContext
    @Query(sort: \TrainModel.seriesCode) private var allTrains: [TrainModel]

    @State private var selectedTrain: TrainModel?
    @State private var stationInput: String
    @State private var tzInput: String
    @State private var notesInput: String
    @State private var spottedDate: Date
    @State private var photoData: Data?
    @State private var formError: String?
    @State private var selectedPhotoItem: PhotosPickerItem?
    @State private var showingCamera = false
    @State private var showCameraUnavailableAlert = false

    public init(spot: SpottedTrain) {
        self.spot = spot
        self._selectedTrain = State(initialValue: spot.trainModel)
        self._stationInput = State(initialValue: spot.stationOrLocationName ?? "")
        self._tzInput = State(initialValue: spot.tzNumber ?? "")
        self._notesInput = State(initialValue: spot.notes ?? "")
        self._spottedDate = State(initialValue: spot.spottedAt)
        self._photoData = State(initialValue: spot.photoData)
    }

    private var selectableTrains: [TrainModel] {
        allTrains.filter { !$0.isLegacyEntry || $0.id == spot.trainModel?.id }
    }

    public var body: some View {
        NavigationStack {
            Form {
                Section("Zug-Baureihe") {
                    Picker("Baureihe", selection: $selectedTrain) {
                        Text("Noch unbestimmt").tag(Optional<TrainModel>.none)
                        ForEach(selectableTrains) { train in
                            Text("\(train.seriesCode) · \(train.commercialName)")
                                .tag(Optional(train))
                        }
                    }
                }

                Section("Ort & Zeitpunkt") {
                    TextField("Bahnhof / Ort (z. B. Köln Hbf)", text: $stationInput)

                    DatePicker(
                        "Zeitpunkt",
                        selection: $spottedDate,
                        displayedComponents: [.date, .hourAndMinute]
                    )
                }

                Section("Details") {
                    TextField("Triebzug-Nummer (z. B. 8012)", text: $tzInput)
                        .keyboardType(.numbersAndPunctuation)

                    TextField("Notiz (Gleis, Verspätung, Fahrtziel)", text: $notesInput, axis: .vertical)
                        .lineLimit(2...4)
                }

                Section("Beweisfoto") {
                    if let data = photoData,
                       let uiImage = UIImage(data: data) {
                        ZStack(alignment: .topTrailing) {
                            Image(uiImage: uiImage)
                                .resizable()
                                .scaledToFill()
                                .frame(maxWidth: .infinity)
                                .frame(height: 170)
                                .clipped()
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))

                            Button {
                                photoData = nil
                                selectedPhotoItem = nil
                            } label: {
                                Image(systemName: "xmark.circle.fill")
                                    .font(.title2)
                                    .foregroundStyle(.white, .black.opacity(0.6))
                                    .padding(8)
                            }
                        }
                    } else {
                        Button {
                            if CameraPickerView.isCameraAvailable {
                                showingCamera = true
                            } else {
                                showCameraUnavailableAlert = true
                            }
                        } label: {
                            Label("Kamera aufnehmen", systemImage: "camera.fill")
                        }

                        let pickerTitle = selectedPhotoItem == nil ? "Foto aus Mediathek wählen" : "Foto lädt …"
                        PhotosPicker(selection: $selectedPhotoItem, matching: .images) {
                            Label(pickerTitle, systemImage: "photo.on.rectangle")
                        }
                    }
                }
            }
            .loadSpotPhoto(selection: $selectedPhotoItem, data: $photoData, error: $formError)
            .operationError($formError)
            .scrollDismissesKeyboard(.interactively)
            .fullScreenCover(isPresented: $showingCamera) {
                CameraPickerView { compressedData in
                    selectedPhotoItem = nil
                    photoData = compressedData
                }
                .ignoresSafeArea()
            }
            .alert("Kamera nicht verfügbar", isPresented: $showCameraUnavailableAlert) {
                Button("OK", role: .cancel) {}
            } message: {
                Text("Auf diesem Gerät steht aktuell keine Live-Kamera zur Verfügung.")
            }
            .navigationTitle("Sichtung bearbeiten")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Abbrechen") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Speichern") { saveChanges() }
                        .disabled(selectedPhotoItem != nil && photoData == nil)
                        .fontWeight(.semibold)
                }
            }
        }
    }

    private func saveChanges() {
        do {
            try SpottingService.updateSpotting(
                spot,
                trainModel: selectedTrain,
                stationOrLocationName: stationInput,
                tzNumber: tzInput,
                notes: notesInput,
                spottedAt: spottedDate,
                photoData: photoData,
                context: modelContext
            )
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            dismiss()
        } catch {
            formError = error.localizedDescription
        }
    }
}

// MARK: - Sheet: Karten-Pin Detailvorschau

private struct MapSpotDetailSheet: View {
    let spot: SpottedTrain
    let onEdit: () -> Void
    let onIdentify: () -> Void
    let onOpenCatalog: () -> Void
    let onPreviewPhoto: () -> Void

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 14) {
                    if let photoData = spot.photoData,
                       let uiImg = ImageCompressor.thumbnail(id: spot.id, data: photoData, maxPixelSize: 220) {
                        Button(action: onPreviewPhoto) {
                            Image(uiImage: uiImg)
                                .resizable()
                                .scaledToFill()
                                .frame(width: 78, height: 60)
                                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    } else {
                        TrainImageView(assetName: spot.trainModel?.assetName ?? "tram.fill")
                            .frame(width: 78, height: 60)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }

                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Text(spot.isUnidentified ? "Noch zu bestimmen" : (spot.trainModel?.commercialName ?? "Zugsichtung"))
                                .font(.headline.weight(.bold))
                                .lineLimit(1)
                            Spacer()
                            if let rarity = spot.trainModel?.rarity {
                                RarityBadgeView(rarity: rarity, style: .minimal)
                            }
                        }

                        if let train = spot.trainModel {
                            Text(train.seriesCode)
                                .font(AppTheme.Typography.seriesCode)
                                .foregroundStyle(.secondary)
                        }

                        HStack(spacing: 8) {
                            if let tz = SpottedTrain.normalizedTz(spot.tzNumber) {
                                Text("Tz \(tz)")
                                    .font(AppTheme.Typography.technicalCaption)
                                    .foregroundStyle(AppTheme.brand)
                            }
                            if spot.isUnidentified {
                                Text("0 XP")
                                    .font(AppTheme.Typography.technicalCaption.weight(.bold))
                                    .foregroundStyle(AppTheme.warning)
                            } else {
                                XPBadgePill(xp: spot.pointsEarned)
                            }
                        }
                    }
                }

                VStack(alignment: .leading, spacing: 4) {
                    if let location = spot.stationOrLocationName {
                        Label(location, systemImage: "mappin.and.ellipse")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(.secondary)
                    }
                    Label(spot.spottedAt.formatted(date: .abbreviated, time: .shortened), systemImage: "clock")
                        .font(AppTheme.Typography.technicalCaption)
                        .foregroundStyle(.tertiary)
                    if let notes = spot.notes, !notes.isEmpty {
                        Text(notes)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .padding(.top, 2)
                    }
                }

                HStack(spacing: 10) {
                    Button(action: onEdit) {
                        Label("Bearbeiten", systemImage: "pencil")
                            .font(.subheadline.weight(.semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 11)
                            .background(AppTheme.surface, in: RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
                    }
                    .buttonStyle(.plain)

                    if spot.isUnidentified || spot.isLegacyAmbiguousSeries {
                        Button(action: onIdentify) {
                            Label(spot.isUnidentified ? "Bestimmen" : "Zuordnen", systemImage: "sparkle.magnifyingglass")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                                .background(AppTheme.brand, in: RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    } else if spot.trainModel != nil {
                        Button(action: onOpenCatalog) {
                            Label("Im Train-Dex", systemImage: "tram.fill")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.white)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                                .background(AppTheme.brand, in: RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .padding(AppTheme.Spacing.md)
            .background(AppTheme.canvas)
            .navigationTitle("Sichtung auf Karte")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Schließen") { dismiss() }
                }
            }
        }
        .presentationDetents([.height(290), .medium])
    }
}
