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
import com.puantajtakip.app.report.MonthlyReportSummary
import java.time.YearMonth

object MonthEndNotificationHelper {

    const val CHANNEL_ID = "month_end_report_channel"
    private const val NOTIFICATION_ID = 3001

    const val EXTRA_OPEN_REPORT_EMAIL = "extra_open_report_email"
    const val EXTRA_REPORT_YEAR = "extra_report_year"
    const val EXTRA_REPORT_MONTH = "extra_report_month"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Ay Sonu Puantaj Raporu",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Ay sonunda puantaj raporunuzu e-posta ile göndermenizi hatırlatır."
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    fun showMonthEndNotification(
        context: Context,
        summary: MonthlyReportSummary,
        recipientEmail: String
    ): Boolean {
        ensureChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_REPORT_EMAIL, true)
            putExtra(EXTRA_REPORT_YEAR, summary.yearMonth.year)
            putExtra(EXTRA_REPORT_MONTH, summary.yearMonth.monthValue)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val recipientHint = recipientEmail.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
        val totalStr = AttendanceRecord.formatDuration(summary.totalMinutes)
        val bodyText = "${summary.monthTitleTr}: ${summary.distinctWorkDays} gün, toplam $totalStr. " +
            "CSV ve PDF raporlarını e-posta uygulamasıyla göndermek için dokunun$recipientHint."

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("Ay Sonu Puantaj Raporu Hazır")
            .setContentText("${summary.monthTitleTr} raporunu göndermek için dokunun")
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                android.R.drawable.ic_menu_send,
                "E-posta ile Gönder",
                pendingIntent
            )
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun parseTargetMonthFromIntent(intent: Intent?): YearMonth? {
        if (intent == null || !intent.getBooleanExtra(EXTRA_OPEN_REPORT_EMAIL, false)) {
            return null
        }
        val year = intent.getIntExtra(EXTRA_REPORT_YEAR, -1)
        val month = intent.getIntExtra(EXTRA_REPORT_MONTH, -1)
        return if (year > 2000 && month in 1..12) {
            YearMonth.of(year, month)
        } else {
            YearMonth.now()
        }
    }
}
