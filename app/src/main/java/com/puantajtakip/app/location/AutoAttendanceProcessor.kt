package com.puantajtakip.app.location

import android.content.Context
import android.location.Location
import com.puantajtakip.app.data.AttendanceRepository
import com.puantajtakip.app.data.local.PuantajDatabase
import com.puantajtakip.app.data.settings.SettingsRepository
import com.puantajtakip.app.time.TrustedGpsClock
import com.puantajtakip.app.worker.AutoAttendanceNotificationHelper
import kotlin.math.roundToInt

/**
 * Processes geofence ENTER/EXIT events using strictly trusted GPS satellite time
 * and fires silent notifications upon recording automatic check-in or check-out.
 */
class AutoAttendanceProcessor(private val context: Context) {

    private val settingsRepo = SettingsRepository(context)
    private val attendanceRepo = AttendanceRepository(PuantajDatabase.getInstance(context).attendanceDao())
    private val gpsClock = TrustedGpsClock(context)

    suspend fun handleGeofenceTransition(
        eventType: GeofenceEventType,
        triggeringLocation: Location?
    ): String {
        val settings = settingsRepo.getSettings()
        if (!settings.autoTrackingEnabled) {
            return "Otomatik takip kapalı"
        }

        // 1. Obtain authoritative GPS timestamp (NEVER phone system clock!)
        val trustedTime = triggeringLocation?.let { gpsClock.recordFromGpsLocation(it) }
            ?: gpsClock.obtainTrustedTime(preferFreshFix = true, timeoutMillis = 10_000L)
            ?: return "Güvenilir GPS uydu saati alınamadığı için otomatik kayıt atlandı"

        // 2. Check distance if triggering location is present and enforce strict <= 50m max radius on ENTER
        val maxRadius = settings.effectiveRadiusMeters
        val distanceMeters = if (
            triggeringLocation != null &&
            settings.officeLatitude != null &&
            settings.officeLongitude != null
        ) {
            WorkplaceVerifier.haversineDistanceMeters(
                triggeringLocation.latitude,
                triggeringLocation.longitude,
                settings.officeLatitude,
                settings.officeLongitude
            )
        } else {
            null
        }

        if (eventType == GeofenceEventType.ENTER && distanceMeters != null && distanceMeters > maxRadius) {
            return "İşyeri GPS yarıçapı dışında (${distanceMeters.roundToInt()} m > ${maxRadius.roundToInt()} m)"
        }

        val todayInTurkey = trustedTime.zonedInTurkey().toLocalDate()
        val activeShift = attendanceRepo.getActiveShift()
        val hasAnyRecordToday = attendanceRepo.hasAnyRecordForDate(todayInTurkey)

        val decision = AutoAttendanceRuleEngine.evaluate(
            event = eventType,
            settings = settings,
            gpsTimestamp = trustedTime,
            activeShift = activeShift,
            hasAnyRecordToday = hasAnyRecordToday
        )

        return when (decision) {
            AutoAttendanceDecision.AutoCheckIn -> {
                val detail = distanceMeters?.let { "Otomatik GPS (${it.roundToInt()} m)" }
                    ?: "Otomatik GPS (Alan Girişi)"
                val record = attendanceRepo.checkIn(
                    gpsTimestamp = trustedTime,
                    method = "GPS (Otomatik)",
                    detail = detail,
                    isAutomatic = true
                )
                AutoAttendanceNotificationHelper.showSilentCheckInNotification(context, record)
                "Otomatik giriş kaydedildi (${record.formattedCheckInTime()})"
            }

            AutoAttendanceDecision.AutoCheckOut -> {
                val detail = distanceMeters?.let { "Otomatik GPS (${it.roundToInt()} m)" }
                    ?: "Otomatik GPS (Alan Çıkışı)"
                val record = attendanceRepo.checkOut(
                    gpsTimestamp = trustedTime,
                    method = "GPS (Otomatik)",
                    detail = detail,
                    isAutomatic = true
                )
                AutoAttendanceNotificationHelper.showSilentCheckOutNotification(context, record)
                "Otomatik çıkış kaydedildi (${record.formattedCheckOutTime()})"
            }

            is AutoAttendanceDecision.Ignore -> decision.reason
        }
    }
}
