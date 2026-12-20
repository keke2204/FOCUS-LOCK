package com.focuslock.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.RestrictionActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Transparent, user-consented AccessibilityService that reacts exclusively to foreground
 * window state changes. Does NOT retrieve window text or intercept keystrokes.
 */
class FocusLockAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastLaunchedPackage: String? = null
    private var lastLaunchedAtMs: Long = 0L

    @Volatile
    private var currentForegroundPackage: String? = null
    private var foregroundMonitorJob: Job? = null

    private val exemptSystemPackages = setOf(
        "com.android.systemui",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = application as FocusLockApplication
        app.coordinator.setAccessibilityServiceBound(true)
        serviceScope.launch {
            app.coordinator.refreshAll()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val foregroundPackage = event.packageName?.toString() ?: return

        if (foregroundPackage != currentForegroundPackage) {
            currentForegroundPackage = foregroundPackage
            foregroundMonitorJob?.cancel()
            foregroundMonitorJob = null
        }

        if (foregroundPackage == packageName || foregroundPackage in exemptSystemPackages) return

        val app = application as FocusLockApplication
        val decision = app.coordinator.evaluateForegroundPackage(foregroundPackage)
        if (decision != null && decision.shouldBlock) {
            launchRestrictionForDecision(app, decision)
        } else {
            // Refresh usage on switch and keep polling lightly while staying in a tracked app
            // so mid-session allowance exhaustion blocks immediately without requiring an app switch.
            foregroundMonitorJob = serviceScope.launch {
                app.coordinator.refreshAll()
                var updated = app.coordinator.evaluateForegroundPackage(foregroundPackage)
                if (updated != null && updated.shouldBlock && currentForegroundPackage == foregroundPackage) {
                    launchRestrictionForDecision(app, updated)
                    return@launch
                }
                while (isActive && currentForegroundPackage == foregroundPackage && app.coordinator.isSelectedPackage(foregroundPackage)) {
                    delay(5_000L)
                    if (currentForegroundPackage != foregroundPackage) break
                    app.coordinator.refreshAll()
                    updated = app.coordinator.evaluateForegroundPackage(foregroundPackage)
                    if (updated != null && updated.shouldBlock && currentForegroundPackage == foregroundPackage) {
                        launchRestrictionForDecision(app, updated)
                        break
                    }
                }
            }
        }
    }

    private fun launchRestrictionForDecision(
        app: FocusLockApplication,
        decision: com.focuslock.enforcement.restrictionengine.ForegroundBlockDecision
    ) {
        val now = System.currentTimeMillis()
        if (lastLaunchedPackage == decision.packageName && (now - lastLaunchedAtMs) < 900L) {
            return
        }
        lastLaunchedPackage = decision.packageName
        lastLaunchedAtMs = now

        val lockIntent = RestrictionActivity.createIntent(
            context = this,
            packageName = decision.packageName,
            appName = decision.appName,
            reasonName = decision.reason.name,
            engineStateName = decision.restrictionState.name,
            nextResetEpochMs = decision.nextResetEpochMs,
            focusRemainingSeconds = decision.focusRemainingSeconds
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            startActivity(lockIntent)
            serviceScope.launch {
                app.coordinator.reportRestrictionLaunchSuccess(decision.packageName)
            }
        } catch (t: Throwable) {
            serviceScope.launch {
                app.coordinator.reportRestrictionLaunchFailure(
                    decision.packageName,
                    t.message ?: t.javaClass.simpleName
                )
            }
        }
    }

    override fun onInterrupt() {
        foregroundMonitorJob?.cancel()
        foregroundMonitorJob = null
    }

    override fun onDestroy() {
        foregroundMonitorJob?.cancel()
        val app = application as FocusLockApplication
        app.coordinator.setAccessibilityServiceBound(false)
        serviceScope.cancel()
        super.onDestroy()
    }
}
