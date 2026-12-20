package com.focuslock.core.common.format

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object DurationFormatter {

    fun formatTimerMmSs(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatCompactMinutes(totalSeconds: Long): String {
        val safeMinutes = (totalSeconds.coerceAtLeast(0L) + 30L) / 60L
        return formatMinutes(safeMinutes.toInt())
    }

    fun formatFloorMinutes(totalSeconds: Long): String {
        val safeMinutes = totalSeconds.coerceAtLeast(0L) / 60L
        return formatMinutes(safeMinutes.toInt())
    }

    fun formatMinutes(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }

    fun formatMinutesReadable(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours > 0 && mins > 0 -> "$hours hr $mins min"
            hours > 0 -> "$hours hr"
            safe == 1 -> "1 minute"
            else -> "$mins minutes"
        }
    }

    fun formatResetTime(hour: Int, minute: Int): String {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val amPm = if (h < 12) "AM" else "PM"
        val displayHour = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return String.format(Locale.US, "%d:%02d %s", displayHour, m, amPm)
    }

    fun formatDateHeader(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val zdt = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        return zdt.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH))
    }

    fun formatShortDayLabel(dayKey: String): String {
        return runCatching {
            val date = java.time.LocalDate.parse(dayKey)
            date.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH))
        }.getOrDefault(dayKey)
    }

    fun greetingForHour(zonedDateTime: ZonedDateTime): String {
        return when (zonedDateTime.hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Stay disciplined"
        }
    }
}
