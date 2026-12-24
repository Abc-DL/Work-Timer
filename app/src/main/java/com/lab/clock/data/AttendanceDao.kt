package com.lab.clock.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendance_records ORDER BY date DESC")
    fun observeAllRecords(): Flow<List<AttendanceRecord>>

    @Query("SELECT * FROM attendance_records WHERE date = :date LIMIT 1")
    suspend fun getByDate(date: String): AttendanceRecord?

    @Query("SELECT * FROM attendance_records WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC")
    suspend fun getBetweenDates(startDate: String, endDate: String): List<AttendanceRecord>

    @Query(
        "SELECT COUNT(*) FROM attendance_records " +
            "WHERE date BETWEEN :startDate AND :endDate AND isTwelveHour = 1"
    )
    suspend fun countTwelveHourInRange(startDate: String, endDate: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: AttendanceRecord)

    @Query("DELETE FROM attendance_records WHERE date = :date")
    suspend fun deleteByDate(date: String)
}
