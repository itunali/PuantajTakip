package com.puantajtakip.app.ui

import android.app.Application
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.puantajtakip.app.PuantajApp
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.AdminPinHasher
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.location.GeofenceSyncResult
import com.puantajtakip.app.location.VerificationSnapshot
import com.puantajtakip.app.location.WorkplaceVerifier
import com.puantajtakip.app.report.MonthlyReportSummary
import com.puantajtakip.app.time.TrustedGpsTimestamp
import com.puantajtakip.app.worker.MonthEndNotificationHelper
import com.puantajtakip.app.worker.MonthEndScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

enum class AppTab(val labelTr: String) {
    HOME("Puantaj"),
    REPORTS("Raporlar"),
    SETTINGS("Ayarlar"),
    ADMIN("Yönetici")
}

@OptIn(ExperimentalCoroutinesApi::class)
class PuantajViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PuantajApp
    private val attendanceRepo = app.attendanceRepository
    private val settingsRepo = app.settingsRepository
    private val sensorMonitor = app.locationWifiMonitor
    private val gpsClock = app.trustedGpsClock
    private val geofenceManager = app.geofenceManager
    private val autoAttendanceProcessor = app.autoAttendanceProcessor
    private val autoAttendanceLogStore = app.autoAttendanceLogStore
    private val reportExporter = app.reportEmailExporter

    val autoCheckLogs: StateFlow<List<String>> = autoAttendanceLogStore.logsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isPocketServiceRunning: StateFlow<Boolean> = com.puantajtakip.app.location.AutoTrackingService.isRunningFlow

    private val _isBatteryOptimizationIgnored = MutableStateFlow(checkBatteryOptimizationIgnored())
    val isBatteryOptimizationIgnored: StateFlow<Boolean> = _isBatteryOptimizationIgnored.asStateFlow()

    private fun checkBatteryOptimizationIgnored(): Boolean {
        val pm = app.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
            ?: return true
        return pm.isIgnoringBatteryOptimizations(app.packageName)
    }

    fun refreshBatteryOptimizationState() {
        _isBatteryOptimizationIgnored.value = checkBatteryOptimizationIgnored()
    }

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _selectedMonth = MutableStateFlow(YearMonth.now(TrustedGpsTimestamp.TURKEY_ZONE_ID))
    val selectedMonth: StateFlow<YearMonth> = _selectedMonth.asStateFlow()

    private val _verification = MutableStateFlow(VerificationSnapshot())
    val verification: StateFlow<VerificationSnapshot> = _verification.asStateFlow()

    private val _gpsTimestamp = MutableStateFlow<TrustedGpsTimestamp?>(null)
    val gpsTimestamp: StateFlow<TrustedGpsTimestamp?> = _gpsTimestamp.asStateFlow()

    private val _geofenceStatus = MutableStateFlow(GeofenceSyncResult.DISABLED)
    val geofenceStatus: StateFlow<GeofenceSyncResult> = _geofenceStatus.asStateFlow()

    private val _isAdminUnlocked = MutableStateFlow(false)
    val isAdminUnlocked: StateFlow<Boolean> = _isAdminUnlocked.asStateFlow()

    private val _adminLockoutSeconds = MutableStateFlow(0)
    val adminLockoutSeconds: StateFlow<Int> = _adminLockoutSeconds.asStateFlow()

    private var failedPinAttempts = 0
    private var lockoutUntilElapsedMs = 0L

    private val _isCheckingSensors = MutableStateFlow(false)
    val isCheckingSensors: StateFlow<Boolean> = _isCheckingSensors.asStateFlow()

    private val _isBusyAction = MutableStateFlow(false)
    val isBusyAction: StateFlow<Boolean> = _isBusyAction.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _pendingEmailIntent = MutableStateFlow<Intent?>(null)
    val pendingEmailIntent: StateFlow<Intent?> = _pendingEmailIntent.asStateFlow()

    val settings: StateFlow<WorkplaceSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkplaceSettings())

    val activeShift: StateFlow<AttendanceRecord?> = attendanceRepo.observeActiveShift()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val todayRecords: StateFlow<List<AttendanceRecord>> = _gpsTimestamp
        .map { ts -> ts?.zonedInTurkey()?.toLocalDate() ?: LocalDate.now(TrustedGpsTimestamp.TURKEY_ZONE_ID) }
        .flatMapLatest { gpsDate -> attendanceRepo.observeRecordsForDate(gpsDate) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val monthRecords: StateFlow<List<AttendanceRecord>> = _selectedMonth
        .flatMapLatest { ym -> attendanceRepo.observeMonthRecords(ym) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val monthSummary: StateFlow<MonthlyReportSummary> = combine(
        _selectedMonth,
        settings,
        monthRecords
    ) { ym, currentSettings, records ->
        MonthlyReportSummary.fromRecords(
            yearMonth = ym,
            employeeName = currentSettings.employeeName,
            records = records,
            workplaceAddress = currentSettings.workplaceAddress
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        MonthlyReportSummary.fromRecords(YearMonth.now(TrustedGpsTimestamp.TURKEY_ZONE_ID), "", emptyList())
    )

    init {
        refreshVerification()
        syncGeofence()
    }

    fun readLiveGpsTime(): TrustedGpsTimestamp? =
        gpsClock.getInMemoryAnchoredTimeOrNull() ?: _gpsTimestamp.value

    fun hasBackgroundLocationPermission(): Boolean =
        geofenceManager.hasBackgroundLocationPermission()

    fun selectTab(tab: AppTab) {
        if (_selectedTab.value == AppTab.ADMIN && tab != AppTab.ADMIN && _isAdminUnlocked.value) {
            // Auto-lock admin session when leaving the Admin tab so it cannot stay unlocked
            _isAdminUnlocked.value = false
        }
        _selectedTab.value = tab
        if (tab == AppTab.HOME) {
            refreshVerification()
        }
    }

    fun lockAdminSession(silent: Boolean = false) {
        if (_isAdminUnlocked.value) {
            _isAdminUnlocked.value = false
            if (!silent) {
                _snackbarMessage.value = "Yönetici oturumu kilitlendi."
            }
        }
    }

    fun tryUnlockAdmin(pin: String, onResult: (Boolean, String?) -> Unit) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed < lockoutUntilElapsedMs) {
            val remaining = ((lockoutUntilElapsedMs - nowElapsed) / 1_000L).toInt().coerceAtLeast(1)
            onResult(false, "Çok fazla hatalı deneme. $remaining saniye bekleyin.")
            return
        }

        val current = settings.value
        if (!current.isAdminLockConfigured) {
            _isAdminUnlocked.value = true
            onResult(true, null)
            return
        }

        val ok = AdminPinHasher.verifyPin(pin, current.adminPinHash, current.adminPinSalt)
        if (ok) {
            failedPinAttempts = 0
            lockoutUntilElapsedMs = 0L
            _adminLockoutSeconds.value = 0
            _isAdminUnlocked.value = true
            viewModelScope.launch {
                settingsRepo.sealVerifiedAdminPinIfMissing(pin)
            }
            _snackbarMessage.value = "Yönetici modu açıldı."
            onResult(true, null)
        } else {
            failedPinAttempts++
            if (failedPinAttempts >= MAX_PIN_ATTEMPTS) {
                failedPinAttempts = 0
                lockoutUntilElapsedMs = SystemClock.elapsedRealtime() + LOCKOUT_DURATION_MS
                startLockoutCountdown()
                onResult(false, "5 hatalı deneme! 30 saniye kilitlendi.")
            } else {
                val left = MAX_PIN_ATTEMPTS - failedPinAttempts
                onResult(false, "Hatalı PIN. Kalan deneme: $left")
            }
        }
    }

    private fun startLockoutCountdown() {
        viewModelScope.launch {
            while (true) {
                val remMs = lockoutUntilElapsedMs - SystemClock.elapsedRealtime()
                if (remMs <= 0L) {
                    _adminLockoutSeconds.value = 0
                    break
                }
                _adminLockoutSeconds.value = ((remMs + 999L) / 1_000L).toInt()
                delay(500L)
            }
        }
    }

    fun setupAdminPinAndLock(newPin: String, pendingSettings: WorkplaceSettings) {
        viewModelScope.launch {
            if (!AdminPinHasher.isValidPinFormat(newPin)) {
                _snackbarMessage.value = "PIN kodu 4 ile 8 hane arasında rakamlardan oluşmalıdır."
                return@launch
            }
            settingsRepo.saveAdminSettings(pendingSettings)
            settingsRepo.setAdminPin(newPin)
            val saved = settingsRepo.getSettings()
            MonthEndScheduler.scheduleNext(app, saved)
            _geofenceStatus.value = geofenceManager.syncGeofence(saved, force = true)
            com.puantajtakip.app.location.AutoTrackingService.sync(
                context = app,
                settings = saved,
                fromForeground = true
            )
            _isAdminUnlocked.value = false
            evaluateLatestSensors(preferFreshGpsTime = false)
            _snackbarMessage.value = "İşyeri ayarları kaydedildi ve Yönetici PIN'i ile kilitlendi."
        }
    }

    fun changeAdminPin(currentPin: String, newPin: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val current = settingsRepo.getSettings()
            if (current.isAdminLockConfigured &&
                !AdminPinHasher.verifyPin(currentPin, current.adminPinHash, current.adminPinSalt)
            ) {
                onResult(false, "Mevcut yönetici PIN'i hatalı.")
                return@launch
            }
            if (!AdminPinHasher.isValidPinFormat(newPin)) {
                onResult(false, "Yeni PIN 4–8 haneli rakamlardan oluşmalıdır.")
                return@launch
            }
            settingsRepo.setAdminPin(newPin)
            _snackbarMessage.value = "Yönetici PIN kodu güncellendi."
            onResult(true, null)
        }
    }

    fun shiftSelectedMonth(deltaMonths: Long) {
        _selectedMonth.value = _selectedMonth.value.plusMonths(deltaMonths)
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun consumePendingEmailIntent() {
        _pendingEmailIntent.value = null
    }

    fun postMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun syncGeofence(force: Boolean = false, fromForeground: Boolean = false) {
        viewModelScope.launch {
            val currentSettings = settingsRepo.getSettings()
            _geofenceStatus.value = geofenceManager.syncGeofence(currentSettings, force = force)
            com.puantajtakip.app.location.AutoTrackingService.sync(
                context = app,
                settings = currentSettings,
                fromForeground = fromForeground
            )
        }
    }

    fun refreshVerification(preferFreshGpsTime: Boolean = false) {
        viewModelScope.launch {
            evaluateLatestSensors(preferFreshGpsTime = preferFreshGpsTime, runAutoAttendance = true)
        }
    }

    private suspend fun evaluateLatestSensors(
        preferFreshGpsTime: Boolean,
        runAutoAttendance: Boolean = false
    ): Pair<VerificationSnapshot, TrustedGpsTimestamp?> {
        _isCheckingSensors.value = true
        return try {
            val currentSettings = settingsRepo.getSettings()
            val reading = sensorMonitor.readSensors(preferFreshGpsTime = preferFreshGpsTime)
            val resolvedTime = reading.gpsTimestamp ?: gpsClock.getAnchoredTimeOrNull()
            if (resolvedTime != null) {
                _gpsTimestamp.value = resolvedTime
            }
            val snapshot = WorkplaceVerifier.evaluate(
                settings = currentSettings,
                currentLat = reading.latitude,
                currentLon = reading.longitude,
                accuracyMeters = reading.accuracyMeters,
                rawWifiSsid = reading.wifiSsid,
                hasLocationPermission = reading.hasLocationPermission,
                isLocationEnabled = reading.isLocationEnabled
            )
            _verification.value = snapshot

            if (runAutoAttendance && currentSettings.autoTrackingEnabled && currentSettings.isWorkplaceConfiguredForMode) {
                val outcome = autoAttendanceProcessor.evaluateSnapshot(
                    sourceLabel = "Uygulama Kontrolü",
                    settings = currentSettings,
                    snapshot = snapshot,
                    trustedTime = resolvedTime
                )
                if (outcome.recorded) {
                    _snackbarMessage.value = outcome.messageTr
                }
            }

            snapshot to resolvedTime
        } finally {
            _isCheckingSensors.value = false
        }
    }

    fun performCheckIn() {
        if (_isBusyAction.value) return
        viewModelScope.launch {
            _isBusyAction.value = true
            try {
                val (snapshot, trustedTime) = evaluateLatestSensors(preferFreshGpsTime = true)
                if (!snapshot.isAllowed) {
                    _snackbarMessage.value = "Giriş yapılamadı: ${snapshot.statusMessageTr}"
                    return@launch
                }
                if (trustedTime == null) {
                    _snackbarMessage.value =
                        "GPS uydu saati alınamadı. Telefon saatine güvenilmediği için açık alanda GPS sinyalini bekleyip tekrar deneyin."
                    return@launch
                }
                val record = attendanceRepo.checkIn(
                    gpsTimestamp = trustedTime,
                    method = snapshot.matchedMethodLabel,
                    detail = snapshot.matchedDetail,
                    isAutomatic = false
                )
                com.puantajtakip.app.widget.PuantajWidgetProvider.updateAllWidgets(
                    app,
                    statusOverride = "Giriş: ${record.formattedCheckInTime()} (${record.checkInMethod})"
                )
                _snackbarMessage.value =
                    "Sabah giriş kaydedildi (${record.formattedCheckInTime()} • ${trustedTime.source.labelTr})"
            } catch (e: Exception) {
                _snackbarMessage.value = e.message ?: "Giriş kaydedilirken hata oluştu."
            } finally {
                _isBusyAction.value = false
            }
        }
    }

    fun performCheckOut() {
        if (_isBusyAction.value) return
        viewModelScope.launch {
            _isBusyAction.value = true
            try {
                val (snapshot, trustedTime) = evaluateLatestSensors(preferFreshGpsTime = true)
                if (!snapshot.isAllowed) {
                    _snackbarMessage.value = "Çıkış yapılamadı: ${snapshot.statusMessageTr}"
                    return@launch
                }
                if (trustedTime == null) {
                    _snackbarMessage.value =
                        "GPS uydu saati alınamadı. Telefon saatine güvenilmediği için açık alanda GPS sinyalini bekleyip tekrar deneyin."
                    return@launch
                }
                val record = attendanceRepo.checkOut(
                    gpsTimestamp = trustedTime,
                    method = snapshot.matchedMethodLabel,
                    detail = snapshot.matchedDetail,
                    isAutomatic = false
                )
                val durText = record.durationMinutes?.let { AttendanceRecord.formatDuration(it) } ?: ""
                com.puantajtakip.app.widget.PuantajWidgetProvider.updateAllWidgets(
                    app,
                    statusOverride = "Çıkış: ${record.formattedCheckOutTime()} • $durText"
                )
                _snackbarMessage.value =
                    "Akşam çıkış kaydedildi (${record.formattedCheckOutTime()} • Süre: $durText • ${trustedTime.source.labelTr})"
            } catch (e: Exception) {
                _snackbarMessage.value = e.message ?: "Çıkış kaydedilirken hata oluştu."
            } finally {
                _isBusyAction.value = false
            }
        }
    }

    fun saveUserSettings(
        employeeName: String,
        monthEndReminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int
    ) {
        viewModelScope.launch {
            settingsRepo.saveEmployeeSettings(
                employeeName = employeeName,
                monthEndReminderEnabled = monthEndReminderEnabled,
                reminderHour = reminderHour,
                reminderMinute = reminderMinute
            )
            val saved = settingsRepo.getSettings()
            MonthEndScheduler.scheduleNext(app, saved)
            _snackbarMessage.value = "Kullanıcı ayarları kaydedildi."
        }
    }

    fun saveAdminSettings(updated: WorkplaceSettings) {
        viewModelScope.launch {
            val current = settingsRepo.getSettings()
            if (current.isAdminLockConfigured && !_isAdminUnlocked.value) {
                _snackbarMessage.value = "İşyeri ayarlarını yalnızca yönetici değiştirebilir."
                return@launch
            }
            settingsRepo.saveAdminSettings(updated)
            val saved = settingsRepo.getSettings()
            val geoResult = geofenceManager.syncGeofence(saved, force = true)
            com.puantajtakip.app.location.AutoTrackingService.sync(
                context = app,
                settings = saved,
                fromForeground = true
            )
            _geofenceStatus.value = geoResult
            evaluateLatestSensors(preferFreshGpsTime = false)
            com.puantajtakip.app.widget.PuantajWidgetProvider.updateAllWidgets(app)
            _snackbarMessage.value = "Yönetici ayarları kaydedildi • ${geoResult.statusLabelTr}"
        }
    }

    fun captureCurrentGpsForSettings(onCaptured: (Double, Double) -> Unit) {
        val current = settings.value
        if (current.isAdminLockConfigured && !_isAdminUnlocked.value) {
            _snackbarMessage.value = "İşyeri konumunu sadece yönetici değiştirebilir."
            return
        }
        viewModelScope.launch {
            _isCheckingSensors.value = true
            try {
                val reading = sensorMonitor.readSensors(preferFreshGpsTime = true)
                if (reading.gpsTimestamp != null) {
                    _gpsTimestamp.value = reading.gpsTimestamp
                }
                if (!reading.hasLocationPermission) {
                    _snackbarMessage.value = "Mevcut konumu almak için konum izni vermelisiniz."
                } else if (!reading.isLocationEnabled) {
                    _snackbarMessage.value = "Konum servisi (GPS) kapalı. Lütfen açın."
                } else if (reading.latitude != null && reading.longitude != null) {
                    onCaptured(reading.latitude, reading.longitude)
                    _snackbarMessage.value = "Mevcut GPS konumu alındı."
                } else {
                    _snackbarMessage.value = "GPS konumu alınamadı. Açık alanda tekrar deneyin."
                }
            } finally {
                _isCheckingSensors.value = false
            }
        }
    }

    fun captureCurrentWifiForSettings(onCaptured: (String) -> Unit) {
        val current = settings.value
        if (current.isAdminLockConfigured && !_isAdminUnlocked.value) {
            _snackbarMessage.value = "İşyeri Wi-Fi ağını sadece yönetici değiştirebilir."
            return
        }
        viewModelScope.launch {
            val reading = sensorMonitor.readSensors(preferFreshGpsTime = false)
            val ssid = reading.wifiSsid
            if (!reading.hasLocationPermission) {
                _snackbarMessage.value = "Wi-Fi adını okumak için konum izni gereklidir."
            } else if (ssid.isNullOrBlank()) {
                _snackbarMessage.value = "Bağlı Wi-Fi ağı okunamadı. Wi-Fi ve Konum servisinin açık olduğundan emin olun."
            } else {
                onCaptured(ssid)
                _snackbarMessage.value = "Wi-Fi ağı eklendi: $ssid"
            }
        }
    }

    fun exportAndPrepareEmail(targetMonth: YearMonth = _selectedMonth.value) {
        if (_isBusyAction.value) return
        viewModelScope.launch {
            _isBusyAction.value = true
            var pinChars: CharArray? = null
            try {
                val currentSettings = settingsRepo.getSettings()
                if (!currentSettings.isAdminLockConfigured) {
                    _snackbarMessage.value =
                        "Raporlar yalnızca Yönetici PIN'i ile şifrelenerek gönderilebilir. Önce Yönetici sekmesinden PIN belirleyin."
                    return@launch
                }

                pinChars = settingsRepo.unsealAdminPinForReportEncryption()
                if (pinChars == null || pinChars.isEmpty()) {
                    _snackbarMessage.value =
                        "Rapor şifreleme anahtarını etkinleştirmek için Yönetici sekmesinde bir kez PIN ile giriş yapın."
                    return@launch
                }

                val records = attendanceRepo.getMonthRecords(targetMonth)
                val generated = reportExporter.generateEncryptedReport(
                    yearMonth = targetMonth,
                    records = records,
                    employeeName = currentSettings.employeeName,
                    workplaceAddress = currentSettings.workplaceAddress,
                    adminPinChars = pinChars
                )
                val emailIntent = reportExporter.buildEncryptedEmailShareIntent(generated, currentSettings)
                _pendingEmailIntent.value = emailIntent
            } catch (e: Exception) {
                _snackbarMessage.value = "Şifreli rapor oluşturulamadı: ${e.message ?: "Bilinmeyen hata"}"
            } finally {
                pinChars?.fill('\u0000')
                _isBusyAction.value = false
            }
        }
    }

    fun handleMonthEndNotificationTap(targetMonth: YearMonth) {
        _selectedMonth.value = targetMonth
        _selectedTab.value = AppTab.REPORTS
        exportAndPrepareEmail(targetMonth)
    }

    fun sendTestMonthEndNotification() {
        viewModelScope.launch {
            val currentSettings = settingsRepo.getSettings()
            val targetMonth = _selectedMonth.value
            val records = attendanceRepo.getMonthRecords(targetMonth)
            val summary = MonthlyReportSummary.fromRecords(
                yearMonth = targetMonth,
                employeeName = currentSettings.employeeName,
                records = records,
                workplaceAddress = currentSettings.workplaceAddress
            )
            val shown = MonthEndNotificationHelper.showMonthEndNotification(
                context = app,
                summary = summary,
                recipientEmail = currentSettings.recipientEmail
            )
            _snackbarMessage.value = if (shown) {
                "Test bildirimi gönderildi. Bildirime dokunarak e-posta akışını deneyebilirsiniz."
            } else {
                "Bildirim izni verilmediği için bildirim gösterilemedi."
            }
        }
    }

    fun deleteRecord(id: Long) {
        val current = settings.value
        if (current.isAdminLockConfigured && !_isAdminUnlocked.value) {
            _snackbarMessage.value = "Kayıt silme işlemi yalnızca yönetici tarafından yapılabilir."
            return
        }
        viewModelScope.launch {
            attendanceRepo.deleteRecord(id)
            com.puantajtakip.app.widget.PuantajWidgetProvider.updateAllWidgets(app)
            _snackbarMessage.value = "Kayıt silindi."
        }
    }

    fun updateRecordNote(id: Long, note: String) {
        viewModelScope.launch {
            attendanceRepo.updateNote(id, note)
            _snackbarMessage.value = "Not güncellendi."
        }
    }

    companion object {
        private const val MAX_PIN_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 30_000L
    }
}
