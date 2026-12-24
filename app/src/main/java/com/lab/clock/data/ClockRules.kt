package com.lab.clock.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

object ClockRules {
    const val STANDARD_HOURS = 13
    const val REDUCED_HOURS = 12
    const val MAX_TWELVE_HOUR_DAYS_PER_WEEK = 2
    const val ANTI_MISCLICK_INTERVAL_MS = 5 * 60 * 1000L
    const val ACTION_REFRESH_WIDGET = "com.lab.clock.action.REFRESH_WIDGET"
    const val ACTION_WIDGET_PUNCH = "com.lab.clock.action.WIDGET_PUNCH"

    private const val GRACE_AFTER_EXPECTED_OUT_MS = 2 * 60 * 60 * 1000L
    private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    fun requiredHours(isTwelveHour: Boolean): Int =
        if (isTwelveHour) REDUCED_HOURS else STANDARD_HOURS

    fun requiredDurationMillis(isTwelveHour: Boolean): Long =
        requiredHours(isTwelveHour) * 60L * 60L * 1000L

    fun expectedClockOutMillis(clockInMillis: Long, isTwelveHour: Boolean): Long =
        clockInMillis + requiredDurationMillis(isTwelveHour)

    fun effectiveClockOutMillis(record: AttendanceRecord): Long? {
        val clockInMillis = record.clockInMillis ?: return null
        return record.actualClockOutMillis
            ?: expectedClockOutMillis(clockInMillis, record.isTwelveHour)
    }

    fun isActualClockOutRecorded(record: AttendanceRecord): Boolean =
        record.clockInMillis != null && record.actualClockOutMillis != null

    fun weekBounds(date: LocalDate): Pair<LocalDate, LocalDate> {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return monday to monday.plusDays(6)
    }

    fun weekDates(date: LocalDate): List<LocalDate> {
        val monday = weekBounds(date).first
        return (0L..6L).map { monday.plusDays(it) }
    }

    fun resolveWidgetTargetDate(
        nowMillis: Long,
        todayRecord: AttendanceRecord?,
        yesterdayRecord: AttendanceRecord?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LocalDate {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today = now.toLocalDate()
        val yesterday = today.minusDays(1)

        if (todayRecord?.clockInMillis != null) return today
        val previousRecord = yesterdayRecord ?: return today
        val yesterdayClockIn = previousRecord.clockInMillis ?: return today
        if (previousRecord.actualClockOutMillis != null) return today

        val expectedOutMillis = expectedClockOutMillis(
            yesterdayClockIn,
            previousRecord.isTwelveHour
        )
        val expectedOutDate = Instant.ofEpochMilli(expectedOutMillis)
            .atZone(zoneId)
            .toLocalDate()
        if (expectedOutDate != today) return today

        val isBeforeFiveAm = now.hour < 5
        val isWithinTwoHoursAndBeforeFourAm =
            nowMillis <= expectedOutMillis + GRACE_AFTER_EXPECTED_OUT_MS && now.hour < 4
        return if (isBeforeFiveAm || isWithinTwoHoursAndBeforeFourAm) yesterday else today
    }

    fun combineDateAndTime(
        date: LocalDate,
        time: LocalTime,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long = date.atTime(time).atZone(zoneId).toInstant().toEpochMilli()

    fun combineClockOutMillis(
        date: LocalDate,
        clockInMillis: Long,
        clockOutTime: LocalTime,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val clockInTime = Instant.ofEpochMilli(clockInMillis).atZone(zoneId).toLocalTime()
        val clockOutDate = if (clockOutTime.isBefore(clockInTime)) date.plusDays(1) else date
        return combineDateAndTime(clockOutDate, clockOutTime, zoneId)
    }

    fun formatTime(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        TIME_FORMATTER.format(Instant.ofEpochMilli(millis).atZone(zoneId))

    fun formatClockOutWithDayOffset(
        baseDateStr: String,
        outMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val baseDate = LocalDate.parse(baseDateStr)
        val outDate = Instant.ofEpochMilli(outMillis).atZone(zoneId).toLocalDate()
        val time = formatTime(outMillis, zoneId)
        return if (outDate.isAfter(baseDate)) "次日 $time" else time
    }

    fun formatDuration(startMillis: Long, endMillis: Long): String {
        if (endMillis < startMillis) return "0h 00m"
        val totalMinutes = (endMillis - startMillis) / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return String.format(Locale.ROOT, "%dh %02dm", hours, minutes)
    }

    fun formatDateWithWeekday(date: LocalDate): String =
        "${date.monthValue}月${date.dayOfMonth}日 ${shortWeekdayLabel(date.dayOfWeek)}"

    fun shortWeekdayLabel(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
        else -> throw IllegalArgumentException("Unknown day of week: $dayOfWeek")
    }
}
