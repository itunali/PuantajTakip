package com.puantajtakip.app.worker

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class MonthEndScheduleCalculatorTest {

    private val zone = ZoneId.of("Europe/Istanbul")

    @Test
    fun midMonth_targetsCurrentMonthEnd() {
        val now = ZonedDateTime.of(2026, 12, 15, 10, 0, 0, 0, zone)
        val next = MonthEndScheduleCalculator.nextMonthEndTrigger(now, 18, 30)
        assertEquals(ZonedDateTime.of(2026, 12, 31, 18, 30, 0, 0, zone), next)
    }

    @Test
    fun afterTriggerOnLastDay_advancesToNextMonthEnd() {
        val now = ZonedDateTime.of(2026, 12, 31, 18, 31, 0, 0, zone)
        val next = MonthEndScheduleCalculator.nextMonthEndTrigger(now, 18, 30)
        assertEquals(ZonedDateTime.of(2027, 1, 31, 18, 30, 0, 0, zone), next)
    }

    @Test
    fun leapYearFebruary_targetsFeb29() {
        val now = ZonedDateTime.of(2028, 2, 10, 9, 0, 0, 0, zone)
        val next = MonthEndScheduleCalculator.nextMonthEndTrigger(now, 18, 0)
        assertEquals(ZonedDateTime.of(2028, 2, 29, 18, 0, 0, 0, zone), next)
    }

    @Test
    fun nonLeapYearFebruary_targetsFeb28() {
        val now = ZonedDateTime.of(2026, 2, 10, 9, 0, 0, 0, zone)
        val next = MonthEndScheduleCalculator.nextMonthEndTrigger(now, 18, 0)
        assertEquals(ZonedDateTime.of(2026, 2, 28, 18, 0, 0, 0, zone), next)
    }
}
