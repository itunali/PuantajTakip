package com.puantajtakip.app.widget

import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.time.TrustedGpsTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class WidgetUiStateMapperTest {

    @Test
    fun whenNoActiveShift_showsMorningCheckInToggle() {
        val state = WidgetUiStateMapper.map(
            activeShift = null,
            workplaceLabel = "Merkez Ofis"
        )
        assertEquals(WidgetVisualMode.CHECK_IN, state.mode)
        assertEquals("Merkez Ofis", state.titleText)
        assertEquals("Sabah Giriş Yap", state.buttonText)
        assertEquals("Mesai Yok", state.badgeText)
    }

    @Test
    fun whenActiveShiftExists_showsEveningCheckOutToggleWithTime() {
        val checkInMillis = LocalDateTime.of(2026, 12, 27, 8, 52)
            .atZone(TrustedGpsTimestamp.TURKEY_ZONE_ID)
            .toInstant()
            .toEpochMilli()

        val activeShift = AttendanceRecord(
            id = 1L,
            dateIso = "2026-12-27",
            checkInEpochMillis = checkInMillis,
            checkInMethod = "GPS"
        )

        val state = WidgetUiStateMapper.map(
            activeShift = activeShift,
            workplaceLabel = ""
        )
        assertEquals(WidgetVisualMode.CHECK_OUT, state.mode)
        assertEquals("Puantaj Takip", state.titleText)
        assertEquals("Akşam Çıkış Yap", state.buttonText)
        assertTrue(state.badgeText.contains("08:52"))
        assertTrue(state.statusText.contains("08:52"))
    }

    @Test
    fun whenBusy_showsVerifyingStateAndRespectsOverrideStatus() {
        val state = WidgetUiStateMapper.map(
            activeShift = null,
            workplaceLabel = "Şube 2",
            isBusy = true,
            statusOverride = "GPS okunuyor..."
        )
        assertEquals(WidgetVisualMode.BUSY, state.mode)
        assertEquals("Doğrulanıyor...", state.buttonText)
        assertEquals("GPS okunuyor...", state.statusText)
    }
}
