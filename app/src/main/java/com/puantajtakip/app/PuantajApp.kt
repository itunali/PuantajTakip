package com.puantajtakip.app

import android.app.Application
import com.puantajtakip.app.data.AttendanceRepository
import com.puantajtakip.app.data.local.PuantajDatabase
import com.puantajtakip.app.data.settings.SettingsRepository
import com.puantajtakip.app.location.AutoAttendanceLogStore
import com.puantajtakip.app.location.AutoAttendanceProcessor
import com.puantajtakip.app.location.LocationWifiMonitor
import com.puantajtakip.app.location.WorkplaceGeofenceManager
import com.puantajtakip.app.report.ReportEmailExporter
import com.puantajtakip.app.time.TrustedGpsClock
import com.puantajtakip.app.widget.PuantajWidgetProvider
import com.puantajtakip.app.worker.AutoAttendanceNotificationHelper
import com.puantajtakip.app.worker.MonthEndNotificationHelper
import com.puantajtakip.app.worker.MonthEndScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PuantajApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database by lazy { PuantajDatabase.getInstance(this) }
    val attendanceRepository by lazy { AttendanceRepository(database.attendanceDao()) }
    val settingsRepository by lazy { SettingsRepository(this) }
    val trustedGpsClock by lazy { TrustedGpsClock(this) }
    val locationWifiMonitor by lazy { LocationWifiMonitor(this, trustedGpsClock) }
    val geofenceManager by lazy { WorkplaceGeofenceManager(this) }
    val autoAttendanceProcessor by lazy { AutoAttendanceProcessor(this) }
    val autoAttendanceLogStore by lazy { AutoAttendanceLogStore(this) }
    val reportEmailExporter by lazy { ReportEmailExporter(this) }

    override fun onCreate() {
        super.onCreate()
        MonthEndNotificationHelper.ensureChannel(this)
        AutoAttendanceNotificationHelper.ensureSilentChannel(this)
        appScope.launch {
            val settings = settingsRepository.getSettings()
            MonthEndScheduler.scheduleNext(this@PuantajApp, settings)
            geofenceManager.syncGeofence(settings)
            com.puantajtakip.app.location.AutoTrackingService.sync(
                context = this@PuantajApp,
                settings = settings,
                fromForeground = false
            )
            PuantajWidgetProvider.updateAllWidgets(this@PuantajApp)
        }
    }
}
