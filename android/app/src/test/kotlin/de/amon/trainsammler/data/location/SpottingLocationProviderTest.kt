package de.amon.trainsammler.data.location

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SpottingLocationProviderTest {
    private lateinit var app: Application
    private lateinit var locationManager: LocationManager
    private var nowMs: Long = 1_760_000_000_000L

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        locationManager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val shadowApp = shadowOf(app)
        shadowApp.denyPermissions(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
        val shadowLm = shadowOf(locationManager)
        shadowLm.setLocationEnabled(true)
        shadowLm.setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        shadowLm.setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)
        shadowLm.setProviderEnabled(LocationManager.PASSIVE_PROVIDER, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            shadowLm.setProviderEnabled(LocationManager.FUSED_PROVIDER, false)
        }
    }

    private fun createProvider(): AndroidSpottingLocationProvider =
        AndroidSpottingLocationProvider(
            context = app,
            ioDispatcher = Dispatchers.Unconfined,
            nowProvider = { nowMs },
        )

    private suspend fun kotlinx.coroutines.test.TestScope.fetchWithSimulatedFix(
        provider: AndroidSpottingLocationProvider,
        location: Location,
        timeoutMs: Long = 2_000L,
    ): LocationFetchResult {
        val deferred = async { provider.fetchCurrentLocation(timeoutMs = timeoutMs) }
        testScheduler.runCurrent()
        shadowOf(Looper.getMainLooper()).idle()
        shadowOf(locationManager).simulateLocation(location)
        shadowOf(Looper.getMainLooper()).idle()
        return deferred.await()
    }

    @Test
    fun sanitizeStationName_rejectsPlaceholdersAndTrimsValidNames() {
        assertEquals("Frankfurt (Main) Hbf", AndroidSpottingLocationProvider.sanitizeStationName("  Frankfurt (Main) Hbf  "))
        assertEquals("Berlin Hbf (tief)", AndroidSpottingLocationProvider.sanitizeStationName("Berlin Hbf (tief)"))
        assertNull(AndroidSpottingLocationProvider.sanitizeStationName(""))
        assertNull(AndroidSpottingLocationProvider.sanitizeStationName("   "))
        assertNull(AndroidSpottingLocationProvider.sanitizeStationName("Standort wird ermittelt …"))
        assertNull(AndroidSpottingLocationProvider.sanitizeStationName("GPS DEAKTIVIERT"))
        assertNull(AndroidSpottingLocationProvider.sanitizeStationName("Ort nicht verfügbar"))
        assertNull(AndroidSpottingLocationProvider.sanitizeStationName("Unbekannt"))
        assertNull(AndroidSpottingLocationProvider.sanitizeStationName("Position veraltet"))
    }

    @Test
    fun fetchCurrentLocation_returnsPermissionDeniedWithoutLocationPermissions() = runTest {
        val provider = createProvider()
        assertFalse(provider.hasLocationPermission())
        assertEquals(LocationFetchResult.PermissionDenied, provider.fetchCurrentLocation())
    }

    @Test
    fun fetchCurrentLocation_returnsServiceDisabledWhenLocationTurnedOff() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(locationManager).setLocationEnabled(false)

        val provider = createProvider()
        assertTrue(provider.hasLocationPermission())
        assertFalse(provider.isLocationServiceEnabled())
        assertEquals(LocationFetchResult.ServiceDisabled, provider.fetchCurrentLocation())
    }

    @Test
    fun fetchCurrentLocation_returnsServiceDisabledWhenNoProviderEnabled() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val shadowLm = shadowOf(locationManager)
        shadowLm.setLocationEnabled(true)
        shadowLm.setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        shadowLm.setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)
        shadowLm.setProviderEnabled(LocationManager.PASSIVE_PROVIDER, false)

        val provider = createProvider()
        assertEquals(LocationFetchResult.ServiceDisabled, provider.fetchCurrentLocation())
    }

    @Test
    fun fetchCurrentLocation_returnsStaleOrUnavailableForExpiredFix() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)

        val staleLocation = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 50.1071
            longitude = 8.6638
            accuracy = 12f
            time = nowMs - (AndroidSpottingLocationProvider.MAX_VALID_LOCATION_AGE_MS + 10_000L)
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }

        val result = fetchWithSimulatedFix(createProvider(), staleLocation)
        assertEquals(LocationFetchResult.StaleOrUnavailable, result)
    }

    @Test
    fun fetchCurrentLocation_returnsTimeoutWhenNoFixArrives() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)

        val provider = createProvider()
        assertEquals(LocationFetchResult.Timeout, provider.fetchCurrentLocation(timeoutMs = 50L))
    }

    @Test
    fun fetchCurrentLocation_marksCoarseOnlyFixAsApproximate() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(locationManager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)

        val coarseLocation = Location(LocationManager.NETWORK_PROVIDER).apply {
            latitude = 52.5251
            longitude = 13.3694
            accuracy = 250f
            time = nowMs - 5_000L
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }

        val result = fetchWithSimulatedFix(createProvider(), coarseLocation)
        assertTrue("Erwartete Success, war $result", result is LocationFetchResult.Success)
        val success = result as LocationFetchResult.Success
        assertTrue(success.isApproximate)
        assertEquals(52.5251, success.latitude, 0.0001)
        assertEquals(13.3694, success.longitude, 0.0001)
    }

    @Test
    fun fetchCurrentLocation_marksFineFixAsNotApproximate() = runTest {
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
        shadowOf(locationManager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)

        val fineLocation = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 48.1402
            longitude = 11.5583
            accuracy = 8f
            time = nowMs - 2_000L
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }

        val result = fetchWithSimulatedFix(createProvider(), fineLocation)
        assertTrue("Erwartete Success, war $result", result is LocationFetchResult.Success)
        val success = result as LocationFetchResult.Success
        assertFalse(success.isApproximate)
        assertEquals(48.1402, success.latitude, 0.0001)
        assertEquals(11.5583, success.longitude, 0.0001)
        assertNull(
            "WP6b deaktiviert automatisches Reverse Geocoding (keine externe Koordinatenübertragung)",
            success.placeName,
        )
    }
}
