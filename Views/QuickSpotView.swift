import SwiftUI
import SwiftData
import PhotosUI

@MainActor
public struct QuickSpotView: View {
    @Environment(\.modelContext) private var modelContext
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Query(sort: \TrainModel.seriesCode) private var catalogTrains: [TrainModel]
    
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
    
    var quickSelectTrains: [TrainModel] {
        // Bis zu 3 persönlich zuletzt gespottete Baureihen, aufgefüllt mit den häufigsten Klassikern
        let recentSpotted = catalogTrains
            .filter(\.isSpotted)
            .sorted { lhs, rhs in
                let lhsDate = lhs.spottings.map(\.spottedAt).max() ?? .distantPast
                let rhsDate = rhs.spottings.map(\.spottedAt).max() ?? .distantPast
                return lhsDate > rhsDate
            }

        let defaultCodes = ["BR 412", "BR 408", "BR 401", "BR 445 / 446", "BR 462"]
        let defaultTrains = defaultCodes.compactMap { code in
            catalogTrains.first(where: { $0.seriesCode == code })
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
        let base = train.isSpotted ? train.rarity.points : (train.rarity.points * 2)
        let normalizedTz = SpottedTrain.normalizedTz(viewModel.tzNumber)
        let existingTz = Set(train.spottings.compactMap { SpottedTrain.normalizedTz($0.tzNumber) })
        let tzBonus = (normalizedTz != nil && !existingTz.contains(normalizedTz!)) ? StatsCalculator.uniqueTzBonusPoints : 0
        return base + tzBonus
    }
    
    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: AppTheme.Spacing.lg) {
                    // 1. Live GPS Standort-Stamp
                    locationCard
                    
                    // 2. Baureihen-Auswahl mit Quick-Picks
                    trainSelectionSection
                    
                    // 3. Triebzugnummer, Notiz & Beweisfoto
                    detailsAndPhotoSection
                }
                .padding(.horizontal, AppTheme.Spacing.md)
                .padding(.top, AppTheme.Spacing.sm)
                .padding(.bottom, AppTheme.Spacing.lg)
            }
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle("Schnell-Sichtung")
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
                    Button("Fertig") {
                        focusedField = nil
                    }
                    .fontWeight(.semibold)
                }
            }
            .onAppear {
                viewModel.onAppear()
            }
            .sheet(isPresented: $showingTrainPicker) {
                TrainPickerSheet(trains: catalogTrains, selectedTrain: $viewModel.selectedTrainModel)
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
                TextField("z.B. Berlin Hbf (tief) oder Gleis 4", text: $tempStationInput)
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
                let duration: Double = viewModel.isFirstCatch ? 4.5 : 3.0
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
                        Text(viewModel.locationManager.isLocating && !isManual ? "GPS WIRD ERMITTELT" : "STANDORT-STAMP")
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(.secondary)
                            .tracking(0.6)
                        
                        if isManual {
                            Text("MANUELL")
                                .font(.caption2.weight(.bold))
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
            .accessibilityLabel("Standort oder Bahnhof anpassen: \(viewModel.effectiveStationName)")
            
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
    
    private var trainSelectionSection: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
            SectionHeaderView(
                title: "Zug-Baureihe",
                trailing: viewModel.selectedTrainModel == nil ? "Schnellauswahl" : nil
            )
            
            if let selected = viewModel.selectedTrainModel {
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    showingTrainPicker = true
                } label: {
                    HStack(spacing: 14) {
                        TrainImageView(assetName: selected.assetName)
                            .frame(width: 96, height: 68)
                            .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
                        
                        VStack(alignment: .leading, spacing: 4) {
                            HStack(spacing: 6) {
                                Text(selected.seriesCode)
                                    .font(.headline.weight(.bold))
                                    .foregroundStyle(.primary)
                                Spacer()
                                RarityBadgeView(rarity: selected.rarity, style: selected.rarity == .legendary ? .glowing : .standard)
                            }
                            
                            Text(selected.commercialName)
                                .font(.subheadline)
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
                        borderColor: selected.rarity.color.opacity(0.45),
                        lineWidth: 1.5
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
                                        TrainImageView(assetName: train.assetName)
                                            .frame(width: 40, height: 28)
                                            .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                                        
                                        VStack(alignment: .leading, spacing: 1) {
                                            Text(train.commercialName)
                                                .font(.caption.weight(.semibold))
                                                .foregroundStyle(.primary)
                                                .lineLimit(1)
                                            Text(train.seriesCode)
                                                .font(.caption2)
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
                            Text("Alle Baureihen durchsuchen …")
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
    
    private var detailsAndPhotoSection: some View {
        let pickerTitle = viewModel.selectedPhotoItem == nil ? "Mediathek" : "Foto lädt …"
        return VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
            SectionHeaderView(title: "Details & Foto", trailing: "Optional")
            
            VStack(spacing: 0) {
                HStack(spacing: AppTheme.Spacing.sm) {
                    Text("Tz-Nr.")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.secondary)
                        .frame(width: 52, alignment: .leading)
                    
                    TextField("z.B. 304 oder 8012", text: $viewModel.tzNumber)
                        .font(.body)
                        .keyboardType(.numbersAndPunctuation)
                        .focused($focusedField, equals: .tz)
                        .submitLabel(.next)
                        .onSubmit {
                            focusedField = .notes
                        }
                    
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
                    
                    TextField("Notiz (Gleis, Verspätung, Fahrtziel)", text: $viewModel.notes)
                        .font(.body)
                        .focused($focusedField, equals: .notes)
                        .submitLabel(.done)
                        .onSubmit {
                            focusedField = nil
                        }
                    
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
            
            if let data = viewModel.photoData, let uiImage = UIImage(data: data) {
                ZStack(alignment: .topTrailing) {
                    Image(uiImage: uiImage)
                        .resizable()
                        .scaledToFill()
                        .frame(maxWidth: .infinity)
                        .frame(height: 170)
                        .clipped()
                        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous))
                    
                    Button {
                        viewModel.photoData = nil
                        viewModel.selectedPhotoItem = nil
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.title2)
                            .foregroundStyle(.white, .black.opacity(0.65))
                            .padding(10)
                    }
                    .accessibilityLabel("Ausgewähltes Foto entfernen")
                }
                .padding(.top, AppTheme.Spacing.xxs)
            } else {
                HStack(spacing: 10) {
                    Button {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        if CameraPickerView.isCameraAvailable {
                            showingCamera = true
                        } else {
                            showCameraUnavailableAlert = true
                        }
                    } label: {
                        HStack(spacing: AppTheme.Spacing.xs) {
                            Image(systemName: "camera.fill")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(AppTheme.brand)
                            Text("Kamera")
                                .font(.subheadline.weight(.medium))
                                .foregroundStyle(.primary)
                        }
                        .frame(maxWidth: .infinity)
                        .appCard(padding: 14)
                    }
                    .buttonStyle(ScalePressButtonStyle())

                    PhotosPicker(selection: $viewModel.selectedPhotoItem, matching: .images) {
                        HStack(spacing: AppTheme.Spacing.xs) {
                            Image(systemName: "photo.on.rectangle")
                                .font(.subheadline.weight(.semibold))
                                .foregroundStyle(AppTheme.brand)
                            Text(pickerTitle)
                                .font(.subheadline.weight(.medium))
                                .foregroundStyle(.primary)
                        }
                        .frame(maxWidth: .infinity)
                        .appCard(padding: 14)
                    }
                    .buttonStyle(ScalePressButtonStyle())
                }
                .padding(.top, AppTheme.Spacing.xxs)
            }
        }
    }
    
    private var stickySubmitBar: some View {
        VStack(spacing: 0) {
            Divider()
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
                            .font(.caption.weight(.bold))
                            .monospacedDigit()
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(.white.opacity(0.22), in: Capsule())
                    }
                }
            }
            .buttonStyle(PrimaryActionButtonStyle())
            .disabled(viewModel.selectedTrainModel == nil || viewModel.isSaving || (viewModel.selectedPhotoItem != nil && viewModel.photoData == nil))
            .padding(.horizontal, AppTheme.Spacing.md)
            .padding(.vertical, AppTheme.Spacing.sm)
        }
        .background(.ultraThinMaterial)
    }
    
    private var successToast: some View {
        Group {
            if viewModel.isFirstCatch {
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

// MARK: - Schnell-Auswahl Modal für Baureihen
@MainActor
struct TrainPickerSheet: View {
    let trains: [TrainModel]
    @Binding var selectedTrain: TrainModel?
    @Environment(\.dismiss) private var dismiss
    @State private var searchText = ""
    
    var filteredTrains: [TrainModel] {
        if searchText.isEmpty {
            return trains
        } else {
            return trains.filter {
                $0.seriesCode.localizedCaseInsensitiveContains(searchText) ||
                $0.commercialName.localizedCaseInsensitiveContains(searchText) ||
                ($0.designation?.localizedCaseInsensitiveContains(searchText) ?? false)
            }
        }
    }
    
    var body: some View {
        NavigationStack {
            List(filteredTrains) { train in
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    selectedTrain = train
                    dismiss()
                } label: {
                    HStack(spacing: 14) {
                        TrainImageView(assetName: train.assetName)
                            .frame(width: 58, height: 42)
                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                        
                        VStack(alignment: .leading, spacing: 2) {
                            HStack(spacing: 6) {
                                Text(train.seriesCode)
                                    .font(.headline)
                                    .foregroundStyle(.primary)

                                if train.isSpotted {
                                    Image(systemName: "checkmark.seal.fill")
                                        .font(.caption)
                                        .foregroundStyle(AppTheme.success)
                                        .accessibilityLabel("Bereits entdeckt")
                                }

                                Spacer()
                                RarityBadgeView(rarity: train.rarity, style: .minimal)
                            }
                            Text(train.commercialName)
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .padding(.vertical, 4)
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .searchable(text: $searchText, prompt: "Baureihe (z.B. 408, ICE 3)")
            .navigationTitle("Baureihe wählen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Schließen") { dismiss() }
                }
            }
        }
    }
}
