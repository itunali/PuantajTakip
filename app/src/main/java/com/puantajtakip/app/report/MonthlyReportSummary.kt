package com.puantajtakip.app.report

import com.puantajtakip.app.data.model.AttendanceRecord
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class MonthlyReportSummary(
    val yearMonth: YearMonth,
    val employeeName: String,
    val workplaceAddress: String = "",
    val records: List<AttendanceRecord>,
    val distinctWorkDays: Int,
    val completedRecords: Int,
    val openRecords: Int,
    val totalMinutes: Long,
    val averageMinutesPerDay: Long
) {
    val monthTitleTr: String
        get() = formatMonthTitleTr(yearMonth)

    val fileBaseName: String
        get() {
            val ym = yearMonth.format(DateTimeFormatter.ofPattern("yyyy_MM"))
            val safeName = employeeName
                .trim()
                .replace(Regex("[^A-Za-z0-9ğüşöçıİĞÜŞÖÇ]+"), "_")
                .trim('_')
            return if (safeName.isNotEmpty()) "Puantaj_${ym}_$safeName" else "Puantaj_$ym"
        }

    companion object {
        private val MONTH_FORMATTER = DateTimeFormatter.ofPattern("MMMM yyyy", AttendanceRecord.TR_LOCALE)

        fun formatMonthTitleTr(yearMonth: YearMonth): String =
            yearMonth.atDay(1)
                .format(MONTH_FORMATTER)
                .replaceFirstChar { it.titlecase(AttendanceRecord.TR_LOCALE) }

        fun fromRecords(
            yearMonth: YearMonth,
            employeeName: String,
            records: List<AttendanceRecord>,
            workplaceAddress: String = ""
        ): MonthlyReportSummary {
            val sorted = records.sortedWith(
                compareBy<AttendanceRecord> { it.dateIso }.thenBy { it.checkInEpochMillis }
            )
            val distinctDays = sorted.map { it.dateIso }.distinct().size
            val completed = sorted.count { it.isCompleted }
            val open = sorted.size - completed
            val totalMins = sorted.sumOf { it.durationMinutes ?: 0L }
            val avgPerDay = if (distinctDays > 0) totalMins / distinctDays else 0L

            return MonthlyReportSummary(
                yearMonth = yearMonth,
                employeeName = employeeName.trim(),
                workplaceAddress = workplaceAddress.trim(),
                records = sorted,
                distinctWorkDays = distinctDays,
                completedRecords = completed,
                openRecords = open,
                totalMinutes = totalMins,
                averageMinutesPerDay = avgPerDay
            )
        }
    }
}

object ReportTextBuilder {

    fun buildSubject(summary: MonthlyReportSummary): String {
        val employeePart = summary.employeeName.takeIf { it.isNotBlank() }?.let { " - $it" } ?: ""
        return "Puantaj Raporu (Şifreli) - ${summary.monthTitleTr}$employeePart"
    }

    /**
     * Confidentiality-preserving email body for encrypted report delivery.
     * Detailed daily attendance rows are NEVER exposed in plaintext in the email body;
     * they are only accessible inside the AES-256 encrypted ZIP attachment using the Admin PIN.
     */
    fun buildEncryptedEmailBody(summary: MonthlyReportSummary): String {
        val sb = StringBuilder()
        sb.appendLine("Merhaba,")
        sb.appendLine()
        sb.appendLine("${summary.monthTitleTr} dönemine ait aylık puantaj raporları (Excel uyumlu CSV ve PDF), güvenliğiniz için Yönetici PIN kodu ile AES-256 şifrelenmiş ZIP arşivi olarak ekte sunulmuştur.")
        sb.appendLine()
        if (summary.employeeName.isNotBlank()) {
            sb.appendLine("Çalışan: ${summary.employeeName}")
        }
        if (summary.workplaceAddress.isNotBlank()) {
            sb.appendLine("İşyeri: ${summary.workplaceAddress}")
        }
        sb.appendLine("Dönem: ${summary.monthTitleTr}")
        sb.appendLine("Kayıt Adedi: ${summary.records.size}")
        sb.appendLine("Zaman Doğrulama: GPS Uydu Saati (Europe/Istanbul)")
        sb.appendLine()
        sb.appendLine("Dosyayı Açma Talimatı:")
        sb.appendLine("• Ekteki .zip dosyasını bilgisayarınızda (Windows 11, 7-Zip, WinRAR, macOS) veya telefonunuzda açarken uygulama ayarlarında belirlediğiniz Yönetici PIN kodunu girin.")
        sb.appendLine("• PIN kodu güvenlik nedeniyle e-posta içeriğinde paylaşılmamaktadır.")
        sb.appendLine()
        sb.appendLine("Puantaj Takip uygulaması ile oluşturulmuştur.")
        return sb.toString()
    }

    fun buildEmailBody(
        summary: MonthlyReportSummary,
        zoneId: ZoneId = com.puantajtakip.app.time.TrustedGpsTimestamp.TURKEY_ZONE_ID
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Merhaba,")
        sb.appendLine()
        sb.appendLine("${summary.monthTitleTr} dönemine ait aylık puantaj raporu ekte CSV (Excel) ve PDF formatlarında sunulmuştur.")
        sb.appendLine("Tüm tarih ve saat kayıtları GPS uydu saatinden (Europe/Istanbul) doğrulanarak alınmıştır.")
        sb.appendLine()
        if (summary.employeeName.isNotBlank()) {
            sb.appendLine("Çalışan: ${summary.employeeName}")
        }
        if (summary.workplaceAddress.isNotBlank()) {
            sb.appendLine("İşyeri: ${summary.workplaceAddress}")
        }
        sb.appendLine("Dönem: ${summary.monthTitleTr}")
        sb.appendLine("Toplam Çalışılan Gün: ${summary.distinctWorkDays}")
        sb.appendLine("Toplam Çalışma Süresi: ${AttendanceRecord.formatDuration(summary.totalMinutes)} (${AttendanceRecord.formatDurationDecimalHours(summary.totalMinutes)} saat)")
        sb.appendLine("Günlük Ortalama: ${AttendanceRecord.formatDuration(summary.averageMinutesPerDay)}")
        sb.appendLine("Tamamlanan Kayıt: ${summary.completedRecords} | Açık Kayıt: ${summary.openRecords}")
        sb.appendLine()

        if (summary.records.isNotEmpty()) {
            sb.appendLine("Günlük Özet:")
            sb.appendLine("----------------------------------------")
            summary.records.forEach { rec ->
                val dur = rec.durationMinutes?.let { AttendanceRecord.formatDuration(it) } ?: "Devam ediyor"
                sb.appendLine(
                    "${rec.formattedDateTr()} (${rec.dayOfWeekTr()}) | " +
                        "Giriş: ${rec.formattedCheckInTime(zoneId)} - Çıkış: ${rec.formattedCheckOutTime(zoneId)} | " +
                        "$dur [${rec.recordTypeLabelTr} • ${rec.checkInMethod}]"
                )
            }
            sb.appendLine("----------------------------------------")
        } else {
            sb.appendLine("Bu dönem için kayıtlı giriş-çıkış bulunmamaktadır.")
        }

        sb.appendLine()
        sb.appendLine("Puantaj Takip uygulaması ile oluşturulmuştur.")
        return sb.toString()
    }
}
