import SwiftUI
import UniformTypeIdentifiers

public struct ShareableCardImage: Transferable {
    public let uiImage: UIImage

    public init(uiImage: UIImage) {
        self.uiImage = uiImage
    }

    public static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .png) { item in
            item.uiImage.pngData() ?? Data()
        }
    }
}

public struct BingoShareCellSnapshot: Identifiable, Sendable {
    public let id: UUID
    public let text: String
    public let iconName: String
    public let isChecked: Bool
    public let isJoker: Bool
    public let positionIndex: Int

    public init(
        id: UUID,
        text: String,
        iconName: String,
        isChecked: Bool,
        isJoker: Bool,
        positionIndex: Int
    ) {
        self.id = id
        self.text = text
        self.iconName = iconName
        self.isChecked = isChecked
        self.isJoker = isJoker
        self.positionIndex = positionIndex
    }
}

public struct BingoShareSnapshot: Sendable {
    public let gridSize: Int
    public let travelTitle: String?
    public let startedAt: Date
    public let isBingoAchieved: Bool
    public let checkedIncidentsCount: Int
    public let totalNonJokerCount: Int
    public let earnedXP: Int
    public let winningCellIndices: Set<Int>
    public let sortedCells: [BingoShareCellSnapshot]

    @MainActor
    public init(game: BingoGame) {
        let cells = game.sortedCells
        self.gridSize = game.gridSize
        self.travelTitle = game.travelTitle
        self.startedAt = game.startedAt
        self.isBingoAchieved = game.isBingoAchieved
        self.checkedIncidentsCount = game.checkedIncidentsCount
        self.totalNonJokerCount = cells.filter { !$0.isJoker }.count
        self.earnedXP = game.earnedXP
        self.winningCellIndices = game.winningCellIndices
        self.sortedCells = cells.map {
            BingoShareCellSnapshot(
                id: $0.id,
                text: $0.text,
                iconName: $0.iconName,
                isChecked: $0.isChecked,
                isJoker: $0.isJoker,
                positionIndex: $0.positionIndex
            )
        }
    }
}

public struct SpottingShareSnapshot: Sendable {
    public let seriesCode: String
    public let commercialName: String
    public let assetName: String?
    public let rarity: RarityTier?
    public let normalizedTz: String?
    public let stationOrLocationName: String?
    public let spottedAt: Date
    public let pointsEarned: Int
    public let photoData: Data?

    @MainActor
    public init(spot: SpottedTrain) {
        let train = spot.trainModel
        self.seriesCode = train?.seriesCode ?? "Zugsichtung"
        self.commercialName = train?.commercialName ?? "Deutsche Bahn / DACH"
        self.assetName = train?.assetName
        self.rarity = train?.rarity
        self.normalizedTz = SpottedTrain.normalizedTz(spot.tzNumber)
        self.stationOrLocationName = spot.stationOrLocationName
        self.spottedAt = spot.spottedAt
        self.pointsEarned = spot.pointsEarned
        self.photoData = spot.photoData
    }
}

public struct LazyBingoShareCard: Transferable, Sendable {
    public let snapshot: BingoShareSnapshot

    @MainActor
    public init(game: BingoGame) {
        self.snapshot = BingoShareSnapshot(game: game)
    }

    public static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .png) { item in
            let pngData: Data? = await MainActor.run {
                let view = BingoShareCardView(snapshot: item.snapshot)
                    .environment(\.colorScheme, .light)
                let renderer = ImageRenderer(content: view)
                renderer.scale = 3.0
                return renderer.uiImage?.pngData()
            }
            guard let pngData else {
                throw CocoaError(.fileWriteUnknown)
            }
            return pngData
        }
    }
}

public struct LazySpottingShareCard: Transferable, Sendable {
    public let snapshot: SpottingShareSnapshot

    @MainActor
    public init(spot: SpottedTrain) {
        self.snapshot = SpottingShareSnapshot(spot: spot)
    }

    public static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .png) { item in
            let pngData: Data? = await MainActor.run {
                let view = SpottingShareCardView(snapshot: item.snapshot)
                    .environment(\.colorScheme, .light)
                let renderer = ImageRenderer(content: view)
                renderer.scale = 3.0
                return renderer.uiImage?.pngData()
            }
            guard let pngData else {
                throw CocoaError(.fileWriteUnknown)
            }
            return pngData
        }
    }
}

public struct BingoShareCardView: View {
    public let snapshot: BingoShareSnapshot

    public init(snapshot: BingoShareSnapshot) {
        self.snapshot = snapshot
    }

    @MainActor
    public init(game: BingoGame) {
        self.snapshot = BingoShareSnapshot(game: game)
    }

    public var body: some View {
        let size = snapshot.gridSize
        let spacing: CGFloat = size == 5 ? 4 : 6
        let columns = Array(repeating: GridItem(.flexible(), spacing: spacing), count: size)
        let title = (snapshot.travelTitle?.isEmpty == false) ? snapshot.travelTitle! : "Meine Zugfahrt"
        let winningIndices = snapshot.winningCellIndices

        VStack(alignment: .leading, spacing: 14) {
            // Header
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 3) {
                    Text("TRAINSAMMLER · DB-BINGO")
                        .font(.system(size: 10, weight: .heavy))
                        .foregroundStyle(.secondary)
                        .tracking(1.0)

                    Text(title)
                        .font(.title3.weight(.bold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)

                    Text(snapshot.startedAt.formatted(date: .abbreviated, time: .shortened))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }

                Spacer()

                VStack(alignment: .trailing, spacing: 4) {
                    if snapshot.isBingoAchieved {
                        Label("BINGO!", systemImage: "trophy.fill")
                            .font(.caption2.weight(.heavy))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 4)
                            .background(AppTheme.successFill, in: Capsule())
                    }

                    Text("\(snapshot.checkedIncidentsCount)/\(snapshot.totalNonJokerCount) · +\(snapshot.earnedXP) XP")
                        .font(.caption2.weight(.bold))
                        .monospacedDigit()
                        .foregroundStyle(AppTheme.gold)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(AppTheme.gold.opacity(0.14), in: Capsule())
                }
            }

            // Kompaktes Bingo-Brett
            LazyVGrid(columns: columns, spacing: spacing) {
                ForEach(snapshot.sortedCells) { cell in
                    let isWinning = winningIndices.contains(cell.positionIndex)
                    VStack(spacing: 3) {
                        Image(systemName: cell.iconName)
                            .font(.system(size: size == 5 ? 10 : 12, weight: .semibold))
                            .foregroundStyle(cell.isChecked ? .white : AppTheme.brand)

                        Text(cell.isJoker ? "FREIFELD" : cell.text)
                            .font(.system(size: size == 5 ? 7.5 : (size == 4 ? 8.5 : 10), weight: cell.isChecked ? .semibold : .medium))
                            .multilineTextAlignment(.center)
                            .lineLimit(3)
                            .minimumScaleFactor(0.6)
                            .foregroundStyle(cell.isChecked ? .white : .primary)
                    }
                    .padding(4)
                    .frame(maxWidth: .infinity)
                    .frame(height: size == 5 ? 52 : (size == 4 ? 62 : 76))
                    .background(
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(
                                cell.isChecked
                                    ? (cell.isJoker ? AppTheme.goldFill : (isWinning ? AppTheme.successFill : AppTheme.brand))
                                    : Color(uiColor: .secondarySystemBackground)
                            )
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .strokeBorder(cell.isChecked ? Color.clear : AppTheme.borderSubtle, lineWidth: 1)
                    )
                }
            }
            .padding(8)
            .background(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .fill(Color(uiColor: .tertiarySystemBackground))
            )

            // Footer
            HStack {
                Label("TrainSammler für iPhone", systemImage: "tram.fill")
                    .font(.caption2.weight(.semibold))
                    .foregroundStyle(.secondary)
                Spacer()
                Text("\(size)×\(size) Karte")
                    .font(.caption2.weight(.medium))
                    .foregroundStyle(.tertiary)
            }
        }
        .padding(16)
        .frame(width: 360)
        .background(Color(uiColor: .systemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
        )
    }
}

public struct SpottingShareCardView: View {
    public let snapshot: SpottingShareSnapshot

    public init(snapshot: SpottingShareSnapshot) {
        self.snapshot = snapshot
    }

    @MainActor
    public init(spot: SpottedTrain) {
        self.snapshot = SpottingShareSnapshot(spot: spot)
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            // Zug-Foto oder Katalog-Bild
            ZStack(alignment: .topLeading) {
                Group {
                    if let data = snapshot.photoData, let uiImg = UIImage(data: data) {
                        Image(uiImage: uiImg)
                            .resizable()
                            .scaledToFill()
                    } else if let asset = snapshot.assetName, let catalogImg = UIImage(named: asset) {
                        Image(uiImage: catalogImg)
                            .resizable()
                            .scaledToFill()
                    } else {
                        ZStack {
                            Color.secondary.opacity(0.12)
                            Image(systemName: "tram.fill")
                                .font(.system(size: 48))
                                .foregroundStyle(AppTheme.brand)
                        }
                    }
                }
                .frame(width: 328, height: 190)
                .clipped()
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))

                if let rarity = snapshot.rarity {
                    RarityBadgeView(rarity: rarity, style: rarity == .legendary ? .glowing : .standard)
                        .padding(10)
                }
            }

            // Zug-Infos
            VStack(alignment: .leading, spacing: 6) {
                HStack(alignment: .firstTextBaseline) {
                    Text(snapshot.seriesCode)
                        .font(.title2.weight(.heavy))
                        .foregroundStyle(.primary)
                    Spacer()
                    if let normTz = snapshot.normalizedTz {
                        Text("Tz \(normTz)")
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(.secondary)
                    }
                }

                Text(snapshot.commercialName)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(.secondary)

                Divider()
                    .padding(.vertical, 4)

                HStack {
                    if let station = snapshot.stationOrLocationName {
                        Label(station, systemImage: "location.fill")
                            .lineLimit(1)
                    } else {
                        Label("Sichtung erfasst", systemImage: "checkmark.seal.fill")
                    }
                    Spacer()
                    Text(snapshot.spottedAt.formatted(date: .abbreviated, time: .shortened))
                }
                .font(.caption)
                .foregroundStyle(.secondary)
            }

            HStack {
                Label("TrainSammler", systemImage: "tram.fill")
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(AppTheme.brand)
                Spacer()
                XPBadgePill(xp: snapshot.pointsEarned)
            }
        }
        .padding(16)
        .frame(width: 360)
        .background(Color(uiColor: .systemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(AppTheme.borderSubtle, lineWidth: 1)
        )
    }
}

@MainActor
public enum ShareCardRenderer {
    public static func renderBingoCard(game: BingoGame) -> ShareableCardImage? {
        let view = BingoShareCardView(game: game)
            .environment(\.colorScheme, .light)
        let renderer = ImageRenderer(content: view)
        renderer.scale = 3.0
        guard let image = renderer.uiImage else { return nil }
        return ShareableCardImage(uiImage: image)
    }

    public static func renderSpottingCard(spot: SpottedTrain) -> ShareableCardImage? {
        let view = SpottingShareCardView(spot: spot)
            .environment(\.colorScheme, .light)
        let renderer = ImageRenderer(content: view)
        renderer.scale = 3.0
        guard let image = renderer.uiImage else { return nil }
        return ShareableCardImage(uiImage: image)
    }
}
