package de.amon.trainsammler.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

sealed interface LocationFetchResult {
    data class Success(
        val latitude: Double,
        val longitude: Double,
        val placeName: String?,
        val capturedAtEpochMs: Long,
        val isApproximate: Boolean,
    ) : LocationFetchResult

    data object PermissionDenied : LocationFetchResult
    data object ServiceDisabled : LocationFetchResult
    data object StaleOrUnavailable : LocationFetchResult
    data object Timeout : LocationFetchResult
}

interface SpottingLocationProviderContract {
    fun hasLocationPermission(): Boolean
    fun isLocationServiceEnabled(): Boolean
    suspend fun fetchCurrentLocation(timeoutMs: Long = 10_000L): LocationFetchResult
    fun sanitizeStationName(raw: String): String?
}

/**
 * Datenschutzfreundlicher Standort-Provider ausschließlich über lokale Android-SDK-APIs
 * (`LocationManagerCompat`).
 *
 * - Kein Google Play Services, kein `INTERNET`, kein `ACCESS_BACKGROUND_LOCATION`.
 * - **Kein automatisches Reverse Geocoding in WP6b:** `android.location.Geocoder` leitet Koordinaten
 *   über System-IPC an externe Backend-Dienste (z. B. GMS Network Geocoding) weiter, ohne dass
 *   eine reine Offline-Verarbeitung erzwungen werden kann. Zur Einhaltung der Datenschutzvorgabe
 *   (keine unautorisierten externen Datenübertragungen) liefert [fetchCurrentLocation] lokal
 *   ermittelte Koordinaten mit `placeName = null`; Bahnhof/Ort wird manuell eingetragen.
 * - Maximales Fix-Alter: [MAX_VALID_LOCATION_AGE_MS] (180 s, iOS-Parität).
 */
class AndroidSpottingLocationProvider(
    context: Context,
    @Suppress("UnusedPrivateProperty")
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowProvider: () -> Long = System::currentTimeMillis,
) : SpottingLocationProviderContract {

    private val appContext: Context = context.applicationContext

    private val locationManager: LocationManager?
        get() = ContextCompat.getSystemService(appContext, LocationManager::class.java)

    override fun hasLocationPermission(): Boolean {
        return hasFineLocationPermission() || hasCoarseLocationPermission()
    }

    override fun isLocationServiceEnabled(): Boolean {
        val manager = locationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    override fun sanitizeStationName(raw: String): String? = Companion.sanitizeStationName(raw)

    override suspend fun fetchCurrentLocation(timeoutMs: Long): LocationFetchResult {
        if (!hasLocationPermission()) {
            return LocationFetchResult.PermissionDenied
        }
        val fineGranted = hasFineLocationPermission()
        val isApproximate = !fineGranted

        val manager = locationManager ?: return LocationFetchResult.ServiceDisabled
        if (!LocationManagerCompat.isLocationEnabled(manager)) {
            return LocationFetchResult.ServiceDisabled
        }

        val provider = selectProvider(manager, fineGranted)
            ?: return LocationFetchResult.ServiceDisabled

        val effectiveTimeoutMs = timeoutMs.coerceAtLeast(1L)

        val locationResult: LocationOutcome = try {
            withTimeoutOrNull(effectiveTimeoutMs) {
                requestSingleLocation(manager, provider)
            } ?: return LocationFetchResult.Timeout
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SecurityException) {
            return LocationFetchResult.PermissionDenied
        }

        if (locationResult is LocationOutcome.PermissionDenied) {
            return LocationFetchResult.PermissionDenied
        }

        if (!hasLocationPermission()) {
            return LocationFetchResult.PermissionDenied
        }

        val location = (locationResult as LocationOutcome.Resolved).location
            ?: return LocationFetchResult.StaleOrUnavailable

        if (!isValidLocation(location, nowProvider())) {
            return LocationFetchResult.StaleOrUnavailable
        }

        // Bewusst ohne automatisches Reverse Geocoding (siehe Klassen-KDoc zu Datenschutzgrenzen).
        return LocationFetchResult.Success(
            latitude = location.latitude,
            longitude = location.longitude,
            placeName = null,
            capturedAtEpochMs = location.time,
            isApproximate = isApproximate,
        )
    }

    private fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasCoarseLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun selectProvider(manager: LocationManager, fineGranted: Boolean): String? {
        val candidates = buildList {
            if (fineGranted) {
                add(LocationManager.GPS_PROVIDER)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                add(LocationManager.NETWORK_PROVIDER)
                add(LocationManager.PASSIVE_PROVIDER)
            } else {
                add(LocationManager.NETWORK_PROVIDER)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                add(LocationManager.PASSIVE_PROVIDER)
            }
        }
        return candidates.firstOrNull { isProviderAvailableAndEnabled(manager, it) }
    }

    private fun isProviderAvailableAndEnabled(manager: LocationManager, provider: String): Boolean {
        return try {
            manager.allProviders.contains(provider) && manager.isProviderEnabled(provider)
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleLocation(
        manager: LocationManager,
        provider: String,
    ): LocationOutcome = suspendCancellableCoroutine { continuation ->
        val cancellationSignal = CancellationSignal()
        continuation.invokeOnCancellation {
            cancellationSignal.cancel()
        }
        try {
            LocationManagerCompat.getCurrentLocation(
                manager,
                provider,
                cancellationSignal,
                ContextCompat.getMainExecutor(appContext),
            ) { location: Location? ->
                if (continuation.isActive) {
                    continuation.resume(LocationOutcome.Resolved(location))
                }
            }
        } catch (_: SecurityException) {
            if (continuation.isActive) {
                continuation.resume(LocationOutcome.PermissionDenied)
            }
        } catch (_: IllegalArgumentException) {
            if (continuation.isActive) {
                continuation.resume(LocationOutcome.Resolved(null))
            }
        }
    }

    private fun isValidLocation(location: Location, nowMs: Long): Boolean {
        if (!location.latitude.isFinite() || !location.longitude.isFinite()) return false
        if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) return false
        if (location.hasAccuracy() && (!location.accuracy.isFinite() || location.accuracy < 0f)) return false
        val capturedAtMs = location.time
        if (capturedAtMs <= 0L) return false
        return abs(nowMs - capturedAtMs) <= MAX_VALID_LOCATION_AGE_MS
    }

    private sealed interface LocationOutcome {
        data class Resolved(val location: Location?) : LocationOutcome
        data object PermissionDenied : LocationOutcome
    }

    companion object {
        const val MAX_VALID_LOCATION_AGE_MS: Long = 180_000L

        private val REJECTED_PLACEHOLDER_SUBSTRINGS = listOf(
            "wird ermittelt",
            "deaktiviert",
            "nicht verfügbar",
            "unbekannt",
            "veraltet",
        )

        /**
         * Bereinigt Orts- bzw. Stationsnamen analog zur iOS-Logik (`QuickSpotViewModel.sanitizeStationName`).
         */
        fun sanitizeStationName(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (REJECTED_PLACEHOLDER_SUBSTRINGS.any { trimmed.contains(it, ignoreCase = true) }) {
                return null
            }
            return trimmed
        }
    }
}
