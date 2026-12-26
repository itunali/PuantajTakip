package com.puantajtakip.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.puantajtakip.app.data.AttendanceRepository
import com.puantajtakip.app.data.local.PuantajDatabase
import com.puantajtakip.app.data.settings.SettingsRepository
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.report.MonthlyReportSummary
import java.time.YearMonth
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

class MonthEndReportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settingsRepo = SettingsRepository(applicationContext)
        val settings = settingsRepo.getSettings()

        if (!settings.monthEndReminderEnabled) {
            return Result.success()
        }

        val db = PuantajDatabase.getInstance(applicationContext)
        val attendanceRepo = AttendanceRepository(db.attendanceDao())
        val currentMonth = YearMonth.now()
        val records = attendanceRepo.getMonthRecords(currentMonth)
        val summary = MonthlyReportSummary.fromRecords(
            yearMonth = currentMonth,
            employeeName = settings.employeeName,
            records = records
        )

        MonthEndNotificationHelper.showMonthEndNotification(
            context = applicationContext,
            summary = summary,
            recipientEmail = settings.recipientEmail
        )

        // Schedule next month's reminder (use now + 2 minutes so we reliably advance to next month-end)
        MonthEndScheduler.scheduleNext(
            context = applicationContext,
            settings = settings,
            now = ZonedDateTime.now().plusMinutes(2)
        )

        return Result.success()
    }
}

object MonthEndScheduler {
    private const val UNIQUE_WORK_NAME = "month_end_puantaj_report_work"

    fun scheduleNext(
        context: Context,
        settings: WorkplaceSettings,
        now: ZonedDateTime = ZonedDateTime.now()
    ) {
        val workManager = WorkManager.getInstance(context)
        if (!settings.monthEndReminderEnabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val delayMs = MonthEndScheduleCalculator.delayMillisUntilNextTrigger(
            now = now,
            targetHour = settings.reminderHour,
            targetMinute = settings.reminderMinute
        )

        val request = OneTimeWorkRequestBuilder<MonthEndReportWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .addTag(UNIQUE_WORK_NAME)
            .build()

        workManager.enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
