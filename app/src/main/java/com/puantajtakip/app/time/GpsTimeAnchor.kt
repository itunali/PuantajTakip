package com.puantajtakip.app.time

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * Monotonic GPS time anchor.
 * Ties a real GPS satellite UTC timestamp to Android's tamper-proof monotonic
 * [elapsedRealtimeMillis] and [bootCount], so changing the phone's system date/time
 * cannot manipulate calculated attendance timestamps.
 */
data class GpsTimeAnchor(
    val gpsUtcEpochMillis: Long,
    val anchorElapsedRealtimeMillis: Long,
    val bootCount: Int
) {
    /**
     * Computes current trusted UTC epoch millis if still within the same boot cycle
     * and elapsedRealtime has not gone backwards.
     */
    fun computeCurrentUtcMillis(
        currentElapsedRealtimeMillis: Long,
        currentBootCount: Int,
        maxAnchorAgeMillis: Long = MAX_ANCHOR_AGE_MILLIS
    ): Long? {
        if (bootCount != currentBootCount) return null
        val elapsedDelta = currentElapsedRealtimeMillis - anchorElapsedRealtimeMillis
        if (elapsedDelta < 0L || elapsedDelta > maxAnchorAgeMillis) return null
        val computed = gpsUtcEpochMillis + elapsedDelta
        return computed.takeIf { NmeaTimeParser.isPlausibleGpsEpoch(it) }
    }

    companion object {
        /**
         * Anchor remains valid up to 7 days within the same device boot cycle
         * (refreshed automatically on every new GPS satellite fix, invalidated on reboot).
         */
        const val MAX_ANCHOR_AGE_MILLIS = 7L * 24L * 60L * 60L * 1_000L
    }
}

enum class GpsTimeSource(val labelTr: String) {
    LIVE_NMEA_SATELLITE("GPS Uydu Saati (NMEA)"),
    LIVE_GPS_PROVIDER("GPS Uydu Saati"),
    MONOTONIC_GPS_ANCHOR("GPS Senkron Saati")
}

data class TrustedGpsTimestamp(
    val utcEpochMillis: Long,
    val source: GpsTimeSource,
    val clockDriftMillis: Long // gpsUtc - phoneSystemUtc
) {
    val isPhoneClockTampered: Boolean
        get() = abs(clockDriftMillis) > CLOCK_DRIFT_THRESHOLD_MILLIS

    fun zonedInTurkey(): ZonedDateTime =
        Instant.ofEpochMilli(utcEpochMillis).atZone(TURKEY_ZONE_ID)

    companion object {
        /** Fixed Türkiye timezone (UTC+3) so phone timezone tampering cannot shift dates/hours */
        val TURKEY_ZONE_ID: ZoneId = ZoneId.of("Europe/Istanbul")

        /** Flag if phone clock differs from GPS satellite clock by more than 60 seconds */
        const val CLOCK_DRIFT_THRESHOLD_MILLIS = 60_000L
    }
}
