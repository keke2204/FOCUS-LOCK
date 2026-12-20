package com.focuslock.feature.settings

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.focuslock.core.common.format.DurationFormatter
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.common.model.ThemeMode
import com.focuslock.core.common.validation.InputValidator
import com.focuslock.core.common.validation.ValidationResult
import java.util.Locale
import com.focuslock.core.designsystem.components.BadgeTone
import com.focuslock.core.designsystem.components.FocusLockCard
import com.focuslock.core.designsystem.components.FocusLockDestructiveButton
import com.focuslock.core.designsystem.components.FocusLockDivider
import com.focuslock.core.designsystem.components.FocusLockNumericInput
import com.focuslock.core.designsystem.components.FocusLockSecondaryButton
import com.focuslock.core.designsystem.components.FocusLockSectionHeader
import com.focuslock.core.designsystem.components.FocusLockStatusBadge
import com.focuslock.core.designsystem.components.FocusLockTextButton
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors
import com.focuslock.core.designsystem.theme.LocalFocusLockMotion

data class SettingsUiState(
    val resetHour: Int,
    val resetMinute: Int,
    val timezoneId: String,
    val themeMode: ThemeMode,
    val notificationsEnabled: Boolean,
    val permissions: PermissionOverview,
    val appVersionName: String,
    val hasRecoveryPasscode: Boolean = false
)

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onUpdateResetTime: (Int, Int) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onOpenSecurityCentre: () -> Unit,
    onOpenPermissions: () -> Unit,
    onExportData: () -> Unit,
    onPermanentDeleteAll: () -> Unit,
    modifier: Modifier = Modifier,
    onSaveRecoveryPasscode: (String) -> Boolean = { false },
    onClearRecoveryPasscode: () -> Unit = {}
) {
    val colors = LocalFocusLockColors.current
    val motion = LocalFocusLockMotion.current
    val density = LocalDensity.current

    var showResetDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPasscodeDialog by remember { mutableStateOf(false) }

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
                title = "Settings",
                subtitle = "Schedule, privacy, accessibility, and local data control"
            )
        }

        // Daily Reset Schedule
        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "DAILY RESET SCHEDULE",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = DurationFormatter.formatResetTime(state.resetHour, state.resetMinute),
                                style = FocusLockTextStyles.ScreenTitle,
                                color = colors.primaryText
                            )
                            Text(
                                text = "Zone: ${state.timezoneId}",
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                        }
                        FocusLockTextButton(
                            text = "Change",
                            onClick = { showResetDialog = true },
                            isAccent = true
                        )
                    }
                }
            }
        }

        // Appearance & Accessibility
        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "APPEARANCE & ACCESSIBILITY",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.themeMode == ThemeMode.PRECISION_DARK,
                            onClick = { onUpdateThemeMode(ThemeMode.PRECISION_DARK) },
                            label = { Text("Precision Dark (#101211)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primaryAccent.copy(alpha = 0.20f),
                                selectedLabelColor = colors.primaryAccent
                            )
                        )
                        FilterChip(
                            selected = state.themeMode == ThemeMode.TRUE_BLACK,
                            onClick = { onUpdateThemeMode(ThemeMode.TRUE_BLACK) },
                            label = { Text("True Black") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primaryAccent.copy(alpha = 0.20f),
                                selectedLabelColor = colors.primaryAccent
                            )
                        )
                    }

                    FocusLockDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Session & limit notifications",
                                style = FocusLockTextStyles.BodyLarge,
                                color = colors.primaryText
                            )
                            Text(
                                text = "Local notifications only",
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                        }
                        Switch(
                            checked = state.notificationsEnabled,
                            onCheckedChange = onToggleNotifications,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onPrimaryAccent,
                                checkedTrackColor = colors.primaryAccent
                            )
                        )
                    }

                    FocusLockDivider()

                    Text(
                        text = "Accessibility telemetry: font scale ${String.format(Locale.US, "%.2fx", density.fontScale)} • " +
                            if (motion.reduceMotion) "Reduced motion active" else "Standard motion (120–200ms)",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                }
            }
        }

        // Permissions & Security Centre
        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "SECURITY & PERMISSIONS",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenPermissions),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Permission status",
                                style = FocusLockTextStyles.BodyLarge,
                                color = colors.primaryText
                            )
                            Text(
                                text = "Live Usage Access & Accessibility Service verification",
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                        }
                        FocusLockStatusBadge(
                            label = if (state.permissions.isFullyOperational) "READY" else "INCOMPLETE",
                            tone = if (state.permissions.isFullyOperational) BadgeTone.ACCENT else BadgeTone.WARNING
                        )
                    }

                    FocusLockDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenSecurityCentre),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Security Centre",
                                style = FocusLockTextStyles.BodyLarge,
                                color = colors.primaryText
                            )
                            Text(
                                text = "Keystore health, monitoring status, and enforcement audit",
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = colors.secondaryText
                        )
                    }

                    FocusLockDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPasscodeDialog = true },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Deliberate recovery passcode",
                                style = FocusLockTextStyles.BodyLarge,
                                color = colors.primaryText
                            )
                            Text(
                                text = if (state.hasRecoveryPasscode) {
                                    "Enabled • Encrypted with Android Keystore"
                                } else {
                                    "Optional 4–8 digit PIN required for emergency pauses"
                                },
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                        }
                        FocusLockStatusBadge(
                            label = if (state.hasRecoveryPasscode) "ON" else "OFF",
                            tone = if (state.hasRecoveryPasscode) BadgeTone.ACCENT else BadgeTone.NEUTRAL
                        )
                    }

                    FocusLockDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPrivacyDialog = true },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Privacy policy",
                                style = FocusLockTextStyles.BodyLarge,
                                color = colors.primaryText
                            )
                            Text(
                                text = "100% local-first • No remote tracking or uploads",
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = colors.secondaryText
                        )
                    }
                }
            }
        }

        // Data Export & Permanent Deletion
        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "YOUR DATA",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    FocusLockSecondaryButton(
                        text = "Export local data (JSON)",
                        onClick = onExportData
                    )
                    FocusLockDestructiveButton(
                        text = "Permanently delete all local data",
                        onClick = { showDeleteConfirm = true }
                    )
                }
            }
        }

        // About
        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "FOCUS LOCK",
                        style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.primaryText
                    )
                    Text(
                        text = "Version ${state.appVersionName} • Your time. Your rules. Zero distractions.",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showResetDialog) {
        ResetTimeDialog(
            initialHour = state.resetHour,
            initialMinute = state.resetMinute,
            onDismiss = { showResetDialog = false },
            onSave = { h, m ->
                showResetDialog = false
                onUpdateResetTime(h, m)
            }
        )
    }

    if (showPasscodeDialog) {
        RecoveryPasscodeDialog(
            hasExistingPasscode = state.hasRecoveryPasscode,
            onDismiss = { showPasscodeDialog = false },
            onSave = { pin -> onSaveRecoveryPasscode(pin) },
            onClear = {
                showPasscodeDialog = false
                onClearRecoveryPasscode()
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = colors.secondarySurface,
            title = {
                Text("Privacy Commitment", style = FocusLockTextStyles.SectionTitle, color = colors.primaryText)
            },
            text = {
                Text(
                    "FOCUS LOCK operates completely offline and stores all configurations, recorded usage, and focus history strictly in your device's private storage.\n\n" +
                        "• No accounts, cloud sync, or analytics SDKs.\n" +
                        "• Usage Access is used solely to calculate remaining daily allowances and real Insights.\n" +
                        "• Accessibility Service observes only foreground package switches for restricted apps—never screen text, keystrokes, or notifications.",
                    style = FocusLockTextStyles.Body,
                    color = colors.secondaryText
                )
            },
            confirmButton = {
                FocusLockTextButton(text = "Close", onClick = { showPrivacyDialog = false }, isAccent = true)
            }
        )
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
                        onPermanentDeleteAll()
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
private fun ResetTimeDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int) -> Unit
) {
    val colors = LocalFocusLockColors.current
    var hourText by remember { mutableStateOf(initialHour.toString()) }
    var minText by remember { mutableStateOf(initialMinute.toString()) }
    val parsedHour = hourText.toIntOrNull()
    val parsedMin = minText.toIntOrNull()
    val valid = parsedHour != null && parsedHour in 0..23 && parsedMin != null && parsedMin in 0..59

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.secondarySurface,
        title = {
            Text("Daily reset time (24h)", style = FocusLockTextStyles.SectionTitle, color = colors.primaryText)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FocusLockNumericInput(
                    value = hourText,
                    onValueChange = { hourText = it.take(2) },
                    label = "Hour (0–23)",
                    isError = parsedHour == null || parsedHour !in 0..23
                )
                FocusLockNumericInput(
                    value = minText,
                    onValueChange = { minText = it.take(2) },
                    label = "Minute (0–59)",
                    isError = parsedMin == null || parsedMin !in 0..59
                )
            }
        },
        confirmButton = {
            FocusLockTextButton(
                text = "Save",
                onClick = { if (valid) onSave(parsedHour!!, parsedMin!!) },
                isAccent = valid
            )
        },
        dismissButton = {
            FocusLockTextButton(text = "Cancel", onClick = onDismiss)
        }
    )
}

@Composable
private fun RecoveryPasscodeDialog(
    hasExistingPasscode: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Boolean,
    onClear: () -> Unit
) {
    val colors = LocalFocusLockColors.current
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.secondarySurface,
        title = {
            Text(
                text = if (hasExistingPasscode) "Update recovery passcode" else "Set recovery passcode",
                style = FocusLockTextStyles.SectionTitle,
                color = colors.primaryText
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Require a 4–8 digit PIN in addition to the typed phrase before granting an emergency recovery pause.",
                    style = FocusLockTextStyles.Body,
                    color = colors.secondaryText
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { raw ->
                        pin = raw.filter { it.isDigit() }.take(8)
                        errorMsg = null
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = errorMsg != null,
                    label = { Text("4–8 digit passcode") },
                    supportingText = errorMsg?.let { err ->
                        { Text(err, color = colors.error, style = FocusLockTextStyles.Metadata) }
                    }
                )
                if (hasExistingPasscode) {
                    FocusLockDestructiveButton(
                        text = "Disable recovery passcode",
                        onClick = onClear
                    )
                }
            }
        },
        confirmButton = {
            FocusLockTextButton(
                text = "Save",
                onClick = {
                    when (val check = InputValidator.validateRecoveryPasscode(pin)) {
                        is ValidationResult.Invalid -> errorMsg = check.message
                        ValidationResult.Valid -> {
                            if (onSave(pin)) onDismiss() else errorMsg = "Unable to store encrypted passcode."
                        }
                    }
                },
                isAccent = pin.length in 4..8
            )
        },
        dismissButton = {
            FocusLockTextButton(text = "Cancel", onClick = onDismiss)
        }
    )
}
