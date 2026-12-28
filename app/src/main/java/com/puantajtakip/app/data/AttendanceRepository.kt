package com.puantajtakip.app.data

import com.puantajtakip.app.data.local.AttendanceDao
import com.puantajtakip.app.data.model.AttendanceRecord
import com.puantajtakip.app.time.TrustedGpsTimestamp
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class AttendanceRepository(
    private val dao: AttendanceDao,
    private val zoneId: ZoneId = TrustedGpsTimestamp.TURKEY_ZONE_ID
) {
    private val yearMonthFormatter = DateTimeFormatter.ofPattern("yyyy-MM")

    fun observeRecordsForDate(date: LocalDate): Flow<List<AttendanceRecord>> =
        dao.observeByDate(date.toString())

    suspend fun hasAnyRecordForDate(date: LocalDate): Boolean =
        dao.countByDate(date.toString()) > 0

    fun observeActiveShift(): Flow<AttendanceRecord?> = dao.observeActiveShift()

    suspend fun getActiveShift(): AttendanceRecord? = dao.getActiveShift()

    suspend fun getLatestCompletedRecord(): AttendanceRecord? = dao.getLatestCompletedRecord()

    fun observeMonthRecords(yearMonth: YearMonth): Flow<List<AttendanceRecord>> =
        dao.observeByMonth("${yearMonth.format(yearMonthFormatter)}-%")

    suspend fun getMonthRecords(yearMonth: YearMonth): List<AttendanceRecord> =
        dao.getByMonth("${yearMonth.format(yearMonthFormatter)}-%")

    /**
     * Records a check-in using an authoritative GPS UTC timestamp (never phone system time).
     */
    suspend fun checkIn(
        gpsTimestamp: TrustedGpsTimestamp,
        method: String,
        detail: String,
        isAutomatic: Boolean = false
    ): AttendanceRecord {
        val active = dao.getActiveShift()
        if (active != null) {
            throw IllegalStateException("Zaten açık bir mesai kaydı mevcut. Önce çıkış yapın.")
        }
        val dateIso = Instant.ofEpochMilli(gpsTimestamp.utcEpochMillis)
            .atZone(zoneId)
            .toLocalDate()
            .toString()

        val record = AttendanceRecord(
            dateIso = dateIso,
            checkInEpochMillis = gpsTimestamp.utcEpochMillis,
            checkInMethod = method,
            checkInDetail = detail,
            isAutomatic = isAutomatic,
            timeSource = gpsTimestamp.source.labelTr
        )
        val id = dao.insert(record)
        return record.copy(id = id)
    }

    /**
     * Records a check-out using an authoritative GPS UTC timestamp (never phone system time).
     */
    suspend fun checkOut(
        gpsTimestamp: TrustedGpsTimestamp,
        method: String,
        detail: String,
        isAutomatic: Boolean = false
    ): AttendanceRecord {
        val active = dao.getActiveShift()
            ?: throw IllegalStateException("Açık bir mesai girişi bulunamadı.")
        val updated = active.copy(
            checkOutEpochMillis = gpsTimestamp.utcEpochMillis.coerceAtLeast(active.checkInEpochMillis),
            checkOutMethod = method,
            checkOutDetail = detail,
            isAutomatic = active.isAutomatic || isAutomatic,
            timeSource = if (active.timeSource == gpsTimestamp.source.labelTr) {
                active.timeSource
            } else {
                "${active.timeSource} / ${gpsTimestamp.source.labelTr}"
            }
        )
        dao.update(updated)
        return updated
    }

    suspend fun deleteRecord(id: Long) = dao.deleteById(id)

    suspend fun updateNote(id: Long, note: String) = dao.updateNote(id, note.trim())
}
