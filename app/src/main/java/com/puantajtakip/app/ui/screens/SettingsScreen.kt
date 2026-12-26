package com.puantajtakip.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.AdminPinHasher
import com.puantajtakip.app.data.settings.VerificationMode
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.location.GeofenceSyncResult
import com.puantajtakip.app.time.TrustedGpsTimestamp
import com.puantajtakip.app.ui.theme.CheckInGreen
import com.puantajtakip.app.ui.theme.CheckInGreenContainer
import com.puantajtakip.app.ui.theme.WarningAmber
import com.puantajtakip.app.ui.theme.WarningAmberContainer
import com.puantajtakip.app.worker.MonthEndScheduleCalculator
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: WorkplaceSettings,
    isAdminUnlocked: Boolean,
    adminLockoutSeconds: Int,
    geofenceStatus: GeofenceSyncResult,
    hasBackgroundLocationPermission: Boolean,
    isCheckingSensors: Boolean,
    onSaveSettings: (WorkplaceSettings) -> Unit,
    onUnlockAdmin: (pin: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onLockAdmin: () -> Unit,
    onSetupAdminPinAndLock: (pin: String, pendingSettings: WorkplaceSettings) -> Unit,
    onChangeAdminPin: (currentPin: String, newPin: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onCaptureCurrentGps: (onCaptured: (Double, Double) -> Unit) -> Unit,
    onCaptureCurrentWifi: (onCaptured: (String) -> Unit) -> Unit,
    onRequestBackgroundLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSendTestNotification: () -> Unit
) {
    val isLockedForEmployee = settings.isAdminLockConfigured && !isAdminUnlocked

    var employeeName by remember { mutableStateOf(settings.employeeName) }
    var workplaceAddress by remember { mutableStateOf(settings.workplaceAddress) }
    var recipientEmail by remember { mutableStateOf(settings.recipientEmail) }
    var verificationMode by remember { mutableStateOf(settings.verificationMode) }
    var latText by remember { mutableStateOf(settings.officeLatitude?.let { formatCoord(it) } ?: "") }
    var lonText by remember { mutableStateOf(settings.officeLongitude?.let { formatCoord(it) } ?: "") }
    var radiusMeters by remember { mutableFloatStateOf(settings.effectiveRadiusMeters) }
    var wifiSsids by remember { mutableStateOf(settings.allowedWifiSsids) }
    var reminderEnabled by remember { mutableStateOf(settings.monthEndReminderEnabled) }
    var reminderHour by remember { mutableIntStateOf(settings.reminderHour) }
    var reminderMinute by remember { mutableIntStateOf(settings.reminderMinute) }
    var autoTrackingEnabled by remember { mutableStateOf(settings.autoTrackingEnabled) }
    var morningStartHour by remember { mutableIntStateOf(settings.morningAutoStartHour) }
    var morningEndHour by remember { mutableIntStateOf(settings.morningAutoEndHour) }
    var eveningStartHour by remember { mutableIntStateOf(settings.eveningAutoStartHour) }
    var eveningEndHour by remember { mutableIntStateOf(settings.eveningAutoEndHour) }

    var showUnlockDialog by remember { mutableStateOf(false) }
    var showSetupPinDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showReminderTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(settings) {
        employeeName = settings.employeeName
        workplaceAddress = settings.workplaceAddress
        recipientEmail = settings.recipientEmail
        verificationMode = settings.verificationMode
        latText = settings.officeLatitude?.let { formatCoord(it) } ?: ""
        lonText = settings.officeLongitude?.let { formatCoord(it) } ?: ""
        radiusMeters = settings.effectiveRadiusMeters
        wifiSsids = settings.allowedWifiSsids
        reminderEnabled = settings.monthEndReminderEnabled
        reminderHour = settings.reminderHour
        reminderMinute = settings.reminderMinute
        autoTrackingEnabled = settings.autoTrackingEnabled
        morningStartHour = settings.morningAutoStartHour.coerceIn(4, 13)
        morningEndHour = settings.morningAutoEndHour.coerceIn(morningStartHour + 1, 14)
        eveningStartHour = settings.eveningAutoStartHour.coerceIn(13, 22)
        eveningEndHour = settings.eveningAutoEndHour.coerceIn(eveningStartHour + 1, 23)
    }

    fun buildDraftSettings(): WorkplaceSettings {
        val parsedLat = latText.replace(',', '.').trim().toDoubleOrNull()
        val parsedLon = lonText.replace(',', '.').trim().toDoubleOrNull()
        return settings.copy(
            employeeName = employeeName,
            workplaceAddress = workplaceAddress,
            recipientEmail = recipientEmail,
            verificationMode = verificationMode,
            officeLatitude = parsedLat,
            officeLongitude = parsedLon,
            allowedRadiusMeters = radiusMeters.coerceIn(
                WorkplaceSettings.MIN_ALLOWED_RADIUS_METERS,
                WorkplaceSettings.MAX_ALLOWED_RADIUS_METERS
            ),
            allowedWifiSsids = wifiSsids,
            monthEndReminderEnabled = reminderEnabled,
            reminderHour = reminderHour,
            reminderMinute = reminderMinute,
            autoTrackingEnabled = autoTrackingEnabled,
            morningAutoStartHour = morningStartHour,
            morningAutoEndHour = morningEndHour,
            eveningAutoStartHour = eveningStartHour,
            eveningAutoEndHour = eveningEndHour
        )
    }

    val nextTriggerLabel = remember(reminderEnabled, reminderHour, reminderMinute) {
        if (!reminderEnabled) {
            "Kapalı"
        } else {
            val next = MonthEndScheduleCalculator.nextMonthEndTrigger(
                now = ZonedDateTime.now(TrustedGpsTimestamp.TURKEY_ZONE_ID),
                targetHour = reminderHour,
                targetMinute = reminderMinute
            )
            next.format(DateTimeFormatter.ofPattern("dd MMMM yyyy, HH:mm", AttendanceRecord.TR_LOCALE))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Admin Lock Control Banner
        item {
            AdminSecurityBanner(
                isPinConfigured = settings.isAdminLockConfigured,
                isAdminUnlocked = isAdminUnlocked,
                lockoutSeconds = adminLockoutSeconds,
                onOpenUnlock = { showUnlockDialog = true },
                onLockNow = onLockAdmin,
                onOpenSetupPin = { showSetupPinDialog = true },
                onOpenChangePin = { showChangePinDialog = true }
            )
        }

        // 1. Employee Info & Recipient Email
        item {
            SettingsSectionCard(
                title = "Çalışan ve Rapor Alıcısı",
                locked = false
            ) {
                OutlinedTextField(
                    value = employeeName,
                    onValueChange = { employeeName = it },
                    label = { Text("Çalışan Ad Soyad") },
                    placeholder = { Text("Örn. Ahmet Yılmaz") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                if (isLockedForEmployee) {
                    LockedInfoRow(
                        label = "Rapor Gönderilecek E-posta (Yönetici Kilitli)",
                        value = recipientEmail.ifBlank { "Yönetici tarafından tanımlanmadı" }
                    )
                } else {
                    OutlinedTextField(
                        value = recipientEmail,
                        onValueChange = { recipientEmail = it },
                        label = { Text("Rapor Gönderilecek E-posta (IK / Yönetici)") },
                        placeholder = { Text("ik@sirketiniz.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 2. Workplace Address & GPS Location (Admin Only, Max 50m)
        item {
            SettingsSectionCard(
                title = "İşyeri Adresi ve GPS Konumu",
                locked = isLockedForEmployee
            ) {
                if (isLockedForEmployee) {
                    LockedInfoRow(
                        label = "İşyeri Adresi",
                        value = workplaceAddress.ifBlank { "Tanımlanmadı" }
                    )
                    Spacer(Modifier.height(8.dp))
                    LockedInfoRow(
                        label = "Kayıtlı GPS Konumu",
                        value = if (latText.isNotBlank() && lonText.isNotBlank()) {
                            "$latText, $lonText"
                        } else {
                            "Tanımlanmadı"
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    LockedInfoRow(
                        label = "İzin Verilen GPS Yarıçapı",
                        value = "${radiusMeters.roundToInt()} metre (En fazla 50 m)"
                    )
                } else {
                    OutlinedTextField(
                        value = workplaceAddress,
                        onValueChange = { workplaceAddress = it },
                        label = { Text("İşyeri Adı / Açık Adresi") },
                        placeholder = { Text("Örn. Merkez Ofis - Maslak Mah. No:12") },
                        leadingIcon = { Icon(Icons.Rounded.Business, contentDescription = null) },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = latText,
                            onValueChange = { latText = it },
                            label = { Text("Enlem (Lat)") },
                            placeholder = { Text("41.008200") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lonText,
                            onValueChange = { lonText = it },
                            label = { Text("Boylam (Lon)") },
                            placeholder = { Text("28.978400") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            onCaptureCurrentGps { lat, lon ->
                                latText = formatCoord(lat)
                                lonText = formatCoord(lon)
                            }
                        },
                        enabled = !isCheckingSensors,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Mevcut Konumu İşyeri Olarak Al")
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "İzin Verilen GPS Yarıçapı",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${radiusMeters.roundToInt()} m / maks. 50 m",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Slider(
                        value = radiusMeters.coerceIn(15f, 50f),
                        onValueChange = { radiusMeters = (it / 5f).roundToInt() * 5f },
                        valueRange = WorkplaceSettings.MIN_ALLOWED_RADIUS_METERS..WorkplaceSettings.MAX_ALLOWED_RADIUS_METERS,
                        steps = 6 // 15, 20, 25, 30, 35, 40, 45, 50 m
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("15 m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("30 m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("50 m (Maks.)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // 3. UX-Friendly Automatic Geofence Time Ranges (RangeSliders + Presets, Zero Input Boxes!)
        item {
            SettingsSectionCard(
                title = "Otomatik Giriş / Çıkış Saatleri",
                locked = isLockedForEmployee
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Konuma göre otomatik kayıt",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Sabah konuma gelince giriş, akşam uzaklaşınca çıkış oluşturur ve sessiz bildirim gönderir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoTrackingEnabled,
                        enabled = !isLockedForEmployee,
                        onCheckedChange = { enabled ->
                            autoTrackingEnabled = enabled
                            if (enabled && !hasBackgroundLocationPermission) {
                                onRequestBackgroundLocationPermission()
                            }
                        }
                    )
                }

                if (autoTrackingEnabled) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Durum: ${geofenceStatus.statusLabelTr}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (!isLockedForEmployee) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Hızlı Vardiya Şablonları",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AssistChip(
                                onClick = {
                                    morningStartHour = 6; morningEndHour = 13
                                    eveningStartHour = 15; eveningEndHour = 23
                                },
                                label = { Text("Standart (06–13 / 15–23)") }
                            )
                            AssistChip(
                                onClick = {
                                    morningStartHour = 5; morningEndHour = 11
                                    eveningStartHour = 14; eveningEndHour = 21
                                },
                                label = { Text("Erken (05–11 / 14–21)") }
                            )
                            AssistChip(
                                onClick = {
                                    morningStartHour = 7; morningEndHour = 14
                                    eveningStartHour = 16; eveningEndHour = 23
                                },
                                label = { Text("Esnek (07–14 / 16–23)") }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Morning Check-in Range Card
                    TimeWindowRangeControl(
                        icon = Icons.Rounded.WbSunny,
                        iconTint = WarningAmber,
                        title = "Sabah Otomatik Giriş Aralığı",
                        startHour = morningStartHour,
                        endHour = morningEndHour,
                        valueRange = 4f..14f,
                        steps = 9,
                        enabled = !isLockedForEmployee,
                        onRangeChange = { s, e ->
                            morningStartHour = s
                            morningEndHour = e
                        }
                    )

                    Spacer(Modifier.height(10.dp))

                    // Evening Check-out Range Card
                    TimeWindowRangeControl(
                        icon = Icons.Rounded.NightsStay,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Akşam Otomatik Çıkış Aralığı",
                        startHour = eveningStartHour,
                        endHour = eveningEndHour,
                        valueRange = 13f..23f,
                        steps = 9,
                        enabled = !isLockedForEmployee,
                        onRangeChange = { s, e ->
                            eveningStartHour = s
                            eveningEndHour = e
                        }
                    )

                    if (!hasBackgroundLocationPermission) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRequestBackgroundLocationPermission,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.AutoMode, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Arka Plan Konum İzni Ver (Her Zaman)")
                        }
                    }
                }
            }
        }

        // 4. Workplace Wi-Fi Settings (Admin Only)
        item {
            SettingsSectionCard(
                title = "İşyeri Wi-Fi Ağı (SSID)",
                locked = isLockedForEmployee
            ) {
                if (isLockedForEmployee) {
                    LockedInfoRow(
                        label = "İzin Verilen Wi-Fi Ağları",
                        value = wifiSsids.ifBlank { "Tanımlanmadı" }
                    )
                } else {
                    OutlinedTextField(
                        value = wifiSsids,
                        onValueChange = { wifiSsids = it },
                        label = { Text("İzin Verilen Wi-Fi Adları") },
                        placeholder = { Text("Ofis_WiFi, Ofis_5G") },
                        supportingText = { Text("Birden fazla Wi-Fi ağını virgülle ayırarak yazabilirsiniz.") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            onCaptureCurrentWifi { ssid ->
                                val existing = wifiSsids
                                    .split(",", ";", "\n")
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                if (existing.none { it.equals(ssid, ignoreCase = true) }) {
                                    wifiSsids = (existing + ssid).joinToString(", ")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Şu An Bağlı Wi-Fi Ağını Ekle")
                    }
                }
            }
        }

        // 5. Verification Mode (Admin Only)
        item {
            SettingsSectionCard(
                title = "Manuel Giriş/Çıkış Doğrulama Yöntemi",
                locked = isLockedForEmployee
            ) {
                if (isLockedForEmployee) {
                    LockedInfoRow(
                        label = "Aktif Kural",
                        value = "${verificationMode.labelTr} — ${verificationMode.descriptionTr}"
                    )
                } else {
                    VerificationMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { verificationMode = mode }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = verificationMode == mode,
                                onClick = { verificationMode = mode }
                            )
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = mode.labelTr,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = mode.descriptionTr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Month-end Reminder Notification Settings (UX-friendly TimePicker!)
        item {
            SettingsSectionCard(
                title = "Ay Sonu Rapor Bildirimi",
                locked = false
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ay sonu hatırlatıcısı",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Ayın son günü bildirim gönderir; dokununca CSV + PDF ekli e-posta taslağını açar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { enabled ->
                            reminderEnabled = enabled
                            if (enabled) onRequestNotificationPermission()
                        }
                    )
                }

                if (reminderEnabled) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showReminderTimePicker = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.AccessTime,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Bildirim Saati",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatHourMin(reminderHour, reminderMinute),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "Saat Seç",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Sonraki bildirim: $nextTriggerLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            onRequestNotificationPermission()
                            onSendTestNotification()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Test Bildirimi Gönder")
                    }
                }
            }
        }

        // Save Action Button
        item {
            if (!settings.isAdminLockConfigured) {
                Button(
                    onClick = { showSetupPinDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Kaydet ve Yönetici PIN'i ile Kilitle",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onSaveSettings(buildDraftSettings()) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Şimdilik Kilitsiz Kaydet")
                }
            } else {
                Button(
                    onClick = { onSaveSettings(buildDraftSettings()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isAdminUnlocked) "Yönetici Ayarlarını Kaydet" else "Kişisel Ayarları Kaydet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    // Material 3 TimePicker Dialog for Month-end Reminder
    if (showReminderTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showReminderTimePicker = false },
            title = { Text("Ay Sonu Bildirim Saati") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        reminderHour = pickerState.hour
                        reminderMinute = pickerState.minute
                        showReminderTimePicker = false
                    }
                ) { Text("Tamam") }
            },
            dismissButton = {
                TextButton(onClick = { showReminderTimePicker = false }) { Text("İptal") }
            }
        )
    }

    // Admin Unlock PIN Dialog
    if (showUnlockDialog) {
        var pinInput by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showUnlockDialog = false },
            icon = { Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null) },
            title = { Text("Yönetici Girişi") },
            text = {
                Column {
                    Text(
                        text = "İşyeri adresini, GPS konumunu ve kuralları düzenlemek için yönetici PIN kodunu girin.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            pinInput = it.filter { ch -> ch.isDigit() }.take(AdminPinHasher.MAX_PIN_LENGTH)
                            errorMsg = null
                        },
                        label = { Text("Yönetici PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = errorMsg != null,
                        supportingText = errorMsg?.let { msg -> { Text(msg) } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = adminLockoutSeconds == 0 && pinInput.length >= AdminPinHasher.MIN_PIN_LENGTH,
                    onClick = {
                        onUnlockAdmin(pinInput) { success, err ->
                            if (success) {
                                showUnlockDialog = false
                            } else {
                                errorMsg = err
                            }
                        }
                    }
                ) { Text("Kilidi Aç") }
            },
            dismissButton = {
                TextButton(onClick = { showUnlockDialog = false }) { Text("İptal") }
            }
        )
    }

    // Initial Admin PIN Setup Dialog
    if (showSetupPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showSetupPinDialog = false },
            icon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
            title = { Text("Yönetici Kilidi Oluştur") },
            text = {
                Column {
                    Text(
                        text = "4–8 haneli yönetici PIN kodu belirleyin. Kilitleme sonrası çalışan işyeri adresini, GPS konumunu, yarıçapı veya kayıtları değiştiremez.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = {
                            newPin = it.filter { ch -> ch.isDigit() }.take(AdminPinHasher.MAX_PIN_LENGTH)
                            errorMsg = null
                        },
                        label = { Text("Yeni Yönetici PIN (4-8 hane)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = {
                            confirmPin = it.filter { ch -> ch.isDigit() }.take(AdminPinHasher.MAX_PIN_LENGTH)
                            errorMsg = null
                        },
                        label = { Text("PIN Tekrar") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = errorMsg != null,
                        supportingText = errorMsg?.let { msg -> { Text(msg) } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when {
                            !AdminPinHasher.isValidPinFormat(newPin) ->
                                errorMsg = "PIN en az 4 haneli rakamlardan oluşmalıdır."
                            newPin != confirmPin ->
                                errorMsg = "PIN kodları eşleşmiyor."
                            else -> {
                                onSetupAdminPinAndLock(newPin, buildDraftSettings())
                                showSetupPinDialog = false
                            }
                        }
                    }
                ) { Text("Kilitle ve Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { showSetupPinDialog = false }) { Text("İptal") }
            }
        )
    }

    // Change Admin PIN Dialog
    if (showChangePinDialog) {
        var oldPin by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            icon = { Icon(Icons.Rounded.Key, contentDescription = null) },
            title = { Text("Yönetici PIN Değiştir") },
            text = {
                Column {
                    OutlinedTextField(
                        value = oldPin,
                        onValueChange = {
                            oldPin = it.filter { ch -> ch.isDigit() }.take(AdminPinHasher.MAX_PIN_LENGTH)
                            errorMsg = null
                        },
                        label = { Text("Mevcut PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = {
                            newPin = it.filter { ch -> ch.isDigit() }.take(AdminPinHasher.MAX_PIN_LENGTH)
                            errorMsg = null
                        },
                        label = { Text("Yeni PIN (4-8 hane)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = {
                            confirmPin = it.filter { ch -> ch.isDigit() }.take(AdminPinHasher.MAX_PIN_LENGTH)
                            errorMsg = null
                        },
                        label = { Text("Yeni PIN Tekrar") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = errorMsg != null,
                        supportingText = errorMsg?.let { msg -> { Text(msg) } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when {
                            !AdminPinHasher.isValidPinFormat(newPin) ->
                                errorMsg = "Yeni PIN 4–8 haneli rakamlardan oluşmalıdır."
                            newPin != confirmPin ->
                                errorMsg = "Yeni PIN kodları eşleşmiyor."
                            else -> {
                                onChangeAdminPin(oldPin, newPin) { ok, err ->
                                    if (ok) showChangePinDialog = false else errorMsg = err
                                }
                            }
                        }
                    }
                ) { Text("Güncelle") }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) { Text("İptal") }
            }
        )
    }
}

@Composable
private fun AdminSecurityBanner(
    isPinConfigured: Boolean,
    isAdminUnlocked: Boolean,
    lockoutSeconds: Int,
    onOpenUnlock: () -> Unit,
    onLockNow: () -> Unit,
    onOpenSetupPin: () -> Unit,
    onOpenChangePin: () -> Unit
) {
    val containerColor = when {
        !isPinConfigured -> WarningAmberContainer
        isAdminUnlocked -> CheckInGreenContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when {
        !isPinConfigured -> WarningAmber
        isAdminUnlocked -> CheckInGreen
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when {
                        !isPinConfigured -> Icons.Rounded.AdminPanelSettings
                        isAdminUnlocked -> Icons.Rounded.LockOpen
                        else -> Icons.Rounded.Lock
                    },
                    contentDescription = null,
                    tint = contentColor
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            !isPinConfigured -> "Yönetici Kurulumu Gerekli"
                            isAdminUnlocked -> "Yönetici Modu Açık"
                            else -> "İşyeri Ayarları Yönetici Kilitli"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    Text(
                        text = when {
                            !isPinConfigured -> "İşyeri adresi ve konumunu belirledikten sonra PIN ile kilitleyin; böylece çalışan değişiklik yapamaz."
                            isAdminUnlocked -> "İşyeri adresi, GPS konumu, yarıçap ve kuralları düzenleyebilirsiniz. Sekmeden çıkınca otomatik kilitlenir."
                            else -> "Hile önleme aktif: İşyeri adresi, GPS konumu (≤50 m), Wi-Fi ve kurallar sadece yönetici PIN'i ile değiştirilebilir."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.9f)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            when {
                !isPinConfigured -> {
                    Button(
                        onClick = onOpenSetupPin,
                        colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Yönetici PIN'i Belirle ve Kilitle")
                    }
                }

                isAdminUnlocked -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenChangePin,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("PIN Değiştir")
                        }
                        Button(
                            onClick = onLockNow,
                            colors = ButtonDefaults.buttonColors(containerColor = CheckInGreen, contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Kilitle")
                        }
                    }
                }

                else -> {
                    Button(
                        onClick = onOpenUnlock,
                        enabled = lockoutSeconds == 0,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (lockoutSeconds > 0) "Kilitli ($lockoutSeconds sn bekleyin)"
                            else "Yönetici Girişi (PIN)"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeWindowRangeControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    startHour: Int,
    endHour: Int,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    enabled: Boolean,
    onRangeChange: (Int, Int) -> Unit
) {
    val safeStart = startHour.toFloat().coerceIn(valueRange.start, valueRange.endInclusive - 1f)
    val safeEnd = endHour.toFloat().coerceIn(safeStart + 1f, valueRange.endInclusive)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = "${startHour.toString().padStart(2, '0')}:00 – ${endHour.toString().padStart(2, '0')}:59",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (enabled) {
                Spacer(Modifier.height(4.dp))
                RangeSlider(
                    value = safeStart..safeEnd,
                    onValueChange = { range ->
                        val newStart = range.start.roundToInt()
                        val newEnd = range.endInclusive.roundToInt().coerceAtLeast(newStart + 1)
                        onRangeChange(newStart, newEnd)
                    },
                    valueRange = valueRange,
                    steps = steps
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${valueRange.start.roundToInt().toString().padStart(2, '0')}:00",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${valueRange.endInclusive.roundToInt().toString().padStart(2, '0')}:59",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun LockedInfoRow(label: String, value: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    locked: Boolean,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (locked) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Yönetici Kilitli",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

private fun formatCoord(value: Double): String = String.format(Locale.US, "%.6f", value)

private fun formatHourMin(hour: Int, minute: Int): String =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
