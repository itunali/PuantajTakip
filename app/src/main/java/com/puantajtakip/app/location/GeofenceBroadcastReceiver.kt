package com.puantajtakip.app.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.puantajtakip.app.worker.AutoAttendanceWorkScheduler

/**
 * Lightweight BroadcastReceiver that immediately hands off Geofence ENTER/EXIT events
 * to WorkManager ([AutoAttendanceWorkScheduler]) so GNSS satellite lock and fresh
 * high-accuracy GPS polling never hit BroadcastReceiver's 10-second timeout.
 */
class GeofenceBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val geofencingEvent = GeofencingEvent.fromIntent(intent) ?: return
        if (geofencingEvent.hasError()) return

        val eventType = when (geofencingEvent.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> GeofenceEventType.ENTER
            Geofence.GEOFENCE_TRANSITION_EXIT -> GeofenceEventType.EXIT
            else -> return
        }

        val loc = geofencingEvent.triggeringLocation
        AutoAttendanceWorkScheduler.enqueueImmediateFromGeofence(
            context = context.applicationContext,
            eventType = eventType,
            triggerLat = loc?.latitude,
            triggerLon = loc?.longitude
        )
    }
}
