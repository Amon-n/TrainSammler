import Foundation
import CoreLocation

@Observable
@MainActor
public final class LocationManager: NSObject, CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    private let geocoder = CLGeocoder()
    private var lastResolvedLocation: CLLocation?
    private var lastResolvedPlaceName: String?
    
    public var lastLocation: CLLocation?
    public var currentPlaceName: String = "Standort wird ermittelt..."
    public var isLocating: Bool = false
    public var authorizationStatus: CLAuthorizationStatus = .notDetermined
    
    public override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyNearestTenMeters
        authorizationStatus = manager.authorizationStatus
    }
    
    public func requestLocation() {
        geocoder.cancelGeocode()
        if let resolved = lastResolvedPlaceName, !resolved.isEmpty {
            currentPlaceName = resolved
        } else {
            currentPlaceName = "Standort wird ermittelt..."
        }
        isLocating = true
        let status = manager.authorizationStatus
        authorizationStatus = status
        
        switch status {
        case .notDetermined:
            manager.requestWhenInUseAuthorization()
        case .authorizedWhenInUse, .authorizedAlways:
            manager.requestLocation()
        case .denied, .restricted:
            isLocating = false
            lastLocation = nil
            lastResolvedLocation = nil
            lastResolvedPlaceName = nil
            currentPlaceName = "Standortzugriff deaktiviert"
        @unknown default:
            isLocating = false
            if lastResolvedPlaceName == nil {
                currentPlaceName = "Standort unbekannt"
            }
        }
    }
    
    // MARK: - CLLocationManagerDelegate
    nonisolated public func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        let status = manager.authorizationStatus
        Task { @MainActor in
            self.authorizationStatus = status
            if status != .notDetermined {
                self.requestLocation()
            }
        }
    }
    
    nonisolated public func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let location = locations.last else { return }
        Task { @MainActor in
            guard [.authorizedAlways, .authorizedWhenInUse].contains(self.manager.authorizationStatus),
                  location.horizontalAccuracy >= 0, abs(location.timestamp.timeIntervalSinceNow) < 120 else {
                self.isLocating = false
                if self.lastLocation == nil && self.manager.authorizationStatus != .denied && self.manager.authorizationStatus != .restricted {
                    self.currentPlaceName = "Standort nicht verfügbar"
                }
                return
            }
            self.lastLocation = location
            // Behalte einen vorhandenen lesbaren Ortsnamen bei, solange wir im Umkreis von 250 m bleiben.
            if let prevLoc = self.lastResolvedLocation,
               let prevName = self.lastResolvedPlaceName,
               location.distance(from: prevLoc) < 250 {
                self.currentPlaceName = prevName
            } else {
                self.currentPlaceName = Self.formatCoordinate(location.coordinate)
            }
            self.isLocating = false
            
            do {
                let placemarks = try await self.geocoder.reverseGeocodeLocation(location)
                if self.lastLocation === location, let placemark = placemarks.first {
                    let formatted = Self.formatPlacemark(placemark, fallback: location)
                    self.currentPlaceName = formatted
                    if !Self.looksLikeCoordinate(formatted) {
                        self.lastResolvedLocation = location
                        self.lastResolvedPlaceName = formatted
                    }
                }
            } catch {
                if self.lastLocation === location, self.lastResolvedPlaceName == nil {
                    self.currentPlaceName = Self.formatCoordinate(location.coordinate)
                }
            }
        }
    }
    
    // MARK: - Formatting Helpers
    private static func formatPlacemark(_ placemark: CLPlacemark, fallback: CLLocation) -> String {
        let name = placemark.name ?? ""
        let locality = placemark.locality ?? ""
        
        if !name.isEmpty && !locality.isEmpty && name != locality {
            return "\(name), \(locality)"
        } else if !name.isEmpty {
            return name
        } else if !locality.isEmpty {
            return locality
        } else {
            return formatCoordinate(fallback.coordinate)
        }
    }
    
    private static func formatCoordinate(_ coordinate: CLLocationCoordinate2D) -> String {
        String(format: "%.4f, %.4f", coordinate.latitude, coordinate.longitude)
    }

    private static func looksLikeCoordinate(_ text: String) -> Bool {
        text.range(of: #"^-?\d+\.\d+,\s*-?\d+\.\d+$"#, options: .regularExpression) != nil
    }
    
    nonisolated public func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in
            self.isLocating = false
            if self.lastLocation == nil && self.manager.authorizationStatus != .denied && self.manager.authorizationStatus != .restricted {
                self.currentPlaceName = "Standort nicht verfügbar"
            }
        }
    }
}
