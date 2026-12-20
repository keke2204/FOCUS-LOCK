package com.focuslock.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.app.BuildConfig
import com.focuslock.app.FocusLockApplication
import com.focuslock.core.common.format.DurationFormatter
import com.focuslock.core.common.model.FocusSessionStatus
import com.focuslock.core.common.model.LockScreenReason
import com.focuslock.core.common.model.ManagedAppSnapshot
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.common.model.RestrictionEngineState
import com.focuslock.core.common.model.ThemeMode
import com.focuslock.core.common.model.UsageMonitoringStatus
import com.focuslock.core.common.time.DailyPeriodResolver
import com.focuslock.core.common.validation.ValidationResult
import com.focuslock.core.database.entity.FocusSessionEntity
import com.focuslock.core.database.entity.SelectedApplicationEntity
import com.focuslock.enforcement.resetscheduler.ResetScheduleCalculator
import com.focuslock.enforcement.resetscheduler.ResetWorkScheduler
import com.focuslock.enforcement.restrictionengine.FocusSessionProgress
import com.focuslock.feature.allowance.AllowanceEditorArgs
import com.focuslock.feature.home.DailyPreviewBar
import com.focuslock.feature.home.HomeUiState
import com.focuslock.feature.home.buildDefaultGreetingAndDate
import com.focuslock.feature.insights.AppUsageBreakdown
import com.focuslock.feature.insights.DayUsagePoint
import com.focuslock.feature.insights.InsightsUiState
import com.focuslock.feature.restriction.RestrictionScreenModel
import com.focuslock.feature.security.SecurityCentreUiState
import com.focuslock.feature.settings.SettingsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId

data class AppRootUiState(
    val isInitialized: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.PRECISION_DARK,
    val managedApps: List<ManagedAppSnapshot> = emptyList(),
    val installedEntities: List<SelectedApplicationEntity> = emptyList(),
    val permissions: PermissionOverview = PermissionOverview(
        com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
        com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
        com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
        0L
    ),
    val isAccessibilityBound: Boolean = false,
    val isMonitorServiceRunning: Boolean = false,
    val homeUiState: HomeUiState = HomeUiState(
        greeting = "Stay disciplined",
        dateLabel = "",
        managedApps = emptyList(),
        permissions = PermissionOverview(
            com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
            com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
            com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
            0L
        ),
        activeFocus = null,
        weeklyPreview = emptyList(),
        resetTimeFormatted = "12:00 AM"
    ),
    val insightsUiState: InsightsUiState = InsightsUiState(
        dateRangeLabel = "Last 7 days",
        dailyHistory = emptyList(),
        appBreakdowns = emptyList(),
        focusHistory = emptyList(),
        adherencePercent = null,
        estimatedTimeSavedMinutes = 0,
        permissions = PermissionOverview(
            com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
            com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
            com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
            0L
        )
    ),
    val settingsUiState: SettingsUiState = SettingsUiState(
        resetHour = 0,
        resetMinute = 0,
        timezoneId = ZoneId.systemDefault().id,
        themeMode = ThemeMode.PRECISION_DARK,
        notificationsEnabled = true,
        permissions = PermissionOverview(
            com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
            com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
            com.focuslock.core.common.model.PermissionGrantState.NOT_GRANTED,
            0L
        ),
        appVersionName = BuildConfig.VERSION_NAME
    ),
    val securityUiState: SecurityCentreUiState? = null,
    val focusHistory: List<FocusSessionEntity> = emptyList(),
    val activeFocus: FocusSessionProgress? = null,
    val completedFocusBanner: FocusSessionEntity? = null
)

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class ShareExportFile(val uri: Uri) : UiEvent
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FocusLockApplication
    private val repository = app.repository
    private val usageMonitor = app.usageMonitor
    private val coordinator = app.coordinator
    private val permissionInspector = app.permissionInspector
    private val keystoreCrypto = app.keystoreCrypto

    private val _events = MutableSharedFlow<UiEvent>()
    val events = _events.asSharedFlow()

    private val _completedFocusBanner = MutableStateFlow<FocusSessionEntity?>(null)
    private val _isInitialized = MutableStateFlow(false)
    private val _hasRecoveryPasscode = MutableStateFlow(app.recoveryStore.hasRecoveryPasscode())

    @Volatile
    private var latestAllowancesByPkg: Map<String, com.focuslock.core.database.entity.DailyAllowanceEntity> = emptyMap()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val baseDataFlow = repository.observeResetConfig().flatMapLatest { resetCfg ->
        val keys = DailyPeriodResolver.recentDayKeys(
            now = Instant.now(),
            resetHour = resetCfg.resetHour,
            resetMinute = resetCfg.resetMinute,
            days = 7,
            zoneId = ZoneId.systemDefault()
        )
        combine(
            repository.observeUserPreferences(),
            repository.observeSelectedApps(),
            repository.observeAllowances(),
            repository.observeUsageForDays(keys)
        ) { prefs, selectedApps, allowances, usage7d ->
            latestAllowancesByPkg = allowances.associateBy { it.packageName }
            Tuple5(prefs, resetCfg, selectedApps, allowances, usage7d)
        }
    }

    private val runtimeFlow = combine(
        coordinator.managedApps,
        coordinator.permissions,
        coordinator.activeFocusProgress,
        combine(coordinator.serviceBound, coordinator.monitorServiceRunning) { bound, mon -> bound to mon },
        repository.observeFocusSessions()
    ) { managed, perms, focusProg, enforcementFlags, focusHistory ->
        Tuple5(managed, perms, focusProg, enforcementFlags, focusHistory)
    }

    private val metaFlow = combine(
        _completedFocusBanner,
        _isInitialized,
        _hasRecoveryPasscode,
        coordinator.recoveryAnomalyReason
    ) { completedBanner, initialized, hasPasscode, anomalyReason ->
        Tuple4(completedBanner, initialized, hasPasscode, anomalyReason)
    }

    val uiState: StateFlow<AppRootUiState> = combine(
        baseDataFlow,
        runtimeFlow,
        metaFlow
    ) { base, runtime, meta ->
        val (prefs, resetCfg, installedApps, allowances, usage7d) = base
        val (managedApps, perms, activeFocus, enforcementFlags, focusHistory) = runtime
        val (isBound, isMonitorRunning) = enforcementFlags
        val (completedBanner, initialized, hasPasscode, anomalyReason) = meta

        val now = System.currentTimeMillis()
        val (greeting, dateLabel) = buildDefaultGreetingAndDate(now)
        val resetFormatted = DurationFormatter.formatResetTime(resetCfg.resetHour, resetCfg.resetMinute)
        val theme = runCatching { ThemeMode.valueOf(prefs.themeMode) }.getOrDefault(ThemeMode.PRECISION_DARK)

        val keys7d = DailyPeriodResolver.recentDayKeys(
            now = Instant.ofEpochMilli(now),
            resetHour = resetCfg.resetHour,
            resetMinute = resetCfg.resetMinute,
            days = 7,
            zoneId = ZoneId.systemDefault()
        )
        val usageByDay = usage7d.groupBy { it.dayKey }
        val dailyBars = keys7d.map { dayKey ->
            val totalSec = usageByDay[dayKey].orEmpty().sumOf { it.totalSeconds }
            DayUsagePoint(
                dayKey = dayKey,
                dayLabel = DurationFormatter.formatShortDayLabel(dayKey),
                totalMinutes = (totalSec / 60L).toInt()
            )
        }
        val previewBars = dailyBars.map {
            DailyPreviewBar(dayKey = it.dayKey, label = it.dayLabel, totalMinutes = it.totalMinutes)
        }

        val allowanceMap = allowances.associateBy { it.packageName }
        val appNameMap = installedApps.associate { it.packageName to it.appName }
        val usageByPkg = usage7d.groupBy { it.packageName }

        var totalAdherenceChecked = 0
        var totalAdherencePassed = 0
        var savedFromLimitsEstimate = 0

        val breakdowns = usageByPkg.map { (pkg, records) ->
            val allowance = allowanceMap[pkg]
            val limitMin = allowance?.dailyLimitMinutes
            var withinDays = 0
            if (limitMin != null) {
                for (rec in records) {
                    totalAdherenceChecked++
                    val usedMin = (rec.totalSeconds / 60L).toInt()
                    if (usedMin <= limitMin + 1) {
                        withinDays++
                        totalAdherencePassed++
                    }
                    if (usedMin >= limitMin && allowance.autoRestrict) {
                        // Conservative documented estimate: 15m per enforced limit-cap day
                        savedFromLimitsEstimate += 15
                    }
                }
            }
            AppUsageBreakdown(
                packageName = pkg,
                appName = appNameMap[pkg] ?: pkg,
                weeklyMinutes = (records.sumOf { it.totalSeconds } / 60L).toInt(),
                dailyAllowanceMinutes = limitMin,
                withinAllowanceDays = withinDays,
                recordedDays = records.size
            )
        }.sortedByDescending { it.weeklyMinutes }

        val completedFocusMinutes = focusHistory
            .filter { it.status == FocusSessionStatus.COMPLETED.name }
            .sumOf { (it.targetDurationSeconds / 60L).toInt() }

        val adherencePct = if (totalAdherenceChecked > 0) {
            ((totalAdherencePassed * 100f) / totalAdherenceChecked).toInt().coerceIn(0, 100)
        } else null

        val dateRange = if (keys7d.isNotEmpty()) "${keys7d.first()} – ${keys7d.last()}" else "Last 7 days"

        val monitoringStatus = when {
            !perms.canMonitorUsage -> UsageMonitoringStatus.PERMISSION_MISSING
            usage7d.isEmpty() -> UsageMonitoringStatus.DELAYED_OR_NO_DATA
            else -> UsageMonitoringStatus.ACTIVE
        }

        AppRootUiState(
            isInitialized = initialized,
            onboardingCompleted = prefs.onboardingCompleted,
            themeMode = theme,
            managedApps = managedApps,
            installedEntities = installedApps,
            permissions = perms,
            isAccessibilityBound = isBound,
            isMonitorServiceRunning = isMonitorRunning,
            homeUiState = HomeUiState(
                greeting = greeting,
                dateLabel = dateLabel,
                managedApps = managedApps,
                permissions = perms,
                activeFocus = activeFocus,
                weeklyPreview = previewBars,
                resetTimeFormatted = resetFormatted
            ),
            insightsUiState = InsightsUiState(
                dateRangeLabel = dateRange,
                dailyHistory = dailyBars,
                appBreakdowns = breakdowns,
                focusHistory = focusHistory,
                adherencePercent = adherencePct,
                estimatedTimeSavedMinutes = completedFocusMinutes + savedFromLimitsEstimate,
                permissions = perms
            ),
            settingsUiState = SettingsUiState(
                resetHour = resetCfg.resetHour,
                resetMinute = resetCfg.resetMinute,
                timezoneId = resetCfg.timezoneId,
                themeMode = theme,
                notificationsEnabled = prefs.notificationsEnabled,
                permissions = perms,
                appVersionName = BuildConfig.VERSION_NAME,
                hasRecoveryPasscode = hasPasscode
            ),
            securityUiState = SecurityCentreUiState(
                permissions = perms,
                isAccessibilityServiceBound = isBound,
                monitoringStatus = monitoringStatus,
                keystoreHealth = keystoreCrypto.checkHealth(),
                recoveryAnomalyReason = anomalyReason,
                isMonitorServiceRunning = isMonitorRunning
            ),
            focusHistory = focusHistory,
            activeFocus = activeFocus,
            completedFocusBanner = completedBanner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppRootUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultsInitialized()
            coordinator.computeCurrentSnapshots()
            _isInitialized.value = true
            usageMonitor.syncInstalledLaunchableApps()
            coordinator.refreshAll()
            app.syncMonitorServiceState()
        }

        // Wall-clock focus timer ticker (updates every 1s only while RUNNING)
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val current = coordinator.activeFocusProgress.value
                if (current != null && current.status == FocusSessionStatus.RUNNING) {
                    val prevId = current.sessionId
                    val updated = coordinator.reconcileActiveFocusSession()
                    if (updated?.status == FocusSessionStatus.COMPLETED) {
                        val latest = repository.getFocusSessionsOnce().firstOrNull { it.sessionId == prevId }
                        _completedFocusBanner.value = latest
                        coordinator.refreshAll()
                        app.syncMonitorServiceState()
                    }
                }
            }
        }
    }

    fun onAppResumed() {
        viewModelScope.launch {
            val config = repository.getResetConfigOnce()
            val decision = ResetScheduleCalculator.evaluate(
                nowEpochMs = System.currentTimeMillis(),
                resetHour = config.resetHour,
                resetMinute = config.resetMinute,
                lastResetDayKey = config.lastResetDayKey
            )
            if (decision.resetRequired) {
                repository.markResetCompleted(decision.currentDayKey)
            }
            coordinator.refreshAll()
            app.syncMonitorServiceState()
        }
    }

    fun syncInstalledApps() {
        viewModelScope.launch {
            usageMonitor.syncInstalledLaunchableApps()
            coordinator.refreshAll()
            app.syncMonitorServiceState()
            _events.emit(UiEvent.Message("Installed applications synced."))
        }
    }

    fun toggleAppSelection(packageName: String, appName: String, selected: Boolean) {
        viewModelScope.launch {
            when (val res = repository.setApplicationSelected(packageName, appName, selected)) {
                is ValidationResult.Invalid -> _events.emit(UiEvent.Message(res.message))
                ValidationResult.Valid -> {
                    coordinator.refreshAll()
                    app.syncMonitorServiceState()
                    val msg = if (selected) "$appName added (30m default allowance)." else "$appName removed."
                    _events.emit(UiEvent.Message(msg))
                }
            }
        }
    }

    fun saveAllowance(
        packageName: String,
        appName: String,
        limitMinutes: Int,
        activeDaysMask: Int,
        isPaused: Boolean,
        autoRestrict: Boolean,
        cooldownMinutes: Int,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            when (
                val res = repository.saveAllowance(
                    packageName = packageName,
                    appName = appName,
                    dailyLimitMinutes = limitMinutes,
                    activeDaysMask = activeDaysMask,
                    isPaused = isPaused,
                    autoRestrict = autoRestrict,
                    recoveryCooldownMinutes = cooldownMinutes
                )
            ) {
                is ValidationResult.Invalid -> _events.emit(UiEvent.Message(res.message))
                ValidationResult.Valid -> {
                    coordinator.refreshAll()
                    app.syncMonitorServiceState()
                    _events.emit(UiEvent.Message("Saved ${DurationFormatter.formatMinutes(limitMinutes)} limit for $appName."))
                    onSaved()
                }
            }
        }
    }

    suspend fun getAllowanceEditorArgs(packageName: String): AllowanceEditorArgs? {
        val snap = coordinator.managedApps.value.firstOrNull { it.packageName == packageName }
            ?: return null
        val allow = repository.getAllowancesOnce().firstOrNull { it.packageName == packageName }
        val reset = repository.getResetConfigOnce()
        return AllowanceEditorArgs(
            packageName = snap.packageName,
            appName = snap.appName,
            dailyLimitMinutes = allow?.dailyLimitMinutes ?: snap.dailyAllowanceMinutes,
            activeDaysMask = allow?.activeDaysMask ?: snap.activeDaysMask,
            isPaused = allow?.isPaused ?: snap.isPaused,
            autoRestrict = allow?.autoRestrict ?: true,
            recoveryCooldownMinutes = allow?.recoveryCooldownMinutes ?: 5,
            consumedSecondsToday = snap.consumedSeconds,
            resetTimeFormatted = DurationFormatter.formatResetTime(reset.resetHour, reset.resetMinute)
        )
    }

    fun buildRestrictionPreview(packageName: String): RestrictionScreenModel? {
        val snap = coordinator.managedApps.value.firstOrNull { it.packageName == packageName } ?: return null
        val reset = uiState.value.settingsUiState
        val allow = latestAllowancesByPkg[packageName]
        val reason = when (snap.restrictionState) {
            RestrictionEngineState.RESTRICTION_ACTIVE ->
                if (uiState.value.activeFocus?.selectedPackages?.contains(packageName) == true && snap.remainingSeconds > 0L) {
                    LockScreenReason.FOCUS_SESSION_ACTIVE
                } else {
                    LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED
                }
            RestrictionEngineState.PERMISSION_REQUIRED -> LockScreenReason.PERMISSION_REVOKED
            RestrictionEngineState.RESTRICTION_REQUESTED -> LockScreenReason.RESTRICTION_NOT_CONFIRMED
            RestrictionEngineState.RESTRICTION_FAILED -> LockScreenReason.RESTRICTION_REQUEST_FAILED
            RestrictionEngineState.RECOVERY_REQUIRED -> LockScreenReason.RECOVERY_REQUIRED
            else -> LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED
        }
        val window = DailyPeriodResolver.resolveWindow(
            now = Instant.now(),
            resetHour = reset.resetHour,
            resetMinute = reset.resetMinute
        )
        return RestrictionScreenModel(
            packageName = snap.packageName,
            appName = snap.appName,
            reason = reason,
            engineState = snap.restrictionState,
            nextResetFormatted = DurationFormatter.formatResetTime(reset.resetHour, reset.resetMinute),
            remainingLockSeconds = ((window.nextResetEpochMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L),
            dailyAllowanceMinutes = snap.dailyAllowanceMinutes,
            consumedMinutes = (snap.consumedSeconds / 60L).toInt(),
            recoveryCooldownMinutes = allow?.recoveryCooldownMinutes ?: 5,
            requiresRecoveryPasscode = _hasRecoveryPasscode.value
        )
    }

    fun executeDeliberateRecovery(packageName: String) {
        viewModelScope.launch {
            val allow = repository.getAllowancesOnce().firstOrNull { it.packageName == packageName }
            coordinator.applyDeliberateRecoveryPause(packageName, allow?.recoveryCooldownMinutes ?: 5)
            _events.emit(UiEvent.Message("Temporary recovery pause active."))
        }
    }

    fun startFocusSession(durationMinutes: Int, selectedPackages: List<String>) {
        viewModelScope.launch {
            val result = repository.startFocusSession(
                label = "${durationMinutes}m Focus Session",
                durationMinutes = durationMinutes,
                selectedPackages = selectedPackages
            )
            result.onSuccess { session ->
                _completedFocusBanner.value = null
                coordinator.refreshAll()
                app.syncMonitorServiceState()
                ResetWorkScheduler.scheduleFocusCompletion(app, session.targetDurationSeconds * 1000L)
                _events.emit(UiEvent.Message("Focus session started."))
            }.onFailure { err ->
                _events.emit(UiEvent.Message(err.message ?: "Unable to start focus session."))
            }
        }
    }

    fun startQuick25mFocus() {
        val selected = coordinator.managedApps.value.filter { it.isSelected }.map { it.packageName }
        if (selected.isEmpty()) {
            viewModelScope.launch {
                _events.emit(UiEvent.Message("Select at least one app to restrict during your Focus session."))
            }
            return
        }
        startFocusSession(25, selected)
    }

    fun pauseFocusSession() {
        viewModelScope.launch {
            coordinator.pauseActiveFocusSession()
            ResetWorkScheduler.cancelFocusCompletion(app)
        }
    }

    fun resumeFocusSession() {
        viewModelScope.launch {
            coordinator.resumeActiveFocusSession()
            app.syncMonitorServiceState()
            val remainingSec = coordinator.activeFocusProgress.value?.remainingSeconds ?: 0L
            if (remainingSec > 0L) {
                ResetWorkScheduler.scheduleFocusCompletion(app, remainingSec * 1000L)
            }
        }
    }

    fun cancelFocusSession() {
        viewModelScope.launch {
            coordinator.cancelActiveFocusSession()
            app.syncMonitorServiceState()
            ResetWorkScheduler.cancelFocusCompletion(app)
        }
    }

    fun resolveRecoveryIssues() {
        viewModelScope.launch {
            coordinator.resolveRecoveryIssues()
            _events.emit(UiEvent.Message("Recovery review completed and enforcement reconciled."))
        }
    }

    fun saveRecoveryPasscode(passcode: String): Boolean {
        val saved = app.recoveryStore.saveRecoveryPasscode(passcode)
        if (saved) {
            _hasRecoveryPasscode.value = true
            viewModelScope.launch {
                repository.updatePreferences(recoveryPasscodeEnabled = true)
                _events.emit(UiEvent.Message("Recovery passcode enabled."))
            }
        }
        return saved
    }

    fun clearRecoveryPasscode() {
        app.recoveryStore.clearRecoveryPasscode()
        _hasRecoveryPasscode.value = false
        viewModelScope.launch {
            repository.updatePreferences(recoveryPasscodeEnabled = false)
            _events.emit(UiEvent.Message("Recovery passcode disabled."))
        }
    }

    fun verifyRecoveryPasscode(candidate: String): Boolean =
        app.recoveryStore.verifyRecoveryPasscode(candidate)

    fun dismissFocusCompletion() {
        _completedFocusBanner.value = null
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.updatePreferences(onboardingCompleted = true)
            coordinator.refreshAll()
        }
    }

    fun updateResetTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            when (val res = repository.updateResetSchedule(hour, minute)) {
                is ValidationResult.Invalid -> _events.emit(UiEvent.Message(res.message))
                ValidationResult.Valid -> {
                    val decision = ResetScheduleCalculator.evaluate(
                        nowEpochMs = System.currentTimeMillis(),
                        resetHour = hour,
                        resetMinute = minute,
                        lastResetDayKey = repository.getResetConfigOnce().lastResetDayKey
                    )
                    ResetWorkScheduler.scheduleNextReset(app, decision.delayUntilNextResetMs)
                    coordinator.refreshAll()
                    _events.emit(UiEvent.Message("Daily reset updated to ${DurationFormatter.formatResetTime(hour, minute)}."))
                }
            }
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.updatePreferences(themeMode = mode) }
    }

    fun toggleNotifications(enabled: Boolean) {
        viewModelScope.launch { repository.updatePreferences(notificationsEnabled = enabled) }
    }

    fun exportAllData() {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) {
                val jsonPayload = repository.exportAllAsJson()
                val exportsDir = File(app.cacheDir, "exports").apply { mkdirs() }
                val outFile = File(exportsDir, "focus_lock_export_${System.currentTimeMillis()}.json")
                outFile.writeText(jsonPayload)
                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", outFile)
            }
            _events.emit(UiEvent.ShareExportFile(uri))
        }
    }

    fun permanentlyDeleteAllData() {
        viewModelScope.launch {
            ResetWorkScheduler.cancelFocusCompletion(app)
            withContext(Dispatchers.IO) {
                repository.permanentlyDeleteAllData()
                app.recoveryStore.clearAll()
                coordinator.clearEphemeralCaches()
                File(app.cacheDir, "exports").deleteRecursively()
                usageMonitor.syncInstalledLaunchableApps()
                coordinator.refreshAll()
                app.syncMonitorServiceState()
            }
            _hasRecoveryPasscode.value = false
            _completedFocusBanner.value = null
            _events.emit(UiEvent.Message("All local FOCUS LOCK data has been permanently deleted."))
        }
    }

    fun createUsageAccessIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createOverlaySettingsIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${app.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createAccessibilityIntent(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createNotificationSettingsIntent(): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createAppDetailsIntent(): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", app.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

private data class Tuple4<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

private data class Tuple5<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
