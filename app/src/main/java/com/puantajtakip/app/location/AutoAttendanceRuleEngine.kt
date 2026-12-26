package com.puantajtakip.app.location

import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.time.TrustedGpsTimestamp

enum class GeofenceEventType {
    ENTER,
    EXIT
}

sealed class AutoAttendanceDecision {
    data object AutoCheckIn : AutoAttendanceDecision()
    data object AutoCheckOut : AutoAttendanceDecision()
    data class Ignore(val reason: String) : AutoAttendanceDecision()
}

/**
 * Pure-Kotlin rule engine deciding whether a geofence ENTER/EXIT event should create
 * an automatic morning check-in or evening check-out using authoritative GPS time.
 */
object AutoAttendanceRuleEngine {

    /** Guard against immediate GPS boundary bounce right after arriving (10 minutes) */
    const val MIN_SHIFT_DURATION_FOR_AUTO_EXIT_MILLIS = 10L * 60L * 1_000L

    fun evaluate(
        event: GeofenceEventType,
        settings: WorkplaceSettings,
        gpsTimestamp: TrustedGpsTimestamp,
        activeShift: AttendanceRecord?,
        hasAnyRecordToday: Boolean
    ): AutoAttendanceDecision {
        if (!settings.autoTrackingEnabled) {
            return AutoAttendanceDecision.Ignore("Otomatik konum takibi kapalı")
        }

        val gpsHour = gpsTimestamp.zonedInTurkey().hour

        return when (event) {
            GeofenceEventType.ENTER -> {
                if (activeShift != null) {
                    AutoAttendanceDecision.Ignore("Zaten açık bir mesai kaydı var")
                } else if (hasAnyRecordToday) {
                    AutoAttendanceDecision.Ignore("Bugün için zaten giriş kaydı oluşturulmuş")
                } else if (!isHourWithinWindow(gpsHour, settings.morningAutoStartHour, settings.morningAutoEndHour)) {
                    AutoAttendanceDecision.Ignore(
                        "GPS saati (${gpsHour}:xx) sabah otomatik giriş aralığı (${settings.morningAutoStartHour}:00-${settings.morningAutoEndHour}:59) dışında"
                    )
                } else {
                    AutoAttendanceDecision.AutoCheckIn
                }
            }

            GeofenceEventType.EXIT -> {
                if (activeShift == null) {
                    AutoAttendanceDecision.Ignore("Çıkış yapılacak açık mesai yok")
                } else {
                    val elapsedSinceCheckIn = gpsTimestamp.utcEpochMillis - activeShift.checkInEpochMillis
                    if (elapsedSinceCheckIn < MIN_SHIFT_DURATION_FOR_AUTO_EXIT_MILLIS) {
                        AutoAttendanceDecision.Ignore("Girişten henüz 10 dakika geçmedi (GPS sıçrama koruması)")
                    } else if (!isHourWithinWindow(gpsHour, settings.eveningAutoStartHour, settings.eveningAutoEndHour)) {
                        AutoAttendanceDecision.Ignore(
                            "GPS saati (${gpsHour}:xx) akşam otomatik çıkış aralığı (${settings.eveningAutoStartHour}:00-${settings.eveningAutoEndHour}:59) dışında"
                        )
                    } else {
                        AutoAttendanceDecision.AutoCheckOut
                    }
                }
            }
        }
    }

    internal fun isHourWithinWindow(hour: Int, startHour: Int, endHour: Int): Boolean {
        val h = hour.coerceIn(0, 23)
        val s = startHour.coerceIn(0, 23)
        val e = endHour.coerceIn(0, 23)
        return if (s <= e) {
            h in s..e
        } else {
            // Supports overnight windows if user configures e.g. 22..06
            h >= s || h <= e
        }
    }
}
