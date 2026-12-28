package com.puantajtakip.app.widget

import com.puantajtakip.app.data.model.AttendanceRecord

enum class WidgetVisualMode {
    CHECK_IN,
    CHECK_OUT,
    BUSY
}

data class WidgetUiState(
    val mode: WidgetVisualMode,
    val titleText: String,
    val badgeText: String,
    val buttonText: String,
    val statusText: String
)

/**
 * Pure-Kotlin state mapper for the toggling Morning Check-In / Evening Check-Out widget.
 */
object WidgetUiStateMapper {

    fun map(
        activeShift: AttendanceRecord?,
        workplaceLabel: String,
        isBusy: Boolean = false,
        statusOverride: String? = null
    ): WidgetUiState {
        val cleanTitle = workplaceLabel.trim().ifBlank { "Puantaj Takip" }

        if (isBusy) {
            return WidgetUiState(
                mode = WidgetVisualMode.BUSY,
                titleText = cleanTitle,
                badgeText = "GPS",
                buttonText = "Doğrulanıyor...",
                statusText = statusOverride ?: "Konum ve uydu saati okunuyor"
            )
        }

        return if (activeShift == null) {
            WidgetUiState(
                mode = WidgetVisualMode.CHECK_IN,
                titleText = cleanTitle,
                badgeText = "Mesai Yok",
                buttonText = "Sabah Giriş Yap",
                statusText = statusOverride ?: "Giriş için dokunun (GPS / Wi-Fi)"
            )
        } else {
            val checkInTime = activeShift.formattedCheckInTime()
            WidgetUiState(
                mode = WidgetVisualMode.CHECK_OUT,
                titleText = cleanTitle,
                badgeText = "Giriş $checkInTime",
                buttonText = "Akşam Çıkış Yap",
                statusText = statusOverride ?: "Çıkış için dokunun • $checkInTime"
            )
        }
    }
}
