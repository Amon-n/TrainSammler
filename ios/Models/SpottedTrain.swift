import Foundation
import SwiftData
import CoreLocation

@Model
public final class SpottedTrain: Identifiable {
    public var id: UUID
    public var spottedAt: Date
    public var tzNumber: String?             // Triebzugnummer, z.B. "Tz 8012" oder "403 001"
    public var latitude: Double?
    public var longitude: Double?
    public var stationOrLocationName: String? // z.B. "Köln Hbf, Gleis 4"
    
    // Große Binärdaten wie Fotos extern speichern lassen
    @Attribute(.externalStorage)
    public var photoData: Data?
    
    public var notes: String?
    
    // Verknüpfung zum Zug-Modell (Katalog-Eintrag; nil = unbestimmte Sichtung oder Altbestand-Waise aus v2.0)
    public var trainModel: TrainModel?
    
    /// true = in v2.1 bewusst als „Erst fotografieren, später bestimmen“ erfasst (0 XP bis zur Zuordnung).
    /// false mit trainModel == nil = etwaige v2.0-Altbestand-Waise (behält ihre historischen 50 XP).
    public var isPendingIdentification: Bool = false
    
    public init(
        id: UUID = UUID(),
        spottedAt: Date = Date(),
        tzNumber: String? = nil,
        latitude: Double? = nil,
        longitude: Double? = nil,
        stationOrLocationName: String? = nil,
        photoData: Data? = nil,
        notes: String? = nil,
        trainModel: TrainModel? = nil,
        isPendingIdentification: Bool = false
    ) {
        self.id = id
        self.spottedAt = spottedAt
        self.tzNumber = tzNumber
        self.latitude = latitude
        self.longitude = longitude
        self.stationOrLocationName = stationOrLocationName
        self.photoData = photoData
        self.notes = notes
        self.trainModel = trainModel
        self.isPendingIdentification = trainModel == nil ? isPendingIdentification : false
    }

    public var isUnidentified: Bool {
        trainModel == nil && isPendingIdentification
    }

    public var isLegacyUnlinked: Bool {
        trainModel == nil && !isPendingIdentification
    }

    public var isLegacyAmbiguousSeries: Bool {
        trainModel?.isLegacyEntry == true
    }
    
    // Convenience: CLLocationCoordinate2D für MapKit
    public var coordinate: CLLocationCoordinate2D? {
        guard let lat = latitude, let lon = longitude else { return nil }
        return CLLocationCoordinate2D(latitude: lat, longitude: lon)
    }
    
    // Berechnete Punkte für diese Sichtung basierend auf der Seltenheit des Zuges.
    // Neue unbestimmte Sichtungen geben 0 XP bis zur Zuordnung; v2.0-Altbestand-Waisen behalten ihre 50 XP.
    public var pointsEarned: Int {
        let rules = SharedGamificationRules.current.spotting
        guard let trainModel else {
            return isPendingIdentification ? rules.pendingIdentificationPoints : rules.legacyUnlinkedFallbackPoints
        }
        let earlier = trainModel.spottings.filter {
            $0.spottedAt < spottedAt || ($0.spottedAt == spottedAt && $0.id.uuidString < id.uuidString)
        }
        let base = trainModel.rarity.points * (earlier.isEmpty ? rules.firstCatchMultiplier : 1)
        guard let number = Self.normalizedTz(tzNumber),
              !earlier.contains(where: { Self.normalizedTz($0.tzNumber) == number }) else { return base }
        return base + StatsCalculator.uniqueTzBonusPoints
    }

    /// Normalisiert eingegebene Triebzugnummern (z. B. "tz 8012" -> "8012"), damit Sammlerboni konsistent gezählt werden.
    public static func normalizedTz(_ raw: String?) -> String? {
        guard let raw else { return nil }
        var cleaned = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty else { return nil }
        if cleaned.lowercased().hasPrefix("tz.") {
            cleaned = String(cleaned.dropFirst(3)).trimmingCharacters(in: .whitespacesAndNewlines)
        } else if cleaned.lowercased().hasPrefix("tz") {
            cleaned = String(cleaned.dropFirst(2)).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return cleaned.isEmpty ? nil : cleaned.uppercased()
    }
}
