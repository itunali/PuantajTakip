package com.puantajtakip.app.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * Pure-Kotlin parser for standard GNSS NMEA-0183 sentences ($GPRMC, $GNRMC, $GPZDA, $GNZDA)
 * to extract satellite UTC timestamps completely independent of Android's system clock.
 */
object NmeaTimeParser {

    /**
     * Parses UTC epoch milliseconds from a valid NMEA sentence, or returns null if invalid/unfixed.
     * Supports:
     * - $GPRMC / $GNRMC (Recommended Minimum Specific GNSS Data):
     *   $GNRMC,hhmmss.sss,A,lat,N,lon,E,spd,cog,ddmmyy,...*cs
     * - $GPZDA / $GNZDA (Time & Date):
     *   $GNZDA,hhmmss.ss,dd,mm,yyyy,xx,yy*cs
     */
    fun parseUtcEpochMillis(sentence: String?): Long? {
        if (sentence.isNullOrBlank()) return null
        val trimmed = sentence.trim()
        if (!trimmed.startsWith("$")) return null

        val withoutChecksum = trimmed.substringBefore("*")
        val fields = withoutChecksum.split(",")
        if (fields.isEmpty()) return null

        val type = fields[0].uppercase()
        return when {
            type.endsWith("RMC") -> parseRmc(fields)
            type.endsWith("ZDA") -> parseZda(fields)
            else -> null
        }
    }

    private fun parseRmc(fields: List<String>): Long? {
        // $GNRMC,085412.000,A,...,261226,...
        if (fields.size < 10) return null
        val timeField = fields[1].trim()
        val status = fields[2].trim().uppercase()
        val dateField = fields[9].trim()

        // 'A' = Active/Valid fix; 'V' = Void/Invalid
        if (status != "A") return null
        if (timeField.length < 6 || dateField.length != 6) return null

        val time = parseNmeaTime(timeField) ?: return null
        val day = dateField.substring(0, 2).toIntOrNull() ?: return null
        val month = dateField.substring(2, 4).toIntOrNull() ?: return null
        val twoDigitYear = dateField.substring(4, 6).toIntOrNull() ?: return null
        val year = 2000 + twoDigitYear

        return toEpochMillis(year, month, day, time)
    }

    private fun parseZda(fields: List<String>): Long? {
        // $GNZDA,085412.00,26,12,2026,00,00
        if (fields.size < 5) return null
        val timeField = fields[1].trim()
        val day = fields[2].trim().toIntOrNull() ?: return null
        val month = fields[3].trim().toIntOrNull() ?: return null
        val year = fields[4].trim().toIntOrNull() ?: return null

        if (year !in 2020..2100) return null
        val time = parseNmeaTime(timeField) ?: return null

        return toEpochMillis(year, month, day, time)
    }

    private fun parseNmeaTime(field: String): LocalTime? {
        if (field.length < 6) return null
        val hour = field.substring(0, 2).toIntOrNull() ?: return null
        val minute = field.substring(2, 4).toIntOrNull() ?: return null
        val second = field.substring(4, 6).toIntOrNull() ?: return null
        val nanos = if (field.length > 7 && field[6] == '.') {
            val frac = field.substring(7).filter { it.isDigit() }.take(3).padEnd(3, '0')
            (frac.toIntOrNull() ?: 0) * 1_000_000
        } else {
            0
        }
        return runCatching { LocalTime.of(hour, minute, second, nanos) }.getOrNull()
    }

    private fun toEpochMillis(year: Int, month: Int, day: Int, time: LocalTime): Long? {
        return runCatching {
            val date = LocalDate.of(year, month, day)
            ZonedDateTime.of(date, time, ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
    }

    /**
     * Sanity range check to reject uninitialized epoch 0 or corrupted GNSS packets.
     * Accepts timestamps from 2024-01-01 to 2100-01-01 UTC.
     */
    fun isPlausibleGpsEpoch(epochMillis: Long): Boolean {
        val minEpoch = Instant.parse("2024-01-01T00:00:00Z").toEpochMilli()
        val maxEpoch = Instant.parse("2100-01-01T00:00:00Z").toEpochMilli()
        return epochMillis in minEpoch..maxEpoch
    }
}
