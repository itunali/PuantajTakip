package com.puantajtakip.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.worker.AutoAttendanceWorkScheduler
import kotlinx.coroutines.tasks.await

enum class GeofenceSyncResult(val statusLabelTr: String) {
    ACTIVE("Otomatik konum takibi aktif (Geofence + 15 dk)"),
    DISABLED("Otomatik takip kapalı"),
    MISSING_GPS_COORDS("Otomatik takip için işyeri GPS konumu gerekli"),
    MISSING_FINE_LOCATION("Konum izni gerekli"),
    MISSING_BACKGROUND_LOCATION("Arka plan konum izni ('Her zaman izin ver') gerekli"),
    FAILED("Geofence kaydedilemedi — 15 dk periyodik takip aktif")
}

class WorkplaceGeofenceManager(private val context: Context) {

    private val geofencingClient: GeofencingClient by lazy {
        LocationServices.getGeofencingClient(context)
    }

    fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    fun hasBackgroundLocationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            hasFineLocationPermission()
        }
    }

    private fun buildGeofencePendingIntent(): PendingIntent {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java).apply {
            action = ACTION_GEOFENCE_EVENT
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, GEOFENCE_REQUEST_CODE, intent, flags)
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val logStore by lazy { AutoAttendanceLogStore(context) }

    @SuppressLint("MissingPermission")
    suspend fun syncGeofence(settings: WorkplaceSettings, force: Boolean = false): GeofenceSyncResult {
        // Always sync the 15-minute periodic backup worker AND the 10-minute Doze-proof AlarmManager heartbeat
        AutoAttendanceWorkScheduler.syncPeriodicMonitor(context, settings)
        AutoAttendanceAlarmScheduler.syncHeartbeat(context, settings)

        if (!settings.autoTrackingEnabled) {
            removeGeofence()
            prefs.edit().remove(KEY_FINGERPRINT).apply()
            return GeofenceSyncResult.DISABLED
        }

        val lat = settings.officeLatitude
        val lon = settings.officeLongitude
        if (lat == null || lon == null) {
            removeGeofence()
            prefs.edit().remove(KEY_FINGERPRINT).apply()
            return GeofenceSyncResult.MISSING_GPS_COORDS
        }

        if (!hasFineLocationPermission()) {
            return GeofenceSyncResult.MISSING_FINE_LOCATION
        }

        if (!hasBackgroundLocationPermission()) {
            return GeofenceSyncResult.MISSING_BACKGROUND_LOCATION
        }

        val wakeupRadius = maxOf(settings.effectiveRadiusMeters, OUTER_WAKEUP_RADIUS_METERS)
        val fingerprint = AutoTrackingPolicy.geofenceFingerprint(settings, wakeupRadius)
        val lastRegistered = prefs.getString(KEY_FINGERPRINT, null)
        if (!force && lastRegistered == fingerprint) {
            return GeofenceSyncResult.ACTIVE
        }

        removeGeofence()

        // Google Play Services GeofencingClient reliably wakes apps at >= 150m radius.
        // Upon wakeup, AutoTrackingService / AutoAttendanceWorker polls fresh high-accuracy GPS
        // and strictly enforces settings.effectiveRadiusMeters (<= 100m).
        val geofence = Geofence.Builder()
            .setRequestId(WORKPLACE_GEOFENCE_ID)
            .setCircularRegion(lat, lon, wakeupRadius)
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setNotificationResponsiveness(5_000)
            .setLoiteringDelay(20_000)
            .setTransitionTypes(
                Geofence.GEOFENCE_TRANSITION_ENTER or
                    Geofence.GEOFENCE_TRANSITION_DWELL or
                    Geofence.GEOFENCE_TRANSITION_EXIT
            )
            .build()

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofence(geofence)
            .build()

        return runCatching {
            geofencingClient.addGeofences(request, buildGeofencePendingIntent()).await()
            prefs.edit().putString(KEY_FINGERPRINT, fingerprint).apply()
            logStore.append("Geofence", "Kayıt aktif (uyandırma: ${wakeupRadius.toInt()} m, sınır: ${settings.effectiveRadiusMeters.toInt()} m)")
            GeofenceSyncResult.ACTIVE
        }.getOrElse { error ->
            prefs.edit().remove(KEY_FINGERPRINT).apply()
            logStore.append("Geofence", "Kayıt hatası: ${error.javaClass.simpleName} ${error.message.orEmpty()}")
            GeofenceSyncResult.FAILED
        }
    }

    suspend fun removeGeofence() {
        runCatching {
            geofencingClient.removeGeofences(listOf(WORKPLACE_GEOFENCE_ID)).await()
        }
    }

    companion object {
        const val WORKPLACE_GEOFENCE_ID = "puantaj_workplace_geofence"
        const val ACTION_GEOFENCE_EVENT = "com.puantajtakip.app.ACTION_GEOFENCE_EVENT"
        /** Outer Play Services wakeup radius; inner <= 100m is strictly enforced by AutoAttendanceProcessor */
        const val OUTER_WAKEUP_RADIUS_METERS = 150f
        private const val GEOFENCE_REQUEST_CODE = 4201
        private const val PREFS_NAME = "geofence_state"
        private const val KEY_FINGERPRINT = "last_fingerprint"
    }
}
