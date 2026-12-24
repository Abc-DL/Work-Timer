package com.lab.clock.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "attendance_records")
data class AttendanceRecord(
    @PrimaryKey val date: String, // ISO "YYYY-MM-DD"
    val clockInMillis: Long? = null,
    val actualClockOutMillis: Long? = null,
    val isTwelveHour: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
