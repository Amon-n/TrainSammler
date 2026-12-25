import Foundation
import SwiftData
import SwiftUI
import UniformTypeIdentifiers

public struct TrainSammlerBackup: Codable {
    public let schemaVersion: Int
    public let exportedAt: Date
    public let appVersion: String
    public let spottings: [SpottingBackupDTO]
    public let bingoGames: [BingoGameBackupDTO]
    public let customCovers: [CustomCoverBackupDTO]?

    public init(
        schemaVersion: Int,
        exportedAt: Date,
        appVersion: String,
        spottings: [SpottingBackupDTO],
        bingoGames: [BingoGameBackupDTO],
        customCovers: [CustomCoverBackupDTO]? = nil
    ) {
        self.schemaVersion = schemaVersion
        self.exportedAt = exportedAt
        self.appVersion = appVersion
        self.spottings = spottings
        self.bingoGames = bingoGames
        self.customCovers = customCovers
    }
}

public struct SpottingBackupDTO: Codable {
    public let id: UUID
    public let spottedAt: Date
    public let tzNumber: String?
    public let latitude: Double?
    public let longitude: Double?
    public let stationOrLocationName: String?
    public let notes: String?
    public let trainSeriesCode: String?
    public let trainCatalogID: String?
    public let photoBase64: String?
    public let isPendingIdentification: Bool?

    public init(
        id: UUID,
        spottedAt: Date,
        tzNumber: String?,
        latitude: Double?,
        longitude: Double?,
        stationOrLocationName: String?,
        notes: String?,
        trainSeriesCode: String?,
        trainCatalogID: String? = nil,
        photoBase64: String?,
        isPendingIdentification: Bool? = nil
    ) {
        self.id = id
        self.spottedAt = spottedAt
        self.tzNumber = tzNumber
        self.latitude = latitude
        self.longitude = longitude
        self.stationOrLocationName = stationOrLocationName
        self.notes = notes
        self.trainSeriesCode = trainSeriesCode
        self.trainCatalogID = trainCatalogID
        self.photoBase64 = photoBase64
        self.isPendingIdentification = isPendingIdentification
    }
}

public struct CustomCoverBackupDTO: Codable, Equatable {
    public let trainCatalogID: String
    public let trainSeriesCode: String
    public let spottingID: UUID

    public init(trainCatalogID: String, trainSeriesCode: String, spottingID: UUID) {
        self.trainCatalogID = trainCatalogID
        self.trainSeriesCode = trainSeriesCode
        self.spottingID = spottingID
    }
}

public struct BingoGameBackupDTO: Codable {
    public let id: UUID
    public let startedAt: Date
    public let completedAt: Date?
    public let gridSize: Int
    public let travelTitle: String?
    public let isBingoAchieved: Bool
    public let cells: [BingoCellBackupDTO]
}

public struct BingoCellBackupDTO: Codable {
    public let id: UUID
    public let text: String
    public let iconName: String
    public let rarityRaw: String
    public let isChecked: Bool
    public let isJoker: Bool
    public let positionIndex: Int
    public let likelihoodPercent: Int
    public let catalogID: String?
    public let rule: String?
    public let category: String
}

public struct BackupFileDocument: FileDocument {
    public static var readableContentTypes: [UTType] { [.json] }

    public var data: Data

    public init(data: Data = Data()) {
        self.data = data
    }

    public init(configuration: ReadConfiguration) throws {
        self.data = configuration.file.regularFileContents ?? Data()
    }

    public func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}

@MainActor
public enum BackupService {
    public static let currentSchemaVersion = 2

    public struct ImportSummary {
        public let importedSpottings: Int
        public let importedBingos: Int
        public let restoredCustomCovers: Int

        public init(
            importedSpottings: Int,
            importedBingos: Int,
            restoredCustomCovers: Int = 0
        ) {
            self.importedSpottings = importedSpottings
            self.importedBingos = importedBingos
            self.restoredCustomCovers = restoredCustomCovers
        }
    }

    public static func createBackupData(
        spottings: [SpottedTrain],
        archivedBingos: [BingoGame],
        trains: [TrainModel] = []
    ) throws -> Data {
        let appVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "2.1"

        let spottingDTOs = spottings.map { spot in
            SpottingBackupDTO(
                id: spot.id,
                spottedAt: spot.spottedAt,
                tzNumber: spot.tzNumber,
                latitude: spot.latitude,
                longitude: spot.longitude,
                stationOrLocationName: spot.stationOrLocationName,
                notes: spot.notes,
                trainSeriesCode: spot.trainModel?.seriesCode,
                trainCatalogID: spot.trainModel?.resolvedCatalogID,
                photoBase64: spot.photoData?.base64EncodedString(),
                isPendingIdentification: spot.isPendingIdentification
            )
        }

        let bingoDTOs = archivedBingos.map { game in
            BingoGameBackupDTO(
                id: game.id,
                startedAt: game.startedAt,
                completedAt: game.completedAt,
                gridSize: game.gridSize,
                travelTitle: game.travelTitle,
                isBingoAchieved: game.isBingoAchieved,
                cells: game.sortedCells.map { cell in
                    BingoCellBackupDTO(
                        id: cell.id,
                        text: cell.text,
                        iconName: cell.iconName,
                        rarityRaw: cell.rarityRaw,
                        isChecked: cell.isChecked,
                        isJoker: cell.isJoker,
                        positionIndex: cell.positionIndex,
                        likelihoodPercent: cell.likelihoodPercent,
                        catalogID: cell.catalogID,
                        rule: cell.rule,
                        category: cell.category
                    )
                }
            )
        }

        let coverSourceTrains: [TrainModel]
        if !trains.isEmpty {
            coverSourceTrains = trains
        } else {
            var seenTrainIDs = Set<UUID>()
            coverSourceTrains = spottings.compactMap { spot in
                guard let train = spot.trainModel, seenTrainIDs.insert(train.id).inserted else { return nil }
                return train
            }
        }

        let coverDTOs = coverSourceTrains.compactMap { train -> CustomCoverBackupDTO? in
            guard let cover = train.customCoverSpotting else { return nil }
            return CustomCoverBackupDTO(
                trainCatalogID: train.resolvedCatalogID,
                trainSeriesCode: train.seriesCode,
                spottingID: cover.id
            )
        }

        let backup = TrainSammlerBackup(
            schemaVersion: currentSchemaVersion,
            exportedAt: Date(),
            appVersion: appVersion,
            spottings: spottingDTOs,
            bingoGames: bingoDTOs,
            customCovers: coverDTOs.isEmpty ? nil : coverDTOs
        )

        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        return try encoder.encode(backup)
    }

    public static func importBackup(
        from data: Data,
        context: ModelContext
    ) throws -> ImportSummary {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        let backup = try decoder.decode(TrainSammlerBackup.self, from: data)

        guard backup.schemaVersion == 1 || backup.schemaVersion == 2 else {
            throw LocalizedErrorMessage("Diese Backup-Version wird noch nicht unterstützt.")
        }
        for game in backup.bingoGames {
            guard (3...5).contains(game.gridSize),
                  game.cells.count == game.gridSize * game.gridSize,
                  game.cells.allSatisfy({ (0..<(game.gridSize * game.gridSize)).contains($0.positionIndex) }),
                  Set(game.cells.map(\.positionIndex)).count == game.cells.count else {
                throw LocalizedErrorMessage("Eine Bingo-Karte in der Datei hat ein ungültiges Raster.")
            }
        }

        // Ein fehlgeschlagener Import darf niemals teilweise eingefügte Zeilen per Autosave hinterlassen.
        let importContext = ModelContext(context.container)
        importContext.autosaveEnabled = false

        let existingTrains = try importContext.fetch(FetchDescriptor<TrainModel>())
        var trainsByCatalogID = Dictionary(
            existingTrains.map { ($0.resolvedCatalogID, $0) },
            uniquingKeysWith: { first, _ in first }
        )
        var trainsBySeries = Dictionary(
            existingTrains.map { ($0.seriesCode, $0) },
            uniquingKeysWith: { first, _ in first }
        )

        func getOrCreateLegacy423430() -> TrainModel {
            let legacyID = TrainCatalogData.legacy423430CatalogID
            if let existing = trainsByCatalogID[legacyID] {
                return existing
            }
            if let existingBySeries = trainsBySeries["BR 423 / 430"] {
                existingBySeries.catalogID = legacyID
                existingBySeries.isLegacyEntry = true
                existingBySeries.category = .sBahn
                trainsByCatalogID[legacyID] = existingBySeries
                return existingBySeries
            }
            let legacy = TrainModel(
                seriesCode: "BR 423 / 430",
                commercialName: "S-Bahn Triebzug (Altbestand)",
                designation: "BR 423 oder BR 430 – bitte zuordnen",
                rarity: .common,
                category: .sBahn,
                overviewDescription: "Altbestand-Eintrag aus einer früheren Version. Öffne deine Sichtungen, um sie eindeutig der Baureihe 423 oder 430 zuzuordnen.",
                assetName: "s_bahn_br423",
                maxSpeedKmH: 140,
                catalogID: legacyID,
                isLegacyEntry: true
            )
            importContext.insert(legacy)
            trainsByCatalogID[legacyID] = legacy
            trainsBySeries[legacy.seriesCode] = legacy
            return legacy
        }

        func resolveTrain(catalogID: String?, seriesCode: String?, createLegacyIfNeeded: Bool = true) -> TrainModel? {
            if catalogID == nil && seriesCode == nil {
                return nil
            }
            if let catalogID, !catalogID.isEmpty {
                if catalogID == TrainCatalogData.legacy423430CatalogID {
                    return createLegacyIfNeeded ? getOrCreateLegacy423430() : trainsByCatalogID[catalogID]
                }
                if let matched = trainsByCatalogID[catalogID] {
                    return matched
                }
            }
            if let seriesCode, !seriesCode.isEmpty {
                if seriesCode == "BR 423 / 430" {
                    return createLegacyIfNeeded
                        ? getOrCreateLegacy423430()
                        : (trainsByCatalogID[TrainCatalogData.legacy423430CatalogID] ?? trainsBySeries[seriesCode])
                }
                if let matched = trainsBySeries[seriesCode] {
                    return matched
                }
                if let mappedID = TrainCatalogData.legacySeriesCodeToCatalogID[seriesCode],
                   let matched = trainsByCatalogID[mappedID] {
                    return matched
                }
            }
            return nil
        }

        let existingSpottings = try importContext.fetch(FetchDescriptor<SpottedTrain>())
        var spottingsByID = Dictionary(
            existingSpottings.map { ($0.id, $0) },
            uniquingKeysWith: { first, _ in first }
        )

        let existingBingos = try importContext.fetch(FetchDescriptor<BingoGame>())
        var existingBingoIDs = Set(existingBingos.map(\.id))

        var importedSpottings = 0
        for dto in backup.spottings where spottingsByID[dto.id] == nil {
            let decodedPhoto: Data?
            if let rawBase64 = dto.photoBase64 {
                let trimmed = rawBase64.trimmingCharacters(in: .whitespacesAndNewlines)
                if trimmed.isEmpty {
                    decodedPhoto = nil
                } else if let data = Data(base64Encoded: trimmed), !data.isEmpty {
                    decodedPhoto = data
                } else {
                    throw LocalizedErrorMessage("Ein Foto im Backup konnte nicht gelesen werden.")
                }
            } else {
                decodedPhoto = nil
            }

            let validCoords: (lat: Double, lon: Double)? = {
                guard let lat = dto.latitude, let lon = dto.longitude,
                      lat.isFinite, lon.isFinite,
                      (-90.0...90.0).contains(lat), (-180.0...180.0).contains(lon) else {
                    return nil
                }
                return (lat, lon)
            }()

            let resolvedModel = resolveTrain(catalogID: dto.trainCatalogID, seriesCode: dto.trainSeriesCode)
            let isPending: Bool
            if resolvedModel != nil {
                isPending = false
            } else if backup.schemaVersion == 1 {
                // v1-Backups aus v2.0 enthielten keine „später bestimmen“-Sichtungen; historische 50 XP erhalten.
                isPending = false
            } else {
                isPending = dto.isPendingIdentification ?? true
            }

            let spot = SpottedTrain(
                id: dto.id,
                spottedAt: dto.spottedAt,
                tzNumber: dto.tzNumber,
                latitude: validCoords?.lat,
                longitude: validCoords?.lon,
                stationOrLocationName: dto.stationOrLocationName,
                photoData: decodedPhoto,
                notes: dto.notes,
                trainModel: resolvedModel,
                isPendingIdentification: isPending
            )
            importContext.insert(spot)
            spottingsByID[dto.id] = spot
            importedSpottings += 1
        }

        var restoredCustomCovers = 0
        for coverDTO in backup.customCovers ?? [] {
            guard let train = resolveTrain(
                catalogID: coverDTO.trainCatalogID,
                seriesCode: coverDTO.trainSeriesCode,
                createLegacyIfNeeded: false
            ),
                  let spot = spottingsByID[coverDTO.spottingID],
                  spot.trainModel?.id == train.id,
                  spot.photoData != nil else {
                continue
            }
            if train.customCoverSpottingID != spot.id {
                train.customCoverSpottingID = spot.id
                restoredCustomCovers += 1
            }
        }

        var importedBingos = 0
        for dto in backup.bingoGames where !existingBingoIDs.contains(dto.id) {
            let cells = dto.cells.map { cellDTO in
                BingoCell(
                    id: cellDTO.id,
                    text: cellDTO.text,
                    iconName: cellDTO.iconName,
                    rarityRaw: cellDTO.rarityRaw,
                    isChecked: cellDTO.isChecked,
                    isJoker: cellDTO.isJoker,
                    positionIndex: cellDTO.positionIndex,
                    likelihoodPercent: cellDTO.likelihoodPercent,
                    category: cellDTO.category,
                    catalogID: cellDTO.catalogID,
                    rule: cellDTO.rule
                )
            }

            let game = BingoGame(
                id: dto.id,
                startedAt: dto.startedAt,
                completedAt: dto.completedAt ?? dto.startedAt,
                gridSize: dto.gridSize,
                travelTitle: dto.travelTitle,
                isBingoAchieved: dto.isBingoAchieved,
                isArchived: true,
                cells: cells
            )
            importContext.insert(game)
            existingBingoIDs.insert(dto.id)
            importedBingos += 1
        }

        try importContext.save()
        return ImportSummary(
            importedSpottings: importedSpottings,
            importedBingos: importedBingos,
            restoredCustomCovers: restoredCustomCovers
        )
    }
}

private struct LocalizedErrorMessage: LocalizedError {
    let errorDescription: String?
    init(_ message: String) { errorDescription = message }
}
