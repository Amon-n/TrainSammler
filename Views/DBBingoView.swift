import SwiftUI
import SwiftData

public struct DBBingoView: View {
    @Environment(\.modelContext) private var modelContext
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var viewModel = BingoViewModel()
    @State private var showingEditTitleSheet = false
    @State private var showingHistorySheet = false
    @State private var showDiscardOnSwitchAlert = false
    @State private var pendingGridSize: Int?
    @State private var pendingDifficulty: BingoDifficultyMode?
    @State private var tempTitle = ""
    @FocusState private var isTitleFocused: Bool

    private var onOpenLogbook: (() -> Void)?

    public init(onOpenLogbook: (() -> Void)? = nil) {
        self.onOpenLogbook = onOpenLogbook
    }

    private var gridSizeBinding: Binding<Int> {
        Binding(
            get: { viewModel.selectedGridSize },
            set: { newSize in
                guard newSize != viewModel.selectedGridSize else { return }
                if (viewModel.activeGame?.checkedIncidentsCount ?? 0) > 0 {
                    pendingGridSize = newSize
                    pendingDifficulty = nil
                    showDiscardOnSwitchAlert = true
                } else {
                    withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                        _ = viewModel.startNewGame(context: modelContext, size: newSize, title: viewModel.tripName)
                    }
                }
            }
        )
    }

    private var difficultyBinding: Binding<BingoDifficultyMode> {
        Binding(
            get: { viewModel.difficultyMode },
            set: { newMode in
                guard newMode != viewModel.difficultyMode else { return }
                if (viewModel.activeGame?.checkedIncidentsCount ?? 0) > 0 {
                    pendingDifficulty = newMode
                    pendingGridSize = nil
                    showDiscardOnSwitchAlert = true
                } else {
                    withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                        _ = viewModel.startNewGame(context: modelContext, size: viewModel.selectedGridSize, title: viewModel.tripName, mode: newMode)
                    }
                }
            }
        )
    }

    public var body: some View {
        NavigationStack {
            ZStack {
                AppTheme.canvas
                    .ignoresSafeArea()

                ScrollView {
                    VStack(spacing: AppTheme.Spacing.md) {
                        // 1. Ruhiger Reise-Header, Goal-Gradient-Fortschritt & Raster-Auswahl
                        headerControlCard

                        // 2. Das Bingo-Spielfeld mit hervorgehobenen Gewinnlinien
                        if let game = viewModel.activeGame {
                            bingoGrid(game: game)
                        } else {
                            Button("Brett laden") { viewModel.loadOrCreateGame(context: modelContext) }
                                .padding(.vertical, 40)
                        }

                        // 3. Abschluss-Bereich (Option A1: Speichern nur auf Wunsch)
                        finishTripButton
                    }
                    .padding(.horizontal, AppTheme.Spacing.md)
                    .padding(.vertical, AppTheme.Spacing.sm)
                }
                .scrollDismissesKeyboard(.interactively)

                // 4. Bingo-Gewinn-Overlay
                if viewModel.showWinAnimation {
                    bingoWinOverlay
                }
            }
            .navigationTitle("DB-Bingo")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button {
                        openLogbook()
                    } label: {
                        Label("Logbuch", systemImage: "clock.arrow.circlepath")
                    }
                }

                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        if let game = viewModel.activeGame {
                            ShareLink(
                                item: LazyBingoShareCard(game: game),
                                subject: Text("Mein DB-Bingo Zwischenstand"),
                                message: Text(shareText(for: game)),
                                preview: SharePreview("DB-Bingo Karte")
                            ) {
                                Label("Als Bild-Karte teilen", systemImage: "square.and.arrow.up")
                            }
                        }

                        Button {
                            tempTitle = viewModel.activeGame?.travelTitle ?? ""
                            showingEditTitleSheet = true
                        } label: {
                            Label("Reise umbenennen", systemImage: "pencil")
                        }

                        Picker("Modus", selection: difficultyBinding) {
                            ForEach(BingoDifficultyMode.allCases) { mode in
                                Label(
                                    mode.shortTitle,
                                    systemImage: mode == .realistic ? "checkmark.shield" : "sparkles"
                                )
                                .tag(mode)
                            }
                        }

                        Divider()

                        Button(role: .destructive) {
                            viewModel.showNewGameAlert = true
                        } label: {
                            Label("Brett neu mischen", systemImage: "arrow.clockwise")
                        }
                    } label: {
                        Image(systemName: "ellipsis.circle")
                    }
                    .accessibilityLabel("Weitere Optionen")
                }
            }
            .alert("Brett neu mischen?", isPresented: $viewModel.showNewGameAlert) {
                Button("Abbrechen", role: .cancel) {}
                Button("Neu mischen", role: .destructive) {
                    withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                        _ = viewModel.startNewGame(
                            context: modelContext,
                            size: viewModel.selectedGridSize,
                            title: viewModel.tripName
                        )
                    }
                }
            } message: {
                Text("Dein aktuelles Spielfeld wird frisch gemischt und nicht im Logbuch gespeichert.")
            }
            .alert("Runde ohne Speichern zurücksetzen?", isPresented: $viewModel.showDiscardRoundAlert) {
                Button("Abbrechen", role: .cancel) {}
                Button("Zurücksetzen", role: .destructive) {
                    withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                        viewModel.discardCurrentRound(context: modelContext)
                    }
                }
            } message: {
                Text("Alle markierten Felder dieser Fahrt werden zurückgesetzt, ohne einen Eintrag im Logbuch anzulegen.")
            }
            .alert("Laufende Runde verwerfen?", isPresented: $showDiscardOnSwitchAlert) {
                Button("Abbrechen", role: .cancel) {
                    pendingGridSize = nil
                    pendingDifficulty = nil
                }
                Button("Verwerfen & wechseln", role: .destructive) {
                    let targetMode = pendingDifficulty
                    let targetSize = pendingGridSize ?? viewModel.selectedGridSize
                    pendingGridSize = nil
                    pendingDifficulty = nil
                    withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                        _ = viewModel.startNewGame(
                            context: modelContext,
                            size: targetSize,
                            title: viewModel.tripName,
                            mode: targetMode
                        )
                    }
                }
            } message: {
                Text("Du hast bereits Treffer markiert. Beim Wechsel wird ein neues Brett erstellt, ohne die aktuelle Runde im Logbuch zu speichern.")
            }
            .sheet(isPresented: $showingEditTitleSheet) {
                editTitleSheet
            }
            .sheet(isPresented: $viewModel.showFinishTripSheet) {
                finishTripSheet
            }
            .sheet(isPresented: $showingHistorySheet) {
                BingoHistorySheet()
            }
            .overlay(alignment: .top) {
                if viewModel.showTripSavedToast {
                    tripSavedToast
                        .transition(.move(edge: .top).combined(with: .opacity))
                } else if viewModel.showRareHitToast {
                    rareHitToast
                        .transition(.move(edge: .top).combined(with: .opacity))
                }
            }
            .animation(reduceMotion ? nil : AppTheme.Motion.snappy, value: viewModel.showTripSavedToast)
            .animation(reduceMotion ? nil : AppTheme.Motion.snappy, value: viewModel.showRareHitToast)
            .task(id: viewModel.showTripSavedToast) {
                guard viewModel.showTripSavedToast else { return }
                try? await Task.sleep(for: .seconds(3.5))
                guard !Task.isCancelled else { return }
                withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                    viewModel.showTripSavedToast = false
                }
            }
            .task(id: viewModel.showRareHitToast) {
                guard viewModel.showRareHitToast else { return }
                try? await Task.sleep(for: .seconds(2.8))
                guard !Task.isCancelled else { return }
                withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                    viewModel.showRareHitToast = false
                }
            }
            .operationError($viewModel.errorMessage)
            .onAppear {
                viewModel.loadOrCreateGame(context: modelContext)
            }
        }
    }

    private func openLogbook() {
        if let onOpenLogbook {
            onOpenLogbook()
        } else {
            showingHistorySheet = true
        }
    }

    // MARK: - Share Text Helper
    private func shareText(for game: BingoGame) -> String {
        let checked = game.cells.filter { $0.isChecked && !$0.isJoker }
        let title = game.travelTitle ?? "Meine Zugfahrt"
        let status = game.isBingoAchieved
            ? "BINGO! (+\(game.earnedXP) XP)"
            : "\(checked.count)/\(game.cells.filter { !$0.isJoker }.count) Treffer (+\(game.earnedXP) XP)"

        var text = "DB-Bingo (\(title)): \(status)\n\n"
        if !checked.isEmpty {
            for c in checked.prefix(6) {
                text += "• \(c.text)\n"
            }
            if checked.count > 6 {
                text += "… und \(checked.count - 6) weitere\n"
            }
        }
        return text
    }

    // MARK: - 1. Ruhiger Reise-Header, Goal-Gradient-Fortschritt & Raster-Auswahl
    private var headerControlCard: some View {
        let game = viewModel.activeGame
        let size = game?.gridSize ?? viewModel.selectedGridSize
        let checkedCount = game?.checkedIncidentsCount ?? 0
        let totalCount = game?.cells.filter { !$0.isJoker }.count ?? (size * size)
        let earnedXP = game?.earnedXP ?? 0
        let isBingo = game?.isBingoAchieved == true
        let bestLine = game?.bestLineCheckedCount ?? 0
        let remaining = game?.remainingForBingo ?? size
        let progress = isBingo ? 1.0 : (size > 0 ? Double(bestLine) / Double(size) : 0.0)

        let statusText: String = {
            if isBingo {
                return "Bingo erreicht!"
            } else if remaining == 1 {
                return "Noch 1 Treffer!"
            } else {
                return "Reihe \(bestLine)/\(size) · \(checkedCount)/\(totalCount) Treffer"
            }
        }()

        return VStack(spacing: AppTheme.Spacing.sm) {
            HStack(alignment: .center, spacing: 10) {
                Button {
                    tempTitle = viewModel.activeGame?.travelTitle ?? ""
                    showingEditTitleSheet = true
                } label: {
                    VStack(alignment: .leading, spacing: 4) {
                        HStack(spacing: 6) {
                            Text(viewModel.activeGame?.travelTitle ?? "Aktuelle Zugfahrt")
                                .font(.headline)
                                .foregroundStyle(.primary)
                                .lineLimit(1)

                            Image(systemName: "pencil")
                                .font(.caption)
                                .foregroundStyle(.tertiary)

                            if isBingo {
                                Text("BINGO")
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 7)
                                    .padding(.vertical, 2)
                                    .background(AppTheme.successFill, in: Capsule())
                            }
                        }

                        HStack(spacing: 6) {
                            Text(viewModel.difficultyMode.shortTitle)
                                .font(.caption2.weight(.semibold))
                                .foregroundStyle(.secondary)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 2)
                                .background(AppTheme.surfaceElevated, in: Capsule())

                            Text(statusText)
                                .font(.caption.weight(remaining == 1 && !isBingo ? .semibold : .regular))
                                .foregroundStyle(isBingo ? AppTheme.success : (remaining == 1 ? AppTheme.brandText : .secondary))
                                .monospacedDigit()
                                .lineLimit(1)
                        }
                    }
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Fahrt umbenennen: \(viewModel.activeGame?.travelTitle ?? "Aktuelle Zugfahrt")")

                Spacer()

                if earnedXP > 0 {
                    XPBadgePill(xp: earnedXP)
                        .contentTransition(.numericText())
                }

                Button {
                    viewModel.showNewGameAlert = true
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(.secondary)
                        .frame(width: 32, height: 32)
                        .background(AppTheme.surfaceElevated, in: Circle())
                }
                .accessibilityLabel("Brett neu mischen")
            }

            RailwayProgressTrackView(
                progress: progress,
                tint: isBingo ? AppTheme.success : AppTheme.brand,
                accessibilityLabel: "Fortschritt bis zum Bingo"
            )

            Picker("Rastergröße", selection: gridSizeBinding) {
                Text("3×3").tag(3)
                Text("4×4").tag(4)
                Text("5×5").tag(5)
            }
            .pickerStyle(.segmented)
        }
        .appCard(padding: 14)
    }

    // MARK: - 2. Minimalistisches Bingo-Spielfeld
    private func bingoGrid(game: BingoGame) -> some View {
        let size = game.gridSize
        let spacing: CGFloat = size == 5 ? 6 : 8
        let columns = Array(repeating: GridItem(.flexible(), spacing: spacing), count: size)
        let winningIndices = game.winningCellIndices

        return LazyVGrid(columns: columns, spacing: spacing) {
            ForEach(game.sortedCells) { cell in
                BingoCellView(
                    cell: cell,
                    gridSize: size,
                    isWinningCell: winningIndices.contains(cell.positionIndex),
                    onTap: {
                        viewModel.toggleCell(cell, context: modelContext)
                    },
                    onReplace: {
                        withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                            viewModel.replaceSingleCell(cell, context: modelContext)
                        }
                    }
                )
            }
        }
        .appCard(radius: AppTheme.Radius.hero, padding: 10)
    }

    // MARK: - 3. Dezenter Abschluss-Bereich (Option A1: Speichern nur auf Wunsch)
    private var finishTripButton: some View {
        let checkedCount = viewModel.activeGame?.checkedIncidentsCount ?? 0
        let isBingo = viewModel.activeGame?.isBingoAchieved == true
        let xp = viewModel.activeGame?.earnedXP ?? 0
        let hasProgress = checkedCount > 0 || isBingo

        return Group {
            if hasProgress {
                VStack(spacing: 10) {
                    Button {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        tempTitle = viewModel.activeGame?.travelTitle ?? ""
                        viewModel.showFinishTripSheet = true
                    } label: {
                        HStack(spacing: 10) {
                            Image(systemName: isBingo ? "trophy.fill" : "flag.checkered")
                                .font(.subheadline.weight(.semibold))

                            Text("Fahrt im Logbuch speichern")

                            Spacer()

                            Text("+\(xp) XP")
                                .font(.caption.weight(.bold))
                                .monospacedDigit()
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(.white.opacity(0.22), in: Capsule())
                        }
                    }
                    .buttonStyle(PrimaryActionButtonStyle(tint: isBingo ? AppTheme.successFill : AppTheme.brand))

                    Button(role: .destructive) {
                        viewModel.showDiscardRoundAlert = true
                    } label: {
                        Label("Runde ohne Speichern zurücksetzen", systemImage: "arrow.counterclockwise")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(.secondary)
                            .padding(.vertical, 6)
                    }
                }
            } else {
                Text("Tippe erlebte Vorfälle an • Gedrückt halten für Details & Tausch • Speichern im Logbuch ist optional")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, AppTheme.Spacing.sm)
                    .padding(.vertical, 6)
            }
        }
    }

    // MARK: - 4. Gewinn-Overlay
    private var bingoWinOverlay: some View {
        ZStack {
            Color.black.opacity(0.45)
                .ignoresSafeArea()
                .onTapGesture {
                    withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                        viewModel.showWinAnimation = false
                    }
                }

            VStack(spacing: 18) {
                Image(systemName: "trophy.fill")
                    .font(.system(size: 38, weight: .bold))
                    .foregroundStyle(AppTheme.gold)
                    .frame(width: 76, height: 76)
                    .background(AppTheme.gold.opacity(0.14), in: Circle())
                    .overlay(
                        Circle()
                            .strokeBorder(AppTheme.gold.opacity(0.32), lineWidth: 1)
                    )

                VStack(spacing: 6) {
                    Text("Bingo!")
                        .font(.title.weight(.bold))
                        .foregroundStyle(.primary)

                    Text(viewModel.winningLineType ?? "Eine komplette Reihe geschafft!")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(.secondary)

                    if let xp = viewModel.activeGame?.earnedXP {
                        XPBadgePill(xp: xp)
                            .padding(.top, 2)
                    }
                }

                VStack(spacing: 10) {
                    Button {
                        withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                            viewModel.showWinAnimation = false
                        }
                        tempTitle = viewModel.activeGame?.travelTitle ?? ""
                        viewModel.showFinishTripSheet = true
                    } label: {
                        Text("Im Logbuch speichern")
                    }
                    .buttonStyle(PrimaryActionButtonStyle(tint: AppTheme.successFill))

                    HStack(spacing: 10) {
                        if let game = viewModel.activeGame {
                            ShareLink(
                                item: LazyBingoShareCard(game: game),
                                subject: Text("DB-Bingo gewonnen!"),
                                message: Text(shareText(for: game)),
                                preview: SharePreview("DB-Bingo Karte")
                            ) {
                                Label("Teilen", systemImage: "square.and.arrow.up")
                                    .font(.subheadline.weight(.medium))
                                    .foregroundStyle(AppTheme.brandText)
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 11)
                                    .background(AppTheme.brand.opacity(0.12), in: RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
                            }
                        }

                        Button {
                            withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                                viewModel.showWinAnimation = false
                            }
                        } label: {
                            Text("Weiterspielen")
                                .font(.subheadline.weight(.medium))
                                .foregroundStyle(.primary)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                                .background(AppTheme.surfaceElevated, in: RoundedRectangle(cornerRadius: AppTheme.Radius.tile, style: .continuous))
                        }
                    }

                    Button {
                        withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                            viewModel.showWinAnimation = false
                            viewModel.discardCurrentRound(context: modelContext)
                        }
                    } label: {
                        Text("Ohne Speichern neu starten")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 4)
                    }
                }
            }
            .padding(AppTheme.Spacing.xl)
            .background(
                RoundedRectangle(cornerRadius: AppTheme.Radius.modal, style: .continuous)
                    .fill(AppTheme.tileBackground)
                    .shadow(color: .black.opacity(0.18), radius: 20, y: 10)
            )
            .overlay(
                RoundedRectangle(cornerRadius: AppTheme.Radius.modal, style: .continuous)
                    .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
            )
            .padding(AppTheme.Spacing.xl)
        }
        .transition(.opacity.combined(with: .scale(scale: 0.94)))
    }

    // MARK: - Toasts
    private var tripSavedToast: some View {
        AppToastBanner(
            icon: "checkmark.circle.fill",
            tint: AppTheme.success,
            title: "Fahrt gespeichert",
            subtitle: "\(viewModel.lastSavedTripTitle) • +\(viewModel.lastSavedTripXP) XP",
            actionTitle: "Logbuch",
            onAction: {
                viewModel.showTripSavedToast = false
                openLogbook()
            }
        )
    }

    private var rareHitToast: some View {
        AppToastBanner(
            icon: "sparkles",
            tint: AppTheme.gold,
            title: "Seltener Treffer!",
            subtitle: "\(viewModel.lastRareHitTitle) • +\(viewModel.lastRareHitXP) XP",
            badge: "SELTEN"
        )
    }

    // MARK: - Sheet: Reise beenden & speichern
    private var finishTripSheet: some View {
        let game = viewModel.activeGame
        let checkedCount = game?.checkedIncidentsCount ?? 0
        let totalCount = game?.cells.filter { !$0.isJoker }.count ?? 9
        let xp = game?.earnedXP ?? 0
        let quickTitles = ["Pendelfahrt", "Fernverkehr (ICE)", "Heimfahrt", "Wochenendtrip", "Intercity"]

        return NavigationStack {
            Form {
                Section {
                    HStack(spacing: AppTheme.Spacing.sm) {
                        Image(systemName: game?.isBingoAchieved == true ? "trophy.fill" : "flag.checkered")
                            .font(.title3.weight(.semibold))
                            .foregroundStyle(game?.isBingoAchieved == true ? AppTheme.success : AppTheme.brandText)
                            .frame(width: 40, height: 40)
                            .background(
                                (game?.isBingoAchieved == true ? AppTheme.success : AppTheme.brand).opacity(0.12),
                                in: Circle()
                            )

                        VStack(alignment: .leading, spacing: 2) {
                            Text(game?.isBingoAchieved == true ? "Bingo erreicht!" : "Fahrt abschließen")
                                .font(.headline)
                            Text("\(checkedCount) von \(totalCount) Treffern • +\(xp) XP")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .monospacedDigit()
                        }
                    }
                    .padding(.vertical, 2)
                }

                Section(header: Text("Titel der Fahrt")) {
                    TextField("z. B. ICE nach Hamburg", text: $tempTitle)
                        .focused($isTitleFocused)
                        .submitLabel(.done)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: AppTheme.Spacing.xs) {
                            ForEach(quickTitles, id: \.self) { suggestion in
                                Button {
                                    tempTitle = suggestion
                                } label: {
                                    Text(suggestion)
                                        .font(.caption.weight(.medium))
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(
                                            tempTitle == suggestion
                                                ? AppTheme.brand
                                                : Color.secondary.opacity(0.12),
                                            in: Capsule()
                                        )
                                        .foregroundStyle(tempTitle == suggestion ? .white : .primary)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.vertical, 2)
                    }
                }

                Section {
                    Button {
                        completeAndSaveTrip()
                    } label: {
                        HStack {
                            Spacer()
                            Text("Im Logbuch speichern")
                                .fontWeight(.semibold)
                            Spacer()
                        }
                        .foregroundStyle(.white)
                    }
                    .listRowBackground(AppTheme.brand)

                    Button(role: .destructive) {
                        viewModel.showFinishTripSheet = false
                        withAnimation(reduceMotion ? nil : AppTheme.Motion.snappy) {
                            viewModel.discardCurrentRound(context: modelContext)
                        }
                    } label: {
                        HStack {
                            Spacer()
                            Text("Runde verwerfen (nicht speichern)")
                                .font(.subheadline)
                            Spacer()
                        }
                    }
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle("Reise beenden")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Abbrechen") {
                        viewModel.showFinishTripSheet = false
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Speichern") {
                        completeAndSaveTrip()
                    }
                    .fontWeight(.semibold)
                }
            }
        }
        .operationError($viewModel.errorMessage)
        .presentationDetents([.medium, .large])
    }

    private func completeAndSaveTrip() {
        if viewModel.finishCurrentTrip(context: modelContext, customTitle: tempTitle) != nil {
            viewModel.showFinishTripSheet = false
        }
    }

    // MARK: - Edit Title Sheet
    private var editTitleSheet: some View {
        NavigationStack {
            Form {
                Section(header: Text("Titel der Fahrt")) {
                    TextField("z. B. ICE nach Hamburg", text: $tempTitle)
                        .focused($isTitleFocused)
                        .submitLabel(.done)
                        .onSubmit {
                            saveTitle()
                        }
                }
            }
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle("Reise benennen")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button("Abbrechen") { showingEditTitleSheet = false }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Sichern") {
                        saveTitle()
                    }
                    .fontWeight(.semibold)
                }
            }
        }
        .operationError($viewModel.errorMessage)
        .presentationDetents([.height(220), .large])
    }

    private func saveTitle() {
        let trimmed = tempTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        viewModel.activeGame?.travelTitle = trimmed.isEmpty ? nil : trimmed
        guard viewModel.save(modelContext) else { return }
        viewModel.tripName = trimmed
        showingEditTitleSheet = false
    }
}

// MARK: - Minimalistische Bingo-Kachel (Keine abgeschnittenen Texte)
struct BingoCellView: View {
    let cell: BingoCell
    let gridSize: Int
    var isWinningCell: Bool = false
    let onTap: () -> Void
    var onReplace: (() -> Void)? = nil

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.colorScheme) private var colorScheme

    private var cellHeight: CGFloat {
        switch gridSize {
        case 3: return 102
        case 4: return 84
        case 5: return 72
        default: return 84
        }
    }

    private var textFont: Font {
        switch gridSize {
        case 3: return .footnote
        case 4: return .caption
        default: return .caption2
        }
    }

    /// Nur bei 3×3 ein dezentes semantisches Kategorie-Icon anzeigen;
    /// auf 4×4 und 5×5 erhalten die Feldtitel maximalen Raum (nur Joker zeigt Stern).
    private var showsCategoryIcon: Bool {
        cell.isJoker || gridSize == 3
    }

    private var iconSize: CGFloat {
        if cell.isJoker { return gridSize == 5 ? 16 : 19 }
        return 13
    }

    private var tileFill: Color {
        if isWinningCell {
            return AppTheme.successFill
        } else if cell.isJoker {
            return AppTheme.gold.opacity(colorScheme == .dark ? 0.20 : 0.14)
        } else if cell.isChecked {
            return AppTheme.brand.opacity(colorScheme == .dark ? 0.22 : 0.10)
        } else {
            return AppTheme.tileBackground
        }
    }

    private var tileBorderColor: Color {
        if isWinningCell {
            return AppTheme.successFill
        } else if cell.isJoker {
            return AppTheme.gold
        } else if cell.isChecked {
            return AppTheme.brandText
        } else if cell.rarity == .rare {
            return AppTheme.gold.opacity(0.45)
        } else {
            return AppTheme.borderSubtle
        }
    }

    private var tileBorderWidth: CGFloat {
        (cell.isChecked || cell.isJoker || isWinningCell) ? 1.6 : 1.0
    }

    private var textColor: Color {
        isWinningCell ? .white : .primary
    }

    private var iconColor: Color {
        if isWinningCell {
            return .white
        } else if cell.isJoker {
            return AppTheme.gold
        } else if cell.isChecked {
            return AppTheme.brandText
        } else if cell.rarity == .rare {
            return AppTheme.gold
        } else {
            return .secondary.opacity(0.75)
        }
    }

    var body: some View {
        Button(action: onTap) {
            ZStack {
                VStack(spacing: gridSize == 5 ? 2 : 5) {
                    if showsCategoryIcon {
                        Image(systemName: cell.isJoker ? "star.fill" : cell.iconName)
                            .font(.system(size: iconSize, weight: .semibold))
                            .foregroundStyle(iconColor)
                    }

                    Text(cell.text)
                        .font(textFont.weight(isWinningCell || cell.isChecked ? .semibold : .medium))
                        .multilineTextAlignment(.center)
                        .lineLimit(gridSize == 3 ? 3 : 4)
                        .minimumScaleFactor(gridSize == 5 ? 0.56 : 0.66)
                        .allowsTightening(true)
                        .foregroundStyle(textColor)
                        .fixedSize(horizontal: false, vertical: false)
                }
                .padding(.horizontal, gridSize == 5 ? 4 : 7)
                .padding(.top, cell.isChecked && !cell.isJoker ? (gridSize == 5 ? 10 : 12) : (gridSize == 5 ? 4 : 6))
                .padding(.bottom, gridSize == 5 ? 4 : 6)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .frame(height: cellHeight)

                if cell.isChecked && !cell.isJoker {
                    VStack {
                        HStack {
                            Spacer()
                            Image(systemName: "checkmark.circle.fill")
                                .font(.system(size: gridSize == 5 ? 10 : 12, weight: .bold))
                                .foregroundStyle(isWinningCell ? Color.white : AppTheme.brandText)
                                .padding(gridSize == 5 ? 4 : 6)
                        }
                        Spacer()
                    }
                } else if !cell.isChecked && cell.rarity == .rare {
                    VStack {
                        HStack {
                            Circle()
                                .fill(AppTheme.gold)
                                .frame(width: 5, height: 5)
                                .padding(gridSize == 5 ? 5 : 7)
                            Spacer()
                        }
                        Spacer()
                    }
                }
            }
            .background(
                RoundedRectangle(cornerRadius: gridSize == 5 ? 10 : AppTheme.Radius.tile, style: .continuous)
                    .fill(tileFill)
            )
            .overlay(
                RoundedRectangle(cornerRadius: gridSize == 5 ? 10 : AppTheme.Radius.tile, style: .continuous)
                    .strokeBorder(tileBorderColor, lineWidth: tileBorderWidth)
            )
            .animation(reduceMotion ? nil : .easeInOut(duration: 0.18), value: cell.isChecked)
            .animation(reduceMotion ? nil : .easeInOut(duration: 0.22), value: isWinningCell)
        }
        .buttonStyle(ScalePressButtonStyle())
        .dynamicTypeSize(...DynamicTypeSize.accessibility1)
        .accessibilityLabel(cell.isJoker ? "Freifeld" : "\(cell.text), \(cell.rarity.displayName)")
        .accessibilityValue(cell.isChecked ? "Abgehakt" : "Offen")
        .accessibilityIdentifier(cell.isJoker ? "bingo-joker" : "bingo-\(cell.rarity.rawValue)-\(cell.positionIndex)")
        .contextMenu {
            if !cell.isJoker {
                Section("\(cell.rarity.displayName) · \(cell.category)") {
                    Button {
                        onTap()
                    } label: {
                        Label(
                            cell.isChecked ? "Markierung aufheben" : "Abhaken · \(cell.rarity.displayName) · +\(cell.rarity.xpPoints) XP",
                            systemImage: cell.isChecked ? "xmark.circle" : "checkmark.circle"
                        )
                    }

                    if let onReplace {
                        Button {
                            onReplace()
                        } label: {
                            Label("Feld tauschen", systemImage: "arrow.triangle.2.circlepath")
                        }
                    }
                }
            }
        } preview: {
            if !cell.isJoker {
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        Label(cell.rarity.displayName, systemImage: cell.iconName)
                            .font(.caption.weight(.bold))
                            .foregroundStyle(cell.rarity.badgeColor)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(cell.rarity.badgeColor.opacity(0.14), in: Capsule())

                        Spacer()

                        XPBadgePill(xp: cell.rarity.xpPoints)
                    }

                    Text(cell.category)
                        .font(.caption2.weight(.semibold))
                        .foregroundStyle(.secondary)

                    Text(cell.text)
                        .font(.headline)
                        .foregroundStyle(.primary)

                    if let rule = cell.rule {
                        Text(rule)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }
                .padding(16)
                .frame(width: 280, alignment: .leading)
                .background(AppTheme.tileBackground)
            }
        }
    }
}
