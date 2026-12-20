package com.focuslock.enforcement.resetscheduler

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.focuslock.core.database.repository.FocusLockDataRepository
import com.focuslock.enforcement.restrictionengine.FocusLockEngineCoordinator
import com.focuslock.enforcement.restrictionengine.FocusLockNotificationDispatcher
import java.time.ZoneId
import java.util.concurrent.TimeUnit

interface ResetDependenciesProvider {
    fun dataRepository(): FocusLockDataRepository
    fun engineCoordinator(): FocusLockEngineCoordinator
    fun notificationDispatcher(): FocusLockNotificationDispatcher? = null
}

class DailyResetWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val provider = applicationContext as? ResetDependenciesProvider ?: return Result.failure()
        val repository = provider.dataRepository()
        val coordinator = provider.engineCoordinator()

        val config = repository.getResetConfigOnce()
        val now = System.currentTimeMillis()
        val decision = ResetScheduleCalculator.evaluate(
            nowEpochMs = now,
            resetHour = config.resetHour,
            resetMinute = config.resetMinute,
            lastResetDayKey = config.lastResetDayKey,
            zoneId = ZoneId.systemDefault()
        )

        if (decision.resetRequired) {
            repository.markResetCompleted(decision.currentDayKey)
            provider.notificationDispatcher()?.notifyDailyReset(decision.currentDayKey)
        }
        coordinator.refreshAll()
        ResetWorkScheduler.scheduleNextReset(applicationContext, decision.delayUntilNextResetMs)
        return Result.success()
    }
}

class FocusCompletionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val provider = applicationContext as? ResetDependenciesProvider ?: return Result.failure()
        val coordinator = provider.engineCoordinator()
        coordinator.reconcileActiveFocusSession()
        coordinator.refreshAll()
        return Result.success()
    }
}

object ResetWorkScheduler {
    private const val ONE_TIME_RESET_WORK = "focus_lock_next_daily_reset"
    private const val PERIODIC_RECONCILE_WORK = "focus_lock_periodic_reconcile"
    private const val FOCUS_COMPLETE_WORK = "focus_lock_session_completion"

    private fun workManagerOrNull(context: Context): WorkManager? =
        runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull()

    fun scheduleNextReset(context: Context, delayMs: Long) {
        val workManager = workManagerOrNull(context) ?: return
        val request = OneTimeWorkRequestBuilder<DailyResetWorker>()
            .setInitialDelay(delayMs.coerceAtLeast(60_000L), TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(
            ONE_TIME_RESET_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun ensurePeriodicReconciliation(context: Context) {
        val workManager = workManagerOrNull(context) ?: return
        val periodic = PeriodicWorkRequestBuilder<DailyResetWorker>(6, TimeUnit.HOURS).build()
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_RECONCILE_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            periodic
        )
    }

    fun scheduleFocusCompletion(context: Context, delayMs: Long) {
        val workManager = workManagerOrNull(context) ?: return
        val request = OneTimeWorkRequestBuilder<FocusCompletionWorker>()
            .setInitialDelay(delayMs.coerceAtLeast(1_000L), TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniqueWork(
            FOCUS_COMPLETE_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelFocusCompletion(context: Context) {
        workManagerOrNull(context)?.cancelUniqueWork(FOCUS_COMPLETE_WORK)
    }
}
