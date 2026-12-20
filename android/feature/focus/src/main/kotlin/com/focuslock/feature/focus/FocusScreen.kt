package com.focuslock.feature.focus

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focuslock.core.common.format.DurationFormatter
import com.focuslock.core.common.model.FocusSessionStatus
import com.focuslock.core.common.model.ManagedAppSnapshot
import com.focuslock.core.common.validation.InputValidator
import com.focuslock.core.common.validation.ValidationResult
import com.focuslock.core.database.entity.FocusSessionEntity
import com.focuslock.core.designsystem.components.BadgeTone
import com.focuslock.core.designsystem.components.FocusLockAppIcon
import com.focuslock.core.designsystem.components.FocusLockCard
import com.focuslock.core.designsystem.components.FocusLockDestructiveButton
import com.focuslock.core.designsystem.components.FocusLockMessageBanner
import com.focuslock.core.designsystem.components.FocusLockNumericInput
import com.focuslock.core.designsystem.components.FocusLockPrimaryButton
import com.focuslock.core.designsystem.components.FocusLockProgressBar
import com.focuslock.core.designsystem.components.FocusLockSecondaryButton
import com.focuslock.core.designsystem.components.FocusLockSectionHeader
import com.focuslock.core.designsystem.components.FocusLockStatusBadge
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors
import com.focuslock.enforcement.restrictionengine.FocusSessionProgress

@Composable
fun FocusScreen(
    activeSession: FocusSessionProgress?,
    completedBannerSession: FocusSessionEntity?,
    eligibleApps: List<ManagedAppSnapshot>,
    history: List<FocusSessionEntity>,
    canEnforceForegroundLock: Boolean,
    onStartSession: (durationMinutes: Int, selectedPackages: List<String>) -> Unit,
    onPauseSession: () -> Unit,
    onResumeSession: () -> Unit,
    onCancelSession: () -> Unit,
    onDismissCompletion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFocusLockColors.current
    val presets = listOf(25, 45, 60)
    var selectedMinutes by remember { mutableIntStateOf(25) }
    var customInput by remember { mutableStateOf("25") }
    var hasCustomizedSelection by remember { mutableStateOf(false) }
    var selectedPackages by remember {
        mutableStateOf(eligibleApps.filter { it.isSelected }.map { it.packageName }.toSet())
    }
    LaunchedEffect(eligibleApps) {
        val validPkgs = eligibleApps.map { it.packageName }.toSet()
        selectedPackages = if (!hasCustomizedSelection) {
            eligibleApps.filter { it.isSelected }.map { it.packageName }.toSet()
        } else {
            selectedPackages.intersect(validPkgs)
        }
    }
    var validationError by remember { mutableStateOf<String?>(null) }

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
                title = "Focus Mode",
                subtitle = "Independent timed lock sessions • Daily allowances remain unchanged"
            )
        }

        if (completedBannerSession != null) {
            item {
                FocusLockCard(elevated = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FocusLockStatusBadge(label = "SESSION COMPLETED", tone = BadgeTone.ACCENT)
                        Text(
                            text = "${completedBannerSession.label} finished",
                            style = FocusLockTextStyles.ScreenTitle,
                            color = colors.primaryText
                        )
                        Text(
                            text = "You stayed in focus for ${DurationFormatter.formatMinutes((completedBannerSession.targetDurationSeconds / 60L).toInt())}. " +
                                "Consumed daily app allowances were not altered or restored.",
                            style = FocusLockTextStyles.Body,
                            color = colors.secondaryText
                        )
                        FocusLockPrimaryButton(
                            text = "Done",
                            onClick = onDismissCompletion
                        )
                    }
                }
            }
        }

        if (!canEnforceForegroundLock) {
            item {
                FocusLockMessageBanner(
                    title = "Foreground lock service inactive",
                    body = "Your Focus timer runs accurately across restarts, but selected apps will only be blocked automatically when Payment-Safe Lock Guard (Display over other apps) is enabled.",
                    tone = BadgeTone.WARNING
                )
            }
        }

        if (activeSession != null && (activeSession.status == FocusSessionStatus.RUNNING ||
                activeSession.status == FocusSessionStatus.PAUSED ||
                activeSession.status == FocusSessionStatus.INTERRUPTED)
        ) {
            item {
                FocusLockCard(elevated = false) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        FocusLockStatusBadge(
                            label = activeSession.status.name,
                            tone = if (activeSession.status == FocusSessionStatus.RUNNING) BadgeTone.ACCENT else BadgeTone.WARNING
                        )
                        val remainingFormatted = DurationFormatter.formatTimerMmSs(activeSession.remainingSeconds)
                        Text(
                            text = remainingFormatted,
                            style = FocusLockTextStyles.LargeTimer,
                            color = colors.primaryAccent,
                            modifier = Modifier.semantics {
                                contentDescription = "Focus timer remaining: $remainingFormatted"
                            }
                        )
                        FocusLockProgressBar(
                            progress = activeSession.progressFraction,
                            height = 8.dp,
                            fillColor = colors.primaryAccent
                        )
                        Text(
                            text = "${activeSession.selectedPackages.size} apps selected for focus restriction",
                            style = FocusLockTextStyles.Metadata,
                            color = colors.secondaryText
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (activeSession.status == FocusSessionStatus.RUNNING) {
                                FocusLockSecondaryButton(
                                    text = "Pause",
                                    onClick = onPauseSession,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                FocusLockPrimaryButton(
                                    text = "Resume",
                                    onClick = onResumeSession,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            FocusLockDestructiveButton(
                                text = "End",
                                onClick = onCancelSession,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        } else {
            item {
                FocusLockCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "SESSION DURATION",
                            style = FocusLockTextStyles.Metadata,
                            color = colors.secondaryText
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { preset ->
                                FilterChip(
                                    selected = selectedMinutes == preset,
                                    onClick = {
                                        selectedMinutes = preset
                                        customInput = preset.toString()
                                        validationError = null
                                    },
                                    label = { Text("${preset}m") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.primaryAccent.copy(alpha = 0.20f),
                                        selectedLabelColor = colors.primaryAccent
                                    )
                                )
                            }
                        }

                        FocusLockNumericInput(
                            value = customInput,
                            onValueChange = { raw ->
                                customInput = raw
                                raw.toIntOrNull()?.let { parsed ->
                                    selectedMinutes = parsed
                                    validationError = null
                                }
                            },
                            label = "Custom duration (1–480 minutes)",
                            isError = validationError != null,
                            supportingText = validationError
                        )

                        FocusLockPrimaryButton(
                            text = "Start ${DurationFormatter.formatMinutes(selectedMinutes)} Focus Session",
                            onClick = {
                                val parsed = customInput.toIntOrNull() ?: selectedMinutes
                                when (val check = InputValidator.validateFocusMinutes(parsed)) {
                                    is ValidationResult.Invalid -> validationError = check.message
                                    ValidationResult.Valid -> {
                                        if (eligibleApps.isNotEmpty() && selectedPackages.isEmpty()) {
                                            validationError = "Select at least one app to restrict during Focus."
                                        } else {
                                            validationError = null
                                            onStartSession(parsed, selectedPackages.toList())
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }

            item {
                FocusLockSectionHeader(
                    title = "Restrict during focus",
                    subtitle = "${selectedPackages.size} selected"
                )
            }

            items(eligibleApps, key = { it.packageName }) { app ->
                val isChecked = app.packageName in selectedPackages
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            hasCustomizedSelection = true
                            validationError = null
                            selectedPackages = if (isChecked) {
                                selectedPackages - app.packageName
                            } else {
                                selectedPackages + app.packageName
                            }
                        },
                    shape = RoundedCornerShape(FocusLockSpacing.RadiusStandard),
                    color = colors.secondarySurface,
                    border = BorderStroke(
                        1.dp,
                        if (isChecked) colors.primaryAccent.copy(alpha = 0.45f) else colors.divider
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FocusLockAppIcon(packageName = app.packageName, appName = app.appName, size = 36.dp)
                        Text(
                            text = app.appName,
                            style = FocusLockTextStyles.BodyLarge,
                            color = colors.primaryText,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (isChecked) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = if (isChecked) "Included in focus session" else "Not included",
                            tint = if (isChecked) colors.primaryAccent else colors.secondaryText
                        )
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item {
                FocusLockSectionHeader(
                    title = "Recent focus sessions",
                    subtitle = "${history.count { it.status == FocusSessionStatus.COMPLETED.name }} completed"
                )
            }
            items(history.take(5), key = { it.sessionId }) { session ->
                FocusLockCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = session.label,
                                style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.Medium),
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
                            tone = when (session.status) {
                                FocusSessionStatus.COMPLETED.name -> BadgeTone.ACCENT
                                FocusSessionStatus.RUNNING.name -> BadgeTone.ACCENT
                                FocusSessionStatus.CANCELLED.name -> BadgeTone.NEUTRAL
                                else -> BadgeTone.WARNING
                            }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
