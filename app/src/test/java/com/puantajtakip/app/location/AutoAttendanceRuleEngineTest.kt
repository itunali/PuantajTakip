package com.puantajtakip.app.location

import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.time.GpsTimeSource
import com.puantajtakip.app.time.TrustedGpsTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class AutoAttendanceRuleEngineTest {

    private fun gpsTimestampIstanbul(year: Int, month: Int, day: Int, hour: Int, minute: Int): TrustedGpsTimestamp {
        val utcMillis = LocalDateTime.of(year, month, day, hour, minute)
            .atZone(TrustedGpsTimestamp.TURKEY_ZONE_ID)
            .toInstant()
            .toEpochMilli()
        return TrustedGpsTimestamp(
            utcEpochMillis = utcMillis,
            source = GpsTimeSource.LIVE_GPS_PROVIDER,
            clockDriftMillis = 0L
        )
    }

    @Test
    fun morningEnter_insideWindowWithoutExistingRecord_triggersAutoCheckIn() {
        val settings = WorkplaceSettings(
            autoTrackingEnabled = true,
            morningAutoStartHour = 6,
            morningAutoEndHour = 13
        )
        val ts = gpsTimestampIstanbul(2026, 12, 26, 8, 55)

        val decision = AutoAttendanceRuleEngine.evaluate(
            event = GeofenceEventType.ENTER,
            settings = settings,
            gpsTimestamp = ts,
            activeShift = null,
            hasAnyRecordToday = false
        )
        assertEquals(AutoAttendanceDecision.AutoCheckIn, decision)
    }

    @Test
    fun morningEnter_whenAlreadyCheckedInToday_isIgnored() {
        val settings = WorkplaceSettings(autoTrackingEnabled = true)
        val ts = gpsTimestampIstanbul(2026, 12, 26, 10, 30)

        val decision = AutoAttendanceRuleEngine.evaluate(
            event = GeofenceEventType.ENTER,
            settings = settings,
            gpsTimestamp = ts,
            activeShift = null,
            hasAnyRecordToday = true
        )
        assertTrue(decision is AutoAttendanceDecision.Ignore)
    }

    @Test
    fun lunchExit_outsideEveningWindow_doesNotPrematurelyCheckOut() {
        val settings = WorkplaceSettings(
            autoTrackingEnabled = true,
            eveningAutoStartHour = 15,
            eveningAutoEndHour = 23
        )
        val checkIn = gpsTimestampIstanbul(2026, 12, 26, 9, 0)
        val lunchExit = gpsTimestampIstanbul(2026, 12, 26, 12, 20)
        val openShift = AttendanceRecord(
            id = 1L,
            dateIso = "2026-12-26",
            checkInEpochMillis = checkIn.utcEpochMillis,
            checkInMethod = "GPS (Otomatik)",
            isAutomatic = true
        )

        val decision = AutoAttendanceRuleEngine.evaluate(
            event = GeofenceEventType.EXIT,
            settings = settings,
            gpsTimestamp = lunchExit,
            activeShift = openShift,
            hasAnyRecordToday = true
        )
        assertTrue(decision is AutoAttendanceDecision.Ignore)
    }

    @Test
    fun eveningExit_withOpenShiftInsideWindow_triggersAutoCheckOut() {
        val settings = WorkplaceSettings(
            autoTrackingEnabled = true,
            eveningAutoStartHour = 15,
            eveningAutoEndHour = 23
        )
        val checkIn = gpsTimestampIstanbul(2026, 12, 26, 9, 0)
        val eveningExit = gpsTimestampIstanbul(2026, 12, 26, 18, 12)
        val openShift = AttendanceRecord(
            id = 1L,
            dateIso = "2026-12-26",
            checkInEpochMillis = checkIn.utcEpochMillis,
            checkInMethod = "GPS (Otomatik)",
            isAutomatic = true
        )

        val decision = AutoAttendanceRuleEngine.evaluate(
            event = GeofenceEventType.EXIT,
            settings = settings,
            gpsTimestamp = eveningExit,
            activeShift = openShift,
            hasAnyRecordToday = true
        )
        assertEquals(AutoAttendanceDecision.AutoCheckOut, decision)
    }

    @Test
    fun immediateBounceExitUnderTenMinutes_isIgnored() {
        val settings = WorkplaceSettings(
            autoTrackingEnabled = true,
            eveningAutoStartHour = 8,
            eveningAutoEndHour = 23
        )
        val checkIn = gpsTimestampIstanbul(2026, 12, 26, 9, 0)
        val bounceExit = gpsTimestampIstanbul(2026, 12, 26, 9, 4)
        val openShift = AttendanceRecord(
            id = 1L,
            dateIso = "2026-12-26",
            checkInEpochMillis = checkIn.utcEpochMillis,
            checkInMethod = "GPS (Otomatik)",
            isAutomatic = true
        )

        val decision = AutoAttendanceRuleEngine.evaluate(
            event = GeofenceEventType.EXIT,
            settings = settings,
            gpsTimestamp = bounceExit,
            activeShift = openShift,
            hasAnyRecordToday = true
        )
        assertTrue(decision is AutoAttendanceDecision.Ignore)
    }

    @Test
    fun overnightCheckInWindow_allowsLateNightAndAfterMidnight_ignoresDaytime() {
        val settings = WorkplaceSettings(
            autoTrackingEnabled = true,
            morningAutoStartHour = 20,
            morningAutoEndHour = 1
        )

        val lateNight = gpsTimestampIstanbul(2026, 12, 26, 22, 30)
        assertEquals(
            AutoAttendanceDecision.AutoCheckIn,
            AutoAttendanceRuleEngine.evaluate(GeofenceEventType.ENTER, settings, lateNight, null)
        )

        val afterMidnight = gpsTimestampIstanbul(2026, 12, 27, 0, 45)
        assertEquals(
            AutoAttendanceDecision.AutoCheckIn,
            AutoAttendanceRuleEngine.evaluate(GeofenceEventType.ENTER, settings, afterMidnight, null)
        )

        val daytime = gpsTimestampIstanbul(2026, 12, 27, 14, 0)
        assertTrue(
            AutoAttendanceRuleEngine.evaluate(GeofenceEventType.ENTER, settings, daytime, null) is AutoAttendanceDecision.Ignore
        )
    }

    @Test
    fun overnightShiftExit_nextMorningInsideWindow_triggersAutoCheckOut() {
        val settings = WorkplaceSettings(
            autoTrackingEnabled = true,
            morningAutoStartHour = 20,
            morningAutoEndHour = 1,
            eveningAutoStartHour = 5,
            eveningAutoEndHour = 10
        )
        val checkIn = gpsTimestampIstanbul(2026, 12, 26, 22, 30)
        val morningExit = gpsTimestampIstanbul(2026, 12, 27, 7, 15)
        val openShift = AttendanceRecord(
            id = 2L,
            dateIso = "2026-12-26",
            checkInEpochMillis = checkIn.utcEpochMillis,
            checkInMethod = "GPS (Otomatik)",
            isAutomatic = true
        )

        val decision = AutoAttendanceRuleEngine.evaluate(
            event = GeofenceEventType.EXIT,
            settings = settings,
            gpsTimestamp = morningExit,
            activeShift = openShift,
            hasAnyRecordToday = false
        )
        assertEquals(AutoAttendanceDecision.AutoCheckOut, decision)
    }

    @Test
    fun postMidnightSameCalendarDayNextNightShift_respectsFourHourCooldown() {
        val settings = WorkplaceSettings(
            autoTrackingEnabled = true,
            morningAutoStartHour = 20,
            morningAutoEndHour = 1,
            eveningAutoStartHour = 5,
            eveningAutoEndHour = 10
        )
        // Previous night shift ended at 08:15 on Dec 27 (same calendar date!)
        val prevCheckOut = gpsTimestampIstanbul(2026, 12, 27, 8, 15)

        // New shift arriving at 23:30 on Dec 27 (> 4 hours later) must be allowed even with hasAnyRecordToday = true
        val nextNightEnter = gpsTimestampIstanbul(2026, 12, 27, 23, 30)
        assertEquals(
            AutoAttendanceDecision.AutoCheckIn,
            AutoAttendanceRuleEngine.evaluate(
                event = GeofenceEventType.ENTER,
                settings = settings,
                gpsTimestamp = nextNightEnter,
                activeShift = null,
                hasAnyRecordToday = true,
                lastCompletedCheckOutEpochMillis = prevCheckOut.utcEpochMillis
            )
        )

        // Short cooldown (1 hour after previous check-out) must be ignored
        val oneHourLater = gpsTimestampIstanbul(2026, 12, 27, 9, 15)
        val shortGapSettings = settings.copy(morningAutoStartHour = 0, morningAutoEndHour = 23)
        assertTrue(
            AutoAttendanceRuleEngine.evaluate(
                event = GeofenceEventType.ENTER,
                settings = shortGapSettings,
                gpsTimestamp = oneHourLater,
                activeShift = null,
                hasAnyRecordToday = true,
                lastCompletedCheckOutEpochMillis = prevCheckOut.utcEpochMillis
            ) is AutoAttendanceDecision.Ignore
        )
    }

    @Test
    fun isHourWithinWindow_handlesFull24hSingleHourAndOvernight() {
        // Full 24h window: 00..23
        for (h in 0..23) {
            assertTrue("Hour $h should be inside 00..23", AutoAttendanceRuleEngine.isHourWithinWindow(h, 0, 23))
        }

        // Single hour: 08..08
        assertTrue(AutoAttendanceRuleEngine.isHourWithinWindow(8, 8, 8))
        assertFalse(AutoAttendanceRuleEngine.isHourWithinWindow(7, 8, 8))
        assertFalse(AutoAttendanceRuleEngine.isHourWithinWindow(9, 8, 8))

        // Overnight: 22..06
        assertTrue(AutoAttendanceRuleEngine.isHourWithinWindow(22, 22, 6))
        assertTrue(AutoAttendanceRuleEngine.isHourWithinWindow(23, 22, 6))
        assertTrue(AutoAttendanceRuleEngine.isHourWithinWindow(0, 22, 6))
        assertTrue(AutoAttendanceRuleEngine.isHourWithinWindow(6, 22, 6))
        assertFalse(AutoAttendanceRuleEngine.isHourWithinWindow(7, 22, 6))
        assertFalse(AutoAttendanceRuleEngine.isHourWithinWindow(21, 22, 6))
    }
}
