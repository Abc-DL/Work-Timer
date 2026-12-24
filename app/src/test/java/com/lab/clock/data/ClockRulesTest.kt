package com.lab.clock.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ClockRulesTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val date: LocalDate = LocalDate.of(2026, 12, 24)

    private fun at(targetDate: LocalDate, time: LocalTime): Long =
        ClockRules.combineDateAndTime(targetDate, time, zone)

    @Test
    fun requiredHoursAndExpectedClockOut_useThirteenHoursNormallyAndTwelveOnReducedDays() {
        val clockIn = at(date, LocalTime.of(9, 0))

        assertEquals(13, ClockRules.requiredHours(isTwelveHour = false))
        assertEquals(12, ClockRules.requiredHours(isTwelveHour = true))
        assertEquals(13 * HOUR_MS, ClockRules.requiredDurationMillis(isTwelveHour = false))
        assertEquals(12 * HOUR_MS, ClockRules.requiredDurationMillis(isTwelveHour = true))

        assertEquals(at(date, LocalTime.of(22, 0)), ClockRules.expectedClockOutMillis(clockIn, false))
        assertEquals(at(date, LocalTime.of(21, 0)), ClockRules.expectedClockOutMillis(clockIn, true))
        assertEquals(clockIn + 13 * HOUR_MS, ClockRules.expectedClockOutMillis(clockIn, false))
        assertEquals(clockIn + 12 * HOUR_MS, ClockRules.expectedClockOutMillis(clockIn, true))
    }

    @Test
    fun effectiveClockOut_fallsBackToExpectedWhenActualClockOutIsMissing() {
        val clockIn = at(date, LocalTime.of(9, 0))
        val standardRecord = AttendanceRecord(
            date = date.toString(),
            clockInMillis = clockIn,
            isTwelveHour = false
        )
        val reducedRecord = standardRecord.copy(isTwelveHour = true)

        assertFalse(ClockRules.isActualClockOutRecorded(standardRecord))
        assertEquals(clockIn + 13 * HOUR_MS, ClockRules.effectiveClockOutMillis(standardRecord))
        assertEquals(clockIn + 12 * HOUR_MS, ClockRules.effectiveClockOutMillis(reducedRecord))

        val actualOut = at(date, LocalTime.of(20, 30))
        val closedRecord = standardRecord.copy(actualClockOutMillis = actualOut)
        assertTrue(ClockRules.isActualClockOutRecorded(closedRecord))
        assertEquals(actualOut, ClockRules.effectiveClockOutMillis(closedRecord))

        assertNull(ClockRules.effectiveClockOutMillis(AttendanceRecord(date.toString())))
        assertNull(
            ClockRules.effectiveClockOutMillis(
                AttendanceRecord(date.toString(), actualClockOutMillis = actualOut)
            )
        )
        assertFalse(
            ClockRules.isActualClockOutRecorded(
                AttendanceRecord(date.toString(), actualClockOutMillis = actualOut)
            )
        )
    }

    @Test
    fun weekBoundsAndWeekDates_runFromMondayThroughSunday() {
        val monday = LocalDate.of(2026, 12, 21)
        val sunday = LocalDate.of(2026, 12, 27)
        val thursday = LocalDate.of(2026, 12, 24)

        assertEquals(monday to sunday, ClockRules.weekBounds(thursday))
        assertEquals(monday to sunday, ClockRules.weekBounds(monday))
        assertEquals(monday to sunday, ClockRules.weekBounds(sunday))

        val dates = ClockRules.weekDates(thursday)
        assertEquals(7, dates.size)
        assertEquals(monday, dates.first())
        assertEquals(sunday, dates.last())
        assertEquals(
            listOf(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
                DayOfWeek.SATURDAY,
                DayOfWeek.SUNDAY
            ),
            dates.map { it.dayOfWeek }
        )

        val newYear = LocalDate.of(2026, 1, 1)
        assertEquals(
            LocalDate.of(2025, 12, 29) to LocalDate.of(2026, 1, 4),
            ClockRules.weekBounds(newYear)
        )
        assertEquals(newYear, ClockRules.weekDates(newYear)[3])
    }

    @Test
    fun resolveWidgetTargetDate_usesYesterdayForAnOpenCrossMidnightShiftInEarlyMorning() {
        val yesterday = date.minusDays(1)
        val openNightShift = AttendanceRecord(
            date = yesterday.toString(),
            clockInMillis = at(yesterday, LocalTime.of(18, 0)),
            isTwelveHour = false
        )
        val expectedOut = ClockRules.expectedClockOutMillis(
            openNightShift.clockInMillis!!,
            isTwelveHour = false
        )
        assertEquals(at(date, LocalTime.of(7, 0)), expectedOut)

        assertEquals(
            yesterday,
            ClockRules.resolveWidgetTargetDate(
                nowMillis = at(date, LocalTime.of(2, 0)),
                todayRecord = null,
                yesterdayRecord = openNightShift,
                zoneId = zone
            )
        )
        assertEquals(
            yesterday,
            ClockRules.resolveWidgetTargetDate(
                nowMillis = at(date, LocalTime.of(4, 59)),
                todayRecord = null,
                yesterdayRecord = openNightShift,
                zoneId = zone
            )
        )
        assertEquals(
            date,
            ClockRules.resolveWidgetTargetDate(
                nowMillis = at(date, LocalTime.of(5, 0)),
                todayRecord = null,
                yesterdayRecord = openNightShift,
                zoneId = zone
            )
        )

        val todayPlaceholder = AttendanceRecord(date = date.toString(), isTwelveHour = true)
        assertEquals(
            yesterday,
            ClockRules.resolveWidgetTargetDate(
                nowMillis = at(date, LocalTime.of(2, 0)),
                todayRecord = todayPlaceholder,
                yesterdayRecord = openNightShift,
                zoneId = zone
            )
        )
    }

    @Test
    fun resolveWidgetTargetDate_handlesTwelveHourClosedYesterdayAndAlreadyClockedInToday() {
        val yesterday = date.minusDays(1)
        val openTwelveHourShift = AttendanceRecord(
            date = yesterday.toString(),
            clockInMillis = at(yesterday, LocalTime.of(20, 0)),
            isTwelveHour = true
        )
        assertEquals(
            at(date, LocalTime.of(8, 0)),
            ClockRules.expectedClockOutMillis(openTwelveHourShift.clockInMillis!!, true)
        )
        assertEquals(
            yesterday,
            ClockRules.resolveWidgetTargetDate(
                nowMillis = at(date, LocalTime.of(1, 0)),
                todayRecord = null,
                yesterdayRecord = openTwelveHourShift,
                zoneId = zone
            )
        )

        val completedYesterday = openTwelveHourShift.copy(
            actualClockOutMillis = at(date, LocalTime.of(1, 30))
        )
        assertEquals(
            date,
            ClockRules.resolveWidgetTargetDate(
                nowMillis = at(date, LocalTime.of(2, 0)),
                todayRecord = null,
                yesterdayRecord = completedYesterday,
                zoneId = zone
            )
        )

        val clockedInToday = AttendanceRecord(
            date = date.toString(),
            clockInMillis = at(date, LocalTime.of(1, 45))
        )
        assertEquals(
            date,
            ClockRules.resolveWidgetTargetDate(
                nowMillis = at(date, LocalTime.of(2, 0)),
                todayRecord = clockedInToday,
                yesterdayRecord = openTwelveHourShift,
                zoneId = zone
            )
        )

        val openDayShift = AttendanceRecord(
            date = yesterday.toString(),
            clockInMillis = at(yesterday, LocalTime.of(8, 0))
        )
        assertEquals(
            date,
            ClockRules.resolveWidgetTargetDate(
                nowMillis = at(date, LocalTime.of(2, 0)),
                todayRecord = null,
                yesterdayRecord = openDayShift,
                zoneId = zone
            )
        )
    }

    @Test
    fun combineClockOutMillis_rollsToNextDayWhenTimeIsEarlierThanClockInTime() {
        val clockIn = at(date, LocalTime.of(18, 0))

        assertEquals(
            at(date, LocalTime.of(22, 30)),
            ClockRules.combineClockOutMillis(date, clockIn, LocalTime.of(22, 30), zone)
        )
        assertEquals(
            clockIn,
            ClockRules.combineClockOutMillis(date, clockIn, LocalTime.of(18, 0), zone)
        )
        assertEquals(
            at(date.plusDays(1), LocalTime.of(6, 15)),
            ClockRules.combineClockOutMillis(date, clockIn, LocalTime.of(6, 15), zone)
        )
    }

    @Test
    fun formatClockOutWithDayOffset_marksCrossDayClockOutAsNextDay() {
        val baseDateStr = date.toString()
        val sameDayOut = at(date, LocalTime.of(22, 0))
        val crossDayExpectedOut = ClockRules.expectedClockOutMillis(
            at(date, LocalTime.of(18, 0)),
            isTwelveHour = false
        )

        assertEquals(
            "22:00",
            ClockRules.formatClockOutWithDayOffset(baseDateStr, sameDayOut, zone)
        )
        assertEquals(
            "次日 07:00",
            ClockRules.formatClockOutWithDayOffset(baseDateStr, crossDayExpectedOut, zone)
        )
        assertEquals(
            "次日 01:05",
            ClockRules.formatClockOutWithDayOffset(
                baseDateStr,
                at(date.plusDays(1), LocalTime.of(1, 5)),
                zone
            )
        )
        assertEquals("07:00", ClockRules.formatTime(crossDayExpectedOut, zone))
    }

    @Test
    fun durationAndDateFormatting_followDisplayContract() {
        val start = at(date, LocalTime.of(8, 30))

        assertEquals("13h 00m", ClockRules.formatDuration(start, start + 13 * HOUR_MS))
        assertEquals(
            "12h 05m",
            ClockRules.formatDuration(start, start + 12 * HOUR_MS + 5 * MINUTE_MS)
        )
        assertEquals("0h 00m", ClockRules.formatDuration(start, start - 1))
        assertEquals("12月24日 周四", ClockRules.formatDateWithWeekday(date))
        assertEquals("周一", ClockRules.shortWeekdayLabel(DayOfWeek.MONDAY))
        assertEquals("周日", ClockRules.shortWeekdayLabel(DayOfWeek.SUNDAY))
    }

    private companion object {
        const val MINUTE_MS = 60L * 1000L
        const val HOUR_MS = 60L * MINUTE_MS
    }
}
