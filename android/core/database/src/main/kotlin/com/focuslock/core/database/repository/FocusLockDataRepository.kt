package com.focuslock.core.database.repository

import androidx.room.withTransaction
import com.focuslock.core.common.model.FocusSessionStatus
import com.focuslock.core.common.model.RestrictionEngineState
import com.focuslock.core.common.model.ThemeMode
import com.focuslock.core.common.model.WeekdayMask
import com.focuslock.core.common.time.DailyPeriodResolver
import com.focuslock.core.common.validation.InputValidator
import com.focuslock.core.common.validation.ValidationResult
import com.focuslock.core.database.FocusLockDatabase
import com.focuslock.core.database.entity.DailyAllowanceEntity
import com.focuslock.core.database.entity.FocusSessionEntity
import com.focuslock.core.database.entity.PermissionStatusEntity
import com.focuslock.core.database.entity.ResetConfigurationEntity
import com.focuslock.core.database.entity.RestrictionStateEntity
import com.focuslock.core.database.entity.SelectedApplicationEntity
import com.focuslock.core.database.entity.UsageIntervalEntity
import com.focuslock.core.database.entity.UsageRecordEntity
import com.focuslock.core.database.entity.UserPreferencesEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

@Serializable
data class FocusLockExportPayload(
    val schemaVersion: Int = 2,
    val exportedAtEpochMs: Long,
    val selectedApplications: List<SelectedApplicationEntity>,
    val dailyAllowances: List<DailyAllowanceEntity>,
    val usageRecords: List<UsageRecordEntity>,
    val restrictionStates: List<RestrictionStateEntity>,
    val focusSessions: List<FocusSessionEntity>,
    val resetConfiguration: ResetConfigurationEntity?,
    val userPreferences: UserPreferencesEntity?
)

class FocusLockDataRepository(
    private val database: FocusLockDatabase,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() }
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun observeSelectedApps(): Flow<List<SelectedApplicationEntity>> =
        database.selectedApplicationDao().observeAll()

    fun observeOnlySelectedApps(): Flow<List<SelectedApplicationEntity>> =
        database.selectedApplicationDao().observeSelected()

    fun observeAllowances(): Flow<List<DailyAllowanceEntity>> =
        database.dailyAllowanceDao().observeAll()

    fun observeAllowance(packageName: String): Flow<DailyAllowanceEntity?> =
        database.dailyAllowanceDao().observeByPackage(packageName)

    fun observeRestrictionStates(): Flow<List<RestrictionStateEntity>> =
        database.restrictionStateDao().observeAll()

    fun observeActiveFocusSession(): Flow<FocusSessionEntity?> =
        database.focusSessionDao().observeActiveSession()

    fun observeFocusSessions(): Flow<List<FocusSessionEntity>> =
        database.focusSessionDao().observeAll()

    fun observeResetConfig(): Flow<ResetConfigurationEntity> =
        database.resetConfigurationDao().observeConfig().map { existing ->
            existing ?: defaultResetConfig()
        }

    fun observeUserPreferences(): Flow<UserPreferencesEntity> =
        database.userPreferencesDao().observePreferences().map { existing ->
            existing ?: defaultUserPreferences()
        }

    fun observePermissionStatuses(): Flow<List<PermissionStatusEntity>> =
        database.permissionStatusDao().observeAll()

    fun observeUsageForDay(dayKey: String): Flow<List<UsageRecordEntity>> =
        database.usageRecordDao().observeForDay(dayKey)

    fun observeUsageForDays(dayKeys: List<String>): Flow<List<UsageRecordEntity>> =
        database.usageRecordDao().observeForDays(dayKeys)

    suspend fun getAllApplicationsOnce(): List<SelectedApplicationEntity> =
        database.selectedApplicationDao().getAllOnce()

    suspend fun getAllowancesOnce(): List<DailyAllowanceEntity> =
        database.dailyAllowanceDao().getAllOnce()

    suspend fun getUsageForDayOnce(dayKey: String): List<UsageRecordEntity> =
        database.usageRecordDao().getForDayOnce(dayKey)

    suspend fun getRestrictionStatesOnce(): List<RestrictionStateEntity> =
        database.restrictionStateDao().getAllOnce()

    suspend fun getFocusSessionsOnce(): List<FocusSessionEntity> =
        database.focusSessionDao().getAllOnce()

    suspend fun ensureDefaultsInitialized() {
        database.withTransaction {
            if (database.resetConfigurationDao().getConfigOnce() == null) {
                database.resetConfigurationDao().upsert(defaultResetConfig())
            }
            if (database.userPreferencesDao().getPreferencesOnce() == null) {
                database.userPreferencesDao().upsert(defaultUserPreferences())
            }
        }
    }

    suspend fun syncInstalledApplications(installedApps: List<Pair<String, String>>) {
        val now = clockMs()
        database.withTransaction {
            val existing = database.selectedApplicationDao().getAllOnce().associateBy { it.packageName }
            val installedSet = installedApps.map { it.first }.toSet()
            val updated = mutableListOf<SelectedApplicationEntity>()

            for ((pkg, name) in installedApps) {
                val prev = existing[pkg]
                updated += if (prev != null) {
                    prev.copy(
                        appName = name,
                        isInstalled = true,
                        updatedAtEpochMs = now
                    )
                } else {
                    SelectedApplicationEntity(
                        packageName = pkg,
                        appName = name,
                        isSelected = false,
                        isInstalled = true,
                        selectedAtEpochMs = 0L,
                        updatedAtEpochMs = now
                    )
                }
            }

            // Preserve selected configurations for apps that were uninstalled
            for ((pkg, prev) in existing) {
                if (pkg !in installedSet && prev.isSelected) {
                    updated += prev.copy(isInstalled = false, updatedAtEpochMs = now)
                }
            }

            if (updated.isNotEmpty()) {
                database.selectedApplicationDao().upsertAll(updated)
            }
        }
    }

    suspend fun setApplicationSelected(
        packageName: String,
        appName: String,
        selected: Boolean,
        defaultAllowanceMinutes: Int = 30
    ): ValidationResult {
        val pkgValidation = InputValidator.validatePackageName(packageName)
        if (pkgValidation is ValidationResult.Invalid) return pkgValidation

        val now = clockMs()
        database.withTransaction {
            val existing = database.selectedApplicationDao().getByPackage(packageName)
            database.selectedApplicationDao().upsert(
                SelectedApplicationEntity(
                    packageName = packageName,
                    appName = existing?.appName ?: appName,
                    isSelected = selected,
                    isInstalled = existing?.isInstalled ?: true,
                    selectedAtEpochMs = if (selected) (existing?.selectedAtEpochMs?.takeIf { it > 0 } ?: now) else 0L,
                    updatedAtEpochMs = now
                )
            )
            if (selected) {
                if (database.dailyAllowanceDao().getByPackage(packageName) == null) {
                    database.dailyAllowanceDao().upsert(
                        DailyAllowanceEntity(
                            packageName = packageName,
                            dailyLimitMinutes = defaultAllowanceMinutes,
                            activeDaysMask = WeekdayMask.EVERY_DAY,
                            isPaused = false,
                            autoRestrict = true,
                            recoveryCooldownMinutes = 5,
                            updatedAtEpochMs = now
                        )
                    )
                }
            } else {
                database.restrictionStateDao().upsert(
                    RestrictionStateEntity(
                        packageName = packageName,
                        state = RestrictionEngineState.NOT_CONFIGURED.name,
                        updatedAtEpochMs = now
                    )
                )
            }
        }
        return ValidationResult.Valid
    }

    suspend fun saveAllowance(
        packageName: String,
        appName: String,
        dailyLimitMinutes: Int,
        activeDaysMask: Int,
        isPaused: Boolean,
        autoRestrict: Boolean,
        recoveryCooldownMinutes: Int
    ): ValidationResult {
        val pkgCheck = InputValidator.validatePackageName(packageName)
        if (pkgCheck is ValidationResult.Invalid) return pkgCheck
        val minCheck = InputValidator.validateAllowanceMinutes(dailyLimitMinutes)
        if (minCheck is ValidationResult.Invalid) return minCheck
        val dayCheck = InputValidator.validateActiveDaysMask(activeDaysMask)
        if (dayCheck is ValidationResult.Invalid) return dayCheck

        val now = clockMs()
        database.withTransaction {
            val existingApp = database.selectedApplicationDao().getByPackage(packageName)
            database.selectedApplicationDao().upsert(
                SelectedApplicationEntity(
                    packageName = packageName,
                    appName = existingApp?.appName ?: appName,
                    isSelected = true,
                    isInstalled = existingApp?.isInstalled ?: true,
                    selectedAtEpochMs = existingApp?.selectedAtEpochMs?.takeIf { it > 0 } ?: now,
                    updatedAtEpochMs = now
                )
            )
            database.dailyAllowanceDao().upsert(
                DailyAllowanceEntity(
                    packageName = packageName,
                    dailyLimitMinutes = dailyLimitMinutes,
                    activeDaysMask = activeDaysMask,
                    isPaused = isPaused,
                    autoRestrict = autoRestrict,
                    recoveryCooldownMinutes = recoveryCooldownMinutes.coerceIn(1, 60),
                    updatedAtEpochMs = now
                )
            )
        }
        return ValidationResult.Valid
    }

    suspend fun toggleAllowancePaused(packageName: String, paused: Boolean) {
        val now = clockMs()
        database.withTransaction {
            val existing = database.dailyAllowanceDao().getByPackage(packageName) ?: return@withTransaction
            database.dailyAllowanceDao().upsert(
                existing.copy(isPaused = paused, updatedAtEpochMs = now)
            )
        }
    }

    suspend fun recordUsageIntervals(dayKey: String, intervals: List<UsageIntervalEntity>) {
        if (intervals.isEmpty()) return
        val now = clockMs()
        database.withTransaction {
            database.usageRecordDao().insertIntervalsIgnoreDuplicates(intervals)
            val allDayIntervals = database.usageRecordDao().getIntervalsForDay(dayKey)
            val records = allDayIntervals
                .groupBy { it.packageName }
                .map { (pkg, pkgIntervals) ->
                    UsageRecordEntity(
                        packageName = pkg,
                        dayKey = dayKey,
                        totalSeconds = pkgIntervals.sumOf { it.durationSeconds.coerceAtLeast(0L) },
                        lastEventEpochMs = pkgIntervals.maxOf { it.intervalEndEpochMs },
                        updatedAtEpochMs = now
                    )
                }
            database.usageRecordDao().replaceDayUsageFromIntervals(dayKey, records)
        }
    }

    suspend fun upsertDailyUsageRecordsDirect(dayKey: String, totalsByPackage: Map<String, Pair<Long, Long>>) {
        val now = clockMs()
        database.withTransaction {
            val existing = database.usageRecordDao().getForDayOnce(dayKey).associateBy { it.packageName }
            val merged = totalsByPackage.map { (pkg, pair) ->
                val (seconds, lastEventMs) = pair
                val prevSeconds = existing[pkg]?.totalSeconds ?: 0L
                // Never decrement recorded usage within the same reset period due to delayed OS flush quirks
                val safeSeconds = maxOf(prevSeconds, seconds.coerceAtLeast(0L))
                UsageRecordEntity(
                    packageName = pkg,
                    dayKey = dayKey,
                    totalSeconds = safeSeconds,
                    lastEventEpochMs = maxOf(existing[pkg]?.lastEventEpochMs ?: 0L, lastEventMs),
                    updatedAtEpochMs = now
                )
            }
            if (merged.isNotEmpty()) {
                database.usageRecordDao().upsertRecords(merged)
            }
        }
    }

    suspend fun saveRestrictionStates(states: List<RestrictionStateEntity>) {
        if (states.isEmpty()) return
        database.restrictionStateDao().upsertAll(states)
    }

    suspend fun getResetConfigOnce(): ResetConfigurationEntity =
        database.resetConfigurationDao().getConfigOnce() ?: defaultResetConfig()

    suspend fun getUserPreferencesOnce(): UserPreferencesEntity =
        database.userPreferencesDao().getPreferencesOnce() ?: defaultUserPreferences()

    suspend fun updateResetSchedule(resetHour: Int, resetMinute: Int): ValidationResult {
        val check = InputValidator.validateResetTime(resetHour, resetMinute)
        if (check is ValidationResult.Invalid) return check
        val now = clockMs()
        val zone = zoneProvider()
        val currentWindow = DailyPeriodResolver.resolveWindow(
            now = Instant.ofEpochMilli(now),
            resetHour = resetHour,
            resetMinute = resetMinute,
            zoneId = zone
        )
        database.withTransaction {
            val existing = database.resetConfigurationDao().getConfigOnce()
            database.resetConfigurationDao().upsert(
                ResetConfigurationEntity(
                    id = 1,
                    resetHour = resetHour,
                    resetMinute = resetMinute,
                    timezoneId = zone.id,
                    lastResetDayKey = existing?.lastResetDayKey ?: currentWindow.dayKey,
                    lastResetEpochMs = existing?.lastResetEpochMs ?: now,
                    updatedAtEpochMs = now
                )
            )
        }
        return ValidationResult.Valid
    }

    suspend fun markResetCompleted(dayKey: String) {
        val now = clockMs()
        val zone = zoneProvider()
        database.withTransaction {
            val existing = database.resetConfigurationDao().getConfigOnce() ?: defaultResetConfig()
            database.resetConfigurationDao().upsert(
                existing.copy(
                    timezoneId = zone.id,
                    lastResetDayKey = dayKey,
                    lastResetEpochMs = now,
                    updatedAtEpochMs = now
                )
            )
        }
    }

    suspend fun updatePermissionStatuses(statuses: List<PermissionStatusEntity>) {
        database.permissionStatusDao().upsertAll(statuses)
    }

    suspend fun updatePreferences(
        onboardingCompleted: Boolean? = null,
        themeMode: ThemeMode? = null,
        notificationsEnabled: Boolean? = null,
        recoveryPasscodeEnabled: Boolean? = null
    ) {
        val now = clockMs()
        database.withTransaction {
            val current = database.userPreferencesDao().getPreferencesOnce() ?: defaultUserPreferences()
            database.userPreferencesDao().upsert(
                current.copy(
                    onboardingCompleted = onboardingCompleted ?: current.onboardingCompleted,
                    themeMode = themeMode?.name ?: current.themeMode,
                    notificationsEnabled = notificationsEnabled ?: current.notificationsEnabled,
                    recoveryPasscodeEnabled = recoveryPasscodeEnabled ?: current.recoveryPasscodeEnabled,
                    updatedAtEpochMs = now
                )
            )
        }
    }

    suspend fun startFocusSession(
        label: String,
        durationMinutes: Int,
        selectedPackages: List<String>
    ): Result<FocusSessionEntity> {
        val valid = InputValidator.validateFocusMinutes(durationMinutes)
        if (valid is ValidationResult.Invalid) {
            return Result.failure(IllegalArgumentException(valid.message))
        }
        val now = clockMs()
        val session = FocusSessionEntity(
            sessionId = UUID.randomUUID().toString(),
            label = label.ifBlank { "Focus Session" },
            targetDurationSeconds = durationMinutes * 60L,
            startedAtEpochMs = now,
            pausedAtEpochMs = null,
            accumulatedPausedSeconds = 0L,
            endedAtEpochMs = null,
            status = FocusSessionStatus.RUNNING.name,
            selectedPackagesCsv = selectedPackages.distinct().joinToString(","),
            updatedAtEpochMs = now
        )
        database.focusSessionDao().upsert(session)
        return Result.success(session)
    }

    suspend fun upsertFocusSession(session: FocusSessionEntity) {
        database.focusSessionDao().upsert(session)
    }

    suspend fun getActiveFocusSessionOnce(): FocusSessionEntity? =
        database.focusSessionDao().getActiveSessionOnce()

    suspend fun exportAllAsJson(): String {
        val payload = database.withTransaction {
            FocusLockExportPayload(
                exportedAtEpochMs = clockMs(),
                selectedApplications = database.selectedApplicationDao().getAllOnce().filter { it.isSelected },
                dailyAllowances = database.dailyAllowanceDao().getAllOnce(),
                usageRecords = database.usageRecordDao().getAllOnce(),
                restrictionStates = database.restrictionStateDao().getAllOnce(),
                focusSessions = database.focusSessionDao().getAllOnce(),
                resetConfiguration = database.resetConfigurationDao().getConfigOnce(),
                userPreferences = database.userPreferencesDao().getPreferencesOnce()
            )
        }
        return json.encodeToString(payload)
    }

    suspend fun permanentlyDeleteAllData() {
        val now = clockMs()
        database.withTransaction {
            database.selectedApplicationDao().deleteAll()
            database.dailyAllowanceDao().deleteAll()
            database.usageRecordDao().deleteAllRecords()
            database.usageRecordDao().deleteAllIntervals()
            database.restrictionStateDao().deleteAll()
            database.focusSessionDao().deleteAll()
            database.permissionStatusDao().deleteAll()
            database.resetConfigurationDao().deleteAll()
            database.userPreferencesDao().deleteAll()
            database.resetConfigurationDao().upsert(defaultResetConfig(now))
            database.userPreferencesDao().upsert(defaultUserPreferences(now))
        }
    }

    private fun defaultResetConfig(now: Long = clockMs()): ResetConfigurationEntity {
        val zone = zoneProvider()
        val window = DailyPeriodResolver.resolveWindow(Instant.ofEpochMilli(now), 0, 0, zone)
        return ResetConfigurationEntity(
            id = 1,
            resetHour = 0,
            resetMinute = 0,
            timezoneId = zone.id,
            lastResetDayKey = window.dayKey,
            lastResetEpochMs = now,
            updatedAtEpochMs = now
        )
    }

    private fun defaultUserPreferences(now: Long = clockMs()): UserPreferencesEntity =
        UserPreferencesEntity(
            id = 1,
            onboardingCompleted = false,
            themeMode = ThemeMode.PRECISION_DARK.name,
            notificationsEnabled = true,
            recoveryPasscodeEnabled = false,
            updatedAtEpochMs = now
        )
}
