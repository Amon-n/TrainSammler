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
    @State private var showOptionalDetails = false
    @State private var tempStationInput = ""
    #if DEBUG
    private let previewSelectedCatalogID: String?
    private let previewPhotoAsset: String?
    #endif

    enum QuickSpotField: Hashable {
        case tz
        case notes
    }
    @FocusState private var focusedField: QuickSpotField?

    public init() {
        #if DEBUG
        self.previewSelectedCatalogID = nil
        self.previewPhotoAsset = nil
        #endif
    }

    #if DEBUG
    public init(previewSelectedCatalogID: String? = nil, previewPhotoAsset: String? = nil, previewStationName: String? = nil, previewTz: String = "", previewExpandDetails: Bool = false) {
        self.previewSelectedCatalogID = previewSelectedCatalogID
        self.previewPhotoAsset = previewPhotoAsset
        let vm = QuickSpotViewModel()
        if let previewStationName { vm.customStationName = previewStationName }
        vm.tzNumber = previewTz
        if let previewPhotoAsset,
           let image = UIImage(named: previewPhotoAsset),
           let data = ImageCompressor.compress(image: image, maxDimension: 1200, quality: 0.85) {
            vm.photoData = data
        }
        _viewModel = State(initialValue: vm)
        _showOptionalDetails = State(initialValue: previewExpandDetails)
    }
    #endif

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

        let defaultIDs = ["ice_4", "ice_3neo", "desiro_hc", "s_bahn_br423", "talent_2", "ice_1"]
        let defaultTrains = defaultIDs.compactMap { id in
            activeTrains.first(where: { $0.resolvedCatalogID == id })
        }

        var result: [TrainModel] = []
        for train in recentSpotted.prefix(3) {
            result.append(train)
        }
        for train in defaultTrains where result.count < 6 {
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

    private var hasOptionalInput: Bool {
        !viewModel.tzNumber.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
        !viewModel.notes.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    private var showStickySubmitBar: Bool {
        viewModel.selectedTrainModel != nil || canSaveUnidentified
    }

    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: AppTheme.Spacing.md) {
                    // 1. Kompakte Standort-Zeile
                    locationCard

                    // 2. Primäre Kamera-Aktionsfläche + sekundäre Mediathek
                    photoCaptureSection

                    // 3. Visuelle Schnellauswahl (kompakte Sammelkarten) + Katalogsuche
                    trainSelectionSection

                    // 4. Optionale Details (aufklappbar, verlustfrei)
                    detailsSection
                }
                .padding(.horizontal, AppTheme.Spacing.md)
                .padding(.top, AppTheme.Spacing.xs)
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
                if showStickySubmitBar {
                    stickySubmitBar
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                }
            }
            .animation(reduceMotion ? nil : AppTheme.Motion.snappy, value: showStickySubmitBar)
            .toolbar {
                ToolbarItemGroup(placement: .keyboard) {
                    Spacer()
                    Button("Fertig") { focusedField = nil }
                        .fontWeight(.semibold)
                }
            }
            .onAppear {
                viewModel.onAppear()
                #if DEBUG
                if let cid = previewSelectedCatalogID, viewModel.selectedTrainModel == nil {
                    viewModel.selectedTrainModel = activeTrains.first(where: { $0.resolvedCatalogID == cid })
                }
                if let asset = previewPhotoAsset, viewModel.photoData == nil,
                   let img = UIImage(named: asset),
                   let data = ImageCompressor.compress(image: img, maxDimension: 1200, quality: 0.85) {
                    viewModel.photoData = data
                }
                #endif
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
        return HStack(spacing: 10) {
            ZStack {
                Circle()
                    .fill(AppTheme.brandText.opacity(0.12))
                    .frame(width: 30, height: 30)

                if viewModel.locationManager.isLocating && !isManual {
                    ProgressView()
                        .controlSize(.mini)
                        .tint(AppTheme.brandText)
                } else {
                    Image(systemName: "location.fill")
                        .foregroundStyle(AppTheme.brandText)
                        .font(.caption.weight(.bold))
                }
            }

            Button {
                tempStationInput = viewModel.customStationName.isEmpty
                    ? (viewModel.locationManager.currentPlaceName.contains("wird ermittelt") ? "" : viewModel.locationManager.currentPlaceName)
                    : viewModel.customStationName
                showingStationAlert = true
            } label: {
                HStack(spacing: 6) {
                    Text(viewModel.effectiveStationName)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)

                    if isManual {
                        Text("Manuell")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(AppTheme.brandText)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 1.5)
                            .background(AppTheme.brandText.opacity(0.12), in: Capsule())
                    }

                    Image(systemName: "pencil")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Standort anpassen: \(viewModel.effectiveStationName)")

            Spacer(minLength: 4)

            if isManual {
                Button {
                    viewModel.customStationName = ""
                    viewModel.locationManager.requestLocation()
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.body)
                        .foregroundStyle(.secondary)
                        .frame(width: 30, height: 30)
                }
                .accessibilityLabel("Manuellen Standort zurücksetzen")
            } else {
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    viewModel.locationManager.requestLocation()
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.primary.opacity(0.75))
                        .frame(width: 30, height: 30)
                        .background(AppTheme.surfaceElevated, in: Circle())
                }
                .accessibilityLabel("GPS-Standort aktualisieren")
            }
        }
        .padding(.horizontal, AppTheme.Spacing.sm)
        .padding(.vertical, 9)
        .background(AppTheme.surface, in: Capsule())
        .overlay(
            Capsule()
                .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
        )
    }

    private var photoCaptureSection: some View {
        let pickerTitle = viewModel.selectedPhotoItem == nil ? "Aus Mediathek wählen" : "Foto wird geladen …"

        return VStack(spacing: AppTheme.Spacing.xs) {
            if let data = viewModel.photoData, let uiImage = UIImage(data: data) {
                ZStack(alignment: .topTrailing) {
                    Image(uiImage: uiImage)
                        .resizable()
                        .scaledToFill()
                        .frame(maxWidth: .infinity)
                        .frame(height: 204)
                        .clipped()
                        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous)
                                .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
                        )

                    Button {
                        withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                            viewModel.photoData = nil
                            viewModel.selectedPhotoItem = nil
                        }
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.title2)
                            .foregroundStyle(.white, .black.opacity(0.72))
                            .padding(12)
                    }
                    .accessibilityLabel("Ausgewähltes Foto entfernen")
                }

                if viewModel.selectedTrainModel == nil {
                    HStack(spacing: 8) {
                        Image(systemName: "clock.badge.questionmark")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(AppTheme.warning)
                        Text("Foto bereit – du kannst es sofort sichern und die Baureihe später im Logbuch bestimmen.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(AppTheme.warning.opacity(0.10), in: RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
                }
            } else {
                Button {
                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                    if CameraPickerView.isCameraAvailable {
                        showingCamera = true
                    } else {
                        showCameraUnavailableAlert = true
                    }
                } label: {
                    VStack(spacing: 10) {
                        Image(systemName: "camera.fill")
                            .font(.title2.weight(.semibold))
                            .foregroundStyle(.white)
                            .frame(width: 58, height: 58)
                            .background(AppTheme.brandHeroGradient, in: Circle())
                            .shadow(color: AppTheme.signalRed.opacity(0.28), radius: 10, y: 4)

                        VStack(spacing: 3) {
                            Text("Zug fotografieren")
                                .font(.title3.weight(.bold))
                                .foregroundStyle(.primary)

                            Text("Sofort erfassen – auch ohne Baureihe")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 24)
                    .padding(.horizontal, AppTheme.Spacing.md)
                    .background(AppTheme.surface)
                    .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous))
                    .overlay(
                        RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous)
                            .strokeBorder(AppTheme.brandText.opacity(0.22), lineWidth: 1.2)
                    )
                }
                .buttonStyle(ScalePressButtonStyle())
                .accessibilityLabel("Zug fotografieren")
                .accessibilityHint("Öffnet die Kamera. Eine Baureihe kann auch später zugeordnet werden.")

                PhotosPicker(selection: $viewModel.selectedPhotoItem, matching: .images) {
                    HStack(spacing: 8) {
                        Image(systemName: "photo.on.rectangle")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(AppTheme.brandText)
                        Text(pickerTitle)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.primary)
                        Spacer()
                        Image(systemName: "chevron.right")
                            .font(.caption.weight(.semibold))
                            .foregroundStyle(.tertiary)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 11)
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

    private var trainSelectionSection: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
            SectionHeaderView(
                title: viewModel.selectedTrainModel == nil ? "Schnellauswahl" : "Ausgewählter Zug",
                trailing: viewModel.photoData != nil && viewModel.selectedTrainModel == nil ? "Optional" : nil
            )
            .padding(.horizontal, 2)

            if let selected = viewModel.selectedTrainModel {
                HStack(spacing: 12) {
                    Button {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        showingTrainPicker = true
                    } label: {
                        HStack(spacing: 12) {
                            TrainImageView(
                                assetName: selected.assetName,
                                customPhotoID: selected.customCoverSpotting?.id,
                                customPhotoData: selected.customCoverSpotting?.photoData,
                                maxPixelSize: 320
                            )
                            .frame(width: 100, height: 72)
                            .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))

                            VStack(alignment: .leading, spacing: 3) {
                                Text(selected.displayTitle)
                                    .font(.headline.weight(.bold))
                                    .foregroundStyle(.primary)
                                    .lineLimit(2)
                                    .minimumScaleFactor(0.88)

                                HStack(spacing: 6) {
                                    Text(selected.seriesCode)
                                        .font(AppTheme.Typography.seriesCode)
                                        .foregroundStyle(.secondary)
                                        .lineLimit(1)

                                    RarityBadgeView(rarity: selected.rarity, style: selected.rarity == .legendary ? .glowing : .minimal)
                                }

                                HStack(spacing: 8) {
                                    Text("Ändern")
                                        .font(.caption2.weight(.semibold))
                                        .foregroundStyle(AppTheme.brandText)

                                    if !selected.isSpotted {
                                        Text("Erstfund · 2× XP")
                                            .font(.caption2.weight(.bold))
                                            .foregroundStyle(AppTheme.gold)
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 1.5)
                                            .background(AppTheme.gold.opacity(0.14), in: Capsule())
                                    }
                                }
                                .padding(.top, 1)
                            }
                            Spacer(minLength: 0)
                        }
                    }
                    .buttonStyle(ScalePressButtonStyle())

                    Button {
                        withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                            viewModel.selectedTrainModel = nil
                        }
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.title3)
                            .foregroundStyle(.secondary)
                            .frame(width: 32, height: 32)
                    }
                    .accessibilityLabel("Auswahl aufheben")
                }
                .appCard(
                    radius: AppTheme.Radius.card,
                    padding: 10,
                    borderColor: selected.rarity == .legendary ? AppTheme.gold.opacity(0.60) : AppTheme.brandText.opacity(0.45),
                    lineWidth: 1.4
                )
            } else {
                VStack(spacing: AppTheme.Spacing.xs) {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 10) {
                            ForEach(quickSelectTrains) { train in
                                Button {
                                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                                    withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                                        viewModel.selectedTrainModel = train
                                    }
                                } label: {
                                    QuickSelectCollectorCard(train: train)
                                }
                                .buttonStyle(ScalePressButtonStyle())
                            }
                        }
                    }

                    Button {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        showingTrainPicker = true
                    } label: {
                        HStack(spacing: AppTheme.Spacing.sm) {
                            Image(systemName: "magnifyingglass")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(AppTheme.brandText)
                                .frame(width: 28, height: 28)
                                .background(AppTheme.brandText.opacity(0.12), in: Circle())
                            Text("Alle \(activeTrains.count) Baureihen durchsuchen")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(.primary)
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.tertiary)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 11)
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
    }

    private var detailsSection: some View {
        VStack(spacing: 0) {
            Button {
                withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                    showOptionalDetails.toggle()
                }
            } label: {
                HStack(spacing: 10) {
                    Image(systemName: "slider.horizontal.3")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(hasOptionalInput ? AppTheme.brandText : .secondary)

                    Text("Triebzugnummer & Notiz")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.primary)

                    if hasOptionalInput && !showOptionalDetails {
                        Text(viewModel.tzNumber.isEmpty ? "Notiz" : "Tz \(SpottedTrain.normalizedTz(viewModel.tzNumber) ?? viewModel.tzNumber)")
                            .font(AppTheme.Typography.technicalCaption.weight(.semibold))
                            .foregroundStyle(AppTheme.brandText)
                            .padding(.horizontal, 7)
                            .padding(.vertical, 2)
                            .background(AppTheme.brandText.opacity(0.12), in: Capsule())
                            .lineLimit(1)
                    } else {
                        Text("Optional")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }

                    Spacer()

                    Image(systemName: showOptionalDetails ? "chevron.up" : "chevron.down")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.tertiary)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 13)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Optionale Angaben: Triebzugnummer und Notiz")
            .accessibilityValue(showOptionalDetails ? "Ausgeklappt" : "Eingeklappt")

            if showOptionalDetails {
                Divider().padding(.leading, 14)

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
        }
        .appCard(radius: AppTheme.Radius.card, padding: 0)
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
                .buttonStyle(PrimaryActionButtonStyle(tint: AppTheme.brandFill))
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
                            Text("Zur späteren Bestimmung speichern")
                                .lineLimit(1)
                                .minimumScaleFactor(0.88)
                        }
                    }
                    .buttonStyle(PrimaryActionButtonStyle(tint: AppTheme.warningFill))
                    .disabled(viewModel.isSaving || isLoadingPhoto)

                    Text("Noch 0 XP · Baureihe später im Logbuch bestimmen")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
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

// MARK: - Kompakte Schnellauswahl-Sammelkarte (Train-Dex-Stil)

private struct QuickSelectCollectorCard: View {
    let train: TrainModel

    private var isLegendary: Bool {
        train.rarity == .legendary
    }

    var body: some View {
        ZStack(alignment: .bottomLeading) {
            TrainImageView(
                assetName: train.assetName,
                customPhotoID: train.customCoverSpotting?.id,
                customPhotoData: train.customCoverSpotting?.photoData,
                maxPixelSize: 320
            )
            .frame(width: 142, height: 112)

            AppTheme.cardPhotoScrim

            VStack(alignment: .leading, spacing: 1) {
                Text(train.displayTitle)
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(.white)
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)

                Text(train.seriesCode)
                    .font(AppTheme.Typography.technicalCaption.weight(.semibold))
                    .foregroundStyle(.white.opacity(0.88))
                    .lineLimit(1)
            }
            .padding(.horizontal, 10)
            .padding(.bottom, 9)
            .shadow(color: .black.opacity(0.35), radius: 2, y: 1)

            if train.isSpotted {
                VStack {
                    HStack {
                        Spacer()
                        Image(systemName: "checkmark")
                            .font(.system(size: 10, weight: .bold))
                            .foregroundStyle(.white)
                            .frame(width: 20, height: 20)
                            .background(Color.black.opacity(0.55), in: Circle())
                            .padding(7)
                    }
                    Spacer()
                }
            }
        }
        .frame(width: 142, height: 112)
        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous))
        .overlay {
            if isLegendary {
                RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous)
                    .strokeBorder(AppTheme.legendaryBorderGradient, lineWidth: 1.8)
            } else {
                RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous)
                    .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(train.displayTitle), \(train.seriesCode)")
        .accessibilityHint("Wählt diese Baureihe zur Erfassung aus")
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
                                    Text(train.displayTitle)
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
            .searchable(text: $searchText, prompt: "Züge suchen")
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
