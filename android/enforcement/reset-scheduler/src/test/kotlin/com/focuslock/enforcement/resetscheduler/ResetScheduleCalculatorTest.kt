package com.focuslock.enforcement.resetscheduler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ResetScheduleCalculatorTest {

    @Test
    fun `detects crossed daily reset boundary and preserves same day before boundary`() {
        val zone = ZoneId.of("UTC")
        val beforeMidnight = ZonedDateTime.of(2026, 12, 7, 23, 50, 0, 0, zone).toInstant().toEpochMilli()
        val sameDay = ResetScheduleCalculator.evaluate(
            nowEpochMs = beforeMidnight,
            resetHour = 0,
            resetMinute = 0,
            lastResetDayKey = "2026-12-07",
            zoneId = zone
        )
        assertFalse(sameDay.resetRequired)
        assertEquals("2026-12-07", sameDay.currentDayKey)

        val afterMidnight = ZonedDateTime.of(2026, 12, 8, 0, 5, 0, 0, zone).toInstant().toEpochMilli()
        val crossed = ResetScheduleCalculator.evaluate(
            nowEpochMs = afterMidnight,
            resetHour = 0,
            resetMinute = 0,
            lastResetDayKey = "2026-12-07",
            zoneId = zone
        )
        assertTrue(crossed.resetRequired)
        assertEquals("2026-12-08", crossed.currentDayKey)
    }

    @Test
    fun `custom 04_30 AM reset boundary handles DST fall-back transition`() {
        val zone = ZoneId.of("America/New_York")
        // 2026-11-01 is US DST fall-back day (02:00 repeated)
        val beforeReset = ZonedDateTime.of(2026, 11, 1, 3, 45, 0, 0, zone).toInstant().toEpochMilli()
        val beforeDecision = ResetScheduleCalculator.evaluate(
            nowEpochMs = beforeReset,
            resetHour = 4,
            resetMinute = 30,
            lastResetDayKey = "2026-10-31",
            zoneId = zone
        )
        assertFalse(beforeDecision.resetRequired)
        assertEquals("2026-10-31", beforeDecision.currentDayKey)

        val afterReset = ZonedDateTime.of(2026, 11, 1, 4, 35, 0, 0, zone).toInstant().toEpochMilli()
        val afterDecision = ResetScheduleCalculator.evaluate(
            nowEpochMs = afterReset,
            resetHour = 4,
            resetMinute = 30,
            lastResetDayKey = "2026-10-31",
            zoneId = zone
        )
        assertTrue(afterDecision.resetRequired)
        assertEquals("2026-11-01", afterDecision.currentDayKey)
    }
}
