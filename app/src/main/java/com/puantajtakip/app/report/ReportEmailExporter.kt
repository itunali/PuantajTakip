package com.puantajtakip.app.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.time.TrustedGpsTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.YearMonth
import java.time.ZoneId

data class GeneratedEncryptedReport(
    val zipFile: File,
    val zipUri: Uri,
    val summary: MonthlyReportSummary
)

class ReportEmailExporter(private val context: Context) {

    /**
     * Generates CSV + PDF temporarily, encrypts BOTH into an AES-256 password-protected ZIP
     * using [adminPinChars], and immediately deletes the temporary plaintext CSV & PDF files
     * so unencrypted reports never remain on disk.
     */
    suspend fun generateEncryptedReport(
        yearMonth: YearMonth,
        records: List<AttendanceRecord>,
        employeeName: String,
        workplaceAddress: String = "",
        adminPinChars: CharArray,
        zoneId: ZoneId = TrustedGpsTimestamp.TURKEY_ZONE_ID
    ): GeneratedEncryptedReport = withContext(Dispatchers.IO) {
        val summary = MonthlyReportSummary.fromRecords(
            yearMonth = yearMonth,
            employeeName = employeeName,
            records = records,
            workplaceAddress = workplaceAddress
        )
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        // Clean up any leftover plaintext files from earlier versions
        reportsDir.listFiles()?.forEach { existing ->
            if (existing.extension.equals("csv", ignoreCase = true) ||
                existing.extension.equals("pdf", ignoreCase = true)
            ) {
                existing.delete()
            }
        }

        val tempCsvFile = File(reportsDir, "${summary.fileBaseName}.csv")
        val tempPdfFile = File(reportsDir, "${summary.fileBaseName}.pdf")
        val encryptedZipFile = File(reportsDir, "${summary.fileBaseName}_Sifreli.zip")

        try {
            CsvReportGenerator.writeToFile(tempCsvFile, summary, zoneId)
            PdfReportGenerator.writeToFile(tempPdfFile, summary, zoneId)

            EncryptedReportArchiver.createEncryptedZip(
                targetZipFile = encryptedZipFile,
                filesToArchive = listOf(tempCsvFile, tempPdfFile),
                password = adminPinChars
            )
        } finally {
            // Immediately wipe plaintext report files and PIN characters from memory
            tempCsvFile.delete()
            tempPdfFile.delete()
            adminPinChars.fill('\u0000')
        }

        val authority = "${context.packageName}.fileprovider"
        val zipUri = FileProvider.getUriForFile(context, authority, encryptedZipFile)

        GeneratedEncryptedReport(
            zipFile = encryptedZipFile,
            zipUri = zipUri,
            summary = summary
        )
    }

    /**
     * Builds an ACTION_SEND Intent pre-filled with recipient email, subject,
     * confidentiality-preserving body, and the AES-256 encrypted ZIP attachment.
     */
    fun buildEncryptedEmailShareIntent(
        generated: GeneratedEncryptedReport,
        settings: WorkplaceSettings
    ): Intent {
        val subject = ReportTextBuilder.buildSubject(generated.summary)
        val body = ReportTextBuilder.buildEncryptedEmailBody(generated.summary)

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            if (settings.recipientEmail.isNotBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(settings.recipientEmail.trim()))
            }
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putExtra(Intent.EXTRA_STREAM, generated.zipUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, "Şifreli Puantaj Raporu (ZIP)", generated.zipUri)
        }

        return Intent.createChooser(sendIntent, "Şifreli Puantaj Raporunu E-posta ile Gönder").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
