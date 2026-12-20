package com.focuslock.feature.security

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focuslock.core.common.model.PermissionGrantState
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.common.model.UsageMonitoringStatus
import com.focuslock.core.designsystem.components.BadgeTone
import com.focuslock.core.designsystem.components.FocusLockCard
import com.focuslock.core.designsystem.components.FocusLockDestructiveButton
import com.focuslock.core.designsystem.components.FocusLockMessageBanner
import com.focuslock.core.designsystem.components.FocusLockPrimaryButton
import com.focuslock.core.designsystem.components.FocusLockSecondaryButton
import com.focuslock.core.designsystem.components.FocusLockStatusBadge
import com.focuslock.core.designsystem.components.FocusLockTextButton
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors
import com.focuslock.core.security.KeystoreHealthStatus

data class SecurityCentreUiState(
    val permissions: PermissionOverview,
    val isAccessibilityServiceBound: Boolean,
    val monitoringStatus: UsageMonitoringStatus,
    val keystoreHealth: KeystoreHealthStatus,
    val recoveryAnomalyReason: String? = null,
    val isMonitorServiceRunning: Boolean = false
)

/**
 * Screen 09 (Security Centre) & Screen 10 (Permission Education and Recovery).
 */
@Composable
fun SecurityCentreScreen(
    state: SecurityCentreUiState,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppSystemSettings: () -> Unit,
    onReconcileNow: () -> Unit,
    onExportData: () -> Unit,
    onDeleteAllData: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onResolveRecovery: () -> Unit = {},
    onOpenOverlaySettings: () -> Unit = {}
) {
    val colors = LocalFocusLockColors.current
    var showDeleteConfirm by remember { mutableStateOf(false) }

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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Navigate back",
                        tint = colors.primaryText
                    )
                }
                Column {
                    Text(
                        text = "Security Centre",
                        style = FocusLockTextStyles.ScreenTitle,
                        color = colors.primaryText
                    )
                    Text(
                        text = "Verified permissions, storage, and enforcement diagnostics",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                }
            }
        }

        if (state.recoveryAnomalyReason != null) {
            item {
                FocusLockMessageBanner(
                    title = "Recovery review required",
                    body = state.recoveryAnomalyReason,
                    tone = BadgeTone.ERROR,
                    actionLabel = "Complete Recovery Review & Reconcile",
                    onAction = onResolveRecovery
                )
            }
        }

        if (state.permissions.accessibilityService == PermissionGrantState.GRANTED) {
            item {
                FocusLockMessageBanner(
                    title = "UPI / Google Pay safety advisory",
                    body = "Accessibility Service is currently ON. Sideloaded apps with Accessibility enabled cause Google Pay and UPI apps to block payments. Turn OFF FOCUS LOCK in Accessibility Settings and use Payment-Safe Lock Guard (Display over other apps) below instead.",
                    tone = BadgeTone.ERROR,
                    actionLabel = "Turn Off in Accessibility Settings",
                    onAction = onOpenAccessibilitySettings
                )
            }
        }

        if (!state.permissions.isFullyOperational) {
            item {
                FocusLockMessageBanner(
                    title = "Protection is incomplete",
                    body = "FOCUS LOCK never simulates enforcement. Restore missing permissions below so usage monitoring and payment-safe foreground locking operate legitimately.",
                    tone = BadgeTone.WARNING
                )
            }
        }

        // Usage Access Card
        item {
            PermissionEducationCard(
                title = "Usage Access (PACKAGE_USAGE_STATS)",
                grantState = state.permissions.usageAccess,
                purpose = "Required to collect real foreground app sessions from Android UsageStatsManager.",
                impactWhenMissing = "Remaining allowances cannot be updated and Insights will remain empty.",
                recoverySteps = "Tap Open Usage Access -> Find FOCUS LOCK -> Enable 'Permit usage access'. If greyed out on Android 13+ sideloaded builds, open App Info -> 3-dot menu -> 'Allow restricted settings'.",
                buttonLabel = if (state.permissions.usageAccess == PermissionGrantState.GRANTED) "Review in Settings" else "Grant Usage Access",
                onAction = onOpenUsageAccessSettings
            )
        }

        // Payment-Safe Overlay Lock Guard Card (Primary Enforcement)
        item {
            val guardStatus = when {
                state.permissions.displayOverApps != PermissionGrantState.GRANTED ->
                    "Overlay permission disabled."
                state.isMonitorServiceRunning ->
                    "Payment-safe Foreground Guard is active (screen-off paused)."
                else ->
                    "Overlay permission granted. Guard starts automatically when you have active app allowances or a running Focus session."
            }
            PermissionEducationCard(
                title = "Payment-Safe Lock Guard (Display Over Other Apps)",
                grantState = state.permissions.displayOverApps,
                purpose = "Recommended enforcement method. Lets FOCUS LOCK launch the lock screen over restricted apps without enabling Accessibility Service—keeping Google Pay and UPI apps working normally.",
                impactWhenMissing = "Without Display Over Other Apps (or optional Accessibility), restricted apps cannot be locked automatically from the background.",
                recoverySteps = "$guardStatus Tap Allow Display Over Other Apps -> Find FOCUS LOCK -> Enable.",
                buttonLabel = if (state.permissions.displayOverApps == PermissionGrantState.GRANTED) "Review Overlay Permission" else "Allow Display Over Other Apps",
                onAction = onOpenOverlaySettings
            )
        }

        // Optional Accessibility Service Card
        // Notifications Card
        item {
            PermissionEducationCard(
                title = "Notifications (POST_NOTIFICATIONS)",
                grantState = state.permissions.notifications,
                purpose = "Optional alerts for active focus timers and reset confirmations.",
                impactWhenMissing = "Core monitoring and foreground locks still work without notifications.",
                recoverySteps = "Enable notifications in App Notification Settings if desired.",
                buttonLabel = "Notification Settings",
                onAction = onOpenNotificationSettings
            )
        }

        // Monitoring, Storage, and Honest Disclosures
        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "LOCAL STORAGE & SECURITY AUDIT",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    Text(
                        text = "Monitoring status: ${state.monitoringStatus.name}",
                        style = FocusLockTextStyles.Body,
                        color = colors.primaryText
                    )
                    Text(
                        text = "Keystore: ${state.keystoreHealth.detail}",
                        style = FocusLockTextStyles.Body,
                        color = colors.secondaryText
                    )
                    Text(
                        text = "Honest limitation notice: Standard Android apps cannot block System Settings force-stop, uninstallation, or manual permission revocation. Incoming phone calls and emergency diallers are never blocked.",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    FocusLockPrimaryButton(
                        text = "Re-verify Permissions & Sync Now",
                        onClick = onReconcileNow
                    )
                    FocusLockSecondaryButton(
                        text = "Open Android App Info (Restricted Settings)",
                        onClick = onOpenAppSystemSettings
                    )
                }
            }
        }

        // Export & Wipe
        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "DATA GOVERNANCE",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    FocusLockSecondaryButton(
                        text = "Export All Local Data (JSON)",
                        onClick = onExportData
                    )
                    FocusLockDestructiveButton(
                        text = "Delete All Local Data",
                        onClick = { showDeleteConfirm = true }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.secondarySurface,
            title = {
                Text("Delete all local data?", style = FocusLockTextStyles.SectionTitle, color = colors.error)
            },
            text = {
                Text(
                    "This permanently erases all selected apps, daily allowances, recorded usage history, focus sessions, and encrypted recovery records from this device. This action cannot be undone.",
                    style = FocusLockTextStyles.Body,
                    color = colors.secondaryText
                )
            },
            confirmButton = {
                FocusLockTextButton(
                    text = "Delete Permanently",
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAllData()
                    }
                )
            },
            dismissButton = {
                FocusLockTextButton(text = "Cancel", onClick = { showDeleteConfirm = false }, isAccent = true)
            }
        )
    }
}

@Composable
private fun PermissionEducationCard(
    title: String,
    grantState: PermissionGrantState,
    purpose: String,
    impactWhenMissing: String,
    recoverySteps: String,
    buttonLabel: String,
    onAction: () -> Unit
) {
    val colors = LocalFocusLockColors.current
    val (label, tone) = when (grantState) {
        PermissionGrantState.GRANTED -> "GRANTED" to BadgeTone.ACCENT
        PermissionGrantState.REVOKED -> "REVOKED" to BadgeTone.ERROR
        PermissionGrantState.RESTRICTED_BY_OS -> "RESTRICTED" to BadgeTone.ERROR
        PermissionGrantState.UNAVAILABLE -> "UNAVAILABLE" to BadgeTone.WARNING
        PermissionGrantState.NOT_GRANTED -> "NOT GRANTED" to BadgeTone.WARNING
    }

    FocusLockCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.primaryText,
                    modifier = Modifier.weight(1f)
                )
                FocusLockStatusBadge(label = label, tone = tone)
            }
            Text(text = purpose, style = FocusLockTextStyles.Body, color = colors.secondaryText)
            if (grantState != PermissionGrantState.GRANTED) {
                Text(
                    text = "Impact: $impactWhenMissing",
                    style = FocusLockTextStyles.Metadata,
                    color = colors.warning
                )
            }
            Text(
                text = recoverySteps,
                style = FocusLockTextStyles.Metadata,
                color = colors.secondaryText
            )
            FocusLockSecondaryButton(
                text = buttonLabel,
                onClick = onAction
            )
        }
    }
}
