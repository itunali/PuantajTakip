package com.puantajtakip.app.worker

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.location.AutoAttendanceAlarmScheduler
import com.puantajtakip.app.location.AutoAttendanceProcessor
import com.puantajtakip.app.location.GeofenceEventType
import java.util.concurrent.TimeUnit

/**
 * Background worker that safely polls fresh high-accuracy GPS + Wi-Fi + GNSS satellite clock
 * without hitting BroadcastReceiver's 10-second timeout.
 */
class AutoAttendanceWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = AutoAttendanceNotificationHelper.buildTrackingNotification(
            context = applicationContext,
            statusText = "Konum ve GPS uydu saati kontrol ediliyor..."
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                AutoAttendanceNotificationHelper.TRACKING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            ForegroundInfo(
                AutoAttendanceNotificationHelper.TRACKING_NOTIFICATION_ID,
                notification
            )
        }
    }

    override suspend fun doWork(): Result {
        val source = inputData.getString(KEY_SOURCE) ?: "Periyodik Kontrol"
        val hintName = inputData.getString(KEY_HINT_EVENT)
        val hintEvent = hintName?.let { runCatching { GeofenceEventType.valueOf(it) }.getOrNull() }
        val hasLat = inputData.keyValueMap.containsKey(KEY_FALLBACK_LAT)
        val hasLon = inputData.keyValueMap.containsKey(KEY_FALLBACK_LON)
        val fallbackLat = if (hasLat) inputData.getDouble(KEY_FALLBACK_LAT, 0.0) else null
        val fallbackLon = if (hasLon) inputData.getDouble(KEY_FALLBACK_LON, 0.0) else null
        val attempt = inputData.getInt(KEY_FOLLOWUP_ATTEMPT, 0)

        val outcome = AutoAttendanceProcessor(applicationContext).evaluateFromFreshSensors(
            sourceLabel = source,
            hintEvent = hintEvent,
            fallbackLat = fallbackLat,
            fallbackLon = fallbackLon
        )

        // When approaching via the 150m outer geofence, schedule up to 2 short follow-up checks (90s apart)
        // using both AlarmManager.setAndAllowWhileIdle (Doze-proof) and WorkManager.
        if (outcome.shouldScheduleApproachFollowUp && attempt < MAX_APPROACH_FOLLOWUPS) {
            AutoAttendanceAlarmScheduler.scheduleFollowUp(
                context = applicationContext,
                attempt = attempt + 1,
                hintEvent = GeofenceEventType.ENTER
            )
            AutoAttendanceWorkScheduler.scheduleApproachFollowUp(
                context = applicationContext,
                nextAttempt = attempt + 1
            )
        }

        return Result.success()
    }

    companion object {
        const val KEY_SOURCE = "source"
        const val KEY_HINT_EVENT = "hint_event"
        const val KEY_FALLBACK_LAT = "fallback_lat"
        const val KEY_FALLBACK_LON = "fallback_lon"
        const val KEY_FOLLOWUP_ATTEMPT = "followup_attempt"
        private const val MAX_APPROACH_FOLLOWUPS = 2
    }
}

object AutoAttendanceWorkScheduler {
    private const val PERIODIC_WORK_NAME = "auto_attendance_periodic_gps_check"
    private const val GEOFENCE_WORK_NAME = "auto_attendance_geofence_immediate"
    private const val FOLLOWUP_WORK_NAME = "auto_attendance_approach_followup"

    fun enqueueImmediateFromGeofence(
        context: Context,
        eventType: GeofenceEventType,
        triggerLat: Double?,
        triggerLon: Double?
    ) {
        val dataBuilder = Data.Builder()
            .putString(
                AutoAttendanceWorker.KEY_SOURCE,
                if (eventType == GeofenceEventType.ENTER) "Geofence Giriş" else "Geofence Çıkış"
            )
            .putString(AutoAttendanceWorker.KEY_HINT_EVENT, eventType.name)
            .putInt(AutoAttendanceWorker.KEY_FOLLOWUP_ATTEMPT, 0)

        if (triggerLat != null && triggerLon != null) {
            dataBuilder.putDouble(AutoAttendanceWorker.KEY_FALLBACK_LAT, triggerLat)
            dataBuilder.putDouble(AutoAttendanceWorker.KEY_FALLBACK_LON, triggerLon)
        }

        val request = OneTimeWorkRequestBuilder<AutoAttendanceWorker>()
            .setInputData(dataBuilder.build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            GEOFENCE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun scheduleApproachFollowUp(context: Context, nextAttempt: Int) {
        val data = Data.Builder()
            .putString(AutoAttendanceWorker.KEY_SOURCE, "Yaklaşma Takibi #$nextAttempt")
            .putString(AutoAttendanceWorker.KEY_HINT_EVENT, GeofenceEventType.ENTER.name)
            .putInt(AutoAttendanceWorker.KEY_FOLLOWUP_ATTEMPT, nextAttempt)
            .build()

        val request = OneTimeWorkRequestBuilder<AutoAttendanceWorker>()
            .setInitialDelay(90L, TimeUnit.SECONDS)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            FOLLOWUP_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun syncPeriodicMonitor(context: Context, settings: WorkplaceSettings) {
        val wm = WorkManager.getInstance(context)
        if (!settings.autoTrackingEnabled || !settings.isWorkplaceConfiguredForMode) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }

        val data = Data.Builder()
            .putString(AutoAttendanceWorker.KEY_SOURCE, "Periyodik Kontrol")
            .build()

        val periodicRequest = PeriodicWorkRequestBuilder<AutoAttendanceWorker>(
            15L,
            TimeUnit.MINUTES
        )
            .setInputData(data)
            .build()

        // KEEP avoids resetting the 15-minute timer every time the user opens the app.
        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicRequest
        )
    }
}
