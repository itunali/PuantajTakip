package com.puantajtakip.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.location.GeofenceSyncResult
import com.puantajtakip.app.location.VerificationSnapshot
import com.puantajtakip.app.time.TrustedGpsTimestamp
import com.puantajtakip.app.ui.theme.CheckInGreen
import com.puantajtakip.app.ui.theme.CheckInGreenContainer
import com.puantajtakip.app.ui.theme.CheckOutRed
import com.puantajtakip.app.ui.theme.WarningAmber
import com.puantajtakip.app.ui.theme.WarningAmberContainer
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    settings: WorkplaceSettings,
    verification: VerificationSnapshot,
    gpsTimestamp: TrustedGpsTimestamp?,
    readLiveGpsTime: () -> TrustedGpsTimestamp?,
    geofenceStatus: GeofenceSyncResult,
    autoCheckLogs: List<String>,
    isPocketServiceRunning: Boolean,
    isBatteryOptimizationIgnored: Boolean,
    isCheckingSensors: Boolean,
    isBusyAction: Boolean,
    activeShift: AttendanceRecord?,
    todayRecords: List<AttendanceRecord>,
    onRefreshVerification: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestBackgroundLocationPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onCheckIn: () -> Unit,
    onCheckOut: () -> Unit
) {
    var showAutoLogsDialog by remember { mutableStateOf(false) }
    var liveGpsTime by remember { mutableStateOf(gpsTimestamp) }
    LaunchedEffect(gpsTimestamp) {
        liveGpsTime = readLiveGpsTime() ?: gpsTimestamp
        while (true) {
            delay(1_000L)
            liveGpsTime = readLiveGpsTime() ?: gpsTimestamp
        }
    }

    val zonedGps = remember(liveGpsTime) { liveGpsTime?.zonedInTurkey() }
    val clockText = remember(zonedGps) {
        zonedGps?.format(DateTimeFormatter.ofPattern("HH:mm:ss", AttendanceRecord.TR_LOCALE))
            ?: "--:--:--"
    }
    val fullDateText = remember(zonedGps) {
        zonedGps?.format(DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", AttendanceRecord.TR_LOCALE))
            ?.replaceFirstChar { it.titlecase(AttendanceRecord.TR_LOCALE) }
            ?: "GPS uydu saati senkronize ediliyor..."
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Tamper-proof GPS Satellite Clock Banner
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (settings.employeeName.isNotBlank()) {
                        Text(
                            text = settings.employeeName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(
                        text = clockText,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = fullDateText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                    )
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SatelliteAlt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = liveGpsTime?.source?.labelTr ?: "GPS Uydu Saati Bekleniyor (Telefon saatine güvenilmez)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }

                    if (liveGpsTime?.isPhoneClockTampered == true) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = WarningAmberContainer
                        ) {
                            Text(
                                text = "Uyarı: Telefon saati GPS uydusu ile uyumsuz — kayıtlar GPS saatinden alınır.",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarningAmber,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. Automatic Geofence Status Strip
        item {
            AutoTrackingStatusCard(
                settings = settings,
                geofenceStatus = geofenceStatus,
                latestLog = autoCheckLogs.firstOrNull(),
                isPocketServiceRunning = isPocketServiceRunning,
                isBatteryOptimizationIgnored = isBatteryOptimizationIgnored,
                onRequestBackgroundPermission = onRequestBackgroundLocationPermission,
                onOpenBatterySettings = onOpenBatterySettings,
                onShowLogs = { showAutoLogsDialog = true },
                onOpenSettings = onOpenSettings
            )
        }

        // 3. GPS & Wi-Fi Verification Card
        item {
            VerificationStatusCard(
                settings = settings,
                verification = verification,
                isChecking = isCheckingSensors,
                onRefresh = onRefreshVerification,
                onRequestPermission = onRequestLocationPermission,
                onOpenSettings = onOpenSettings
            )
        }

        // 4. Morning Check-In & Evening Check-Out Card
        item {
            ShiftActionCard(
                activeShift = activeShift,
                gpsUtcNowMillis = liveGpsTime?.utcEpochMillis,
                verification = verification,
                isBusy = isBusyAction || isCheckingSensors,
                onCheckIn = onCheckIn,
                onCheckOut = onCheckOut
            )
        }

        // 5. Today's Saved Attendance Records
        item {
            Text(
                text = "Bugünkü Kayıtlar",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (todayRecords.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "Bugün için henüz giriş-çıkış kaydı yok. İşyerine geldiğinizde otomatik kaydedilir veya yukarıdaki düğmelerden manuel işlem yapabilirsiniz.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(todayRecords, key = { it.id }) { record ->
                TodayRecordRow(record = record)
            }
        }
    }

    if (showAutoLogsDialog) {
        AlertDialog(
            onDismissRequest = { showAutoLogsDialog = false },
            icon = { Icon(Icons.Rounded.History, contentDescription = null) },
            title = { Text("Son Otomatik Kontroller") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (autoCheckLogs.isEmpty()) {
                        Text(
                            text = "Henüz otomatik GPS/Geofence kontrol kaydı oluşmadı.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        autoCheckLogs.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAutoLogsDialog = false }) {
                    Text("Kapat")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutoTrackingStatusCard(
    settings: WorkplaceSettings,
    geofenceStatus: GeofenceSyncResult,
    latestLog: String?,
    isPocketServiceRunning: Boolean,
    isBatteryOptimizationIgnored: Boolean,
    onRequestBackgroundPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onShowLogs: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isActive = geofenceStatus == GeofenceSyncResult.ACTIVE ||
        (settings.autoTrackingEnabled && isPocketServiceRunning)
    val bg = if (isActive) CheckInGreenContainer else MaterialTheme.colorScheme.surface
    val fg = if (isActive) CheckInGreen else WarningAmber

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bg)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.AutoMode,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isPocketServiceRunning && settings.autoTrackingEnabled) {
                            "Otomatik takip aktif (Cepte / ekran kapalı)"
                        } else {
                            geofenceStatus.statusLabelTr
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) CheckInGreen else MaterialTheme.colorScheme.onSurface
                    )
                    val subtitle = if (isActive) {
                        val inWindow = com.puantajtakip.app.location.AutoAttendanceRuleEngine.formatHourWindow(
                            settings.morningAutoStartHour,
                            settings.morningAutoEndHour
                        )
                        val outWindow = com.puantajtakip.app.location.AutoAttendanceRuleEngine.formatHourWindow(
                            settings.eveningAutoStartHour,
                            settings.eveningAutoEndHour
                        )
                        val modeLabel = if (isPocketServiceRunning) "Canlı servis + Alarm" else "Geofence + Alarm"
                        "Giriş $inWindow • Çıkış $outWindow • $modeLabel (sessiz)"
                    } else {
                        "Konuma gelince otomatik giriş ve uzaklaşınca otomatik çıkış için arka plan konum izni gerekir."
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isActive) CheckInGreen.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!latestLog.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Son kontrol: $latestLog",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) CheckInGreen.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedButton(onClick = onShowLogs) {
                    Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Kontrol Geçmişi")
                }

                if (!isBatteryOptimizationIgnored && settings.autoTrackingEnabled) {
                    OutlinedButton(onClick = onOpenBatterySettings) {
                        Icon(Icons.Rounded.BatteryAlert, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pil Kısıtlamasını Kapat")
                    }
                }
            }

            if (geofenceStatus == GeofenceSyncResult.MISSING_BACKGROUND_LOCATION) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onRequestBackgroundPermission) {
                    Text("Arka Plan Konum İzni Ver (Her Zaman)")
                }
            } else if (geofenceStatus == GeofenceSyncResult.MISSING_GPS_COORDS) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenSettings) {
                    Text("İşyeri GPS Konumu Tanımla")
                }
            }
        }
    }
}

@Composable
private fun VerificationStatusCard(
    settings: WorkplaceSettings,
    verification: VerificationSnapshot,
    isChecking: Boolean,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val badgeBg = if (verification.isAllowed) CheckInGreenContainer else WarningAmberContainer
    val badgeFg = if (verification.isAllowed) CheckInGreen else WarningAmber

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (verification.isAllowed) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (verification.isAllowed) "İşyeri Doğrulandı" else "Doğrulama Bekleniyor",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (settings.workplaceAddress.isNotBlank()) {
                            Text(
                                text = settings.workplaceAddress,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = "Mod: ${settings.verificationMode.labelTr} • Maks. ${settings.effectiveRadiusMeters.roundToInt()} m",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(onClick = onRefresh, enabled = !isChecking) {
                    if (isChecking) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Konum, Wi-Fi ve GPS saatini yenile")
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = verification.statusMessageTr,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val gpsLabel = when {
                    !settings.hasGpsConfigured -> "GPS: Ayarlı değil"
                    verification.distanceMeters != null -> "GPS: ${verification.distanceMeters.roundToInt()} m"
                    else -> "GPS: Alınamadı"
                }
                StatusPill(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.GpsFixed,
                    label = gpsLabel,
                    matched = verification.isWithinGpsRadius
                )

                val wifiLabel = when {
                    !settings.hasWifiConfigured -> "Wi-Fi: Ayarlı değil"
                    verification.connectedWifiSsid != null -> "Wi-Fi: ${verification.connectedWifiSsid}"
                    else -> "Wi-Fi: Bağlı değil"
                }
                StatusPill(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Wifi,
                    label = wifiLabel,
                    matched = verification.isWifiMatched
                )
            }

            if (!verification.isWorkplaceConfigured || !verification.hasLocationPermission) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!verification.hasLocationPermission) {
                        OutlinedButton(onClick = onRequestPermission) {
                            Text("Konum İzni Ver")
                        }
                    }
                    if (!verification.isWorkplaceConfigured) {
                        OutlinedButton(onClick = onOpenSettings) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("İşyeri Ayarla")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    matched: Boolean
) {
    val bg = if (matched) CheckInGreenContainer else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (matched) CheckInGreen else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ShiftActionCard(
    activeShift: AttendanceRecord?,
    gpsUtcNowMillis: Long?,
    verification: VerificationSnapshot,
    isBusy: Boolean,
    onCheckIn: () -> Unit,
    onCheckOut: () -> Unit
) {
    val isShiftOpen = activeShift != null
    val elapsedMinutes = if (activeShift != null && gpsUtcNowMillis != null) {
        ((gpsUtcNowMillis - activeShift.checkInEpochMillis).coerceAtLeast(0L)) / 60_000L
    } else {
        null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = if (isShiftOpen) CheckInGreen else MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (isShiftOpen) "Mesai Devam Ediyor" else "Mesai İşlemleri",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (activeShift != null) {
                        val elapsedPart = elapsedMinutes?.let { " • Geçen süre: ${AttendanceRecord.formatDuration(it)}" } ?: ""
                        Text(
                            text = "Giriş: ${activeShift.formattedCheckInTime()} (${activeShift.recordTypeLabelTr})$elapsedPart",
                            style = MaterialTheme.typography.bodySmall,
                            color = CheckInGreen,
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        Text(
                            text = "Saat ve tarih telefon saatinden değil doğrudan GPS uydusundan okunur.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = onCheckIn,
                enabled = !isShiftOpen && verification.isAllowed && !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CheckInGreen,
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Sabah Giriş Yap",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(10.dp))

            Button(
                onClick = onCheckOut,
                enabled = isShiftOpen && verification.isAllowed && !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CheckOutRed,
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Akşam Çıkış Yap",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!verification.isAllowed) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Manuel giriş/çıkış yapabilmek için belirlenen GPS alanı veya Wi-Fi ağı doğrulanmalıdır.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningAmber
                )
            }
        }
    }
}

@Composable
private fun TodayRecordRow(record: AttendanceRecord) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Giriş: ${record.formattedCheckInTime()}  →  Çıkış: ${record.formattedCheckOutTime()}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${record.recordTypeLabelTr} • ${record.checkInMethod} • ${record.timeSource}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (record.isCompleted) MaterialTheme.colorScheme.primaryContainer else CheckInGreenContainer
            ) {
                Text(
                    text = record.durationMinutes?.let { AttendanceRecord.formatDuration(it) } ?: "Açık",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (record.isCompleted) MaterialTheme.colorScheme.onPrimaryContainer else CheckInGreen,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
