package com.focuslock.feature.restriction

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.focuslock.core.common.format.DurationFormatter
import com.focuslock.core.common.model.LockScreenReason
import com.focuslock.core.common.model.RestrictionEngineState
import com.focuslock.core.designsystem.components.BadgeTone
import com.focuslock.core.designsystem.components.FocusLockAppIcon
import com.focuslock.core.designsystem.components.FocusLockCard
import com.focuslock.core.designsystem.components.FocusLockPrimaryButton
import com.focuslock.core.designsystem.components.FocusLockProgressBar
import com.focuslock.core.designsystem.components.FocusLockSecondaryButton
import com.focuslock.core.designsystem.components.FocusLockStatusBadge
import com.focuslock.core.designsystem.components.FocusLockTextButton
import com.focuslock.core.designsystem.theme.FocusLockColors
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors

data class RestrictionScreenModel(
    val packageName: String,
    val appName: String,
    val reason: LockScreenReason,
    val engineState: RestrictionEngineState,
    val nextResetFormatted: String,
    val remainingLockSeconds: Long,
    val dailyAllowanceMinutes: Int,
    val consumedMinutes: Int,
    val recoveryCooldownMinutes: Int,
    val requiresRecoveryPasscode: Boolean = false
)

/**
 * Screen 05 — Honest Restriction / Lock Experience covering all 7 states (A–G).
 * Never presents a casual one-tap bypass or fake countdown.
 */
@Composable
fun RestrictionScreen(
    model: RestrictionScreenModel,
    onReturnHome: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenSecurityRecovery: () -> Unit,
    onExecuteDeliberateRecovery: (String) -> Unit,
    modifier: Modifier = Modifier,
    onVerifyRecoveryPasscode: ((String) -> Boolean)? = null
) {
    val colors = LocalFocusLockColors.current
    var showRecoveryDialog by remember { mutableStateOf(false) }

    val (badgeLabel, badgeTone, headline, explanation) = when (model.reason) {
        LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED -> Quad(
            "RESTRICTION ACTIVE",
            BadgeTone.ERROR,
            "TIME IS UP.",
            "Your daily allowance of ${DurationFormatter.formatMinutes(model.dailyAllowanceMinutes)} has been used. " +
                "Your next allowance will be available at ${model.nextResetFormatted}."
        )
        LockScreenReason.FOCUS_SESSION_ACTIVE -> Quad(
            "FOCUS SESSION ACTIVE",
            BadgeTone.ACCENT,
            "STAY IN FOCUS.",
            "${model.appName} is restricted while your Focus Session is running. " +
                "Your daily allowance remains separate and unchanged."
        )
        LockScreenReason.PERMISSION_REVOKED -> Quad(
            "PERMISSION REVOKED",
            BadgeTone.WARNING,
            "PROTECTION PAUSED.",
            "Required Android permissions were revoked or not granted. FOCUS LOCK cannot monitor or enforce restrictions until permissions are restored."
        )
        LockScreenReason.MONITORING_UNAVAILABLE -> Quad(
            "MONITORING UNAVAILABLE",
            BadgeTone.WARNING,
            "USAGE UNAVAILABLE.",
            "Android UsageStatsManager did not return usage data for this period. Enforcement status cannot be confirmed."
        )
        LockScreenReason.RESTRICTION_NOT_CONFIRMED -> Quad(
            "RESTRICTION NOT CONFIRMED",
            BadgeTone.WARNING,
            "AWAITING CONFIRMATION.",
            "A restriction was requested for ${model.appName}, but the foreground lock guard is not actively running."
        )
        LockScreenReason.RESTRICTION_REQUEST_FAILED -> Quad(
            "RESTRICTION FAILED",
            BadgeTone.ERROR,
            "ENFORCEMENT FAILED.",
            "FOCUS LOCK could not confirm foreground restriction for ${model.appName}. Inspect Security Centre to restore enforcement."
        )
        LockScreenReason.RECOVERY_REQUIRED -> Quad(
            "RECOVERY REQUIRED",
            BadgeTone.WARNING,
            "RECOVERY NEEDED.",
            "A state or clock consistency issue was detected. Complete recovery review before resuming automatic locks."
        )
    }

    val usedProgress = if (model.dailyAllowanceMinutes > 0) {
        (model.consumedMinutes.toFloat() / model.dailyAllowanceMinutes.toFloat()).coerceIn(0f, 1f)
    } else 1f

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FocusLockColors.TrueBlackBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = FocusLockSpacing.HorizontalScreenPadding, vertical = FocusLockSpacing.Standard),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FocusLockStatusBadge(label = badgeLabel, tone = badgeTone)
                FocusLockAppIcon(
                    packageName = model.packageName,
                    appName = model.appName,
                    size = 56.dp
                )
                Text(
                    text = model.appName.uppercase(),
                    style = FocusLockTextStyles.SectionTitle,
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center
                )
            }

            Icon(
                imageVector = when (badgeTone) {
                    BadgeTone.WARNING -> Icons.Outlined.WarningAmber
                    BadgeTone.ERROR -> Icons.Outlined.Lock
                    else -> Icons.Outlined.ErrorOutline
                },
                contentDescription = null,
                tint = when (badgeTone) {
                    BadgeTone.ACCENT -> colors.primaryAccent
                    BadgeTone.WARNING -> colors.warning
                    BadgeTone.ERROR -> colors.error
                    BadgeTone.NEUTRAL -> colors.secondaryText
                },
                modifier = Modifier.size(30.dp)
            )

            Text(
                text = headline,
                style = FocusLockTextStyles.Display,
                color = colors.primaryText,
                textAlign = TextAlign.Center
            )

            Text(
                text = explanation,
                style = FocusLockTextStyles.BodyLarge,
                color = colors.secondaryText,
                textAlign = TextAlign.Center
            )

            if (model.reason == LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED ||
                model.reason == LockScreenReason.FOCUS_SESSION_ACTIVE
            ) {
                FocusLockCard {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val timerLabel = if (model.reason == LockScreenReason.FOCUS_SESSION_ACTIVE) {
                            "FOCUS TIME REMAINING"
                        } else {
                            "LOCKED UNTIL NEXT RESET (${model.nextResetFormatted})"
                        }
                        Text(
                            text = timerLabel,
                            style = FocusLockTextStyles.Metadata,
                            color = colors.secondaryText,
                            textAlign = TextAlign.Center
                        )
                        if (model.remainingLockSeconds > 0L) {
                            val formatted = DurationFormatter.formatTimerMmSs(model.remainingLockSeconds)
                            Text(
                                text = formatted,
                                style = FocusLockTextStyles.MediumTimer,
                                color = colors.primaryText,
                                modifier = Modifier.semantics {
                                    contentDescription = "Remaining time: $formatted"
                                }
                            )
                        }
                        if (model.reason == LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED) {
                            FocusLockProgressBar(
                                progress = usedProgress,
                                height = 6.dp,
                                fillColor = colors.error,
                                accessibilityLabel = "${model.consumedMinutes} of ${model.dailyAllowanceMinutes} minutes used"
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FocusLockPrimaryButton(
                text = "Leave ${model.appName}",
                onClick = onReturnHome
            )

            when (model.reason) {
                LockScreenReason.PERMISSION_REVOKED,
                LockScreenReason.RESTRICTION_NOT_CONFIRMED,
                LockScreenReason.MONITORING_UNAVAILABLE -> {
                    FocusLockSecondaryButton(
                        text = "Fix Permissions",
                        onClick = onOpenPermissions
                    )
                }
                LockScreenReason.RESTRICTION_REQUEST_FAILED,
                LockScreenReason.RECOVERY_REQUIRED -> {
                    FocusLockSecondaryButton(
                        text = "Open Security & Recovery",
                        onClick = onOpenSecurityRecovery
                    )
                }
                LockScreenReason.DAILY_ALLOWANCE_EXHAUSTED,
                LockScreenReason.FOCUS_SESSION_ACTIVE -> {
                    FocusLockTextButton(
                        text = "Need emergency access? Deliberate recovery",
                        onClick = { showRecoveryDialog = true }
                    )
                }
            }
        }
    }

    if (showRecoveryDialog) {
        DeliberateRecoveryDialog(
            appName = model.appName,
            cooldownMinutes = model.recoveryCooldownMinutes,
            requiresPasscode = model.requiresRecoveryPasscode && onVerifyRecoveryPasscode != null,
            onVerifyPasscode = onVerifyRecoveryPasscode,
            onDismiss = { showRecoveryDialog = false },
            onConfirm = {
                showRecoveryDialog = false
                onExecuteDeliberateRecovery(model.packageName)
            }
        )
    }
}

@Composable
private fun DeliberateRecoveryDialog(
    appName: String,
    cooldownMinutes: Int,
    requiresPasscode: Boolean,
    onVerifyPasscode: ((String) -> Boolean)?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = LocalFocusLockColors.current
    var phrase by remember { mutableStateOf("") }
    var passcode by remember { mutableStateOf("") }
    var passcodeError by remember { mutableStateOf<String?>(null) }
    val expectedPhrase = "ALLOW $cooldownMinutes MIN"
    val phraseMatches = phrase.trim().equals(expectedPhrase, ignoreCase = true)
    val canConfirm = phraseMatches && (!requiresPasscode || passcode.length >= 4)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.secondarySurface,
        title = {
            Text(
                text = "Deliberate Recovery",
                style = FocusLockTextStyles.SectionTitle,
                color = colors.primaryText
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "FOCUS LOCK does not provide a casual bypass. To grant a temporary $cooldownMinutes-minute emergency pause for $appName, type the exact confirmation below:",
                    style = FocusLockTextStyles.Body,
                    color = colors.secondaryText
                )
                Text(
                    text = expectedPhrase,
                    style = FocusLockTextStyles.TabularMetric.copy(fontWeight = FontWeight.Bold),
                    color = colors.warning
                )
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it },
                    singleLine = true,
                    placeholder = { Text("Type confirmation phrase") }
                )
                if (requiresPasscode) {
                    OutlinedTextField(
                        value = passcode,
                        onValueChange = { raw ->
                            passcode = raw.filter { it.isDigit() }.take(8)
                            passcodeError = null
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = passcodeError != null,
                        placeholder = { Text("Enter recovery passcode") },
                        supportingText = passcodeError?.let { err ->
                            { Text(err, color = colors.error, style = FocusLockTextStyles.Metadata) }
                        }
                    )
                }
            }
        },
        confirmButton = {
            FocusLockTextButton(
                text = "Confirm Pause",
                onClick = {
                    if (!phraseMatches) return@FocusLockTextButton
                    if (requiresPasscode) {
                        val valid = onVerifyPasscode?.invoke(passcode) == true
                        if (!valid) {
                            passcodeError = "Incorrect recovery passcode."
                            return@FocusLockTextButton
                        }
                    }
                    onConfirm()
                },
                isAccent = canConfirm
            )
        },
        dismissButton = {
            FocusLockTextButton(
                text = "Stay Locked",
                onClick = onDismiss
            )
        }
    )
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
