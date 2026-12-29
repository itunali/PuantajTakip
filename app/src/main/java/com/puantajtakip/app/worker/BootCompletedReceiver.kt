package com.puantajtakip.app.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.puantajtakip.app.data.settings.SettingsRepository
import com.puantajtakip.app.location.WorkplaceGeofenceManager
import com.puantajtakip.app.widget.PuantajWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val settings = SettingsRepository(appContext).getSettings()
                MonthEndScheduler.scheduleNext(appContext, settings)
                WorkplaceGeofenceManager(appContext).syncGeofence(settings, force = true)
                com.puantajtakip.app.location.AutoTrackingService.sync(
                    context = appContext,
                    settings = settings,
                    fromForeground = false
                )
                PuantajWidgetProvider.updateAllWidgets(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
