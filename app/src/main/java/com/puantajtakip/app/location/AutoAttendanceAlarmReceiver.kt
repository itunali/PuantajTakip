package com.puantajtakip.app.location

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import com.puantajtakip.app.data.settings.SettingsRepository
import com.puantajtakip.app.data.settings.WorkplaceSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Doze-proof wakeup receiver driven by [AlarmManager.setAndAllowWhileIdle].
 * Unlike WorkManager periodic jobs (which Android defers indefinitely while a phone sits
 * locked in a pocket during Doze), setAndAllowWhileIdle wakes the app periodically so
 * automatic check-in/check-out works without requiring screen unlock.
 */
class AutoAttendanceAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_PERIODIC_ALARM && action != ACTION_FOLLOWUP_ALARM) return

        val appContext = context.applicationContext
        val isFollowUp = action == ACTION_FOLLOWUP_ALARM
        val attempt = intent.getIntExtra(EXTRA_ATTEMPT, 1)
        val hintName = intent.getStringExtra(EXTRA_HINT_EVENT)
        val hintEvent = hintName?.let { runCatching { GeofenceEventType.valueOf(it) }.getOrNull() }
        val source = if (isFollowUp) "Doze Takip #$attempt" else "Arka Plan Alarm"

        val pendingResult = goAsync()
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "PuantajTakip:AlarmCheckLock"
        )?.apply {
            setReferenceCounted(false)
            runCatching { acquire(WAKE_LOCK_TIMEOUT_MS) }
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsRepository(appContext).getSettings()
                if (!isFollowUp) {
                    AutoAttendanceAlarmScheduler.syncHeartbeat(appContext, settings)
                }
                if (settings.autoTrackingEnabled && settings.isWorkplaceConfiguredForMode) {
                    // Best-effort revive of the foreground tracking service when battery exemption allows it
                    if (AutoTrackingService.canStartFromBackground(appContext)) {
                        AutoTrackingService.sync(appContext, settings, fromForeground = false)
                    }

                    val outcome = AutoAttendanceProcessor(appContext).evaluateFromFreshSensors(
                        sourceLabel = source,
                        hintEvent = hintEvent
                    )
                    if (outcome.shouldScheduleApproachFollowUp && attempt < MAX_FOLLOWUPS) {
                        AutoAttendanceAlarmScheduler.scheduleFollowUp(
                            context = appContext,
                            attempt = attempt + 1,
                            hintEvent = GeofenceEventType.ENTER
                        )
                    }
                }
            } finally {
                wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_PERIODIC_ALARM = "com.puantajtakip.app.ACTION_AUTO_ATTENDANCE_ALARM"
        const val ACTION_FOLLOWUP_ALARM = "com.puantajtakip.app.ACTION_AUTO_ATTENDANCE_FOLLOWUP"
        const val EXTRA_ATTEMPT = "extra_attempt"
        const val EXTRA_HINT_EVENT = "extra_hint_event"
        private const val WAKE_LOCK_TIMEOUT_MS = 35_000L
        private const val MAX_FOLLOWUPS = 3
    }
}

object AutoAttendanceAlarmScheduler {
    private const val HEARTBEAT_INTERVAL_MS = 10L * 60L * 1_000L
    private const val FOLLOWUP_DELAY_MS = 90L * 1_000L
    private const val REQUEST_CODE_PERIODIC = 4301
    private const val REQUEST_CODE_FOLLOWUP = 4302

    fun syncHeartbeat(context: Context, settings: WorkplaceSettings) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(
            context = context,
            requestCode = REQUEST_CODE_PERIODIC,
            action = AutoAttendanceAlarmReceiver.ACTION_PERIODIC_ALARM
        )
        if (!settings.autoTrackingEnabled || !settings.isWorkplaceConfiguredForMode) {
            am.cancel(pi)
            return
        }
        val triggerAt = SystemClock.elapsedRealtime() + HEARTBEAT_INTERVAL_MS
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
        }
    }

    fun scheduleFollowUp(
        context: Context,
        attempt: Int = 1,
        hintEvent: GeofenceEventType = GeofenceEventType.ENTER
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, AutoAttendanceAlarmReceiver::class.java).apply {
            action = AutoAttendanceAlarmReceiver.ACTION_FOLLOWUP_ALARM
            putExtra(AutoAttendanceAlarmReceiver.EXTRA_ATTEMPT, attempt)
            putExtra(AutoAttendanceAlarmReceiver.EXTRA_HINT_EVENT, hintEvent.name)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_FOLLOWUP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = SystemClock.elapsedRealtime() + FOLLOWUP_DELAY_MS
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
        }
    }

    fun cancelFollowUp(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(
            context = context,
            requestCode = REQUEST_CODE_FOLLOWUP,
            action = AutoAttendanceAlarmReceiver.ACTION_FOLLOWUP_ALARM
        )
        am.cancel(pi)
    }

    private fun buildPendingIntent(
        context: Context,
        requestCode: Int,
        action: String
    ): PendingIntent {
        val intent = Intent(context, AutoAttendanceAlarmReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
