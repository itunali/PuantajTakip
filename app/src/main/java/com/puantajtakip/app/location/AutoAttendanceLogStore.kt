package com.puantajtakip.app.location

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.time.TrustedGpsTimestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.format.DateTimeFormatter

private val Context.autoLogDataStore: DataStore<Preferences> by preferencesDataStore(name = "auto_attendance_logs")

/**
 * Persists the last 10 automatic GPS/Geofence check results so the user can
 * see exact diagnostic feedback on the Home screen.
 */
class AutoAttendanceLogStore(private val context: Context) {

    private object Keys {
        val LOG_LINES = stringPreferencesKey("log_lines")
    }

    val logsFlow: Flow<List<String>> = context.autoLogDataStore.data.map { prefs ->
        val raw = prefs[Keys.LOG_LINES].orEmpty()
        if (raw.isBlank()) emptyList() else raw.split(SEPARATOR).filter { it.isNotBlank() }
    }

    suspend fun append(source: String, message: String, gpsEpochMillis: Long? = null) {
        val timeLabel = if (gpsEpochMillis != null) {
            Instant.ofEpochMilli(gpsEpochMillis)
                .atZone(TrustedGpsTimestamp.TURKEY_ZONE_ID)
                .format(LOG_TIME_FMT)
        } else {
            Instant.now()
                .atZone(TrustedGpsTimestamp.TURKEY_ZONE_ID)
                .format(LOG_TIME_FMT)
        }
        val entry = "[$timeLabel] $source: $message"

        context.autoLogDataStore.edit { prefs ->
            val current = prefs[Keys.LOG_LINES]
                .orEmpty()
                .split(SEPARATOR)
                .filter { it.isNotBlank() }
            val updated = (listOf(entry) + current).take(MAX_LOGS)
            prefs[Keys.LOG_LINES] = updated.joinToString(SEPARATOR)
        }
    }

    companion object {
        private const val SEPARATOR = "\n|||\n"
        private const val MAX_LOGS = 10
        private val LOG_TIME_FMT = DateTimeFormatter.ofPattern("dd.MM HH:mm", AttendanceRecord.TR_LOCALE)
    }
}
