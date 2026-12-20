package com.focuslock.app.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.MainActivity
import com.focuslock.app.R
import com.focuslock.app.RestrictionActivity
import com.focuslock.enforcement.restrictionengine.ForegroundBlockDecision
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Payment-safe foreground enforcement guard using UsageStatsManager + SYSTEM_ALERT_WINDOW.
 * Avoids AccessibilityService so UPI / banking apps never flag FOCUS LOCK as an unverified
 * accessibility service. Pauses polling completely when the screen is off for battery efficiency.
 */
class FocusLockMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var screenInteractiveSignal: CompletableDeferred<Unit>? = null

    private var lastLaunchedPackage: String? = null
    private var lastLaunchedAtMs: Long = 0L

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

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    screenInteractiveSignal?.complete(Unit)
                    screenInteractiveSignal = null
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val app = application as FocusLockApplication
        app.coordinator.setMonitorServiceRunning(true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIF_ID, notification, fgsType)

        if (monitorJob?.isActive != true) {
            monitorJob = serviceScope.launch {
                runMonitorLoop()
            }
        }
        return START_STICKY
    }

    private suspend fun runMonitorLoop() {
        val app = application as FocusLockApplication
        val powerManager = getSystemService(PowerManager::class.java)

        var currentForegroundPkg: String? = null
        var eventCursorMs = (System.currentTimeMillis() - 30 * 60_000L).coerceAtLeast(0L)
        var lastUsageRefreshMs = 0L

        while (serviceScope.isActive) {
            if (!app.permissionInspector.hasUsageAccess() || !app.permissionInspector.hasOverlayPermission()) {
                app.coordinator.setMonitorServiceRunning(false)
                app.coordinator.refreshAll()
                stopSelf()
                break
            }

            if (!app.coordinator.hasActiveProtections()) {
                app.coordinator.refreshAll()
                if (!app.coordinator.hasActiveProtections()) {
                    stopSelf()
                    break
                }
            }

            val isInteractive = powerManager?.isInteractive ?: true
            if (!isInteractive) {
                val signal = CompletableDeferred<Unit>()
                screenInteractiveSignal = signal
                if (powerManager?.isInteractive == true) {
                    signal.complete(Unit)
                }
                signal.await()
                eventCursorMs = (System.currentTimeMillis() - 5_000L).coerceAtLeast(0L)
                lastUsageRefreshMs = 0L
                continue
            }

            val now = System.currentTimeMillis()
            val lookbackStart = (eventCursorMs - 1_000L).coerceAtLeast(0L)
            val transition = app.usageMonitor.detectForegroundPackageInWindow(lookbackStart, now)
            if (transition != null) {
                val (pkg, ts) = transition
                currentForegroundPkg = pkg
                eventCursorMs = maxOf(eventCursorMs, ts)
            } else {
                eventCursorMs = maxOf(eventCursorMs, now - 2_000L)
            }

            val pkg = currentForegroundPkg
            if (pkg != null && pkg != packageName && pkg !in exemptSystemPackages) {
                val immediateDecision = app.coordinator.evaluateForegroundPackage(pkg)
                if (immediateDecision != null && immediateDecision.shouldBlock) {
                    launchRestriction(app, immediateDecision)
                } else if (app.coordinator.isSelectedPackage(pkg) && (now - lastUsageRefreshMs) >= 5_000L) {
                    lastUsageRefreshMs = now
                    app.coordinator.refreshAll()
                    val refreshed = app.coordinator.evaluateForegroundPackage(pkg)
                    if (refreshed != null && refreshed.shouldBlock) {
                        launchRestriction(app, refreshed)
                    }
                }
            } else if ((now - lastUsageRefreshMs) >= 30_000L) {
                lastUsageRefreshMs = now
                app.coordinator.refreshAll()
            }

            delay(POLL_INTERVAL_MS)
        }
    }

    private fun launchRestriction(
        app: FocusLockApplication,
        decision: ForegroundBlockDecision
    ) {
        val now = System.currentTimeMillis()
        if (lastLaunchedPackage == decision.packageName && (now - lastLaunchedAtMs) < 500L) {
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

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, FocusLockApplication.CHANNEL_MONITOR_GUARD)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("FOCUS LOCK Guard Active")
            .setContentText("Monitoring configured app allowances locally (payment-safe mode).")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pendingIntent)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        screenInteractiveSignal?.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        val app = application as FocusLockApplication
        app.coordinator.setMonitorServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIF_ID = 4001
        private const val POLL_INTERVAL_MS = 350L
        private const val ACTION_STOP = "com.focuslock.app.action.STOP_MONITOR"

        fun start(context: Context) {
            val intent = Intent(context.applicationContext, FocusLockMonitorService::class.java)
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun stop(context: Context) {
            runCatching {
                context.applicationContext.stopService(
                    Intent(context.applicationContext, FocusLockMonitorService::class.java)
                )
            }
        }
    }
}
