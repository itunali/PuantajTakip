package com.puantajtakip.app.location

import com.puantajtakip.app.data.settings.VerificationMode
import com.puantajtakip.app.data.settings.WorkplaceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkplaceVerifierTest {

    @Test
    fun haversineDistance_sameCoordinates_returnsZero() {
        val dist = WorkplaceVerifier.haversineDistanceMeters(41.0082, 28.9784, 41.0082, 28.9784)
        assertEquals(0.0, dist, 0.01)
    }

    @Test
    fun haversineDistance_knownOffset_isAccurate() {
        // ~111.19 meters per 0.001 degree of latitude
        val dist = WorkplaceVerifier.haversineDistanceMeters(41.0000, 29.0000, 41.0010, 29.0000)
        assertTrue("Expected ~111m but was $dist", dist in 108.0..114.0)
    }

    @Test
    fun normalizeSsid_stripsQuotesAndRejectsUnknown() {
        assertEquals("Ofis_WiFi", WorkplaceVerifier.normalizeSsid("\"Ofis_WiFi\""))
        assertEquals("Sirket-5G", WorkplaceVerifier.normalizeSsid("  Sirket-5G  "))
        assertNull(WorkplaceVerifier.normalizeSsid("<unknown ssid>"))
        assertNull(WorkplaceVerifier.normalizeSsid("\"<unknown ssid>\""))
        assertNull(WorkplaceVerifier.normalizeSsid("   "))
        assertNull(WorkplaceVerifier.normalizeSsid(null))
    }

    @Test
    fun evaluate_gpsOrWifi_allowsWhenOnlyWifiMatches() {
        val settings = WorkplaceSettings(
            verificationMode = VerificationMode.GPS_OR_WIFI,
            officeLatitude = 41.0082,
            officeLongitude = 28.9784,
            allowedRadiusMeters = 100f,
            allowedWifiSsids = "Ofis_WiFi, Ofis_5G"
        )

        val result = WorkplaceVerifier.evaluate(
            settings = settings,
            currentLat = 41.0500, // far away
            currentLon = 28.9784,
            accuracyMeters = 10f,
            rawWifiSsid = "\"ofis_5g\"",
            hasLocationPermission = true,
            isLocationEnabled = true
        )

        assertTrue(result.isAllowed)
        assertFalse(result.isWithinGpsRadius)
        assertTrue(result.isWifiMatched)
        assertEquals("Wi-Fi", result.matchedMethodLabel)
    }

    @Test
    fun evaluate_gpsAndWifi_requiresBoth() {
        val settings = WorkplaceSettings(
            verificationMode = VerificationMode.GPS_AND_WIFI,
            officeLatitude = 41.0082,
            officeLongitude = 28.9784,
            allowedRadiusMeters = 150f,
            allowedWifiSsids = "Ofis_WiFi"
        )

        val onlyGps = WorkplaceVerifier.evaluate(
            settings = settings,
            currentLat = 41.0083,
            currentLon = 28.9784,
            accuracyMeters = 8f,
            rawWifiSsid = "\"Ev_WiFi\"",
            hasLocationPermission = true,
            isLocationEnabled = true
        )
        assertFalse(onlyGps.isAllowed)
        assertTrue(onlyGps.isWithinGpsRadius)
        assertFalse(onlyGps.isWifiMatched)

        val bothOk = WorkplaceVerifier.evaluate(
            settings = settings,
            currentLat = 41.0083,
            currentLon = 28.9784,
            accuracyMeters = 8f,
            rawWifiSsid = "\"Ofis_WiFi\"",
            hasLocationPermission = true,
            isLocationEnabled = true
        )
        assertTrue(bothOk.isAllowed)
        assertEquals("GPS + Wi-Fi", bothOk.matchedMethodLabel)
    }

    @Test
    fun evaluate_unconfiguredWorkplace_isNotAllowed() {
        val result = WorkplaceVerifier.evaluate(
            settings = WorkplaceSettings(),
            currentLat = 41.0082,
            currentLon = 28.9784,
            accuracyMeters = 5f,
            rawWifiSsid = "\"Ofis_WiFi\"",
            hasLocationPermission = true,
            isLocationEnabled = true
        )
        assertFalse(result.isWorkplaceConfigured)
        assertFalse(result.isAllowed)
    }

    @Test
    fun evaluate_gpsRadiusStrictlyCappedAt100Meters() {
        // Even if raw allowedRadiusMeters were 200m, effective limit must be 100m
        val settings = WorkplaceSettings(
            verificationMode = VerificationMode.GPS_ONLY,
            officeLatitude = 41.0000,
            officeLongitude = 29.0000,
            allowedRadiusMeters = 200f
        )

        // ~122m away (0.0011 deg lat) -> must be REJECTED
        val tooFar = WorkplaceVerifier.evaluate(
            settings = settings,
            currentLat = 41.0011,
            currentLon = 29.0000,
            accuracyMeters = 5f,
            rawWifiSsid = null,
            hasLocationPermission = true,
            isLocationEnabled = true
        )
        assertFalse(tooFar.isWithinGpsRadius)
        assertFalse(tooFar.isAllowed)

        // ~78m away (0.0007 deg lat) -> must be ALLOWED (<= 100m)
        val within100m = WorkplaceVerifier.evaluate(
            settings = settings,
            currentLat = 41.0007,
            currentLon = 29.0000,
            accuracyMeters = 5f,
            rawWifiSsid = null,
            hasLocationPermission = true,
            isLocationEnabled = true
        )
        assertTrue(within100m.isWithinGpsRadius)
        assertTrue(within100m.isAllowed)
    }
}
