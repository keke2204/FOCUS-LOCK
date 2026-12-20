package com.focuslock.enforcement.resetscheduler

import com.focuslock.core.common.time.DailyPeriodResolver
import java.time.Instant
import java.time.ZoneId

data class ResetReconciliationDecision(
    val resetRequired: Boolean,
    val currentDayKey: String,
    val nextResetEpochMs: Long,
    val delayUntilNextResetMs: Long
)

object ResetScheduleCalculator {

    fun evaluate(
        nowEpochMs: Long,
        resetHour: Int,
        resetMinute: Int,
        lastResetDayKey: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ResetReconciliationDecision {
        val window = DailyPeriodResolver.resolveWindow(
            now = Instant.ofEpochMilli(nowEpochMs),
            resetHour = resetHour,
            resetMinute = resetMinute,
            zoneId = zoneId
        )
        val resetRequired = lastResetDayKey.isNotBlank() && window.dayKey != lastResetDayKey
        val delayMs = (window.nextResetEpochMs - nowEpochMs).coerceAtLeast(60_000L)
        return ResetReconciliationDecision(
            resetRequired = resetRequired,
            currentDayKey = window.dayKey,
            nextResetEpochMs = window.nextResetEpochMs,
            delayUntilNextResetMs = delayMs
        )
    }
}
