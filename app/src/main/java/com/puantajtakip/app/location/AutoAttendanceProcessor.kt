package com.puantajtakip.app.location

import android.content.Context
import com.puantajtakip.app.data.AttendanceRepository
import com.puantajtakip.app.data.local.PuantajDatabase
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.SettingsRepository
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.time.TrustedGpsClock
import com.puantajtakip.app.time.TrustedGpsTimestamp
import com.puantajtakip.app.worker.AutoAttendanceNotificationHelper
import kotlin.math.roundToInt

data class AutoCheckOutcome(
    val recorded: Boolean,
    val record: AttendanceRecord? = null,
    val shouldScheduleApproachFollowUp: Boolean = false,
    val messageTr: String
)

/**
 * Evaluates current GPS/Wi-Fi state and trusted GPS satellite clock to perform
 * automatic morning check-in and evening check-out with silent notifications.
 *
 * Works identically whether invoked from:
 * - Outer Geofence wakeup (via WorkManager)
 * - Periodic 15-minute background WorkManager check
 * - Foreground app open / manual refresh
 */
class AutoAttendanceProcessor(private val context: Context) {

    private val settingsRepo = SettingsRepository(context)
    private val attendanceRepo = AttendanceRepository(PuantajDatabase.getInstance(context).attendanceDao())
    private val gpsClock = TrustedGpsClock(context)
    private val sensorMonitor = LocationWifiMonitor(context, gpsClock)
    private val logStore = AutoAttendanceLogStore(context)

    /**
     * Reads fresh high-accuracy GPS + Wi-Fi sensors and evaluates automatic check-in/out.
     * Holds a short partial wake lock so the CPU cannot sleep mid-GPS read while in a pocket.
     */
    suspend fun evaluateFromFreshSensors(
        sourceLabel: String,
        hintEvent: GeofenceEventType? = null,
        fallbackLat: Double? = null,
        fallbackLon: Double? = null,
        directLocation: android.location.Location? = null
    ): AutoCheckOutcome {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        val wakeLock = pm?.newWakeLock(
            android.os.PowerManager.PARTIAL_WAKE_LOCK,
            "PuantajTakip:AutoEvalLock"
        )?.apply {
            setReferenceCounted(false)
            runCatching { acquire(30_000L) }
        }

        return try {
            val settings = settingsRepo.getSettings()
            if (!settings.autoTrackingEnabled) {
                return AutoCheckOutcome(false, messageTr = "Otomatik takip kapalı")
            }
            if (!settings.isWorkplaceConfiguredForMode) {
                val msg = "İşyeri konumu/Wi-Fi tanımlanmamış"
                logStore.append(sourceLabel, msg)
                return AutoCheckOutcome(false, messageTr = msg)
            }

            val reading = sensorMonitor.readSensors(
                preferFreshGpsTime = true,
                freshLocationTimeoutMillis = 12_000L,
                maxLastLocationAgeMillis = AutoTrackingPolicy.MAX_FRESH_LAST_LOCATION_AGE_MILLIS,
                directLocation = directLocation
            )
            val usedFallback = reading.latitude == null && fallbackLat != null && fallbackLon != null
            val lat = reading.latitude ?: fallbackLat
            val lon = reading.longitude ?: fallbackLon
            val accuracy = if (usedFallback) null else reading.accuracyMeters

            val snapshot = WorkplaceVerifier.evaluate(
                settings = settings,
                currentLat = lat,
                currentLon = lon,
                accuracyMeters = accuracy,
                rawWifiSsid = reading.wifiSsid,
                hasLocationPermission = reading.hasLocationPermission,
                isLocationEnabled = reading.isLocationEnabled
            )

            val trustedTime = reading.gpsTimestamp
                ?: gpsClock.obtainTrustedTime(preferFreshFix = true, timeoutMillis = 12_000L)

            evaluateSnapshot(
                sourceLabel = if (usedFallback) "$sourceLabel (Tetik konumu)" else sourceLabel,
                settings = settings,
                snapshot = snapshot,
                trustedTime = trustedTime,
                hintEvent = hintEvent
            )
        } finally {
            wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        }
    }

    /**
     * Evaluates an already-fetched [VerificationSnapshot] + [TrustedGpsTimestamp]
     * (used by foreground ViewModel refresh to avoid double sensor polling).
     */
    suspend fun evaluateSnapshot(
        sourceLabel: String,
        settings: WorkplaceSettings,
        snapshot: VerificationSnapshot,
        trustedTime: TrustedGpsTimestamp?,
        hintEvent: GeofenceEventType? = null
    ): AutoCheckOutcome {
        if (!settings.autoTrackingEnabled || !settings.isWorkplaceConfiguredForMode) {
            return AutoCheckOutcome(false, messageTr = "Otomatik takip aktif değil")
        }

        if (!snapshot.hasLocationPermission || !snapshot.isLocationEnabled) {
            val msg = if (!snapshot.hasLocationPermission) "Konum izni yok" else "GPS/Konum kapalı"
            logStore.append(sourceLabel, msg)
            return AutoCheckOutcome(false, messageTr = msg)
        }

        if (trustedTime == null) {
            val msg = "GPS uydu saati alınamadı (telefon saatine güvenilmez)"
            logStore.append(sourceLabel, msg)
            return AutoCheckOutcome(false, messageTr = msg)
        }

        val todayInTurkey = trustedTime.zonedInTurkey().toLocalDate()
        val activeShift = attendanceRepo.getActiveShift()
        val hasAnyRecordToday = attendanceRepo.hasAnyRecordForDate(todayInTurkey)
        val lastCompleted = attendanceRepo.getLatestCompletedRecord()
        val recentlyCheckedOut = lastCompleted?.checkOutEpochMillis?.let {
            (trustedTime.utcEpochMillis - it) < AutoAttendanceRuleEngine.MIN_GAP_BETWEEN_SHIFTS_MILLIS
        } ?: false

        val dist = snapshot.distanceMeters
        val maxRadius = settings.effectiveRadiusMeters

        // Determine effective presence event strictly using <= 100m GPS and/or Wi-Fi verification
        val reliableExit = activeShift != null && AutoTrackingPolicy.isReliableForAutoExit(
            distanceMeters = dist,
            accuracyMeters = snapshot.accuracyMeters,
            maxRadiusMeters = maxRadius,
            isWifiMatched = snapshot.isWifiMatched,
            hasExitHint = hintEvent == GeofenceEventType.EXIT
        )
        val effectiveEvent: GeofenceEventType? = when {
            snapshot.isAllowed -> GeofenceEventType.ENTER
            reliableExit -> GeofenceEventType.EXIT
            else -> null
        }

        if (effectiveEvent == null) {
            // If woken by outer 150m Geofence ENTER while walking toward the inner zone (<= 100m), request a follow-up check
            val approachingSite = hintEvent == GeofenceEventType.ENTER &&
                activeShift == null &&
                !recentlyCheckedOut &&
                dist != null &&
                dist <= WorkplaceGeofenceManager.OUTER_WAKEUP_RADIUS_METERS * 1.5

            val distStr = dist?.let { "${it.roundToInt()} m (sınır: ${maxRadius.roundToInt()} m)" } ?: "GPS yok"
            val accStr = snapshot.accuracyMeters?.let { ", ±${it.roundToInt()} m" } ?: ""
            val wifiStr = snapshot.connectedWifiSsid?.let { ", Wi-Fi: $it" } ?: ""
            val msg = if (approachingSite) {
                "İşyerine yaklaşılıyor ($distStr$accStr$wifiStr) — 90 sn sonra tekrar kontrol edilecek"
            } else {
                "Alan dışı / beklemede ($distStr$accStr$wifiStr)"
            }
            logStore.append(sourceLabel, msg, trustedTime.utcEpochMillis)
            return AutoCheckOutcome(
                recorded = false,
                shouldScheduleApproachFollowUp = approachingSite,
                messageTr = msg
            )
        }

        val decision = AutoAttendanceRuleEngine.evaluate(
            event = effectiveEvent,
            settings = settings,
            gpsTimestamp = trustedTime,
            activeShift = activeShift,
            hasAnyRecordToday = hasAnyRecordToday,
            lastCompletedCheckOutEpochMillis = lastCompleted?.checkOutEpochMillis
        )

        return when (decision) {
            AutoAttendanceDecision.AutoCheckIn -> {
                val method = "${snapshot.matchedMethodLabel.ifBlank { "GPS" }} (Otomatik)"
                val detail = snapshot.matchedDetail.ifBlank {
                    dist?.let { "Otomatik GPS (${it.roundToInt()} m)" } ?: "Otomatik Giriş"
                }
                val record = attendanceRepo.checkIn(
                    gpsTimestamp = trustedTime,
                    method = method,
                    detail = detail,
                    isAutomatic = true
                )
                AutoAttendanceNotificationHelper.showSilentCheckInNotification(context, record)
                val msg = "Otomatik giriş kaydedildi (${record.formattedCheckInTime()} • $detail)"
                logStore.append(sourceLabel, msg, trustedTime.utcEpochMillis)
                com.puantajtakip.app.widget.PuantajWidgetProvider.updateAllWidgets(
                    context,
                    statusOverride = "Oto. giriş: ${record.formattedCheckInTime()}"
                )
                AutoCheckOutcome(recorded = true, record = record, messageTr = msg)
            }

            AutoAttendanceDecision.AutoCheckOut -> {
                val detail = dist?.let { "Otomatik GPS Çıkış (${it.roundToInt()} m)" }
                    ?: "Otomatik Alan Çıkışı"
                val record = attendanceRepo.checkOut(
                    gpsTimestamp = trustedTime,
                    method = "GPS (Otomatik)",
                    detail = detail,
                    isAutomatic = true
                )
                AutoAttendanceNotificationHelper.showSilentCheckOutNotification(context, record)
                val msg = "Otomatik çıkış kaydedildi (${record.formattedCheckOutTime()} • $detail)"
                logStore.append(sourceLabel, msg, trustedTime.utcEpochMillis)
                com.puantajtakip.app.widget.PuantajWidgetProvider.updateAllWidgets(
                    context,
                    statusOverride = "Oto. çıkış: ${record.formattedCheckOutTime()}"
                )
                AutoCheckOutcome(recorded = true, record = record, messageTr = msg)
            }

            is AutoAttendanceDecision.Ignore -> {
                logStore.append(sourceLabel, decision.reason, trustedTime.utcEpochMillis)
                AutoCheckOutcome(recorded = false, messageTr = decision.reason)
            }
        }
    }
}
