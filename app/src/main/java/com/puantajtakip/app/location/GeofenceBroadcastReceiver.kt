package com.puantajtakip.app.location

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class GeofenceBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val geofencingEvent = GeofencingEvent.fromIntent(intent) ?: return
        if (geofencingEvent.hasError()) return

        val eventType = when (geofencingEvent.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> GeofenceEventType.ENTER
            Geofence.GEOFENCE_TRANSITION_EXIT -> GeofenceEventType.EXIT
            else -> return
        }

        val triggeringLocation = geofencingEvent.triggeringLocation
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                AutoAttendanceProcessor(context.applicationContext)
                    .handleGeofenceTransition(eventType, triggeringLocation)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
