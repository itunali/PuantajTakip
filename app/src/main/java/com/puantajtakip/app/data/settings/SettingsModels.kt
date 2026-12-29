package com.puantajtakip.app.data.settings

enum class VerificationMode(val labelTr: String, val descriptionTr: String) {
    GPS_OR_WIFI(
        labelTr = "GPS veya Wi-Fi",
        descriptionTr = "GPS alanı içinde VEYA işyeri Wi-Fi ağına bağlı olmak yeterlidir"
    ),
    GPS_ONLY(
        labelTr = "Sadece GPS",
        descriptionTr = "Sadece belirlenen GPS koordinat ve yarıçapı kontrol edilir"
    ),
    WIFI_ONLY(
        labelTr = "Sadece Wi-Fi",
        descriptionTr = "Sadece belirlenen işyeri Wi-Fi ağı (SSID) kontrol edilir"
    ),
    GPS_AND_WIFI(
        labelTr = "GPS ve Wi-Fi (İkisi Birden)",
        descriptionTr = "Hem GPS alanı içinde hem işyeri Wi-Fi ağına bağlı olunmalıdır"
    );

    companion object {
        fun fromNameOrDefault(name: String?): VerificationMode =
            entries.firstOrNull { it.name == name } ?: GPS_OR_WIFI
    }
}

data class WorkplaceSettings(
    val employeeName: String = "",
    val workplaceAddress: String = "",
    val recipientEmail: String = "",
    val verificationMode: VerificationMode = VerificationMode.GPS_OR_WIFI,
    val officeLatitude: Double? = null,
    val officeLongitude: Double? = null,
    /** Allowed GPS radius in meters — strictly capped at 100m maximum */
    val allowedRadiusMeters: Float = DEFAULT_ALLOWED_RADIUS_METERS,
    val allowedWifiSsids: String = "",
    val monthEndReminderEnabled: Boolean = true,
    val reminderHour: Int = 18,
    val reminderMinute: Int = 30,
    /** Automatic geofence check-in on morning arrival & check-out on evening departure */
    val autoTrackingEnabled: Boolean = true,
    val morningAutoStartHour: Int = 6,
    val morningAutoEndHour: Int = 13,
    val eveningAutoStartHour: Int = 15,
    val eveningAutoEndHour: Int = 23,
    /** Salted SHA-256 admin PIN metadata (when non-blank, workplace settings are locked against employee edits) */
    val adminPinHash: String = "",
    val adminPinSalt: String = "",
    /** AndroidKeyStore AES-256-GCM sealed Admin PIN used strictly in RAM to encrypt outgoing reports */
    val adminPinCiphertext: String = "",
    val adminPinIv: String = ""
) {
    /** Effective GPS radius clamped strictly between MIN_ALLOWED_RADIUS_METERS and MAX_ALLOWED_RADIUS_METERS */
    val effectiveRadiusMeters: Float
        get() = allowedRadiusMeters.coerceIn(MIN_ALLOWED_RADIUS_METERS, MAX_ALLOWED_RADIUS_METERS)

    val isAdminLockConfigured: Boolean
        get() = adminPinHash.isNotBlank() && adminPinSalt.isNotBlank()

    val isReportEncryptionReady: Boolean
        get() = isAdminLockConfigured && adminPinCiphertext.isNotBlank() && adminPinIv.isNotBlank()

    val hasGpsConfigured: Boolean
        get() = officeLatitude != null && officeLongitude != null

    val parsedWifiSsids: List<String>
        get() = allowedWifiSsids
            .split(",", ";", "\n")
            .map { it.trim().trim('"') }
            .filter { it.isNotEmpty() }

    val hasWifiConfigured: Boolean
        get() = parsedWifiSsids.isNotEmpty()

    val isWorkplaceConfiguredForMode: Boolean
        get() = when (verificationMode) {
            VerificationMode.GPS_OR_WIFI -> hasGpsConfigured || hasWifiConfigured
            VerificationMode.GPS_ONLY -> hasGpsConfigured
            VerificationMode.WIFI_ONLY -> hasWifiConfigured
            VerificationMode.GPS_AND_WIFI -> hasGpsConfigured && hasWifiConfigured
        }

    val canActivateGeofence: Boolean
        get() = autoTrackingEnabled && hasGpsConfigured

    companion object {
        const val MIN_ALLOWED_RADIUS_METERS = 15f
        const val DEFAULT_ALLOWED_RADIUS_METERS = 50f
        const val MAX_ALLOWED_RADIUS_METERS = 100f
    }
}
