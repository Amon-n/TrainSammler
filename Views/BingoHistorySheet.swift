import SwiftUI
import SwiftData

struct BingoHistorySheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.modelContext) private var modelContext
    @Query(
        filter: #Predicate<BingoGame> { $0.isArchived },
        sort: \BingoGame.startedAt,
        order: .reverse
    ) private var pastGames: [BingoGame]

    @State private var deleteError: String?
    @State private var inspectedGame: BingoGame?

    var body: some View {
        NavigationStack {
            Group {
                if pastGames.isEmpty {
                    ContentUnavailableView(
                        "Keine beendeten Spiele",
                        systemImage: "checkerboard.rectangle",
                        description: Text("Sobald du eine Fahrt aktiv im Logbuch speicherst, erscheint dein Bingo-Blatt hier.")
                    )
                } else {
                    BingoLogbookContentView(
                        allGames: pastGames,
                        filteredGames: pastGames,
                        onInspect: { game in
                            inspectedGame = game
                        },
                        onDelete: deleteGames
                    )
                }
            }
            .navigationTitle("Bingo-Logbuch")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Fertig") { dismiss() }
                        .fontWeight(.semibold)
                }
            }
            .operationError($deleteError)
            .sheet(item: $inspectedGame) { game in
                BingoArchiveDetailSheet(game: game)
            }
        }
    }

    private func deleteGames(at offsets: IndexSet) {
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        for game in offsets.map({ pastGames[$0] }) {
            modelContext.delete(game)
        }
        do { try modelContext.save() } catch {
            modelContext.rollback()
            deleteError = error.localizedDescription
        }
    }
}

/// Wiederverwendbare Logbuch-Listenansicht für gespeicherte DB-Bingo-Fahrten
struct BingoLogbookContentView: View {
    let allGames: [BingoGame]
    let filteredGames: [BingoGame]
    let onInspect: (BingoGame) -> Void
    let onDelete: (IndexSet) -> Void

    var body: some View {
        List {
            Section {
                HStack(spacing: 10) {
                    MetricTileView(
                        title: "Fahrten",
                        value: "\(allGames.count)",
                        systemImage: "flag.checkered",
                        tint: AppTheme.brand
                    )
                    MetricTileView(
                        title: "Bingos",
                        value: "\(allGames.filter(\.isBingoAchieved).count)",
                        systemImage: "trophy.fill",
                        tint: AppTheme.gold
                    )
                    MetricTileView(
                        title: "Vorfälle",
                        value: "\(allGames.reduce(0) { $0 + $1.checkedIncidentsCount })",
                        systemImage: "checkmark.seal.fill",
                        tint: AppTheme.success
                    )
                    MetricTileView(
                        title: "Bingo-XP",
                        value: "\(allGames.reduce(0) { $0 + $1.earnedXP })",
                        systemImage: "bolt.fill",
                        tint: AppTheme.gold
                    )
                }
                .padding(.vertical, 4)
            }
            .listRowBackground(Color.clear)
            .listRowInsets(EdgeInsets(top: 0, leading: 0, bottom: 0, trailing: 0))

            Section(header: Text("Gespeicherte Fahrten (\(filteredGames.count))")) {
                ForEach(filteredGames) { game in
                    Button {
                        onInspect(game)
                    } label: {
                        BingoHistoryRow(game: game)
                    }
                    .tint(.primary)
                }
                .onDelete(perform: onDelete)
            }
        }
        .listStyle(.insetGrouped)
    }
}

// MARK: - Row in List
struct BingoHistoryRow: View {
    let game: BingoGame

    private var checkedCount: Int {
        game.checkedIncidentsCount
    }

    private var totalNonJoker: Int {
        game.cells.filter { !$0.isJoker }.count
    }

    var body: some View {
        HStack(spacing: AppTheme.Spacing.sm) {
            ZStack {
                Circle()
                    .fill(game.isBingoAchieved ? AppTheme.success.opacity(0.14) : AppTheme.brand.opacity(0.1))
                    .frame(width: 44, height: 44)

                Image(systemName: game.isBingoAchieved ? "trophy.fill" : "checkerboard.rectangle")
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundStyle(game.isBingoAchieved ? AppTheme.success : AppTheme.brand)
            }

            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(game.travelTitle ?? "Fahrt am \(game.startedAt.formatted(date: .abbreviated, time: .omitted))")
                        .font(.subheadline.weight(.semibold))
                        .lineLimit(1)

                    if game.isBingoAchieved {
                        Text("BINGO")
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 6)
                            .padding(.vertical, 1.5)
                            .background(AppTheme.successFill, in: Capsule())
                    }

                    Spacer()

                    if game.earnedXP > 0 {
                        XPBadgePill(xp: game.earnedXP)
                    }
                }

                if let highlight = game.sortedCells.first(where: { $0.rarity == .rare && $0.isChecked && !$0.isJoker }) {
                    Label(highlight.text, systemImage: "sparkles")
                        .font(.caption)
                        .foregroundStyle(AppTheme.gold)
                        .lineLimit(1)
                }

                HStack(spacing: 6) {
                    Text("\(game.gridSize)×\(game.gridSize)")
                        .font(.caption2.weight(.bold))
                        .monospacedDigit()
                        .padding(.horizontal, 5)
                        .padding(.vertical, 1)
                        .background(Color.secondary.opacity(0.12), in: RoundedRectangle(cornerRadius: 4, style: .continuous))

                    Text("•")
                        .font(.caption2)
                        .foregroundStyle(.tertiary)

                    Text("\(checkedCount)/\(totalNonJoker) Vorfälle")
                        .font(.caption2)
                        .monospacedDigit()
                        .foregroundStyle(.secondary)

                    Text("•")
                        .font(.caption2)
                        .foregroundStyle(.tertiary)

                    Text(game.startedAt.formatted(date: .abbreviated, time: .shortened))
                        .font(.caption2)
                        .foregroundStyle(.tertiary)
                }
            }

            Image(systemName: "chevron.right")
                .font(.caption2.weight(.semibold))
                .foregroundStyle(.tertiary)
        }
        .padding(.vertical, 4)
    }
}

// MARK: - Archiv Detail Sheet
struct BingoArchiveDetailSheet: View {
    let game: BingoGame
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let winningIndices = game.winningCellIndices

        NavigationStack {
            ScrollView {
                VStack(spacing: AppTheme.Spacing.md) {
                    // Header Card
                    VStack(spacing: AppTheme.Spacing.xs) {
                        HStack {
                            Text(game.travelTitle ?? "Archivierte Fahrt")
                                .font(.title3.weight(.bold))
                            Spacer()
                            if game.isBingoAchieved {
                                Label("BINGO!", systemImage: "trophy.fill")
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(AppTheme.successFill, in: Capsule())
                            }
                        }

                        HStack {
                            Text("Start: \(game.startedAt.formatted(date: .abbreviated, time: .shortened))")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                            Spacer()
                            if let completedAt = game.completedAt {
                                Text("Beendet: \(completedAt.formatted(date: .omitted, time: .shortened))")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }

                        Divider()

                        HStack {
                            Label("\(game.checkedIncidentsCount) Vorfälle erlebt", systemImage: "checkmark.circle.fill")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.primary)
                                .monospacedDigit()
                            Spacer()
                            XPBadgePill(xp: game.earnedXP)
                        }
                    }
                    .appCard(padding: 14)

                    // Das eingefrorene Raster
                    let size = game.gridSize
                    let columns = Array(repeating: GridItem(.flexible(), spacing: 6), count: size)

                    LazyVGrid(columns: columns, spacing: 6) {
                        ForEach(game.sortedCells) { cell in
                            ArchivedCellView(
                                cell: cell,
                                gridSize: size,
                                isWinningCell: winningIndices.contains(cell.positionIndex)
                            )
                        }
                    }
                    .appCard(padding: 10)

                    // Eingetretene Vorfälle Liste
                    let checkedCells = game.sortedCells.filter { $0.isChecked && !$0.isJoker }
                    if !checkedCells.isEmpty {
                        VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
                            SectionHeaderView(
                                title: "Erlebte Vorfälle",
                                trailing: "\(checkedCells.count)"
                            )
                            .padding(.horizontal, 4)

                            VStack(spacing: 0) {
                                ForEach(checkedCells) { cell in
                                    HStack(spacing: AppTheme.Spacing.sm) {
                                        Image(systemName: cell.iconName)
                                            .font(.body)
                                            .foregroundStyle(cell.rarity.badgeColor)
                                            .frame(width: 24)

                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(cell.text)
                                                .font(.subheadline)
                                            HStack(spacing: 6) {
                                                Text(cell.rarity.shortLabel)
                                                    .font(.caption2.weight(.bold))
                                                    .foregroundStyle(cell.rarity.badgeColor)
                                                Text(cell.category)
                                                    .font(.caption2)
                                                    .foregroundStyle(.secondary)
                                            }
                                        }

                                        Spacer()

                                        Text("+\(cell.rarity.xpPoints) XP")
                                            .font(.caption2.weight(.bold))
                                            .monospacedDigit()
                                            .foregroundStyle(.secondary)
                                    }
                                    .padding(AppTheme.Spacing.sm)
                                    if cell.id != checkedCells.last?.id {
                                        Divider().padding(.leading, 48)
                                    }
                                }
                            }
                            .appCard(padding: 0)
                        }
                    }
                }
                .padding(AppTheme.Spacing.md)
            }
            .background(AppTheme.canvas)
            .navigationTitle("Fahrt-Details")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    ShareLink(
                        item: LazyBingoShareCard(game: game),
                        subject: Text(game.travelTitle ?? "Mein DB-Bingo"),
                        preview: SharePreview("DB-Bingo Karte")
                    ) {
                        Label("Teilen", systemImage: "square.and.arrow.up")
                    }
                }

                ToolbarItem(placement: .topBarTrailing) {
                    Button("Schließen") { dismiss() }
                }
            }
        }
    }
}

struct ArchivedCellView: View {
    let cell: BingoCell
    let gridSize: Int
    var isWinningCell: Bool = false

    private var cellHeight: CGFloat {
        switch gridSize {
        case 3: return 88
        case 4: return 72
        case 5: return 62
        default: return 72
        }
    }

    private var tileFill: Color {
        if cell.isChecked {
            if cell.isJoker { return AppTheme.goldFill }
            if isWinningCell { return AppTheme.successFill }
            return AppTheme.brand
        }
        return AppTheme.tileBackground
    }

    var body: some View {
        ZStack(alignment: .topTrailing) {
            VStack(spacing: 3) {
                Image(systemName: cell.iconName)
                    .font(.system(size: gridSize == 5 ? 12 : 14, weight: .medium))
                    .foregroundStyle(cell.isChecked ? .white : AppTheme.brand.opacity(0.85))

                Text(cell.isJoker ? "FREIFELD" : cell.text)
                    .font(.system(size: gridSize == 5 ? 8.5 : (gridSize == 4 ? 9.5 : 11), weight: cell.isChecked ? .semibold : .medium))
                    .multilineTextAlignment(.center)
                    .lineLimit(3)
                    .minimumScaleFactor(0.6)
                    .allowsTightening(true)
                    .foregroundStyle(cell.isChecked ? .white : .primary)
            }
            .padding(.horizontal, 4)
            .padding(.vertical, 4)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .frame(height: cellHeight)

            if cell.isChecked && !cell.isJoker {
                Image(systemName: "checkmark.circle.fill")
                    .font(.system(size: 8.5))
                    .foregroundStyle(.white.opacity(0.9))
                    .padding(4)
            }
        }
        .background(
            RoundedRectangle(cornerRadius: AppTheme.Radius.chip, style: .continuous)
                .fill(tileFill)
        )
        .overlay(
            RoundedRectangle(cornerRadius: AppTheme.Radius.chip, style: .continuous)
                .strokeBorder(cell.isChecked ? Color.clear : AppTheme.borderSubtle, lineWidth: 1)
        )
    }
}
