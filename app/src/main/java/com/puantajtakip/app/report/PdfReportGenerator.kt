package com.puantajtakip.app.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.puantajtakip.app.data.model.AttendanceRecord
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595 // A4 width in PostScript points
    private const val PAGE_HEIGHT = 842 // A4 height in PostScript points
    private const val MARGIN_X = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2)

    private val GENERATED_AT_FORMATTER = DateTimeFormatter.ofPattern(
        "dd.MM.yyyy HH:mm",
        AttendanceRecord.TR_LOCALE
    )

    fun writeToFile(
        targetFile: File,
        summary: MonthlyReportSummary,
        zoneId: ZoneId = com.puantajtakip.app.time.TrustedGpsTimestamp.TURKEY_ZONE_ID
    ): File {
        targetFile.parentFile?.mkdirs()
        val document = PdfDocument()

        try {
            val rows = summary.records
            val firstPageCapacity = 22
            val subsequentPageCapacity = 30

            val chunks = if (rows.isEmpty()) {
                listOf(emptyList())
            } else {
                buildList {
                    add(rows.take(firstPageCapacity))
                    var index = firstPageCapacity
                    while (index < rows.size) {
                        add(rows.subList(index, minOf(index + subsequentPageCapacity, rows.size)))
                        index += subsequentPageCapacity
                    }
                }
            }

            val totalPages = chunks.size
            val generatedAt = LocalDateTime.now(zoneId).format(GENERATED_AT_FORMATTER)

            chunks.forEachIndexed { pageIndex, pageRows ->
                val pageNumber = pageIndex + 1
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                var cursorY = drawHeader(canvas, summary, pageNumber == 1, generatedAt)

                if (pageNumber == 1) {
                    cursorY = drawSummaryCards(canvas, summary, cursorY + 14f)
                    cursorY += 18f
                } else {
                    cursorY += 12f
                }

                drawTable(canvas, pageRows, cursorY, zoneId, isEmptyReport = rows.isEmpty())
                drawFooter(canvas, pageNumber, totalPages, generatedAt)

                document.finishPage(page)
            }

            FileOutputStream(targetFile).use { out ->
                document.writeTo(out)
            }
        } finally {
            document.close()
        }

        return targetFile
    }

    private fun drawHeader(
        canvas: Canvas,
        summary: MonthlyReportSummary,
        isFirstPage: Boolean,
        generatedAt: String
    ): Float {
        val headerHeight = if (isFirstPage) 82f else 54f
        val bgPaint = Paint().apply {
            color = Color.parseColor("#0F3D8A")
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), headerHeight, bgPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (isFirstPage) 18f else 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DBEAFE")
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        canvas.drawText("AYLIK PUANTAJ RAPORU", MARGIN_X, if (isFirstPage) 34f else 28f, titlePaint)
        val employeePart = summary.employeeName.takeIf { it.isNotBlank() }?.let { "  •  $it" } ?: ""
        canvas.drawText(
            "${summary.monthTitleTr}$employeePart",
            MARGIN_X,
            if (isFirstPage) 56f else 44f,
            subtitlePaint
        )

        if (isFirstPage) {
            val rightPaint = Paint(subtitlePaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText("Oluşturulma: $generatedAt", PAGE_WIDTH - MARGIN_X, 56f, rightPaint)
        }

        return headerHeight
    }

    private fun drawSummaryCards(
        canvas: Canvas,
        summary: MonthlyReportSummary,
        topY: Float
    ): Float {
        val cardGap = 10f
        val cardWidth = (CONTENT_WIDTH - cardGap * 3) / 4f
        val cardHeight = 56f

        val cards = listOf(
            "Çalışılan Gün" to "${summary.distinctWorkDays} gün",
            "Toplam Süre" to AttendanceRecord.formatDuration(summary.totalMinutes),
            "Günlük Ort." to AttendanceRecord.formatDuration(summary.averageMinutesPerDay),
            "Kayıt Sayısı" to "${summary.completedRecords}/${summary.records.size}"
        )

        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 9.5f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 13.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        cards.forEachIndexed { idx, (label, value) ->
            val left = MARGIN_X + idx * (cardWidth + cardGap)
            val rect = RectF(left, topY, left + cardWidth, topY + cardHeight)
            canvas.drawRoundRect(rect, 6f, 6f, cardBgPaint)
            canvas.drawRoundRect(rect, 6f, 6f, borderPaint)
            canvas.drawText(label, left + 10f, topY + 20f, labelPaint)
            canvas.drawText(value, left + 10f, topY + 42f, valuePaint)
        }

        return topY + cardHeight
    }

    private fun drawTable(
        canvas: Canvas,
        rows: List<AttendanceRecord>,
        startY: Float,
        zoneId: ZoneId,
        isEmptyReport: Boolean
    ) {
        val colWidths = floatArrayOf(68f, 70f, 48f, 48f, 64f, 82f, CONTENT_WIDTH - 380f)
        val headers = listOf("Tarih", "Gün", "Giriş", "Çıkış", "Süre", "Doğrulama", "Detay / Not")

        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.FILL
        }
        val zebraPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val cellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9f
        }

        val headerHeight = 24f
        canvas.drawRect(MARGIN_X, startY, MARGIN_X + CONTENT_WIDTH, startY + headerHeight, headerBgPaint)

        var x = MARGIN_X
        headers.forEachIndexed { idx, header ->
            canvas.drawText(header, x + 5f, startY + 15.5f, headerTextPaint)
            x += colWidths[idx]
        }
        canvas.drawLine(MARGIN_X, startY + headerHeight, MARGIN_X + CONTENT_WIDTH, startY + headerHeight, linePaint)

        var y = startY + headerHeight

        if (isEmptyReport) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 11f
            }
            canvas.drawText("Bu ay için puantaj kaydı bulunmamaktadır.", MARGIN_X + 8f, y + 26f, emptyPaint)
            return
        }

        val rowHeight = 22f
        rows.forEachIndexed { index, record ->
            if (index % 2 == 1) {
                canvas.drawRect(MARGIN_X, y, MARGIN_X + CONTENT_WIDTH, y + rowHeight, zebraPaint)
            }

            val durText = record.durationMinutes?.let { AttendanceRecord.formatDuration(it) } ?: "Açık"
            val detailAndNote = listOfNotNull(
                record.recordTypeLabelTr,
                record.timeSource,
                record.note.takeIf { it.isNotBlank() }?.let { "Not: $it" }
            ).joinToString(" • ")

            val cells = listOf(
                record.formattedDateTr(),
                record.dayOfWeekTr(),
                record.formattedCheckInTime(zoneId),
                record.formattedCheckOutTime(zoneId),
                durText,
                record.checkInMethod,
                detailAndNote
            )

            var colX = MARGIN_X
            cells.forEachIndexed { colIdx, text ->
                val clipped = truncateText(text, cellTextPaint, colWidths[colIdx] - 8f)
                canvas.drawText(clipped, colX + 5f, y + 14.5f, cellTextPaint)
                colX += colWidths[colIdx]
            }

            y += rowHeight
            canvas.drawLine(MARGIN_X, y, MARGIN_X + CONTENT_WIDTH, y, linePaint)
        }
    }

    private fun drawFooter(
        canvas: Canvas,
        pageNumber: Int,
        totalPages: Int,
        generatedAt: String
    ) {
        val footerY = PAGE_HEIGHT - 24f
        val linePaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 0.8f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8.5f
        }
        val rightPaint = Paint(textPaint).apply { textAlign = Paint.Align.RIGHT }

        canvas.drawLine(MARGIN_X, footerY - 12f, MARGIN_X + CONTENT_WIDTH, footerY - 12f, linePaint)
        canvas.drawText("Puantaj Takip • $generatedAt", MARGIN_X, footerY, textPaint)
        canvas.drawText("Sayfa $pageNumber / $totalPages", PAGE_WIDTH - MARGIN_X, footerY, rightPaint)
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return if (end <= 0) ellipsis else text.substring(0, end) + ellipsis
    }
}
