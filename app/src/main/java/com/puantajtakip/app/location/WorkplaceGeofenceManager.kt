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
import kotlinx.coroutines.tasks.await

enum class GeofenceSyncResult(val statusLabelTr: String) {
    ACTIVE("Otomatik konum takibi aktif"),
    DISABLED("Otomatik takip kapalı"),
    MISSING_GPS_COORDS("Otomatik takip için işyeri GPS konumu gerekli"),
    MISSING_FINE_LOCATION("Konum izni gerekli"),
    MISSING_BACKGROUND_LOCATION("Arka plan konum izni ('Her zaman izin ver') gerekli"),
    FAILED("Geofence kaydedilemedi (GPS/Play Servisleri kontrol edin)")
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

    @SuppressLint("MissingPermission")
    suspend fun syncGeofence(settings: WorkplaceSettings): GeofenceSyncResult {
        if (!settings.autoTrackingEnabled) {
            removeGeofence()
            return GeofenceSyncResult.DISABLED
        }

        val lat = settings.officeLatitude
        val lon = settings.officeLongitude
        if (lat == null || lon == null) {
            removeGeofence()
            return GeofenceSyncResult.MISSING_GPS_COORDS
        }

        if (!hasFineLocationPermission()) {
            return GeofenceSyncResult.MISSING_FINE_LOCATION
        }

        if (!hasBackgroundLocationPermission()) {
            return GeofenceSyncResult.MISSING_BACKGROUND_LOCATION
        }

        // Remove previous geofence first to apply updated coordinates/radius cleanly
        removeGeofence()

        val radius = settings.effectiveRadiusMeters
        val geofence = Geofence.Builder()
            .setRequestId(WORKPLACE_GEOFENCE_ID)
            .setCircularRegion(lat, lon, radius)
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setNotificationResponsiveness(15_000)
            .setTransitionTypes(
                Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT
            )
            .build()

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofence(geofence)
            .build()

        return runCatching {
            geofencingClient.addGeofences(request, buildGeofencePendingIntent()).await()
            GeofenceSyncResult.ACTIVE
        }.getOrElse {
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
        private const val GEOFENCE_REQUEST_CODE = 4201
    }
}
