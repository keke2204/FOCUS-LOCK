package com.focuslock.enforcement.usagemonitor

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.focuslock.core.common.model.PermissionGrantState
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.common.model.PermissionType
import com.focuslock.core.common.model.UsageMonitoringStatus
import com.focuslock.core.common.time.DailyPeriodResolver
import com.focuslock.core.database.entity.PermissionStatusEntity
import com.focuslock.core.database.entity.UsageIntervalEntity
import com.focuslock.core.database.repository.FocusLockDataRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

data class UsageCollectionResult(
    val status: UsageMonitoringStatus,
    val dayKey: String,
    val totalsByPackageSeconds: Map<String, Long>,
    val collectedAtEpochMs: Long
)

class AndroidPermissionInspector(
    private val context: Context,
    private val accessibilityServiceClassName: String
) {
    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isAccessibilityServiceEnabled(): Boolean {
        val enabled = runCatching {
            Settings.Secure.getInt(
                context.contentResolver,
                Settings.Secure.ACCESSIBILITY_ENABLED,
                0
            ) == 1
        }.getOrDefault(false)
        if (!enabled) return false

        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val expectedComponent = ComponentName(context.packageName, accessibilityServiceClassName)
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentString = splitter.next()
            val component = ComponentName.unflattenFromString(componentString)
            if (component == expectedComponent) {
                return true
            }
        }
        return false
    }

    fun hasOverlayPermission(): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun currentOverview(nowMs: Long = System.currentTimeMillis()): PermissionOverview {
        return PermissionOverview(
            usageAccess = if (hasUsageAccess()) {
                PermissionGrantState.GRANTED
            } else {
                PermissionGrantState.NOT_GRANTED
            },
            accessibilityService = if (isAccessibilityServiceEnabled()) {
                PermissionGrantState.GRANTED
            } else {
                PermissionGrantState.NOT_GRANTED
            },
            notifications = if (hasNotificationPermission()) {
                PermissionGrantState.GRANTED
            } else {
                PermissionGrantState.NOT_GRANTED
            },
            checkedAtEpochMs = nowMs,
            displayOverApps = if (hasOverlayPermission()) {
                PermissionGrantState.GRANTED
            } else {
                PermissionGrantState.NOT_GRANTED
            }
        )
    }
}

class AndroidUsageMonitor(
    private val context: Context,
    private val repository: FocusLockDataRepository,
    private val permissionInspector: AndroidPermissionInspector,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() }
) {
    /**
     * Discovers user-launchable installed applications while explicitly excluding
     * FOCUS LOCK itself and essential system dialer/emergency components.
     */
    suspend fun syncInstalledLaunchableApps(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val excludedPackages = setOf(
            context.packageName,
            "com.android.dialer",
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.android.incallui",
            "com.samsung.android.incallui",
            "com.android.server.telecom",
            "com.android.emergency",
            "com.android.settings"
        )

        val apps = resolved
            .asSequence()
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg in excludedPackages) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrBlank() } ?: pkg
                pkg to label
            }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
            .toList()

        repository.syncInstalledApplications(apps)
        apps
    }

    suspend fun collectTodayUsage(trackedPackages: Set<String>? = null): UsageCollectionResult =
        withContext(Dispatchers.IO) {
            val now = clockMs()
            val resetConfig = repository.getResetConfigOnce()
            val zone = zoneProvider()
            val window = DailyPeriodResolver.resolveWindow(
                now = Instant.ofEpochMilli(now),
                resetHour = resetConfig.resetHour,
                resetMinute = resetConfig.resetMinute,
                zoneId = zone
            )

            val overview = permissionInspector.currentOverview(now)
            persistPermissionSnapshot(overview, now)

            if (!overview.canMonitorUsage) {
                return@withContext UsageCollectionResult(
                    status = UsageMonitoringStatus.PERMISSION_MISSING,
                    dayKey = window.dayKey,
                    totalsByPackageSeconds = emptyMap(),
                    collectedAtEpochMs = now
                )
            }

            val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return@withContext UsageCollectionResult(
                    status = UsageMonitoringStatus.UNAVAILABLE,
                    dayKey = window.dayKey,
                    totalsByPackageSeconds = emptyMap(),
                    collectedAtEpochMs = now
                )

            // Look back 6 hours prior to periodStart so apps opened before reset boundary
            // and paused after reset boundary have their intra-day segment accurately attributed.
            val queryStart = (window.periodStartEpochMs - 6 * 3600_000L).coerceAtLeast(0L)
            val usageEvents = runCatching {
                usageStatsManager.queryEvents(queryStart, now)
            }.getOrNull() ?: return@withContext UsageCollectionResult(
                status = UsageMonitoringStatus.UNAVAILABLE,
                dayKey = window.dayKey,
                totalsByPackageSeconds = emptyMap(),
                collectedAtEpochMs = now
            )

            val samples = mutableListOf<UsageEventSample>()
            val event = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                val kind = when {
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED -> UsageEventKind.ACTIVITY_RESUMED
                    event.eventType == UsageEvents.Event.ACTIVITY_PAUSED -> UsageEventKind.ACTIVITY_PAUSED
                    event.eventType == UsageEvents.Event.ACTIVITY_STOPPED -> UsageEventKind.ACTIVITY_STOPPED
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                        (event.eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE ||
                            event.eventType == UsageEvents.Event.DEVICE_SHUTDOWN) -> UsageEventKind.SCREEN_OFF
                    else -> null
                } ?: continue

                val pkg = if (kind == UsageEventKind.SCREEN_OFF) {
                    event.packageName.orEmpty()
                } else {
                    event.packageName ?: continue
                }

                samples += UsageEventSample(
                    packageName = pkg,
                    kind = kind,
                    timestampEpochMs = event.timeStamp
                )
            }

            val aggregated = UsageEventAggregator.aggregate(
                events = samples,
                windowStartEpochMs = window.periodStartEpochMs,
                windowEndEpochMs = now,
                trackedPackages = trackedPackages
            )

            val closedIntervals = aggregated.values.flatMap { agg ->
                agg.closedIntervals.map { interval ->
                    UsageIntervalEntity(
                        packageName = interval.packageName,
                        dayKey = window.dayKey,
                        intervalStartEpochMs = interval.startEpochMs,
                        intervalEndEpochMs = interval.endEpochMs,
                        durationSeconds = interval.durationSeconds,
                        recordedAtEpochMs = now
                    )
                }
            }
            if (closedIntervals.isNotEmpty()) {
                repository.recordUsageIntervals(window.dayKey, closedIntervals)
            }

            val directTotals = aggregated.mapValues { (_, agg) ->
                agg.totalSeconds to agg.lastEventEpochMs
            }
            if (directTotals.isNotEmpty()) {
                repository.upsertDailyUsageRecordsDirect(window.dayKey, directTotals)
            }

            UsageCollectionResult(
                status = if (aggregated.isEmpty()) {
                    UsageMonitoringStatus.DELAYED_OR_NO_DATA
                } else {
                    UsageMonitoringStatus.ACTIVE
                },
                dayKey = window.dayKey,
                totalsByPackageSeconds = aggregated.mapValues { it.value.totalSeconds },
                collectedAtEpochMs = now
            )
        }

    /**
     * Queries UsageEvents between [sinceEpochMs] and [nowMs] to detect the latest
     * foreground application package without using an AccessibilityService.
     * Returns null if Usage Access is missing or no resume transition occurred in the window.
     */
    fun detectForegroundPackageInWindow(sinceEpochMs: Long, nowMs: Long): Pair<String, Long>? {
        if (!permissionInspector.hasUsageAccess() || nowMs <= sinceEpochMs) return null
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val events = runCatching { usageStatsManager.queryEvents(sinceEpochMs, nowMs) }.getOrNull()
            ?: return null

        val event = UsageEvents.Event()
        var latestResumedPkg: String? = null
        var latestResumedTs = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    val pkg = event.packageName
                    if (!pkg.isNullOrBlank() && event.timeStamp >= latestResumedTs) {
                        latestResumedPkg = pkg
                        latestResumedTs = event.timeStamp
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (event.packageName == latestResumedPkg && event.timeStamp >= latestResumedTs) {
                        latestResumedPkg = null
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                (event.eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE ||
                    event.eventType == UsageEvents.Event.DEVICE_SHUTDOWN) &&
                event.timeStamp >= latestResumedTs
            ) {
                latestResumedPkg = null
            }
        }
        return latestResumedPkg?.let { it to latestResumedTs }
    }

    private suspend fun persistPermissionSnapshot(overview: PermissionOverview, now: Long) {
        val items = listOf(
            PermissionStatusEntity(
                permissionType = PermissionType.USAGE_ACCESS.name,
                grantState = overview.usageAccess.name,
                lastCheckedEpochMs = now,
                lastChangedEpochMs = now
            ),
            PermissionStatusEntity(
                permissionType = PermissionType.DISPLAY_OVER_APPS.name,
                grantState = overview.displayOverApps.name,
                lastCheckedEpochMs = now,
                lastChangedEpochMs = now
            ),
            PermissionStatusEntity(
                permissionType = PermissionType.ACCESSIBILITY_SERVICE.name,
                grantState = overview.accessibilityService.name,
                lastCheckedEpochMs = now,
                lastChangedEpochMs = now
            ),
            PermissionStatusEntity(
                permissionType = PermissionType.POST_NOTIFICATIONS.name,
                grantState = overview.notifications.name,
                lastCheckedEpochMs = now,
                lastChangedEpochMs = now
            )
        )
        repository.updatePermissionStatuses(items)
    }
}
