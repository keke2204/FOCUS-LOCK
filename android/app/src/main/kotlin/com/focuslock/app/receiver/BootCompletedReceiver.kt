package com.focuslock.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.app.FocusLockApplication
import com.focuslock.enforcement.resetscheduler.ResetScheduleCalculator
import com.focuslock.enforcement.resetscheduler.ResetWorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val pending = goAsync()
        val app = context.applicationContext as? FocusLockApplication
        if (app == null) {
            pending.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repository.ensureDefaultsInitialized()
                val config = app.repository.getResetConfigOnce()
                val decision = ResetScheduleCalculator.evaluate(
                    nowEpochMs = System.currentTimeMillis(),
                    resetHour = config.resetHour,
                    resetMinute = config.resetMinute,
                    lastResetDayKey = config.lastResetDayKey
                )
                if (decision.resetRequired) {
                    app.repository.markResetCompleted(decision.currentDayKey)
                }
                app.coordinator.refreshAll()
                app.syncMonitorServiceState()
                ResetWorkScheduler.ensurePeriodicReconciliation(context)
                ResetWorkScheduler.scheduleNextReset(context, decision.delayUntilNextResetMs)
            } finally {
                pending.finish()
            }
        }
    }
}
