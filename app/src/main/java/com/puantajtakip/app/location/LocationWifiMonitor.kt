package com.puantajtakip.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.puantajtakip.app.time.TrustedGpsClock
import com.puantajtakip.app.time.TrustedGpsTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class SensorReading(
    val latitude: Double?,
    val longitude: Double?,
    val accuracyMeters: Float?,
    val wifiSsid: String?,
    val hasLocationPermission: Boolean,
    val isLocationEnabled: Boolean,
    val gpsTimestamp: TrustedGpsTimestamp?
)

class LocationWifiMonitor(
    private val context: Context,
    private val trustedGpsClock: TrustedGpsClock
) {

    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(context) }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    suspend fun readSensors(preferFreshGpsTime: Boolean = false): SensorReading = withContext(Dispatchers.IO) {
        val hasPerm = hasLocationPermission()
        val locEnabled = isLocationEnabled()

        val ssid = readCurrentWifiSsid()
        val location = if (hasPerm && locEnabled) {
            fetchBestLocation()
        } else {
            null
        }

        // Seed trusted GPS clock if we received an authentic GPS_PROVIDER fix
        val fromFix = location?.let { trustedGpsClock.recordFromGpsLocation(it) }
        val gpsTime = fromFix ?: trustedGpsClock.obtainTrustedTime(
            preferFreshFix = preferFreshGpsTime || (hasPerm && locEnabled && trustedGpsClock.getInMemoryAnchoredTimeOrNull() == null),
            timeoutMillis = if (preferFreshGpsTime) 8_000L else 4_000L
        )

        SensorReading(
            latitude = location?.latitude,
            longitude = location?.longitude,
            accuracyMeters = location?.accuracy,
            wifiSsid = ssid,
            hasLocationPermission = hasPerm,
            isLocationEnabled = locEnabled,
            gpsTimestamp = gpsTime
        )
    }

    suspend fun readCurrentWifiSsid(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasLocationPermission()) {
            val callbackSsid = readWifiSsidViaNetworkCallback()
            if (callbackSsid != null) return callbackSsid
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                val wifiInfo = caps.transportInfo as? WifiInfo
                val normalized = WorkplaceVerifier.normalizeSsid(wifiInfo?.ssid)
                if (normalized != null) return normalized
            }
        }

        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val rawSsid = wm?.connectionInfo?.ssid
            WorkplaceVerifier.normalizeSsid(rawSsid)
        } catch (_: SecurityException) {
            null
        }
    }

    @SuppressLint("NewApi")
    private suspend fun readWifiSsidViaNetworkCallback(): String? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
        return withTimeoutOrNull(1_500L) {
            suspendCancellableCoroutine { cont ->
                val request = NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build()

                val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                    override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                        val wifiInfo = capabilities.transportInfo as? WifiInfo
                        val ssid = WorkplaceVerifier.normalizeSsid(wifiInfo?.ssid)
                        if (cont.isActive) {
                            runCatching { cm.unregisterNetworkCallback(this) }
                            cont.resume(ssid)
                        }
                    }

                    override fun onUnavailable() {
                        if (cont.isActive) {
                            runCatching { cm.unregisterNetworkCallback(this) }
                            cont.resume(null)
                        }
                    }
                }

                try {
                    cm.registerNetworkCallback(request, callback)
                    cont.invokeOnCancellation {
                        runCatching { cm.unregisterNetworkCallback(callback) }
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchBestLocation(): Location? {
        // 1. Prefer Google Play Services FusedLocationProviderClient fresh high-accuracy reading
        val fusedFresh = runCatching {
            withTimeoutOrNull(6_000L) {
                val cts = CancellationTokenSource()
                fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            }
        }.getOrNull()
        if (fusedFresh != null) return fusedFresh

        // 2. Fallback to fused lastLocation
        val fusedLast = runCatching {
            withTimeoutOrNull(2_000L) {
                fusedClient.lastLocation.await()
            }
        }.getOrNull()
        if (fusedLast != null) return fusedLast

        // 3. Fallback to Android platform LocationManager
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            providers
                .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
                .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
                .maxByOrNull { it.time }
        }.getOrNull()
    }
}
