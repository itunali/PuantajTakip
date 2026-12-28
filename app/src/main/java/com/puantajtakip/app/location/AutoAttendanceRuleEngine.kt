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
 * an automatic check-in or check-out using authoritative GPS time.
 * Supports full 24-hour windows including overnight wrap-around (e.g. 20:00–01:59).
 */
object AutoAttendanceRuleEngine {

    /** Guard against immediate GPS boundary bounce right after arriving (10 minutes) */
    const val MIN_SHIFT_DURATION_FOR_AUTO_EXIT_MILLIS = 10L * 60L * 1_000L

    /** Minimum cooldown after a completed check-out before starting a new automatic shift (4 hours) */
    const val MIN_GAP_BETWEEN_SHIFTS_MILLIS = 4L * 60L * 60L * 1_000L

    fun evaluate(
        event: GeofenceEventType,
        settings: WorkplaceSettings,
        gpsTimestamp: TrustedGpsTimestamp,
        activeShift: AttendanceRecord?,
        hasAnyRecordToday: Boolean = false,
        lastCompletedCheckOutEpochMillis: Long? = null
    ): AutoAttendanceDecision {
        if (!settings.autoTrackingEnabled) {
            return AutoAttendanceDecision.Ignore("Otomatik konum takibi kapalı")
        }

        val gpsHour = gpsTimestamp.zonedInTurkey().hour
        val gpsHourText = gpsHour.toString().padStart(2, '0')

        return when (event) {
            GeofenceEventType.ENTER -> {
                if (activeShift != null) {
                    AutoAttendanceDecision.Ignore("Zaten açık bir mesai kaydı var")
                } else if (lastCompletedCheckOutEpochMillis != null) {
                    val gapSinceLastCheckOut = gpsTimestamp.utcEpochMillis - lastCompletedCheckOutEpochMillis
                    if (gapSinceLastCheckOut < MIN_GAP_BETWEEN_SHIFTS_MILLIS) {
                        AutoAttendanceDecision.Ignore("Önceki mesai çıkışından henüz 4 saat geçmedi")
                    } else if (!isHourWithinWindow(gpsHour, settings.morningAutoStartHour, settings.morningAutoEndHour)) {
                        AutoAttendanceDecision.Ignore(
                            "GPS saati (${gpsHourText}:xx) otomatik giriş aralığı (${formatHourWindow(settings.morningAutoStartHour, settings.morningAutoEndHour)}) dışında"
                        )
                    } else {
                        AutoAttendanceDecision.AutoCheckIn
                    }
                } else if (hasAnyRecordToday) {
                    AutoAttendanceDecision.Ignore("Bugün için zaten giriş kaydı oluşturulmuş")
                } else if (!isHourWithinWindow(gpsHour, settings.morningAutoStartHour, settings.morningAutoEndHour)) {
                    AutoAttendanceDecision.Ignore(
                        "GPS saati (${gpsHourText}:xx) otomatik giriş aralığı (${formatHourWindow(settings.morningAutoStartHour, settings.morningAutoEndHour)}) dışında"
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
                            "GPS saati (${gpsHourText}:xx) otomatik çıkış aralığı (${formatHourWindow(settings.eveningAutoStartHour, settings.eveningAutoEndHour)}) dışında"
                        )
                    } else {
                        AutoAttendanceDecision.AutoCheckOut
                    }
                }
            }
        }
    }

    fun isHourWithinWindow(hour: Int, startHour: Int, endHour: Int): Boolean {
        val h = hour.coerceIn(0, 23)
        val s = startHour.coerceIn(0, 23)
        val e = endHour.coerceIn(0, 23)
        return if (s <= e) {
            h in s..e
        } else {
            // Supports overnight windows such as 20..01 or 22..06
            h >= s || h <= e
        }
    }

    fun formatHourWindow(startHour: Int, endHour: Int): String {
        val s = startHour.coerceIn(0, 23).toString().padStart(2, '0')
        val e = endHour.coerceIn(0, 23).toString().padStart(2, '0')
        return "$s:00–$e:59"
    }
}
