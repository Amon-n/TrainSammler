import Foundation
import CoreLocation

@Observable
@MainActor
public final class LocationManager: NSObject, CLLocationManagerDelegate {
    public static let maxValidLocationAge: TimeInterval = 180

    private let manager = CLLocationManager()
    private let geocoder = CLGeocoder()
    private let authorizationStatusProvider: (() -> CLAuthorizationStatus)?
    private let requestWhenInUseAuthorizationHandler: (() -> Void)?
    private let requestSingleLocationHandler: (() -> Void)?
    private let cancelGeocodeHandler: (() -> Void)?
    private let reverseGeocodeHandler: (@Sendable (CLLocation) async throws -> String?)?
    private let nowProvider: () -> Date

    private var lastResolvedLocation: CLLocation?
    private var lastResolvedPlaceName: String?
    private var requestGeneration: UInt64 = 0
    
    public var lastLocation: CLLocation?
    public var currentPlaceName: String = "Standort wird ermittelt..."
    public var isLocating: Bool = false
    public var authorizationStatus: CLAuthorizationStatus = .notDetermined
    
    public override init() {
        self.authorizationStatusProvider = nil
        self.requestWhenInUseAuthorizationHandler = nil
        self.requestSingleLocationHandler = nil
        self.cancelGeocodeHandler = nil
        self.reverseGeocodeHandler = nil
        self.nowProvider = Date.init
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyNearestTenMeters
        authorizationStatus = manager.authorizationStatus
    }

    public init(
        authorizationStatusProvider: (() -> CLAuthorizationStatus)?,
        requestWhenInUseAuthorizationHandler: (() -> Void)? = nil,
        requestSingleLocationHandler: (() -> Void)? = nil,
        cancelGeocodeHandler: (() -> Void)? = nil,
        reverseGeocodeHandler: (@Sendable (CLLocation) async throws -> String?)? = nil,
        nowProvider: @escaping () -> Date = Date.init
    ) {
        self.authorizationStatusProvider = authorizationStatusProvider
        self.requestWhenInUseAuthorizationHandler = requestWhenInUseAuthorizationHandler
        self.requestSingleLocationHandler = requestSingleLocationHandler
        self.cancelGeocodeHandler = cancelGeocodeHandler
        self.reverseGeocodeHandler = reverseGeocodeHandler
        self.nowProvider = nowProvider
        super.init()
        if authorizationStatusProvider == nil {
            manager.delegate = self
        }
        manager.desiredAccuracy = kCLLocationAccuracyNearestTenMeters
        authorizationStatus = currentAuthorizationStatus()
    }

    /// Liefert `lastLocation` nur zurück, wenn die Berechtigung noch gültig ist,
    /// die Genauigkeit valide ist und der Fix nicht älter als `maxValidLocationAge` ist.
    public var freshLocation: CLLocation? {
        guard [.authorizedAlways, .authorizedWhenInUse].contains(authorizationStatus),
              let location = lastLocation,
              location.horizontalAccuracy >= 0,
              abs(nowProvider().timeIntervalSince(location.timestamp)) <= Self.maxValidLocationAge
        else {
            return nil
        }
        return location
    }

    /// Liefert den Ortsnamen ausschließlich passend zu einer frischen, gültigen `freshLocation`.
    public var freshPlaceName: String? {
        guard freshLocation != nil else { return nil }
        return QuickSpotViewModel.sanitizeStationName(currentPlaceName)
    }

    public var isLocationStale: Bool {
        lastLocation != nil && freshLocation == nil
    }
    
    public func requestLocation() {
        requestGeneration &+= 1
        cancelGeocode()
        clearResolvedLocation()
        let status = currentAuthorizationStatus()
        authorizationStatus = status
        
        switch status {
        case .notDetermined:
            isLocating = true
            currentPlaceName = "Standort wird ermittelt..."
            if let requestWhenInUseAuthorizationHandler {
                requestWhenInUseAuthorizationHandler()
            } else {
                manager.requestWhenInUseAuthorization()
            }
        case .authorizedWhenInUse, .authorizedAlways:
            isLocating = true
            currentPlaceName = "Standort wird ermittelt..."
            if let requestSingleLocationHandler {
                requestSingleLocationHandler()
            } else {
                manager.requestLocation()
            }
        case .denied, .restricted:
            isLocating = false
            currentPlaceName = "Standortzugriff deaktiviert"
        @unknown default:
            isLocating = false
            currentPlaceName = "Standort unbekannt"
        }
    }

    public func handleAuthorizationChange(_ status: CLAuthorizationStatus) {
        authorizationStatus = status
        switch status {
        case .denied, .restricted:
            requestGeneration &+= 1
            cancelGeocode()
            clearResolvedLocation()
            isLocating = false
            currentPlaceName = "Standortzugriff deaktiviert"
        case .authorizedWhenInUse, .authorizedAlways:
            requestLocation()
        case .notDetermined:
            break
        @unknown default:
            requestGeneration &+= 1
            cancelGeocode()
            clearResolvedLocation()
            isLocating = false
            currentPlaceName = "Standort unbekannt"
        }
    }

    public func handleLocationUpdate(_ location: CLLocation) {
        let generation = requestGeneration
        let status = currentAuthorizationStatus()
        authorizationStatus = status

        guard [.authorizedAlways, .authorizedWhenInUse].contains(status),
              location.horizontalAccuracy >= 0,
              abs(nowProvider().timeIntervalSince(location.timestamp)) < 120 else {
            cancelGeocode()
            clearResolvedLocation()
            isLocating = false
            if status == .denied || status == .restricted {
                currentPlaceName = "Standortzugriff deaktiviert"
            } else {
                currentPlaceName = "Standort nicht verfügbar"
            }
            return
        }

        lastLocation = location
        isLocating = false

        // Behalte einen Ortsnamen derselben Anfragesitzung nur innerhalb von 250 m bei.
        if let prevLoc = lastResolvedLocation,
           let prevName = lastResolvedPlaceName,
           location.distance(from: prevLoc) < 250 {
            currentPlaceName = prevName
        } else {
            lastResolvedLocation = nil
            lastResolvedPlaceName = nil
            currentPlaceName = Self.formatCoordinate(location.coordinate)
        }
        
        Task { @MainActor in
            do {
                let formatted = try await self.resolvePlaceName(for: location)
                guard self.requestGeneration == generation,
                      self.lastLocation === location,
                      [.authorizedAlways, .authorizedWhenInUse].contains(self.authorizationStatus) else {
                    return
                }
                if let formatted, !formatted.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    let trimmed = formatted.trimmingCharacters(in: .whitespacesAndNewlines)
                    self.currentPlaceName = trimmed
                    if !Self.looksLikeCoordinate(trimmed) {
                        self.lastResolvedLocation = location
                        self.lastResolvedPlaceName = trimmed
                    }
                } else if self.lastResolvedPlaceName == nil {
                    self.currentPlaceName = Self.formatCoordinate(location.coordinate)
                }
            } catch {
                guard self.requestGeneration == generation,
                      self.lastLocation === location,
                      [.authorizedAlways, .authorizedWhenInUse].contains(self.authorizationStatus) else {
                    return
                }
                if self.lastResolvedPlaceName == nil {
                    self.currentPlaceName = Self.formatCoordinate(location.coordinate)
                }
            }
        }
    }

    public func handleLocationFailure(_ error: Error) {
        _ = error
        requestGeneration &+= 1
        cancelGeocode()
        clearResolvedLocation()
        isLocating = false
        let status = currentAuthorizationStatus()
        authorizationStatus = status
        if status == .denied || status == .restricted {
            currentPlaceName = "Standortzugriff deaktiviert"
        } else {
            currentPlaceName = "Standort nicht verfügbar"
        }
    }
    
    // MARK: - CLLocationManagerDelegate
    nonisolated public func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        let status = manager.authorizationStatus
        Task { @MainActor in
            self.handleAuthorizationChange(status)
        }
    }
    
    nonisolated public func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let location = locations.last else { return }
        Task { @MainActor in
            self.handleLocationUpdate(location)
        }
    }

    nonisolated public func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in
            self.handleLocationFailure(error)
        }
    }

    // MARK: - Internal Helpers
    private func currentAuthorizationStatus() -> CLAuthorizationStatus {
        authorizationStatusProvider?() ?? manager.authorizationStatus
    }

    private func cancelGeocode() {
        if let cancelGeocodeHandler {
            cancelGeocodeHandler()
        } else {
            geocoder.cancelGeocode()
        }
    }

    private func clearResolvedLocation() {
        lastLocation = nil
        lastResolvedLocation = nil
        lastResolvedPlaceName = nil
    }

    private func resolvePlaceName(for location: CLLocation) async throws -> String? {
        if let reverseGeocodeHandler {
            return try await reverseGeocodeHandler(location)
        }
        let placemarks = try await geocoder.reverseGeocodeLocation(location)
        guard let placemark = placemarks.first else { return nil }
        return Self.formatPlacemark(placemark, fallback: location)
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
    
    public static func formatCoordinate(_ coordinate: CLLocationCoordinate2D) -> String {
        String(format: "%.4f, %.4f", coordinate.latitude, coordinate.longitude)
    }

    private static func looksLikeCoordinate(_ text: String) -> Bool {
        text.range(of: #"^-?\d+\.\d+,\s*-?\d+\.\d+$"#, options: .regularExpression) != nil
    }
}
