package com.puantajtakip.app.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TrustedGpsClockTest {

    @Test
    fun parseNmeaRmc_validActiveSentence_extractsExactUtcEpoch() {
        // 26 Dec 2026 06:00:00.000 UTC = 09:00:00 Europe/Istanbul (UTC+3)
        val sentence = "\$GNRMC,060000.000,A,4100.4920,N,02858.7040,E,0.00,0.00,261226,,,A*7E"
        val parsed = NmeaTimeParser.parseUtcEpochMillis(sentence)
        val expected = Instant.parse("2026-12-26T06:00:00Z").toEpochMilli()
        assertEquals(expected, parsed)
    }

    @Test
    fun parseNmeaRmc_voidStatus_returnsNull() {
        val sentence = "\$GPRMC,060000.000,V,,,,,0.00,0.00,261226,,,N*40"
        assertNull(NmeaTimeParser.parseUtcEpochMillis(sentence))
    }

    @Test
    fun parseNmeaZda_validSentence_extractsExactUtcEpoch() {
        val sentence = "\$GNZDA,151230.50,26,12,2026,00,00*6B"
        val parsed = NmeaTimeParser.parseUtcEpochMillis(sentence)
        val expected = Instant.parse("2026-12-26T15:12:30.500Z").toEpochMilli()
        assertEquals(expected, parsed)
    }

    @Test
    fun gpsTimeAnchor_computesMonotonicOffsetIgnoringPhoneClockChanges() {
        val gpsStartUtc = Instant.parse("2026-12-26T06:00:00Z").toEpochMilli()
        val anchor = GpsTimeAnchor(
            gpsUtcEpochMillis = gpsStartUtc,
            anchorElapsedRealtimeMillis = 100_000L,
            bootCount = 7
        )

        // 2 hours later in kernel monotonic elapsedRealtime
        val twoHoursMs = 2L * 60L * 60L * 1_000L
        val computed = anchor.computeCurrentUtcMillis(
            currentElapsedRealtimeMillis = 100_000L + twoHoursMs,
            currentBootCount = 7
        )
        assertNotNull(computed)
        assertEquals(gpsStartUtc + twoHoursMs, computed)

        // 30 hours later (overnight next workday) within the same boot remains valid
        val thirtyHoursMs = 30L * 60L * 60L * 1_000L
        val nextDayComputed = anchor.computeCurrentUtcMillis(
            currentElapsedRealtimeMillis = 100_000L + thirtyHoursMs,
            currentBootCount = 7
        )
        assertEquals(gpsStartUtc + thirtyHoursMs, nextDayComputed)

        // Reboot invalidates anchor
        assertNull(
            anchor.computeCurrentUtcMillis(
                currentElapsedRealtimeMillis = 200_000L,
                currentBootCount = 8
            )
        )
    }

    @Test
    fun trustedTimestamp_detectsPhoneClockTamperingAndConvertsToTurkeyTime() {
        val utcMillis = Instant.parse("2026-12-26T06:15:00Z").toEpochMilli()
        val tampered = TrustedGpsTimestamp(
            utcEpochMillis = utcMillis,
            source = GpsTimeSource.LIVE_NMEA_SATELLITE,
            clockDriftMillis = 3_600_000L // phone clock is off by 1 hour
        )
        assertTrue(tampered.isPhoneClockTampered)
        assertEquals(9, tampered.zonedInTurkey().hour)
        assertEquals(15, tampered.zonedInTurkey().minute)

        val synced = tampered.copy(clockDriftMillis = 2_000L)
        assertFalse(synced.isPhoneClockTampered)
    }
}
