package com.puantajtakip.app.time

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.OnNmeaMessageListener
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private val Context.gpsClockDataStore: DataStore<Preferences> by preferencesDataStore(name = "trusted_gps_clock")

/**
 * Authoritative GPS clock provider.
 *
 * Security guarantee:
 * - Never trusts [System.currentTimeMillis] for attendance timestamps.
 * - Reads UTC date/time directly from GNSS NMEA sentences ($GNRMC/$GPRMC/$GNZDA)
 *   or [LocationManager.GPS_PROVIDER] satellite fixes (live or same-boot cached GNSS fix).
 * - Anchors the satellite UTC timestamp to kernel monotonic [SystemClock.elapsedRealtime]
 *   and device [Settings.Global.BOOT_COUNT] so indoor Wi-Fi or background triggers still
 *   compute accurate tamper-proof time even if the user edits Android Date & Time settings.
 */
class TrustedGpsClock(private val context: Context) {

    private object Keys {
        val ANCHOR_GPS_UTC_MS = longPreferencesKey("anchor_gps_utc_ms")
        val ANCHOR_ELAPSED_MS = longPreferencesKey("anchor_elapsed_ms")
        val ANCHOR_BOOT_COUNT = intPreferencesKey("anchor_boot_count")
    }

    @Volatile
    private var cachedAnchor: GpsTimeAnchor? = null

    fun currentBootCount(): Int = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    }.getOrDefault(0)

    fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Records a GPS satellite timestamp from a verified GPS-provider Location fix.
     * Accepts any same-boot GPS_PROVIDER fix (up to 7 days old) because both [Location.time]
     * and [Location.elapsedRealtimeNanos] come from the GNSS HAL + kernel monotonic clock,
     * completely independent of the Android wall clock.
     */
    suspend fun recordFromGpsLocation(location: Location): TrustedGpsTimestamp? {
        if (location.provider != LocationManager.GPS_PROVIDER) return null
        val gpsTime = location.time
        if (!NmeaTimeParser.isPlausibleGpsEpoch(gpsTime)) return null

        val fixElapsedMs = location.elapsedRealtimeNanos / 1_000_000L
        val nowElapsedMs = SystemClock.elapsedRealtime()
        if (fixElapsedMs <= 0L || fixElapsedMs > nowElapsedMs + 5_000L) return null

        val fixAgeMs = (nowElapsedMs - fixElapsedMs).coerceAtLeast(0L)
        if (fixAgeMs > GpsTimeAnchor.MAX_ANCHOR_AGE_MILLIS) return null

        val adjustedUtcMs = gpsTime + fixAgeMs
        if (!NmeaTimeParser.isPlausibleGpsEpoch(adjustedUtcMs)) return null

        saveAnchor(adjustedUtcMs, nowElapsedMs)
        val source = if (fixAgeMs <= 120_000L) {
            GpsTimeSource.LIVE_GPS_PROVIDER
        } else {
            GpsTimeSource.MONOTONIC_GPS_ANCHOR
        }
        return TrustedGpsTimestamp(
            utcEpochMillis = adjustedUtcMs,
            source = source,
            clockDriftMillis = adjustedUtcMs - System.currentTimeMillis()
        )
    }

    /**
     * Computes current trusted time from the monotonic same-boot GPS anchor without blocking on GPS hardware.
     * Returns null if no valid same-boot GPS fix has been acquired yet.
     */
    suspend fun getAnchoredTimeOrNull(): TrustedGpsTimestamp? {
        val anchor = loadAnchor() ?: return null
        val nowElapsed = SystemClock.elapsedRealtime()
        val utcMs = anchor.computeCurrentUtcMillis(nowElapsed, currentBootCount()) ?: return null
        return TrustedGpsTimestamp(
            utcEpochMillis = utcMs,
            source = GpsTimeSource.MONOTONIC_GPS_ANCHOR,
            clockDriftMillis = utcMs - System.currentTimeMillis()
        )
    }

    /**
     * Synchronous helper for the UI live clock ticker using the in-memory monotonic GPS anchor.
     */
    fun getInMemoryAnchoredTimeOrNull(): TrustedGpsTimestamp? {
        val anchor = cachedAnchor ?: return null
        val nowElapsed = SystemClock.elapsedRealtime()
        val utcMs = anchor.computeCurrentUtcMillis(nowElapsed, currentBootCount()) ?: return null
        return TrustedGpsTimestamp(
            utcEpochMillis = utcMs,
            source = GpsTimeSource.MONOTONIC_GPS_ANCHOR,
            clockDriftMillis = utcMs - System.currentTimeMillis()
        )
    }

    /**
     * Obtains a tamper-proof GPS timestamp:
     * 1. Attempts a live GNSS NMEA / GPS_PROVIDER satellite read (up to [timeoutMillis]).
     * 2. Falls back to the system's last known same-boot [LocationManager.GPS_PROVIDER] fix
     *    adjusted via monotonic elapsedRealtimeNanos (works even right after entering a building!).
     * 3. Falls back to our persisted same-boot monotonic GPS anchor.
     * 4. Returns null ONLY if no real GPS time has ever been received in this boot
     *    (NEVER falls back to phone system clock).
     */
    suspend fun obtainTrustedTime(
        preferFreshFix: Boolean = true,
        timeoutMillis: Long = 15_000L
    ): TrustedGpsTimestamp? {
        loadAnchor()

        if (preferFreshFix && hasFineLocationPermission()) {
            val live = fetchLiveGnssTime(timeoutMillis)
            if (live != null) return live
        }

        val lastGpsProviderFix = readLastKnownGpsProviderFix()
        if (lastGpsProviderFix != null) return lastGpsProviderFix

        return getAnchoredTimeOrNull()
    }

    @SuppressLint("MissingPermission")
    private suspend fun readLastKnownGpsProviderFix(): TrustedGpsTimestamp? {
        if (!hasFineLocationPermission()) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val lastGps = runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
            ?: return null
        return recordFromGpsLocation(lastGps)
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchLiveGnssTime(timeoutMillis: Long): TrustedGpsTimestamp? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val isGpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        if (!isGpsEnabled) return null

        val result = withContext(Dispatchers.Main) {
            withTimeoutOrNull(timeoutMillis) {
                suspendCancellableCoroutine<Pair<Long, GpsTimeSource>?> { cont ->
                    var completed = false
                    var nmeaListener: OnNmeaMessageListener? = null
                    var locListener: LocationListener? = null
                    val cancelSignal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        CancellationSignal()
                    } else {
                        null
                    }

                    fun cleanup() {
                        cancelSignal?.let { runCatching { it.cancel() } }
                        nmeaListener?.let { runCatching { lm.removeNmeaListener(it) } }
                        locListener?.let { runCatching { lm.removeUpdates(it) } }
                    }

                    fun finish(utcMs: Long, source: GpsTimeSource) {
                        if (completed || !cont.isActive) return
                        completed = true
                        cleanup()
                        cont.resume(utcMs to source)
                    }

                    nmeaListener = OnNmeaMessageListener { message, _ ->
                        val parsedUtc = NmeaTimeParser.parseUtcEpochMillis(message)
                        if (parsedUtc != null && NmeaTimeParser.isPlausibleGpsEpoch(parsedUtc)) {
                            finish(parsedUtc, GpsTimeSource.LIVE_NMEA_SATELLITE)
                        }
                    }

                    locListener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (location.provider == LocationManager.GPS_PROVIDER &&
                                NmeaTimeParser.isPlausibleGpsEpoch(location.time)
                            ) {
                                finish(location.time, GpsTimeSource.LIVE_GPS_PROVIDER)
                            }
                        }

                        @Deprecated("Deprecated in Android API 29")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                    }

                    try {
                        val mainHandler = Handler(Looper.getMainLooper())
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            lm.addNmeaListener(context.mainExecutor, nmeaListener)
                            // Android 11+ getCurrentLocation wakes GNSS hardware reliably in background
                            lm.getCurrentLocation(
                                LocationManager.GPS_PROVIDER,
                                cancelSignal,
                                context.mainExecutor
                            ) { loc ->
                                if (loc != null &&
                                    loc.provider == LocationManager.GPS_PROVIDER &&
                                    NmeaTimeParser.isPlausibleGpsEpoch(loc.time)
                                ) {
                                    finish(loc.time, GpsTimeSource.LIVE_GPS_PROVIDER)
                                }
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            lm.addNmeaListener(nmeaListener, mainHandler)
                        }

                        lm.requestLocationUpdates(
                            LocationManager.GPS_PROVIDER,
                            500L,
                            0f,
                            locListener,
                            Looper.getMainLooper()
                        )
                    } catch (_: Exception) {
                        cleanup()
                        if (!completed && cont.isActive) {
                            completed = true
                            cont.resume(null)
                        }
                    }

                    cont.invokeOnCancellation {
                        cleanup()
                    }
                }
            }
        } ?: return null

        val (utcMs, source) = result
        val nowElapsed = SystemClock.elapsedRealtime()
        saveAnchor(utcMs, nowElapsed)
        return TrustedGpsTimestamp(
            utcEpochMillis = utcMs,
            source = source,
            clockDriftMillis = utcMs - System.currentTimeMillis()
        )
    }

    private suspend fun saveAnchor(gpsUtcMs: Long, elapsedMs: Long) {
        val boot = currentBootCount()
        val anchor = GpsTimeAnchor(
            gpsUtcEpochMillis = gpsUtcMs,
            anchorElapsedRealtimeMillis = elapsedMs,
            bootCount = boot
        )
        cachedAnchor = anchor
        context.gpsClockDataStore.edit { prefs ->
            prefs[Keys.ANCHOR_GPS_UTC_MS] = gpsUtcMs
            prefs[Keys.ANCHOR_ELAPSED_MS] = elapsedMs
            prefs[Keys.ANCHOR_BOOT_COUNT] = boot
        }
    }

    private suspend fun loadAnchor(): GpsTimeAnchor? {
        cachedAnchor?.let { return it }
        val prefs = context.gpsClockDataStore.data.first()
        val utc = prefs[Keys.ANCHOR_GPS_UTC_MS] ?: return null
        val elapsed = prefs[Keys.ANCHOR_ELAPSED_MS] ?: return null
        val boot = prefs[Keys.ANCHOR_BOOT_COUNT] ?: return null
        return GpsTimeAnchor(utc, elapsed, boot).also { cachedAnchor = it }
    }
}
