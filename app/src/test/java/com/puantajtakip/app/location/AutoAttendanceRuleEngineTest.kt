package com.puantajtakip.app.location

import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.time.GpsTimeSource
import com.puantajtakip.app.time.TrustedGpsTimestamp
import org.junit.Assert.assertEquals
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
}
