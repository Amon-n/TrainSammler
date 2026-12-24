import SwiftUI
import SwiftData
import PhotosUI

@MainActor
public struct QuickSpotView: View {
    @Environment(\.modelContext) private var modelContext
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Query(sort: \TrainModel.seriesCode) private var allTrains: [TrainModel]

    @State private var viewModel = QuickSpotViewModel()
    @State private var showingTrainPicker = false
    @State private var showingStationAlert = false
    @State private var showingCamera = false
    @State private var showCameraUnavailableAlert = false
    @State private var tempStationInput = ""

    enum QuickSpotField: Hashable {
        case tz
        case notes
    }
    @FocusState private var focusedField: QuickSpotField?

    public init() {}

    private var activeTrains: [TrainModel] {
        SpottingService.activeCatalogTrains(from: allTrains)
    }

    var quickSelectTrains: [TrainModel] {
        let recentSpotted = activeTrains
            .filter(\.isSpotted)
            .sorted { lhs, rhs in
                let lhsDate = lhs.spottings.map(\.spottedAt).max() ?? .distantPast
                let rhsDate = rhs.spottings.map(\.spottedAt).max() ?? .distantPast
                return lhsDate > rhsDate
            }

        let defaultCodes = ["BR 412", "BR 408", "BR 401", "BR 445 / 446", "BR 462"]
        let defaultTrains = defaultCodes.compactMap { code in
            activeTrains.first(where: { $0.seriesCode == code })
        }

        var result: [TrainModel] = []
        for train in recentSpotted.prefix(3) {
            result.append(train)
        }
        for train in defaultTrains where result.count < 5 {
            if !result.contains(where: { $0.id == train.id }) {
                result.append(train)
            }
        }
        return result
    }

    private var previewExpectedXP: Int? {
        guard let train = viewModel.selectedTrainModel else { return nil }
        return SpottingService.calculateReward(for: train, tzNumber: viewModel.tzNumber).earnedPoints
    }

    private var isLoadingPhoto: Bool {
        viewModel.selectedPhotoItem != nil && viewModel.photoData == nil
    }

    private var canSaveUnidentified: Bool {
        viewModel.selectedTrainModel == nil &&
        !isLoadingPhoto &&
        (viewModel.photoData != nil || !viewModel.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
    }

    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: AppTheme.Spacing.lg) {
                    // 1. Live GPS Standort-Stamp
                    locationCard

                    // 2. Foto zuerst — „Erst fotografieren, später bestimmen“
                    photoCaptureSection

                    // 3. Baureihen-Auswahl mit Schnellauswahl (optional bei Foto)
                    trainSelectionSection

                    // 4. Triebzugnummer & Notiz
                    detailsSection
                }
                .padding(.horizontal, AppTheme.Spacing.md)
                .padding(.top, AppTheme.Spacing.sm)
                .padding(.bottom, AppTheme.Spacing.lg)
            }
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle("Spotten")
            .navigationBarTitleDisplayMode(.inline)
            .background(
                AppTheme.canvas
                    .contentShape(Rectangle())
                    .onTapGesture {
                        focusedField = nil
                    }
            )
            .safeAreaInset(edge: .bottom) {
                stickySubmitBar
            }
            .toolbar {
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button("Fertig") { focusedField = nil }
                        .fontWeight(.semibold)
                }
            }
            .onAppear {
                viewModel.onAppear()
            }
            .sheet(isPresented: $showingTrainPicker) {
                TrainPickerSheet(trains: activeTrains, selectedTrain: $viewModel.selectedTrainModel)
            }
            .fullScreenCover(isPresented: $showingCamera) {
                CameraPickerView { compressedData in
                    viewModel.selectedPhotoItem = nil
                    viewModel.photoData = compressedData
                }
                .ignoresSafeArea()
            }
            .alert("Kamera nicht verfügbar", isPresented: $showCameraUnavailableAlert) {
                Button("OK", role: .cancel) {}
            } message: {
                Text("Auf diesem Gerät steht aktuell keine Live-Kamera zur Verfügung. Nutze stattdessen „Mediathek“.")
            }
            .loadSpotPhoto(selection: $viewModel.selectedPhotoItem, data: $viewModel.photoData, error: $viewModel.errorMessage)
            .alert("Hinweis", isPresented: Binding<Bool>(
                get: { viewModel.errorMessage != nil },
                set: { if !$0 { viewModel.errorMessage = nil } }
            )) {
                Button("OK") { viewModel.errorMessage = nil }
            } message: {
                Text(viewModel.errorMessage ?? "")
            }
            .alert("Bahnhof anpassen", isPresented: $showingStationAlert) {
                TextField("z. B. Berlin Hbf (tief) oder Gleis 4", text: $tempStationInput)
                Button("Übernehmen") {
                    viewModel.customStationName = tempStationInput.trimmingCharacters(in: .whitespacesAndNewlines)
                }
                if !viewModel.customStationName.isEmpty {
                    Button("GPS wiederherstellen", role: .destructive) {
                        viewModel.customStationName = ""
                        viewModel.locationManager.requestLocation()
                    }
                }
                Button("Abbrechen", role: .cancel) {}
            } message: {
                Text("Trage den Bahnhof oder Bahnsteig manuell ein, falls GPS im Tiefbahnhof oder Tunnel ungenau ist.")
            }
            .overlay(alignment: .top) {
                if viewModel.showSuccessToast {
                    successToast
                        .transition(.move(edge: .top).combined(with: .opacity))
                }
            }
            .animation(reduceMotion ? nil : AppTheme.Motion.snappy, value: viewModel.showSuccessToast)
            .task(id: viewModel.showSuccessToast) {
                guard viewModel.showSuccessToast else { return }
                let duration: Double = (viewModel.isFirstCatch || viewModel.isUnidentifiedSuccess) ? 4.2 : 3.0
                try? await Task.sleep(for: .seconds(duration))
                guard !Task.isCancelled else { return }
                withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                    viewModel.showSuccessToast = false
                }
            }
        }
    }

    // MARK: - Subviews

    private var locationCard: some View {
        let isManual = !viewModel.customStationName.isEmpty
        return HStack(spacing: AppTheme.Spacing.sm) {
            ZStack {
                Circle()
                    .fill(AppTheme.brand.opacity(0.12))
                    .frame(width: 36, height: 36)

                if viewModel.locationManager.isLocating && !isManual {
                    ProgressView()
                        .controlSize(.small)
                        .tint(AppTheme.brand)
                } else {
                    Image(systemName: "location.fill")
                        .foregroundStyle(AppTheme.brand)
                        .font(.subheadline)
                }
            }

            Button {
                tempStationInput = viewModel.customStationName.isEmpty
                    ? (viewModel.locationManager.currentPlaceName.contains("wird ermittelt") ? "" : viewModel.locationManager.currentPlaceName)
                    : viewModel.customStationName
                showingStationAlert = true
            } label: {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 6) {
                        Text(viewModel.locationManager.isLocating && !isManual ? "GPS WIRD ERMITTELT" : "STANDORT")
                            .font(AppTheme.Typography.technicalCaption)
                            .foregroundStyle(.secondary)

                        if isManual {
                            Text("MANUELL")
                                .font(AppTheme.Typography.technicalCaption.weight(.bold))
                                .foregroundStyle(AppTheme.brand)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 1)
                                .background(AppTheme.brand.opacity(0.14), in: Capsule())
                        }
                    }

                    HStack(spacing: 6) {
                        Text(viewModel.effectiveStationName)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)

                        Image(systemName: "pencil")
                            .font(.caption2)
                            .foregroundStyle(.tertiary)
                    }
                }
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Standort anpassen: \(viewModel.effectiveStationName)")

            Spacer()

            if isManual {
                Button {
                    viewModel.customStationName = ""
                    viewModel.locationManager.requestLocation()
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.body)
                        .foregroundStyle(.secondary)
                        .frame(width: 32, height: 32)
                }
                .accessibilityLabel("Manuellen Standort zurücksetzen")
            } else {
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    viewModel.locationManager.requestLocation()
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.caption.weight(.bold))
                        .foregroundStyle(.secondary)
                        .frame(width: 32, height: 32)
                        .background(AppTheme.surfaceElevated, in: Circle())
                }
                .accessibilityLabel("GPS-Standort aktualisieren")
            }
        }
        .appCard(padding: AppTheme.Spacing.sm)
    }

    private var photoCaptureSection: some View {
        let pickerTitle = viewModel.selectedPhotoItem == nil ? "Mediathek" : "Lädt …"

        return VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
            SectionHeaderView(
                title: "Foto aufnehmen",
                trailing: viewModel.selectedTrainModel == nil ? "Auch ohne Baureihe" : "Optional"
            )

            if let data = viewModel.photoData, let uiImage = UIImage(data: data) {
                ZStack(alignment: .topTrailing) {
                    Image(uiImage: uiImage)
                        .resizable()
                        .scaledToFill()
                        .frame(maxWidth: .infinity)
                        .frame(height: 185)
                        .clipped()
                        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous)
                                .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
                        )

                    Button {
                        viewModel.photoData = nil
                        viewModel.selectedPhotoItem = nil
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.title2)
                            .foregroundStyle(.white, .black.opacity(0.68))
                            .padding(10)
                    }
                    .accessibilityLabel("Ausgewähltes Foto entfernen")
                }

                if viewModel.selectedTrainModel == nil {
                    HStack(spacing: 6) {
                        Image(systemName: "clock.badge.questionmark")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(AppTheme.warning)
                        Text("Bereit: Du kannst das Foto jetzt sichern und die Baureihe später im Logbuch bestimmen.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    .padding(.top, 2)
                }
            } else {
                HStack(spacing: AppTheme.Spacing.sm) {
                    Button {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        if CameraPickerView.isCameraAvailable {
                            showingCamera = true
                        } else {
                            showCameraUnavailableAlert = true
                        }
                    } label: {
                        VStack(spacing: 6) {
                            Image(systemName: "camera.fill")
                                .font(.title3.weight(.semibold))
                                .foregroundStyle(.white)
                                .frame(width: 40, height: 40)
                                .background(AppTheme.brand, in: Circle())
                            Text("Kamera")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                        }
                        .frame(maxWidth: .infinity)
                        .appCard(padding: 14)
                    }
                    .buttonStyle(ScalePressButtonStyle())

                    PhotosPicker(selection: $viewModel.selectedPhotoItem, matching: .images) {
                        VStack(spacing: 6) {
                            Image(systemName: "photo.on.rectangle")
                                .font(.title3.weight(.semibold))
                                .foregroundStyle(AppTheme.brand)
                                .frame(width: 40, height: 40)
                                .background(AppTheme.brand.opacity(0.12), in: Circle())
                            Text(pickerTitle)
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                        }
                        .frame(maxWidth: .infinity)
                        .appCard(padding: 14)
                    }
                    .buttonStyle(ScalePressButtonStyle())
                }
            }
        }
    }

    private var trainSelectionSection: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
            SectionHeaderView(
                title: "Baureihe",
                trailing: viewModel.photoData != nil && viewModel.selectedTrainModel == nil ? "Optional" : "Schnellauswahl"
            )

            if let selected = viewModel.selectedTrainModel {
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    showingTrainPicker = true
                } label: {
                    HStack(spacing: 14) {
                        TrainImageView(
                            assetName: selected.assetName,
                            customPhotoID: selected.customCoverSpotting?.id,
                            customPhotoData: selected.customCoverSpotting?.photoData,
                            maxPixelSize: 300
                        )
                        .frame(width: 96, height: 68)
                        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))

                        VStack(alignment: .leading, spacing: 4) {
                            HStack(spacing: 6) {
                                Text(selected.commercialName)
                                    .font(.headline.weight(.bold))
                                    .foregroundStyle(.primary)
                                    .lineLimit(1)
                                Spacer()
                                RarityBadgeView(rarity: selected.rarity, style: selected.rarity == .legendary ? .glowing : .minimal)
                            }

                            Text(selected.seriesCode)
                                .font(AppTheme.Typography.seriesCode)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)

                            HStack(spacing: 8) {
                                Text("Tippen zum Ändern")
                                    .font(.caption2.weight(.semibold))
                                    .foregroundStyle(AppTheme.brand)

                                if !selected.isSpotted {
                                    Text("Erstfund · 2× XP")
                                        .font(.caption2.weight(.bold))
                                        .foregroundStyle(AppTheme.gold)
                                        .padding(.horizontal, 6)
                                        .padding(.vertical, 2)
                                        .background(AppTheme.gold.opacity(0.14), in: Capsule())
                                }
                            }
                            .padding(.top, 2)
                        }
                    }
                    .appCard(
                        radius: AppTheme.Radius.card,
                        padding: AppTheme.Spacing.sm,
                        borderColor: selected.rarity == .legendary ? AppTheme.gold.opacity(0.55) : AppTheme.borderStrong,
                        lineWidth: 1.2
                    )
                }
                .buttonStyle(ScalePressButtonStyle())
            } else {
                VStack(spacing: 10) {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: AppTheme.Spacing.xs) {
                            ForEach(quickSelectTrains) { train in
                                Button {
                                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                                    viewModel.selectedTrainModel = train
                                } label: {
                                    HStack(spacing: AppTheme.Spacing.xs) {
                                        TrainImageView(
                                            assetName: train.assetName,
                                            customPhotoID: train.customCoverSpotting?.id,
                                            customPhotoData: train.customCoverSpotting?.photoData,
                                            maxPixelSize: 160
                                        )
                                        .frame(width: 42, height: 30)
                                        .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))

                                        VStack(alignment: .leading, spacing: 1) {
                                            Text(train.commercialName)
                                                .font(.caption.weight(.semibold))
                                                .foregroundStyle(.primary)
                                                .lineLimit(1)
                                            Text(train.seriesCode)
                                                .font(AppTheme.Typography.technicalCaption)
                                                .foregroundStyle(.secondary)
                                                .lineLimit(1)
                                        }
                                    }
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 8)
                                    .background(AppTheme.surface)
                                    .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous)
                                            .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
                                    )
                                }
                                .buttonStyle(ScalePressButtonStyle())
                            }
                        }
                    }

                    Button {
                        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                        showingTrainPicker = true
                    } label: {
                        HStack(spacing: AppTheme.Spacing.sm) {
                            Image(systemName: "magnifyingglass")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(AppTheme.brand)
                                .frame(width: 28, height: 28)
                                .background(AppTheme.brand.opacity(0.12), in: Circle())
                            Text("Alle \(activeTrains.count) Baureihen durchsuchen …")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.footnote.weight(.semibold))
                                .foregroundStyle(.tertiary)
                        }
                        .appCard(padding: 14)
                    }
                    .buttonStyle(ScalePressButtonStyle())
                }
            }
        }
    }

    private var detailsSection: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
            SectionHeaderView(title: "Details", trailing: "Optional")

            VStack(spacing: 0) {
                HStack(spacing: AppTheme.Spacing.sm) {
                    Text("Tz-Nr.")
                        .font(AppTheme.Typography.technicalCaption.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .frame(width: 52, alignment: .leading)

                    TextField("z. B. 304 oder 8012", text: $viewModel.tzNumber)
                        .font(.body)
                        .keyboardType(.numbersAndPunctuation)
                        .focused($focusedField, equals: .tz)
                        .submitLabel(.next)
                        .onSubmit { focusedField = .notes }

                    if !viewModel.tzNumber.isEmpty {
                        Button {
                            viewModel.tzNumber = ""
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundStyle(.secondary)
                        }
                        .accessibilityLabel("Triebzugnummer löschen")
                    }
                }
                .padding(14)

                Divider().padding(.leading, 14)

                HStack(spacing: AppTheme.Spacing.sm) {
                    Image(systemName: "text.bubble")
                        .foregroundStyle(.secondary)
                        .frame(width: 24)

                    TextField("Notiz (Gleis, Fahrtziel, Besonderheit)", text: $viewModel.notes)
                        .font(.body)
                        .focused($focusedField, equals: .notes)
                        .submitLabel(.done)
                        .onSubmit { focusedField = nil }

                    if !viewModel.notes.isEmpty {
                        Button {
                            viewModel.notes = ""
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .foregroundStyle(.secondary)
                        }
                        .accessibilityLabel("Notiz löschen")
                    }
                }
                .padding(14)
            }
            .appCard(padding: 0)
        }
    }

    private var stickySubmitBar: some View {
        VStack(spacing: 0) {
            Divider()
            if viewModel.selectedTrainModel != nil {
                Button {
                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                    focusedField = nil
                    _ = viewModel.saveSpotting(context: modelContext)
                } label: {
                    HStack(spacing: AppTheme.Spacing.xs) {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.title3.weight(.semibold))
                        Text("Sichtung erfassen")

                        if let xp = previewExpectedXP {
                            Spacer()
                            Text("+\(xp) XP")
                                .font(AppTheme.Typography.technicalCaption.weight(.bold))
                                .monospacedDigit()
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(.white.opacity(0.22), in: Capsule())
                        }
                    }
                }
                .buttonStyle(PrimaryActionButtonStyle())
                .disabled(viewModel.isSaving || isLoadingPhoto)
                .padding(.horizontal, AppTheme.Spacing.md)
                .padding(.vertical, AppTheme.Spacing.sm)
            } else if canSaveUnidentified {
                VStack(spacing: 6) {
                    Button {
                        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                        focusedField = nil
                        _ = viewModel.saveUnidentifiedSpotting(context: modelContext)
                    } label: {
                        HStack(spacing: AppTheme.Spacing.xs) {
                            Image(systemName: "clock.badge.questionmark")
                                .font(.title3.weight(.semibold))
                            Text("Für später speichern")
                        }
                    }
                    .buttonStyle(PrimaryActionButtonStyle(tint: Color(red: 0.68, green: 0.36, blue: 0.02)))

                    Text("Noch 0 XP · Baureihe später im Logbuch bestimmen")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                .padding(.horizontal, AppTheme.Spacing.md)
                .padding(.vertical, AppTheme.Spacing.sm)
            } else {
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    showingTrainPicker = true
                } label: {
                    HStack(spacing: AppTheme.Spacing.xs) {
                        Image(systemName: "tram.fill")
                        Text("Baureihe wählen oder Foto aufnehmen")
                    }
                }
                .buttonStyle(PrimaryActionButtonStyle())
                .disabled(isLoadingPhoto)
                .padding(.horizontal, AppTheme.Spacing.md)
                .padding(.vertical, AppTheme.Spacing.sm)
            }
        }
        .background(.ultraThinMaterial)
    }

    private var successToast: some View {
        Group {
            if viewModel.isUnidentifiedSuccess {
                AppToastBanner(
                    icon: "clock.badge.questionmark",
                    tint: AppTheme.warning,
                    title: "Für später gespeichert",
                    subtitle: "Bestimme die Baureihe jederzeit im Logbuch (noch 0 XP).",
                    badge: "OFFEN"
                )
            } else if viewModel.isFirstCatch {
                AppToastBanner(
                    icon: "trophy.fill",
                    tint: AppTheme.gold,
                    title: "Erstfund im Train-Dex!",
                    subtitle: "+\(viewModel.earnedPoints) XP (inkl. 2× Erstfund-Bonus)",
                    badge: "ERSTFUND"
                )
            } else if viewModel.isNewTzUnit {
                AppToastBanner(
                    icon: "checkmark.circle.fill",
                    tint: AppTheme.success,
                    title: "Neuer Triebzug erfasst",
                    subtitle: "+\(viewModel.earnedPoints) XP deinem Bahn-Score gutgeschrieben.",
                    badge: "+TZ-BONUS"
                )
            } else {
                AppToastBanner(
                    icon: "checkmark.circle.fill",
                    tint: AppTheme.success,
                    title: "Sichtung erfasst",
                    subtitle: "+\(viewModel.earnedPoints) XP deinem Bahn-Score gutgeschrieben."
                )
            }
        }
    }
}

// MARK: - Durchsuchbarer Baureihen-Picker (mit Kategorie-Chips & semantischer Suche)

@MainActor
struct TrainPickerSheet: View {
    let trains: [TrainModel]
    @Binding var selectedTrain: TrainModel?
    var title: String = "Baureihe wählen"
    var onSelect: ((TrainModel) -> Void)? = nil

    @Environment(\.dismiss) private var dismiss
    @State private var searchText = ""
    @State private var selectedCategory: TrainCategory? = nil

    private var filteredTrains: [TrainModel] {
        SpottingService.filteredTrains(
            activeTrains: trains,
            category: selectedCategory,
            onlyUnspotted: false,
            searchText: searchText
        )
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: AppTheme.Spacing.xs) {
                        FilterChip(title: "Alle", isSelected: selectedCategory == nil) {
                            selectedCategory = nil
                        }
                        ForEach(TrainCategory.allCases, id: \.self) { cat in
                            FilterChip(title: cat.shortLabel, isSelected: selectedCategory == cat) {
                                selectedCategory = (selectedCategory == cat) ? nil : cat
                            }
                        }
                    }
                    .padding(.horizontal, AppTheme.Spacing.md)
                    .padding(.vertical, AppTheme.Spacing.xs)
                }
                .background(AppTheme.canvas)

                List(filteredTrains) { train in
                    Button {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        selectedTrain = train
                        onSelect?(train)
                        dismiss()
                    } label: {
                        HStack(spacing: 12) {
                            TrainImageView(
                                assetName: train.assetName,
                                customPhotoID: train.customCoverSpotting?.id,
                                customPhotoData: train.customCoverSpotting?.photoData,
                                maxPixelSize: 200
                            )
                            .frame(width: 60, height: 44)
                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))

                            VStack(alignment: .leading, spacing: 2) {
                                HStack(spacing: 6) {
                                    Text(train.commercialName)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.primary)
                                        .lineLimit(1)

                                    if train.isSpotted {
                                        Image(systemName: "checkmark.circle.fill")
                                            .font(.caption)
                                            .foregroundStyle(AppTheme.success)
                                            .accessibilityLabel("Bereits entdeckt")
                                    }

                                    Spacer()
                                    RarityBadgeView(rarity: train.rarity, style: .minimal)
                                }

                                HStack(spacing: 6) {
                                    Text(train.seriesCode)
                                        .font(AppTheme.Typography.technicalCaption)
                                        .foregroundStyle(.secondary)
                                    Text("· \(train.category.shortLabel)")
                                        .font(.caption2)
                                        .foregroundStyle(.tertiary)
                                    if let propulsion = train.propulsion {
                                        Text("· \(propulsion.shortLabel)")
                                            .font(.caption2)
                                            .foregroundStyle(.tertiary)
                                            .lineLimit(1)
                                    }
                                }
                            }
                        }
                        .padding(.vertical, 3)
                    }
                }
                .listStyle(.plain)
            }
            .scrollDismissesKeyboard(.interactively)
            .searchable(text: $searchText, prompt: "Baureihe, Name, Region, Akku, Wasserstoff …")
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Schließen") { dismiss() }
                }
            }
        }
    }
}
