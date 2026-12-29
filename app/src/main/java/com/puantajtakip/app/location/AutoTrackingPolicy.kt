package com.puantajtakip.app.location

import com.puantajtakip.app.data.settings.WorkplaceSettings
import java.util.Locale

data class AdaptiveTrackingProfile(
    val highAccuracy: Boolean,
    val intervalMillis: Long,
    val minUpdateIntervalMillis: Long,
    val minUpdateDistanceMeters: Float
)

/**
 * Pure-Kotlin helper rules for pocket/screen-off automatic attendance tracking.
 */
object AutoTrackingPolicy {

    const val NEAR_WORKPLACE_THRESHOLD_METERS = 300.0
    const val MAX_FRESH_LAST_LOCATION_AGE_MILLIS = 120_000L
    const val MAX_UNHINTED_EXIT_ACCURACY_METERS = 120f

    /**
     * Stable fingerprint of geofence registration parameters.
     * Prevents tearing down and re-registering the geofence on every Activity.onResume().
     */
    fun geofenceFingerprint(settings: WorkplaceSettings, outerRadiusMeters: Float): String {
        val lat = settings.officeLatitude?.let { String.format(Locale.US, "%.6f", it) } ?: "none"
        val lon = settings.officeLongitude?.let { String.format(Locale.US, "%.6f", it) } ?: "none"
        val inner = String.format(Locale.US, "%.1f", settings.effectiveRadiusMeters)
        val outer = String.format(Locale.US, "%.1f", outerRadiusMeters)
        return "${settings.autoTrackingEnabled}|$lat|$lon|$inner|$outer"
    }

    /**
     * Chooses between battery-saving balanced polling (far away from office, no active shift)
     * and responsive high-accuracy polling (near workplace or active shift where exit can occur).
     */
    fun chooseTrackingProfile(
        hasActiveShift: Boolean,
        distanceMeters: Double?,
        hasGpsConfigured: Boolean
    ): AdaptiveTrackingProfile {
        val shouldUseHighAccuracy = hasGpsConfigured && (
            hasActiveShift ||
                distanceMeters == null ||
                distanceMeters <= NEAR_WORKPLACE_THRESHOLD_METERS
            )
        return if (shouldUseHighAccuracy) {
            AdaptiveTrackingProfile(
                highAccuracy = true,
                intervalMillis = 20_000L,
                minUpdateIntervalMillis = 10_000L,
                minUpdateDistanceMeters = 10f
            )
        } else {
            AdaptiveTrackingProfile(
                highAccuracy = false,
                intervalMillis = 60_000L,
                minUpdateIntervalMillis = 30_000L,
                minUpdateDistanceMeters = 25f
            )
        }
    }

    /**
     * Ensures stale cached locations (e.g., from hours ago inside the office)
     * never override a fresh Geofence triggering location.
     */
    fun isLocationFreshEnough(
        ageMillis: Long?,
        maxAgeMillis: Long = MAX_FRESH_LAST_LOCATION_AGE_MILLIS
    ): Boolean = ageMillis != null && ageMillis in 0L..maxAgeMillis

    /**
     * Rejects false indoor cell-tower EXIT glitches while allowing real pocket exits immediately.
     */
    fun isReliableForAutoExit(
        distanceMeters: Double?,
        accuracyMeters: Float?,
        maxRadiusMeters: Float,
        isWifiMatched: Boolean,
        hasExitHint: Boolean
    ): Boolean {
        if (isWifiMatched || distanceMeters == null || distanceMeters <= maxRadiusMeters) {
            return false
        }
        if (hasExitHint) {
            return true
        }
        // Without an explicit geofence EXIT hint, avoid checking out on wildly inaccurate indoor jumps.
        return accuracyMeters == null || accuracyMeters <= MAX_UNHINTED_EXIT_ACCURACY_METERS
    }
}
