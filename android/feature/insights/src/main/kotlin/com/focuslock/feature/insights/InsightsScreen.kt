package com.focuslock.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focuslock.core.common.format.DurationFormatter
import com.focuslock.core.common.model.FocusSessionStatus
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.database.entity.FocusSessionEntity
import com.focuslock.core.designsystem.components.BadgeTone
import com.focuslock.core.designsystem.components.FocusLockAppIcon
import com.focuslock.core.designsystem.components.FocusLockCard
import com.focuslock.core.designsystem.components.FocusLockDivider
import com.focuslock.core.designsystem.components.FocusLockEmptyState
import com.focuslock.core.designsystem.components.FocusLockMessageBanner
import com.focuslock.core.designsystem.components.FocusLockProgressBar
import com.focuslock.core.designsystem.components.FocusLockSectionHeader
import com.focuslock.core.designsystem.components.FocusLockStatusBadge
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors

data class DayUsagePoint(
    val dayKey: String,
    val dayLabel: String,
    val totalMinutes: Int
)

data class AppUsageBreakdown(
    val packageName: String,
    val appName: String,
    val weeklyMinutes: Int,
    val dailyAllowanceMinutes: Int?,
    val withinAllowanceDays: Int,
    val recordedDays: Int
)

data class InsightsUiState(
    val dateRangeLabel: String,
    val dailyHistory: List<DayUsagePoint>,
    val appBreakdowns: List<AppUsageBreakdown>,
    val focusHistory: List<FocusSessionEntity>,
    val adherencePercent: Int?,
    val estimatedTimeSavedMinutes: Int,
    val permissions: PermissionOverview
)

@Composable
fun InsightsScreen(
    state: InsightsUiState,
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFocusLockColors.current
    val totalWeeklyMinutes = state.dailyHistory.sumOf { it.totalMinutes }
    val activeDaysCount = state.dailyHistory.count { it.totalMinutes > 0 }
    val avgDailyMinutes = if (activeDaysCount > 0) totalWeeklyMinutes / activeDaysCount else 0

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(
            horizontal = FocusLockSpacing.HorizontalScreenPadding,
            vertical = FocusLockSpacing.Standard
        ),
        verticalArrangement = Arrangement.spacedBy(FocusLockSpacing.Section)
    ) {
        item {
            FocusLockSectionHeader(
                title = "Insights",
                subtitle = "Recorded device usage • ${state.dateRangeLabel}"
            )
        }

        if (!state.permissions.canMonitorUsage) {
            item {
                FocusLockMessageBanner(
                    title = "Usage Access required for analytics",
                    body = "Charts display only verified recorded data. Grant Usage Access to populate daily usage trends.",
                    tone = BadgeTone.WARNING,
                    actionLabel = "Grant Usage Access",
                    onAction = onOpenPermissions
                )
            }
        }

        // Top KPI Row
        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        InsightStat(
                            label = "7-DAY TOTAL",
                            value = DurationFormatter.formatMinutes(totalWeeklyMinutes)
                        )
                        InsightStat(
                            label = "DAILY AVG",
                            value = DurationFormatter.formatMinutes(avgDailyMinutes)
                        )
                        InsightStat(
                            label = "ADHERENCE",
                            value = state.adherencePercent?.let { "$it%" } ?: "--"
                        )
                    }

                    FocusLockDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Estimated time saved",
                                    style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.primaryText
                                )
                                FocusLockStatusBadge(label = "ESTIMATE", tone = BadgeTone.NEUTRAL)
                            }
                            Text(
                                text = "Calculated solely from completed focus session minutes plus days where active restrictions kept apps at their configured limit.",
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = DurationFormatter.formatMinutes(state.estimatedTimeSavedMinutes),
                            style = FocusLockTextStyles.ScreenTitle,
                            color = colors.primaryAccent
                        )
                    }
                }
            }
        }

        // 7-Day Trend Bar Chart (Real Recorded Data Only)
        item {
            FocusLockSectionHeader(
                title = "Daily usage history",
                subtitle = "Unit: minutes per daily reset period (${state.dateRangeLabel})"
            )
        }

        item {
            FocusLockCard {
                if (state.dailyHistory.isEmpty() || state.dailyHistory.all { it.totalMinutes == 0 }) {
                    Text(
                        text = "No usage data recorded yet for this 7-day range.",
                        style = FocusLockTextStyles.Body,
                        color = colors.secondaryText
                    )
                } else {
                    val maxMin = (state.dailyHistory.maxOfOrNull { it.totalMinutes } ?: 1).coerceAtLeast(1)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Peak day: ${DurationFormatter.formatMinutes(maxMin)}",
                            style = FocusLockTextStyles.Metadata,
                            color = colors.secondaryText
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            state.dailyHistory.forEach { point ->
                                val ratio = (point.totalMinutes.toFloat() / maxMin.toFloat()).coerceIn(0.04f, 1f)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics {
                                            contentDescription = "${point.dayKey}: ${point.totalMinutes} minutes"
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    Text(
                                        text = "${point.totalMinutes}m",
                                        style = FocusLockTextStyles.Metadata,
                                        color = colors.secondaryText
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(22.dp)
                                            .height((86f * ratio).dp)
                                            .background(
                                                color = if (point.totalMinutes > 0) colors.primaryAccent else colors.elevatedSurface,
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = point.dayLabel,
                                        style = FocusLockTextStyles.Metadata,
                                        color = colors.secondaryText
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Most-used & App-wise Breakdown
        item {
            FocusLockSectionHeader(
                title = "Application breakdown",
                subtitle = "7-day cumulative usage by app"
            )
        }

        if (state.appBreakdowns.isEmpty()) {
            item {
                FocusLockEmptyState(
                    title = "No app-level records yet",
                    description = "Once tracked applications accumulate foreground usage, their breakdown and allowance adherence appear here."
                )
            }
        } else {
            val maxAppMinutes = (state.appBreakdowns.maxOfOrNull { it.weeklyMinutes } ?: 1).coerceAtLeast(1)
            items(state.appBreakdowns, key = { it.packageName }) { item ->
                FocusLockCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FocusLockAppIcon(
                                packageName = item.packageName,
                                appName = item.appName,
                                size = 36.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.appName,
                                    style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = colors.primaryText
                                )
                                Text(
                                    text = item.dailyAllowanceMinutes?.let {
                                        "Allowance: ${DurationFormatter.formatMinutes(it)}/day • Within limit ${item.withinAllowanceDays}/${item.recordedDays} days"
                                    } ?: "Unrestricted app",
                                    style = FocusLockTextStyles.Metadata,
                                    color = colors.secondaryText
                                )
                            }
                            Text(
                                text = DurationFormatter.formatMinutes(item.weeklyMinutes),
                                style = FocusLockTextStyles.TabularMetric,
                                color = colors.primaryText
                            )
                        }
                        FocusLockProgressBar(
                            progress = item.weeklyMinutes.toFloat() / maxAppMinutes.toFloat(),
                            height = 5.dp,
                            fillColor = colors.primaryAccent
                        )
                    }
                }
            }
        }

        // Focus Session History
        item {
            FocusLockSectionHeader(
                title = "Focus session history",
                subtitle = "${state.focusHistory.count { it.status == FocusSessionStatus.COMPLETED.name }} completed"
            )
        }

        if (state.focusHistory.isEmpty()) {
            item {
                FocusLockEmptyState(
                    title = "No focus sessions recorded",
                    description = "Start a Focus Mode session to track dedicated distraction-free intervals."
                )
            }
        } else {
            items(state.focusHistory.take(10), key = { it.sessionId }) { session ->
                FocusLockCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = session.label,
                                style = FocusLockTextStyles.BodyLarge,
                                color = colors.primaryText
                            )
                            Text(
                                text = "${DurationFormatter.formatMinutes((session.targetDurationSeconds / 60L).toInt())} • " +
                                    DurationFormatter.formatDateHeader(session.startedAtEpochMs),
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                        }
                        FocusLockStatusBadge(
                            label = session.status,
                            tone = if (session.status == FocusSessionStatus.COMPLETED.name) BadgeTone.ACCENT else BadgeTone.NEUTRAL
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun InsightStat(label: String, value: String) {
    val colors = LocalFocusLockColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = FocusLockTextStyles.Metadata,
            color = colors.secondaryText
        )
        Text(
            text = value,
            style = FocusLockTextStyles.SectionTitle,
            color = colors.primaryText
        )
    }
}
