package com.puantajtakip.app.location

import com.puantajtakip.app.data.settings.WorkplaceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoTrackingPolicyTest {

    private val baseSettings = WorkplaceSettings(
        officeLatitude = 41.0082,
        officeLongitude = 28.9784,
        allowedRadiusMeters = 50f,
        autoTrackingEnabled = true
    )

    @Test
    fun `geofenceFingerprint is stable for identical settings and changes when config changes`() {
        val fp1 = AutoTrackingPolicy.geofenceFingerprint(baseSettings, 150f)
        val fp2 = AutoTrackingPolicy.geofenceFingerprint(baseSettings.copy(employeeName = "Ali"), 150f)
        assertEquals(fp1, fp2)

        val moved = AutoTrackingPolicy.geofenceFingerprint(baseSettings.copy(officeLatitude = 41.0090), 150f)
        val radiusChanged = AutoTrackingPolicy.geofenceFingerprint(baseSettings.copy(allowedRadiusMeters = 30f), 150f)
        val disabled = AutoTrackingPolicy.geofenceFingerprint(baseSettings.copy(autoTrackingEnabled = false), 150f)
        assertNotEquals(fp1, moved)
        assertNotEquals(fp1, radiusChanged)
        assertNotEquals(fp1, disabled)
    }

    @Test
    fun `chooseTrackingProfile uses high accuracy when active shift or near workplace`() {
        val near = AutoTrackingPolicy.chooseTrackingProfile(
            hasActiveShift = false,
            distanceMeters = 120.0,
            hasGpsConfigured = true
        )
        assertTrue(near.highAccuracy)
        assertEquals(20_000L, near.intervalMillis)

        val activeFar = AutoTrackingPolicy.chooseTrackingProfile(
            hasActiveShift = true,
            distanceMeters = 500.0,
            hasGpsConfigured = true
        )
        assertTrue(activeFar.highAccuracy)

        val unknownDistance = AutoTrackingPolicy.chooseTrackingProfile(
            hasActiveShift = false,
            distanceMeters = null,
            hasGpsConfigured = true
        )
        assertTrue(unknownDistance.highAccuracy)
    }

    @Test
    fun `chooseTrackingProfile uses balanced power when far from office with no active shift`() {
        val far = AutoTrackingPolicy.chooseTrackingProfile(
            hasActiveShift = false,
            distanceMeters = 2_000.0,
            hasGpsConfigured = true
        )
        assertFalse(far.highAccuracy)
        assertEquals(60_000L, far.intervalMillis)

        val wifiOnly = AutoTrackingPolicy.chooseTrackingProfile(
            hasActiveShift = true,
            distanceMeters = null,
            hasGpsConfigured = false
        )
        assertFalse(wifiOnly.highAccuracy)
    }

    @Test
    fun `isLocationFreshEnough rejects stale or negative ages`() {
        assertTrue(AutoTrackingPolicy.isLocationFreshEnough(0L))
        assertTrue(AutoTrackingPolicy.isLocationFreshEnough(60_000L))
        assertTrue(AutoTrackingPolicy.isLocationFreshEnough(120_000L))
        assertFalse(AutoTrackingPolicy.isLocationFreshEnough(120_001L))
        assertFalse(AutoTrackingPolicy.isLocationFreshEnough(null))
        assertFalse(AutoTrackingPolicy.isLocationFreshEnough(-5_000L))
    }

    @Test
    fun `isReliableForAutoExit blocks wifi match and wild unhinted glitches`() {
        assertFalse(
            AutoTrackingPolicy.isReliableForAutoExit(
                distanceMeters = 120.0,
                accuracyMeters = 20f,
                maxRadiusMeters = 50f,
                isWifiMatched = true,
                hasExitHint = true
            )
        )
        assertFalse(
            AutoTrackingPolicy.isReliableForAutoExit(
                distanceMeters = 45.0,
                accuracyMeters = 10f,
                maxRadiusMeters = 50f,
                isWifiMatched = false,
                hasExitHint = true
            )
        )
        assertFalse(
            AutoTrackingPolicy.isReliableForAutoExit(
                distanceMeters = 180.0,
                accuracyMeters = 250f,
                maxRadiusMeters = 50f,
                isWifiMatched = false,
                hasExitHint = false
            )
        )
        assertTrue(
            AutoTrackingPolicy.isReliableForAutoExit(
                distanceMeters = 180.0,
                accuracyMeters = 250f,
                maxRadiusMeters = 50f,
                isWifiMatched = false,
                hasExitHint = true
            )
        )
        assertTrue(
            AutoTrackingPolicy.isReliableForAutoExit(
                distanceMeters = 90.0,
                accuracyMeters = 35f,
                maxRadiusMeters = 50f,
                isWifiMatched = false,
                hasExitHint = false
            )
        )
    }
}
