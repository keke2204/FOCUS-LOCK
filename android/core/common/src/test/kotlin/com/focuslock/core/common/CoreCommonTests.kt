package com.focuslock.core.common

import com.focuslock.core.common.format.DurationFormatter
import com.focuslock.core.common.time.DailyPeriodResolver
import com.focuslock.core.common.validation.InputValidator
import com.focuslock.core.common.validation.ValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class CoreCommonTests {

    @Test
    fun `daily period resolver anchors to configured reset time across midnight`() {
        val zone = ZoneId.of("America/New_York")
        // Reset at 04:00 AM; current time is 02:30 AM on Dec 8 -> still belongs to Dec 7 period
        val now = ZonedDateTime.of(2026, 12, 8, 2, 30, 0, 0, zone).toInstant()
        val window = DailyPeriodResolver.resolveWindow(now, resetHour = 4, resetMinute = 0, zoneId = zone)

        assertEquals("2026-12-07", window.dayKey)
        assertEquals(
            ZonedDateTime.of(2026, 12, 8, 4, 0, 0, 0, zone).toInstant().toEpochMilli(),
            window.nextResetEpochMs
        )
    }

    @Test
    fun `daily period resolver handles DST spring forward transition cleanly`() {
        val zone = ZoneId.of("America/New_York")
        // 2026-03-08 is US DST spring forward (02:00 -> 03:00)
        val beforeReset = ZonedDateTime.of(2026, 3, 8, 1, 30, 0, 0, zone).toInstant()
        val window = DailyPeriodResolver.resolveWindow(beforeReset, resetHour = 3, resetMinute = 0, zoneId = zone)
        assertEquals("2026-03-07", window.dayKey)
        assertEquals(3, window.nextReset.hour)
    }

    @Test
    fun `daily period resolver adapts to timezone change`() {
        val instant = Instant.parse("2026-12-07T20:00:00Z")
        val utcWindow = DailyPeriodResolver.resolveWindow(instant, 0, 0, ZoneId.of("UTC"))
        val istWindow = DailyPeriodResolver.resolveWindow(instant, 0, 0, ZoneId.of("Asia/Kolkata"))
        // 20:00 UTC is 01:30+1 in IST (Dec 8)
        assertEquals("2026-12-07", utcWindow.dayKey)
        assertEquals("2026-12-08", istWindow.dayKey)
    }

    @Test
    fun `input validator enforces safe bounds for allowances, focus, reset, and packages`() {
        assertTrue(InputValidator.validateAllowanceMinutes(10) is ValidationResult.Valid)
        assertTrue(InputValidator.validateAllowanceMinutes(0) is ValidationResult.Invalid)
        assertTrue(InputValidator.validateAllowanceMinutes(1441) is ValidationResult.Invalid)

        assertTrue(InputValidator.validateFocusMinutes(25) is ValidationResult.Valid)
        assertTrue(InputValidator.validateFocusMinutes(0) is ValidationResult.Invalid)
        assertTrue(InputValidator.validateFocusMinutes(481) is ValidationResult.Invalid)

        assertTrue(InputValidator.validateResetTime(23, 59) is ValidationResult.Valid)
        assertTrue(InputValidator.validateResetTime(24, 0) is ValidationResult.Invalid)
        assertTrue(InputValidator.validateActiveDaysMask(0) is ValidationResult.Invalid)
        assertTrue(InputValidator.validatePackageName("com.instagram.android") is ValidationResult.Valid)
        assertTrue(InputValidator.validatePackageName("bad") is ValidationResult.Invalid)
        assertTrue(InputValidator.validateRecoveryPasscode("1234") is ValidationResult.Valid)
        assertTrue(InputValidator.validateRecoveryPasscode("123") is ValidationResult.Invalid)
        assertTrue(InputValidator.validateRecoveryPasscode("abcd") is ValidationResult.Invalid)
    }

    @Test
    fun `weekday mask evaluates Monday to Sunday bits accurately`() {
        val weekdays = com.focuslock.core.common.model.WeekdayMask(com.focuslock.core.common.model.WeekdayMask.WEEKDAYS)
        assertTrue(weekdays.isDayActive(1))
        assertTrue(weekdays.isDayActive(5))
        assertTrue(!weekdays.isDayActive(6))
        assertTrue(!weekdays.isDayActive(7))
    }

    @Test
    fun `duration formatter formats timers and reset strings accurately`() {
        assertEquals("10:00", DurationFormatter.formatTimerMmSs(600))
        assertEquals("01:05:09", DurationFormatter.formatTimerMmSs(3909))
        assertEquals("12:00 AM", DurationFormatter.formatResetTime(0, 0))
        assertEquals("11:30 PM", DurationFormatter.formatResetTime(23, 30))
        assertEquals("1h 25m", DurationFormatter.formatMinutes(85))
    }
}
