package com.focuslock.enforcement.restrictionengine

import com.focuslock.core.common.model.FocusSessionStatus
import com.focuslock.core.common.model.LockScreenReason
import com.focuslock.core.common.model.PermissionGrantState
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.common.model.RestrictionEngineState
import com.focuslock.core.common.model.WeekdayMask

data class AllowanceEvaluationInput(
    val packageName: String,
    val isSelected: Boolean,
    val isInstalled: Boolean,
    val dailyAllowanceMinutes: Int,
    val consumedSeconds: Long,
    val isPaused: Boolean,
    val autoRestrict: Boolean,
    val activeDaysMask: Int,
    val currentDayOfWeekValue: Int,
    val isLockedByFocusSession: Boolean,
    val permissions: PermissionOverview,
    val isAccessibilityServiceBound: Boolean,
    val hasRecoveryAnomaly: Boolean = false,
    val previousState: RestrictionEngineState? = null,
    val lastRestrictionFailed: Boolean = false,
    val isMonitorServiceRunning: Boolean = false
)

data class RestrictionEvaluationOutput(
    val state: RestrictionEngineState,
    val lockReason: LockScreenReason?,
    val remainingSeconds: Long,
    val shouldBlockForeground: Boolean
)

/**
 * Pure, deterministic 8-state restriction state machine (Specification Section 7.3).
 *
 * Invariant: [RestrictionEngineState.RESTRICTION_ACTIVE] is emitted ONLY when
 * both [PermissionOverview.canEnforceForegroundLock] and [isAccessibilityServiceBound] are true.
 */
object RestrictionStateMachine {

    fun evaluate(input: AllowanceEvaluationInput): RestrictionEvaluationOutput {
        val totalAllowanceSeconds = (input.dailyAllowanceMinutes.coerceAtLeast(0)) * 60L
        val remainingSeconds = (totalAllowanceSeconds - input.consumedSeconds.coerceAtLeast(0L)).coerceAtLeast(0L)

        if (input.hasRecoveryAnomaly) {
            return RestrictionEvaluationOutput(
                state = RestrictionEngineState.RECOVERY_REQUIRED,
                lockReason = LockScreenReason.RECOVERY_REQUIRED,
                remainingSeconds = remainingSeconds,
                shouldBlockForeground = false
            )
        }

        if (!input.isSelected || !input.isInstalled) {
            return RestrictionEvaluationOutput(
                state = RestrictionEngineState.NOT_CONFIGURED,
                lockReason = null,
                remainingSeconds = remainingSeconds,
                shouldBlockForeground = false
            )
        }

        val isDayActive = WeekdayMask(input.activeDaysMask).isDayActive(input.currentDayOfWeekValue)
        val isFocusRestricting = input.isLockedByFocusSession

        if (!isFocusRestricting && (input.isPaused || !isDayActive)) {
            return RestrictionEvaluationOutput(
                state = RestrictionEngineState.NOT_CONFIGURED,
                lockReason = null,
                remainingSeconds = remainingSeconds,
                shouldBlockForeground = false
            )
        }

        if (!isFocusRestricting && !input.permissions.canMonitorUsage) {
            return RestrictionEvaluationOutput(
                state = RestrictionEngineState.PERMISSION_REQUIRED,
                lockReason = LockScreenReason.PERMISSION_REVOKED,
                remainingSeconds = remainingSeconds,
                shouldBlockForeground = false
            )
        }

        val limitExhausted = !input.isPaused && isDayActive && totalAllowanceSeconds > 0L && remainingSeconds == 0L
        val restrictionTriggerActive = isFocusRestricting || limitExhausted

        if (!restrictionTriggerActive) {
            return RestrictionEvaluationOutput(
                state = RestrictionEngineState.MONITORING,
                lockReason = null,
                remainingSeconds = remainingSeconds,
                shouldBlockForeground = false
            )
        }

        if (!isFocusRestricting && !input.autoRestrict) {
            return RestrictionEvaluationOutput(
                state = RestrictionEngineState.LIMIT_REACHED,
                lockReason = LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED,
                remainingSeconds = 0L,
                shouldBlockForeground = false
            )
        }

        val reason = if (isFocusRestricting) {
            LockScreenReason.FOCUS_SESSION_ACTIVE
        } else {
            LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED
        }

        if (input.lastRestrictionFailed) {
            return RestrictionEvaluationOutput(
                state = RestrictionEngineState.RESTRICTION_FAILED,
                lockReason = LockScreenReason.RESTRICTION_REQUEST_FAILED,
                remainingSeconds = remainingSeconds,
                shouldBlockForeground = false
            )
        }

        // Honest enforcement verification: cannot report RESTRICTION_ACTIVE without a verified active guard
        if (!input.permissions.canEnforceForegroundLock) {
            return RestrictionEvaluationOutput(
                state = RestrictionEngineState.PERMISSION_REQUIRED,
                lockReason = LockScreenReason.PERMISSION_REVOKED,
                remainingSeconds = remainingSeconds,
                shouldBlockForeground = false
            )
        }

        val hasVerifiedOverlayGuard =
            input.permissions.displayOverApps == PermissionGrantState.GRANTED && input.isMonitorServiceRunning
        val hasVerifiedAccessibilityGuard =
            input.permissions.accessibilityService == PermissionGrantState.GRANTED && input.isAccessibilityServiceBound

        if (!hasVerifiedOverlayGuard && !hasVerifiedAccessibilityGuard) {
            return RestrictionEvaluationOutput(
                state = RestrictionEngineState.RESTRICTION_REQUESTED,
                lockReason = LockScreenReason.RESTRICTION_NOT_CONFIRMED,
                remainingSeconds = remainingSeconds,
                shouldBlockForeground = false
            )
        }

        return RestrictionEvaluationOutput(
            state = RestrictionEngineState.RESTRICTION_ACTIVE,
            lockReason = reason,
            remainingSeconds = remainingSeconds,
            shouldBlockForeground = true
        )
    }
}

data class FocusSessionProgress(
    val sessionId: String,
    val label: String,
    val status: FocusSessionStatus,
    val targetDurationSeconds: Long,
    val elapsedSeconds: Long,
    val remainingSeconds: Long,
    val selectedPackages: Set<String>
) {
    val progressFraction: Float
        get() = if (targetDurationSeconds <= 0L) 0f
        else (elapsedSeconds.toFloat() / targetDurationSeconds.toFloat()).coerceIn(0f, 1f)
}

/**
 * Computes focus session remaining time strictly from persisted wall-clock timestamps
 * so app or device restarts recover accurately without drifting or altering daily allowances.
 */
object FocusSessionCalculator {

    fun computeProgress(
        sessionId: String,
        label: String,
        status: FocusSessionStatus,
        targetDurationSeconds: Long,
        startedAtEpochMs: Long,
        pausedAtEpochMs: Long?,
        accumulatedPausedSeconds: Long,
        selectedPackagesCsv: String,
        nowEpochMs: Long
    ): FocusSessionProgress {
        val packages = selectedPackagesCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        val referenceEndMs = when (status) {
            FocusSessionStatus.PAUSED,
            FocusSessionStatus.INTERRUPTED -> pausedAtEpochMs ?: nowEpochMs
            FocusSessionStatus.COMPLETED -> startedAtEpochMs + (targetDurationSeconds + accumulatedPausedSeconds) * 1000L
            FocusSessionStatus.CANCELLED,
            FocusSessionStatus.IDLE -> startedAtEpochMs
            FocusSessionStatus.RUNNING -> nowEpochMs
        }

        val wallElapsedSeconds = ((referenceEndMs - startedAtEpochMs) / 1000L) - accumulatedPausedSeconds
        val safeElapsed = wallElapsedSeconds.coerceIn(0L, targetDurationSeconds)
        val remaining = (targetDurationSeconds - safeElapsed).coerceAtLeast(0L)
        val resolvedStatus = if (status == FocusSessionStatus.RUNNING && remaining == 0L) {
            FocusSessionStatus.COMPLETED
        } else {
            status
        }

        return FocusSessionProgress(
            sessionId = sessionId,
            label = label,
            status = resolvedStatus,
            targetDurationSeconds = targetDurationSeconds,
            elapsedSeconds = safeElapsed,
            remainingSeconds = remaining,
            selectedPackages = packages
        )
    }
}
