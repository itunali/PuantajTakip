package com.puantajtakip.app.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.puantajtakip.app.MainActivity
import com.puantajtakip.app.data.model.AttendanceRecord

/**
 * Posts strictly silent notifications (no sound, no vibration, no heads-up interruption)
 * whenever automatic geofence check-in or check-out is recorded.
 */
object AutoAttendanceNotificationHelper {

    const val SILENT_CHANNEL_ID = "auto_attendance_silent_channel"
    const val TRACKING_CHANNEL_ID = "auto_tracking_service_channel"
    const val TRACKING_NOTIFICATION_ID = 3100
    private const val NOTIFICATION_ID_CHECK_IN = 3101
    private const val NOTIFICATION_ID_CHECK_OUT = 3102

    fun ensureSilentChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = NotificationChannel(
                SILENT_CHANNEL_ID,
                "Otomatik Giriş / Çıkış (Sessiz)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "İşyeri konumuna giriş veya çıkış yapıldığında sessiz bilgilendirme gösterir."
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
            }
            nm?.createNotificationChannel(channel)
            ensureTrackingChannel(context)
        }
    }

    fun ensureTrackingChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = NotificationChannel(
                TRACKING_CHANNEL_ID,
                "Arka Plan Konum Takibi",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Telefon cepte ve ekran kapalıyken otomatik giriş-çıkış algılamak için sessiz servis bildirimi."
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
            }
            nm?.createNotificationChannel(channel)
        }
    }

    fun buildTrackingNotification(
        context: Context,
        statusText: String = "İşyeri giriş/çıkışı arka planda takip ediliyor"
    ): android.app.Notification {
        ensureTrackingChannel(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            TRACKING_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, TRACKING_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Puantaj Takip • Otomatik takip aktif")
            .setContentText(statusText)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun showSilentCheckInNotification(context: Context, record: AttendanceRecord): Boolean {
        val timeStr = record.formattedCheckInTime()
        val body = "$timeStr • ${record.timeSource}\nİşyeri konumuna ulaşıldı, sabah giriş kaydı otomatik oluşturuldu."
        return postSilentNotification(
            context = context,
            notificationId = NOTIFICATION_ID_CHECK_IN,
            title = "Otomatik Giriş Kaydedildi ($timeStr)",
            shortText = "$timeStr • İşyeri konumuna giriş yapıldı (${record.timeSource})",
            bigText = body
        )
    }

    fun showSilentCheckOutNotification(context: Context, record: AttendanceRecord): Boolean {
        val timeStr = record.formattedCheckOutTime()
        val durStr = record.durationMinutes?.let { AttendanceRecord.formatDuration(it) } ?: ""
        val notificationBody = "$timeStr • Süre: $durStr • ${record.timeSource}\nİşyeri konumundan uzaklaşıldı, akşam çıkış kaydı otomatik oluşturuldu."
        return postSilentNotification(
            context = context,
            notificationId = NOTIFICATION_ID_CHECK_OUT,
            title = "Otomatik Çıkış Kaydedildi ($timeStr)",
            shortText = "$timeStr • Toplam: $durStr (${record.timeSource})",
            bigText = notificationBody
        )
    }

    fun showSilentWidgetNotification(
        context: Context,
        title: String,
        message: String
    ): Boolean = postSilentNotification(
        context = context,
        notificationId = NOTIFICATION_ID_WIDGET,
        title = title,
        shortText = message,
        bigText = message
    )

    private const val NOTIFICATION_ID_WIDGET = 3103

    private fun postSilentNotification(
        context: Context,
        notificationId: Int,
        title: String,
        shortText: String,
        bigText: String
    ): Boolean {
        ensureSilentChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, SILENT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }
}
