package com.puantajtakip.app.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.WorkplaceSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.YearMonth
import java.time.ZoneId

data class GeneratedReportFiles(
    val csvFile: File,
    val pdfFile: File,
    val csvUri: Uri,
    val pdfUri: Uri,
    val summary: MonthlyReportSummary
)

class ReportEmailExporter(private val context: Context) {

    suspend fun generateReports(
        yearMonth: YearMonth,
        records: List<AttendanceRecord>,
        employeeName: String,
        workplaceAddress: String = "",
        zoneId: ZoneId = com.puantajtakip.app.time.TrustedGpsTimestamp.TURKEY_ZONE_ID
    ): GeneratedReportFiles = withContext(Dispatchers.IO) {
        val summary = MonthlyReportSummary.fromRecords(
            yearMonth = yearMonth,
            employeeName = employeeName,
            records = records,
            workplaceAddress = workplaceAddress
        )
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }

        val csvFile = File(reportsDir, "${summary.fileBaseName}.csv")
        val pdfFile = File(reportsDir, "${summary.fileBaseName}.pdf")

        CsvReportGenerator.writeToFile(csvFile, summary, zoneId)
        PdfReportGenerator.writeToFile(pdfFile, summary, zoneId)

        val authority = "${context.packageName}.fileprovider"
        val csvUri = FileProvider.getUriForFile(context, authority, csvFile)
        val pdfUri = FileProvider.getUriForFile(context, authority, pdfFile)

        GeneratedReportFiles(
            csvFile = csvFile,
            pdfFile = pdfFile,
            csvUri = csvUri,
            pdfUri = pdfUri,
            summary = summary
        )
    }

    /**
     * Builds an ACTION_SEND_MULTIPLE Intent pre-filled with recipient email, subject,
     * Turkish summary body, and both CSV & PDF attachments so Gmail/Outlook opens ready to send.
     */
    fun buildEmailShareIntent(
        generated: GeneratedReportFiles,
        settings: WorkplaceSettings,
        zoneId: ZoneId = com.puantajtakip.app.time.TrustedGpsTimestamp.TURKEY_ZONE_ID
    ): Intent {
        val subject = ReportTextBuilder.buildSubject(generated.summary)
        val body = ReportTextBuilder.buildEmailBody(generated.summary, zoneId)
        val uris = arrayListOf(generated.csvUri, generated.pdfUri)

        val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/csv", "application/pdf"))
            if (settings.recipientEmail.isNotBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(settings.recipientEmail.trim()))
            }
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

            // Attach ClipData so URI read permissions propagate cleanly to all email apps
            val clipData = ClipData.newUri(context.contentResolver, "Puantaj CSV", generated.csvUri)
            clipData.addItem(ClipData.Item(generated.pdfUri))
            this.clipData = clipData
        }

        return Intent.createChooser(sendIntent, "Puantaj Raporunu E-posta ile Gönder").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
