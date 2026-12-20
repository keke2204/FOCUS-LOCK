package com.focuslock.core.common.model

import kotlinx.serialization.Serializable

/**
 * Explicit 8-state restriction engine model (Specification Section 7.3).
 *
 * A requested restriction must never be promoted to [RESTRICTION_ACTIVE]
 * unless the platform enforcement mechanism is verifiably enabled and running.
 */
@Serializable
enum class RestrictionEngineState {
    NOT_CONFIGURED,
    MONITORING,
    LIMIT_REACHED,
    RESTRICTION_REQUESTED,
    RESTRICTION_ACTIVE,
    RESTRICTION_FAILED,
    PERMISSION_REQUIRED,
    RECOVERY_REQUIRED
}

/**
 * Distinct restriction screen presentation states (Specification Section 06, Screen 05).
 */
@Serializable
enum class LockScreenReason {
    DAILY_ALLOWANCE_EXHAUSTED,
    FOCUS_SESSION_ACTIVE,
    PERMISSION_REVOKED,
    MONITORING_UNAVAILABLE,
    RESTRICTION_NOT_CONFIRMED,
    RESTRICTION_REQUEST_FAILED,
    RECOVERY_REQUIRED
}

@Serializable
enum class FocusSessionStatus {
    IDLE,
    RUNNING,
    PAUSED,
    INTERRUPTED,
    COMPLETED,
    CANCELLED
}

@Serializable
enum class PermissionType {
    USAGE_ACCESS,
    DISPLAY_OVER_APPS,
    ACCESSIBILITY_SERVICE,
    POST_NOTIFICATIONS
}

@Serializable
enum class PermissionGrantState {
    GRANTED,
    NOT_GRANTED,
    REVOKED,
    RESTRICTED_BY_OS,
    UNAVAILABLE
}

@Serializable
enum class UsageMonitoringStatus {
    ACTIVE,
    PERMISSION_MISSING,
    UNAVAILABLE,
    DELAYED_OR_NO_DATA
}

@Serializable
enum class ThemeMode {
    PRECISION_DARK,
    TRUE_BLACK
}

@Serializable
data class PermissionOverview(
    val usageAccess: PermissionGrantState,
    val accessibilityService: PermissionGrantState,
    val notifications: PermissionGrantState,
    val checkedAtEpochMs: Long,
    val displayOverApps: PermissionGrantState = PermissionGrantState.NOT_GRANTED
) {
    val canMonitorUsage: Boolean
        get() = usageAccess == PermissionGrantState.GRANTED

    val canUsePaymentSafeOverlay: Boolean
        get() = displayOverApps == PermissionGrantState.GRANTED

    val canEnforceForegroundLock: Boolean
        get() = canUsePaymentSafeOverlay || accessibilityService == PermissionGrantState.GRANTED

    val isPaymentSafeMode: Boolean
        get() = canUsePaymentSafeOverlay && accessibilityService != PermissionGrantState.GRANTED

    val isFullyOperational: Boolean
        get() = canMonitorUsage && canEnforceForegroundLock
}

@Serializable
data class ManagedAppSnapshot(
    val packageName: String,
    val appName: String,
    val isSelected: Boolean,
    val isInstalled: Boolean,
    val dailyAllowanceMinutes: Int,
    val consumedSeconds: Long,
    val remainingSeconds: Long,
    val isPaused: Boolean,
    val activeDaysMask: Int,
    val restrictionState: RestrictionEngineState,
    val lastUpdatedEpochMs: Long
) {
    val progressFraction: Float
        get() {
            val total = dailyAllowanceMinutes * 60L
            if (total <= 0L) return 0f
            return (consumedSeconds.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
}

@Serializable
data class WeekdayMask(val mask: Int) {
    fun isDayActive(dayOfWeekValue: Int): Boolean {
        // java.time.DayOfWeek.value is 1 (Monday) .. 7 (Sunday)
        if (dayOfWeekValue !in 1..7) return false
        val bit = 1 shl (dayOfWeekValue - 1)
        return (mask and bit) != 0
    }

    companion object {
        const val EVERY_DAY = 0b1111111 // 127
        const val WEEKDAYS = 0b0011111  // 31 (Mon..Fri)
        const val WEEKENDS = 0b1100000  // 96 (Sat..Sun)
    }
}
