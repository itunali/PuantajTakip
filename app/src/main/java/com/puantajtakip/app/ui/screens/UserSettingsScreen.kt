package com.puantajtakip.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.time.TrustedGpsTimestamp
import com.puantajtakip.app.worker.MonthEndScheduleCalculator
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Dedicated User Settings tab (Ayarlar): contains ONLY personal employee preferences
 * (name & month-end reminder time) plus a read-only summary of assigned workplace rules.
 * All admin/workplace/PIN configuration lives exclusively in [AdminSettingsScreen].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserSettingsScreen(
    settings: WorkplaceSettings,
    onSaveUserSettings: (
        employeeName: String,
        monthEndReminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int
    ) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSendTestNotification: () -> Unit,
    onOpenAdminTab: () -> Unit
) {
    var employeeName by remember { mutableStateOf(settings.employeeName) }
    var reminderEnabled by remember { mutableStateOf(settings.monthEndReminderEnabled) }
    var reminderHour by remember { mutableIntStateOf(settings.reminderHour) }
    var reminderMinute by remember { mutableIntStateOf(settings.reminderMinute) }
    var showReminderTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(
        settings.employeeName,
        settings.monthEndReminderEnabled,
        settings.reminderHour,
        settings.reminderMinute
    ) {
        employeeName = settings.employeeName
        reminderEnabled = settings.monthEndReminderEnabled
        reminderHour = settings.reminderHour
        reminderMinute = settings.reminderMinute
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
        // 1. Personal Employee Info
        item {
            SettingsSectionCard(title = "Kullanıcı Bilgileri") {
                OutlinedTextField(
                    value = employeeName,
                    onValueChange = { employeeName = it },
                    label = { Text("Çalışan Ad Soyad") },
                    placeholder = { Text("Örn. Ahmet Yılmaz") },
                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 2. Month-end Reminder Notification Settings (UX-friendly TimePicker)
        item {
            SettingsSectionCard(title = "Ay Sonu Rapor Bildirimi") {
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
                            text = "Ayın son günü bildirim gönderir; dokununca şifreli (CSV + PDF) e-posta taslağını açar.",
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

        // 3. Save Personal Settings Button
        item {
            Button(
                onClick = {
                    onSaveUserSettings(
                        employeeName,
                        reminderEnabled,
                        reminderHour,
                        reminderMinute
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Kullanıcı Ayarlarını Kaydet",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // 4. Read-only Assigned Workplace Summary pointing to Admin Tab
        item {
            SettingsSectionCard(
                title = "Atanan İşyeri Özeti",
                locked = settings.isAdminLockConfigured
            ) {
                SettingsInfoRow(
                    label = "İşyeri Adresi",
                    value = settings.workplaceAddress.ifBlank { "Yönetici tarafından tanımlanmadı" }
                )
                Spacer(Modifier.height(8.dp))
                SettingsInfoRow(
                    label = "Rapor Alıcısı E-posta",
                    value = settings.recipientEmail.ifBlank { "Yönetici tarafından tanımlanmadı" }
                )
                Spacer(Modifier.height(8.dp))
                SettingsInfoRow(
                    label = "Doğrulama Kuralı & GPS Yarıçapı",
                    value = "${settings.verificationMode.labelTr} • Maks. ${settings.effectiveRadiusMeters.roundToInt()} m"
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "İşyeri adresi, GPS konumu, Wi-Fi ağı ve otomatik takip kuralları yalnızca Yönetici sekmesinden yönetilir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenAdminTab,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Yönetici Sekmesine Git")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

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
}
