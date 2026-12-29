package com.puantajtakip.app.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import com.puantajtakip.app.data.settings.SettingsRepository
import com.puantajtakip.app.worker.AutoAttendanceWorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Lightweight BroadcastReceiver that logs Geofence ENTER/DWELL/EXIT transitions and
 * immediately hands them off to [AutoTrackingService] (when allowed) and WorkManager
 * ([AutoAttendanceWorkScheduler]) so GNSS lock and GPS polling survive pocket/Doze states.
 */
class GeofenceBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WorkplaceGeofenceManager.ACTION_GEOFENCE_EVENT) return

        val appContext = context.applicationContext
        val geofencingEvent = GeofencingEvent.fromIntent(intent) ?: return
        val logStore = AutoAttendanceLogStore(appContext)

        if (geofencingEvent.hasError()) {
            val errorText = GeofenceStatusCodes.getStatusCodeString(geofencingEvent.errorCode)
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    logStore.append("Geofence Hata", "$errorText (${geofencingEvent.errorCode})")
                } finally {
                    pending.finish()
                }
            }
            return
        }

        val (eventType, label) = when (geofencingEvent.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> GeofenceEventType.ENTER to "ENTER"
            Geofence.GEOFENCE_TRANSITION_DWELL -> GeofenceEventType.ENTER to "DWELL"
            Geofence.GEOFENCE_TRANSITION_EXIT -> GeofenceEventType.EXIT to "EXIT"
            else -> return
        }

        val loc = geofencingEvent.triggeringLocation
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val accText = loc?.accuracy?.let { "±${it.roundToInt()} m" } ?: "konum yok"
                logStore.append("Geofence $label", "Tetiklendi ($accText)")
                val settings = SettingsRepository(appContext).getSettings()
                val handedToService = AutoTrackingService.sync(
                    context = appContext,
                    settings = settings,
                    fromForeground = false,
                    hintEvent = eventType,
                    fallbackLat = loc?.latitude,
                    fallbackLon = loc?.longitude
                )
                if (!handedToService) {
                    AutoAttendanceWorkScheduler.enqueueImmediateFromGeofence(
                        context = appContext,
                        eventType = eventType,
                        triggerLat = loc?.latitude,
                        triggerLon = loc?.longitude
                    )
                }
                // Always arm a short Doze-proof follow-up on EXIT/ENTER if service couldn't start
                if (!handedToService) {
                    AutoAttendanceAlarmScheduler.scheduleFollowUp(
                        context = appContext,
                        attempt = 1,
                        hintEvent = eventType
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }
}
