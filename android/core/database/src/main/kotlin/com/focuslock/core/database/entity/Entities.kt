package com.focuslock.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "selected_applications",
    indices = [Index(value = ["isSelected"]), Index(value = ["isInstalled"])]
)
data class SelectedApplicationEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val isSelected: Boolean,
    val isInstalled: Boolean = true,
    val selectedAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Serializable
@Entity(
    tableName = "daily_allowances",
    indices = [Index(value = ["isPaused"])]
)
data class DailyAllowanceEntity(
    @PrimaryKey
    val packageName: String,
    val dailyLimitMinutes: Int,
    val activeDaysMask: Int,
    val isPaused: Boolean = false,
    val autoRestrict: Boolean = true,
    val recoveryCooldownMinutes: Int = 5,
    val updatedAtEpochMs: Long
)

@Serializable
@Entity(
    tableName = "usage_records",
    primaryKeys = ["packageName", "dayKey"],
    indices = [
        Index(value = ["dayKey"]),
        Index(value = ["packageName"])
    ]
)
data class UsageRecordEntity(
    val packageName: String,
    val dayKey: String,
    val totalSeconds: Long,
    val lastEventEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Serializable
@Entity(
    tableName = "usage_intervals",
    indices = [
        Index(value = ["packageName", "dayKey", "intervalStartEpochMs"], unique = true),
        Index(value = ["dayKey"])
    ]
)
data class UsageIntervalEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packageName: String,
    val dayKey: String,
    val intervalStartEpochMs: Long,
    val intervalEndEpochMs: Long,
    val durationSeconds: Long,
    val recordedAtEpochMs: Long
)

@Serializable
@Entity(
    tableName = "restriction_states",
    indices = [Index(value = ["state"])]
)
data class RestrictionStateEntity(
    @PrimaryKey
    val packageName: String,
    val state: String,
    val lockReason: String? = null,
    val requestedAtEpochMs: Long? = null,
    val verifiedAtEpochMs: Long? = null,
    val failureMessage: String? = null,
    val updatedAtEpochMs: Long
)

@Serializable
@Entity(
    tableName = "focus_sessions",
    indices = [Index(value = ["status"]), Index(value = ["startedAtEpochMs"])]
)
data class FocusSessionEntity(
    @PrimaryKey
    val sessionId: String,
    val label: String,
    val targetDurationSeconds: Long,
    val startedAtEpochMs: Long,
    val pausedAtEpochMs: Long? = null,
    val accumulatedPausedSeconds: Long = 0L,
    val endedAtEpochMs: Long? = null,
    val status: String,
    val selectedPackagesCsv: String,
    val updatedAtEpochMs: Long
)

@Serializable
@Entity(tableName = "reset_configurations")
data class ResetConfigurationEntity(
    @PrimaryKey
    val id: Int = 1,
    val resetHour: Int = 0,
    val resetMinute: Int = 0,
    val timezoneId: String,
    val lastResetDayKey: String,
    val lastResetEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Serializable
@Entity(tableName = "permission_statuses")
data class PermissionStatusEntity(
    @PrimaryKey
    val permissionType: String,
    val grantState: String,
    val lastCheckedEpochMs: Long,
    val lastChangedEpochMs: Long
)

@Serializable
@Entity(tableName = "user_preferences")
data class UserPreferencesEntity(
    @PrimaryKey
    val id: Int = 1,
    val onboardingCompleted: Boolean = false,
    val themeMode: String = "PRECISION_DARK",
    val notificationsEnabled: Boolean = true,
    val recoveryPasscodeEnabled: Boolean = false,
    val updatedAtEpochMs: Long
)
