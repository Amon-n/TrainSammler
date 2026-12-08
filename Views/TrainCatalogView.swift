import SwiftUI
import SwiftData

@MainActor
public struct TrainCatalogView: View {
    @Query(sort: \TrainModel.seriesCode) private var trains: [TrainModel]
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var selectedCategory: TrainCategory?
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
    
    public init() {}
    
    var spottedCount: Int {
        trains.filter(\.isSpotted).count
    }

    var unspottedCount: Int {
        max(0, trains.count - spottedCount)
    }
    
    var filteredTrains: [TrainModel] {
        let base = trains.filter { train in
            let matchesCategory = selectedCategory == nil || train.category == selectedCategory
            let matchesUnspotted = !onlyUnspotted || !train.isSpotted
            let matchesSearch = searchText.isEmpty ||
                train.seriesCode.localizedCaseInsensitiveContains(searchText) ||
                train.commercialName.localizedCaseInsensitiveContains(searchText) ||
                (train.designation?.localizedCaseInsensitiveContains(searchText) ?? false)
            return matchesCategory && matchesUnspotted && matchesSearch
        }
        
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
                return a.commercialName.localizedStandardCompare(b.commercialName) == .orderedAscending
            case .unspottedFirst:
                if a.isSpotted != b.isSpotted {
                    return !a.isSpotted && b.isSpotted
                }
                return a.seriesCode.localizedStandardCompare(b.seriesCode) == .orderedAscending
            }
        }
    }
    
    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: AppTheme.Spacing.md) {
                    // 1. Goal-Gradient Progress Banner
                    progressHeader
                    
                    // 2. Filter Chips (Kategorien & Fehlt-Filter)
                    categoryFilterBar
                    
                    // 3. Train Trading Card Grid oder Empty State
                    if filteredTrains.isEmpty {
                        emptyStateView
                    } else {
                        LazyVGrid(columns: [GridItem(.flexible(), spacing: AppTheme.Spacing.sm), GridItem(.flexible(), spacing: AppTheme.Spacing.sm)], spacing: AppTheme.Spacing.sm) {
                            ForEach(filteredTrains) { train in
                                Button {
                                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                    inspectedTrain = train
                                } label: {
                                    TrainCatalogCard(train: train)
                                }
                                .buttonStyle(ScalePressButtonStyle())
                            }
                        }
                        .padding(.horizontal, AppTheme.Spacing.md)
                    }
                }
                .padding(.vertical, AppTheme.Spacing.sm)
            }
            .scrollDismissesKeyboard(.interactively)
            .searchable(text: $searchText, prompt: "Suche nach Baureihe oder Name")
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
                        Image(systemName: "arrow.up.arrow.down.circle")
                            .font(.system(size: 17))
                            .foregroundStyle(sortOption == .series ? Color.secondary : AppTheme.brand)
                    }
                    .accessibilityLabel("Sortierung ändern")
                }
            }
            .sheet(item: $inspectedTrain) { train in
                TrainDetailView(train: train)
            }
        }
    }
    
    // MARK: - Components
    
    private var progressHeader: some View {
        let total = trains.count
        let progress = total > 0 ? Double(spottedCount) / Double(total) : 0
        let remaining = unspottedCount
        let isComplete = total > 0 && remaining == 0
        let percentage = total > 0 ? Int((progress * 100).rounded()) : 0

        return VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 3) {
                    Text("SAMMLUNG")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(.secondary)
                        .tracking(0.8)

                    Text("\(spottedCount) von \(total) Zügen entdeckt")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.primary)
                        .monospacedDigit()
                }

                Spacer()

                Text("\(percentage) %")
                    .font(.subheadline.weight(.bold))
                    .monospacedDigit()
                    .foregroundStyle(isComplete ? AppTheme.success : AppTheme.brand)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background((isComplete ? AppTheme.success : AppTheme.brand).opacity(0.12), in: Capsule())
            }

            AppProgressBar(
                progress: progress,
                tint: isComplete ? AppTheme.success : AppTheme.brand,
                height: 7
            )

            Text(
                isComplete
                    ? "Sammlung komplett! Alle Baureihen im Train-Dex entdeckt."
                    : "Noch \(remaining) \(remaining == 1 ? "Baureihe" : "Baureihen") bis 100 %"
            )
            .font(.caption)
            .foregroundStyle(.secondary)
            .monospacedDigit()
        }
        .appCard(padding: 14)
        .padding(.horizontal, AppTheme.Spacing.md)
    }
    
    private var categoryFilterBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: AppTheme.Spacing.xs) {
                // "Noch unentdeckt" Schnell-Filter
                Button {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                        onlyUnspotted.toggle()
                    }
                } label: {
                    HStack(spacing: 5) {
                        Image(systemName: onlyUnspotted ? "eye.slash.fill" : "eye.slash")
                        Text("Fehlt mir (\(unspottedCount))")
                            .monospacedDigit()
                    }
                    .font(.subheadline.weight(.medium))
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(onlyUnspotted ? AppTheme.brand : AppTheme.surface)
                    .foregroundStyle(onlyUnspotted ? .white : .primary)
                    .clipShape(Capsule())
                    .overlay(
                        Capsule()
                            .strokeBorder(onlyUnspotted ? Color.clear : AppTheme.borderSubtle, lineWidth: 1)
                    )
                }
                .buttonStyle(ScalePressButtonStyle())
                
                FilterChip(title: "Alle", isSelected: selectedCategory == nil && !onlyUnspotted) {
                    selectedCategory = nil
                    onlyUnspotted = false
                }
                
                ForEach(TrainCategory.allCases, id: \.self) { cat in
                    FilterChip(title: cat.shortLabel, isSelected: selectedCategory == cat) {
                        selectedCategory = cat
                    }
                }
            }
            .padding(.horizontal, AppTheme.Spacing.md)
        }
    }
    
    private var emptyStateView: some View {
        Group {
            if !searchText.isEmpty {
                ContentUnavailableView.search(text: searchText)
                    .padding(.top, 40)
            } else if onlyUnspotted {
                ContentUnavailableView(
                    "Alle Züge entdeckt",
                    systemImage: "trophy.fill",
                    description: Text("Du hast in dieser Auswahl bereits jeden einzelnen Zug gespottet. Großartige Leistung!")
                )
                .padding(.top, 40)
            } else {
                ContentUnavailableView(
                    "Keine Züge gefunden",
                    systemImage: "tram",
                    description: Text("In dieser Kategorie sind aktuell keine Baureihen hinterlegt.")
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
        Button(action: action) {
            Text(title)
                .font(.subheadline.weight(.medium))
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(isSelected ? AppTheme.brand : AppTheme.surface)
                .foregroundStyle(isSelected ? .white : .primary)
                .clipShape(Capsule())
                .overlay(
                    Capsule()
                        .strokeBorder(isSelected ? Color.clear : AppTheme.borderSubtle, lineWidth: 1)
                )
        }
        .buttonStyle(ScalePressButtonStyle())
    }
}

// MARK: - Sammelkarte (Trading Card)
struct TrainCatalogCard: View {
    let train: TrainModel
    
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            // 1. Bild-Rahmen
            ZStack(alignment: .topTrailing) {
                TrainImageView(
                    assetName: train.assetName,
                    isSilhouette: !train.isSpotted,
                    showSilhouetteIndicator: true
                )
                .frame(height: 115)
                .frame(maxWidth: .infinity)
                .clipped()
                
                // Entdeckt Badge & Kamera-Indikator
                if train.isSpotted {
                    HStack(spacing: 4) {
                        if train.spottings.contains(where: { $0.photoData != nil }) {
                            UserPhotoBadge(text: nil, compact: true)
                        }

                        Image(systemName: "checkmark.seal.fill")
                            .font(.subheadline)
                            .foregroundStyle(AppTheme.success)
                            .padding(2)
                            .background(Circle().fill(.white))
                    }
                    .padding(8)
                }
            }
            
            // 2. Karten-Body
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 4) {
                    Text(train.seriesCode)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    Spacer()
                    RarityBadgeView(rarity: train.rarity, style: .minimal)
                }
                
                Text(train.commercialName)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                
                HStack {
                    Text(train.category.shortLabel)
                        .font(.caption2.weight(.medium))
                        .foregroundStyle(.tertiary)
                    Spacer()
                    if train.isSpotted {
                        Text("\(train.spottings.count)×")
                            .font(.caption2.weight(.semibold))
                            .monospacedDigit()
                            .foregroundStyle(AppTheme.brand)
                    } else {
                        Text("Offen")
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(.secondary)
                    }
                }
                .padding(.top, 4)
            }
            .padding(10)
        }
        .background(AppTheme.surface)
        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: AppTheme.Radius.card, style: .continuous)
                .strokeBorder(
                    train.isSpotted ? train.rarity.color.opacity(0.32) : AppTheme.borderSubtle,
                    lineWidth: train.isSpotted ? 1.25 : 1
                )
        )
    }
}
