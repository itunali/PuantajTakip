package com.puantajtakip.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.puantajtakip.app.data.settings.AdminPinHasher
import com.puantajtakip.app.data.settings.VerificationMode
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.location.AutoAttendanceRuleEngine
import com.puantajtakip.app.location.GeofenceSyncResult
import com.puantajtakip.app.ui.theme.CheckInGreen
import com.puantajtakip.app.ui.theme.CheckInGreenContainer
import com.puantajtakip.app.ui.theme.WarningAmber
import com.puantajtakip.app.ui.theme.WarningAmberContainer
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Dedicated Admin Settings tab (Yönetici): completely separated from User Settings.
 * Protected by salted SHA-256 PIN (and hardware-backed AndroidKeyStore vault for report encryption).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminSettingsScreen(
    settings: WorkplaceSettings,
    isAdminUnlocked: Boolean,
    adminLockoutSeconds: Int,
    geofenceStatus: GeofenceSyncResult,
    hasBackgroundLocationPermission: Boolean,
    isCheckingSensors: Boolean,
    onSaveAdminSettings: (WorkplaceSettings) -> Unit,
    onUnlockAdmin: (pin: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onLockAdmin: () -> Unit,
    onSetupAdminPinAndLock: (pin: String, pendingSettings: WorkplaceSettings) -> Unit,
    onChangeAdminPin: (currentPin: String, newPin: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onCaptureCurrentGps: (onCaptured: (Double, Double) -> Unit) -> Unit,
    onCaptureCurrentWifi: (onCaptured: (String) -> Unit) -> Unit,
    onRequestBackgroundLocationPermission: () -> Unit
) {
    val isLocked = settings.isAdminLockConfigured && !isAdminUnlocked

    var workplaceAddress by remember { mutableStateOf(settings.workplaceAddress) }
    var recipientEmail by remember { mutableStateOf(settings.recipientEmail) }
    var verificationMode by remember { mutableStateOf(settings.verificationMode) }
    var latText by remember { mutableStateOf(settings.officeLatitude?.let { formatCoord(it) } ?: "") }
    var lonText by remember { mutableStateOf(settings.officeLongitude?.let { formatCoord(it) } ?: "") }
    var radiusMeters by remember { mutableFloatStateOf(settings.effectiveRadiusMeters) }
    var wifiSsids by remember { mutableStateOf(settings.allowedWifiSsids) }
    var autoTrackingEnabled by remember { mutableStateOf(settings.autoTrackingEnabled) }
    var morningStartHour by remember { mutableIntStateOf(settings.morningAutoStartHour) }
    var morningEndHour by remember { mutableIntStateOf(settings.morningAutoEndHour) }
    var eveningStartHour by remember { mutableIntStateOf(settings.eveningAutoStartHour) }
    var eveningEndHour by remember { mutableIntStateOf(settings.eveningAutoEndHour) }

    var showUnlockDialog by remember { mutableStateOf(false) }
    var showSetupPinDialog by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }

    LaunchedEffect(
        settings.workplaceAddress,
        settings.recipientEmail,
        settings.verificationMode,
        settings.officeLatitude,
        settings.officeLongitude,
        settings.allowedRadiusMeters,
        settings.allowedWifiSsids,
        settings.autoTrackingEnabled,
        settings.morningAutoStartHour,
        settings.morningAutoEndHour,
        settings.eveningAutoStartHour,
        settings.eveningAutoEndHour
    ) {
        workplaceAddress = settings.workplaceAddress
        recipientEmail = settings.recipientEmail
        verificationMode = settings.verificationMode
        latText = settings.officeLatitude?.let { formatCoord(it) } ?: ""
        lonText = settings.officeLongitude?.let { formatCoord(it) } ?: ""
        radiusMeters = settings.effectiveRadiusMeters
        wifiSsids = settings.allowedWifiSsids
        autoTrackingEnabled = settings.autoTrackingEnabled
        morningStartHour = settings.morningAutoStartHour.coerceIn(0, 23)
        morningEndHour = settings.morningAutoEndHour.coerceIn(0, 23)
        eveningStartHour = settings.eveningAutoStartHour.coerceIn(0, 23)
        eveningEndHour = settings.eveningAutoEndHour.coerceIn(0, 23)
    }

    fun buildDraftAdminSettings(): WorkplaceSettings {
        val parsedLat = latText.replace(',', '.').trim().toDoubleOrNull()
        val parsedLon = lonText.replace(',', '.').trim().toDoubleOrNull()
        return settings.copy(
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
            autoTrackingEnabled = autoTrackingEnabled,
            morningAutoStartHour = morningStartHour,
            morningAutoEndHour = morningEndHour,
            eveningAutoStartHour = eveningStartHour,
            eveningAutoEndHour = eveningEndHour
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Admin Lock / Unlock / PIN Banner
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

        if (isLocked) {
            // Read-only overview when locked so employee cannot tamper with admin settings
            item {
                SettingsSectionCard(
                    title = "Aktif İşyeri Kuralları",
                    locked = true
                ) {
                    SettingsInfoRow(
                        label = "Rapor Gönderilecek E-posta",
                        value = recipientEmail.ifBlank { "Tanımlanmadı" }
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsInfoRow(
                        label = "İşyeri Adresi",
                        value = workplaceAddress.ifBlank { "Tanımlanmadı" }
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsInfoRow(
                        label = "Kayıtlı GPS Konumu",
                        value = if (latText.isNotBlank() && lonText.isNotBlank()) {
                            "$latText, $lonText"
                        } else {
                            "Tanımlanmadı"
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsInfoRow(
                        label = "İzin Verilen GPS Yarıçapı",
                        value = "${radiusMeters.roundToInt()} metre (En fazla 100 m)"
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsInfoRow(
                        label = "İzin Verilen Wi-Fi Ağları",
                        value = wifiSsids.ifBlank { "Tanımlanmadı" }
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsInfoRow(
                        label = "Otomatik Giriş / Çıkış",
                        value = if (autoTrackingEnabled) {
                            "Açık • Giriş ${AutoAttendanceRuleEngine.formatHourWindow(morningStartHour, morningEndHour)} / Çıkış ${AutoAttendanceRuleEngine.formatHourWindow(eveningStartHour, eveningEndHour)}"
                        } else {
                            "Kapalı"
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsInfoRow(
                        label = "Manuel Doğrulama Yöntemi",
                        value = "${verificationMode.labelTr} — ${verificationMode.descriptionTr}"
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingsInfoRow(
                        label = "Rapor Şifreleme",
                        value = if (settings.isReportEncryptionReady) {
                            "AES-256 ZIP (Yönetici PIN'i ile aktif)"
                        } else {
                            "Etkinleştirmek için Yönetici Girişi (PIN) yapın"
                        }
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        } else {
            // 1. Report Recipient Email (Admin Only)
            item {
                SettingsSectionCard(title = "Şifreli Rapor Alıcısı") {
                    OutlinedTextField(
                        value = recipientEmail,
                        onValueChange = { recipientEmail = it },
                        label = { Text("Rapor Gönderilecek E-posta (IK / Yönetici)") },
                        placeholder = { Text("ik@sirketiniz.com") },
                        supportingText = {
                            Text("Aylık raporlar bu adrese Yönetici PIN'i ile AES-256 şifreli ZIP olarak hazırlanır.")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 2. Workplace Address & GPS Location (Max 100m)
            item {
                SettingsSectionCard(title = "İşyeri Adresi ve GPS Konumu") {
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
                                text = "${radiusMeters.roundToInt()} m / maks. 100 m",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Slider(
                        value = radiusMeters.coerceIn(
                            WorkplaceSettings.MIN_ALLOWED_RADIUS_METERS,
                            WorkplaceSettings.MAX_ALLOWED_RADIUS_METERS
                        ),
                        onValueChange = { radiusMeters = (it / 5f).roundToInt() * 5f },
                        valueRange = WorkplaceSettings.MIN_ALLOWED_RADIUS_METERS..WorkplaceSettings.MAX_ALLOWED_RADIUS_METERS,
                        steps = 16 // 15, 20, 25, ..., 100 m
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("15 m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("50 m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("100 m (Maks.)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // 3. Automatic Geofence Check-in/out Windows
            item {
                SettingsSectionCard(title = "Otomatik Giriş / Çıkış Saatleri") {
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
                                text = "Belirlenen saat aralıklarında konuma gelince otomatik giriş, uzaklaşınca otomatik çıkış oluşturur (gece vardiyası dahil 24 saat destekli).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoTrackingEnabled,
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
                                label = { Text("Gündüz (06–13 / 15–23)") }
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
                                    morningStartHour = 14; morningEndHour = 18
                                    eveningStartHour = 22; eveningEndHour = 2
                                },
                                label = { Text("Akşam (14–18 / 22–02)") }
                            )
                            AssistChip(
                                onClick = {
                                    morningStartHour = 20; morningEndHour = 1
                                    eveningStartHour = 5; eveningEndHour = 10
                                },
                                label = { Text("Gece (20–01 / 05–10)") }
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        TimeWindowRangeControl(
                            icon = Icons.Rounded.WbSunny,
                            iconTint = WarningAmber,
                            title = "Otomatik Giriş Aralığı",
                            startHour = morningStartHour,
                            endHour = morningEndHour,
                            onRangeChange = { s, e ->
                                morningStartHour = s
                                morningEndHour = e
                            }
                        )

                        Spacer(Modifier.height(10.dp))

                        TimeWindowRangeControl(
                            icon = Icons.Rounded.NightsStay,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = "Otomatik Çıkış Aralığı",
                            startHour = eveningStartHour,
                            endHour = eveningEndHour,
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

            // 4. Workplace Wi-Fi Settings
            item {
                SettingsSectionCard(title = "İşyeri Wi-Fi Ağı (SSID)") {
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

            // 5. Verification Mode
            item {
                SettingsSectionCard(title = "Manuel Giriş/Çıkış Doğrulama Yöntemi") {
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
                        onClick = { onSaveAdminSettings(buildDraftAdminSettings()) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Şimdilik Kilitsiz Kaydet")
                    }
                } else {
                    Button(
                        onClick = { onSaveAdminSettings(buildDraftAdminSettings()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Yönetici Ayarlarını Kaydet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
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
                        text = "4–8 haneli yönetici PIN kodu belirleyin. Kilitleme sonrası çalışan işyeri adresini, GPS konumunu, yarıçapı veya kayıtları değiştiremez. Aylık rapor ekleri de bu PIN ile AES-256 şifrelenir.",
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
                                onSetupAdminPinAndLock(newPin, buildDraftAdminSettings())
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
                            else -> "Yönetici Paneli Kilitli"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    Text(
                        text = when {
                            !isPinConfigured -> "İşyeri adresi, konum ve rapor şifreleme için PIN belirleyip kilitleyin; böylece çalışan değişiklik yapamaz."
                            isAdminUnlocked -> "İşyeri adresi, GPS konumu, yarıçap ve kuralları düzenleyebilirsiniz. Sekmeden çıkınca otomatik kilitlenir."
                            else -> "Hile önleme aktif: İşyeri adresi, GPS konumu (≤100 m), Wi-Fi, rapor alıcısı ve kurallar sadece yönetici PIN'i ile değiştirilebilir."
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
    onRangeChange: (Int, Int) -> Unit
) {
    val safeStart = startHour.coerceIn(0, 23)
    val safeEnd = endHour.coerceIn(0, 23)
    val isOvernight = safeStart > safeEnd

    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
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
                        text = AutoAttendanceRuleEngine.formatHourWindow(safeStart, safeEnd),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (isOvernight) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "Gece geçişli",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // 24-hour visual timeline strip (00..23)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (hour in 0..23) {
                    val active = AutoAttendanceRuleEngine.isHourWithinWindow(hour, safeStart, safeEnd)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            )
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("00", "06", "12", "18", "23").forEach { tick ->
                    Text(
                        text = tick,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Side-by-side Start & End stepper + tap-to-pick cards (no text boxes)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HourStepCard(
                    modifier = Modifier.weight(1f),
                    label = "Başlangıç",
                    hour = safeStart,
                    minuteSuffix = "00",
                    onDecrement = { onRangeChange((safeStart + 23) % 24, safeEnd) },
                    onIncrement = { onRangeChange((safeStart + 1) % 24, safeEnd) },
                    onClickHour = { pickingStart = true }
                )
                HourStepCard(
                    modifier = Modifier.weight(1f),
                    label = "Bitiş",
                    hour = safeEnd,
                    minuteSuffix = "59",
                    onDecrement = { onRangeChange(safeStart, (safeEnd + 23) % 24) },
                    onIncrement = { onRangeChange(safeStart, (safeEnd + 1) % 24) },
                    onClickHour = { pickingEnd = true }
                )
            }
        }
    }

    if (pickingStart) {
        HourGridPickerDialog(
            title = "$title — Başlangıç",
            selectedHour = safeStart,
            minuteSuffix = "00",
            onSelectHour = { selected ->
                onRangeChange(selected, safeEnd)
                pickingStart = false
            },
            onDismiss = { pickingStart = false }
        )
    }

    if (pickingEnd) {
        HourGridPickerDialog(
            title = "$title — Bitiş",
            selectedHour = safeEnd,
            minuteSuffix = "59",
            onSelectHour = { selected ->
                onRangeChange(safeStart, selected)
                pickingEnd = false
            },
            onDismiss = { pickingEnd = false }
        )
    }
}

@Composable
private fun HourStepCard(
    modifier: Modifier = Modifier,
    label: String,
    hour: Int,
    minuteSuffix: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onClickHour: () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "$label saatini azalt",
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = "${hour.toString().padStart(2, '0')}:$minuteSuffix",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClickHour)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "$label saatini artır",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HourGridPickerDialog(
    title: String,
    selectedHour: Int,
    minuteSuffix: String,
    onSelectHour: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in 0 until 6) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (col in 0 until 4) {
                            val hour = row * 4 + col
                            val isSelected = hour == selectedHour
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectHour(hour) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${hour.toString().padStart(2, '0')}:$minuteSuffix",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Kapat")
            }
        }
    )
}

private fun formatCoord(value: Double): String = String.format(Locale.US, "%.6f", value)
