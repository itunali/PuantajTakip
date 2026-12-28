package com.puantajtakip.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.puantajtakip.app.data.model.AttendanceRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {

    @Query("SELECT * FROM attendance_records WHERE dateIso = :dateIso ORDER BY checkInEpochMillis DESC")
    fun observeByDate(dateIso: String): Flow<List<AttendanceRecord>>

    @Query("SELECT COUNT(*) FROM attendance_records WHERE dateIso = :dateIso")
    suspend fun countByDate(dateIso: String): Int

    @Query("SELECT * FROM attendance_records WHERE dateIso LIKE :yearMonthPrefix ORDER BY dateIso ASC, checkInEpochMillis ASC")
    fun observeByMonth(yearMonthPrefix: String): Flow<List<AttendanceRecord>>

    @Query("SELECT * FROM attendance_records WHERE dateIso LIKE :yearMonthPrefix ORDER BY dateIso ASC, checkInEpochMillis ASC")
    suspend fun getByMonth(yearMonthPrefix: String): List<AttendanceRecord>

    @Query("SELECT * FROM attendance_records WHERE checkOutEpochMillis IS NULL ORDER BY checkInEpochMillis DESC LIMIT 1")
    fun observeActiveShift(): Flow<AttendanceRecord?>

    @Query("SELECT * FROM attendance_records WHERE checkOutEpochMillis IS NULL ORDER BY checkInEpochMillis DESC LIMIT 1")
    suspend fun getActiveShift(): AttendanceRecord?

    @Query("SELECT * FROM attendance_records WHERE checkOutEpochMillis IS NOT NULL ORDER BY checkOutEpochMillis DESC LIMIT 1")
    suspend fun getLatestCompletedRecord(): AttendanceRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: AttendanceRecord): Long

    @Update
    suspend fun update(record: AttendanceRecord)

    @Query("DELETE FROM attendance_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE attendance_records SET note = :note WHERE id = :id")
    suspend fun updateNote(id: Long, note: String)
}
