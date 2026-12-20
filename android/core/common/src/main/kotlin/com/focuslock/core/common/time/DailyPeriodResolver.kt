package com.focuslock.core.common.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

data class DailyPeriodWindow(
    val dayKey: String,
    val periodStart: ZonedDateTime,
    val nextReset: ZonedDateTime
) {
    val periodStartEpochMs: Long get() = periodStart.toInstant().toEpochMilli()
    val nextResetEpochMs: Long get() = nextReset.toInstant().toEpochMilli()
}

/**
 * Computes well-defined daily allowance periods anchored to the user's configured
 * reset time and local [ZoneId]. Handles midnight wraparound, timezone changes,
 * and DST transitions using java.time ZonedDateTime rules.
 */
object DailyPeriodResolver {

    private val dayKeyFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun resolveWindow(
        now: Instant,
        resetHour: Int,
        resetMinute: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DailyPeriodWindow {
        require(resetHour in 0..23) { "resetHour must be in 0..23, got $resetHour" }
        require(resetMinute in 0..59) { "resetMinute must be in 0..59, got $resetMinute" }

        val zonedNow = now.atZone(zoneId)
        val resetLocalTime = LocalTime.of(resetHour, resetMinute)
        val todayReset = ZonedDateTime.of(zonedNow.toLocalDate(), resetLocalTime, zoneId)

        val periodStart = if (!zonedNow.isBefore(todayReset)) {
            todayReset
        } else {
            ZonedDateTime.of(zonedNow.toLocalDate().minusDays(1), resetLocalTime, zoneId)
        }

        val nextResetDate = periodStart.toLocalDate().plusDays(1)
        val nextReset = ZonedDateTime.of(nextResetDate, resetLocalTime, zoneId)
        val key = periodStart.toLocalDate().format(dayKeyFormatter)

        return DailyPeriodWindow(
            dayKey = key,
            periodStart = periodStart,
            nextReset = nextReset
        )
    }

    fun recentDayKeys(
        now: Instant,
        resetHour: Int,
        resetMinute: Int,
        days: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<String> {
        require(days > 0) { "days must be > 0" }
        val currentWindow = resolveWindow(now, resetHour, resetMinute, zoneId)
        val startDate = LocalDate.parse(currentWindow.dayKey, dayKeyFormatter)
        return (days - 1 downTo 0).map { offset ->
            startDate.minusDays(offset.toLong()).format(dayKeyFormatter)
        }
    }
}
