import SwiftUI
import SwiftData

@MainActor
public struct TrainCatalogView: View {
    @Query(sort: \TrainModel.seriesCode) private var allTrains: [TrainModel]
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    @State private var selectedCategory: TrainCategory? = nil
    @State private var onlyUnspotted: Bool = false
    @State private var sortOption: SortOption = .series
    @State private var searchText: String = ""
    @State private var inspectedTrain: TrainModel?

    public enum SortOption: String, CaseIterable, Identifiable {
        case series = "Baureihe (Standard)"
        case rarity = "Seltenheit (Seltenste zuerst)"
        case name = "Name (A–Z)"
        case unspottedFirst = "Unentdeckt zuerst"

        public var id: String { rawValue }

        public var icon: String {
            switch self {
            case .series: return "number"
            case .rarity: return "sparkles"
            case .name: return "textformat"
            case .unspottedFirst: return "eye.slash"
            }
        }
    }

    public init(initialCategoryForReview: TrainCategory? = nil) {
        if let initialCategoryForReview {
            _selectedCategory = State(initialValue: initialCategoryForReview)
            return
        }
        #if DEBUG
        let args = ProcessInfo.processInfo.arguments
        if let idx = args.firstIndex(of: "-demoCategory"), args.indices.contains(idx + 1) {
            switch args[idx + 1].lowercased() {
            case "sbahn": _selectedCategory = State(initialValue: .sBahn)
            case "regio": _selectedCategory = State(initialValue: .regional)
            case "highspeed": _selectedCategory = State(initialValue: .highSpeed)
            case "special": _selectedCategory = State(initialValue: .special)
            default: break
            }
        }
        #endif
    }

    private var activeTrains: [TrainModel] {
        SpottingService.activeCatalogTrains(from: allTrains)
    }

    /// Fortschritt bezogen auf die gewählte Kategorie (oder Gesamt-Katalog).
    /// Suche und „Fehlt mir“ verzerren diese Zahlen bewusst NICHT.
    private var scopedProgress: SpottingService.CollectionProgress {
        SpottingService.collectionProgress(
            activeTrains: activeTrains,
            category: selectedCategory
        )
    }

    private var filteredTrains: [TrainModel] {
        let base = SpottingService.filteredTrains(
            activeTrains: activeTrains,
            category: selectedCategory,
            onlyUnspotted: onlyUnspotted,
            searchText: searchText
        )

        return base.sorted { a, b in
            switch sortOption {
            case .series:
                return a.seriesCode.localizedStandardCompare(b.seriesCode) == .orderedAscending
            case .rarity:
                if a.rarity.points != b.rarity.points {
                    return a.rarity.points > b.rarity.points
                }
                return a.seriesCode.localizedStandardCompare(b.seriesCode) == .orderedAscending
            case .name:
                return a.displayTitle.localizedStandardCompare(b.displayTitle) == .orderedAscending
            case .unspottedFirst:
                if a.isSpotted != b.isSpotted {
                    return !a.isSpotted && b.isSpotted
                }
                return a.seriesCode.localizedStandardCompare(b.seriesCode) == .orderedAscending
            }
        }
    }

    private var gridColumns: [GridItem] {
        if dynamicTypeSize >= .accessibility1 {
            return [GridItem(.flexible(), spacing: AppTheme.Spacing.sm)]
        }
        return [
            GridItem(.flexible(), spacing: AppTheme.Spacing.sm),
            GridItem(.flexible(), spacing: AppTheme.Spacing.sm)
        ]
    }

    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: AppTheme.Spacing.sm) {
                    // 1. Kompakter B1/B2/B3 Header mit RailwayProgressTrackView
                    progressHeader

                    // 2. Kombinierbare Filterleiste (Fehlt mir direkt erreichbar)
                    categoryFilterBar

                    // 3. Adaptives 2-Spalten-Sammelkarten-Raster (1 Spalte ab AX1)
                    if filteredTrains.isEmpty {
                        emptyStateView
                    } else {
                        LazyVGrid(columns: gridColumns, spacing: AppTheme.Spacing.sm) {
                            ForEach(filteredTrains) { train in
                                Button {
                                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                    inspectedTrain = train
                                } label: {
                                    TrainCatalogCard(
                                        train: train,
                                        isSingleColumn: dynamicTypeSize >= .accessibility1
                                    )
                                }
                                .buttonStyle(ScalePressButtonStyle())
                            }
                        }
                        .padding(.horizontal, AppTheme.Spacing.md)
                        .padding(.top, 2)
                    }
                }
                .padding(.top, 2)
                .padding(.bottom, AppTheme.Spacing.lg)
            }
            .scrollDismissesKeyboard(.interactively)
            .searchable(
                text: $searchText,
                prompt: "Züge suchen"
            )
            .navigationTitle("Train-Dex")
            .background(AppTheme.canvas)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Picker("Sortierung", selection: $sortOption) {
                            ForEach(SortOption.allCases) { option in
                                Label(option.rawValue, systemImage: option.icon).tag(option)
                            }
                        }
                    } label: {
                        Image(systemName: "arrow.up.arrow.down")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(sortOption == .series ? Color.primary : AppTheme.brandText)
                    }
                    .accessibilityLabel("Sortierung ändern")
                }
            }
            .sheet(item: $inspectedTrain) { train in
                TrainDetailView(train: train)
            }
            #if DEBUG
            .onAppear {
                guard inspectedTrain == nil else { return }
                let args = ProcessInfo.processInfo.arguments
                guard let idx = args.firstIndex(of: "-demoSheet"), args.indices.contains(idx + 1) else { return }
                switch args[idx + 1] {
                case "detailSpotted":
                    inspectedTrain = activeTrains.first(where: { $0.catalogID == "ice_3neo" }) ?? activeTrains.first(where: \.isSpotted)
                case "detailUnspotted":
                    inspectedTrain = activeTrains.first(where: { $0.catalogID == "mireo_plus_b" && !$0.isSpotted }) ?? activeTrains.first(where: { !$0.isSpotted })
                default:
                    break
                }
            }
            #endif
        }
    }

    // MARK: - Components

    private var progressHeader: some View {
        let progress = scopedProgress
        let scopeTitle = selectedCategory.map { "\($0.shortLabel): " } ?? ""

        return VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
            HStack(alignment: .firstTextBaseline) {
                Text("\(scopeTitle)\(progress.spottedCount) von \(progress.totalCount) entdeckt")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                    .monospacedDigit()
                    .contentTransition(.numericText())

                Spacer()

                Text("\(progress.percentageInt)%")
                    .font(AppTheme.Typography.technicalValue)
                    .foregroundStyle(progress.isComplete ? AppTheme.success : .primary)
                    .monospacedDigit()
                    .contentTransition(.numericText())
            }

            RailwayProgressTrackView(
                progress: progress.percentage / 100.0,
                tint: progress.isComplete ? AppTheme.success : AppTheme.brand,
                accessibilityLabel: selectedCategory.map { "Fortschritt \($0.displayName)" } ?? "Gesamtfortschritt Train-Dex"
            )
        }
        .padding(.horizontal, AppTheme.Spacing.md)
    }

    private var categoryFilterBar: some View {
        let unspottedInScope = scopedProgress.remainingCount

        let missingToggle = Button {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                onlyUnspotted.toggle()
            }
        } label: {
            HStack(spacing: 4) {
                Image(systemName: onlyUnspotted ? "checkmark.circle.fill" : "circle.dashed")
                    .font(.caption.weight(.bold))
                Text("Fehlt")
                    .lineLimit(1)
                if unspottedInScope > 0 {
                    Text("\(unspottedInScope)")
                        .font(AppTheme.Typography.technicalCaption.weight(.bold))
                        .monospacedDigit()
                        .opacity(0.88)
                }
            }
            .font(.subheadline.weight(.semibold))
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(onlyUnspotted ? AppTheme.brandFill : AppTheme.chipBackground)
            .foregroundStyle(onlyUnspotted ? Color.white : Color.primary)
            .clipShape(Capsule())
            .overlay(
                Capsule()
                    .strokeBorder(onlyUnspotted ? Color.clear : AppTheme.borderStrong, lineWidth: 1)
            )
        }
        .buttonStyle(ScalePressButtonStyle())
        .accessibilityLabel("Filter Fehlt mir, \(unspottedInScope) unentdeckt")
        .accessibilityAddTraits(onlyUnspotted ? .isSelected : [])

        let categoryScroller = ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 6) {
                FilterChip(
                    title: "Alle",
                    isSelected: selectedCategory == nil
                ) {
                    withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                        selectedCategory = nil
                    }
                }

                ForEach(TrainCategory.allCases, id: \.self) { cat in
                    FilterChip(
                        title: cat.shortLabel,
                        isSelected: selectedCategory == cat
                    ) {
                        withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                            selectedCategory = (selectedCategory == cat) ? nil : cat
                        }
                    }
                }
            }
            .padding(.leading, AppTheme.Spacing.md)
            .padding(.trailing, 4)
        }

        return Group {
            if dynamicTypeSize >= .accessibility1 {
                VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
                    categoryScroller
                    missingToggle
                        .padding(.horizontal, AppTheme.Spacing.md)
                }
            } else {
                HStack(spacing: 6) {
                    categoryScroller
                    missingToggle
                        .padding(.trailing, AppTheme.Spacing.md)
                }
            }
        }
    }

    private var emptyStateView: some View {
        Group {
            if !searchText.isEmpty {
                ContentUnavailableView.search(text: searchText)
                    .padding(.top, 40)
            } else if onlyUnspotted {
                ContentUnavailableView(
                    "Alles entdeckt",
                    systemImage: "trophy.fill",
                    description: Text("Du hast in dieser Auswahl bereits jede Baureihe gespottet.")
                )
                .padding(.top, 40)
            } else {
                ContentUnavailableView(
                    "Keine Züge gefunden",
                    systemImage: "tram",
                    description: Text("In dieser Auswahl sind aktuell keine Baureihen vorhanden.")
                )
                .padding(.top, 40)
            }
        }
    }
}

// MARK: - Filter Chip

struct FilterChip: View {
    let title: String
    let isSelected: Bool
    let action: () -> Void

    var body: some View {
        Button {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            action()
        } label: {
            Text(title)
                .font(.subheadline.weight(.semibold))
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(isSelected ? AppTheme.brand : AppTheme.chipBackground)
                .foregroundStyle(isSelected ? Color.white : Color.primary)
                .clipShape(Capsule())
                .overlay(
                    Capsule()
                        .strokeBorder(isSelected ? Color.clear : AppTheme.borderSubtle, lineWidth: 1)
                )
        }
        .buttonStyle(ScalePressButtonStyle())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

// MARK: - Full-Bleed Sammelkarte (B1/B2/B3)

struct TrainCatalogCard: View {
    let train: TrainModel
    var isSingleColumn: Bool = false

    private var isLegendary: Bool {
        train.rarity == .legendary
    }

    private var coverSpotting: SpottedTrain? {
        train.customCoverSpotting
    }

    private var cardAspectRatio: CGFloat {
        isSingleColumn ? 1.35 : 0.94
    }

    private var accessibilityDescription: String {
        let status = train.isSpotted ? "Entdeckt, \(train.spotCount) Sichtungen" : "Noch nicht entdeckt"
        let cover = coverSpotting != nil ? ", eigenes Titelbild aktiv" : ""
        return "\(train.displayTitle), \(train.seriesCode), \(train.category.displayName), Seltenheit \(train.rarity.displayName), \(status)\(cover)"
    }

    var body: some View {
        Color.clear
            .aspectRatio(cardAspectRatio, contentMode: .fit)
            .overlay {
                TrainImageView(
                    assetName: train.assetName,
                    isUnspottedMonochrome: !train.isSpotted,
                    customPhotoID: coverSpotting?.id,
                    customPhotoData: coverSpotting?.photoData,
                    maxPixelSize: 600
                )
            }
            .overlay {
                AppTheme.cardPhotoScrim
            }
            .overlay(alignment: .topLeading) {
                if coverSpotting != nil {
                    UserPhotoBadge(text: nil, compact: true)
                        .padding(10)
                }
            }
            .overlay(alignment: .topTrailing) {
                statusIndicator
                    .padding(10)
            }
            .overlay(alignment: .bottomLeading) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(train.displayTitle)
                        .font(AppTheme.Typography.cardTitle)
                        .foregroundStyle(.white)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                        .minimumScaleFactor(0.84)

                    Text(train.seriesCode)
                        .font(AppTheme.Typography.seriesCode)
                        .foregroundStyle(.white.opacity(0.88))
                        .lineLimit(1)
                }
                .padding(.horizontal, 12)
                .padding(.bottom, 11)
                .padding(.trailing, 8)
                .shadow(color: .black.opacity(0.35), radius: 2, y: 1)
            }
            .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous))
            .overlay {
                if isLegendary {
                    RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous)
                        .strokeBorder(
                            AppTheme.legendaryBorderGradient,
                            lineWidth: train.isSpotted ? 2.2 : 1.4
                        )
                } else {
                    RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous)
                        .strokeBorder(AppTheme.borderSubtle, lineWidth: 0.9)
                }
            }
            .shadow(
                color: isLegendary && train.isSpotted ? AppTheme.legendaryGlow : AppTheme.Shadow.cardColor,
                radius: isLegendary && train.isSpotted ? 10 : 4,
                y: isLegendary && train.isSpotted ? 3 : 2
            )
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(accessibilityDescription)
            .accessibilityHint("Öffnet Details zur Baureihe")
    }

    @ViewBuilder
    private var statusIndicator: some View {
        if train.isSpotted {
            ZStack {
                Circle()
                    .fill(Color.black.opacity(0.56))
                    .frame(width: 26, height: 26)
                Circle()
                    .strokeBorder(Color.white.opacity(0.32), lineWidth: 1)
                    .frame(width: 26, height: 26)
                Image(systemName: "checkmark")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.white)
            }
        } else {
            ZStack {
                Circle()
                    .fill(Color.black.opacity(0.24))
                    .frame(width: 26, height: 26)
                Circle()
                    .strokeBorder(Color.white.opacity(0.92), lineWidth: 2)
                    .frame(width: 24, height: 24)
            }
        }
    }
}
