package com.puantajtakip.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.puantajtakip.app.data.AttendanceRepository
import com.puantajtakip.app.data.local.PuantajDatabase
import com.puantajtakip.app.data.settings.SettingsRepository
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.worker.AutoAttendanceNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlin.math.roundToInt

/**
 * Lightweight location Foreground Service that keeps automatic attendance detection
 * alive while the phone is locked in a pocket (screen off / Doze mode).
 *
 * Uses adaptive FusedLocationProviderClient intervals:
 * - High-accuracy (15-20s) when near the workplace (<= 300m) or during an active shift
 * - Balanced power (60s) when far from the workplace without an active shift
 * Also reacts immediately to Wi-Fi connect/disconnect events when office Wi-Fi is configured.
 */
class AutoTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val evalMutex = Mutex()

    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var attendanceRepo: AttendanceRepository
    private lateinit var logStore: AutoAttendanceLogStore
    private var connectivityManager: ConnectivityManager? = null

    private var currentProfile: AdaptiveTrackingProfile? = null
    private var lastEvalElapsedMs = 0L
    private var lastKnownDistanceMeters: Double? = null
    private var wifiCallbackRegistered = false

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            serviceScope.launch {
                handleLocationUpdate(location, sourceLabel = "Canlı Konum Servisi")
            }
        }
    }

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            serviceScope.launch {
                triggerImmediateEventEvaluation(
                    sourceLabel = "Wi-Fi Bağlantı",
                    hintEvent = null
                )
            }
        }

        override fun onLost(network: Network) {
            serviceScope.launch {
                triggerImmediateEventEvaluation(
                    sourceLabel = "Wi-Fi Kopma",
                    hintEvent = GeofenceEventType.EXIT
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        settingsRepo = SettingsRepository(this)
        attendanceRepo = AttendanceRepository(PuantajDatabase.getInstance(this).attendanceDao())
        logStore = AutoAttendanceLogStore(this)
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!hasLocationPermission(this)) {
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        val startedForeground = runCatching {
            val notification = AutoAttendanceNotificationHelper.buildTrackingNotification(this)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    AutoAttendanceNotificationHelper.TRACKING_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(AutoAttendanceNotificationHelper.TRACKING_NOTIFICATION_ID, notification)
            }
            true
        }.getOrElse { error ->
            serviceScope.launch {
                logStore.append("Konum Servisi", "Başlatılamadı: ${error.javaClass.simpleName}")
            }
            false
        }

        if (!startedForeground) {
            _isRunningFlow.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        _isRunningFlow.value = true

        val hintName = intent?.getStringExtra(EXTRA_HINT_EVENT)
        val hintEvent = hintName?.let { runCatching { GeofenceEventType.valueOf(it) }.getOrNull() }
        val triggerLat = if (intent?.hasExtra(EXTRA_FALLBACK_LAT) == true) {
            intent.getDoubleExtra(EXTRA_FALLBACK_LAT, 0.0)
        } else null
        val triggerLon = if (intent?.hasExtra(EXTRA_FALLBACK_LON) == true) {
            intent.getDoubleExtra(EXTRA_FALLBACK_LON, 0.0)
        } else null

        serviceScope.launch {
            val settings = settingsRepo.getSettings()
            if (!settings.autoTrackingEnabled || !settings.isWorkplaceConfiguredForMode) {
                stopTrackingAndSelf()
                return@launch
            }
            ensureWifiCallback(settings)
            val hasActive = attendanceRepo.getActiveShift() != null
            applyTrackingProfile(
                AutoTrackingPolicy.chooseTrackingProfile(
                    hasActiveShift = hasActive,
                    distanceMeters = lastKnownDistanceMeters,
                    hasGpsConfigured = settings.hasGpsConfigured
                )
            )
            updateNotificationText(settings, lastKnownDistanceMeters, hasActive)

            if (hintEvent != null) {
                triggerImmediateEventEvaluation(
                    sourceLabel = if (hintEvent == GeofenceEventType.ENTER) "Geofence Giriş (Servis)" else "Geofence Çıkış (Servis)",
                    hintEvent = hintEvent,
                    fallbackLat = triggerLat,
                    fallbackLon = triggerLon
                )
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        _isRunningFlow.value = false
        unregisterLocationUpdates()
        unregisterWifiCallback()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun handleLocationUpdate(location: Location, sourceLabel: String) {
        val settings = settingsRepo.getSettings()
        if (!settings.autoTrackingEnabled || !settings.isWorkplaceConfiguredForMode) {
            stopTrackingAndSelf()
            return
        }

        val distance = if (settings.officeLatitude != null && settings.officeLongitude != null) {
            WorkplaceVerifier.haversineDistanceMeters(
                location.latitude,
                location.longitude,
                settings.officeLatitude,
                settings.officeLongitude
            )
        } else {
            null
        }
        val prevDistance = lastKnownDistanceMeters
        lastKnownDistanceMeters = distance

        val hasActive = attendanceRepo.getActiveShift() != null
        val crossedBoundary = if (prevDistance != null && distance != null) {
            val r = settings.effectiveRadiusMeters
            (prevDistance > r && distance <= r) || (prevDistance <= r && distance > r)
        } else {
            false
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        val elapsedSinceLastEval = nowElapsed - lastEvalElapsedMs
        val shouldEvaluate = crossedBoundary || elapsedSinceLastEval >= MIN_EVAL_INTERVAL_MS

        applyTrackingProfile(
            AutoTrackingPolicy.chooseTrackingProfile(
                hasActiveShift = hasActive,
                distanceMeters = distance,
                hasGpsConfigured = settings.hasGpsConfigured
            )
        )
        updateNotificationText(settings, distance, hasActive)

        if (!shouldEvaluate || !evalMutex.tryLock()) return
        try {
            lastEvalElapsedMs = SystemClock.elapsedRealtime()
            val processor = AutoAttendanceProcessor(applicationContext)
            processor.evaluateFromFreshSensors(
                sourceLabel = sourceLabel,
                hintEvent = null,
                directLocation = location
            )
            // Re-evaluate tracking profile immediately after potential check-in/out
            val activeAfter = attendanceRepo.getActiveShift() != null
            applyTrackingProfile(
                AutoTrackingPolicy.chooseTrackingProfile(
                    hasActiveShift = activeAfter,
                    distanceMeters = distance,
                    hasGpsConfigured = settings.hasGpsConfigured
                )
            )
            updateNotificationText(settings, distance, activeAfter)
        } finally {
            evalMutex.unlock()
        }
    }

    private suspend fun triggerImmediateEventEvaluation(
        sourceLabel: String,
        hintEvent: GeofenceEventType?,
        fallbackLat: Double? = null,
        fallbackLon: Double? = null
    ) {
        if (!evalMutex.tryLock()) return
        try {
            lastEvalElapsedMs = SystemClock.elapsedRealtime()
            val settings = settingsRepo.getSettings()
            if (!settings.autoTrackingEnabled || !settings.isWorkplaceConfiguredForMode) {
                stopTrackingAndSelf()
                return
            }
            val outcome = AutoAttendanceProcessor(applicationContext).evaluateFromFreshSensors(
                sourceLabel = sourceLabel,
                hintEvent = hintEvent,
                fallbackLat = fallbackLat,
                fallbackLon = fallbackLon
            )
            if (outcome.shouldScheduleApproachFollowUp) {
                AutoAttendanceAlarmScheduler.scheduleFollowUp(
                    context = applicationContext,
                    attempt = 1,
                    hintEvent = GeofenceEventType.ENTER
                )
            }
            val activeAfter = attendanceRepo.getActiveShift() != null
            updateNotificationText(settings, lastKnownDistanceMeters, activeAfter)
        } finally {
            evalMutex.unlock()
        }
    }

    @SuppressLint("MissingPermission")
    private fun applyTrackingProfile(profile: AdaptiveTrackingProfile) {
        if (profile == currentProfile) return
        if (!hasLocationPermission(this)) return

        val priority = if (profile.highAccuracy) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val request = LocationRequest.Builder(priority, profile.intervalMillis)
            .setMinUpdateIntervalMillis(profile.minUpdateIntervalMillis)
            .setMinUpdateDistanceMeters(profile.minUpdateDistanceMeters)
            .setWaitForAccurateLocation(false)
            .build()

        runCatching {
            fusedClient.removeLocationUpdates(locationCallback)
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
            currentProfile = profile
        }
    }

    private fun unregisterLocationUpdates() {
        runCatching { fusedClient.removeLocationUpdates(locationCallback) }
        currentProfile = null
    }

    private fun ensureWifiCallback(settings: WorkplaceSettings) {
        val cm = connectivityManager ?: return
        if (!settings.hasWifiConfigured) {
            unregisterWifiCallback()
            return
        }
        if (wifiCallbackRegistered) return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        runCatching {
            cm.registerNetworkCallback(request, wifiCallback)
            wifiCallbackRegistered = true
        }
    }

    private fun unregisterWifiCallback() {
        if (!wifiCallbackRegistered) return
        runCatching { connectivityManager?.unregisterNetworkCallback(wifiCallback) }
        wifiCallbackRegistered = false
    }

    private fun updateNotificationText(
        settings: WorkplaceSettings,
        distanceMeters: Double?,
        hasActiveShift: Boolean
    ) {
        val stateLabel = if (hasActiveShift) "Mesai açık" else "Giriş bekleniyor"
        val distLabel = distanceMeters?.let { " • ${it.roundToInt()} m" } ?: ""
        val modeSuffix = if (!settings.hasGpsConfigured && settings.hasWifiConfigured) " • Wi-Fi" else ""
        val notification = AutoAttendanceNotificationHelper.buildTrackingNotification(
            context = this,
            statusText = "$stateLabel$distLabel$modeSuffix"
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(AutoAttendanceNotificationHelper.TRACKING_NOTIFICATION_ID, notification)
    }

    private fun stopTrackingAndSelf() {
        _isRunningFlow.value = false
        unregisterLocationUpdates()
        unregisterWifiCallback()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val EXTRA_HINT_EVENT = "extra_hint_event"
        const val EXTRA_FALLBACK_LAT = "extra_fallback_lat"
        const val EXTRA_FALLBACK_LON = "extra_fallback_lon"
        private const val MIN_EVAL_INTERVAL_MS = 25_000L

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()

        fun hasLocationPermission(context: Context): Boolean {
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

        fun canStartFromBackground(context: Context): Boolean {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
            return pm.isIgnoringBatteryOptimizations(context.packageName)
        }

        /**
         * Safely starts or stops [AutoTrackingService] according to current settings and Android 12–15
         * foreground-service background launch rules.
         */
        fun sync(
            context: Context,
            settings: WorkplaceSettings,
            fromForeground: Boolean,
            hintEvent: GeofenceEventType? = null,
            fallbackLat: Double? = null,
            fallbackLon: Double? = null
        ): Boolean {
            val appContext = context.applicationContext
            if (!settings.autoTrackingEnabled || !settings.isWorkplaceConfiguredForMode || !hasLocationPermission(appContext)) {
                stop(appContext)
                return false
            }

            if (!fromForeground && !canStartFromBackground(appContext) && !_isRunningFlow.value) {
                // On Android 12–15, starting a location FGS from background without battery exemption throws.
                // Geofence + AlarmManager heartbeat will still handle the event.
                return false
            }

            val intent = Intent(appContext, AutoTrackingService::class.java).apply {
                if (hintEvent != null) {
                    putExtra(EXTRA_HINT_EVENT, hintEvent.name)
                }
                if (fallbackLat != null && fallbackLon != null) {
                    putExtra(EXTRA_FALLBACK_LAT, fallbackLat)
                    putExtra(EXTRA_FALLBACK_LON, fallbackLon)
                }
            }

            return try {
                ContextCompat.startForegroundService(appContext, intent)
                true
            } catch (e: Exception) {
                val blocked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    e is ForegroundServiceStartNotAllowedException
                if (!blocked && e !is IllegalStateException && e !is SecurityException) {
                    throw e
                }
                false
            }
        }

        fun stop(context: Context) {
            _isRunningFlow.value = false
            runCatching {
                context.applicationContext.stopService(Intent(context.applicationContext, AutoTrackingService::class.java))
            }
        }
    }
}
