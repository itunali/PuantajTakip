package com.puantajtakip.app.report

import com.puantajtakip.app.data.model.AttendanceRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class ReportGenerationTest {

    private val zone = ZoneId.of("Europe/Istanbul")

    private fun epoch(year: Int, month: Int, day: Int, hour: Int, min: Int): Long =
        LocalDateTime.of(year, month, day, hour, min).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun monthlySummaryAndCsv_computesTotalsAndEscapesCorrectly() {
        val records = listOf(
            AttendanceRecord(
                id = 1L,
                dateIso = "2026-12-01",
                checkInEpochMillis = epoch(2026, 12, 1, 9, 0),
                checkOutEpochMillis = epoch(2026, 12, 1, 18, 0),
                checkInMethod = "Wi-Fi",
                checkOutMethod = "Wi-Fi",
                checkInDetail = "Wi-Fi: Ofis_WiFi",
                checkOutDetail = "Wi-Fi: Ofis_WiFi",
                note = "Normal mesai; toplantı"
            ),
            AttendanceRecord(
                id = 2L,
                dateIso = "2026-12-02",
                checkInEpochMillis = epoch(2026, 12, 2, 8, 30),
                checkOutEpochMillis = epoch(2026, 12, 2, 17, 0),
                checkInMethod = "GPS",
                checkOutMethod = "GPS + Wi-Fi",
                checkInDetail = "GPS (22 m)",
                checkOutDetail = "GPS (15 m) + Wi-Fi: Ofis_WiFi"
            )
        )

        val summary = MonthlyReportSummary.fromRecords(
            yearMonth = YearMonth.of(2026, 12),
            employeeName = "Ahmet Yılmaz",
            records = records
        )

        assertEquals(2, summary.distinctWorkDays)
        assertEquals(2, summary.completedRecords)
        assertEquals(0, summary.openRecords)
        // 9h (540m) + 8h30m (510m) = 1050m (17h 30m)
        assertEquals(1050L, summary.totalMinutes)
        assertEquals(525L, summary.averageMinutesPerDay)

        val csv = CsvReportGenerator.generateCsvContent(summary, zone)
        assertTrue("CSV must start with UTF-8 BOM", csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("Aylık Puantaj Raporu"))
        assertTrue(csv.contains("Ahmet Yılmaz"))
        assertTrue(csv.contains("01.12.2026"))
        assertTrue(csv.contains("09:00;18:00"))
        assertTrue("Semicolon in note must be quoted", csv.contains("\"Normal mesai; toplantı\""))
        assertTrue(csv.contains("17s 30dk"))

        val subject = ReportTextBuilder.buildSubject(summary)
        assertTrue(subject.contains("Ahmet Yılmaz"))
        assertTrue(subject.contains("2026"))
    }
}
