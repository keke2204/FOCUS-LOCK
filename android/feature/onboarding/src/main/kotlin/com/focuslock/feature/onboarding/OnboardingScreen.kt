package com.focuslock.feature.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focuslock.core.common.model.PermissionGrantState
import com.focuslock.core.common.model.PermissionOverview
import com.focuslock.core.database.entity.SelectedApplicationEntity
import com.focuslock.core.designsystem.components.BadgeTone
import com.focuslock.core.designsystem.components.FocusLockAppIcon
import com.focuslock.core.designsystem.components.FocusLockCard
import com.focuslock.core.designsystem.components.FocusLockPrimaryButton
import com.focuslock.core.designsystem.components.FocusLockProgressBar
import com.focuslock.core.designsystem.components.FocusLockSearchInput
import com.focuslock.core.designsystem.components.FocusLockSecondaryButton
import com.focuslock.core.designsystem.components.FocusLockStatusBadge
import com.focuslock.core.designsystem.components.FocusLockTextButton
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors

@Composable
fun OnboardingScreen(
    permissions: PermissionOverview,
    installedApps: List<SelectedApplicationEntity>,
    onRequestUsageAccess: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onToggleAppSelection: (SelectedApplicationEntity, Boolean) -> Unit,
    onFinishOnboarding: () -> Unit,
    onSkipOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
    onRequestOverlayAccess: () -> Unit = onRequestAccessibility
) {
    val colors = LocalFocusLockColors.current
    var step by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    val totalSteps = 4

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = FocusLockSpacing.HorizontalScreenPadding, vertical = FocusLockSpacing.Standard),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(FocusLockSpacing.Standard)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "STEP ${step + 1} OF $totalSteps",
                    style = FocusLockTextStyles.Metadata,
                    color = colors.secondaryText
                )
                FocusLockTextButton(
                    text = "Skip",
                    onClick = onSkipOnboarding
                )
            }
            FocusLockProgressBar(
                progress = (step + 1) / totalSteps.toFloat(),
                height = 4.dp,
                fillColor = colors.primaryAccent,
                accessibilityLabel = "Onboarding step ${step + 1} of $totalSteps"
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = FocusLockSpacing.Section)
        ) {
            when (step) {
                0 -> OnboardingWelcomeStep()
                1 -> OnboardingPrivacyStep()
                2 -> OnboardingPermissionsStep(
                    permissions = permissions,
                    onRequestUsageAccess = onRequestUsageAccess,
                    onRequestOverlayAccess = onRequestOverlayAccess
                )
                else -> OnboardingSelectAppsStep(
                    apps = installedApps,
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onToggleApp = onToggleAppSelection
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(FocusLockSpacing.Compact)) {
            if (step < totalSteps - 1) {
                FocusLockPrimaryButton(
                    text = "Continue",
                    onClick = { step += 1 }
                )
            } else {
                FocusLockPrimaryButton(
                    text = "Enter FOCUS LOCK",
                    onClick = onFinishOnboarding
                )
            }
            if (step > 0) {
                FocusLockSecondaryButton(
                    text = "Back",
                    onClick = { step -= 1 }
                )
            }
        }
    }
}

@Composable
private fun OnboardingWelcomeStep() {
    val colors = LocalFocusLockColors.current
    Column(verticalArrangement = Arrangement.spacedBy(FocusLockSpacing.Standard)) {
        FocusLockStatusBadge(label = "FOCUS LOCK", tone = BadgeTone.ACCENT)
        Text(
            text = "OWN YOUR ATTENTION.\nLOCK THE DISTRACTIONS.",
            style = FocusLockTextStyles.Display,
            color = colors.primaryText
        )
        Text(
            text = "Your time. Your rules. Zero distractions.",
            style = FocusLockTextStyles.SectionTitle,
            color = colors.primaryAccent
        )
        Spacer(modifier = Modifier.height(8.dp))
        FocusLockCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "How FOCUS LOCK works",
                    style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.primaryText
                )
                Text(
                    text = "1. Choose distracting apps and set exact daily allowances.\n" +
                        "2. FOCUS LOCK measures real foreground app usage via Android Usage Access.\n" +
                        "3. When your allowance runs out, the restriction engine requests foreground enforcement until your daily reset.",
                    style = FocusLockTextStyles.Body,
                    color = colors.secondaryText
                )
            }
        }
    }
}

@Composable
private fun OnboardingPrivacyStep() {
    val colors = LocalFocusLockColors.current
    Column(verticalArrangement = Arrangement.spacedBy(FocusLockSpacing.Standard)) {
        Icon(
            imageVector = Icons.Outlined.Shield,
            contentDescription = null,
            tint = colors.primaryAccent,
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = "Local-first privacy by design",
            style = FocusLockTextStyles.ScreenTitle,
            color = colors.primaryText
        )
        FocusLockCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "• Zero cloud accounts or remote servers.\n" +
                        "• Your app usage history never leaves your device.\n" +
                        "• Sensitive security records use Android Keystore encryption where supported.\n" +
                        "• Export or permanently delete all local data anytime.",
                    style = FocusLockTextStyles.Body,
                    color = colors.secondaryText
                )
            }
        }
    }
}

@Composable
private fun OnboardingPermissionsStep(
    permissions: PermissionOverview,
    onRequestUsageAccess: () -> Unit,
    onRequestOverlayAccess: () -> Unit
) {
    val colors = LocalFocusLockColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(FocusLockSpacing.Standard)
    ) {
        Text(
            text = "Permissions & transparency",
            style = FocusLockTextStyles.ScreenTitle,
            color = colors.primaryText
        )
        Text(
            text = "FOCUS LOCK uses payment-safe permissions. It does NOT require Accessibility Service, so Google Pay and UPI apps remain unaffected.",
            style = FocusLockTextStyles.Body,
            color = colors.secondaryText
        )

        FocusLockCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Usage Access",
                        style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.primaryText
                    )
                    FocusLockStatusBadge(
                        label = if (permissions.usageAccess == PermissionGrantState.GRANTED) "GRANTED" else "REQUIRED",
                        tone = if (permissions.usageAccess == PermissionGrantState.GRANTED) BadgeTone.ACCENT else BadgeTone.WARNING
                    )
                }
                Text(
                    text = "Reads actual foreground session durations for apps you configure. Without it, real usage cannot be measured.",
                    style = FocusLockTextStyles.Body,
                    color = colors.secondaryText
                )
                if (permissions.usageAccess != PermissionGrantState.GRANTED) {
                    FocusLockSecondaryButton(
                        text = "Open Usage Access Settings",
                        onClick = onRequestUsageAccess
                    )
                }
            }
        }

        FocusLockCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = colors.primaryText,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Display Over Other Apps",
                            style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.primaryText
                        )
                    }
                    FocusLockStatusBadge(
                        label = if (permissions.displayOverApps == PermissionGrantState.GRANTED) "GRANTED" else "REQUIRED",
                        tone = if (permissions.displayOverApps == PermissionGrantState.GRANTED) BadgeTone.ACCENT else BadgeTone.WARNING
                    )
                }
                Text(
                    text = "Allows FOCUS LOCK to present the lock screen when a restricted app opens—without enabling Accessibility Service (payment-safe for UPI/banking apps).",
                    style = FocusLockTextStyles.Body,
                    color = colors.secondaryText
                )
                if (permissions.displayOverApps != PermissionGrantState.GRANTED) {
                    FocusLockSecondaryButton(
                        text = "Allow Display Over Other Apps",
                        onClick = onRequestOverlayAccess
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingSelectAppsStep(
    apps: List<SelectedApplicationEntity>,
    query: String,
    onQueryChange: (String) -> Unit,
    onToggleApp: (SelectedApplicationEntity, Boolean) -> Unit
) {
    val colors = LocalFocusLockColors.current
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter {
            it.appName.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Select distracting apps",
            style = FocusLockTextStyles.ScreenTitle,
            color = colors.primaryText
        )
        Text(
            text = "Selected apps default to a 30-minute daily allowance that you can customize immediately after setup.",
            style = FocusLockTextStyles.Body,
            color = colors.secondaryText
        )
        FocusLockSearchInput(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = "Search installed apps..."
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.packageName }) { app ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleApp(app, !app.isSelected) },
                    shape = RoundedCornerShape(FocusLockSpacing.RadiusStandard),
                    color = colors.secondarySurface,
                    border = BorderStroke(
                        1.dp,
                        if (app.isSelected) colors.primaryAccent.copy(alpha = 0.5f) else colors.divider
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FocusLockAppIcon(packageName = app.packageName, appName = app.appName, size = 36.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.appName,
                                style = FocusLockTextStyles.BodyLarge,
                                color = colors.primaryText
                            )
                            Text(
                                text = app.packageName,
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                        }
                        Icon(
                            imageVector = if (app.isSelected) {
                                Icons.Outlined.CheckCircle
                            } else {
                                Icons.Outlined.RadioButtonUnchecked
                            },
                            contentDescription = if (app.isSelected) "Selected" else "Not selected",
                            tint = if (app.isSelected) colors.primaryAccent else colors.secondaryText
                        )
                    }
                }
            }
        }
    }
}
