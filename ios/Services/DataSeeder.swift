import Foundation
import SwiftData

public struct DataSeeder {
    @MainActor
    public static func seedCatalogIfNeeded(context: ModelContext) throws {
        let catalog = try TrainCatalogData.requireValidCatalog()
        guard !catalog.trains.isEmpty else {
            throw CatalogLoadError.emptyCatalog(name: "TrainCatalog")
        }
        guard !catalog.trains.contains(where: { $0.catalogID == catalog.legacy423430CatalogID }) else {
            throw CatalogLoadError.legacyIDPresentInActiveTrains(id: catalog.legacy423430CatalogID)
        }

        let descriptor = FetchDescriptor<TrainModel>()
        do {
            var existingTrains = try context.fetch(descriptor)
            let entries = TrainCatalogData.entries
            let entriesByID = TrainCatalogData.entriesByID
            let legacy423430ID = TrainCatalogData.legacy423430CatalogID
            let legacyPlaceholder = TrainCatalogData.legacyPlaceholder

            if existingTrains.isEmpty {
                for entry in entries {
                    context.insert(makeModel(from: entry))
                }
                try context.save()
                return
            }

            var changesMade = false

            // 1. Altbestand aus Version 2.0 erkennen und migrieren (ohne Sichtungen zu verlieren oder falsch zuzuordnen).
            var existingActiveByCatalogID: [String: TrainModel] = [:]
            for train in existingTrains {
                // Bereits markierter Altbestand: löschen, falls keine Sichtungen mehr vorhanden sind.
                if train.isLegacyEntry || train.catalogID == legacy423430ID {
                    if train.spottings.isEmpty {
                        context.delete(train)
                        changesMade = true
                    } else {
                        if train.catalogID != legacy423430ID {
                            train.catalogID = legacy423430ID
                            changesMade = true
                        }
                        if !train.isLegacyEntry {
                            train.isLegacyEntry = true
                            changesMade = true
                        }
                        if train.category != .sBahn {
                            train.category = .sBahn
                            changesMade = true
                        }
                        if train.assetName == "et_423" {
                            train.assetName = "s_bahn_br423"
                            changesMade = true
                        }
                    }
                    continue
                }

                // Sonderfall "BR 423 / 430" aus v2.0 (catalogID noch leer).
                if train.catalogID.isEmpty && train.seriesCode == "BR 423 / 430" {
                    if train.spottings.isEmpty {
                        // Keine Sichtungen: in-place auf s_bahn_br423 umstellen; s_bahn_br430 wird in Schritt 2 ergänzt.
                        if let br423 = entriesByID["s_bahn_br423"] {
                            train.catalogID = br423.id
                            apply(entry: br423, to: train)
                            existingActiveByCatalogID[br423.id] = train
                            changesMade = true
                        }
                    } else {
                        // Vorhandene Sichtungen niemals willkürlich BR 423 oder BR 430 zuordnen!
                        train.catalogID = legacy423430ID
                        train.isLegacyEntry = true
                        train.category = .sBahn
                        train.commercialName = legacyPlaceholder.commercialName
                        train.designation = legacyPlaceholder.designation
                        train.overviewDescription = legacyPlaceholder.overviewDescription
                        train.assetName = legacyPlaceholder.assetName
                        train.maxSpeedKmH = legacyPlaceholder.maxSpeedKmH
                        changesMade = true
                    }
                    continue
                }

                // Übrige v2.0-Einträge per legacySeriesCodeToCatalogID auf stabile catalogID mappen.
                if train.catalogID.isEmpty {
                    if let mappedID = TrainCatalogData.legacySeriesCodeToCatalogID[train.seriesCode] {
                        train.catalogID = mappedID
                        changesMade = true
                    }
                }

                if !train.catalogID.isEmpty {
                    if let existing = existingActiveByCatalogID[train.catalogID] {
                        // Defensive Deduplizierung: Sichtungen zusammenführen, nur falls tatsächlich doppelte aktive catalogID vorliegen.
                        if !train.spottings.isEmpty {
                            for spot in train.spottings {
                                spot.trainModel = existing
                            }
                            if existing.customCoverSpottingID == nil, let coverID = train.customCoverSpottingID {
                                existing.customCoverSpottingID = coverID
                            }
                        }
                        context.delete(train)
                        changesMade = true
                    } else {
                        existingActiveByCatalogID[train.catalogID] = train
                    }
                }
            }

            // 2. Alle 50 aktiven Katalog-Einträge anlegen oder Metadaten synchronisieren.
            for entry in entries {
                if let existing = existingActiveByCatalogID[entry.id] {
                    if apply(entry: entry, to: existing) {
                        changesMade = true
                    }
                } else {
                    let newTrain = makeModel(from: entry)
                    context.insert(newTrain)
                    existingActiveByCatalogID[entry.id] = newTrain
                    changesMade = true
                }
            }

            if changesMade {
                existingTrains.removeAll()
                try context.save()
            }
        } catch {
            context.rollback()
            throw error
        }
    }

    private static func makeModel(from entry: TrainCatalogEntry) -> TrainModel {
        TrainModel(
            seriesCode: entry.seriesCode,
            commercialName: entry.commercialName,
            designation: entry.designation,
            rarity: entry.rarity,
            category: entry.category,
            overviewDescription: entry.overviewDescription,
            assetName: entry.assetName,
            maxSpeedKmH: entry.maxSpeedKmH,
            catalogID: entry.id,
            isLegacyEntry: false,
            customCoverSpottingID: nil
        )
    }

    @discardableResult
    private static func apply(entry: TrainCatalogEntry, to train: TrainModel) -> Bool {
        var changed = false

        if train.catalogID != entry.id {
            train.catalogID = entry.id
            changed = true
        }
        if train.isLegacyEntry {
            train.isLegacyEntry = false
            changed = true
        }
        if train.seriesCode != entry.seriesCode {
            train.seriesCode = entry.seriesCode
            changed = true
        }
        if train.commercialName != entry.commercialName {
            train.commercialName = entry.commercialName
            changed = true
        }
        if train.designation != entry.designation {
            train.designation = entry.designation
            changed = true
        }
        if train.rarity != entry.rarity {
            train.rarity = entry.rarity
            changed = true
        }
        if train.category != entry.category {
            train.category = entry.category
            changed = true
        }
        if train.overviewDescription != entry.overviewDescription {
            train.overviewDescription = entry.overviewDescription
            changed = true
        }
        if train.assetName != entry.assetName {
            train.assetName = entry.assetName
            changed = true
        }
        if train.maxSpeedKmH != entry.maxSpeedKmH {
            train.maxSpeedKmH = entry.maxSpeedKmH
            changed = true
        }
        return changed
    }
}
