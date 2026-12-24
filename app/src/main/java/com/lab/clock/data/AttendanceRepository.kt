package com.lab.clock.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

sealed interface WidgetClickOutcome {
    data class ClockedIn(val record: AttendanceRecord, val expectedOutMillis: Long) : WidgetClickOutcome
    data class ClockedOut(val record: AttendanceRecord) : WidgetClickOutcome
    data class IgnoredMisclick(val record: AttendanceRecord) : WidgetClickOutcome
    data class AlreadyCompleted(val record: AttendanceRecord) : WidgetClickOutcome
}

sealed interface QuotaToggleResult {
    data class Success(val isTwelveHour: Boolean, val usedCountInWeek: Int) : QuotaToggleResult
    data class QuotaExceeded(
        val maxAllowed: Int = ClockRules.MAX_TWELVE_HOUR_DAYS_PER_WEEK
    ) : QuotaToggleResult
}

class AttendanceRepository private constructor(private val dao: AttendanceDao) {
    private val mutex = Mutex()

    fun observeAllRecords(): Flow<List<AttendanceRecord>> = dao.observeAllRecords()

    suspend fun getRecord(date: LocalDate): AttendanceRecord? = mutex.withLock {
        dao.getByDate(date.toString())
    }

    suspend fun getActiveWidgetRecord(
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<LocalDate, AttendanceRecord?> = mutex.withLock {
        findActiveWidgetTarget(nowMillis)
    }

    suspend fun handleWidgetPunch(
        nowMillis: Long = System.currentTimeMillis()
    ): WidgetClickOutcome = mutex.withLock {
        val (targetDate, existing) = findActiveWidgetTarget(nowMillis)
        val dateStr = targetDate.toString()
        val existingRecord = existing
        val clockInMillis = existingRecord?.clockInMillis

        if (clockInMillis == null) {
            val updated = (existingRecord ?: AttendanceRecord(
                date = dateStr,
                updatedAtMillis = nowMillis
            )).copy(
                clockInMillis = nowMillis,
                updatedAtMillis = nowMillis
            )
            dao.upsert(updated)
            return@withLock WidgetClickOutcome.ClockedIn(
                record = updated,
                expectedOutMillis = ClockRules.expectedClockOutMillis(
                    updated.clockInMillis!!,
                    updated.isTwelveHour
                )
            )
        }

        val record = existingRecord ?: error("clockInMillis exists without an attendance record")
        if (record.actualClockOutMillis != null) {
            return@withLock WidgetClickOutcome.AlreadyCompleted(record)
        }
        if (nowMillis - clockInMillis < ClockRules.ANTI_MISCLICK_INTERVAL_MS) {
            return@withLock WidgetClickOutcome.IgnoredMisclick(record)
        }

        val updated = record.copy(
            actualClockOutMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
        dao.upsert(updated)
        WidgetClickOutcome.ClockedOut(updated)
    }

    suspend fun setTwelveHourMode(date: LocalDate, enable: Boolean): QuotaToggleResult =
        mutex.withLock {
            val dateStr = date.toString()
            val (weekStart, weekEnd) = ClockRules.weekBounds(date)
            val existing = dao.getByDate(dateStr)
            val totalInWeek = dao.countTwelveHourInRange(weekStart.toString(), weekEnd.toString())
            val currentlyTwelveHour = existing?.isTwelveHour == true

            if (enable) {
                if (currentlyTwelveHour) {
                    return@withLock QuotaToggleResult.Success(true, totalInWeek)
                }
                if (totalInWeek >= ClockRules.MAX_TWELVE_HOUR_DAYS_PER_WEEK) {
                    return@withLock QuotaToggleResult.QuotaExceeded()
                }
                val now = System.currentTimeMillis()
                val updated = (existing ?: AttendanceRecord(date = dateStr, updatedAtMillis = now))
                    .copy(isTwelveHour = true, updatedAtMillis = now)
                dao.upsert(updated)
                return@withLock QuotaToggleResult.Success(true, totalInWeek + 1)
            }

            val usedAfter = if (currentlyTwelveHour) {
                (totalInWeek - 1).coerceAtLeast(0)
            } else {
                totalInWeek
            }
            when {
                existing == null -> Unit
                existing.clockInMillis == null -> dao.deleteByDate(dateStr)
                currentlyTwelveHour -> dao.upsert(
                    existing.copy(
                        isTwelveHour = false,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }
            QuotaToggleResult.Success(isTwelveHour = false, usedCountInWeek = usedAfter)
        }

    suspend fun saveManualRecord(
        date: LocalDate,
        clockInMillis: Long?,
        actualClockOutMillis: Long?,
        isTwelveHour: Boolean
    ): QuotaToggleResult = mutex.withLock {
        val dateStr = date.toString()
        val existing = dao.getByDate(dateStr)
        val (weekStart, weekEnd) = ClockRules.weekBounds(date)
        val totalInWeek = dao.countTwelveHourInRange(weekStart.toString(), weekEnd.toString())
        val currentlyTwelveHour = existing?.isTwelveHour == true
        val usedByOtherDates = (totalInWeek - if (currentlyTwelveHour) 1 else 0).coerceAtLeast(0)

        if (isTwelveHour && usedByOtherDates >= ClockRules.MAX_TWELVE_HOUR_DAYS_PER_WEEK) {
            return@withLock QuotaToggleResult.QuotaExceeded()
        }

        if (clockInMillis == null && !isTwelveHour) {
            dao.deleteByDate(dateStr)
        } else {
            val now = System.currentTimeMillis()
            val updated = (existing ?: AttendanceRecord(date = dateStr, updatedAtMillis = now)).copy(
                clockInMillis = clockInMillis,
                actualClockOutMillis = actualClockOutMillis,
                isTwelveHour = isTwelveHour,
                updatedAtMillis = now
            )
            dao.upsert(updated)
        }
        QuotaToggleResult.Success(
            isTwelveHour = isTwelveHour,
            usedCountInWeek = usedByOtherDates + if (isTwelveHour) 1 else 0
        )
    }

    suspend fun clearActualClockOut(date: LocalDate) {
        mutex.withLock {
            val existing = dao.getByDate(date.toString()) ?: return@withLock
            if (existing.actualClockOutMillis != null) {
                dao.upsert(
                    existing.copy(
                        actualClockOutMillis = null,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun deleteRecord(date: LocalDate) {
        mutex.withLock {
            dao.deleteByDate(date.toString())
        }
    }

    private suspend fun findActiveWidgetTarget(
        nowMillis: Long
    ): Pair<LocalDate, AttendanceRecord?> {
        val zoneId = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val yesterday = today.minusDays(1)
        val todayRecord = dao.getByDate(today.toString())
        val yesterdayRecord = dao.getByDate(yesterday.toString())
        val targetDate = ClockRules.resolveWidgetTargetDate(
            nowMillis = nowMillis,
            todayRecord = todayRecord,
            yesterdayRecord = yesterdayRecord,
            zoneId = zoneId
        )
        val targetRecord = when (targetDate) {
            today -> todayRecord
            yesterday -> yesterdayRecord
            else -> dao.getByDate(targetDate.toString())
        }
        return targetDate to targetRecord
    }

    companion object {
        @Volatile
        private var instance: AttendanceRepository? = null

        fun getInstance(context: Context): AttendanceRepository =
            instance ?: synchronized(this) {
                instance ?: AttendanceRepository(
                    AppDatabase.getInstance(context.applicationContext).attendanceDao()
                ).also { repository -> instance = repository }
            }
    }
}
