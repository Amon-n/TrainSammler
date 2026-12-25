import Foundation
import CoreLocation
import SwiftUI
import SwiftData
import PhotosUI

@Observable
@MainActor
public final class QuickSpotViewModel {
    // Formular-Zustände
    public var selectedTrainModel: TrainModel?
    public var spottedAt: Date = Date()
    public var tzNumber: String = ""
    public var notes: String = ""
    public var customStationName: String = ""
    public var selectedPhotoItem: PhotosPickerItem?
    public var photoData: Data?
    
    // UI-Zustände & Feedback
    public var isSaving: Bool = false
    public var showSuccessToast: Bool = false
    public var isFirstCatch: Bool = false
    public var isNewTzUnit: Bool = false
    public var isUnidentifiedSuccess: Bool = false
    public var earnedPoints: Int = 0
    public var errorMessage: String?

    // Location Dependency
    public var locationManager: LocationManager
    
    public init(locationManager: LocationManager? = nil) {
        self.locationManager = locationManager ?? LocationManager()
    }
    
    public var effectiveStationName: String {
        let trimmed = customStationName.trimmingCharacters(in: .whitespacesAndNewlines)
        if !trimmed.isEmpty {
            return trimmed
        }
        if locationManager.isLocationStale {
            return "Standort veraltet"
        }
        return locationManager.currentPlaceName
    }
    
    public func onAppear() {
        locationManager.requestLocation()
    }
    
    public func saveSpotting(context: ModelContext) -> Bool {
        guard let train = selectedTrainModel else {
            errorMessage = "Bitte wähle eine Baureihe aus."
            return false
        }
        
        isSaving = true
        let trimmedCustom = customStationName.trimmingCharacters(in: .whitespacesAndNewlines)
        let coordinate: CLLocationCoordinate2D? = trimmedCustom.isEmpty ? locationManager.freshLocation?.coordinate : nil
        let stationToSave: String? = trimmedCustom.isEmpty ? locationManager.freshPlaceName : trimmedCustom

        do {
            let (_, reward) = try SpottingService.saveSpotting(
                for: train,
                spottedAt: spottedAt,
                tzNumber: tzNumber,
                latitude: coordinate?.latitude,
                longitude: coordinate?.longitude,
                stationOrLocationName: stationToSave,
                notes: notes,
                photoData: photoData,
                context: context
            )

            self.isFirstCatch = reward.isFirstCatch
            self.isNewTzUnit = reward.isNewTzUnit
            self.isUnidentifiedSuccess = false
            self.earnedPoints = reward.earnedPoints
            
            let generator = UINotificationFeedbackGenerator()
            generator.notificationOccurred(.success)
            
            clearFormFields()
            showSuccessToast = true
            isSaving = false
            
            locationManager.requestLocation()
            return true
        } catch {
            errorMessage = "Fehler beim Speichern: \(error.localizedDescription)"
            isSaving = false
            return false
        }
    }

    public func saveUnidentifiedSpotting(context: ModelContext) -> Bool {
        isSaving = true
        let trimmedCustom = customStationName.trimmingCharacters(in: .whitespacesAndNewlines)
        let coordinate: CLLocationCoordinate2D? = trimmedCustom.isEmpty ? locationManager.freshLocation?.coordinate : nil
        let stationToSave: String? = trimmedCustom.isEmpty ? locationManager.freshPlaceName : trimmedCustom

        do {
            _ = try SpottingService.saveUnidentifiedSpotting(
                spottedAt: spottedAt,
                latitude: coordinate?.latitude,
                longitude: coordinate?.longitude,
                stationOrLocationName: stationToSave,
                notes: notes,
                photoData: photoData,
                context: context
            )

            self.isFirstCatch = false
            self.isNewTzUnit = false
            self.isUnidentifiedSuccess = true
            self.earnedPoints = 0

            let generator = UINotificationFeedbackGenerator()
            generator.notificationOccurred(.success)

            clearFormFields()
            showSuccessToast = true
            isSaving = false

            locationManager.requestLocation()
            return true
        } catch {
            errorMessage = "Fehler beim Speichern: \(error.localizedDescription)"
            isSaving = false
            return false
        }
    }
    
    public func resetForm() {
        clearFormFields()
        isUnidentifiedSuccess = false
        errorMessage = nil
        locationManager.requestLocation()
    }

    private func clearFormFields() {
        selectedTrainModel = nil
        spottedAt = Date()
        tzNumber = ""
        notes = ""
        customStationName = ""
        photoData = nil
        selectedPhotoItem = nil
    }

    public static func sanitizeStationName(_ name: String) -> String? {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty,
              !trimmed.contains("wird ermittelt"),
              !trimmed.contains("deaktiviert"),
              !trimmed.contains("nicht verfügbar"),
              !trimmed.contains("unbekannt"),
              !trimmed.contains("veraltet")
        else {
            return nil
        }
        return trimmed
    }
}
