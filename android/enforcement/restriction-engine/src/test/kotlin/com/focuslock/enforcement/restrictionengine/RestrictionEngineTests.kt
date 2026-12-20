package com.focuslock.enforcement.restrictionengine

import com.focuslock.core.common.model.FocusSessionStatus
import com.focuslock.core.common.model.LockScreenReason
import com.focuslock.core.common.model.PermissionGrantState
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.common.model.RestrictionEngineState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestrictionEngineTests {

    private val grantedPermissions = PermissionOverview(
        usageAccess = PermissionGrantState.GRANTED,
        accessibilityService = PermissionGrantState.GRANTED,
        notifications = PermissionGrantState.GRANTED,
        checkedAtEpochMs = 1_000L
    )

    @Test
    fun `instagram 10m allowance tracks 6m used and 4m remaining before restriction`() {
        val output = RestrictionStateMachine.evaluate(
            AllowanceEvaluationInput(
                packageName = "com.instagram.android",
                isSelected = true,
                isInstalled = true,
                dailyAllowanceMinutes = 10,
                consumedSeconds = 360L,
                isPaused = false,
                autoRestrict = true,
                activeDaysMask = 127,
                currentDayOfWeekValue = 1,
                isLockedByFocusSession = false,
                permissions = grantedPermissions,
                isAccessibilityServiceBound = true
            )
        )

        assertEquals(RestrictionEngineState.MONITORING, output.state)
        assertEquals(240L, output.remainingSeconds)
        assertFalse(output.shouldBlockForeground)
    }

    @Test
    fun `exhausted allowance transitions to RESTRICTION_ACTIVE only when accessibility service is bound`() {
        val activeOutput = RestrictionStateMachine.evaluate(
            AllowanceEvaluationInput(
                packageName = "com.instagram.android",
                isSelected = true,
                isInstalled = true,
                dailyAllowanceMinutes = 10,
                consumedSeconds = 600L,
                isPaused = false,
                autoRestrict = true,
                activeDaysMask = 127,
                currentDayOfWeekValue = 1,
                isLockedByFocusSession = false,
                permissions = grantedPermissions,
                isAccessibilityServiceBound = true
            )
        )
        assertEquals(RestrictionEngineState.RESTRICTION_ACTIVE, activeOutput.state)
        assertEquals(LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED, activeOutput.lockReason)
        assertTrue(activeOutput.shouldBlockForeground)

        // Never fake RESTRICTION_ACTIVE if service is not bound!
        val unconfirmedOutput = RestrictionStateMachine.evaluate(
            AllowanceEvaluationInput(
                packageName = "com.instagram.android",
                isSelected = true,
                isInstalled = true,
                dailyAllowanceMinutes = 10,
                consumedSeconds = 600L,
                isPaused = false,
                autoRestrict = true,
                activeDaysMask = 127,
                currentDayOfWeekValue = 1,
                isLockedByFocusSession = false,
                permissions = grantedPermissions,
                isAccessibilityServiceBound = false
            )
        )
        assertEquals(RestrictionEngineState.RESTRICTION_REQUESTED, unconfirmedOutput.state)
        assertEquals(LockScreenReason.RESTRICTION_NOT_CONFIRMED, unconfirmedOutput.lockReason)
        assertFalse(unconfirmedOutput.shouldBlockForeground)
    }

    @Test
    fun `revoked usage access transitions honestly to PERMISSION_REQUIRED`() {
        val revokedPerms = grantedPermissions.copy(usageAccess = PermissionGrantState.NOT_GRANTED)
        val output = RestrictionStateMachine.evaluate(
            AllowanceEvaluationInput(
                packageName = "com.instagram.android",
                isSelected = true,
                isInstalled = true,
                dailyAllowanceMinutes = 10,
                consumedSeconds = 0L,
                isPaused = false,
                autoRestrict = true,
                activeDaysMask = 127,
                currentDayOfWeekValue = 1,
                isLockedByFocusSession = false,
                permissions = revokedPerms,
                isAccessibilityServiceBound = true
            )
        )
        assertEquals(RestrictionEngineState.PERMISSION_REQUIRED, output.state)
        assertEquals(LockScreenReason.PERMISSION_REVOKED, output.lockReason)
        assertFalse(output.shouldBlockForeground)
    }

    @Test
    fun `focus session calculator recovers elapsed wall clock across restarts and completes cleanly`() {
        val startMs = 1_000_000L
        val runningProgress = FocusSessionCalculator.computeProgress(
            sessionId = "s1",
            label = "25m Focus",
            status = FocusSessionStatus.RUNNING,
            targetDurationSeconds = 1500L,
            startedAtEpochMs = startMs,
            pausedAtEpochMs = null,
            accumulatedPausedSeconds = 100L,
            selectedPackagesCsv = "com.instagram.android,com.google.android.youtube",
            nowEpochMs = startMs + 700_000L
        )
        assertEquals(600L, runningProgress.elapsedSeconds)
        assertEquals(900L, runningProgress.remainingSeconds)
        assertEquals(FocusSessionStatus.RUNNING, runningProgress.status)

        val completedProgress = FocusSessionCalculator.computeProgress(
            sessionId = "s1",
            label = "25m Focus",
            status = FocusSessionStatus.RUNNING,
            targetDurationSeconds = 1500L,
            startedAtEpochMs = startMs,
            pausedAtEpochMs = null,
            accumulatedPausedSeconds = 0L,
            selectedPackagesCsv = "com.instagram.android",
            nowEpochMs = startMs + 1_600_000L
        )
        assertEquals(0L, completedProgress.remainingSeconds)
        assertEquals(FocusSessionStatus.COMPLETED, completedProgress.status)
    }

    @Test
    fun `payment-safe overlay guard activates RESTRICTION_ACTIVE only when monitor service is running`() {
        val overlayOnlyPerms = PermissionOverview(
            usageAccess = PermissionGrantState.GRANTED,
            accessibilityService = PermissionGrantState.NOT_GRANTED,
            notifications = PermissionGrantState.GRANTED,
            checkedAtEpochMs = 1_000L,
            displayOverApps = PermissionGrantState.GRANTED
        )

        val unconfirmed = RestrictionStateMachine.evaluate(
            AllowanceEvaluationInput(
                packageName = "com.instagram.android",
                isSelected = true,
                isInstalled = true,
                dailyAllowanceMinutes = 10,
                consumedSeconds = 600L,
                isPaused = false,
                autoRestrict = true,
                activeDaysMask = 127,
                currentDayOfWeekValue = 1,
                isLockedByFocusSession = false,
                permissions = overlayOnlyPerms,
                isAccessibilityServiceBound = false,
                isMonitorServiceRunning = false
            )
        )
        assertEquals(RestrictionEngineState.RESTRICTION_REQUESTED, unconfirmed.state)
        assertFalse(unconfirmed.shouldBlockForeground)

        val active = RestrictionStateMachine.evaluate(
            AllowanceEvaluationInput(
                packageName = "com.instagram.android",
                isSelected = true,
                isInstalled = true,
                dailyAllowanceMinutes = 10,
                consumedSeconds = 600L,
                isPaused = false,
                autoRestrict = true,
                activeDaysMask = 127,
                currentDayOfWeekValue = 1,
                isLockedByFocusSession = false,
                permissions = overlayOnlyPerms,
                isAccessibilityServiceBound = false,
                isMonitorServiceRunning = true
            )
        )
        assertEquals(RestrictionEngineState.RESTRICTION_ACTIVE, active.state)
        assertTrue(active.shouldBlockForeground)
    }
}
