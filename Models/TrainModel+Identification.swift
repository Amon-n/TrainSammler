import Foundation

extension TrainModel {
    /// Bereinigter Anzeigename ohne doppelte Baureihennummer (reine Darstellungsebene, keine Persistenzänderung).
    /// Relevante Modellunterschiede wie „ICE 4 XXL (13-Teiler)“, „ICE 4 (7-Teiler)“ oder IC2-Varianten bleiben erhalten.
    public var displayTitle: String {
        switch resolvedCatalogID {
        case "s_bahn_br423", "s_bahn_br430":
            return "S-Bahn Triebzug"
        case "br_628":
            return "Dieseltriebwagen"
        default:
            break
        }

        let cleaned = commercialName.replacingOccurrences(
            of: #"\s*\(BR\s+[^)]+\)$"#,
            with: "",
            options: .regularExpression
        ).trimmingCharacters(in: .whitespaces)

        return cleaned.isEmpty ? commercialName : cleaned
    }

    /// Globaler Katalog aller kuratierten Fotos mit Bildrechten & Merkmalen (delegiert an `TrainCatalogData`).
    public static var photoCatalog: [String: TrainPhotoDetail] {
        TrainCatalogData.photoCatalog
    }

    /// Alle kuratierten Fotos für diesen Zug mit charakteristischen Merkmalen und Lizenzdaten.
    public var galleryPhotos: [TrainPhotoDetail] {
        let catalog = TrainCatalogData.photoCatalog

        if isLegacyEntry || resolvedCatalogID == TrainCatalogData.legacy423430CatalogID {
            let legacyPhotos = [
                catalog["s_bahn_br423"],
                catalog["s_bahn_br430_rheinmain"],
                catalog["et_423_interior"]
            ].compactMap { $0 }
            if !legacyPhotos.isEmpty {
                return legacyPhotos
            }
        }

        if let entry = catalogEntry {
            let photos = entry.galleryAssetNames.compactMap { catalog[$0] }
            if !photos.isEmpty {
                return photos
            }
        }

        if let primary = catalog[assetName] {
            return [primary]
        }

        return [
            TrainPhotoDetail(
                assetName: assetName,
                label: "Hauptansicht",
                characteristicDescription: commercialName,
                photographer: "Wikimedia Commons",
                license: "CC BY-SA 4.0"
            )
        ]
    }

    /// Abwärtskompatibilität: Liste aller Bildasset-Namen.
    public var galleryImageNames: [String] {
        galleryPhotos.map(\.assetName)
    }

    /// Spotter-Guide: Visuelle Erkennungsmerkmale zum Identifizieren am Bahnsteig.
    public var spotterFeatures: [SpotterFeature] {
        if isLegacyEntry || resolvedCatalogID == TrainCatalogData.legacy423430CatalogID {
            return [
                SpotterFeature(
                    icon: "exclamationmark.triangle.fill",
                    title: "Altbestand BR 423 / 430",
                    description: "Dieser Eintrag stammt aus einer früheren Version. Die BR 423 und BR 430 werden jetzt getrennt geführt."
                ),
                SpotterFeature(
                    icon: "checkmark.circle.fill",
                    title: "Einfach eindeutig zuordnen",
                    description: "Öffne deine Sichtung und wähle BR 423 (z. B. München, Köln) oder BR 430 (Stuttgart, Rhein-Main mit modernerer LED-Front)."
                )
            ]
        }

        if let entry = catalogEntry, !entry.spotterFeatures.isEmpty {
            return entry.spotterFeatures
        }

        return [
            SpotterFeature(
                icon: "tag.fill",
                title: "Baureihe & Anschrift",
                description: "Die Baureihennummer (\(seriesCode)) findest du seitlich an den Endwagen angeschrieben."
            ),
            SpotterFeature(
                icon: "speedometer",
                title: "Höchstgeschwindigkeit",
                description: "Ausgelegt für bis zu \(maxSpeedKmH ?? 160) km/h im planmäßigen Streckendienst."
            )
        ]
    }
}
