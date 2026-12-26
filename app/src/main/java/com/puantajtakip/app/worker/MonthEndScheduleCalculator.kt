package com.puantajtakip.app.worker

import java.time.Duration
import java.time.YearMonth
import java.time.ZonedDateTime

object MonthEndScheduleCalculator {

    /**
     * Computes the next month-end trigger timestamp at [targetHour]:[targetMinute].
     * Automatically handles 28, 29 (leap year), 30, and 31-day months.
     */
    fun nextMonthEndTrigger(
        now: ZonedDateTime,
        targetHour: Int,
        targetMinute: Int
    ): ZonedDateTime {
        val safeHour = targetHour.coerceIn(0, 23)
        val safeMinute = targetMinute.coerceIn(0, 59)

        val currentYm = YearMonth.from(now)
        val thisMonthEnd = currentYm.atEndOfMonth()
            .atTime(safeHour, safeMinute, 0, 0)
            .atZone(now.zone)

        return if (thisMonthEnd.isAfter(now)) {
            thisMonthEnd
        } else {
            val nextYm = currentYm.plusMonths(1)
            nextYm.atEndOfMonth()
                .atTime(safeHour, safeMinute, 0, 0)
                .atZone(now.zone)
        }
    }

    fun delayMillisUntilNextTrigger(
        now: ZonedDateTime,
        targetHour: Int,
        targetMinute: Int
    ): Long {
        val next = nextMonthEndTrigger(now, targetHour, targetMinute)
        return Duration.between(now, next).toMillis().coerceAtLeast(60_000L)
    }
}
