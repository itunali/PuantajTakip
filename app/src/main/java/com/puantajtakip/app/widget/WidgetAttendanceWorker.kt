package com.puantajtakip.app.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.puantajtakip.app.data.AttendanceRepository
import com.puantajtakip.app.data.local.PuantajDatabase
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.SettingsRepository
import com.puantajtakip.app.location.AutoAttendanceLogStore
import com.puantajtakip.app.location.LocationWifiMonitor
import com.puantajtakip.app.location.WorkplaceVerifier
import com.puantajtakip.app.time.TrustedGpsClock
import com.puantajtakip.app.worker.AutoAttendanceNotificationHelper
import kotlin.math.roundToInt

/**
 * Handles home screen widget toggle taps asynchronously via WorkManager so fresh
 * GPS / Wi-Fi verification and GNSS satellite time reading never hit BroadcastReceiver's
 * 10-second timeout.
 */
class WidgetAttendanceWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val settingsRepo = SettingsRepository(ctx)
        val attendanceRepo = AttendanceRepository(PuantajDatabase.getInstance(ctx).attendanceDao())
        val gpsClock = TrustedGpsClock(ctx)
        val sensorMonitor = LocationWifiMonitor(ctx, gpsClock)
        val logStore = AutoAttendanceLogStore(ctx)

        val settings = settingsRepo.getSettings()
        val activeShift = attendanceRepo.getActiveShift()

        val reading = sensorMonitor.readSensors(preferFreshGpsTime = true)
        val snapshot = WorkplaceVerifier.evaluate(
            settings = settings,
            currentLat = reading.latitude,
            currentLon = reading.longitude,
            accuracyMeters = reading.accuracyMeters,
            rawWifiSsid = reading.wifiSsid,
            hasLocationPermission = reading.hasLocationPermission,
            isLocationEnabled = reading.isLocationEnabled
        )

        if (!snapshot.isAllowed) {
            val shortReason = when {
                !snapshot.isWorkplaceConfigured -> "Önce Yönetici sekmesinden işyeri ayarlayın"
                !snapshot.hasLocationPermission -> "Konum izni gerekli (uygulamayı açın)"
                !snapshot.isLocationEnabled -> "GPS kapalı — konumu açın"
                snapshot.distanceMeters != null ->
                    "Alan dışı (${snapshot.distanceMeters.roundToInt()} m / maks. ${settings.effectiveRadiusMeters.roundToInt()} m)"
                else -> "İşyeri GPS / Wi-Fi doğrulanamadı"
            }
            logStore.append("Widget", shortReason, reading.gpsTimestamp?.utcEpochMillis)
            PuantajWidgetProvider.updateAllWidgets(ctx, statusOverride = shortReason)
            AutoAttendanceNotificationHelper.showSilentWidgetNotification(
                context = ctx,
                title = "İşlem Yapılamadı",
                message = shortReason
            )
            return Result.success()
        }

        val trustedTime = reading.gpsTimestamp ?: gpsClock.obtainTrustedTime(preferFreshFix = true, timeoutMillis = 10_000L)
        if (trustedTime == null) {
            val msg = "GPS uydu saati alınamadı"
            logStore.append("Widget", msg)
            PuantajWidgetProvider.updateAllWidgets(ctx, statusOverride = msg)
            AutoAttendanceNotificationHelper.showSilentWidgetNotification(
                context = ctx,
                title = "GPS Saati Alınamadı",
                message = "Telefon saatine güvenilmediği için kayıt yapılmadı. Açık alanda tekrar deneyin."
            )
            return Result.success()
        }

        return try {
            if (activeShift == null) {
                val record = attendanceRepo.checkIn(
                    gpsTimestamp = trustedTime,
                    method = snapshot.matchedMethodLabel,
                    detail = snapshot.matchedDetail,
                    isAutomatic = false
                )
                val statusMsg = "Giriş kaydedildi: ${record.formattedCheckInTime()} (${record.checkInMethod})"
                logStore.append("Widget", statusMsg, trustedTime.utcEpochMillis)
                PuantajWidgetProvider.updateAllWidgets(ctx, statusOverride = statusMsg)
                AutoAttendanceNotificationHelper.showSilentWidgetNotification(
                    context = ctx,
                    title = "Sabah Giriş Kaydedildi (${record.formattedCheckInTime()})",
                    message = "${record.checkInMethod} • ${trustedTime.source.labelTr}"
                )
            } else {
                val record = attendanceRepo.checkOut(
                    gpsTimestamp = trustedTime,
                    method = snapshot.matchedMethodLabel,
                    detail = snapshot.matchedDetail,
                    isAutomatic = false
                )
                val durText = record.durationMinutes?.let { AttendanceRecord.formatDuration(it) } ?: ""
                val statusMsg = "Çıkış: ${record.formattedCheckOutTime()} • $durText"
                logStore.append("Widget", statusMsg, trustedTime.utcEpochMillis)
                PuantajWidgetProvider.updateAllWidgets(ctx, statusOverride = statusMsg)
                AutoAttendanceNotificationHelper.showSilentWidgetNotification(
                    context = ctx,
                    title = "Akşam Çıkış Kaydedildi (${record.formattedCheckOutTime()})",
                    message = "Süre: $durText • ${record.checkOutMethod ?: snapshot.matchedMethodLabel} • ${trustedTime.source.labelTr}"
                )
            }
            Result.success()
        } catch (e: Exception) {
            val err = e.message ?: "Kayıt sırasında hata oluştu"
            logStore.append("Widget", err, trustedTime.utcEpochMillis)
            PuantajWidgetProvider.updateAllWidgets(ctx, statusOverride = err)
            Result.success()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "widget_toggle_attendance_work"

        fun enqueueToggle(context: Context) {
            val request = OneTimeWorkRequestBuilder<WidgetAttendanceWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
