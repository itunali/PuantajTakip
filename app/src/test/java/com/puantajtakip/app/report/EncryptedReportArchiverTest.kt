package com.puantajtakip.app.report

import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.time.TrustedGpsTimestamp
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDateTime
import java.time.YearMonth

class EncryptedReportArchiverTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun encryptedZip_opensOnlyWithCorrectAdminPin_andRejectsWrongPin() {
        val dir = tempFolder.newFolder("reports")
        val csvFile = File(dir, "Puantaj_2026_12.csv").apply {
            writeText("\uFEFFTarih;Giriş;Çıkış\n01.12.2026;09:00;18:00\n", Charsets.UTF_8)
        }
        val pdfPlaceholder = File(dir, "Puantaj_2026_12.pdf").apply {
            writeBytes("%PDF-1.4\n%fake-pdf-payload\n".toByteArray(Charsets.UTF_8))
        }
        val zipFile = File(dir, "Puantaj_2026_12_Sifreli.zip")

        val adminPin = "482951"
        EncryptedReportArchiver.createEncryptedZip(
            targetZipFile = zipFile,
            filesToArchive = listOf(csvFile, pdfPlaceholder),
            password = adminPin.toCharArray()
        )

        assertTrue(zipFile.exists())
        assertTrue(ZipFile(zipFile).isEncrypted)

        // 1. Attempting extraction with WRONG PIN must fail
        val wrongExtractDir = tempFolder.newFolder("wrong_out")
        try {
            ZipFile(zipFile, "000000".toCharArray()).extractAll(wrongExtractDir.absolutePath)
            fail("Expected ZipException when extracting with wrong Admin PIN")
        } catch (expected: ZipException) {
            assertEquals(ZipException.Type.WRONG_PASSWORD, expected.type)
        }

        // 2. Extracting with CORRECT Admin PIN recovers both CSV and PDF intact
        val okExtractDir = tempFolder.newFolder("ok_out")
        ZipFile(zipFile, adminPin.toCharArray()).extractAll(okExtractDir.absolutePath)

        val extractedCsv = File(okExtractDir, "Puantaj_2026_12.csv")
        val extractedPdf = File(okExtractDir, "Puantaj_2026_12.pdf")
        assertTrue(extractedCsv.exists())
        assertTrue(extractedPdf.exists())
        assertEquals(csvFile.readText(Charsets.UTF_8), extractedCsv.readText(Charsets.UTF_8))
        assertEquals(pdfPlaceholder.readText(Charsets.UTF_8), extractedPdf.readText(Charsets.UTF_8))
    }

    @Test
    fun encryptedEmailBody_doesNotLeakPlaintextAttendanceTimes() {
        val zone = TrustedGpsTimestamp.TURKEY_ZONE_ID
        val rec = AttendanceRecord(
            id = 1L,
            dateIso = "2026-12-01",
            checkInEpochMillis = LocalDateTime.of(2026, 12, 1, 8, 47).atZone(zone).toInstant().toEpochMilli(),
            checkOutEpochMillis = LocalDateTime.of(2026, 12, 1, 18, 13).atZone(zone).toInstant().toEpochMilli(),
            checkInMethod = "GPS (Otomatik)",
            note = "Gizli proje toplantısı"
        )
        val summary = MonthlyReportSummary.fromRecords(
            yearMonth = YearMonth.of(2026, 12),
            employeeName = "Ahmet Yılmaz",
            records = listOf(rec),
            workplaceAddress = "Merkez Ofis"
        )

        val body = ReportTextBuilder.buildEncryptedEmailBody(summary)
        assertTrue(body.contains("AES-256"))
        assertTrue(body.contains("Yönetici PIN"))
        assertFalse("Plaintext check-in time must not leak into email body", body.contains("08:47"))
        assertFalse("Plaintext check-out time must not leak into email body", body.contains("18:13"))
        assertFalse("Private record notes must not leak into email body", body.contains("Gizli proje toplantısı"))
    }
}
