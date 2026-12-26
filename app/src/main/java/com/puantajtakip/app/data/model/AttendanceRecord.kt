package com.puantajtakip.app.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.puantajtakip.app.time.TrustedGpsTimestamp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Entity(
    tableName = "attendance_records",
    indices = [Index(value = ["dateIso"])]
)
data class AttendanceRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    /** ISO-8601 date string computed from GPS UTC time in Europe/Istanbul: yyyy-MM-dd */
    val dateIso: String,
    /** Authoritative GPS UTC epoch millis when check-in occurred */
    val checkInEpochMillis: Long,
    /** Authoritative GPS UTC epoch millis when check-out occurred, null while shift is active */
    val checkOutEpochMillis: Long? = null,
    /** Verification method label at check-in, e.g. "GPS", "Wi-Fi", "GPS + Wi-Fi" */
    val checkInMethod: String,
    /** Verification method label at check-out */
    val checkOutMethod: String? = null,
    /** Extra context for check-in (e.g. distance or Wi-Fi SSID) */
    val checkInDetail: String = "",
    /** Extra context for check-out (e.g. distance or Wi-Fi SSID) */
    val checkOutDetail: String = "",
    /** Optional user note */
    val note: String = "",
    /** True when triggered automatically by Geofence entry/exit */
    val isAutomatic: Boolean = false,
    /** Provenance of timestamp (e.g. "GPS Uydu Saati (NMEA)", "GPS Uydu Saati", "GPS Senkron Saati") */
    val timeSource: String = "GPS Uydu Saati"
) {
    val isCompleted: Boolean
        get() = checkOutEpochMillis != null

    val recordTypeLabelTr: String
        get() = if (isAutomatic) "Otomatik" else "Manuel"

    val durationMinutes: Long?
        get() = checkOutEpochMillis?.let { outMillis ->
            ((outMillis - checkInEpochMillis).coerceAtLeast(0L)) / 60_000L
        }

    fun formattedCheckInTime(zoneId: ZoneId = TrustedGpsTimestamp.TURKEY_ZONE_ID): String =
        formatTime(checkInEpochMillis, zoneId)

    fun formattedCheckOutTime(zoneId: ZoneId = TrustedGpsTimestamp.TURKEY_ZONE_ID): String =
        checkOutEpochMillis?.let { formatTime(it, zoneId) } ?: "--:--"

    fun formattedDateTr(): String {
        val date = LocalDate.parse(dateIso)
        return date.format(DATE_TR_FORMATTER)
    }

    fun dayOfWeekTr(): String {
        val date = LocalDate.parse(dateIso)
        return date.format(DAY_TR_FORMATTER)
            .replaceFirstChar { it.titlecase(TR_LOCALE) }
    }

    companion object {
        val TR_LOCALE: Locale = Locale("tr", "TR")
        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", TR_LOCALE)
        private val DATE_TR_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy", TR_LOCALE)
        private val DAY_TR_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", TR_LOCALE)

        fun formatTime(
            epochMillis: Long,
            zoneId: ZoneId = TrustedGpsTimestamp.TURKEY_ZONE_ID
        ): String =
            Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(TIME_FORMATTER)

        fun formatDuration(totalMinutes: Long): String {
            val safe = totalMinutes.coerceAtLeast(0L)
            val hours = safe / 60
            val minutes = safe % 60
            return String.format(TR_LOCALE, "%ds %02ddk", hours, minutes)
        }

        fun formatDurationDecimalHours(totalMinutes: Long): String {
            val hours = totalMinutes.coerceAtLeast(0L) / 60.0
            return String.format(TR_LOCALE, "%.2f", hours)
        }
    }
}
