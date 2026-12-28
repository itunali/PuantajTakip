package com.puantajtakip.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.puantajtakip.app.MainActivity
import com.puantajtakip.app.R
import com.puantajtakip.app.data.AttendanceRepository
import com.puantajtakip.app.data.local.PuantajDatabase
import com.puantajtakip.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Home screen widget providing a single toggling Morning Check-In / Evening Check-Out button
 * backed by GPS/Wi-Fi verification and tamper-proof GPS satellite time.
 */
class PuantajWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgetIds(appContext, appWidgetManager, appWidgetIds, isBusy = false, statusOverride = null)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_ATTENDANCE) {
            val appContext = context.applicationContext
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val manager = AppWidgetManager.getInstance(appContext)
                    val ids = getPlacedWidgetIds(appContext, manager)
                    if (ids.isNotEmpty()) {
                        updateWidgetIds(appContext, manager, ids, isBusy = true, statusOverride = null)
                    }
                    WidgetAttendanceWorker.enqueueToggle(appContext)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_ATTENDANCE = "com.puantajtakip.app.ACTION_WIDGET_TOGGLE_ATTENDANCE"
        private const val REQUEST_CODE_TOGGLE = 5101
        private const val REQUEST_CODE_OPEN_APP = 5102

        fun getPlacedWidgetIds(
            context: Context,
            manager: AppWidgetManager = AppWidgetManager.getInstance(context)
        ): IntArray {
            val component = ComponentName(context, PuantajWidgetProvider::class.java)
            return manager.getAppWidgetIds(component)
        }

        fun refreshAllAsync(context: Context, statusOverride: String? = null) {
            val appContext = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                updateAllWidgets(appContext, statusOverride)
            }
        }

        suspend fun updateAllWidgets(
            context: Context,
            statusOverride: String? = null
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = getPlacedWidgetIds(context, manager)
            if (ids.isEmpty()) return
            updateWidgetIds(context, manager, ids, isBusy = false, statusOverride = statusOverride)
        }

        private suspend fun updateWidgetIds(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            isBusy: Boolean,
            statusOverride: String?
        ) {
            val settings = SettingsRepository(context).getSettings()
            val activeShift = AttendanceRepository(
                PuantajDatabase.getInstance(context).attendanceDao()
            ).getActiveShift()

            val uiState = WidgetUiStateMapper.map(
                activeShift = activeShift,
                workplaceLabel = settings.workplaceAddress,
                isBusy = isBusy,
                statusOverride = statusOverride
            )

            val buttonBgRes = when (uiState.mode) {
                WidgetVisualMode.CHECK_IN -> R.drawable.widget_btn_checkin
                WidgetVisualMode.CHECK_OUT -> R.drawable.widget_btn_checkout
                WidgetVisualMode.BUSY -> R.drawable.widget_btn_busy
            }

            val toggleIntent = Intent(context, PuantajWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_ATTENDANCE
            }
            val togglePendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_TOGGLE,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openAppPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_APP,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_puantaj).apply {
                    setTextViewText(R.id.widget_title, uiState.titleText)
                    setTextViewText(R.id.widget_time_badge, uiState.badgeText)
                    setTextViewText(R.id.widget_toggle_button, uiState.buttonText)
                    setTextViewText(R.id.widget_status, uiState.statusText)
                    setInt(R.id.widget_toggle_button, "setBackgroundResource", buttonBgRes)

                    setOnClickPendingIntent(R.id.widget_header, openAppPendingIntent)
                    setOnClickPendingIntent(R.id.widget_status, openAppPendingIntent)
                    if (!isBusy) {
                        setOnClickPendingIntent(R.id.widget_toggle_button, togglePendingIntent)
                    } else {
                        setOnClickPendingIntent(R.id.widget_toggle_button, openAppPendingIntent)
                    }
                }
                manager.updateAppWidget(widgetId, views)
            }
        }
    }
}
