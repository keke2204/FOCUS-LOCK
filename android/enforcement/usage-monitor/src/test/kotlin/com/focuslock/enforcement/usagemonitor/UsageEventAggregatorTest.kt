package com.focuslock.enforcement.usagemonitor

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageEventAggregatorTest {

    @Test
    fun `aggregates Instagram 6 minute usage and clamps sessions across reset boundary`() {
        val windowStart = 1_000_000L
        val windowEnd = windowStart + 600_000L // 10 min window

        val events = listOf(
            // Session started 2 min BEFORE windowStart and paused 4 min AFTER windowStart -> 4 min in today's window
            UsageEventSample("com.instagram.android", UsageEventKind.ACTIVITY_RESUMED, windowStart - 120_000L),
            UsageEventSample("com.instagram.android", UsageEventKind.ACTIVITY_PAUSED, windowStart + 240_000L),
            // Duplicate RESUMED followed by another 2 min session -> total 6 min (360s)
            UsageEventSample("com.instagram.android", UsageEventKind.ACTIVITY_RESUMED, windowStart + 300_000L),
            UsageEventSample("com.instagram.android", UsageEventKind.ACTIVITY_RESUMED, windowStart + 310_000L),
            UsageEventSample("com.instagram.android", UsageEventKind.ACTIVITY_PAUSED, windowStart + 420_000L)
        )

        val result = UsageEventAggregator.aggregate(
            events = events,
            windowStartEpochMs = windowStart,
            windowEndEpochMs = windowEnd
        )

        val insta = result["com.instagram.android"]!!
        assertEquals(360L, insta.totalSeconds)
        assertEquals(2, insta.closedIntervals.size)
        assertEquals(240L, insta.closedIntervals[0].durationSeconds)
        assertEquals(120L, insta.closedIntervals[1].durationSeconds)
    }

    @Test
    fun `counts active ongoing foreground session up to windowEnd without fabricating past usage`() {
        val windowStart = 5_000_000L
        val windowEnd = windowStart + 180_000L
        val events = listOf(
            UsageEventSample("com.google.android.youtube", UsageEventKind.ACTIVITY_RESUMED, windowStart + 60_000L)
        )

        val result = UsageEventAggregator.aggregate(events, windowStart, windowEnd)
        assertEquals(120L, result["com.google.android.youtube"]?.totalSeconds)
    }

    @Test
    fun `missing pause closes previous package when another app resumes even when filtering tracked packages`() {
        val windowStart = 2_000_000L
        val windowEnd = windowStart + 600_000L
        val events = listOf(
            UsageEventSample("com.instagram.android", UsageEventKind.ACTIVITY_RESUMED, windowStart + 60_000L),
            // No PAUSED event for Instagram; user switched to untracked launcher at +180s
            UsageEventSample("com.android.launcher3", UsageEventKind.ACTIVITY_RESUMED, windowStart + 180_000L),
            UsageEventSample("com.android.launcher3", UsageEventKind.ACTIVITY_PAUSED, windowStart + 300_000L)
        )

        val result = UsageEventAggregator.aggregate(
            events = events,
            windowStartEpochMs = windowStart,
            windowEndEpochMs = windowEnd,
            trackedPackages = setOf("com.instagram.android")
        )

        assertEquals(120L, result["com.instagram.android"]?.totalSeconds)
        assertEquals(1, result.size)
    }

    @Test
    fun `screen off event closes active foreground sessions cleanly`() {
        val windowStart = 3_000_000L
        val windowEnd = windowStart + 600_000L
        val events = listOf(
            UsageEventSample("com.instagram.android", UsageEventKind.ACTIVITY_RESUMED, windowStart + 10_000L),
            UsageEventSample("", UsageEventKind.SCREEN_OFF, windowStart + 70_000L)
        )

        val result = UsageEventAggregator.aggregate(events, windowStart, windowEnd)
        assertEquals(60L, result["com.instagram.android"]?.totalSeconds)
    }
}
