package com.focuslock.enforcement.restrictionengine

import com.focuslock.core.common.model.FocusSessionStatus
import com.focuslock.core.common.model.LockScreenReason
import com.focuslock.core.common.model.ManagedAppSnapshot
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.common.model.RestrictionEngineState
import com.focuslock.core.common.time.DailyPeriodResolver
import com.focuslock.core.database.entity.FocusSessionEntity
import com.focuslock.core.database.entity.RestrictionStateEntity
import com.focuslock.core.database.repository.FocusLockDataRepository
import com.focuslock.core.security.SecureRecoveryStore
import com.focuslock.enforcement.usagemonitor.AndroidPermissionInspector
import com.focuslock.enforcement.usagemonitor.AndroidUsageMonitor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.time.ZoneId
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

interface FocusLockNotificationDispatcher {
    fun notifyFocusCompleted(sessionLabel: String, durationMinutes: Int) {}
    fun notifyLimitReached(packageName: String, appName: String, dailyLimitMinutes: Int) {}
    fun notifyDailyReset(dayKey: String) {}
}

data class ForegroundBlockDecision(
    val shouldBlock: Boolean,
    val packageName: String,
    val appName: String,
    val reason: LockScreenReason,
    val restrictionState: RestrictionEngineState,
    val nextResetEpochMs: Long,
    val focusRemainingSeconds: Long,
    val focusEndsAtEpochMs: Long? = null
)

/**
 * Coordinates usage reconciliation, focus session recovery, and live restriction state evaluation.
 * Never alters daily allowances when a focus session completes or is cancelled.
 */
class FocusLockEngineCoordinator(
    private val repository: FocusLockDataRepository,
    private val usageMonitor: AndroidUsageMonitor,
    private val permissionInspector: AndroidPermissionInspector,
    private val recoveryStore: SecureRecoveryStore,
    private val notificationDispatcher: FocusLockNotificationDispatcher = object : FocusLockNotificationDispatcher {},
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() }
) {
    private val serviceBoundFlag = AtomicBoolean(false)
    private val _serviceBound = MutableStateFlow(false)
    val serviceBound: StateFlow<Boolean> = _serviceBound.asStateFlow()

    private val monitorServiceRunningFlag = AtomicBoolean(false)
    private val _monitorServiceRunning = MutableStateFlow(false)
    val monitorServiceRunning: StateFlow<Boolean> = _monitorServiceRunning.asStateFlow()

    private val _lastSyncEpochMs = MutableStateFlow(0L)
    val lastSyncEpochMs: StateFlow<Long> = _lastSyncEpochMs.asStateFlow()

    private val _managedApps = MutableStateFlow<List<ManagedAppSnapshot>>(emptyList())
    val managedApps: StateFlow<List<ManagedAppSnapshot>> = _managedApps.asStateFlow()

    private val _activeFocusProgress = MutableStateFlow<FocusSessionProgress?>(null)
    val activeFocusProgress: StateFlow<FocusSessionProgress?> = _activeFocusProgress.asStateFlow()

    private val _permissions = MutableStateFlow(permissionInspector.currentOverview())
    val permissions: StateFlow<PermissionOverview> = _permissions.asStateFlow()

    private val _recoveryAnomalyReason = MutableStateFlow(recoveryStore.getRecoveryAnomalyReason())
    val recoveryAnomalyReason: StateFlow<String?> = _recoveryAnomalyReason.asStateFlow()

    private val failedRestrictions = ConcurrentHashMap<String, String>()
    private val notifiedLimitKeys: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    @Volatile
    private var latestBlockedPackages: Map<String, ForegroundBlockDecision> = emptyMap()

    fun setAccessibilityServiceBound(bound: Boolean) {
        serviceBoundFlag.set(bound)
        _serviceBound.value = bound
    }

    fun setMonitorServiceRunning(running: Boolean) {
        monitorServiceRunningFlag.set(running)
        _monitorServiceRunning.value = running
    }

    fun hasActiveProtections(): Boolean {
        val hasSelectedActiveApp = _managedApps.value.any { it.isSelected && !it.isPaused && it.isInstalled }
        val hasRunningFocus = _activeFocusProgress.value?.status == FocusSessionStatus.RUNNING
        return hasSelectedActiveApp || hasRunningFocus
    }

    fun isEnforcementActive(): Boolean =
        serviceBoundFlag.get() || monitorServiceRunningFlag.get()

    fun isSelectedPackage(packageName: String): Boolean =
        _managedApps.value.any { it.packageName == packageName && it.isSelected }

    suspend fun reportRestrictionLaunchFailure(packageName: String, reason: String) {
        failedRestrictions[packageName] = reason.ifBlank { "Unable to display restriction screen." }
        computeCurrentSnapshots(clockMs())
    }

    suspend fun reportRestrictionLaunchSuccess(packageName: String) {
        if (failedRestrictions.remove(packageName) != null) {
            computeCurrentSnapshots(clockMs())
        }
    }

    suspend fun resolveRecoveryIssues() {
        val now = clockMs()
        failedRestrictions.clear()
        recoveryStore.clearRecoveryAnomaly(now)
        _recoveryAnomalyReason.value = null
        refreshAll()
    }

    fun clearEphemeralCaches() {
        failedRestrictions.clear()
        notifiedLimitKeys.clear()
        _recoveryAnomalyReason.value = null
        latestBlockedPackages = emptyMap()
    }

    suspend fun refreshAll(): List<ManagedAppSnapshot> {
        repository.ensureDefaultsInitialized()
        val now = clockMs()
        val zone = zoneProvider()
        recoveryStore.checkAndAdvanceTrustedClock(now)
        _recoveryAnomalyReason.value = recoveryStore.getRecoveryAnomalyReason()

        val resetConfig = repository.getResetConfigOnce()
        val window = DailyPeriodResolver.resolveWindow(
            now = Instant.ofEpochMilli(now),
            resetHour = resetConfig.resetHour,
            resetMinute = resetConfig.resetMinute,
            zoneId = zone
        )

        val currentPermissions = permissionInspector.currentOverview(now)
        _permissions.value = currentPermissions

        // Reconcile active focus session first (wall-clock based)
        val focusProgress = reconcileActiveFocusSession(now)
        _activeFocusProgress.value = focusProgress

        // Collect real usage if Usage Access is granted
        usageMonitor.collectTodayUsage()

        val snapshotList = computeCurrentSnapshots(
            now = now,
            dayKey = window.dayKey,
            nextResetEpochMs = window.nextResetEpochMs,
            dayOfWeek = Instant.ofEpochMilli(now).atZone(zone).dayOfWeek.value,
            permissions = currentPermissions,
            focusProgress = focusProgress
        )
        _managedApps.value = snapshotList
        _lastSyncEpochMs.value = now
        return snapshotList
    }

    suspend fun computeCurrentSnapshots(
        now: Long = clockMs(),
        dayKey: String? = null,
        nextResetEpochMs: Long? = null,
        dayOfWeek: Int? = null,
        permissions: PermissionOverview = permissionInspector.currentOverview(now),
        focusProgress: FocusSessionProgress? = null
    ): List<ManagedAppSnapshot> {
        val zone = zoneProvider()
        val resetConfig = repository.getResetConfigOnce()
        val window = DailyPeriodResolver.resolveWindow(
            now = Instant.ofEpochMilli(now),
            resetHour = resetConfig.resetHour,
            resetMinute = resetConfig.resetMinute,
            zoneId = zone
        )
        val resolvedDayKey = dayKey ?: window.dayKey
        val resolvedNextReset = nextResetEpochMs ?: window.nextResetEpochMs
        val resolvedDow = dayOfWeek ?: Instant.ofEpochMilli(now).atZone(zone).dayOfWeek.value
        val resolvedFocus = focusProgress ?: reconcileActiveFocusSession(now)

        val apps = repository.getAllApplicationsOnce()
        val allowances = repository.getAllowancesOnce().associateBy { it.packageName }
        val usageRecords = repository.getUsageForDayOnce(resolvedDayKey).associateBy { it.packageName }
        val prevStates = repository.getRestrictionStatesOnce().associateBy { it.packageName }

        val focusLockedPkgs = if (resolvedFocus?.status == FocusSessionStatus.RUNNING) {
            resolvedFocus.selectedPackages
        } else {
            emptySet()
        }

        val isBound = serviceBoundFlag.get()
        val isMonitorRunning = monitorServiceRunningFlag.get()
        val hasAnomaly = recoveryStore.getRecoveryAnomalyReason() != null
        _recoveryAnomalyReason.value = recoveryStore.getRecoveryAnomalyReason()
        val newRestrictionEntities = mutableListOf<RestrictionStateEntity>()
        val blockDecisions = mutableMapOf<String, ForegroundBlockDecision>()

        val snapshots = apps.map { app ->
            val allowance = allowances[app.packageName]
            val consumedSeconds = usageRecords[app.packageName]?.totalSeconds ?: 0L
            val cooldownUntil = recoveryStore.getRecoveryCooldownUntil(app.packageName)
            val recoveryActive = cooldownUntil != null && now < cooldownUntil
            val launchFailure = failedRestrictions[app.packageName]

            val eval = RestrictionStateMachine.evaluate(
                AllowanceEvaluationInput(
                    packageName = app.packageName,
                    isSelected = app.isSelected,
                    isInstalled = app.isInstalled,
                    dailyAllowanceMinutes = allowance?.dailyLimitMinutes ?: 30,
                    consumedSeconds = consumedSeconds,
                    isPaused = (allowance?.isPaused ?: false) || recoveryActive,
                    autoRestrict = allowance?.autoRestrict ?: true,
                    activeDaysMask = allowance?.activeDaysMask ?: 127,
                    currentDayOfWeekValue = resolvedDow,
                    isLockedByFocusSession = app.packageName in focusLockedPkgs,
                    permissions = permissions,
                    isAccessibilityServiceBound = isBound,
                    hasRecoveryAnomaly = hasAnomaly,
                    previousState = prevStates[app.packageName]?.state?.let {
                        runCatching { RestrictionEngineState.valueOf(it) }.getOrNull()
                    },
                    lastRestrictionFailed = launchFailure != null,
                    isMonitorServiceRunning = isMonitorRunning
                )
            )

            if (app.isSelected) {
                newRestrictionEntities += RestrictionStateEntity(
                    packageName = app.packageName,
                    state = eval.state.name,
                    lockReason = eval.lockReason?.name,
                    requestedAtEpochMs = if (eval.state == RestrictionEngineState.RESTRICTION_REQUESTED || eval.state == RestrictionEngineState.RESTRICTION_ACTIVE) now else null,
                    verifiedAtEpochMs = if (eval.state == RestrictionEngineState.RESTRICTION_ACTIVE) now else null,
                    failureMessage = launchFailure,
                    updatedAtEpochMs = now
                )

                if (eval.lockReason == LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED &&
                    (eval.state == RestrictionEngineState.RESTRICTION_ACTIVE || eval.state == RestrictionEngineState.LIMIT_REACHED)
                ) {
                    val notifyKey = "$resolvedDayKey:${app.packageName}"
                    if (notifiedLimitKeys.add(notifyKey)) {
                        notificationDispatcher.notifyLimitReached(
                            packageName = app.packageName,
                            appName = app.appName,
                            dailyLimitMinutes = allowance?.dailyLimitMinutes ?: 30
                        )
                    }
                }
            }

            if (eval.shouldBlockForeground && eval.lockReason != null) {
                val focusEndMs = if (eval.lockReason == LockScreenReason.FOCUS_SESSION_ACTIVE && resolvedFocus != null) {
                    now + (resolvedFocus.remainingSeconds.coerceAtLeast(0L) * 1000L)
                } else {
                    null
                }
                blockDecisions[app.packageName] = ForegroundBlockDecision(
                    shouldBlock = true,
                    packageName = app.packageName,
                    appName = app.appName,
                    reason = eval.lockReason,
                    restrictionState = eval.state,
                    nextResetEpochMs = resolvedNextReset,
                    focusRemainingSeconds = resolvedFocus?.remainingSeconds ?: 0L,
                    focusEndsAtEpochMs = focusEndMs
                )
            }

            ManagedAppSnapshot(
                packageName = app.packageName,
                appName = app.appName,
                isSelected = app.isSelected,
                isInstalled = app.isInstalled,
                dailyAllowanceMinutes = allowance?.dailyLimitMinutes ?: 30,
                consumedSeconds = consumedSeconds,
                remainingSeconds = eval.remainingSeconds,
                isPaused = (allowance?.isPaused ?: false) || recoveryActive,
                activeDaysMask = allowance?.activeDaysMask ?: 127,
                restrictionState = eval.state,
                lastUpdatedEpochMs = now
            )
        }

        latestBlockedPackages = blockDecisions
        repository.saveRestrictionStates(newRestrictionEntities)
        _managedApps.value = snapshots
        return snapshots
    }

    fun evaluateForegroundPackage(packageName: String): ForegroundBlockDecision? {
        val decision = latestBlockedPackages[packageName] ?: return null
        val now = clockMs()
        if (now >= decision.nextResetEpochMs) return null
        if (decision.reason == LockScreenReason.FOCUS_SESSION_ACTIVE &&
            decision.focusEndsAtEpochMs != null &&
            now >= decision.focusEndsAtEpochMs
        ) {
            return null
        }
        val cooldownUntil = recoveryStore.getRecoveryCooldownUntil(packageName)
        if (cooldownUntil != null && now < cooldownUntil) return null
        return decision
    }

    suspend fun reconcileActiveFocusSession(now: Long = clockMs()): FocusSessionProgress? {
        val active = repository.getActiveFocusSessionOnce() ?: return null
        val progress = active.toProgress(now)
        if (progress.status == FocusSessionStatus.COMPLETED && active.status != FocusSessionStatus.COMPLETED.name) {
            repository.upsertFocusSession(
                active.copy(
                    status = FocusSessionStatus.COMPLETED.name,
                    endedAtEpochMs = now,
                    updatedAtEpochMs = now
                )
            )
            notificationDispatcher.notifyFocusCompleted(
                sessionLabel = active.label,
                durationMinutes = (active.targetDurationSeconds / 60L).toInt()
            )
        }
        _activeFocusProgress.value = progress
        return progress
    }

    suspend fun pauseActiveFocusSession() {
        val now = clockMs()
        val active = repository.getActiveFocusSessionOnce() ?: return
        if (active.status == FocusSessionStatus.RUNNING.name) {
            repository.upsertFocusSession(
                active.copy(
                    status = FocusSessionStatus.PAUSED.name,
                    pausedAtEpochMs = now,
                    updatedAtEpochMs = now
                )
            )
            reconcileActiveFocusSession(now)
            computeCurrentSnapshots(now)
        }
    }

    suspend fun resumeActiveFocusSession() {
        val now = clockMs()
        val active = repository.getActiveFocusSessionOnce() ?: return
        if (active.status == FocusSessionStatus.PAUSED.name || active.status == FocusSessionStatus.INTERRUPTED.name) {
            val pausedDurationSec = active.pausedAtEpochMs?.let { ((now - it) / 1000L).coerceAtLeast(0L) } ?: 0L
            repository.upsertFocusSession(
                active.copy(
                    status = FocusSessionStatus.RUNNING.name,
                    pausedAtEpochMs = null,
                    accumulatedPausedSeconds = active.accumulatedPausedSeconds + pausedDurationSec,
                    updatedAtEpochMs = now
                )
            )
            reconcileActiveFocusSession(now)
            computeCurrentSnapshots(now)
        }
    }

    suspend fun cancelActiveFocusSession() {
        val now = clockMs()
        val active = repository.getActiveFocusSessionOnce() ?: return
        repository.upsertFocusSession(
            active.copy(
                status = FocusSessionStatus.CANCELLED.name,
                endedAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
        _activeFocusProgress.value = null
        computeCurrentSnapshots(now)
    }

    suspend fun applyDeliberateRecoveryPause(packageName: String, cooldownMinutes: Int = 5) {
        val now = clockMs()
        val until = now + cooldownMinutes.coerceIn(1, 30) * 60_000L
        recoveryStore.saveRecoveryCooldownUntil(packageName, until)
        computeCurrentSnapshots(now)
    }

    private fun FocusSessionEntity.toProgress(nowMs: Long): FocusSessionProgress {
        val st = runCatching { FocusSessionStatus.valueOf(status) }.getOrDefault(FocusSessionStatus.IDLE)
        return FocusSessionCalculator.computeProgress(
            sessionId = sessionId,
            label = label,
            status = st,
            targetDurationSeconds = targetDurationSeconds,
            startedAtEpochMs = startedAtEpochMs,
            pausedAtEpochMs = pausedAtEpochMs,
            accumulatedPausedSeconds = accumulatedPausedSeconds,
            selectedPackagesCsv = selectedPackagesCsv,
            nowEpochMs = nowMs
        )
    }
}
