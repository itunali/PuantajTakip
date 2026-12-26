package com.puantajtakip.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "workplace_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val EMPLOYEE_NAME = stringPreferencesKey("employee_name")
        val WORKPLACE_ADDRESS = stringPreferencesKey("workplace_address")
        val RECIPIENT_EMAIL = stringPreferencesKey("recipient_email")
        val VERIFICATION_MODE = stringPreferencesKey("verification_mode")
        val OFFICE_LATITUDE = doublePreferencesKey("office_latitude")
        val OFFICE_LONGITUDE = doublePreferencesKey("office_longitude")
        val ALLOWED_RADIUS_METERS = floatPreferencesKey("allowed_radius_meters")
        val ALLOWED_WIFI_SSIDS = stringPreferencesKey("allowed_wifi_ssids")
        val MONTH_END_REMINDER_ENABLED = booleanPreferencesKey("month_end_reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val AUTO_TRACKING_ENABLED = booleanPreferencesKey("auto_tracking_enabled")
        val MORNING_AUTO_START_HOUR = intPreferencesKey("morning_auto_start_hour")
        val MORNING_AUTO_END_HOUR = intPreferencesKey("morning_auto_end_hour")
        val EVENING_AUTO_START_HOUR = intPreferencesKey("evening_auto_start_hour")
        val EVENING_AUTO_END_HOUR = intPreferencesKey("evening_auto_end_hour")
        val ADMIN_PIN_HASH = stringPreferencesKey("admin_pin_hash")
        val ADMIN_PIN_SALT = stringPreferencesKey("admin_pin_salt")
    }

    val settingsFlow: Flow<WorkplaceSettings> = context.settingsDataStore.data.map { prefs ->
        val rawRadius = prefs[Keys.ALLOWED_RADIUS_METERS] ?: WorkplaceSettings.MAX_ALLOWED_RADIUS_METERS
        WorkplaceSettings(
            employeeName = prefs[Keys.EMPLOYEE_NAME] ?: "",
            workplaceAddress = prefs[Keys.WORKPLACE_ADDRESS] ?: "",
            recipientEmail = prefs[Keys.RECIPIENT_EMAIL] ?: "",
            verificationMode = VerificationMode.fromNameOrDefault(prefs[Keys.VERIFICATION_MODE]),
            officeLatitude = prefs[Keys.OFFICE_LATITUDE],
            officeLongitude = prefs[Keys.OFFICE_LONGITUDE],
            allowedRadiusMeters = rawRadius.coerceIn(
                WorkplaceSettings.MIN_ALLOWED_RADIUS_METERS,
                WorkplaceSettings.MAX_ALLOWED_RADIUS_METERS
            ),
            allowedWifiSsids = prefs[Keys.ALLOWED_WIFI_SSIDS] ?: "",
            monthEndReminderEnabled = prefs[Keys.MONTH_END_REMINDER_ENABLED] ?: true,
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: 18,
            reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: 30,
            autoTrackingEnabled = prefs[Keys.AUTO_TRACKING_ENABLED] ?: true,
            morningAutoStartHour = prefs[Keys.MORNING_AUTO_START_HOUR] ?: 6,
            morningAutoEndHour = prefs[Keys.MORNING_AUTO_END_HOUR] ?: 13,
            eveningAutoStartHour = prefs[Keys.EVENING_AUTO_START_HOUR] ?: 15,
            eveningAutoEndHour = prefs[Keys.EVENING_AUTO_END_HOUR] ?: 23,
            adminPinHash = prefs[Keys.ADMIN_PIN_HASH] ?: "",
            adminPinSalt = prefs[Keys.ADMIN_PIN_SALT] ?: ""
        )
    }

    suspend fun getSettings(): WorkplaceSettings = settingsFlow.first()

    /**
     * Saves employee-editable preferences ONLY (employee name & month-end reminder time).
     * Never modifies admin-protected workplace address, GPS, Wi-Fi, email, or verification rules.
     */
    suspend fun saveEmployeeSettings(
        employeeName: String,
        monthEndReminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EMPLOYEE_NAME] = employeeName.trim()
            prefs[Keys.MONTH_END_REMINDER_ENABLED] = monthEndReminderEnabled
            prefs[Keys.REMINDER_HOUR] = reminderHour.coerceIn(0, 23)
            prefs[Keys.REMINDER_MINUTE] = reminderMinute.coerceIn(0, 59)
        }
    }

    /**
     * Saves all settings including admin-protected workplace address, GPS coordinates,
     * 50m-capped radius, Wi-Fi SSIDs, recipient email, and auto-tracking windows.
     */
    suspend fun saveAdminSettings(settings: WorkplaceSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.EMPLOYEE_NAME] = settings.employeeName.trim()
            prefs[Keys.WORKPLACE_ADDRESS] = settings.workplaceAddress.trim()
            prefs[Keys.RECIPIENT_EMAIL] = settings.recipientEmail.trim()
            prefs[Keys.VERIFICATION_MODE] = settings.verificationMode.name
            if (settings.officeLatitude != null && settings.officeLongitude != null) {
                prefs[Keys.OFFICE_LATITUDE] = settings.officeLatitude
                prefs[Keys.OFFICE_LONGITUDE] = settings.officeLongitude
            } else {
                prefs.remove(Keys.OFFICE_LATITUDE)
                prefs.remove(Keys.OFFICE_LONGITUDE)
            }
            prefs[Keys.ALLOWED_RADIUS_METERS] = settings.effectiveRadiusMeters
            prefs[Keys.ALLOWED_WIFI_SSIDS] = settings.allowedWifiSsids.trim()
            prefs[Keys.MONTH_END_REMINDER_ENABLED] = settings.monthEndReminderEnabled
            prefs[Keys.REMINDER_HOUR] = settings.reminderHour.coerceIn(0, 23)
            prefs[Keys.REMINDER_MINUTE] = settings.reminderMinute.coerceIn(0, 59)
            prefs[Keys.AUTO_TRACKING_ENABLED] = settings.autoTrackingEnabled
            prefs[Keys.MORNING_AUTO_START_HOUR] = settings.morningAutoStartHour.coerceIn(0, 23)
            prefs[Keys.MORNING_AUTO_END_HOUR] = settings.morningAutoEndHour.coerceIn(0, 23)
            prefs[Keys.EVENING_AUTO_START_HOUR] = settings.eveningAutoStartHour.coerceIn(0, 23)
            prefs[Keys.EVENING_AUTO_END_HOUR] = settings.eveningAutoEndHour.coerceIn(0, 23)
        }
    }

    suspend fun setAdminPin(newPin: String) {
        require(AdminPinHasher.isValidPinFormat(newPin)) {
            "Yönetici PIN kodu ${AdminPinHasher.MIN_PIN_LENGTH}-${AdminPinHasher.MAX_PIN_LENGTH} haneli rakamlardan oluşmalıdır."
        }
        val salt = AdminPinHasher.generateSaltBase64()
        val hash = AdminPinHasher.hashPin(newPin, salt)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ADMIN_PIN_HASH] = hash
            prefs[Keys.ADMIN_PIN_SALT] = salt
        }
    }
}
