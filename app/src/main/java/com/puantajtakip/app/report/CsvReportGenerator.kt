package com.puantajtakip.app.report

import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.time.TrustedGpsTimestamp
import java.io.File
import java.time.ZoneId

object CsvReportGenerator {

    private const val UTF8_BOM = "\uFEFF"
    private const val DELIMITER = ";"

    /**
     * Generates an Excel-friendly (Turkish locale semicolon-delimited, UTF-8 with BOM) CSV string.
     */
    fun generateCsvContent(
        summary: MonthlyReportSummary,
        zoneId: ZoneId = TrustedGpsTimestamp.TURKEY_ZONE_ID
    ): String {
        val sb = StringBuilder()
        sb.append(UTF8_BOM)

        // Header metadata rows
        sb.appendLine(row("Rapor", "Aylık Puantaj Raporu"))
        sb.appendLine(row("Dönem", summary.monthTitleTr))
        if (summary.employeeName.isNotBlank()) {
            sb.appendLine(row("Çalışan", summary.employeeName))
        }
        if (summary.workplaceAddress.isNotBlank()) {
            sb.appendLine(row("İşyeri", summary.workplaceAddress))
        }
        sb.appendLine(row("Zaman Doğrulama", "GPS Uydu Saati (Europe/Istanbul)"))
        sb.appendLine()

        // Column headers
        sb.appendLine(
            row(
                "Tarih",
                "Gün",
                "Giriş Saati",
                "Çıkış Saati",
                "Çalışma Süresi",
                "Süre (Saat)",
                "Kayıt Türü",
                "Saat Kaynağı",
                "Giriş Yöntemi",
                "Çıkış Yöntemi",
                "Giriş Detayı",
                "Çıkış Detayı",
                "Not"
            )
        )

        for (record in summary.records) {
            val durFormatted = record.durationMinutes?.let { AttendanceRecord.formatDuration(it) } ?: "Devam ediyor"
            val durDecimal = record.durationMinutes?.let { AttendanceRecord.formatDurationDecimalHours(it) } ?: ""
            sb.appendLine(
                row(
                    record.formattedDateTr(),
                    record.dayOfWeekTr(),
                    record.formattedCheckInTime(zoneId),
                    record.formattedCheckOutTime(zoneId),
                    durFormatted,
                    durDecimal,
                    record.recordTypeLabelTr,
                    record.timeSource,
                    record.checkInMethod,
                    record.checkOutMethod ?: "",
                    record.checkInDetail,
                    record.checkOutDetail,
                    record.note
                )
            )
        }

        sb.appendLine()
        sb.appendLine(row("Toplam Çalışılan Gün", summary.distinctWorkDays.toString()))
        sb.appendLine(row("Toplam Çalışma Süresi", AttendanceRecord.formatDuration(summary.totalMinutes)))
        sb.appendLine(row("Toplam Saat (Ondalık)", AttendanceRecord.formatDurationDecimalHours(summary.totalMinutes)))
        sb.appendLine(row("Günlük Ortalama", AttendanceRecord.formatDuration(summary.averageMinutesPerDay)))
        sb.appendLine(row("Tamamlanan Kayıt", summary.completedRecords.toString()))
        sb.appendLine(row("Açık Kayıt", summary.openRecords.toString()))

        return sb.toString()
    }

    fun writeToFile(
        targetFile: File,
        summary: MonthlyReportSummary,
        zoneId: ZoneId = TrustedGpsTimestamp.TURKEY_ZONE_ID
    ): File {
        targetFile.parentFile?.mkdirs()
        targetFile.writeText(generateCsvContent(summary, zoneId), Charsets.UTF_8)
        return targetFile
    }

    private fun row(vararg columns: String): String =
        columns.joinToString(DELIMITER) { escapeCell(it) }

    private fun escapeCell(value: String): String {
        val needsQuotes = value.contains(DELIMITER) ||
            value.contains('"') ||
            value.contains('\n') ||
            value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
