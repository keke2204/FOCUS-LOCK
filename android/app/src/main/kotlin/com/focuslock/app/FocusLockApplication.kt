package com.focuslock.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.focuslock.app.notification.AndroidFocusLockNotificationDispatcher
import com.focuslock.core.database.FocusLockDatabase
import com.focuslock.core.database.repository.FocusLockDataRepository
import com.focuslock.core.security.KeystoreCryptoManager
import com.focuslock.core.security.SecureRecoveryStore
import com.focuslock.enforcement.resetscheduler.ResetDependenciesProvider
import com.focuslock.enforcement.resetscheduler.ResetScheduleCalculator
import com.focuslock.enforcement.resetscheduler.ResetWorkScheduler
import com.focuslock.enforcement.restrictionengine.FocusLockEngineCoordinator
import com.focuslock.enforcement.restrictionengine.FocusLockNotificationDispatcher
import com.focuslock.enforcement.usagemonitor.AndroidPermissionInspector
import com.focuslock.enforcement.usagemonitor.AndroidUsageMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FocusLockApplication : Application(), ResetDependenciesProvider {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: FocusLockDatabase
        private set
    lateinit var repository: FocusLockDataRepository
        private set
    lateinit var keystoreCrypto: KeystoreCryptoManager
        private set
    lateinit var recoveryStore: SecureRecoveryStore
        private set
    lateinit var permissionInspector: AndroidPermissionInspector
        private set
    lateinit var usageMonitor: AndroidUsageMonitor
        private set
    lateinit var notificationDispatcher: AndroidFocusLockNotificationDispatcher
        private set
    lateinit var coordinator: FocusLockEngineCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        database = FocusLockDatabase.create(this)
        repository = FocusLockDataRepository(database)
        keystoreCrypto = KeystoreCryptoManager()
        recoveryStore = SecureRecoveryStore(this, keystoreCrypto)
        permissionInspector = AndroidPermissionInspector(
            context = this,
            accessibilityServiceClassName = "com.focuslock.app.service.FocusLockAccessibilityService"
        )
        usageMonitor = AndroidUsageMonitor(
            context = this,
            repository = repository,
            permissionInspector = permissionInspector
        )
        notificationDispatcher = AndroidFocusLockNotificationDispatcher(
            context = this,
            repository = repository,
            permissionInspector = permissionInspector
        )
        coordinator = FocusLockEngineCoordinator(
            repository = repository,
            usageMonitor = usageMonitor,
            permissionInspector = permissionInspector,
            recoveryStore = recoveryStore,
            notificationDispatcher = notificationDispatcher
        )

        createNotificationChannels()
        ResetWorkScheduler.ensurePeriodicReconciliation(this)

        appScope.launch {
            repository.ensureDefaultsInitialized()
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
            syncMonitorServiceState()
            ResetWorkScheduler.scheduleNextReset(this@FocusLockApplication, decision.delayUntilNextResetMs)
        }
    }

    fun syncMonitorServiceState() {
        val canUseOverlay = permissionInspector.hasUsageAccess() && permissionInspector.hasOverlayPermission()
        val shouldRun = canUseOverlay && coordinator.hasActiveProtections()
        if (shouldRun) {
            runCatching { com.focuslock.app.service.FocusLockMonitorService.start(this) }
        } else {
            com.focuslock.app.service.FocusLockMonitorService.stop(this)
        }
    }

    override fun dataRepository(): FocusLockDataRepository = repository

    override fun engineCoordinator(): FocusLockEngineCoordinator = coordinator

    override fun notificationDispatcher(): FocusLockNotificationDispatcher = notificationDispatcher

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val statusChannel = NotificationChannel(
            CHANNEL_FOCUS_STATUS,
            "Focus & Reset Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Local notifications for active focus sessions, reached allowances, and daily resets."
        }
        val guardChannel = NotificationChannel(
            CHANNEL_MONITOR_GUARD,
            "App Restriction Guard",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Persistent status notification while payment-safe app monitoring is active."
            setShowBadge(false)
        }
        nm.createNotificationChannel(statusChannel)
        nm.createNotificationChannel(guardChannel)
    }

    companion object {
        const val CHANNEL_FOCUS_STATUS = "focus_lock_status"
        const val CHANNEL_MONITOR_GUARD = "focus_lock_monitor_guard"
    }
}
