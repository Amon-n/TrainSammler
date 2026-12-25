import SwiftUI
import SwiftData

@MainActor
public struct StatsView: View {
    @Query private var allTrains: [TrainModel]
    @Query(sort: \SpottedTrain.spottedAt, order: .reverse) private var allSpottings: [SpottedTrain]
    @Query(sort: \BingoGame.startedAt, order: .reverse) private var allBingoGames: [BingoGame]
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @State private var showingSettings = false

    public init() {}

    private var stats: TrainStats {
        StatsCalculator.computeStats(
            allTrains: allTrains,
            allSpottings: allSpottings,
            bingoGames: allBingoGames
        )
    }

    private var adaptiveTwoColumn: [GridItem] {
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
                VStack(spacing: AppTheme.Spacing.lg) {
                    // 1. Hero Score Card
                    scoreHeroCard

                    // 2. Dezenter Hinweis bei unbestimmten Sichtungen
                    if stats.unidentifiedSpottingCount > 0 {
                        unidentifiedNoticeBanner
                    }

                    // 3. Seltenster Fund Showcase
                    if let rarest = stats.rarestSpot, let train = rarest.trainModel {
                        rarestCatchShowcase(spotted: rarest, train: train)
                    }

                    // 4. Gesamt-Fortschritt mit B3 RailwayProgressTrackView
                    overallProgressCard

                    // 5. DB-Bingo Bilanz
                    bingoOverviewCard

                    // 6. Alle 14 Meilensteine
                    achievementsSection

                    // 7. Fortschritt nach allen 4 Kategorien (inkl. S-Bahn)
                    categoryProgressSection

                    // 8. Seltenheits-Verteilung
                    rarityDistributionSection
                }
                .padding(.horizontal, AppTheme.Spacing.md)
                .padding(.vertical, AppTheme.Spacing.sm)
            }
            .navigationTitle("Statistiken")
            .background(AppTheme.canvas)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        showingSettings = true
                    } label: {
                        Image(systemName: "gearshape")
                            .foregroundStyle(.primary)
                    }
                    .accessibilityLabel("Einstellungen öffnen")
                }
            }
            .sheet(isPresented: $showingSettings) {
                SettingsView()
            }
            #if DEBUG
            .onAppear {
                let args = ProcessInfo.processInfo.arguments
                if let idx = args.firstIndex(of: "-demoSheet"),
                   args.indices.contains(idx + 1),
                   args[idx + 1] == "settings" {
                    showingSettings = true
                }
            }
            #endif
        }
    }

    // MARK: - Components

    private var scoreHeroCard: some View {
        VStack(spacing: AppTheme.Spacing.sm) {
            HStack {
                Label(stats.userRank.rawValue, systemImage: stats.userRank.icon)
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 5)
                    .background(.white.opacity(0.18), in: Capsule())

                Spacer()

                Text("LEVEL \(stats.level)")
                    .font(AppTheme.Typography.technicalCaption.weight(.bold))
                    .foregroundStyle(.white.opacity(0.90))
            }

            VStack(spacing: 2) {
                Text("\(stats.totalScore)")
                    .font(.system(.largeTitle, design: .rounded).weight(.heavy))
                    .monospacedDigit()
                    .contentTransition(.numericText())
                    .foregroundStyle(.white)

                Text("BAHN-PUNKTE (XP)")
                    .font(AppTheme.Typography.technicalCaption)
                    .foregroundStyle(.white.opacity(0.86))
                    .tracking(1.0)
            }
            .padding(.vertical, 2)

            if let nextRank = stats.userRank.nextRank, let missing = stats.pointsToNextRank {
                VStack(spacing: 6) {
                    AppProgressBar(
                        progress: stats.rankProgress,
                        tint: .white,
                        trackColor: .white.opacity(0.24),
                        height: 6
                    )

                    HStack {
                        Text("Nächster Rang: \(nextRank.rawValue)")
                        Spacer()
                        Text("noch \(missing) XP")
                            .monospacedDigit()
                    }
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(.white.opacity(0.92))
                }
            }

            Divider().overlay(.white.opacity(0.22))

            HStack {
                Label("\(stats.totalSpottings)", systemImage: "eye.fill")
                    .accessibilityLabel("\(stats.totalSpottings) bestimmte Sichtungen")
                Spacer()
                Label("\(stats.uniqueTzCount) Tz", systemImage: "number.square.fill")
                Spacer()
                Label("\(stats.uniqueTrainsSpotted)/\(stats.totalTrainsInCatalog)", systemImage: "checkmark.circle.fill")
                    .accessibilityLabel("\(stats.uniqueTrainsSpotted) von \(stats.totalTrainsInCatalog) Baureihen entdeckt")
            }
            .font(AppTheme.Typography.technicalCaption.weight(.semibold))
            .foregroundStyle(.white.opacity(0.95))
        }
        .padding(AppTheme.Spacing.lg)
        .background(AppTheme.brandHeroGradient)
        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous))
        .shadow(color: AppTheme.brand.opacity(0.22), radius: 10, y: 5)
    }

    private var unidentifiedNoticeBanner: some View {
        let count = stats.unidentifiedSpottingCount
        return HStack(spacing: AppTheme.Spacing.sm) {
            Image(systemName: "clock.badge.questionmark")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(AppTheme.warning)

            VStack(alignment: .leading, spacing: 2) {
                Text(count == 1 ? "1 offene Sichtung im Logbuch" : "\(count) offene Sichtungen im Logbuch")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                Text("Unbestimmte Sichtungen geben 0 XP und zählen erst nach der Zuordnung.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
        }
        .appCard(
            radius: AppTheme.Radius.card,
            padding: AppTheme.Spacing.sm,
            borderColor: AppTheme.warning.opacity(0.38),
            lineWidth: 1
        )
    }

    private func rarestCatchShowcase(spotted: SpottedTrain, train: TrainModel) -> some View {
        let isLegendary = train.rarity == .legendary
        return VStack(alignment: .leading, spacing: 0) {
            HStack {
                HStack(spacing: 6) {
                    Image(systemName: "trophy.fill")
                        .foregroundStyle(AppTheme.gold)
                    Text("SELTENSTER FUND")
                        .font(AppTheme.Typography.technicalCaption.weight(.bold))
                        .foregroundStyle(.secondary)
                }
                Spacer()
                RarityBadgeView(rarity: train.rarity, style: isLegendary ? .glowing : .minimal)
            }
            .padding(.horizontal, AppTheme.Spacing.md)
            .padding(.top, 12)
            .padding(.bottom, 10)

            ZStack(alignment: .bottomLeading) {
                if let photoData = spotted.photoData,
                   let uiImage = ImageCompressor.thumbnail(id: spotted.id, data: photoData, maxPixelSize: 800) ?? UIImage(data: photoData) {
                    Image(uiImage: uiImage)
                        .resizable()
                        .scaledToFill()
                        .frame(height: 156)
                        .frame(maxWidth: .infinity)
                        .clipped()

                    UserPhotoBadge(text: "Dein Foto")
                        .padding(10)
                } else {
                    TrainImageView(assetName: train.assetName)
                        .frame(height: 150)
                        .frame(maxWidth: .infinity)
                        .clipped()
                }
            }

            VStack(alignment: .leading, spacing: 4) {
                HStack(alignment: .firstTextBaseline) {
                    Text(train.displayTitle)
                        .font(.headline.weight(.bold))
                    Spacer()
                    Text(train.seriesCode)
                        .font(AppTheme.Typography.seriesCode)
                        .foregroundStyle(.secondary)
                }

                HStack(spacing: 8) {
                    if let location = spotted.stationOrLocationName {
                        Label(location, systemImage: "mappin.and.ellipse")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                    Spacer()
                    if let tz = SpottedTrain.normalizedTz(spotted.tzNumber) {
                        Text("Tz \(tz)")
                            .font(AppTheme.Typography.technicalCaption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
            .padding(AppTheme.Spacing.sm)
        }
        .background(AppTheme.surface)
        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous))
        .overlay {
            if isLegendary {
                RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous)
                    .strokeBorder(AppTheme.legendaryBorderGradient, lineWidth: 1.8)
            } else {
                RoundedRectangle(cornerRadius: AppTheme.Radius.hero, style: .continuous)
                    .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
            }
        }
    }

    private var overallProgressCard: some View {
        let isComplete = stats.remainingTrains == 0 && stats.totalTrainsInCatalog > 0
        return VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
            HStack(alignment: .firstTextBaseline) {
                Text("Train-Dex Gesamt")
                    .font(.headline)
                Spacer()
                Text("\(stats.uniqueTrainsSpotted) von \(stats.totalTrainsInCatalog) · \(Int(stats.completionPercentage.rounded()))%")
                    .font(AppTheme.Typography.technicalCaption.weight(.bold))
                    .foregroundStyle(isComplete ? AppTheme.success : AppTheme.brandText)
            }

            RailwayProgressTrackView(
                progress: stats.completionPercentage / 100.0,
                tint: isComplete ? AppTheme.success : AppTheme.brand,
                accessibilityLabel: "Train-Dex Gesamtfortschritt",
                showMilestoneLabels: true
            )

            Text(
                isComplete
                    ? "Glückwunsch! Du hast alle Baureihen im Katalog entdeckt."
                    : "Noch \(stats.remainingTrains) \(stats.remainingTrains == 1 ? "Baureihe" : "Baureihen") bis 100%."
            )
            .font(.caption)
            .foregroundStyle(.secondary)
            .monospacedDigit()
            .padding(.top, 2)
        }
        .appCard(radius: AppTheme.Radius.card, padding: AppTheme.Spacing.md)
    }

    private var bingoOverviewCard: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
            HStack {
                Label("DB-Bingo Bilanz", systemImage: "checkerboard.rectangle")
                    .font(.headline)
                Spacer()
                XPBadgePill(xp: stats.bingoScore)
            }

            HStack(spacing: AppTheme.Spacing.xs) {
                MetricTileView(
                    title: "Fahrten",
                    value: "\(stats.completedBingoTrips)",
                    systemImage: "flag.checkered",
                    tint: AppTheme.brandText
                )
                MetricTileView(
                    title: "Bingos",
                    value: "\(stats.achievedBingos)",
                    systemImage: "trophy.fill",
                    tint: AppTheme.gold
                )
                MetricTileView(
                    title: "Vorfälle",
                    value: "\(stats.totalBingoIncidents)",
                    systemImage: "checkmark.seal.fill",
                    tint: AppTheme.success
                )
            }
        }
        .appCard(radius: AppTheme.Radius.card, padding: AppTheme.Spacing.md)
    }

    private var achievementsSection: some View {
        let unlockedCount = stats.achievements.filter(\.isUnlocked).count
        let nearestAchievementID = stats.achievements
            .filter { !$0.isUnlocked && $0.progress > 0 }
            .max(by: { $0.progress < $1.progress })?
            .id

        return VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
            SectionHeaderView(
                title: "Meilensteine",
                trailing: "\(unlockedCount)/\(stats.achievements.count) erreicht"
            )
            .padding(.horizontal, 4)

            LazyVGrid(columns: adaptiveTwoColumn, spacing: AppTheme.Spacing.sm) {
                ForEach(stats.achievements) { achievement in
                    let isUnlocked = achievement.isUnlocked
                    let isNearest = achievement.id == nearestAchievementID
                    let iconTint = isUnlocked ? AppTheme.gold : AppTheme.brandText

                    VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
                        HStack {
                            Image(systemName: achievement.icon)
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(isUnlocked ? .white : iconTint)
                                .frame(width: 30, height: 30)
                                .background(
                                    isUnlocked ? AppTheme.goldFill : iconTint.opacity(0.12),
                                    in: Circle()
                                )

                            Spacer()

                            if isUnlocked {
                                Image(systemName: "checkmark.seal.fill")
                                    .font(.subheadline)
                                    .foregroundStyle(AppTheme.success)
                            } else if isNearest {
                                Text("Fast da")
                                    .font(.caption2.weight(.bold))
                                    .foregroundStyle(AppTheme.brandText)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(AppTheme.brandText.opacity(0.12), in: Capsule())
                            } else {
                                Text("\(min(achievement.currentValue, achievement.targetValue))/\(achievement.targetValue)")
                                    .font(AppTheme.Typography.technicalCaption.weight(.bold))
                                    .foregroundStyle(.secondary)
                            }
                        }

                        Text(achievement.title)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.primary)
                            .lineLimit(2)

                        Text(achievement.description)
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                            .lineLimit(2)

                        AppProgressBar(
                            progress: achievement.progress,
                            tint: isUnlocked ? AppTheme.success : AppTheme.brand,
                            height: 5
                        )
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .appCard(
                        radius: AppTheme.Radius.card,
                        padding: AppTheme.Spacing.sm,
                        borderColor: isUnlocked ? AppTheme.success.opacity(0.32) : (isNearest ? AppTheme.brandText.opacity(0.38) : AppTheme.borderSubtle),
                        lineWidth: 1
                    )
                }
            }
        }
    }

    private var categoryProgressSection: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
            SectionHeaderView(title: "Fortschritt nach Kategorien")
                .padding(.horizontal, 4)

            ForEach(stats.categoryProgress) { cat in
                let isDone = cat.totalCount > 0 && cat.spottedCount == cat.totalCount
                VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
                    HStack {
                        Label(cat.category.displayName, systemImage: cat.category.icon)
                            .font(.subheadline.weight(.semibold))
                        Spacer()
                        Text("\(cat.spottedCount)/\(cat.totalCount)")
                            .font(AppTheme.Typography.technicalCaption.weight(.bold))
                            .foregroundStyle(isDone ? AppTheme.success : .secondary)
                    }

                    RailwayProgressTrackView(
                        progress: cat.percentage / 100.0,
                        tint: isDone ? AppTheme.success : AppTheme.brand,
                        accessibilityLabel: "Fortschritt \(cat.category.displayName)"
                    )
                }
                .appCard(radius: AppTheme.Radius.tile, padding: 14)
            }
        }
    }

    private var rarityDistributionSection: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
            SectionHeaderView(title: "Seltenheits-Verteilung")
                .padding(.horizontal, 4)

            LazyVGrid(columns: adaptiveTwoColumn, spacing: AppTheme.Spacing.sm) {
                ForEach(stats.rarityCounts) { item in
                    VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
                        RarityBadgeView(rarity: item.rarity, style: .minimal)

                        Text("\(item.count)")
                            .font(.title.weight(.bold))
                            .monospacedDigit()
                            .foregroundStyle(.primary)

                        Text("× gesichtet")
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .appCard(radius: AppTheme.Radius.tile, padding: 14)
                }
            }
        }
    }
}
