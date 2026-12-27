package com.puantajtakip.app.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.data.settings.WorkplaceSettings
import com.puantajtakip.app.report.MonthlyReportSummary
import com.puantajtakip.app.ui.theme.CheckInGreen
import com.puantajtakip.app.ui.theme.CheckInGreenContainer

@Composable
fun ReportsScreen(
    summary: MonthlyReportSummary,
    settings: WorkplaceSettings,
    canDeleteRecords: Boolean,
    isBusy: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onExportEmail: () -> Unit,
    onOpenSettings: () -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onUpdateNote: (Long, String) -> Unit
) {
    var editingNoteRecord by remember { mutableStateOf<AttendanceRecord?>(null) }
    var deletingRecord by remember { mutableStateOf<AttendanceRecord?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Month Navigator
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onPreviousMonth) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Önceki ay")
                    }
                    Text(
                        text = summary.monthTitleTr,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onNextMonth) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Sonraki ay")
                    }
                }
            }
        }

        // KPI Summary Grid (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiCard(
                        modifier = Modifier.weight(1f),
                        title = "Çalışılan Gün",
                        value = "${summary.distinctWorkDays} gün"
                    )
                    KpiCard(
                        modifier = Modifier.weight(1f),
                        title = "Toplam Süre",
                        value = AttendanceRecord.formatDuration(summary.totalMinutes)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiCard(
                        modifier = Modifier.weight(1f),
                        title = "Günlük Ortalama",
                        value = AttendanceRecord.formatDuration(summary.averageMinutesPerDay)
                    )
                    KpiCard(
                        modifier = Modifier.weight(1f),
                        title = "Kayıtlar",
                        value = "${summary.completedRecords} kapalı / ${summary.openRecords} açık"
                    )
                }
            }
        }

        // Encrypted Export Email Action Button (AES-256 ZIP: CSV + PDF)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Şifreli Ay Sonu E-posta Raporu (AES-256)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    val infoText = when {
                        !settings.isAdminLockConfigured ->
                            "Şifreli gönderim için önce Ayarlar'dan Yönetici PIN kodu belirlenmelidir. Rapor ekleri yalnızca Yönetici PIN'i ile açılabilir."
                        !settings.isReportEncryptionReady ->
                            "Rapor şifreleme kasasını etkinleştirmek için Ayarlar'da bir kez Yönetici Girişi (PIN) yapın."
                        settings.recipientEmail.isNotBlank() ->
                            "Alıcı: ${settings.recipientEmail} • CSV + PDF dosyaları Yönetici PIN'i ile AES-256 şifreli ZIP olarak eklenir."
                        else ->
                            "CSV + PDF dosyaları Yönetici PIN'i ile AES-256 şifreli ZIP olarak eklenir. Sadece doğru PIN'i giren yönetici açabilir."
                    }
                    Text(
                        text = infoText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                    )
                    Spacer(Modifier.height(10.dp))
                    if (settings.isReportEncryptionReady) {
                        Button(
                            onClick = onExportEmail,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Şifreli Rapor Gönder (ZIP: CSV + PDF)",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (!settings.isAdminLockConfigured) "Ayarlar'da Yönetici PIN'i Belirle"
                                else "Ayarlar'da Yönetici Girişi Yap"
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Günlük Puantaj Kayıtları (${summary.records.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (summary.records.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "${summary.monthTitleTr} ayı için kayıtlı puantaj bulunmuyor.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(summary.records.reversed(), key = { it.id }) { record ->
                ReportRecordCard(
                    record = record,
                    canDelete = canDeleteRecords,
                    onEditNote = { editingNoteRecord = record },
                    onDelete = { deletingRecord = record }
                )
            }
        }
    }

    // Edit Note Dialog
    editingNoteRecord?.let { target ->
        var draftNote by remember(target.id) { mutableStateOf(target.note) }
        AlertDialog(
            onDismissRequest = { editingNoteRecord = null },
            title = { Text("Kayıt Notu (${target.formattedDateTr()})") },
            text = {
                OutlinedTextField(
                    value = draftNote,
                    onValueChange = { draftNote = it },
                    label = { Text("Not (örn. fazla mesai, dış görev)") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateNote(target.id, draftNote)
                        editingNoteRecord = null
                    }
                ) {
                    Text("Kaydet")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingNoteRecord = null }) {
                    Text("İptal")
                }
            }
        )
    }

    // Delete Confirmation Dialog
    deletingRecord?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingRecord = null },
            title = { Text("Kaydı Sil") },
            text = {
                Text("${target.formattedDateTr()} (${target.formattedCheckInTime()} - ${target.formattedCheckOutTime()}) kaydını silmek istediğinize emin misiniz?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteRecord(target.id)
                        deletingRecord = null
                    }
                ) {
                    Text("Sil", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingRecord = null }) {
                    Text("Vazgeç")
                }
            }
        )
    }
}

@Composable
private fun KpiCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ReportRecordCard(
    record: AttendanceRecord,
    canDelete: Boolean,
    onEditNote: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${record.formattedDateTr()} • ${record.dayOfWeekTr()}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Giriş: ${record.formattedCheckInTime()}   Çıkış: ${record.formattedCheckOutTime()}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (record.isCompleted) MaterialTheme.colorScheme.secondaryContainer else CheckInGreenContainer
                ) {
                    Text(
                        text = record.durationMinutes?.let { AttendanceRecord.formatDuration(it) } ?: "Devam ediyor",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (record.isCompleted) MaterialTheme.colorScheme.onSecondaryContainer else CheckInGreen,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${record.recordTypeLabelTr} • ${record.checkInMethod}" +
                            (record.checkInDetail.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Saat Kaynağı: ${record.timeSource}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (record.note.isNotBlank()) {
                        Text(
                            text = "Not: ${record.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEditNote, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.EditNote, contentDescription = "Not ekle", modifier = Modifier.size(20.dp))
                    }
                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Kaydı sil",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
