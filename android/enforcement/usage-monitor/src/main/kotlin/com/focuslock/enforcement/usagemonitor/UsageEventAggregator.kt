package com.focuslock.enforcement.usagemonitor

enum class UsageEventKind {
    ACTIVITY_RESUMED,
    ACTIVITY_PAUSED,
    ACTIVITY_STOPPED,
    SCREEN_OFF
}

data class UsageEventSample(
    val packageName: String,
    val kind: UsageEventKind,
    val timestampEpochMs: Long
)

data class AggregatedInterval(
    val packageName: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationSeconds: Long,
    val isClosed: Boolean
)

data class PackageUsageAggregate(
    val packageName: String,
    val totalSeconds: Long,
    val closedIntervals: List<AggregatedInterval>,
    val lastEventEpochMs: Long
)

/**
 * Pure, deterministic aggregator for UsageStatsManager foreground/background events.
 * Prevents duplicate accounting across overlapping queries and handles cross-boundary
 * sessions cleanly by clamping intervals to [windowStartEpochMs, windowEndEpochMs].
 */
object UsageEventAggregator {

    fun aggregate(
        events: List<UsageEventSample>,
        windowStartEpochMs: Long,
        windowEndEpochMs: Long,
        trackedPackages: Set<String>? = null
    ): Map<String, PackageUsageAggregate> {
        if (windowEndEpochMs <= windowStartEpochMs) return emptyMap()

        val sorted = events
            .asSequence()
            .filter { it.timestampEpochMs <= windowEndEpochMs }
            .sortedBy { it.timestampEpochMs }
            .toList()

        val activeStartByPkg = mutableMapOf<String, Long>()
        val intervalsByPkg = mutableMapOf<String, MutableList<AggregatedInterval>>()
        val lastEventByPkg = mutableMapOf<String, Long>()

        fun closePackageSession(pkg: String, endMs: Long) {
            val startMs = activeStartByPkg.remove(pkg) ?: return
            val clampedStart = maxOf(startMs, windowStartEpochMs)
            val clampedEnd = minOf(endMs, windowEndEpochMs)
            if (clampedEnd > clampedStart) {
                val seconds = (clampedEnd - clampedStart) / 1000L
                if (seconds > 0L) {
                    intervalsByPkg.getOrPut(pkg) { mutableListOf() }.add(
                        AggregatedInterval(
                            packageName = pkg,
                            startEpochMs = clampedStart,
                            endEpochMs = clampedEnd,
                            durationSeconds = seconds,
                            isClosed = true
                        )
                    )
                }
            }
        }

        for (event in sorted) {
            if (event.packageName.isNotBlank()) {
                lastEventByPkg[event.packageName] = maxOf(
                    lastEventByPkg[event.packageName] ?: 0L,
                    event.timestampEpochMs
                )
            }

            when (event.kind) {
                UsageEventKind.ACTIVITY_RESUMED -> {
                    // If another package was left open due to a dropped PAUSED event, close it on transition
                    val otherActive = activeStartByPkg.keys.filter { it != event.packageName }
                    for (otherPkg in otherActive) {
                        closePackageSession(otherPkg, event.timestampEpochMs)
                    }
                    // Only set if not already active to avoid resetting start on duplicate RESUMED
                    activeStartByPkg.putIfAbsent(event.packageName, event.timestampEpochMs)
                }

                UsageEventKind.ACTIVITY_PAUSED,
                UsageEventKind.ACTIVITY_STOPPED -> {
                    closePackageSession(event.packageName, event.timestampEpochMs)
                }

                UsageEventKind.SCREEN_OFF -> {
                    val activePkgs = activeStartByPkg.keys.toList()
                    for (pkg in activePkgs) {
                        closePackageSession(pkg, event.timestampEpochMs)
                    }
                }
            }
        }

        // Account for currently active foreground sessions up to windowEndEpochMs
        val liveExtraSecondsByPkg = mutableMapOf<String, Long>()
        for ((pkg, startMs) in activeStartByPkg) {
            val clampedStart = maxOf(startMs, windowStartEpochMs)
            if (windowEndEpochMs > clampedStart) {
                val seconds = (windowEndEpochMs - clampedStart) / 1000L
                if (seconds > 0L) {
                    liveExtraSecondsByPkg[pkg] = seconds
                    lastEventByPkg[pkg] = maxOf(lastEventByPkg[pkg] ?: 0L, windowEndEpochMs)
                }
            }
        }

        val allPkgs = (intervalsByPkg.keys + liveExtraSecondsByPkg.keys)
            .filter { trackedPackages == null || it in trackedPackages }
        return allPkgs.associateWith { pkg ->
            val closed = intervalsByPkg[pkg].orEmpty()
            val closedSeconds = closed.sumOf { it.durationSeconds }
            val liveSeconds = liveExtraSecondsByPkg[pkg] ?: 0L
            PackageUsageAggregate(
                packageName = pkg,
                totalSeconds = closedSeconds + liveSeconds,
                closedIntervals = closed,
                lastEventEpochMs = lastEventByPkg[pkg] ?: windowEndEpochMs
            )
        }
    }
}
