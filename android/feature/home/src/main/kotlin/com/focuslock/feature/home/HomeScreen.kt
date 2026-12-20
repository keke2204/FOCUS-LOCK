package com.focuslock.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import com.focuslock.core.common.model.ManagedAppSnapshot
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.common.model.RestrictionEngineState
import com.focuslock.core.designsystem.components.BadgeTone
import com.focuslock.core.designsystem.components.FocusLockAppIcon
import com.focuslock.core.designsystem.components.FocusLockAppRow
import com.focuslock.core.designsystem.components.FocusLockCard
import com.focuslock.core.designsystem.components.FocusLockDivider
import com.focuslock.core.designsystem.components.FocusLockEmptyState
import com.focuslock.core.designsystem.components.FocusLockMessageBanner
import com.focuslock.core.designsystem.components.FocusLockPrimaryButton
import com.focuslock.core.designsystem.components.FocusLockProgressBar
import com.focuslock.core.designsystem.components.FocusLockSectionHeader
import com.focuslock.core.designsystem.components.FocusLockStatusBadge
import com.focuslock.core.designsystem.components.FocusLockTextButton
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors
import com.focuslock.enforcement.restrictionengine.FocusSessionProgress
import java.time.ZoneId
import java.time.ZonedDateTime

data class DailyPreviewBar(
    val dayKey: String,
    val label: String,
    val totalMinutes: Int
)

data class HomeUiState(
    val greeting: String,
    val dateLabel: String,
    val managedApps: List<ManagedAppSnapshot>,
    val permissions: PermissionOverview,
    val activeFocus: FocusSessionProgress?,
    val weeklyPreview: List<DailyPreviewBar>,
    val resetTimeFormatted: String,
    val isRefreshing: Boolean = false
) {
    val activeManagedApps: List<ManagedAppSnapshot>
        get() = managedApps.filter { it.isSelected }

    val restrictedApps: List<ManagedAppSnapshot>
        get() = activeManagedApps.filter {
            it.restrictionState == RestrictionEngineState.RESTRICTION_ACTIVE ||
                it.restrictionState == RestrictionEngineState.LIMIT_REACHED ||
                it.restrictionState == RestrictionEngineState.RESTRICTION_REQUESTED
        }

    val totalAllowanceMinutes: Int
        get() = activeManagedApps.filter { !it.isPaused }.sumOf { it.dailyAllowanceMinutes }

    val totalConsumedSeconds: Long
        get() = activeManagedApps.filter { !it.isPaused }.sumOf { it.consumedSeconds }

    val totalRemainingSeconds: Long
        get() = activeManagedApps.filter { !it.isPaused }.sumOf { it.remainingSeconds }
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onStartQuickFocus: () -> Unit,
    onOpenAppAllowance: (String) -> Unit,
    onOpenAppsTab: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenFocusTab: () -> Unit,
    onInspectRestriction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFocusLockColors.current
    val totalAllowanceSeconds = state.totalAllowanceMinutes * 60L
    val usedFraction = if (totalAllowanceSeconds > 0L) {
        (state.totalConsumedSeconds.toFloat() / totalAllowanceSeconds.toFloat()).coerceIn(0f, 1f)
    } else 0f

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = state.dateLabel.uppercase(),
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    Text(
                        text = state.greeting,
                        style = FocusLockTextStyles.ScreenTitle,
                        color = colors.primaryText
                    )
                }
                FocusLockStatusBadge(
                    label = if (state.permissions.isFullyOperational) "PROTECTED" else "SETUP NEEDED",
                    tone = if (state.permissions.isFullyOperational) BadgeTone.ACCENT else BadgeTone.WARNING
                )
            }
        }

        if (!state.permissions.canMonitorUsage || !state.permissions.canEnforceForegroundLock) {
            item {
                val missingText = when {
                    !state.permissions.canMonitorUsage && !state.permissions.canEnforceForegroundLock ->
                        "Usage Access and Display over other apps are not enabled. Real usage and payment-safe automatic locks require these permissions."
                    !state.permissions.canMonitorUsage ->
                        "Usage Access is missing or revoked. FOCUS LOCK cannot collect real device usage until granted."
                    else ->
                        "Display over other apps is disabled. Allowances will be tracked, but restricted apps cannot be locked automatically."
                }
                FocusLockMessageBanner(
                    title = "Action required for full protection",
                    body = missingText,
                    tone = BadgeTone.WARNING,
                    actionLabel = "Review permissions",
                    onAction = onOpenPermissions
                )
            }
        }

        // Hero card: Remaining allowance most prominent
        item {
            FocusLockCard(elevated = false) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "REMAINING ALLOWANCE TODAY",
                            style = FocusLockTextStyles.Metadata,
                            color = colors.secondaryText
                        )
                        Text(
                            text = "Resets ${state.resetTimeFormatted}",
                            style = FocusLockTextStyles.Metadata,
                            color = colors.secondaryText
                        )
                    }

                    val remainingHeroText = if (state.activeManagedApps.isEmpty()) {
                        "--"
                    } else {
                        DurationFormatter.formatFloorMinutes(state.totalRemainingSeconds)
                    }

                    Text(
                        text = remainingHeroText,
                        style = FocusLockTextStyles.LargeTimer,
                        color = when {
                            state.activeManagedApps.isEmpty() -> colors.secondaryText
                            state.totalRemainingSeconds == 0L -> colors.error
                            usedFraction >= 0.8f -> colors.warning
                            else -> colors.primaryAccent
                        },
                        modifier = Modifier.semantics {
                            contentDescription = "Remaining allowance today: $remainingHeroText"
                        }
                    )

                    FocusLockProgressBar(
                        progress = usedFraction,
                        height = 8.dp,
                        accessibilityLabel = "Daily allowance used ${(usedFraction * 100).toInt()} percent"
                    )

                    FocusLockDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricColumn(
                            label = "USED TODAY",
                            value = if (!state.permissions.canMonitorUsage) {
                                "Unavailable"
                            } else {
                                DurationFormatter.formatFloorMinutes(state.totalConsumedSeconds)
                            }
                        )
                        MetricColumn(
                            label = "TOTAL ALLOWANCE",
                            value = DurationFormatter.formatMinutes(state.totalAllowanceMinutes)
                        )
                        MetricColumn(
                            label = "RESTRICTED",
                            value = "${state.restrictedApps.size} apps"
                        )
                    }
                }
            }
        }

        // Quick-start Focus Session or Active Session Status
        item {
            val activeFocus = state.activeFocus
            if (activeFocus != null && (activeFocus.status == FocusSessionStatus.RUNNING || activeFocus.status == FocusSessionStatus.PAUSED)) {
                FocusLockCard(elevated = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = activeFocus.label,
                                style = FocusLockTextStyles.SectionTitle,
                                color = colors.primaryText
                            )
                            FocusLockStatusBadge(
                                label = activeFocus.status.name,
                                tone = BadgeTone.ACCENT
                            )
                        }
                        Text(
                            text = DurationFormatter.formatTimerMmSs(activeFocus.remainingSeconds),
                            style = FocusLockTextStyles.MediumTimer,
                            color = colors.primaryAccent
                        )
                        FocusLockProgressBar(progress = activeFocus.progressFraction, height = 6.dp)
                        FocusLockPrimaryButton(
                            text = "Open Focus Session",
                            onClick = onOpenFocusTab
                        )
                    }
                }
            } else {
                FocusLockPrimaryButton(
                    text = "Quick-start 25m Focus Session",
                    onClick = onStartQuickFocus
                )
            }
        }

        // Currently Restricted Applications
        if (state.restrictedApps.isNotEmpty()) {
            item {
                FocusLockSectionHeader(
                    title = "Active restrictions",
                    subtitle = "Tap an app to inspect restriction status or recovery"
                )
            }
            items(state.restrictedApps, key = { "restricted_${it.packageName}" }) { app ->
                RestrictedAppBanner(
                    app = app,
                    onClick = { onInspectRestriction(app.packageName) }
                )
            }
        }

        // Managed Applications
        item {
            FocusLockSectionHeader(
                title = "Managed applications",
                subtitle = "${state.activeManagedApps.size} selected",
                action = {
                    FocusLockTextButton(
                        text = "Manage",
                        onClick = onOpenAppsTab,
                        isAccent = true
                    )
                }
            )
        }

        if (state.activeManagedApps.isEmpty()) {
            item {
                FocusLockEmptyState(
                    title = "No apps selected yet",
                    description = "Select distracting apps and assign individual daily allowances to start tracking actual foreground usage.",
                    actionText = "Select Applications",
                    onAction = onOpenAppsTab
                )
            }
        } else {
            items(state.activeManagedApps, key = { "managed_${it.packageName}" }) { app ->
                FocusLockAppRow(
                    app = app,
                    onClick = { onOpenAppAllowance(app.packageName) }
                )
            }
        }

        // Weekly Usage Preview
        item {
            FocusLockSectionHeader(
                title = "Weekly usage preview",
                subtitle = "Recorded foreground minutes across the last 7 days",
                action = {
                    FocusLockTextButton(
                        text = "Insights",
                        onClick = onOpenInsights,
                        isAccent = true
                    )
                }
            )
        }

        item {
            FocusLockCard {
                if (state.weeklyPreview.all { it.totalMinutes == 0 }) {
                    Text(
                        text = if (state.permissions.canMonitorUsage) {
                            "No recorded usage yet for this 7-day window."
                        } else {
                            "Grant Usage Access to view recorded daily usage trends."
                        },
                        style = FocusLockTextStyles.Body,
                        color = colors.secondaryText
                    )
                } else {
                    val maxMinutes = (state.weeklyPreview.maxOfOrNull { it.totalMinutes } ?: 1).coerceAtLeast(1)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        state.weeklyPreview.forEach { bar ->
                            val fraction = (bar.totalMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.05f, 1f)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics {
                                        contentDescription = "${bar.label}: ${bar.totalMinutes} minutes"
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                Text(
                                    text = "${bar.totalMinutes}m",
                                    style = FocusLockTextStyles.Metadata,
                                    color = colors.secondaryText
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                androidx.compose.foundation.layout.Box(
                                    modifier = Modifier
                                        .width(18.dp)
                                        .height((60f * fraction).dp)
                                        .background(
                                            color = if (bar.totalMinutes > 0) colors.primaryAccent else colors.elevatedSurface,
                                            shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
                                        )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = bar.label,
                                    style = FocusLockTextStyles.Metadata,
                                    color = colors.secondaryText
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun MetricColumn(label: String, value: String) {
    val colors = LocalFocusLockColors.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = FocusLockTextStyles.Metadata,
            color = colors.secondaryText
        )
        Text(
            text = value,
            style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.primaryText
        )
    }
}

@Composable
private fun RestrictedAppBanner(
    app: ManagedAppSnapshot,
    onClick: () -> Unit
) {
    val colors = LocalFocusLockColors.current
    val usedLabel = DurationFormatter.formatFloorMinutes(app.consumedSeconds)
    val limitLabel = DurationFormatter.formatMinutes(app.dailyAllowanceMinutes)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "${app.appName} restricted, $usedLabel of $limitLabel used"
            },
        shape = RoundedCornerShape(FocusLockSpacing.RadiusSmall),
        color = colors.error.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, colors.error.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FocusLockAppIcon(
                packageName = app.packageName,
                appName = app.appName,
                size = 28.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = FocusLockTextStyles.Body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.primaryText,
                    maxLines = 1
                )
                Text(
                    text = "$usedLabel / $limitLabel used",
                    style = FocusLockTextStyles.Metadata,
                    color = colors.secondaryText,
                    maxLines = 1
                )
            }
            FocusLockStatusBadge(
                label = "RESTRICTED",
                tone = BadgeTone.ERROR
            )
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(16.dp)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

fun buildDefaultGreetingAndDate(nowMs: Long = System.currentTimeMillis()): Pair<String, String> {
    val zdt = ZonedDateTime.now(ZoneId.systemDefault())
    return DurationFormatter.greetingForHour(zdt) to DurationFormatter.formatDateHeader(nowMs)
}
