import SwiftUI
import SwiftData

@MainActor
public struct StatsView: View {
    @Query private var allTrains: [TrainModel]
    @Query(sort: \SpottedTrain.spottedAt, order: .reverse) private var allSpottings: [SpottedTrain]
    @Query(sort: \BingoGame.startedAt, order: .reverse) private var allBingoGames: [BingoGame]
    @State private var showingSettings = false

    public init() {}

    private var stats: TrainStats {
        StatsCalculator.computeStats(
            allTrains: allTrains,
            allSpottings: allSpottings,
            bingoGames: allBingoGames
        )
    }

    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: AppTheme.Spacing.lg) {
                    // 1. Hero Score Banner mit Rang & Fortschritt
                    scoreHeroCard

                    // 2. Trophäen-Showcase: Seltenster Fund
                    if let rarest = stats.rarestSpot, let train = rarest.trainModel {
                        rarestCatchShowcase(spotted: rarest, train: train)
                    }

                    // 3. Sammlungsfortschritt Gesamt
                    overallProgressCard

                    // 4. DB-Bingo Bilanz
                    bingoOverviewCard

                    // 5. Meilensteine & Abzeichen
                    achievementsSection

                    // 6. Fortschritt nach Kategorien
                    categoryProgressSection

                    // 7. Seltenheits-Verteilung
                    rarityDistributionSection
                }
                .padding(.horizontal, AppTheme.Spacing.md)
                .padding(.vertical, AppTheme.Spacing.sm)
            }
            .navigationTitle("Spotter-Statistiken")
            .background(AppTheme.canvas)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        showingSettings = true
                    } label: {
                        Image(systemName: "gearshape.fill")
                            .foregroundStyle(.secondary)
                    }
                    .accessibilityLabel("Einstellungen öffnen")
                }
            }
            .sheet(isPresented: $showingSettings) {
                SettingsView()
            }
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
                    .font(.caption2.weight(.bold))
                    .monospacedDigit()
                    .foregroundStyle(.white.opacity(0.88))
                    .tracking(1)
            }

            VStack(spacing: 2) {
                Text("\(stats.totalScore)")
                    .font(.system(size: 48, weight: .heavy, design: .rounded))
                    .monospacedDigit()
                    .contentTransition(.numericText())
                    .foregroundStyle(.white)

                Text("BAHN-PUNKTE (XP)")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(.white.opacity(0.86))
                    .tracking(1.4)
            }
            .padding(.vertical, 2)

            if let nextRank = stats.userRank.nextRank, let missing = stats.pointsToNextRank {
                VStack(spacing: 6) {
                    AppProgressBar(
                        progress: stats.rankProgress,
                        tint: .white,
                        trackColor: .white.opacity(0.24),
                        height: 7
                    )

                    HStack {
                        Text("Nächster Rang: \(nextRank.rawValue)")
                        Spacer()
                        Text("noch \(missing) XP")
                            .monospacedDigit()
                    }
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(.white.opacity(0.9))
                }
            }

            Divider().overlay(.white.opacity(0.25))

            HStack {
                Label("\(stats.totalSpottings) Sichtungen", systemImage: "eye.fill")
                Spacer()
                Label("\(stats.uniqueTzCount) Tz", systemImage: "number.square.fill")
                Spacer()
                Label("\(stats.uniqueTrainsSpotted) / \(stats.totalTrainsInCatalog)", systemImage: "checkmark.seal.fill")
            }
            .font(.footnote.weight(.semibold))
            .monospacedDigit()
            .foregroundStyle(.white.opacity(0.95))
        }
        .padding(AppTheme.Spacing.lg)
        .background(AppTheme.brandHeroGradient)
        .clipShape(RoundedRectangle(cornerRadius: AppTheme.Radius.hero + 2, style: .continuous))
        .shadow(color: AppTheme.brand.opacity(0.24), radius: 12, y: 6)
    }

    private func rarestCatchShowcase(spotted: SpottedTrain, train: TrainModel) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                HStack(spacing: 6) {
                    Image(systemName: "trophy.fill")
                        .foregroundStyle(AppTheme.gold)
                    Text("SELTENSTER FUND")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(.secondary)
                        .tracking(0.8)
                }
                Spacer()
                RarityBadgeView(rarity: train.rarity, style: train.rarity == .legendary ? .glowing : .standard)
            }
            .padding(.horizontal, AppTheme.Spacing.md)
            .padding(.top, 14)
            .padding(.bottom, 10)

            ZStack(alignment: .bottomLeading) {
                if let photoData = spotted.photoData,
                   let uiImage = ImageCompressor.thumbnail(id: spotted.id, data: photoData, maxPixelSize: 800) ?? UIImage(data: photoData) {
                    Image(uiImage: uiImage)
                        .resizable()
                        .scaledToFill()
                        .frame(height: 150)
                        .frame(maxWidth: .infinity)
                        .clipped()

                    UserPhotoBadge(text: "Dein Foto")
                        .padding(10)
                } else {
                    TrainImageView(assetName: train.assetName)
                        .frame(height: 140)
                        .frame(maxWidth: .infinity)
                        .clipped()
                }
            }

            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Text("\(train.seriesCode) · \(train.commercialName)")
                        .font(.headline.weight(.bold))
                    Spacer()
                    if let tz = spotted.tzNumber {
                        Text("Tz \(tz)")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.secondary)
                    }
                }

                if let location = spotted.stationOrLocationName {
                    Label(location, systemImage: "location.fill")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            .padding(14)
        }
        .appCard(
            radius: AppTheme.Radius.hero,
            padding: 0,
            borderColor: train.rarity.color.opacity(0.38),
            lineWidth: 1.5
        )
    }

    private var overallProgressCard: some View {
        let isComplete = stats.remainingTrains == 0 && stats.totalTrainsInCatalog > 0
        return VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
            HStack {
                Text("Gesamt-Katalog")
                    .font(.headline)
                Spacer()
                Text(String(format: "%.1f %%", stats.completionPercentage))
                    .font(.headline.weight(.bold))
                    .monospacedDigit()
                    .foregroundStyle(isComplete ? AppTheme.success : AppTheme.brand)
            }

            AppProgressBar(
                progress: stats.completionPercentage / 100.0,
                tint: isComplete ? AppTheme.success : AppTheme.brand,
                height: 8
            )

            Text(
                isComplete
                    ? "Glückwunsch! Du hast alle Baureihen im Katalog entdeckt."
                    : "Entdecke noch \(stats.remainingTrains) Baureihen zur Vervollständigung."
            )
            .font(.caption)
            .foregroundStyle(.secondary)
            .monospacedDigit()
        }
        .appCard(radius: 18, padding: 18)
    }

    private var bingoOverviewCard: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
            HStack {
                Label("DB-Bingo Bilanz", systemImage: "checkerboard.rectangle")
                    .font(.headline)
                Spacer()
                XPBadgePill(xp: stats.bingoScore)
            }

            HStack(spacing: 10) {
                MetricTileView(
                    title: "Fahrten",
                    value: "\(stats.completedBingoTrips)",
                    systemImage: "flag.checkered",
                    tint: AppTheme.brand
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
        .appCard(radius: 18, padding: AppTheme.Spacing.md)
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
                trailing: "\(unlockedCount) / \(stats.achievements.count) erreicht"
            )
            .padding(.horizontal, 4)

            LazyVGrid(columns: [GridItem(.flexible(), spacing: AppTheme.Spacing.sm), GridItem(.flexible(), spacing: AppTheme.Spacing.sm)], spacing: AppTheme.Spacing.sm) {
                ForEach(stats.achievements) { achievement in
                    let isUnlocked = achievement.isUnlocked
                    let isNearest = achievement.id == nearestAchievementID
                    let iconTint = isUnlocked ? AppTheme.gold : AppTheme.brand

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
                                    .foregroundStyle(AppTheme.brand)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(AppTheme.brand.opacity(0.12), in: Capsule())
                            } else {
                                Text("\(min(achievement.currentValue, achievement.targetValue))/\(achievement.targetValue)")
                                    .font(.caption2.weight(.bold))
                                    .monospacedDigit()
                                    .foregroundStyle(.secondary)
                            }
                        }

                        Text(achievement.title)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.primary)
                            .lineLimit(1)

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
                        radius: 14,
                        padding: AppTheme.Spacing.sm,
                        borderColor: isUnlocked ? AppTheme.success.opacity(0.32) : (isNearest ? AppTheme.brand.opacity(0.3) : AppTheme.borderSubtle),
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
                        Label(cat.category.rawValue, systemImage: cat.category.icon)
                            .font(.subheadline.weight(.medium))
                        Spacer()
                        Text("\(cat.spottedCount) / \(cat.totalCount)")
                            .font(.caption.weight(.bold))
                            .monospacedDigit()
                            .foregroundStyle(isDone ? AppTheme.success : .secondary)
                    }

                    AppProgressBar(
                        progress: cat.percentage / 100.0,
                        tint: isDone ? AppTheme.success : AppTheme.brand,
                        height: 6
                    )
                }
                .appCard(radius: 14, padding: 14)
            }
        }
    }

    private var rarityDistributionSection: some View {
        VStack(alignment: .leading, spacing: AppTheme.Spacing.sm) {
            SectionHeaderView(title: "Seltenheits-Verteilung")
                .padding(.horizontal, 4)

            LazyVGrid(columns: [GridItem(.flexible(), spacing: AppTheme.Spacing.sm), GridItem(.flexible(), spacing: AppTheme.Spacing.sm)], spacing: AppTheme.Spacing.sm) {
                ForEach(stats.rarityCounts) { item in
                    VStack(alignment: .leading, spacing: AppTheme.Spacing.xs) {
                        HStack {
                            RarityBadgeView(rarity: item.rarity, style: .minimal)
                            Spacer()
                        }

                        Text("\(item.count)")
                            .font(.title.weight(.heavy))
                            .monospacedDigit()
                            .foregroundStyle(.primary)

                        Text("× gesichtet")
                            .font(.caption2.weight(.medium))
                            .foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .appCard(radius: 14, padding: 14)
                }
            }
        }
    }
}
