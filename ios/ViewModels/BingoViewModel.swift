import Foundation
import SwiftUI
import SwiftData

public enum BingoDifficultyMode: String, CaseIterable, Identifiable, Sendable {
    case realistic = "Alltag (Realistisch)"
    case classic = "Bahn-Chaos (Mehr Kurioses)"

    public var id: String { rawValue }

    public var shortTitle: String {
        switch self {
        case .realistic: return "Alltagsnah"
        case .classic: return "Chaos-Mix"
        }
    }

    public var description: String {
        switch self {
        case .realistic:
            return "Beobachtungen am Bahnsteig und an Bord, mit einzelnen seltenen Treffern."
        case .classic:
            return "Noch mehr kuriose DB-Momente, Pannen und seltene Jackpots für ereignisreiche Fernverkehrsreisen."
        }
    }
}

@MainActor
@Observable
public final class BingoViewModel {
    private static let gridSizeDefaultsKey = "bingo.selectedGridSize"
    private static let difficultyDefaultsKey = "bingo.difficultyMode"

    public var activeGame: BingoGame?
    public var selectedGridSize: Int {
        didSet {
            UserDefaults.standard.set(selectedGridSize, forKey: Self.gridSizeDefaultsKey)
        }
    }
    public var difficultyMode: BingoDifficultyMode {
        didSet {
            UserDefaults.standard.set(difficultyMode.rawValue, forKey: Self.difficultyDefaultsKey)
        }
    }
    public var errorMessage: String?
    public var tripName: String = ""
    public var showNewGameAlert: Bool = false
    public var showDiscardRoundAlert: Bool = false
    public var showFinishTripSheet: Bool = false
    public var showWinAnimation: Bool = false
    public var winningLineType: String? = nil

    // Feedback nach dem Abschließen & Speichern einer Reise
    public var showTripSavedToast: Bool = false
    public var lastSavedTripXP: Int = 0
    public var lastSavedTripTitle: String = ""

    // Feedback bei erstem Abhaken eines seltenen Vorfalls
    public var showRareHitToast: Bool = false
    public var lastRareHitTitle: String = ""
    public var lastRareHitXP: Int = 0

    public init() {
        let savedSize = UserDefaults.standard.integer(forKey: Self.gridSizeDefaultsKey)
        self.selectedGridSize = (3...5).contains(savedSize) ? savedSize : 3

        if let rawDiff = UserDefaults.standard.string(forKey: Self.difficultyDefaultsKey),
           let savedDiff = BingoDifficultyMode(rawValue: rawDiff) {
            self.difficultyMode = savedDiff
        } else {
            self.difficultyMode = .realistic
        }
    }

    public func loadOrCreateGame(context: ModelContext) {
        let descriptor = FetchDescriptor<BingoGame>(
            predicate: #Predicate { !$0.isArchived },
            sortBy: [SortDescriptor(\.startedAt, order: .reverse)]
        )

        let games: [BingoGame]
        do { games = try context.fetch(descriptor) } catch {
            errorMessage = error.localizedDescription
            return
        }
        if let active = games.first {
            self.activeGame = active
            self.selectedGridSize = active.gridSize
            self.tripName = active.travelTitle ?? ""

            // Überzählige unarchivierte Entwürfe verwerfen (niemals stillschweigend ins Logbuch archivieren!)
            var didModify = false
            if games.count > 1 {
                for extra in games.dropFirst() {
                    context.delete(extra)
                }
                didModify = true
            }

            if didModify {
                _ = save(context)
            }
        } else {
            startNewGame(context: context, size: selectedGridSize, title: tripName)
        }
    }

    /// Beendet die aktuelle Reise explizit, speichert sie dauerhaft im Logbuch und bereitet ein neues Brett vor.
    @discardableResult
    public func finishCurrentTrip(context: ModelContext, customTitle: String? = nil) -> BingoGame? {
        guard let current = activeGame,
              current.checkedIncidentsCount > 0 || current.isBingoAchieved else {
            return nil
        }

        let trimmedCustom = customTitle?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let trimmedExisting = current.travelTitle?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""

        let finalTitle: String
        if !trimmedCustom.isEmpty {
            finalTitle = trimmedCustom
        } else if !trimmedExisting.isEmpty {
            finalTitle = trimmedExisting
        } else {
            finalTitle = "Fahrt am \(current.startedAt.formatted(date: .abbreviated, time: .omitted))"
        }

        current.travelTitle = finalTitle
        current.completedAt = Date()
        current.isArchived = true

        let earnedXP = current.earnedXP
        guard startNewGame(context: context, size: selectedGridSize, title: nil) else { return nil }
        self.tripName = ""
        self.lastSavedTripXP = earnedXP
        self.lastSavedTripTitle = finalTitle
        UINotificationFeedbackGenerator().notificationOccurred(.success)

        withAnimation(.spring(response: 0.35, dampingFraction: 0.8)) {
            self.showTripSavedToast = true
        }

        return current
    }

    /// Verwirft die laufende Runde ohne Eintrag im Logbuch und startet direkt ein neues Brett.
    public func discardCurrentRound(context: ModelContext) {
        if startNewGame(context: context, size: selectedGridSize, title: nil) { tripName = "" }
    }

    @discardableResult
    public func startNewGame(
        context: ModelContext,
        size: Int,
        title: String? = nil,
        mode: BingoDifficultyMode? = nil
    ) -> Bool {
        guard (3...5).contains(size) else { return false }
        if let old = activeGame, !old.isArchived { context.delete(old) }

        let nextMode = mode ?? difficultyMode
        let board = generator.board(size: size, chaos: nextMode == .classic)
        let generatedCells = board.enumerated().map { index, item in
            guard let item else {
                return BingoCell(
                    text: "FREIFELD",
                    iconName: "star.fill",
                    rarityRaw: BingoRarity.everyday.rawValue,
                    isChecked: true,
                    isJoker: true,
                    positionIndex: index,
                    likelihoodPercent: 100,
                    category: "Joker"
                )
            }
            return BingoCell(
                text: item.text,
                iconName: item.iconName,
                rarityRaw: item.rarity.rawValue,
                positionIndex: index,
                category: item.category,
                catalogID: item.id,
                rule: item.rule
            )
        }

        let trimmedTitle = title?.trimmingCharacters(in: .whitespacesAndNewlines)
        let newGame = BingoGame(
            startedAt: Date(),
            gridSize: size,
            travelTitle: (trimmedTitle?.isEmpty == false) ? trimmedTitle : nil,
            cells: generatedCells
        )

        context.insert(newGame)
        guard save(context) else { return false }

        recentBoards = Array((recentBoards + [board.compactMap { $0?.id }]).suffix(BingoCatalog.recentBoardsHistoryCount))
        self.activeGame = newGame
        self.difficultyMode = nextMode
        self.selectedGridSize = size
        self.showWinAnimation = false
        self.winningLineType = nil
        return true
    }

    /// Tauscht ein einzelnes unpassendes Feld gegen ein neues Feld derselben Seltenheitsstufe aus
    public func replaceSingleCell(_ cell: BingoCell, context: ModelContext) {
        guard !cell.isJoker, let game = activeGame else { return }

        let others = game.cells.filter { $0.id != cell.id && !$0.isJoker }
        let titles = Set(game.cells.map(\.text))
        let ids = Set(game.cells.compactMap(\.catalogID))
        let otherIDs = Set(others.compactMap(\.catalogID))
        let otherTitles = Set(others.map(\.text))
        let groups = Set(BingoCatalog.incidents.filter {
            otherIDs.contains($0.id) || otherTitles.contains($0.text)
        }.compactMap(\.exclusivityGroup))
        guard let replacement = generator.replacement(for: cell.rarity, excluding: ids, titles: titles,
            groups: groups, otherThemes: Set(others.map(\.category)), size: game.gridSize) else { return }

        UIImpactFeedbackGenerator(style: .rigid).impactOccurred()

        cell.text = replacement.text
        cell.iconName = replacement.iconName
        cell.rarityRaw = replacement.rarity.rawValue
        cell.catalogID = replacement.id
        cell.rule = replacement.rule
        cell.didCelebrateRare = false
        cell.category = replacement.category
        cell.isChecked = false

        checkWinCondition(context: context)
    }

    private var recentBoards: [[String]] {
        get { UserDefaults.standard.array(forKey: "bingo.recentBoards") as? [[String]] ?? [] }
        set { UserDefaults.standard.set(newValue, forKey: "bingo.recentBoards") }
    }

    private var generator: BingoBoardGenerator {
        BingoBoardGenerator(catalog: BingoCatalog.incidents, recentIDs: Set(recentBoards.joined()))
    }

    // MARK: - Interaktion & Gewinnprüfung

    public func toggleCell(_ cell: BingoCell, context: ModelContext) {
        guard !cell.isJoker else { return }

        let celebrate = cell.rarity == .rare && !cell.isChecked && !cell.didCelebrateRare
        if celebrate { cell.didCelebrateRare = true }

        cell.isChecked.toggle()
        guard checkWinCondition(context: context) else { return }
        if celebrate {
            lastRareHitTitle = cell.text
            lastRareHitXP = cell.rarity.xpPoints
            withAnimation(AppTheme.Motion.snappy) {
                showRareHitToast = true
            }
            UINotificationFeedbackGenerator().notificationOccurred(.success)
        } else {
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        }
    }

    @discardableResult
    public func checkWinCondition(context: ModelContext) -> Bool {
        guard let game = activeGame else { return false }
        let size = game.gridSize
        let cells = game.sortedCells
        guard cells.count == size * size else { return save(context) }

        var won = false
        var lineType = ""

        // 1. Zeilen prüfen
        for row in 0..<size {
            let rowChecked = (0..<size).allSatisfy { col in
                cells[row * size + col].isChecked
            }
            if rowChecked {
                won = true
                lineType = "Reihe \(row + 1) komplett!"
                break
            }
        }

        // 2. Spalten prüfen
        if !won {
            for col in 0..<size {
                let colChecked = (0..<size).allSatisfy { row in
                    cells[row * size + col].isChecked
                }
                if colChecked {
                    won = true
                    lineType = "Spalte \(col + 1) komplett!"
                    break
                }
            }
        }

        // 3. Diagonale 1 (oben-links nach unten-rechts)
        if !won {
            let diag1Checked = (0..<size).allSatisfy { i in
                cells[i * size + i].isChecked
            }
            if diag1Checked {
                won = true
                lineType = "Diagonale komplett!"
            }
        }

        // 4. Diagonale 2 (oben-rechts nach unten-links)
        if !won {
            let diag2Checked = (0..<size).allSatisfy { i in
                cells[i * size + (size - 1 - i)].isChecked
            }
            if diag2Checked {
                won = true
                lineType = "Diagonale komplett!"
            }
        }

        let changed = game.isBingoAchieved != won
        if changed {
            game.isBingoAchieved = won
            game.completedAt = won ? Date() : nil
        }
        guard save(context) else { return false }
        if changed {
            winningLineType = won ? lineType : nil
            if won { UINotificationFeedbackGenerator().notificationOccurred(.success) }
            withAnimation(.spring(response: 0.4, dampingFraction: 0.7)) { showWinAnimation = won }
        }
        return true
    }

    @discardableResult
    func save(_ context: ModelContext) -> Bool {
        do {
            try context.save()
            return true
        } catch {
            context.rollback()
            errorMessage = error.localizedDescription
            return false
        }
    }
}
