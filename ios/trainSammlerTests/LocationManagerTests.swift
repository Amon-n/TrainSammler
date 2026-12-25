import XCTest
import CoreLocation
import SwiftData
@testable import trainSammler

private actor GeocodeFlag {
    private(set) var shouldFail = false

    func setShouldFail(_ value: Bool) {
        shouldFail = value
    }
}

private actor ContinuationBox {
    private var continuation: CheckedContinuation<String?, Error>?
    private var pendingResult: Result<String?, Error>?

    func store(_ continuation: CheckedContinuation<String?, Error>) {
        if let result = pendingResult {
            pendingResult = nil
            continuation.resume(with: result)
        } else {
            self.continuation = continuation
        }
    }

    func resume(returning value: String?) {
        if let continuation {
            self.continuation = nil
            continuation.resume(returning: value)
        } else {
            pendingResult = .success(value)
        }
    }
}

@MainActor
final class LocationManagerTests: XCTestCase {
    private func makeLocation(lat: Double, lon: Double, timestamp: Date, accuracy: Double = 10) -> CLLocation {
        CLLocation(
            coordinate: CLLocationCoordinate2D(latitude: lat, longitude: lon),
            altitude: 50,
            horizontalAccuracy: accuracy,
            verticalAccuracy: 10,
            timestamp: timestamp
        )
    }

    private func waitForGeocode() async {
        try? await Task.sleep(for: .milliseconds(80))
    }

    func testNewRequestClearsStationABeforeSlowOrFailedStationBRequest() async throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)
        let ice = try XCTUnwrap(try context.fetch(FetchDescriptor<TrainModel>()).first { $0.catalogID == "ice_3neo" })

        let now = Date()
        let manager = LocationManager(
            authorizationStatusProvider: { .authorizedWhenInUse },
            requestWhenInUseAuthorizationHandler: {},
            requestSingleLocationHandler: {},
            cancelGeocodeHandler: {},
            reverseGeocodeHandler: { _ in "Köln Hbf, Köln" },
            nowProvider: { now }
        )

        // 1. User spots at Station A (Köln Hbf)
        manager.requestLocation()
        manager.handleLocationUpdate(makeLocation(lat: 50.9429, lon: 6.9589, timestamp: now))
        await waitForGeocode()
        XCTAssertEqual(manager.currentPlaceName, "Köln Hbf, Köln")
        XCTAssertNotNil(manager.freshLocation)

        // 2. User travels to Station B, starts new location request that stays slow/pending
        let vm = QuickSpotViewModel(locationManager: manager)
        manager.requestLocation()
        XCTAssertTrue(manager.isLocating)
        XCTAssertNil(manager.lastLocation)
        XCTAssertNil(manager.freshLocation)
        XCTAssertNil(manager.freshPlaceName)
        XCTAssertEqual(manager.currentPlaceName, "Standort wird ermittelt...")

        vm.selectedTrainModel = ice
        XCTAssertTrue(vm.saveSpotting(context: context))

        let savedPending = try XCTUnwrap(try context.fetch(FetchDescriptor<SpottedTrain>()).last)
        XCTAssertNil(savedPending.latitude)
        XCTAssertNil(savedPending.longitude)
        XCTAssertNil(savedPending.stationOrLocationName)

        // 3. New location request fails (tunnel / offline GPS error)
        manager.handleLocationFailure(CLError(.locationUnknown))
        XCTAssertEqual(manager.currentPlaceName, "Standort nicht verfügbar")
        XCTAssertNil(manager.freshLocation)
        XCTAssertNil(manager.freshPlaceName)

        XCTAssertTrue(vm.saveUnidentifiedSpotting(context: context))
        let savedFailed = try XCTUnwrap(try context.fetch(FetchDescriptor<SpottedTrain>()).first { $0.id != savedPending.id })
        XCTAssertNil(savedFailed.latitude)
        XCTAssertNil(savedFailed.longitude)
        XCTAssertNil(savedFailed.stationOrLocationName)
    }

    func testStationBOfflineGeocodeDoesNotReuseStationAPlaceName() async throws {
        let now = Date()
        let geocodeFlag = GeocodeFlag()
        let manager = LocationManager(
            authorizationStatusProvider: { .authorizedWhenInUse },
            requestWhenInUseAuthorizationHandler: {},
            requestSingleLocationHandler: {},
            cancelGeocodeHandler: {},
            reverseGeocodeHandler: { _ in
                if await geocodeFlag.shouldFail {
                    throw CLError(.network)
                }
                return "Köln Hbf, Köln"
            },
            nowProvider: { now }
        )

        // Fix at Station A
        manager.requestLocation()
        manager.handleLocationUpdate(makeLocation(lat: 50.9429, lon: 6.9589, timestamp: now))
        await waitForGeocode()
        XCTAssertEqual(manager.currentPlaceName, "Köln Hbf, Köln")

        // Move > 250 m to Station B (Frankfurt Hbf) while offline
        await geocodeFlag.setShouldFail(true)
        manager.handleLocationUpdate(makeLocation(lat: 50.1071, lon: 8.6638, timestamp: now))
        await waitForGeocode()
        XCTAssertEqual(manager.currentPlaceName, "50.1071, 8.6638")
        XCTAssertEqual(manager.freshPlaceName, "50.1071, 8.6638")
        XCTAssertEqual(try XCTUnwrap(manager.freshLocation?.coordinate.latitude), 50.1071, accuracy: 0.0001)

        // Next request clears Station B cleanly and never resurrects Köln Hbf
        manager.requestLocation()
        XCTAssertEqual(manager.currentPlaceName, "Standort wird ermittelt...")
        XCTAssertNil(manager.freshLocation)
        XCTAssertNil(manager.freshPlaceName)
    }

    func testSlowStationAGeocodeDiscardedAfterNewRequest() async throws {
        let now = Date()
        let continuationBox = ContinuationBox()
        let manager = LocationManager(
            authorizationStatusProvider: { .authorizedWhenInUse },
            requestWhenInUseAuthorizationHandler: {},
            requestSingleLocationHandler: {},
            cancelGeocodeHandler: {},
            reverseGeocodeHandler: { _ in
                try await withCheckedThrowingContinuation { cont in
                    Task {
                        await continuationBox.store(cont)
                    }
                }
            },
            nowProvider: { now }
        )

        manager.requestLocation()
        manager.handleLocationUpdate(makeLocation(lat: 50.9429, lon: 6.9589, timestamp: now))
        await waitForGeocode()

        // User starts a new request before Station A reverse geocode returns
        manager.requestLocation()
        await continuationBox.resume(returning: "Köln Hbf, Köln")
        await waitForGeocode()

        XCTAssertEqual(manager.currentPlaceName, "Standort wird ermittelt...")
        XCTAssertNil(manager.freshLocation)
        XCTAssertNil(manager.freshPlaceName)
    }

    func testDeniedPermissionAndManualOverrideAndStaleTimeout() async throws {
        let container = try TestSupport.makeInMemoryContainer()
        let context = container.mainContext
        try DataSeeder.seedCatalogIfNeeded(context: context)
        let ice = try XCTUnwrap(try context.fetch(FetchDescriptor<TrainModel>()).first { $0.catalogID == "ice_3neo" })

        var status: CLAuthorizationStatus = .authorizedWhenInUse
        var currentTime = Date()
        let manager = LocationManager(
            authorizationStatusProvider: { status },
            requestWhenInUseAuthorizationHandler: {},
            requestSingleLocationHandler: {},
            cancelGeocodeHandler: {},
            reverseGeocodeHandler: { _ in "München Hbf" },
            nowProvider: { currentTime }
        )
        let vm = QuickSpotViewModel(locationManager: manager)

        // Fresh fix at München Hbf
        manager.requestLocation()
        manager.handleLocationUpdate(makeLocation(lat: 48.1402, lon: 11.5599, timestamp: currentTime))
        await waitForGeocode()
        XCTAssertEqual(manager.freshPlaceName, "München Hbf")

        // Manual override suppresses GPS coordinates
        vm.selectedTrainModel = ice
        vm.customStationName = "Berlin Hbf (tief)"
        XCTAssertTrue(vm.saveSpotting(context: context))
        let manualSpot = try XCTUnwrap(try context.fetch(FetchDescriptor<SpottedTrain>()).first)
        XCTAssertEqual(manualSpot.stationOrLocationName, "Berlin Hbf (tief)")
        XCTAssertNil(manualSpot.latitude)
        XCTAssertNil(manualSpot.longitude)

        // Simulate time passing beyond maxValidLocationAge (180 s)
        manager.requestLocation()
        manager.handleLocationUpdate(makeLocation(lat: 48.1402, lon: 11.5599, timestamp: currentTime))
        await waitForGeocode()
        currentTime = currentTime.addingTimeInterval(LocationManager.maxValidLocationAge + 5)
        XCTAssertTrue(manager.isLocationStale)
        XCTAssertNil(manager.freshLocation)
        XCTAssertNil(manager.freshPlaceName)
        XCTAssertEqual(vm.effectiveStationName, "Standort veraltet")

        vm.selectedTrainModel = ice
        XCTAssertTrue(vm.saveSpotting(context: context))
        let staleSpot = try XCTUnwrap(try context.fetch(FetchDescriptor<SpottedTrain>()).first { $0.id != manualSpot.id })
        XCTAssertNil(staleSpot.latitude)
        XCTAssertNil(staleSpot.longitude)
        XCTAssertNil(staleSpot.stationOrLocationName)

        // Permission revoked clears state immediately
        status = .denied
        manager.handleAuthorizationChange(.denied)
        XCTAssertNil(manager.lastLocation)
        XCTAssertNil(manager.freshLocation)
        XCTAssertEqual(manager.currentPlaceName, "Standortzugriff deaktiviert")
    }
}
